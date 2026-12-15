package dev.appbuilder

import java.io.File
import kotlin.system.exitProcess

/**
 * The `ab` command that the in-app terminal puts on PATH. It runs as its own tiny process
 * (`app_process` + the app's APK), so it needs no root and no packages: only this app's own network access.
 *
 *   ab status | list <jdk|gradle|platform|buildtools> | install <jdk [N|url]|gradle V|platform API|buildtools V|aapt2>
 *   ab apk [project [save [n]]]   (list the built APK/AAB files, copy one to Download)
 *   ab licenses | remove <gradle|platform|buildtools> <id> | help
 *   ab install linux | flutter V | dart V   ab use flutter|dart V   ab flutter ... | dart ... | box [cmd]   (Flutter and Dart run in a Linux chroot: root needed)
 */
object AbCli {
    private val id get() = System.getenv("AB_LANG") == "id"
    private fun t(en: String, idn: String) = if (id) idn else en

    @JvmStatic
    fun main(args: Array<String>) {
        val root = System.getenv("AB_ENV")?.let(::File)
        if (root == null) { System.err.println("AB_ENV is not set. Run this command from the App Builder terminal."); exitProcess(2) }
        val code = try { run(args.toList(), Provisioner(root, ::say, ::bar)) } catch (e: Exception) {
            println(); println("\u001b[31m" + t("Failed: ", "Gagal: ") + (e.message ?: e.javaClass.simpleName) + "\u001b[0m")
            hint(e.message.orEmpty())
            1
        }
        exitProcess(code)
    }

    private fun say(m: String) { println("\u001b[1m$m\u001b[0m") }

    private fun bar(pct: Int, done: Long, total: Long) {
        val mb = { b: Long -> "%.1f".format(b / 1048576.0) }
        if (pct < 0) { print("\r  ${mb(done)} MB"); System.out.flush(); return }
        val w = 24; val n = pct * w / 100
        print("\r  [" + "#".repeat(n) + " ".repeat(w - n) + "] $pct%  ${mb(done)}/${mb(total)} MB")
        if (pct >= 100) println()
        System.out.flush()
    }

    private fun hint(msg: String) {
        if ("root" in msg.lowercase() && "access" in msg.lowercase()) println(t("Hint: Flutter and Dart need a rooted phone (they run in a Linux chroot).", "Petunjuk: Flutter dan Dart butuh HP yang sudah root (berjalan di chroot Linux)."))
        else if ("ARM64 Linux" in msg) println(t("Hint: this Flutter version has no ARM64 Linux tools. Try a newer one: ab list flutter", "Petunjuk: versi Flutter ini tidak punya alat ARM64 Linux. Coba yang lebih baru: ab list flutter"))
        else if ("license" in msg.lowercase()) println(t("Hint: run  ab licenses  first.", "Petunjuk: jalankan  ab licenses  dulu."))
        else if ("HTTP" in msg || "resolve" in msg.lowercase() || "connect" in msg.lowercase())
            println(t("Hint: check the connection, or use the app's SDK screen (the older install method).", "Petunjuk: cek koneksi, atau pakai layar SDK di aplikasi (cara install lama)."))
    }

    fun usage() = t(
        """
        ab status                          show what is installed
        ab list jdk|gradle|platform|buildtools   all versions (installed ones are marked)
        ab install jdk                     JDK 21 (default source)
        ab install jdk <17|21|25>          Android JDK from the Termux repository
        ab install jdk <url>               JDK from your own .zip / .tar.gz link
        ab install gradle <version>        e.g. ab install gradle 8.14.3
        ab install platform <api>          e.g. ab install platform 36 (or 36.1)
        ab install buildtools <version>    e.g. ab install buildtools 36.0.0
        ab install aapt2                   ARM64 aapt2 and its libraries (no root)
        ab licenses                        accept the Android SDK license
        ab remove gradle|platform|buildtools <id>
        ab install linux                   Linux (Ubuntu ARM64) for Flutter and Dart, needs root
        ab install flutter <version>       e.g. ab install flutter 3.35.0
        ab install dart <version>          e.g. ab install dart 3.9.0
        ab list flutter|dart               versions (installed ones are marked)
        ab use flutter|dart <version>      choose the active version
        ab remove flutter|dart <version>   or: ab remove linux
        ab flutter <args>                  run flutter (also just: flutter <args>)
        ab dart <args>                     run dart (also just: dart <args>)
        ab box [command]                   a shell, or one command, inside the Linux filesystem
        ab apk                             projects that have a built APK or AAB
        ab apk <project>                   list its built files (the best one for this phone first)
        ab apk <project> save [number]     copy one to the Download folder (default: number 1)
        """,
        """
        ab status                          lihat yang sudah terpasang
        ab list jdk|gradle|platform|buildtools   semua versi (yang terpasang diberi tanda)
        ab install jdk                     JDK 21 (sumber bawaan)
        ab install jdk <17|21|25>          JDK Android dari repositori Termux
        ab install jdk <url>               JDK dari tautan .zip / .tar.gz Anda
        ab install gradle <versi>          contoh: ab install gradle 8.14.3
        ab install platform <api>          contoh: ab install platform 36 (atau 36.1)
        ab install buildtools <versi>      contoh: ab install buildtools 36.0.0
        ab install aapt2                   aapt2 ARM64 beserta library-nya (tanpa root)
        ab licenses                        setujui lisensi Android SDK
        ab remove gradle|platform|buildtools <id>
        ab install linux                   Linux (Ubuntu ARM64) untuk Flutter dan Dart, butuh root
        ab install flutter <versi>         contoh: ab install flutter 3.35.0
        ab install dart <versi>            contoh: ab install dart 3.9.0
        ab list flutter|dart               daftar versi (yang terpasang diberi tanda)
        ab use flutter|dart <versi>        pilih versi yang aktif
        ab remove flutter|dart <versi>     atau: ab remove linux
        ab flutter <argumen>               jalankan flutter (atau langsung: flutter <argumen>)
        ab dart <argumen>                  jalankan dart (atau langsung: dart <argumen>)
        ab box [perintah]                  shell, atau satu perintah, di dalam filesystem Linux
        ab apk                             proyek yang sudah punya APK atau AAB
        ab apk <proyek>                    daftar file hasil build (yang paling cocok untuk HP ini di atas)
        ab apk <proyek> save [nomor]       salin satu ke folder Download (bawaan: nomor 1)
        """,
    ).trimIndent()

    fun run(a: List<String>, p: Provisioner): Int {
        when (a.firstOrNull()) {
            null, "help", "-h", "--help" -> { println(usage()); return 0 }
            "status" -> {
                fun line(k: String, v: String) = println("  %-12s %s".format(k, v))
                line("JDK", if (p.jdkInstalled()) (p.installedJdkMajor()?.let { "$it  " } ?: "") + p.jdkHome().path else t("not installed", "belum terpasang"))
                line("Gradle", p.installedGradle().joinToString().ifEmpty { "-" })
                line("Platform", p.installedPlatforms().joinToString { "API $it" }.ifEmpty { "-" })
                line("Build-Tools", p.installedBuildTools().joinToString().ifEmpty { "-" })
                line("aapt2", if (java.io.File(p.sdkRoot(), "build-tools/termux/aapt2").exists()) t("ARM64 (Termux)", "ARM64 (Termux)") else "-")
                val box = FlutterToolchain(p)
                line("Linux", if (box.linuxReady()) t("ready (Ubuntu ARM64)", "siap (Ubuntu ARM64)") else t("not installed", "belum terpasang"))
                line("Flutter", box.flutterVersions().joinToString { v -> if (v == FlutterSdk.active(p.root)) "$v*" else v }.ifEmpty { "-" })
                line("Dart", box.dartVersions().joinToString { v -> if (v == DartSdk.active(p.root)) "$v*" else v }.ifEmpty { "-" })
                line(t("License", "Lisensi"), if (p.licensesAccepted()) t("accepted", "disetujui") else t("not accepted", "belum disetujui"))
                return 0
            }
            "list" -> {
                val kind = a.getOrNull(1) ?: return bad()
                if (kind == "jdk") println(t("  (plain 'ab install jdk' installs JDK 21 from the default source)", "  ('ab install jdk' saja memasang JDK 21 dari sumber bawaan)"))
                (if (kind == "flutter" || kind == "dart") FlutterToolchain(p).available(kind) else p.available(kind)).forEach { (v, inst, mb) -> println("  " + (if (inst) "\u001b[32m*\u001b[0m " else "  ") + v + (mb?.let { "  ($it MB)" } ?: "")) }
                return 0
            }
            "install" -> {
                val kind = a.getOrNull(1) ?: return bad()
                val arg = a.getOrNull(2)
                when (kind) {
                    "jdk" -> p.installJdk(arg ?: SdkRepo.DEFAULT_JDK)
                    "aapt2" -> p.installAapt2()
                    "linux" -> FlutterToolchain(p, ::say).installLinux()
                    "flutter" -> FlutterToolchain(p, ::say).installFlutter(arg ?: return bad())
                    "dart" -> FlutterToolchain(p, ::say).installDart(arg ?: return bad())
                    "gradle" -> p.installGradle(arg ?: return bad())
                    "platform" -> p.installPlatform(arg ?: return bad())
                    "buildtools" -> p.installBuildTools(arg ?: return bad())
                    else -> return bad()
                }
                println("\u001b[32m" + t("Done.", "Selesai.") + "\u001b[0m")
                return 0
            }
            "licenses" -> {
                if (p.licensesAccepted()) { println(t("Already accepted.", "Sudah disetujui.")); return 0 }
                println(t("Installing SDK packages means you accept the Android SDK License:", "Memasang paket SDK berarti Anda menyetujui Lisensi Android SDK:"))
                println("  https://developer.android.com/studio/terms")
                print(t("Type y to accept: ", "Ketik y untuk setuju: ")); System.out.flush()
                val ans = readLine()?.trim()?.lowercase()
                if (ans == "y" || ans == "yes" || ans == "ya") { p.acceptLicenses(); println(t("Accepted.", "Disetujui.")); return 0 }
                println(t("Not accepted.", "Tidak disetujui.")); return 1
            }
            "use" -> {
                FlutterToolchain(p).use(a.getOrNull(1) ?: return bad(), a.getOrNull(2) ?: return bad())
                println(t("Done.", "Selesai.")); return 0
            }
            "flutter", "dart" -> {
                val box = FlutterToolchain(p)
                if (!box.linuxReady()) { println(t("The Linux environment is not installed. Run: ab install linux", "Lingkungan Linux belum terpasang. Jalankan: ab install linux")); return 1 }
                return box.interactive((listOf(a[0]) + a.drop(1)).joinToString(" ") { ChrootScript.q(it) }, File(System.getProperty("user.dir") ?: "/"))
            }
            "box" -> {
                val box = FlutterToolchain(p)
                if (!box.linuxReady()) { println(t("The Linux environment is not installed. Run: ab install linux", "Lingkungan Linux belum terpasang. Jalankan: ab install linux")); return 1 }
                val cmd = if (a.size > 1) a.drop(1).joinToString(" ") { ChrootScript.q(it) } else "exec /bin/bash -l"
                return box.interactive(cmd, File(System.getProperty("user.dir") ?: "/"))
            }
            "apk" -> return apk(a.drop(1), File(p.root.parentFile, "Projects"))
            "remove" -> {
                if (a.getOrNull(1) == "linux") { FlutterToolchain(p, ::say).removeLinux(); println(t("Removed.", "Dihapus.")); return 0 }
                if (a.getOrNull(1) == "flutter" || a.getOrNull(1) == "dart") { FlutterToolchain(p).remove(a[1], a.getOrNull(2) ?: return bad()); println(t("Removed.", "Dihapus.")); return 0 }
                p.remove(a.getOrNull(1) ?: return bad(), a.getOrNull(2) ?: return bad())
                println(t("Removed.", "Dihapus.")); return 0
            }
            else -> return bad()
        }
    }

    private fun size(n: Long) = if (n >= 1_000_000) "%.1f MB".format(n / 1_000_000.0) else "${n / 1000} KB"

    internal fun apk(a: List<String>, projects: File, downloads: File = File("/storage/emulated/0/Download")): Int {
        val name = a.getOrNull(0)
        if (name == null) {
            val found = projects.listFiles { f -> f.isDirectory }.orEmpty().sortedBy { it.name }.map { it to BuildOutputs.find(it).size }.filter { it.second > 0 }
            if (found.isEmpty()) { println(t("No built APK or AAB yet. Build a project first.", "Belum ada APK atau AAB. Build proyek dulu.")); return 1 }
            found.forEach { (d, n) -> println("  %-28s %d %s".format(d.name, n, t("file(s)", "file"))) }
            return 0
        }
        val dir = File(projects, name)
        if (!dir.isDirectory || name.contains('/') || name.contains("..")) { println(t("No project named '$name'. Run: ab apk", "Tidak ada proyek bernama '$name'. Jalankan: ab apk")); return 1 }
        val files = BuildOutputs.find(dir)
        if (files.isEmpty()) { println(t("This project has no built APK or AAB yet.", "Proyek ini belum punya APK atau AAB.")); return 1 }
        if (a.getOrNull(1) != "save") {
            files.forEachIndexed { i, f -> println("  %d  %s  (%s)%s".format(i + 1, f.relativeTo(dir).path, size(f.length()), if (i == 0) "  <- " + t("best for this phone", "paling cocok untuk HP ini") else "")) }
            println(t("Copy one to Download: ab apk $name save [number]", "Salin ke Download: ab apk $name save [nomor]"))
            return 0
        }
        val n = a.getOrNull(2)?.toIntOrNull() ?: 1
        val f = files.getOrNull(n - 1) ?: run { println(t("There is no file number $n.", "Tidak ada file nomor $n.")); return 1 }
        val to = BuildOutputs.target(downloads, name, f)
        return try {
            downloads.mkdirs()
            f.copyTo(to, overwrite = true)
            println(t("Copied to ", "Disalin ke ") + to.path); 0
        } catch (e: Exception) {
            // An app cannot write to shared storage without permission; a rooted phone can do it with su.
            println(t("This app may not write to the Download folder. On a rooted phone run:", "Aplikasi ini mungkin tidak boleh menulis ke folder Download. Di HP yang di-root jalankan:"))
            println("  su -c \"cp '${f.path}' '${to.path}'\"")
            1
        }
    }

    private fun bad(): Int { println(usage()); return 2 }
}
