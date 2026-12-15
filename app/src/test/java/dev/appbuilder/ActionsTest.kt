package dev.appbuilder

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

private class Fake2(val replies: MutableList<HttpResp>, val downloads: MutableList<Int> = mutableListOf()) : HttpTransport {
    val calls = ArrayList<List<String?>>()
    override fun request(method: String, url: String, headers: Map<String, String>, body: String?): HttpResp {
        calls += listOf(method, url, body); return replies.removeAt(0)
    }
    override fun download(url: String, headers: Map<String, String>, out: File, onProgress: (Long) -> Unit): Int {
        calls += listOf("DOWNLOAD", url, null); val c = downloads.removeAt(0); if (c in 200..299) out.writeText("data"); return c
    }
}

private const val TOKEN = "ghp_abcdefghijklmnopqrstuvwxyz0123456789"

class ActionsTest {
    private fun api(vararg r: HttpResp, dl: List<Int> = emptyList()) = Fake2(r.toMutableList(), dl.toMutableList()).let { GitHubApi(TOKEN, it) to it }

    @Test fun androidWorkflowWithWrapper() {
        val y = ActionsWorkflow.generate(ActionsWorkflow.Options())
        assertTrue(y.contains("workflow_dispatch:")); assertTrue(y.contains("uses: actions/setup-java@v4")); assertTrue(y.contains("java-version: '17'"))
        assertTrue(y.contains("./gradlew --no-daemon assembleDebug")); assertTrue(y.contains("chmod +x gradlew"))
        assertFalse(y.contains("gradle-version")); assertFalse(y.contains("flutter"))
        assertTrue(y.contains("app/build/outputs/apk/release/*.apk")); assertTrue(y.contains("name: appbuilder-\${{ inputs.variant }}"))
        // the signing init script is the same one the phone uses, indented inside the block
        assertTrue(y.contains("          allprojects {")); assertTrue(y.contains("          APPBUILDER_EOF"))
        for (s in ActionsWorkflow.SECRETS) assertTrue(s, y.contains(s))
    }

    @Test fun androidWorkflowWithoutWrapperUsesGradleVersion() {
        val y = ActionsWorkflow.generate(ActionsWorkflow.Options(hasWrapper = false, gradleVersion = "8.7"))
        assertTrue(y.contains("gradle-version: '8.7'")); assertTrue(y.contains("debug) gradle --no-daemon assembleDebug")); assertFalse(y.contains("chmod +x gradlew"))
        // an odd version string is never written into the file
        assertFalse(ActionsWorkflow.generate(ActionsWorkflow.Options(hasWrapper = false, gradleVersion = "8.7'; rm -rf /")).contains("rm -rf"))
    }

    @Test fun flutterWorkflow() {
        val y = ActionsWorkflow.generate(ActionsWorkflow.Options(flutter = true, flutterVersion = "3.24.0", hasAndroidDir = false, flutterName = "My App"))
        assertTrue(y.contains("subosito/flutter-action@v2")); assertTrue(y.contains("flutter-version: '3.24.0'"))
        assertTrue(y.contains("flutter create --platforms=android --project-name my_app")); assertTrue(y.contains("flutter build appbundle --release"))
        assertTrue(y.contains("build/app/outputs/flutter-apk/*.apk")); assertFalse(y.contains("gradle-version"))
        assertFalse(ActionsWorkflow.generate(ActionsWorkflow.Options(flutter = true, hasAndroidDir = true)).contains("flutter create"))
    }

    @Test fun workflowUpToDate() {
        val o = ActionsWorkflow.Options()
        assertTrue(ActionsWorkflow.upToDate(ActionsWorkflow.generate(o).replace("\n", "\r\n"), o))
        assertFalse(ActionsWorkflow.upToDate(null, o)); assertFalse(ActionsWorkflow.upToDate("name: x", o))
    }

    @Test fun variantInputsAndArtifactNames() {
        assertEquals("debug", ActionsWorkflow.input(BuildVariant.DEBUG)); assertEquals("release-aab", ActionsWorkflow.input(BuildVariant.RELEASE_AAB))
        assertEquals("appbuilder-release-apk", ActionsWorkflow.artifactName(BuildVariant.RELEASE_APK))
    }

    @Test fun dispatchBodyAndMissingWorkflow() {
        val (a, f) = api(HttpResp(204, "", emptyMap()), HttpResp(404, """{"message":"Not Found"}""", emptyMap()))
        a.dispatch("ann/Pixly", ActionsWorkflow.FILE_NAME, "main", mapOf("variant" to "debug"))
        assertEquals("POST", f.calls[0][0]); assertEquals("https://api.github.com/repos/ann/Pixly/actions/workflows/appbuilder.yml/dispatches", f.calls[0][1])
        assertEquals("""{"ref":"main","inputs":{"variant":"debug"}}""", f.calls[0][2])
        try { a.dispatch("ann/Pixly", "appbuilder.yml", "main", emptyMap()); fail() } catch (e: GitHubException) { assertEquals(GhMsg.NO_WORKFLOW, e.msg) }
    }

    @Test fun workflowDispatchTriggerMissing() {
        val (a, _) = api(HttpResp(422, """{"message":"Workflow does not have 'workflow_dispatch' trigger"}""", emptyMap()))
        try { a.dispatch("a/b", "x.yml", "main", emptyMap()); fail() } catch (e: GitHubException) { assertEquals(GhMsg.NO_DISPATCH, e.msg) }
    }

    @Test fun jobsAndArtifactsParse() {
        val jobs = """{"jobs":[{"id":9,"name":"build","status":"in_progress","conclusion":null,"steps":[
            {"name":"Check out","status":"completed","conclusion":"success","number":2,"started_at":"2026-10-29T10:00:00Z","completed_at":"2026-10-29T10:00:04Z"},
            {"name":"Build","status":"in_progress","conclusion":null,"number":5,"started_at":"2026-10-29T10:00:10Z","completed_at":null}]}]}"""
        val arts = """{"artifacts":[{"id":7,"name":"appbuilder-debug","size_in_bytes":4096,"expired":false}]}"""
        val (a, f) = api(HttpResp(200, jobs, emptyMap()), HttpResp(200, arts, emptyMap()))
        val j = a.jobs("a/b", 5)
        assertEquals(1, j.size); assertEquals(4L, j[0].steps[0].seconds); assertNull(j[0].steps[1].seconds); assertEquals("in_progress", j[0].steps[1].status)
        val ar = a.artifacts("a/b", 5)
        assertEquals(7L, ar[0].id); assertEquals(4096L, ar[0].sizeBytes)
        assertEquals("https://api.github.com/repos/a/b/actions/runs/5/jobs?per_page=20", f.calls[0][1])
    }

    @Test fun downloadUsesTransportAndMapsErrors() {
        val dir = File(System.getProperty("java.io.tmpdir"), "ab-act-${System.nanoTime()}").apply { mkdirs() }
        val (a, f) = api(dl = listOf(200, 404, 500))
        val out = File(dir, "a.zip")
        assertEquals(out, a.downloadArtifact("a/b", 7, out)); assertTrue(out.exists())
        assertEquals("DOWNLOAD", f.calls[0][0]); assertEquals("https://api.github.com/repos/a/b/actions/artifacts/7/zip", f.calls[0][1])
        try { a.downloadArtifact("a/b", 7, out); fail() } catch (e: GitHubException) { assertEquals(GhMsg.NOT_FOUND, e.msg) }
        try { a.jobLog("a/b", 3, out); fail() } catch (e: GitHubException) { assertEquals(GhMsg.SERVER, e.msg) }
    }

    private fun run(id: Long, status: String = "queued", c: String? = null) = GhRun(id, "App Builder", status, c, "main", "https://x/$id", "2026-10-29T10:00:00Z")

    @Test fun pickRunAfterDispatch() {
        val runs = listOf(run(5), run(9), run(7))
        assertEquals(9L, ActionsRun.pick(runs, 7)?.id); assertNull(ActionsRun.pick(runs, 9)); assertEquals(9L, ActionsRun.highestId(runs)); assertEquals(0L, ActionsRun.highestId(emptyList()))
        assertEquals("failed", ActionsRun.result(run(1, "completed", "failure"))); assertEquals("cancelled", ActionsRun.result(run(1, "completed", "cancelled")))
        assertEquals("success", ActionsRun.result(run(1, "completed", "success")))
    }

    private fun job(vararg s: Pair<String, String>) = GhJob(1, "build", "in_progress", null, s.mapIndexed { i, (n, st) -> GhStep(i + 1, n, st, if (st == "completed") "success" else null, 3) })

    @Test fun positionFollowsJobSteps() {
        assertEquals(1, ActionsRun.position(run(1, "queued"), emptyList()).first)
        assertEquals(1, ActionsRun.position(run(1, "in_progress"), emptyList()).first)
        val setup = ActionsRun.position(run(1, "in_progress"), listOf(job("Set up job" to "completed", "Check out" to "in_progress", "Build" to "pending")))
        assertEquals(2, setup.first); assertEquals(0.5f, setup.second, 0.001f)
        val build = ActionsRun.position(run(1, "in_progress"), listOf(job("Set up job" to "completed", "Check out" to "completed", "Build" to "in_progress", "Upload app" to "pending")))
        assertEquals(3, build.first)
        assertTrue(RemoteSteps.progress(3, 0.5f) > RemoteSteps.progress(2, 1f) - 0.0001f)
        assertEquals(1f, RemoteSteps.progress(4, 1f), 0.001f)
    }

    @Test fun artifactPickAndStepLog() {
        val l = listOf(GhArtifact(1, "appbuilder-debug", 10, false), GhArtifact(2, "other", 10, false))
        assertEquals(1L, ActionsRun.artifact(l, BuildVariant.DEBUG)?.id); assertNull(ActionsRun.artifact(l, BuildVariant.RELEASE_AAB))
        val log = ActionsRun.stepLog(listOf(job("Check out" to "completed", "Build" to "in_progress")))
        assertTrue(log.contains("[ok] Check out (3 s)")); assertTrue(log.contains("[...] Build"))
    }

    @Test fun zipExtraction() {
        val dir = File(System.getProperty("java.io.tmpdir"), "ab-zip-${System.nanoTime()}").apply { mkdirs() }
        val zip = File(dir, "a.zip")
        ZipOutputStream(zip.outputStream()).use { z ->
            z.putNextEntry(ZipEntry("../evil.apk")); z.write("x".toByteArray()); z.closeEntry()
            z.putNextEntry(ZipEntry("readme.txt")); z.write("x".toByteArray()); z.closeEntry()
            z.putNextEntry(ZipEntry("app-debug.apk")); z.write("APK".toByteArray()); z.closeEntry()
        }
        val out = File(dir, "deep/er/app-debug.apk")
        assertEquals("app-debug.apk", ZipPick.extractFirst(zip, setOf(".apk"), out)); assertEquals("APK", out.readText())
        assertNull(ZipPick.extractFirst(zip, setOf(".aab"), File(dir, "x.aab")))
    }

    @Test fun buildWhereKeys() {
        assertEquals(BuildWhere.GITHUB, BuildWhere.fromKey("github")); assertEquals(BuildWhere.LOCAL, BuildWhere.fromKey(null)); assertEquals(BuildWhere.GITHUB, BuildWhere.fromLabel("GitHub Actions"))
    }

    @Test fun dumpWorkflows() {
        val out = System.getProperty("ab.out") ?: return
        File(out).mkdirs()
        File(out, "android.yml").writeText(ActionsWorkflow.generate(ActionsWorkflow.Options()))
        File(out, "android-nowrapper.yml").writeText(ActionsWorkflow.generate(ActionsWorkflow.Options(hasWrapper = false, gradleVersion = "8.7")))
        File(out, "flutter.yml").writeText(ActionsWorkflow.generate(ActionsWorkflow.Options(flutter = true, flutterVersion = "3.24.0", hasAndroidDir = false)))
    }

    @Test fun githubSecretsFixAndTexts() {
        val d = QuickFixes.diagnose("::error::Add the repository secrets AB_KEYSTORE_BASE64, AB_STORE_PASS, AB_KEY_ALIAS and AB_KEY_PASS to build a release.", FixContext())
        assertEquals("github-secrets", d?.id)
        assertEquals("Persiapan", ActionsTexts.exact["Set up"])
        for (l in RemoteSteps.labels) assertTrue(l, l == "Build" || ActionsTexts.exact.containsKey(l))
        for (m in listOf(ActionsMsg.NO_REPO, ActionsMsg.SIGN_IN, ActionsMsg.DOWNLOADING, ActionsMsg.NO_DISPATCH)) assertTrue(m, ActionsTexts.exact.containsKey(m))
        assertTrue(ActionsTexts.rules.any { it.first.matches(ActionsMsg.runStarted(12)) }); assertTrue(ActionsTexts.rules.any { it.first.matches(ActionsMsg.repoLine("a/b", "main")) })
        assertTrue(ActionsTexts.rules.any { it.first.matches(ActionsMsg.timedOut(75)) })
    }

    @Test fun jobLogLosesTimestampsAndBom() {
        val raw = "\uFEFF2026-10-29T09:33:51.1634129Z Current runner version: '2.338.0'\n2026-10-29T09:33:52.0000000Z ##[group]Run\nplain line"
        assertEquals("Current runner version: '2.338.0'\n##[group]Run\nplain line", ActionsRun.cleanJobLog(raw))
    }

    @Test fun flutterWorkflowFixesUpGeneratedAndroidFolder() {
        val y = ActionsWorkflow.generate(ActionsWorkflow.Options(flutter = true, hasAndroidDir = false, flutterName = "rhefacode"))
        assertTrue(y.contains("--project-name rhefacode")); assertTrue(y.contains("android.permission.INTERNET")); assertTrue(y.contains("dart run flutter_launcher_icons"))
        assertTrue(y.indexOf("flutter create") < y.indexOf("INTERNET")); assertTrue(y.indexOf("INTERNET") < y.indexOf("flutter pub get")); assertTrue(y.indexOf("flutter pub get") < y.indexOf("flutter_launcher_icons"))
        val own = ActionsWorkflow.generate(ActionsWorkflow.Options(flutter = true, hasAndroidDir = true))
        assertFalse(own.contains("INTERNET")); assertFalse(own.contains("flutter_launcher_icons"))
    }
}
