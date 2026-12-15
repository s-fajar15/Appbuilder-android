package dev.appbuilder

import java.io.File

/** Where everything of the Linux side lives. All paths are canonical, because the same path is used inside the chroot. */
class BoxPaths(envDir: File) {
    val env: File = envDir.canonicalFile
    val files: File get() = env.parentFile
    val projects = File(files, "Projects")
    val rootfs = File(env, "rootfs")
    val flutter = File(env, "flutter")
    val dart = File(env, "dart")
    val pubCache = File(env, "pub-cache")
    val gradleHome = File(env, "flutter-gradle")
    val prefix = File(env, "prefix")
    val libCompat = File(env, "lib-compat")
    val scripts = File(env, "box")
    val tmp = File(env, "tmp")

    fun sdk(): File {
        val base = File(env, "android-sdk")
        if (File(base, "platforms").exists()) return base
        return base.listFiles { f -> f.isDirectory }?.firstOrNull { File(it, "platforms").exists() } ?: base
    }

    /** Read-write folders shared with the chroot, at the same path inside. */
    fun shared(): List<File> = listOf(projects, sdk(), flutter, dart, pubCache, gradleHome, prefix, libCompat)
    val readOnlySystem = listOf("/system", "/apex", "/linkerconfig")
    val ready: File get() = File(rootfs, ".ab-ready")
}

/** Shell scripts that run as root (through `su`) and enter the Linux filesystem. Pure text, so the quoting is tested on the JVM. */
object ChrootScript {
    fun q(s: String) = "'" + s.replace("'", "'\\''") + "'"

    private const val HEAD = "#!/system/bin/sh\numask 000\n"

    /** Folders are mounted under their canonical path (/data/user/0/... rather than /data/data/...), so cd and chown must use it too. */
    private fun canon(f: File?): File? = f?.let { runCatching { it.canonicalFile }.getOrDefault(it) }

    /** Mounts everything the chroot needs. Safe to run again: a mount that exists is left alone. */
    fun mounts(p: BoxPaths): String = buildString {
        val r = q(p.rootfs.path)
        appendLine("ROOT=$r")
        appendLine("is_mounted() { grep -q \" \$1 \" /proc/mounts; }")
        appendLine("bind() { [ -d \"\$1\" ] || return 0; mkdir -p \"\$2\"; is_mounted \"\$2\" || mount -o bind \"\$1\" \"\$2\"; }")
        appendLine("mkdir -p \"\$ROOT/proc\" \"\$ROOT/sys\" \"\$ROOT/dev\" \"\$ROOT/tmp\" \"\$ROOT/root\"")
        appendLine("is_mounted \"\$ROOT/proc\" || mount -t proc proc \"\$ROOT/proc\"")
        appendLine("is_mounted \"\$ROOT/sys\" || mount -t sysfs sysfs \"\$ROOT/sys\"")
        appendLine("bind /dev \"\$ROOT/dev\"")
        appendLine("bind /dev/pts \"\$ROOT/dev/pts\"")
        for (d in p.shared()) { d.mkdirs(); appendLine("bind ${q(d.path)} \"\$ROOT\"${q(d.path)}") }
        // Android's own loader and libraries, so the ARM64 aapt2 (a bionic program) can run from inside the chroot.
        for (d in p.readOnlySystem) appendLine("bind ${q(d)} \"\$ROOT\"${q(d)}")
    }

    /** Unmounts in reverse order. Lazy, so a busy mount does not block it. */
    fun unmount(p: BoxPaths): String = buildString {
        appendLine("ROOT=${q(p.rootfs.path)}")
        appendLine("for m in \$(grep \" \$ROOT/\" /proc/mounts | cut -d' ' -f2 | sort -r); do umount -l \"\$m\" 2>/dev/null; done")
    }

    /**
     * Runs [command] inside the chroot as root. [env] is exported first; [ci] makes Flutter non-interactive.
     * Afterwards the project folder is given back to the app, so the editor can change what Flutter wrote.
     */
    fun exec(p: BoxPaths, command: String, cwd: File?, env: Map<String, String>, ci: Boolean, pidFile: File?, chown: File?): String = buildString {
        append(HEAD)
        append(mounts(p))
        pidFile?.let { appendLine("echo \$\$ > ${q(it.path)}") }
        val inner = buildString {
            appendLine("export HOME=/root LANG=C.UTF-8 TERM=\${TERM:-xterm-256color}")
            appendLine("export JAVA_HOME=\$(ls -d /usr/lib/jvm/java-*-openjdk-arm64 2>/dev/null | head -n1)")
            val dartBin = DartSdkPath.bin(p)
            val flutterBin = FlutterPaths.bin(p)
            appendLine("export PATH=${listOfNotNull(dartBin, flutterBin).joinToString(":").let { if (it.isEmpty()) "" else "$it:" }}\$JAVA_HOME/bin:/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin")
            appendLine("export ANDROID_HOME=${q(p.sdk().path)} ANDROID_SDK_ROOT=${q(p.sdk().path)}")
            appendLine("export GRADLE_USER_HOME=${q(p.gradleHome.path)} PUB_CACHE=${q(p.pubCache.path)}")
            appendLine("export FLUTTER_SUPPRESS_ANALYTICS=true PUB_ENVIRONMENT=app_builder")
            if (ci) appendLine("export CI=true")
            for ((k, v) in env) { require(Regex("^[A-Za-z_][A-Za-z0-9_]*$").matches(k)) { "Bad variable name" }; appendLine("export $k=${q(v)}") }
            appendLine("cd ${q(canon(cwd)?.path ?: "/root")} 2>/dev/null || cd /root")
            appendLine(command)
        }
        appendLine("cat > \"\$ROOT/tmp/.ab-run.sh\" <<'AB_END_OF_SCRIPT'")
        append(inner)
        appendLine("AB_END_OF_SCRIPT")
        appendLine("chroot \"\$ROOT\" /bin/bash /tmp/.ab-run.sh")
        appendLine("RC=\$?")
        appendLine("rm -f \"\$ROOT/tmp/.ab-run.sh\"")
        canon(chown)?.let { d ->
            appendLine("OWN=\$(stat -c %u:%g ${q(p.projects.path)} 2>/dev/null)")
            appendLine("[ -n \"\$OWN\" ] && chown -R \"\$OWN\" ${q(d.path)} 2>/dev/null")
        }
        appendLine("exit \$RC")
    }

    /** Deletes the Linux filesystem, after unmounting everything under it. Refuses to delete while anything is still mounted. */
    fun removeRootfs(p: BoxPaths): String = buildString {
        append(HEAD)
        append(unmount(p))
        appendLine("if grep -q \" \$ROOT\" /proc/mounts; then echo 'Still mounted, not deleting'; exit 3; fi")
        appendLine("rm -rf \"\$ROOT\"")
    }

    /** Kills a running script and everything it started. */
    fun killTree(pid: Int): String =
        "kt() { ps -A -o PID,PPID | while read a b; do [ \"\$b\" = \"\$1\" ] && kt \"\$a\"; done; kill -TERM \"\$1\" 2>/dev/null; }; kt $pid"
}

object FlutterPaths {
    /** `flutter/bin` of the active version, as seen inside the chroot (same path as outside). */
    fun bin(p: BoxPaths): String? = FlutterSdk.active(p.env)?.let { File(p.flutter, "$it/bin").path }
}

object DartSdkPath {
    fun bin(p: BoxPaths): String? = DartSdk.active(p.env)?.let { File(p.dart, "$it/bin").path }
}

/** The `adb` that Flutter insists on finding (only its presence is checked for a build) and the aapt2 that works on this phone. */
object SdkStubs {
    const val ADB = "#!/bin/sh\necho 'Android Debug Bridge version 1.0.41'\n"

    /** Where the wrapper lives: inside the Android SDK folder, which is shared with the chroot. */
    fun aapt2Path(p: BoxPaths): File = File(p.sdk(), ".appbuilder/aapt2")

    /** Runs the ARM64 Android aapt2 from the Android side, or the Linux one when that is missing. */
    fun aapt2Wrapper(p: BoxPaths): String {
        val bionic = File(p.sdk(), "build-tools/termux/aapt2").path
        val libs = listOf(File(p.prefix, "lib").path, p.libCompat.path).joinToString(":")
        return "#!/bin/sh\nif [ -x ${ChrootScript.q(bionic)} ]; then\n  LD_LIBRARY_PATH=${ChrootScript.q(libs)} exec ${ChrootScript.q(bionic)} \"\$@\"\nfi\nexec /usr/bin/aapt2 \"\$@\"\n"
    }

    /** gradle.properties of the chroot's Gradle home: memory for the phone, no daemon, the Android aapt2. */
    fun gradleProperties(p: BoxPaths, heapMb: Int, aapt2: File): String =
        "org.gradle.jvmargs=-Xmx${heapMb}m -Dfile.encoding=UTF-8\norg.gradle.daemon=false\norg.gradle.vfs.watch=false\n" +
            "org.gradle.parallel=false\nkotlin.compiler.execution.strategy=in-process\nandroid.aapt2FromMavenOverride=${aapt2.path}\n"
}

/** Progress lines of the Linux environment install, shortened for the status line. */
object BoxLog {
    private val pct = Regex("(\\d{1,3})%")
    fun percent(line: String): Int? = pct.find(line)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 0..100 }

    /** One short status for an apt/dpkg/git/flutter line, or null when the line says nothing new. */
    fun status(line: String): String? {
        val l = FlutterSteps.clean(line).trim()
        return when {
            l.startsWith("Get:") -> "Downloading " + (l.split(' ').getOrNull(4) ?: "packages").take(30)
            l.startsWith("Unpacking ") -> l.substringBefore(" (").take(40)
            l.startsWith("Setting up ") -> l.substringBefore(" (").take(40)
            l.startsWith("Receiving objects") || l.startsWith("Resolving deltas") || l.startsWith("Downloading ") -> l.take(50)
            else -> null
        }
    }
}

/**
 * Installs and runs the Linux side (needs root). No Android classes: it runs in the app and from `ab` in the terminal.
 * [say] gets one short status line at a time.
 */
class FlutterToolchain(private val p: Provisioner, private val say: (String) -> Unit = {}) {
    val paths = BoxPaths(p.root)
    val root: File get() = p.root

    @Volatile private var process: Process? = null
    @Volatile private var pidFile: File? = null

    // ---- state ----

    fun hasRoot(): Boolean = runCatching {
        val pr = ProcessBuilder("su", "-c", "id -u").redirectErrorStream(true).start()
        val out = pr.inputStream.bufferedReader().readText().trim()
        pr.waitFor() == 0 && out.endsWith("0")
    }.getOrDefault(false)

    fun linuxReady(): Boolean = paths.ready.exists() && File(paths.rootfs, "usr/bin/git").exists()
    fun flutterVersions(): List<String> = FlutterSdk.installed(root)
    fun dartVersions(): List<String> = DartSdk.installed(root)

    /** What stops a Flutter build, in words for the person. Empty when all is ready. */
    fun problems(needFlutter: Boolean = true): List<String> = buildList {
        if (!hasRoot()) add("Root access")
        if (!linuxReady()) add("Linux environment")
        if (needFlutter && flutterVersions().isEmpty()) add("Flutter SDK")
        if (!p.licensesAccepted()) add("Android SDK license")
    }

    // ---- running scripts ----

    private fun script(text: String): File {
        paths.scripts.mkdirs()
        val f = File(paths.scripts, "run-${System.nanoTime()}.sh")
        f.writeText(text)
        return f
    }

    /** Runs a script as root and streams its output. Returns the exit code. */
    private fun su(text: String, onLine: (String) -> Unit): Int {
        val f = script(text)
        try {
            val pb = ProcessBuilder("su", "-c", "sh " + ChrootScript.q(f.path)).redirectErrorStream(true)
            val pr = pb.start().also { process = it }
            pr.inputStream.bufferedReader().forEachLine(onLine)
            return pr.waitFor()
        } finally { process = null; f.delete() }
    }

    /** Runs a command in the Linux filesystem, line by line. [env] may hold secrets: the script is deleted afterwards. */
    fun run(command: String, cwd: File?, env: Map<String, String> = emptyMap(), ci: Boolean = true, chown: File? = null, onLine: (String) -> Unit): Int {
        val pid = File(paths.scripts.apply { mkdirs() }, "pid-${System.nanoTime()}")
        pidFile = pid
        try { return su(ChrootScript.exec(paths, command, cwd, env, ci, pid, chown), onLine) }
        finally { pid.delete(); pidFile = null }
    }

    /** Same, but connected to the terminal this process runs in (used by `ab flutter`, `ab dart`, `ab box`). */
    fun interactive(command: String, cwd: File?): Int {
        val f = script(ChrootScript.exec(paths, command, cwd, emptyMap(), false, null, null))
        try {
            return ProcessBuilder("su", "-c", "sh " + ChrootScript.q(f.path)).inheritIO().start().waitFor()
        } finally { f.delete() }
    }

    /** Stops the running command and everything it started. */
    fun cancel() {
        val pid = pidFile?.takeIf { it.isFile }?.readText()?.trim()?.toIntOrNull()
        runCatching { if (pid != null) ProcessBuilder("su", "-c", ChrootScript.killTree(pid)).start().waitFor() }
        process?.destroy()
    }

    private fun check(code: Int, what: String) { if (code != 0) throw IllegalStateException("$what failed (exit $code)") }

    // ---- Linux environment ----

    fun installLinux() {
        if (!hasRoot()) throw IllegalStateException("Root access is needed to set up the Linux environment")
        paths.tmp.mkdirs()
        val tar = File(paths.tmp, "ubuntu-base.tar.gz")
        try {
            say("Downloading the package list")
            val sums = File(paths.tmp, "ubuntu-sums.txt")
            p.download(LinuxBase.SUMS_URL, sums)
            val (name, sha) = LinuxBase.parseSums(sums.readText().also { sums.delete() }) ?: throw IllegalStateException("No ARM64 Ubuntu Base in the listing")
            say("Downloading Linux $name")
            p.download(LinuxBase.DIR + name, tar)
            say("Verifying")
            if (!p.digest(tar, "SHA-256").equals(sha, true)) throw IllegalStateException("Checksum mismatch for $name")
            say("Extracting Linux")
            val extract = buildString {
                append(HEAD_SU)
                appendLine("ROOT=${ChrootScript.q(paths.rootfs.path)}")
                appendLine("mkdir -p \"\$ROOT\" && cd \"\$ROOT\" || exit 1")
                appendLine("tar -xzf ${ChrootScript.q(tar.path)} -C \"\$ROOT\" 2>&1 || { gzip -dc ${ChrootScript.q(tar.path)} | tar -xf - -C \"\$ROOT\"; } || exit 2")
                appendLine("rm -f \"\$ROOT/etc/resolv.conf\"")
                appendLine("printf 'nameserver 1.1.1.1\\nnameserver 8.8.8.8\\n' > \"\$ROOT/etc/resolv.conf\"")
                appendLine("printf '127.0.0.1 localhost\\n' > \"\$ROOT/etc/hosts\"")
                appendLine("mkdir -p \"\$ROOT/etc/apt/apt.conf.d\" \"\$ROOT/etc/dpkg/dpkg.cfg.d\"")
                appendLine("printf 'APT::Sandbox::User \"root\";\\nAcquire::ForceIPv4 \"true\";\\n' > \"\$ROOT/etc/apt/apt.conf.d/99appbuilder\"")
                appendLine("printf 'force-unsafe-io\\n' > \"\$ROOT/etc/dpkg/dpkg.cfg.d/appbuilder\"")
                appendLine("printf '#!/bin/sh\\nexit 101\\n' > \"\$ROOT/usr/sbin/policy-rc.d\"; chmod 755 \"\$ROOT/usr/sbin/policy-rc.d\"")
            }
            check(su(extract) { say(it.take(60)) }, "Extracting the Linux filesystem")
        } finally { tar.delete() }
        say("Installing packages")
        val apt = "export DEBIAN_FRONTEND=noninteractive; apt-get update && apt-get install -y --no-install-recommends ${LinuxBase.packages.joinToString(" ")} && " +
            "git config --global --add safe.directory '*' && update-ca-certificates"
        check(run(apt, null, ci = false) { BoxLog.status(it)?.let(say) }, "Installing packages")
        installStubs()
        paths.ready.let { f -> su(HEAD_SU + "echo ok > ${ChrootScript.q(f.path)}\nchmod 666 ${ChrootScript.q(f.path)}\n") {} }
        if (!linuxReady()) throw IllegalStateException("The Linux environment did not finish installing")
    }

    /** Files inside the Android SDK folder that Flutter and Gradle expect: an adb to find and a working aapt2. */
    fun installStubs() {
        val sdk = paths.sdk()
        File(sdk, "platform-tools").mkdirs()
        val adb = File(sdk, "platform-tools/adb")
        if (!adb.exists()) { adb.writeText(SdkStubs.ADB); adb.setExecutable(true, false) }
        val w = SdkStubs.aapt2Path(paths).also { it.parentFile?.mkdirs() }
        w.writeText(SdkStubs.aapt2Wrapper(paths)); w.setExecutable(true, false)
    }

    fun removeLinux() {
        if (!hasRoot()) throw IllegalStateException("Root access is needed to remove the Linux environment")
        check(su(ChrootScript.removeRootfs(paths)) { say(it) }, "Removing the Linux filesystem")
    }

    /** Unmounts the chroot's mounts (Settings > stop). Leaves the files. */
    fun unmountAll() { su(HEAD_SU + ChrootScript.unmount(paths)) {} }

    // ---- Flutter and Dart versions ----

    private fun json(url: String, cacheName: String): String {
        val f = File(root, cacheName)
        val fresh = f.exists() && System.currentTimeMillis() - f.lastModified() < 24L * 3600 * 1000
        if (!fresh) {
            try { val t = File(paths.tmp.apply { mkdirs() }, "$cacheName.dl"); p.download(url, t); Json.parse(t.readText()); f.writeText(t.readText()); t.delete() }
            catch (e: Exception) { if (!f.exists()) throw e }
        }
        return f.readText()
    }

    fun flutterReleases(): List<FlutterRelease> = FlutterSdk.parseReleases(json(FlutterSdk.RELEASES_URL, "flutter-releases.json"))

    fun dartReleases(): List<String> {
        val f = File(root, "dart-versions.txt")
        val fresh = f.exists() && System.currentTimeMillis() - f.lastModified() < 24L * 3600 * 1000
        if (!fresh) {
            try {
                val all = ArrayList<String>(); var token: String? = null
                do {
                    val t = File(paths.tmp.apply { mkdirs() }, "dart-page.dl")
                    p.download(DartSdk.listUrl(token), t)
                    val (v, next) = DartSdk.parsePage(t.readText().also { t.delete() })
                    all += v; token = next
                } while (token != null)
                f.writeText(DartSdk.filter(all).joinToString("\n"))
            } catch (e: Exception) { if (!f.exists()) throw e }
        }
        return f.readLines().filter { it.isNotBlank() }
    }

    /** kind: flutter | dart. (version, installed, size in MB or null). Works offline with what is installed. */
    fun available(kind: String): List<Triple<String, Boolean, Long?>> = when (kind) {
        "flutter" -> {
            val local = flutterVersions()
            val remote = try { flutterReleases().map { it.version } } catch (_: Exception) { emptyList() }
            (remote + local).distinct().sortedWith(InstalledVersions.newestFirst).map { Triple(it, it in local, null) }
        }
        "dart" -> {
            val local = dartVersions()
            val remote = try { dartReleases() } catch (_: Exception) { emptyList() }
            (remote + local).distinct().sortedWith(InstalledVersions.newestFirst).map { Triple(it, it in local, null) }
        }
        else -> throw IllegalArgumentException("Unknown kind: $kind")
    }

    fun installFlutter(version: String) {
        FlutterSdk.checkVersion(version)
        if (!linuxReady()) throw IllegalStateException("Set up the Linux environment first (ab install linux)")
        val dir = File(paths.flutter, version)
        if (File(dir, "bin/cache/dart-sdk/bin/dart").exists()) { say("Flutter $version already installed"); return }
        paths.flutter.mkdirs(); paths.pubCache.mkdirs()
        if (dir.exists()) dir.deleteRecursively()
        say("Downloading Flutter $version")
        val sh = "git clone --progress --depth 1 --branch $version ${FlutterSdk.GIT_URL} ${ChrootScript.q(dir.path)} 2>&1 | tr '\\r' '\\n'"
        check(run(sh, null, ci = false) { BoxLog.status(it)?.let(say) }, "Downloading Flutter")
        say("Preparing Flutter $version (first start downloads Dart and the Android tools)")
        installStubs()
        val flutter = ChrootScript.q(File(dir, "bin/flutter").path)
        val setup = "$flutter --suppress-analytics config --no-analytics >/dev/null 2>&1; " +
            "$flutter config --android-sdk ${ChrootScript.q(paths.sdk().path)} --jdk-dir \"\$JAVA_HOME\" >/dev/null 2>&1; " +
            "$flutter precache --android"
        val code = run(setup, null, ci = true) { BoxLog.status(it)?.let(say) }
        if (code != 0) {
            dir.deleteRecursively()
            throw IllegalStateException("Flutter $version could not prepare its tools for ARM64 Linux (exit $code). Try a newer version.")
        }
        if (FlutterSdk.active(root) == null || flutterVersions().size == 1) FlutterSdk.setActive(root, version)
    }

    fun installDart(version: String) {
        DartSdk.checkVersion(version)
        val dir = File(paths.dart, version)
        if (File(dir, "bin/dart").exists()) { say("Dart $version already installed"); return }
        paths.tmp.mkdirs()
        val zip = File(paths.tmp, "dart-$version.zip")
        val work = File(paths.tmp, "dart-$version")
        try {
            say("Downloading Dart $version")
            p.download(DartSdk.zipUrl(version), zip)
            say("Verifying")
            val sumFile = File(paths.tmp, "dart-$version.sum")
            p.download(DartSdk.sumUrl(version), sumFile)
            val want = DartSdk.parseSum(sumFile.readText().also { sumFile.delete() })
            if (want != null && !p.digest(zip, "SHA-256").equals(want, true)) throw IllegalStateException("Checksum mismatch")
            say("Extracting Dart $version")
            work.deleteRecursively(); work.mkdirs()
            Archives.unzip(zip, work)
            val top = File(work, "dart-sdk").takeIf { it.isDirectory } ?: work
            paths.dart.mkdirs()
            dir.deleteRecursively()
            if (!top.renameTo(dir)) top.copyRecursively(dir, true)
            Archives.markExecutables(dir)
            File(dir, "bin").listFiles()?.forEach { it.setExecutable(true, false) }
            File(dir, "bin/utils").listFiles()?.forEach { it.setExecutable(true, false) }
        } finally { zip.delete(); work.deleteRecursively() }
        if (!File(dir, "bin/dart").exists()) throw IllegalStateException("Dart $version could not be installed")
        if (dartVersions().size == 1) DartSdk.setActive(root, version)
    }

    fun remove(kind: String, version: String) {
        val dir = when (kind) {
            "flutter" -> { FlutterSdk.checkVersion(version); File(paths.flutter, version) }
            "dart" -> { DartSdk.checkVersion(version); File(paths.dart, version) }
            else -> throw IllegalArgumentException("Unknown kind: $kind")
        }
        dir.deleteRecursively()
        // Files made by root that the app cannot delete: let root do it, only inside this version's own folder.
        if (dir.exists() && dir.canonicalPath.startsWith(paths.env.path + File.separator) && hasRoot()) su(HEAD_SU + "rm -rf ${ChrootScript.q(dir.path)}\n") {}
        if (dir.exists()) throw IllegalStateException("Could not delete ${dir.name}")
    }

    fun use(kind: String, version: String) {
        require(kind == "flutter" || kind == "dart") { "Unknown kind: $kind" }
        if (kind == "flutter") { if (version !in flutterVersions()) throw IllegalStateException("Flutter $version is not installed"); FlutterSdk.setActive(root, version) }
        else { if (version !in dartVersions()) throw IllegalStateException("Dart $version is not installed"); DartSdk.setActive(root, version) }
    }

    private companion object { const val HEAD_SU = "#!/system/bin/sh\numask 000\n" }
}
