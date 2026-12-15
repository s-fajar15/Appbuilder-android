package dev.appbuilder

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files

class FlutterTest {
    private val releases = """{"base_url":"x","releases":[
        {"channel":"beta","version":"3.26.0-0.1.pre","dart_sdk_version":"3.6.0","release_date":"2024-11-01T00:00:00Z"},
        {"channel":"stable","version":"3.24.0","dart_sdk_version":"3.5.0 (build 3.5.0-180.3.beta)","release_date":"2024-08-06T18:00:00Z"},
        {"channel":"stable","version":"3.27.1","dart_sdk_version":"3.6.0","release_date":"2024-12-17T00:00:00Z"},
        {"channel":"stable","version":"v1.12.13+hotfix.9","dart_sdk_version":"2.7.0"},
        {"channel":"stable","version":"2.10.5","dart_sdk_version":"2.16.2"},
        {"channel":"stable","version":"3.24.0","dart_sdk_version":"3.5.0"}]}"""

    @Test fun releasesAreStableNewestFirstAndUnique() {
        val r = FlutterSdk.parseReleases(releases)
        assertEquals(listOf("3.27.1", "3.24.0"), r.map { it.version })
        assertEquals("3.5.0", r[1].dart); assertEquals("2024-12-17", r[0].date)
    }
    @Test fun badJsonGivesEmptyOrThrowsCleanly() {
        assertTrue(FlutterSdk.parseReleases("""{"releases":[]}""").isEmpty())
        assertTrue(FlutterSdk.parseReleases("""{}""").isEmpty())
    }
    @Test fun versionChecksGuardPathsAndUrls() {
        FlutterSdk.checkVersion("3.24.0"); DartSdk.checkVersion("3.5.4")
        for (bad in listOf("../x", "3.24", "3.24.0; rm -rf /", "", "v3.24.0")) {
            assertThrows(IllegalArgumentException::class.java) { FlutterSdk.checkVersion(bad) }
            assertThrows(IllegalArgumentException::class.java) { DartSdk.checkVersion(bad) }
        }
    }
    @Test fun dartListingPagesAndFilters() {
        val (v, next) = DartSdk.parsePage("""{"prefixes":["channels/stable/release/3.5.4/","channels/stable/release/latest/","channels/stable/release/2.19.6/","channels/stable/release/3.10.0/"],"nextPageToken":"abc"}""")
        assertEquals("abc", next)
        assertEquals(listOf("3.10.0", "3.5.4"), DartSdk.filter(v))
        assertNull(DartSdk.parsePage("""{"prefixes":[]}""").second)
        assertTrue(DartSdk.listUrl("a b").endsWith("pageToken=a+b"))
        assertTrue(DartSdk.zipUrl("3.5.4").endsWith("/3.5.4/sdk/dartsdk-linux-arm64-release.zip"))
    }
    @Test fun checksumFileParses() {
        val h = "a".repeat(64)
        assertEquals(h, DartSdk.parseSum("$h *dartsdk-linux-arm64-release.zip\n"))
        assertNull(DartSdk.parseSum("not a hash"))
    }
    @Test fun ubuntuBaseListing() {
        val h = "b".repeat(64); val x = "c".repeat(64)
        val text = "$x *ubuntu-base-24.04.3-base-amd64.tar.gz\n$h *ubuntu-base-24.04.3-base-arm64.tar.gz\n"
        assertEquals("ubuntu-base-24.04.3-base-arm64.tar.gz" to h, LinuxBase.parseSums(text))
        assertNull(LinuxBase.parseSums("$x *ubuntu-base-24.04.3-base-amd64.tar.gz"))
    }

    @Test fun pubspecFlutterAndDart() {
        val f = Pubspec.parse("name: my_app\nenvironment:\n  sdk: ^3.5.0\n  flutter: \">=3.24.0\"\ndependencies:\n  flutter:\n    sdk: flutter\n  http: ^1.0.0\n")
        assertEquals("my_app", f.name); assertTrue(f.flutter); assertEquals("3.5.0", f.dartMin); assertEquals("3.24.0", f.flutterMin)
        val d = Pubspec.parse("name: tool\nenvironment:\n  sdk: '>=3.0.0 <4.0.0'\ndependencies:\n  args: ^2.0.0\n")
        assertFalse(d.flutter); assertEquals("3.0.0", d.dartMin); assertNull(d.flutterMin)
        assertTrue(Pubspec.parse("name: a\ndependencies:\n  flutter: {sdk: flutter}\n").flutter)
        assertEquals("2.1.0", Pubspec.parse("name: a\nenvironment:\n  sdk: ^2.1\n").dartMin)
        assertNull(Pubspec.parse("").name)
    }
    @Test fun packageNamesAreValidDartIdentifiers() {
        assertEquals("my_app", Pubspec.packageName("My App"))
        assertEquals("app_2048", Pubspec.packageName("2048"))
        assertEquals("app", Pubspec.packageName("!!"))
    }

    private val dart = mapOf("3.24.0" to "3.5.0", "3.27.1" to "3.6.0", "3.10.0" to "3.0.0")
    @Test fun pickerOrder() {
        val inst = listOf("3.27.1", "3.24.0", "3.10.0")
        val ok = PubspecInfo("a", true, "3.0.0", null)
        assertEquals("3.24.0", FlutterPicker.pick(inst, "3.24.0", null, dart::get, ok).version)
        assertEquals("3.10.0", FlutterPicker.pick(inst, "3.24.0", "3.10.0", dart::get, ok).version)          // the person's choice wins
        val needs = PubspecInfo("a", true, "3.6.0", null)
        val r = FlutterPicker.pick(inst, "3.24.0", null, dart::get, needs)
        assertEquals("3.27.1", r.version); assertTrue(r.reason.contains("newer"))
        val tooNew = PubspecInfo("a", true, "3.9.0", "9.0.0")
        val w = FlutterPicker.pick(inst, "3.24.0", null, dart::get, tooNew)
        assertEquals("3.24.0", w.version); assertTrue(w.reason.startsWith("warning"))
        assertNull(FlutterPicker.pick(emptyList(), null, null, dart::get, ok).version)
    }

    @Test fun buildCommands() {
        val a = FlutterBuild.args(release = true, bundle = false).joinToString(" ")
        assertEquals("flutter build apk --release --target-platform android-arm64 -v", a)
        assertTrue(FlutterBuild.args(false, false).contains("--debug"))
        assertTrue(FlutterBuild.args(true, true).containsAll(listOf("appbundle", "--release")))
        assertEquals("build/app/outputs/flutter-apk/app-debug.apk", FlutterBuild.outputPath(false, false))
        assertEquals("build/app/outputs/bundle/release/app-release.aab", FlutterBuild.outputPath(true, true))
        assertEquals("flutter pub get", FlutterBuild.prepare(true, "x"))
        assertTrue(FlutterBuild.prepare(false, "My App").startsWith("flutter create --platforms=android --project-name my_app"))
    }

    @Test fun stepsFollowTheLogAndNeverGoBack() {
        assertEquals(0, FlutterSteps.current(""))
        var log = "Running \"flutter pub get\" in app...\n"
        assertEquals(1, FlutterSteps.current(log))
        log += "[  +12 ms] > Task :app:compileFlutterBuildRelease\n"; assertEquals(2, FlutterSteps.current(log))
        log += "[ +3 s] > Task :app:minifyReleaseWithR8\n"; assertEquals(3, FlutterSteps.current(log))
        log += "[        ] > Task :app:preBuild UP-TO-DATE\n"; assertEquals(3, FlutterSteps.current(log))
        log += "> Task :app:packageRelease\n"; assertEquals(4, FlutterSteps.current(log))
        assertEquals(4, FlutterSteps.current("✓ Built build/app/outputs/flutter-apk/app-release.apk (20.1MB)"))
        assertEquals(1, FlutterSteps.current("Running Gradle task 'assembleRelease'..."))
    }
    @Test fun progressOnlyGrows() {
        var log = ""; var last = -1f
        for (l in listOf("Running \"flutter pub get\"", "> Task :a:b", "> Task :app:compileFlutterBuildDebug", "> Task :x", "> Task :app:mergeDexDebug", "> Task :app:packageDebug", "Built x")) {
            log += l + "\n"; val p = FlutterSteps.progress(log); assertTrue(p >= last); assertTrue(p <= 0.98f); last = p
        }
        assertEquals(0f, FlutterSteps.progress(""), 0f)
    }
    @Test fun stampsAreStripped() {
        assertEquals("> Task :app:x", FlutterSteps.clean("[  +40 ms] > Task :app:x"))
        assertEquals("hello", FlutterSteps.clean("[        ] hello"))
        assertEquals("[not a stamp", FlutterSteps.clean("[not a stamp"))
        assertEquals(":app:x", FlutterSteps.task("[ +1 s] > Task :app:x"))
        assertNull(FlutterSteps.task("[   ]   "))
    }

    @Test fun dartErrorsAreFound() {
        val t = FlutterLog.parse("lib/main.dart:12:5: Error: Expected ';' after this.")!!
        assertEquals("lib/main.dart", t.first); assertEquals(12, t.second); assertEquals("Expected ';' after this.", t.third)
        val a = FlutterLog.parse("  error • The name 'x' isn't defined • lib/a.dart:3:9 • undefined_identifier")!!
        assertEquals("lib/a.dart", a.first); assertEquals(3, a.second)
        assertNull(FlutterLog.parse("Running Gradle task 'assembleDebug'..."))
        assertEquals("main.dart:12" to "Expected ';' after this.", ProjectInfo.errorSummary("x\n[ +2 ms] lib/main.dart:12:5: Error: Expected ';' after this.\n"))
    }

    // ---- chroot scripts ----
    private fun paths(): BoxPaths {
        val files = Files.createTempDirectory("files").toFile()
        val env = File(files, "env").apply { mkdirs() }
        File(env, "android-sdk/platforms/android-36").mkdirs()
        return BoxPaths(env)
    }

    @Test fun quotingSurvivesTheShell() {
        assertEquals("'a'\\''b'", ChrootScript.q("a'b"))
        assertEquals("''", ChrootScript.q(""))
    }
    @Test fun execScriptMountsRunsAndHandsBack() {
        val p = paths()
        val s = ChrootScript.exec(p, "flutter build apk", File(p.projects, "My App"), mapOf("AB_STORE" to "/k/it's.jks"), true, File(p.scripts, "pid"), File(p.projects, "My App"))
        assertTrue(s.startsWith("#!/system/bin/sh\numask 000\n"))
        for (m in listOf("mount -t proc", "bind /dev ", "bind /dev/pts", "/system", "/apex", "/linkerconfig")) assertTrue(m, s.contains(m))
        for (d in p.shared()) assertTrue(d.path, s.contains(ChrootScript.q(d.path)))
        assertTrue(s.contains("export CI=true")); assertTrue(s.contains("export AB_STORE='/k/it'\\''s.jks'"))
        assertTrue(s.contains("cd '${File(p.projects, "My App").path}'"))
        assertTrue(s.indexOf("flutter build apk") < s.indexOf("chroot \"\$ROOT\""))
        assertTrue(s.contains("chown -R"));  assertTrue(s.contains("rm -f \"\$ROOT/tmp/.ab-run.sh\""))
        assertTrue(s.trimEnd().endsWith("exit \$RC"))
    }
    @Test fun execRejectsBadVariableNames() {
        val p = paths()
        assertThrows(IllegalArgumentException::class.java) { ChrootScript.exec(p, "x", null, mapOf("A B" to "1"), false, null, null) }
    }
    @Test fun pathUsesActiveVersions() {
        val p = paths()
        File(p.flutter, "3.24.0/bin").mkdirs(); File(p.flutter, "3.24.0/bin/flutter").writeText("")
        File(p.dart, "3.5.0/bin").mkdirs(); File(p.dart, "3.5.0/bin/dart").writeText("")
        val s = ChrootScript.exec(p, "dart --version", null, emptyMap(), false, null, null)
        val path = s.lines().first { it.startsWith("export PATH=") }
        assertTrue(path.indexOf("/dart/3.5.0/bin") in 0 until path.indexOf("/flutter/3.24.0/bin"))
    }
    @Test fun removeNeverDeletesWhileMounted() {
        val s = ChrootScript.removeRootfs(paths())
        assertTrue(s.indexOf("umount -l") < s.indexOf("Still mounted"))
        assertTrue(s.indexOf("Still mounted") < s.indexOf("rm -rf"))
        assertTrue(s.contains("exit 3"))
    }
    @Test fun killTreeNamesThePid() = assertTrue(ChrootScript.killTree(123).endsWith("kt 123"))
    @Test fun stubsAndGradleProperties() {
        val p = paths()
        val w = SdkStubs.aapt2Wrapper(p)
        assertTrue(w.startsWith("#!/bin/sh")); assertTrue(w.contains("LD_LIBRARY_PATH=")); assertTrue(w.contains("/usr/bin/aapt2"))
        assertTrue(SdkStubs.aapt2Path(p).path.startsWith(p.sdk().path))
        val g = SdkStubs.gradleProperties(p, 1280, SdkStubs.aapt2Path(p))
        assertTrue(g.contains("-Xmx1280m")); assertTrue(g.contains("org.gradle.daemon=false")); assertTrue(g.contains("aapt2FromMavenOverride=${p.sdk().path}"))
    }
    @Test fun installLogStatus() {
        assertEquals("Downloading git", BoxLog.status("Get:5 http://ports.ubuntu.com/ubuntu-ports noble/main arm64 git arm64 1:2.43 [3,679 kB]"))
        assertEquals("Setting up git", BoxLog.status("Setting up git (1:2.43.0) ..."))
        assertEquals(45, BoxLog.percent("Receiving objects:  45% (1/2)"))
        assertNull(BoxLog.status("")); assertNull(BoxLog.percent("no number"))
    }

    // ---- installed versions on disk ----
    @Test fun activeVersionFallsBackToNewest() {
        val env = Files.createTempDirectory("env").toFile()
        assertNull(FlutterSdk.active(env))
        for (v in listOf("3.24.0", "3.27.1")) { File(env, "flutter/$v/bin").mkdirs(); File(env, "flutter/$v/bin/flutter").writeText("") }
        File(env, "flutter/junk/bin").mkdirs()
        assertEquals(listOf("3.27.1", "3.24.0"), FlutterSdk.installed(env))
        assertEquals("3.27.1", FlutterSdk.active(env))
        FlutterSdk.setActive(env, "3.24.0"); assertEquals("3.24.0", FlutterSdk.active(env))
        File(env, "flutter/3.24.0").deleteRecursively(); assertEquals("3.27.1", FlutterSdk.active(env))
        File(env, "flutter/3.27.1/bin/cache/dart-sdk").mkdirs(); File(env, "flutter/3.27.1/bin/cache/dart-sdk/version").writeText("3.6.0\n")
        assertEquals("3.6.0", FlutterSdk.dartOf(env, "3.27.1"))
        assertEquals("3.5.0", FlutterSdk.dartOf(env, "3.24.0", FlutterSdk.parseReleases(releases)))
    }
    @Test fun dartVersionsOnDisk() {
        val env = Files.createTempDirectory("env").toFile()
        File(env, "dart/3.5.4/bin").mkdirs(); File(env, "dart/3.5.4/bin/dart").writeText("")
        assertEquals(listOf("3.5.4"), DartSdk.installed(env)); assertEquals("3.5.4", DartSdk.active(env))
    }

    // ---- templates, detection, import ----
    @Test fun flutterAndDartTemplates() {
        val f = PlainTemplates.files(PlainTemplates.byLanguage("Flutter")!!, "My App")
        for (k in listOf("pubspec.yaml", "lib/main.dart", "test/widget_test.dart", "analysis_options.yaml", ".gitignore")) assertTrue(k, k in f)
        assertTrue(f["pubspec.yaml"]!!.startsWith("name: my_app\n")); assertTrue(Pubspec.parse(f["pubspec.yaml"]!!).flutter)
        assertTrue(f["test/widget_test.dart"]!!.contains("package:my_app/main.dart"))
        assertTrue(f["lib/main.dart"]!!.contains("Pressed \$_count times"))
        val d = PlainTemplates.files(PlainTemplates.byLanguage("Dart")!!, "Tool")
        assertTrue("bin/main.dart" in d && "lib/tool.dart" in d && "test/tool_test.dart" in d)
        assertFalse(Pubspec.parse(d["pubspec.yaml"]!!).flutter)
        assertEquals("flutter build apk", PlainTemplates.byLanguage("Flutter")!!.run); assertEquals("dart run", PlainTemplates.byLanguage("Dart")!!.run)
    }
    @Test fun detectFlutterBeforeGradle() {
        val names = listOf("pubspec.yaml", "lib/main.dart", "android/settings.gradle", "android/app/build.gradle")
        val d = PlainTemplates.detect(names) { "name: a\ndependencies:\n  flutter:\n    sdk: flutter\n" }!!
        assertEquals("Flutter", d.language); assertEquals("flutter build apk", d.run); assertEquals("lib/main.dart", d.main)
    }
    @Test fun detectFlutterWithoutReadableFile() {
        assertEquals("Flutter", PlainTemplates.detect(listOf("pubspec.yaml", "lib/main.dart", "android/app/src/main/AndroidManifest.xml"))!!.language)
    }
    @Test fun detectDart() {
        val d = PlainTemplates.detect(listOf("pubspec.yaml", "bin/tool.dart", "lib/a.dart")) { "name: tool\nenvironment:\n  sdk: ^3.0.0\n" }!!
        assertEquals("Dart", d.language); assertEquals("dart run", d.run); assertEquals("bin/tool.dart", d.main)
        assertEquals("dart run main.dart", PlainTemplates.detect(listOf("main.dart"))!!.run)
    }
    @Test fun templateIdsStillUnique() = assertEquals(PlainTemplates.all.size, PlainTemplates.all.map { it.id }.toSet().size)

    // ---- backup ----
    @Test fun backupHasFlutterParts() {
        val ids = Backup.parts.map { it.id }
        assertTrue(ids.containsAll(listOf("flutter", "dart", "pub")))
        val a = Files.createTempDirectory("env").toFile(); val b = Files.createTempDirectory("new").toFile()
        fun f(p: String, exec: Boolean = false) = File(a, p).also { it.parentFile.mkdirs(); it.writeText(p); if (exec) it.setExecutable(true) }
        f("flutter/3.24.0/bin/flutter", true); f("flutter/active"); f("dart/3.5.4/bin/dart", true); f("pub-cache/hosted/x.txt")
        f("flutter-gradle/caches/a.jar"); f("flutter-gradle/daemon/log"); f("rootfs/usr/bin/git"); f("gradle-home/caches/b.jar")
        val out = java.io.ByteArrayOutputStream()
        Backup.export(a, ids.toSet(), out)
        Backup.import(b, java.io.ByteArrayInputStream(out.toByteArray()))
        assertTrue(File(b, "flutter/3.24.0/bin/flutter").canExecute()); assertTrue(File(b, "dart/3.5.4/bin/dart").exists())
        assertTrue(File(b, "pub-cache/hosted/x.txt").exists()); assertTrue(File(b, "flutter-gradle/caches/a.jar").exists())
        assertFalse(File(b, "flutter-gradle/daemon").exists()); assertFalse(File(b, "rootfs").exists())
    }

    // ---- editor ----
    @Test fun dartHighlightAndIndent() {
        assertTrue(Syntax.supported("dart")); assertEquals("Dart", Syntax.label("dart")); assertEquals("  ", Syntax.indentUnit("dart")); assertEquals("//", Syntax.lineComment("dart"))
        val src = "/// doc\nclass A extends StatelessWidget { final int x = 0x1F; }\nvar s = '''multi\nline''';\n"
        val toks = Syntax.spans("dart", src)
        fun tokAt(word: String) = toks.lastOrNull { it.start == src.indexOf(word) }?.tok
        assertEquals(SynTok.COMMENT, tokAt("/// doc")); assertEquals(SynTok.KEYWORD, tokAt("class")); assertEquals(SynTok.KEYWORD, tokAt("extends"))
        assertEquals(SynTok.TYPE, tokAt("StatelessWidget")); assertEquals(SynTok.NUMBER, tokAt("0x1F")); assertEquals(SynTok.STRING, tokAt("'''multi"))
        assertEquals(SynTok.KEYWORD, Syntax.spans("dart", "sealed class S {}").first { it.start == 0 }.tok)
    }

    @Test fun flutterQuickFixes() {
        val ctx = FixContext()
        assertEquals("flutter-not-ready", QuickFixes.diagnose("Linux environment is not installed", ctx)?.id)
        assertEquals("Root access was not granted", QuickFixes.diagnose("su: permission denied", ctx)?.title)
        assertEquals("flutter-gen-snapshot", QuickFixes.diagnose("/x/gen_snapshot: cannot execute binary file: Exec format error", ctx)?.id)
        assertEquals("flutter-pub-solve", QuickFixes.diagnose("Because app depends on foo ^9.0.0 which doesn't match any versions, version solving failed.", ctx)?.id)
        assertTrue(QuickFixes.diagnose("Could not find com.x:y:1.0", ctx)?.id == "dependency")
    }

    @Test fun flutterTextsTranslate() {
        assertEquals("Mengunduh Flutter 3.24.0 58%", FlutterTexts.rules.first { it.first.matches("Downloading Flutter 3.24.0 58%") }.let { it.first.replace("Downloading Flutter 3.24.0 58%", it.second) })
        assertEquals("Persiapan", FlutterTexts.exact["Prepare"])
        for (l in FlutterSteps.labels) assertTrue(l, FlutterTexts.exact.containsKey(l) || l == "Dex" || l == "Package and sign")
    }

    @Test fun damagedCacheFix() {
        val log = "* What went wrong:\nExecution failed for task ':app:checkDebugAarMetadata'.\n> Multiple build operations failed.\n" +
            "      Immutable workspace contents have been modified: /data/user/0/dev.appbuilder/files/env/gradle-home/caches/transforms-4/bcf5. These workspace directories are not supposed to be modified"
        val d = QuickFixes.diagnose(log, FixContext())
        assertEquals("damaged-cache", d?.id); assertEquals(FixOp.ClearTransformCache, d?.actions?.single()?.op)
        val calls = ArrayList<String>()
        val host = object : FixHost {
            override fun useGradle(version: String) {}; override fun setCompileSdk(api: Int) {}; override fun openLicense() {}
            override fun retryBuild(extraArgs: List<String>) {}; override fun disableAarCheck() {}; override fun chooseJdk() {}
            override fun setHeapMb(mb: Int) {}; override fun disableKotlinDaemon() {}; override fun openSdk() {}; override fun openConfig() {}; override fun openDeps() {}
            override fun clearTransformCache() { calls += "clear" }
        }
        d!!.actions.single().apply(host); assertEquals(listOf("clear"), calls)
    }

    @Test fun apkPickForSplitBuilds() {
        val names = listOf("app-armeabi-v7a-debug.apk", "app-arm64-v8a-debug.apk", "output-metadata.json", "app-x86_64-debug.apk")
        assertEquals("app-arm64-v8a-debug.apk", ApkPick.choose(names, listOf("arm64-v8a", "armeabi-v7a", "armeabi")))
        assertEquals("app-armeabi-v7a-debug.apk", ApkPick.choose(names, listOf("armeabi-v7a", "armeabi")))
        assertEquals("app-x86_64-debug.apk", ApkPick.choose(names, listOf("x86_64", "x86")))
        // a universal APK wins over split ones; unsigned ones are ignored
        assertEquals("app-universal-debug.apk", ApkPick.choose(names + "app-universal-debug.apk", listOf("arm64-v8a")))
        assertEquals("app-debug.apk", ApkPick.choose(listOf("app-release-unsigned.apk", "app-debug.apk"), listOf("arm64-v8a")))
        assertNull(ApkPick.choose(listOf("output-metadata.json"), listOf("arm64-v8a")))
        assertEquals("x86_64", ApkPick.abiOf("app-x86_64-debug.apk")); assertEquals("x86", ApkPick.abiOf("app-x86-debug.apk")); assertNull(ApkPick.abiOf("app-debug.apk"))
        assertEquals(listOf("app-arm64-v8a-debug.apk", "app-armeabi-v7a-debug.apk", "app-x86_64-debug.apk"), ApkPick.rank(names, listOf("arm64-v8a", "armeabi-v7a")))
        val dir = java.nio.file.Files.createTempDirectory("apk").toFile()
        names.forEach { java.io.File(dir, it).writeText("x") }
        assertEquals("app-arm64-v8a-debug.apk", ApkPick.find(java.io.File(dir, "app-debug.apk"), listOf("arm64-v8a")).name)
        java.io.File(dir, "app-debug.apk").writeText("x"); assertEquals("app-debug.apk", ApkPick.find(java.io.File(dir, "app-debug.apk"), listOf("arm64-v8a")).name)
        assertEquals("nothing.apk", ApkPick.find(java.io.File(dir, "sub/nothing.apk"), listOf("arm64-v8a")).name)
    }

    @Test fun buildOutputsAndAbApk() {
        val root = java.nio.file.Files.createTempDirectory("projs").toFile()
        val proj = java.io.File(root, "unduhin"); val out = java.io.File(proj, "app/build/outputs/apk/debug").apply { mkdirs() }
        java.io.File(out, "app-armeabi-v7a-debug.apk").writeText("a"); java.io.File(out, "app-arm64-v8a-debug.apk").writeText("bb"); java.io.File(out, "output-metadata.json").writeText("{}")
        java.io.File(proj, "app/build/intermediates/x").mkdirs(); java.io.File(proj, "app/build/intermediates/x/skip.apk").writeText("z")
        java.io.File(proj, "app/build/outputs/bundle/release").mkdirs(); java.io.File(proj, "app/build/outputs/bundle/release/app-release.aab").writeText("q")
        val names = BuildOutputs.find(proj).map { it.name }
        assertEquals(listOf("app-arm64-v8a-debug.apk", "app-armeabi-v7a-debug.apk", "app-release.aab"), names)
        assertEquals("unduhin-app-arm64-v8a-debug.apk", BuildOutputs.target(java.io.File("/d"), "unduhin", BuildOutputs.find(proj)[0]).name)
        assertEquals("unduhin-1.apk", BuildOutputs.target(java.io.File("/d"), "unduhin", java.io.File("unduhin-1.apk")).name)
        val dl = java.io.File(root, "dl")
        assertEquals(0, AbCli.apk(emptyList(), root)); assertEquals(0, AbCli.apk(listOf("unduhin"), root)); assertEquals(1, AbCli.apk(listOf("nope"), root)); assertEquals(1, AbCli.apk(listOf("../x"), root))
        assertEquals(0, AbCli.apk(listOf("unduhin", "save"), root, dl)); assertEquals("bb", java.io.File(dl, "unduhin-app-arm64-v8a-debug.apk").readText())
        assertEquals(1, AbCli.apk(listOf("unduhin", "save", "9"), root, dl))
    }
}
