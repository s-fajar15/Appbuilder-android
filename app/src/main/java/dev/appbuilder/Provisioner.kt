package dev.appbuilder

import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** One downloadable package from Google's SDK repository. */
class RepoPackage(val path: String, val url: String, val size: Long, val sha1: String?)

/** Reads Google's repository2-3.xml without any XML library, so it also runs in plain JVM tests and in the `ab` command. */
object SdkRepo {
    const val REPO_URL = "https://dl.google.com/android/repository/repository2-3.xml"
    const val REPO_BASE = "https://dl.google.com/android/repository/"
    const val GRADLE_VERSIONS_URL = "https://services.gradle.org/versions/all"
    const val DEFAULT_JDK = "github://s-fajar15/OpenJDK-21/oepnjdk-21"

    /** Platforms including minor releases (android-36.1) and stable build-tools. */
    val wanted = Regex("^(platforms;android-\\d+(\\.\\d+)?|build-tools;\\d+\\.\\d+\\.\\d+)$")
    private val pkgRe = Regex("<remotePackage\\s[^>]*?path=\"([^\"]+)\"[^>]*>(.*?)</remotePackage>", RegexOption.DOT_MATCHES_ALL)
    private val patchesRe = Regex("<patches>.*?</patches>", RegexOption.DOT_MATCHES_ALL)
    private val archiveRe = Regex("<archive>(.*?)</archive>", RegexOption.DOT_MATCHES_ALL)

    private fun tag(block: String, name: String): String? =
        Regex("<$name(?:\\s[^>]*)?>\\s*([^<]*?)\\s*</$name>").find(block)?.groupValues?.get(1)?.takeIf { it.isNotEmpty() }

    /** Only platform and build-tools entries; for each, the Linux archive (or the one without a host-os). */
    fun parse(xml: String): Map<String, RepoPackage> {
        val out = HashMap<String, RepoPackage>()
        for (m in pkgRe.findAll(xml)) {
            val path = m.groupValues[1]
            if (!wanted.matches(path)) continue
            val body = patchesRe.replace(m.groupValues[2], "")
            var best: RepoPackage? = null
            for (a in archiveRe.findAll(body)) {
                val block = a.groupValues[1]
                val host = tag(block, "host-os")
                if (host != null && host != "linux") continue
                val url = tag(block, "url") ?: continue
                val size = tag(block, "size")?.toLongOrNull() ?: 0L
                val sha = tag(block, "checksum")
                if (best == null || host == "linux") best = RepoPackage(path, url, size, sha)
            }
            if (best != null) out[path] = best
        }
        return out
    }

    private fun versionKey(v: String): List<Int> = v.split('.').map { it.toIntOrNull() ?: 0 }
    val versionDesc = Comparator<String> { a, b ->
        val x = versionKey(a); val y = versionKey(b)
        for (i in 0 until maxOf(x.size, y.size)) {
            val c = x.getOrElse(i) { 0 }.compareTo(y.getOrElse(i) { 0 })
            if (c != 0) return@Comparator -c
        }
        0
    }

    /**
     * Every stable Gradle release from [minMajor] up to the newest, patch releases included (8.0, 8.0.1, 8.0.2, 8.1 ...),
     * newest first. No snapshots, nightlies, release candidates or milestones. No cap: the list is complete.
     */
    fun parseGradleVersions(json: String, minMajor: Int = 8, limit: Int = Int.MAX_VALUE): List<String> {
        val arr = Json.parse(json) as? List<*> ?: return emptyList()
        val ok = Regex("^\\d+(\\.\\d+){1,2}$")
        val out = ArrayList<String>()
        for (o in arr) {
            val m = o as? Map<*, *> ?: continue
            if (m["snapshot"] == true || m["nightly"] == true || m["broken"] == true) continue
            if ((m["rcFor"] as? String).orEmpty().isNotEmpty() || (m["milestoneFor"] as? String).orEmpty().isNotEmpty()) continue
            val v = m["version"] as? String ?: continue
            if (ok.matches(v) && (v.substringBefore('.').toIntOrNull() ?: 0) >= minMajor) out += v
        }
        return out.distinct().sortedWith(versionDesc).take(limit)
    }

    fun gradleUrl(version: String) = "https://services.gradle.org/distributions/gradle-$version-bin.zip"

    /** "github://owner/repo/tag" -> direct link to the first suitable uploaded asset of that release. */
    fun pickJdkAsset(assetNames: List<Pair<String, String>>): String {
        val pick = assetNames.firstOrNull { Regex("(?i)jdk.*(arm64|aarch64).*\\.(zip|tar\\.gz|tgz)$").containsMatchIn(it.first) }
            ?: assetNames.firstOrNull { Regex("(?i)\\.(zip|tar\\.gz|tgz)$").containsMatchIn(it.first) }
            ?: throw IllegalStateException("No downloadable file in that release")
        return pick.second
    }

    fun checkVersionId(id: String) = require(Regex("^\\d+(\\.\\d+)*$").matches(id)) { "Invalid version" }
}

/** ELF header facts used to refuse a JDK that cannot run on an Android phone. */
object ElfCheck {
    fun arch(head: ByteArray): String {
        if (head.size < 20 || head[0] != 0x7f.toByte() || head[1] != 'E'.code.toByte()) return "not an ELF file"
        val machine = (head[18].toInt() and 0xff) or ((head[19].toInt() and 0xff) shl 8)
        return when (machine) { 183 -> "ARM64"; 62 -> "x86-64"; 40 -> "ARM32"; 3 -> "x86"; else -> "machine $machine" }
    }
    /** A glibc program names its loader (ld-linux-…) in the first bytes; Android's is /system/bin/linker64. */
    fun isGlibc(head: ByteArray): Boolean = String(head, Charsets.ISO_8859_1).contains("ld-linux")
}

/**
 * Installs the build toolchain into the app's env folder. No Android classes are used, so the same code runs
 * inside the app and from the `ab` command in the terminal. [say] receives one line of progress at a time.
 */
class Provisioner(val root: File, private val say: (String) -> Unit = {}, private val progress: (Int, Long, Long) -> Unit = { _, _, _ -> }) {
    private val tmp = File(root, "tmp").apply { mkdirs() }

    fun sdkRoot(): File {
        val base = File(root, "android-sdk")
        if (File(base, "platforms").exists()) return base
        return base.listFiles { f -> f.isDirectory }?.firstOrNull { File(it, "platforms").exists() } ?: base
    }

    fun jdkHome(): File {
        val base = File(root, "jdk")
        if (File(base, "bin/java").exists()) return base
        return base.listFiles { f -> f.isDirectory }?.firstOrNull { File(it, "bin/java").exists() } ?: base
    }

    fun licensesAccepted() = File(sdkRoot(), "licenses/android-sdk-license").exists()

    /** Same records `sdkmanager --licenses` writes. Call only after the person agreed. */
    fun acceptLicenses() {
        val d = File(sdkRoot(), "licenses").apply { mkdirs() }
        File(d, "android-sdk-license").writeText(
            "\n24333f8a63b6825ea9c5514f83c2829b004d1fee\n8933bad161af4178b1185d1a37fbf41ea5269c55\n" +
                "d56f5187479451eabf01fb78af6dfcb131a6481e\ne9acab5b5fbb560a72cfaecce8946896ff6aab9d\n",
        )
        File(d, "android-sdk-preview-license").writeText("\n84831b9409646a918e30573bab4c9c91346d8abd\n")
    }

    // ---- network ----

    fun download(url: String, dest: File) {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 15000; conn.readTimeout = 30000
        conn.setRequestProperty("User-Agent", "AppBuilder-ab")
        if (conn.responseCode !in 200..299) throw IllegalStateException("HTTP ${conn.responseCode} for $url")
        val total = conn.contentLengthLong
        var done = 0L; var last = -1
        dest.parentFile?.mkdirs()
        conn.inputStream.use { i -> dest.outputStream().use { o ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = i.read(buf); if (n < 0) break
                o.write(buf, 0, n); done += n
                val pct = if (total > 0) (done * 100 / total).toInt() else -1
                if (pct != last) { last = pct; progress(pct, done, total) }
            }
        } }
    }

    private fun text(url: String): String {
        val f = File(tmp, "text-" + (url.hashCode() and 0x7fffffff))
        try { download(url, f); return f.readText() } finally { f.delete() }
    }

    fun digest(f: File, algo: String): String {
        val md = MessageDigest.getInstance(algo)
        f.inputStream().use { i -> val b = ByteArray(65536); while (true) { val n = i.read(b); if (n < 0) break; md.update(b, 0, n) } }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun repoCache(): Map<String, RepoPackage> {
        val f = File(root, "repo-cache.xml")
        val fresh = f.exists() && System.currentTimeMillis() - f.lastModified() < 24L * 3600 * 1000
        if (!fresh) {
            try {
                val t = File(root, "repo-cache.tmp")
                download(SdkRepo.REPO_URL, t); t.copyTo(f, true); t.delete()
            } catch (e: Exception) { if (!f.exists()) throw e }
        }
        return SdkRepo.parse(f.readText())
    }

    fun gradleVersions(): List<String> {
        val f = File(root, "gradle-versions.json")
        val fresh = f.exists() && System.currentTimeMillis() - f.lastModified() < 24L * 3600 * 1000
        if (!fresh) {
            try { val t = text(SdkRepo.GRADLE_VERSIONS_URL); Json.parse(t); f.writeText(t) } catch (e: Exception) { if (!f.exists()) throw e }
        }
        return SdkRepo.parseGradleVersions(f.readText())
    }

    // ---- what is installed ----

    fun installedGradle(): List<String> =
        File(root, "gradle").listFiles { f -> f.isDirectory && f.name.startsWith("gradle-") && File(f, "lib").isDirectory }
            ?.map { it.name.removePrefix("gradle-") }.orEmpty().sortedWith(SdkRepo.versionDesc)

    fun installedPlatforms(): List<String> =
        File(sdkRoot(), "platforms").listFiles { f -> File(f, "android.jar").exists() }
            ?.mapNotNull { Regex("^android-(\\d+(\\.\\d+)?)$").find(it.name)?.groupValues?.get(1) }.orEmpty().sortedWith(SdkRepo.versionDesc)

    fun installedBuildTools(): List<String> =
        File(sdkRoot(), "build-tools").listFiles { f -> f.isDirectory && Regex("^\\d+\\.\\d+\\.\\d+$").matches(f.name) }
            ?.map { it.name }.orEmpty().sortedWith(SdkRepo.versionDesc)

    fun jdkInstalled() = File(jdkHome(), "bin/java").exists()

    /** kind: gradle | platform | buildtools. Returns (id, installed, sizeMb). Works offline with what is installed. */
    fun available(kind: String): List<Triple<String, Boolean, Long?>> = when (kind) {
        "gradle" -> {
            val local = installedGradle()
            val remote = try { gradleVersions() } catch (_: Exception) { emptyList() }
            (remote + local).distinct().sortedWith(SdkRepo.versionDesc).map { Triple(it, it in local, null) }
        }
        "platform" -> {
            val local = installedPlatforms()
            val repo = try { repoCache() } catch (_: Exception) { emptyMap() }
            val ids = (repo.keys.mapNotNull { Regex("^platforms;android-(\\d+(\\.\\d+)?)$").find(it)?.groupValues?.get(1) } + local).distinct().sortedWith(SdkRepo.versionDesc)
            ids.map { Triple(it, it in local, repo["platforms;android-$it"]?.size?.div(1_000_000)) }
        }
        "buildtools" -> {
            val local = installedBuildTools()
            val repo = try { repoCache() } catch (_: Exception) { emptyMap() }
            val ids = (repo.keys.mapNotNull { Regex("^build-tools;(.+)$").find(it)?.groupValues?.get(1) } + local).distinct().sortedWith(SdkRepo.versionDesc)
            ids.map { Triple(it, it in local, repo["build-tools;$it"]?.size?.div(1_000_000)) }
        }
        "jdk" -> {
            val have = installedJdkMajor()
            val remote = try { termuxJdkMajors() } catch (_: Exception) { emptyList() }
            (remote + listOfNotNull(have)).distinct().sortedDescending().map { Triple(it.toString(), it == have, null) }
        }
        else -> throw IllegalArgumentException("Unknown kind: $kind")
    }

    // ---- Termux repository (Android/bionic builds: JDK 17/21/25 and an ARM64 aapt2, plus the libraries they need) ----

    fun prefixDir(): File = File(root, "prefix").apply { mkdirs() }
    fun prefixLib(): File = File(prefixDir(), "lib")

    private fun termuxIndex(): Map<String, DebPackage> {
        val f = File(root, "termux-index.txt")
        val fresh = f.exists() && System.currentTimeMillis() - f.lastModified() < 24L * 3600 * 1000
        if (!fresh) {
            var last: Exception? = null
            var ok = false
            for (name in TermuxRepo.INDEX_FILES) {
                val raw = File(tmp, "termux-index.dl")
                try {
                    download(TermuxRepo.BASE + TermuxRepo.INDEX_DIR + name, raw)
                    val text = when {
                        name.endsWith(".gz") -> java.util.zip.GZIPInputStream(raw.inputStream().buffered()).bufferedReader().use { it.readText() }
                        name.endsWith(".xz") -> Archives.openXz(raw.inputStream().buffered()).bufferedReader().use { it.readText() }
                        else -> raw.readText()
                    }
                    if (TermuxRepo.parse(text).isEmpty()) throw IllegalStateException("Empty package index")
                    f.writeText(text); ok = true; break
                } catch (e: Exception) { last = e } finally { raw.delete() }
            }
            if (!ok && !f.exists()) throw last ?: IllegalStateException("Termux package index unavailable")
        }
        return TermuxRepo.parse(f.readText())
    }

    fun termuxJdkMajors(): List<Int> = TermuxRepo.jdkMajors(termuxIndex())

    /** Major version of the JDK in env/jdk, read from its `release` file; null when there is none. */
    fun installedJdkMajor(): Int? {
        val rel = File(jdkHome(), "release")
        if (!rel.exists()) return null
        val v = Regex("JAVA_VERSION=\"([^\"]+)\"").find(rel.readText())?.groupValues?.get(1) ?: return null
        return Toolchain.jdkMajor(v)
    }

    private fun installedPackages(): MutableMap<String, String> {
        val f = File(prefixDir(), ".installed")
        val m = LinkedHashMap<String, String>()
        if (f.exists()) f.readLines().forEach { l -> l.split('=', limit = 2).takeIf { it.size == 2 }?.let { m[it[0]] = it[1] } }
        return m
    }

    /** Downloads, verifies and unpacks a Termux package and everything it depends on into env/prefix. */
    fun installTermuxPackage(name: String) {
        val index = termuxIndex()
        val plan = TermuxRepo.resolve(index, name)
        val have = installedPackages()
        val todo = plan.packages.filter { have[it.name] != it.version }
        var n = 0
        for (p in todo) {
            n++
            say("[$n/${todo.size}] ${p.name} ${p.version}")
            val deb = File(tmp, "${p.name}.deb")
            try {
                download(TermuxRepo.url(p), deb)
                p.sha256?.let { want -> if (!digest(deb, "SHA-256").equals(want, true)) throw IllegalStateException("Checksum mismatch for ${p.name}") }
                Archives.extractDeb(deb, prefixDir(), relocate = TermuxRepo.PREFIX to prefixDir().path)
            } finally { deb.delete() }
            have[p.name] = p.version
            File(prefixDir(), ".installed").writeText(have.entries.joinToString("\n") { "${it.key}=${it.value}" })
        }
        if (plan.missing.isNotEmpty()) say("Not in the repository (skipped): " + plan.missing.joinToString())
        Archives.markExecutables(prefixDir())
        File(prefixDir(), "bin").listFiles { f -> f.isFile }?.forEach { it.setExecutable(true, false) }
    }

    /** JDK major from the Termux repository. The unpacked JDK replaces env/jdk only after it passed the ELF checks. */
    fun installTermuxJdk(major: Int) {
        installTermuxPackage("openjdk-$major")
        val jvm = File(prefixDir(), "lib/jvm")
        val src = jvm.listFiles { f -> f.isDirectory && File(f, "bin/java").exists() }
            ?.let { dirs -> dirs.firstOrNull { Regex("(^|[^0-9])$major([^0-9]|$)").containsMatchIn(it.name) } ?: dirs.firstOrNull() }
            ?: throw IllegalStateException("openjdk-$major was installed but no JDK folder was found")
        checkJdk(File(src, "bin/java"))
        val target = File(root, "jdk")
        Archives.deleteTree(target)
        if (!src.renameTo(target)) throw IllegalStateException("Could not move the JDK into place")
        // The folder left the prefix, so the package must be fetched again next time.
        val have = installedPackages(); have.keys.removeAll { it.startsWith("openjdk-") }
        File(prefixDir(), ".installed").writeText(have.entries.joinToString("\n") { "${it.key}=${it.value}" })
        Archives.markExecutables(target)
        // Termux's JDK keeps its CA store in a separate package; make sure HTTPS works for Gradle.
        val cacerts = File(target, "lib/security/cacerts")
        if (!cacerts.exists()) say("Warning: the JDK has no CA certificate store (cacerts); HTTPS downloads may fail")
    }

    /** ARM64 aapt2 from Termux, placed where [Environment] looks for it. Google's own aapt2 is x86-64 and cannot run on a phone. */
    fun installAapt2() {
        installTermuxPackage("aapt2")
        val bin = File(prefixDir(), "bin/aapt2")
        if (!bin.exists()) throw IllegalStateException("aapt2 was installed but bin/aapt2 is missing")
        val head = bin.inputStream().use { i -> ByteArray(2048).also { b -> i.read(b) } }
        if (ElfCheck.arch(head) != "ARM64") throw IllegalStateException("aapt2 is not an ARM64 binary")
        val dest = File(File(sdkRoot(), "build-tools/termux").apply { mkdirs() }, "aapt2")
        bin.copyTo(dest, true); dest.setExecutable(true, false)
        say("aapt2 ready: ${dest.path}")
    }

    private fun checkJdk(java: File) {
        val head = java.inputStream().use { i -> ByteArray(2048).also { b -> val n = i.read(b); if (n < b.size) return@use b.copyOf(maxOf(n, 0)) } }
        val arch = ElfCheck.arch(head)
        if (arch != "ARM64") throw IllegalStateException("This JDK is $arch, expected ARM64")
        if (ElfCheck.isGlibc(head)) throw IllegalStateException("This JDK is a Linux (glibc) build and cannot run on Android. Use an Android (bionic) JDK build.")
    }

    // ---- installers ----

    fun installGradle(version: String) {
        SdkRepo.checkVersionId(version)
        val dir = File(root, "gradle/gradle-$version")
        if (File(dir, "lib").isDirectory) { say("Gradle $version already installed"); return }
        val f = File(tmp, "gradle-$version.zip")
        try {
            say("Downloading Gradle $version")
            download(SdkRepo.gradleUrl(version), f)
            say("Extracting")
            Archives.extract(f, File(root, "gradle"))
        } finally { f.delete() }
        if (!File(dir, "lib").isDirectory) throw IllegalStateException("Gradle $version could not be installed")
    }

    private fun installSdkPackage(kind: String, id: String) {
        SdkRepo.checkVersionId(id)
        if (!licensesAccepted()) throw IllegalStateException("Accept the Android SDK license first (run: ab licenses)")
        val path = if (kind == "platform") "platforms;android-$id" else "build-tools;$id"
        val pkg = repoCache()[path] ?: throw IllegalStateException("$path is not in the Google repository")
        val f = File(tmp, "pkg-$kind-$id.zip")
        val work = File(tmp, "pkg-$kind-$id")
        try {
            say("Downloading $path")
            download(SdkRepo.REPO_BASE + pkg.url, f)
            pkg.sha1?.let { want ->
                say("Verifying")
                if (!digest(f, "SHA-1").equals(want, true)) throw IllegalStateException("Checksum mismatch")
            }
            say("Extracting")
            work.deleteRecursively(); work.mkdirs()
            Archives.unzip(f, work)
            val top = work.listFiles()?.singleOrNull { it.isDirectory } ?: work
            val target = File(sdkRoot(), if (kind == "platform") "platforms/android-$id" else "build-tools/$id")
            target.deleteRecursively(); target.parentFile?.mkdirs()
            if (!top.renameTo(target)) top.copyRecursively(target, true)
            Archives.markExecutables(target)
        } finally { f.delete(); work.deleteRecursively() }
    }

    fun installPlatform(api: String) = installSdkPackage("platform", api)
    fun installBuildTools(version: String) = installSdkPackage("buildtools", version)

    private fun resolveJdkSource(src: String): String {
        if (!src.startsWith("github://")) return src
        val parts = src.removePrefix("github://").split("/")
        require(parts.size == 3) { "Invalid GitHub source (use github://owner/repo/tag)" }
        val (owner, repo, tag) = parts
        val body = text("https://api.github.com/repos/$owner/$repo/releases/tags/$tag")
        val assets = (Json.parse(body) as? Map<*, *>)?.get("assets") as? List<*> ?: throw IllegalStateException("No assets in that release")
        val named = assets.mapNotNull { a -> (a as? Map<*, *>)?.let { (it["name"] as? String) to (it["browser_download_url"] as? String) } }
            .mapNotNull { (n, u) -> if (n != null && u != null) n to u else null }
        return SdkRepo.pickJdkAsset(named)
    }

    /** The JDK is unpacked into a staging folder first, so a wrong archive can never damage a working JDK. */
    fun installJdk(source: String = SdkRepo.DEFAULT_JDK) {
        if (Regex("^\\d{1,3}$").matches(source.trim())) { installTermuxJdk(source.trim().toInt()); return }
        val url = resolveJdkSource(source)
        val f = File(tmp, "jdk-download")
        val staging = File(root, "jdk-staging")
        try {
            say("Downloading JDK")
            download(url, f)
            say("Extracting")
            staging.deleteRecursively()
            Archives.extract(f, staging)
            val java = (listOf(File(staging, "bin/java")) + (staging.listFiles { x -> x.isDirectory }?.map { File(it, "bin/java") } ?: emptyList()))
                .firstOrNull { it.exists() } ?: throw IllegalStateException("bin/java was not found in this archive")
            checkJdk(java)
            val target = File(root, "jdk")
            target.deleteRecursively()
            if (!staging.renameTo(target)) staging.copyRecursively(target, true)
            Archives.markExecutables(target)
        } finally { f.delete(); staging.deleteRecursively() }
    }

    fun remove(kind: String, id: String) {
        SdkRepo.checkVersionId(id)
        when (kind) {
            "gradle" -> File(root, "gradle/gradle-$id").deleteRecursively()
            "platform" -> File(sdkRoot(), "platforms/android-$id").deleteRecursively()
            "buildtools" -> File(sdkRoot(), "build-tools/$id").deleteRecursively()
            else -> throw IllegalArgumentException("Unknown kind: $kind")
        }
    }
}
