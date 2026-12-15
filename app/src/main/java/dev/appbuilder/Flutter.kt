package dev.appbuilder

import java.io.File

/** Gradle init scripts, shared by the Android build (bionic JDK) and the Flutter build (Linux chroot). */
object GradleInit {
    /** Signs the release build with the key the person chose in Settings (read from AB_* environment variables). */
    val SIGNING = """
allprojects {
    afterEvaluate { p ->
        def store = System.getenv('AB_STORE')
        if (store != null && p.plugins.hasPlugin('com.android.application')) {
            def android = p.extensions.getByName('android')
            def cfg = android.signingConfigs.maybeCreate('appBuilderRelease')
            cfg.storeFile = new File(store)
            cfg.storePassword = System.getenv('AB_STORE_PASS')
            cfg.keyAlias = System.getenv('AB_KEY_ALIAS')
            cfg.keyPassword = System.getenv('AB_KEY_PASS')
            android.buildTypes.release.signingConfig = cfg
        }
    }
}
""".trimStart()
}

class FlutterRelease(val version: String, val dart: String?, val date: String?)

/** Flutter SDK versions and where they come from. Pure logic, so it is tested on the JVM. */
object FlutterSdk {
    const val RELEASES_URL = "https://storage.googleapis.com/flutter_infra_release/releases/releases_linux.json"
    const val GIT_URL = "https://github.com/flutter/flutter.git"
    private val stable = Regex("^\\d+\\.\\d+\\.\\d+$")

    fun checkVersion(v: String) = require(stable.matches(v)) { "Invalid version" }

    /** Stable releases from [minMajor] up, newest first, one entry per version. Hotfix tags ("v1.12.13+hotfix.9") are skipped. */
    fun parseReleases(json: String, channel: String = "stable", minMajor: Int = 3): List<FlutterRelease> {
        val list = Json.arr(Json.parse(json), "releases") ?: return emptyList()
        val seen = LinkedHashMap<String, FlutterRelease>()
        for (o in list) {
            if (Json.str(o, "channel") != channel) continue
            val v = Json.str(o, "version") ?: continue
            if (!stable.matches(v) || (v.substringBefore('.').toIntOrNull() ?: 0) < minMajor) continue
            val dart = Json.str(o, "dart_sdk_version")?.let { Regex("\\d+\\.\\d+\\.\\d+").find(it)?.value }
            if (v !in seen) seen[v] = FlutterRelease(v, dart, Json.str(o, "release_date")?.take(10))
        }
        return seen.values.sortedWith { a, b -> InstalledVersions.newestFirst.compare(a.version, b.version) }
    }

    fun installed(root: File): List<String> =
        File(root, "flutter").listFiles { f -> f.isDirectory && stable.matches(f.name) && File(f, "bin/flutter").exists() }
            ?.map { it.name }.orEmpty().sortedWith(InstalledVersions.newestFirst)

    fun activeFile(root: File) = File(root, "flutter/active")

    /** The version the person chose, or the newest installed one when none is chosen (or the choice was removed). */
    fun active(root: File): String? {
        val all = installed(root)
        val chosen = activeFile(root).takeIf { it.isFile }?.readText()?.trim()
        return if (chosen != null && chosen in all) chosen else all.firstOrNull()
    }

    fun setActive(root: File, version: String) {
        checkVersion(version)
        File(root, "flutter").mkdirs()
        activeFile(root).writeText(version)
    }

    /** Dart version bundled with an installed Flutter (written by the Flutter tool after the first run), or from [releases]. */
    fun dartOf(root: File, version: String, releases: List<FlutterRelease> = emptyList()): String? =
        File(root, "flutter/$version/bin/cache/dart-sdk/version").takeIf { it.isFile }?.readText()?.trim()?.takeIf { it.isNotEmpty() }
            ?: releases.firstOrNull { it.version == version }?.dart
}

/** Standalone Dart SDK (Linux ARM64 build from Google's archive). */
object DartSdk {
    private const val BASE = "https://storage.googleapis.com"
    private val ok = Regex("^\\d+\\.\\d+\\.\\d+$")

    fun checkVersion(v: String) = require(ok.matches(v)) { "Invalid version" }

    fun listUrl(token: String? = null): String =
        "$BASE/storage/v1/b/dart-archive/o?prefix=channels/stable/release/&delimiter=/&fields=prefixes,nextPageToken&maxResults=1000" +
            (token?.let { "&pageToken=" + java.net.URLEncoder.encode(it, "UTF-8") } ?: "")

    fun zipUrl(version: String) = "$BASE/dart-archive/channels/stable/release/$version/sdk/dartsdk-linux-arm64-release.zip"
    fun sumUrl(version: String) = zipUrl(version) + ".sha256sum"

    /** One page of the bucket listing: the stable versions in it and the token of the next page. */
    fun parsePage(json: String): Pair<List<String>, String?> {
        val root = Json.parse(json)
        val versions = Json.arr(root, "prefixes").orEmpty().mapNotNull { (it as? String)?.trimEnd('/')?.substringAfterLast('/') }.filter { ok.matches(it) }
        return versions to Json.str(root, "nextPageToken")
    }

    fun filter(versions: List<String>, minMajor: Int = 3): List<String> =
        versions.filter { (it.substringBefore('.').toIntOrNull() ?: 0) >= minMajor }.distinct().sortedWith(InstalledVersions.newestFirst)

    /** "<sha256>  dartsdk-linux-arm64-release.zip" -> the hash. */
    fun parseSum(text: String): String? = Regex("^([0-9a-fA-F]{64})\\b").find(text.trim())?.groupValues?.get(1)

    fun installed(root: File): List<String> =
        File(root, "dart").listFiles { f -> f.isDirectory && ok.matches(f.name) && File(f, "bin/dart").exists() }
            ?.map { it.name }.orEmpty().sortedWith(InstalledVersions.newestFirst)

    fun active(root: File): String? {
        val all = installed(root)
        val chosen = File(root, "dart/active").takeIf { it.isFile }?.readText()?.trim()
        return if (chosen != null && chosen in all) chosen else all.firstOrNull()
    }

    fun setActive(root: File, version: String) {
        checkVersion(version)
        File(root, "dart").mkdirs()
        File(root, "dart/active").writeText(version)
    }
}

/** The Linux filesystem (Ubuntu Base, ARM64) that Flutter and Dart run in. */
object LinuxBase {
    const val DIR = "https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/release/"
    const val SUMS_URL = DIR + "SHA256SUMS"
    /** Packages Flutter's Android build needs. */
    val packages = listOf("ca-certificates", "curl", "git", "unzip", "xz-utils", "zip", "file", "openjdk-17-jdk-headless")

    /** The ARM64 tarball named in SHA256SUMS: (file name, sha256). Null when the listing has none. */
    fun parseSums(text: String): Pair<String, String>? {
        val re = Regex("^([0-9a-fA-F]{64})\\s+\\*?(ubuntu-base-[\\d.]+-base-arm64\\.tar\\.gz)\\s*$")
        return text.lineSequence().mapNotNull { re.find(it.trim()) }.map { it.groupValues[2] to it.groupValues[1] }.firstOrNull()
    }
}

/** What pubspec.yaml says about a project. */
class PubspecInfo(val name: String?, val flutter: Boolean, val dartMin: String?, val flutterMin: String?)

object Pubspec {
    private fun minOf(constraint: String?): String? =
        constraint?.let { Regex("(?:\\^|>=?)\\s*(\\d+\\.\\d+(?:\\.\\d+)?)").find(it)?.groupValues?.get(1) }?.let { if (it.count { c -> c == '.' } == 1) "$it.0" else it }

    /** Value of an indented `key:` inside the top-level `environment:` block. */
    private fun envValue(text: String, key: String): String? {
        val lines = text.lines()
        val i = lines.indexOfFirst { it.trimEnd() == "environment:" }
        if (i < 0) return null
        for (l in lines.drop(i + 1)) {
            if (l.isNotBlank() && !l.startsWith(" ") && !l.startsWith("\t")) break
            val m = Regex("^\\s+$key\\s*:\\s*(.+?)\\s*(?:#.*)?$").find(l) ?: continue
            return m.groupValues[1].trim('"', '\'')
        }
        return null
    }

    fun parse(text: String): PubspecInfo {
        val name = Regex("(?m)^name\\s*:\\s*([\\w.-]+)").find(text)?.groupValues?.get(1)
        val flutter = Regex("(?m)^\\s+flutter\\s*:\\s*\\r?\\n\\s+sdk\\s*:\\s*flutter\\b").containsMatchIn(text) ||
            Regex("(?m)^\\s+flutter\\s*:\\s*\\{\\s*sdk\\s*:\\s*flutter").containsMatchIn(text)
        return PubspecInfo(name, flutter, minOf(envValue(text, "sdk")), minOf(envValue(text, "flutter")))
    }

    /** A valid Dart package name made from a project name. */
    fun packageName(project: String): String {
        val s = project.trim().lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifEmpty { "app" }
        return if (s[0].isDigit()) "app_$s" else s
    }
}

class FlutterPick(val version: String?, val reason: String)

object FlutterPicker {
    private fun ge(a: String, b: String) = Toolchain.compare(a, b) >= 0

    /**
     * Order: the person's choice, the active version when the project accepts it, the newest installed version that fits the project's
     * `environment:` constraints, otherwise the active one with a warning in the reason.
     */
    fun pick(installed: List<String>, active: String?, override: String?, dartOf: (String) -> String?, info: PubspecInfo?): FlutterPick {
        if (installed.isEmpty()) return FlutterPick(null, "no Flutter SDK installed")
        if (override != null && override in installed) return FlutterPick(override, "your choice")
        fun fits(v: String): Boolean {
            val d = dartOf(v)
            return (info?.flutterMin == null || ge(v, info.flutterMin)) && (info?.dartMin == null || d == null || ge(d, info.dartMin))
        }
        val act = active?.takeIf { it in installed } ?: installed.first()
        if (fits(act)) return FlutterPick(act, "active version")
        val better = installed.filter(::fits).maxWithOrNull { a, b -> Toolchain.compare(a, b) }
        if (better != null) return FlutterPick(better, "pubspec.yaml needs a newer SDK than $act")
        val need = listOfNotNull(info?.dartMin?.let { "Dart $it" }, info?.flutterMin?.let { "Flutter $it" }).joinToString(" and ")
        return FlutterPick(act, "warning: pubspec.yaml needs $need")
    }
}

/** The `flutter build` command lines and where their output lands. */
object FlutterBuild {
    fun args(release: Boolean, bundle: Boolean): List<String> = buildList {
        add("flutter"); add("build"); add(if (bundle) "appbundle" else "apk")
        add(if (release) "--release" else "--debug")
        add("--target-platform"); add("android-arm64") // the phone is ARM64: one ABI builds faster and uses less memory
        add("-v")
    }

    fun outputPath(release: Boolean, bundle: Boolean): String = when {
        bundle -> "build/app/outputs/bundle/release/app-release.aab"
        release -> "build/app/outputs/flutter-apk/app-release.apk"
        else -> "build/app/outputs/flutter-apk/app-debug.apk"
    }

    /** Commands the build runs before `flutter build`, as one shell line: make android/ when a project has none. */
    fun prepare(hasAndroidDir: Boolean, name: String): String =
        if (hasAndroidDir) "flutter pub get"
        else "flutter create --platforms=android --project-name ${Pubspec.packageName(name)} --org com.example . && flutter pub get"
}

/** Steps and progress of `flutter build`, worked out from its (verbose) log. */
object FlutterSteps {
    val labels = listOf("Prepare", "Resolve packages", "Compile", "Dex", "Package and sign")

    private val stamp = Regex("^\\[\\s*(?:\\+?\\d+\\s*(?:ms|s))?\\s*]\\s?")
    private val task = Regex("^> Task (:\\S+)")
    private val compile = Regex("(compileFlutterBuild|compile\\w*(Kotlin|Java\\w*)|kapt\\w*|ksp\\w*|kernel_snapshot|aot_android|android_aot|gen_snapshot|flutter assemble|copyFlutterAssets|Compiling )", RegexOption.IGNORE_CASE)
    private val dex = Regex("(dex|desugar|mergeExtDex|mergeProjectDex|mergeLibDex|minify\\w*R8|r8|d8)", RegexOption.IGNORE_CASE)
    private val pack = Regex("(package\\w*|assemble\\w*|sign\\w*|zipalign|createApk|bundle\\w*|validateSigning)", RegexOption.IGNORE_CASE)

    /** The line without the timestamp prefix `flutter -v` adds. */
    fun clean(line: String): String = stamp.replace(line.trimEnd(), "")

    /** Step (0..4) one log line belongs to. The build keeps the highest it has seen, so a late line cannot move it back. */
    fun classify(raw: String): Int {
        val l = clean(raw).trim()
        val t = task.find(l)?.groupValues?.get(1)
        return when {
            l.startsWith("Built ") || l.startsWith("\u2713 Built ") -> 4
            t != null && pack.containsMatchIn(t) -> 4
            t != null && dex.containsMatchIn(t) -> 3
            t != null && compile.containsMatchIn(t) -> 2
            t != null -> 1
            l.startsWith("[1/") || l.contains("gen_snapshot") || l.contains("kernel_snapshot") || l.contains("flutter assemble") -> 2
            l.startsWith("Running Gradle task") || l.contains("Resolving dependencies") || l.contains("Got dependencies") ||
                l.startsWith("Downloading ") || l.startsWith("Download ") || l.contains("pub get") -> 1
            else -> 0
        }
    }

    fun isTask(raw: String): Boolean = task.containsMatchIn(clean(raw).trim())

    fun current(log: String): Int = log.lineSequence().maxOfOrNull { classify(it) } ?: 0

    /** 0..0.98: 20% per step, plus a share of the step from the number of Gradle tasks seen. Never goes down. */
    fun progressOf(step: Int, tasks: Int): Float {
        val within = 18f * tasks / (tasks + 20f)
        return ((step * 20f + within) / 100f).coerceIn(0f, 0.98f)
    }

    fun progress(log: String): Float = progressOf(current(log), log.lineSequence().count { isTask(it) })

    /** What the big task line shows: the Gradle task, or the last line that says something. */
    fun task(line: String): String? {
        val l = clean(line).trim()
        if (l.isEmpty()) return null
        task.find(l)?.let { return it.groupValues[1] }
        return if (l.length in 4..120 && !l.startsWith("[") && !l.startsWith("Picked up ")) l else null
    }

    fun tail(log: String, n: Int = 6): List<String> =
        log.lineSequence().map { clean(it) }.filter { it.isNotBlank() && !it.startsWith("Picked up ") }.toList().takeLast(n)
}

/** Dart compiler and analyzer messages with a file and line, for the red card and the editor's error underline. */
object FlutterLog {
    private val cfe = Regex("^(?:file://)?(\\S+\\.dart):(\\d+):(\\d+): (?:Error|error): (.*)$")
    private val analyzer = Regex("^\\s*(?:error|warning)\\s+•\\s+(.*?)\\s+•\\s+(\\S+\\.dart):(\\d+):(\\d+)\\s+•")

    /** (file, line, message), or null. */
    fun parse(rawLine: String): Triple<String, Int, String>? {
        val l = FlutterSteps.clean(rawLine)
        cfe.find(l)?.let { return Triple(it.groupValues[1], it.groupValues[2].toInt(), it.groupValues[4].trim()) }
        analyzer.find(l)?.let { return Triple(it.groupValues[2], it.groupValues[3].toInt(), it.groupValues[1].trim()) }
        return null
    }
}
