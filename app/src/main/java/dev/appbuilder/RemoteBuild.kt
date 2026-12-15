package dev.appbuilder

import java.io.File

/** What a build on GitHub Actions ended with. [message] is shown when the build did not succeed. */
class RemoteOutcome(val result: String, val message: String = "", val log: String = "")

/** Where the app builds: which GitHub repository, branch and run. Filled in as the build moves on. */
class RemoteTarget(@Volatile var fullName: String = "", @Volatile var runId: Long = 0)

/**
 * Builds a project on GitHub Actions: commit and push the project, start the App Builder workflow, follow it,
 * and download the finished APK or AAB to the same place a local build writes it.
 * Blocking: call it from a background thread. [onUpdate] gets the screen step (0..4), progress inside it, the task text and the log.
 */
class RemoteBuild(
    private val p: Project,
    private val variant: BuildVariant,
    private val api: GitHubApi,
    private val auth: GitAuth,
    private val flutterVersion: String?,
    private val tmpDir: File,
    private val target: RemoteTarget,
    private val cancelled: () -> Boolean,
    private val onUpdate: (step: Int, inStep: Float, task: String, log: String) -> Unit,
) {
    private val log = StringBuilder()
    private var step = 0

    private fun say(line: String) { log.append(line).append('\n') }
    private fun update(inStep: Float, task: String, st: Int = step) { step = st; onUpdate(st, inStep, task, log.takeLast(30_000).toString()) }
    private fun fail(msg: String, result: String = "failed") = RemoteOutcome(result, msg, log.toString())
    private fun blocked(msg: String) = RemoteOutcome("blocked", msg, log.toString())

    fun options(): ActionsWorkflow.Options = ActionsWorkflow.Options(
        flutter = p.flutter,
        hasWrapper = File(p.dir, "gradlew").isFile,
        gradleVersion = if (p.flutter) null else runCatching { Preflight.pickGradle(p.dir).version }.getOrNull(),
        flutterVersion = flutterVersion,
        hasAndroidDir = File(p.dir, "android").isDirectory,
        flutterName = p.name,
    )

    fun run(): RemoteOutcome {
        try {
            if (!GitRepo.isRepo(p.dir)) return blocked(ActionsMsg.NO_REPO)
            val repo = GitRepo.open(p.dir)
            val remote = repo.remotes().let { r -> r.firstOrNull { it.name == "origin" } ?: r.firstOrNull() } ?: return blocked(ActionsMsg.NO_REPO)
            val (owner, name) = GitHubApi.parseRepoUrl(remote.url) ?: return blocked(ActionsMsg.NOT_GITHUB)
            val full = "$owner/$name"
            val branch = repo.currentBranch() ?: return blocked(ActionsMsg.DETACHED)
            target.fullName = full
            say(ActionsMsg.repoLine(full, branch))

            // 1. Upload: the workflow file, a commit with the current files, a push.
            update(0f, ActionsMsg.COMMITTING, 0)
            val opts = options()
            val wf = File(p.dir, ActionsWorkflow.FILE)
            val wfChanged = !ActionsWorkflow.upToDate(wf.takeIf { it.isFile }?.readText(), opts)
            if (wfChanged) { wf.parentFile?.mkdirs(); wf.writeText(ActionsWorkflow.generate(opts)); say(ActionsMsg.WORKFLOW_ADDED) }
            runCatching { GitIgnore.ensure(p.dir) }
            repo.stageAll()
            if (repo.status().staged.isNotEmpty()) {
                val (n, e) = repo.getUser() ?: (auth.user to "${auth.user}@users.noreply.github.com")
                val msg = if (wfChanged && repo.log(1).isEmpty()) "Add project and App Builder workflow" else if (wfChanged) "Add App Builder workflow" else "Build ${variant.label} with App Builder"
                val c = repo.commit(msg, n, e)
                say("Commit ${c.shortId}: $msg")
            }
            if (cancelled()) return fail(ActionsMsg.CANCELLED, "cancelled")
            update(0.3f, ActionsMsg.UPLOADING)
            say(repo.push(auth, remote.name, branch) { what, pct -> update(0.3f + 0.7f * (pct.coerceIn(0, 100) / 100f), "$what $pct%") })
            if (cancelled()) return fail(ActionsMsg.CANCELLED, "cancelled")

            // 2. Start the workflow and find the run it made.
            update(0f, ActionsMsg.STARTING, 1)
            val before = runCatching { ActionsRun.highestId(api.workflowRuns(full, ActionsWorkflow.FILE_NAME, branch)) }.getOrDefault(0L)
            var tries = 0
            while (true) {
                try { api.dispatch(full, ActionsWorkflow.FILE_NAME, branch, mapOf("variant" to ActionsWorkflow.input(variant))); break }
                catch (e: GitHubException) {
                    // A file pushed a moment ago is not always known to GitHub yet.
                    if (e.msg == GhMsg.NO_WORKFLOW && ++tries < 5 && !cancelled()) { sleep(4000); continue }
                    return fail(if (e.msg == GhMsg.NO_WORKFLOW) ActionsMsg.NO_DISPATCH else e.msg)
                }
            }
            var run: GhRun? = null
            for (i in 0 until 30) {
                if (cancelled()) return fail(ActionsMsg.CANCELLED, "cancelled")
                run = ActionsRun.pick(api.workflowRuns(full, ActionsWorkflow.FILE_NAME, branch), before)
                if (run != null) break
                sleep(3000)
            }
            if (run == null) return fail(ActionsMsg.NO_RUN)
            target.runId = run.id
            say(ActionsMsg.runStarted(run.id) + "  " + run.htmlUrl)

            // 3. Follow it.
            var jobs: List<GhJob> = emptyList()
            var polls = 0
            while (true) {
                if (cancelled()) { runCatching { api.cancelRun(full, run!!.id) }; return fail(ActionsMsg.CANCELLED, "cancelled") }
                run = api.getRun(full, run!!.id)
                jobs = runCatching { api.jobs(full, run!!.id) }.getOrDefault(jobs)
                val (st, inStep) = ActionsRun.position(run, jobs)
                val cur = jobs.flatMap { it.steps }.firstOrNull { it.status == "in_progress" }?.name
                val shown = cur ?: if (st == 1) ActionsMsg.WAITING_RUNNER else RemoteSteps.labels[st]
                if (ActionsRun.finished(run)) break
                step = st
                onUpdate(st, inStep, shown, (log.toString() + ActionsRun.stepLog(jobs)).takeLast(30_000))
                if (++polls > 900) return fail(ActionsMsg.timedOut(75))
                sleep(5000)
            }
            say(ActionsRun.stepLog(jobs))
            val result = ActionsRun.result(run!!)

            // 4. The job log has the real compiler messages; the screen parses errors from it like from a local build.
            jobs.lastOrNull()?.let { j ->
                runCatching {
                    val f = File(tmpDir, "job-${j.id}.log")
                    api.jobLog(full, j.id, f)
                    val text = ActionsRun.cleanJobLog(f.readText())
                    f.delete()
                    say("\n--- GitHub job log ---"); say(text.takeLast(1_500_000))
                }
            }
            if (result != "success") {
                return RemoteOutcome(result, if (result == "cancelled") ActionsMsg.CANCELLED else "", log.toString())
            }

            // 5. Download the app.
            update(0f, ActionsMsg.DOWNLOADING, 4)
            val art = ActionsRun.artifact(api.artifacts(full, run.id), variant) ?: return fail(ActionsMsg.NO_ARTIFACT)
            if (art.expired) return fail(ActionsMsg.EXPIRED)
            tmpDir.mkdirs()
            val zip = File(tmpDir, "artifact-${art.id}.zip")
            api.downloadArtifact(full, art.id, zip) { got -> update(if (art.sizeBytes > 0) (got.toFloat() / art.sizeBytes).coerceIn(0f, 1f) else 0.5f, ActionsMsg.DOWNLOADING) }
            val ext = if (variant == BuildVariant.RELEASE_AAB) ".aab" else ".apk"
            val picked = ZipPick.extractFirst(zip, setOf(ext), p.output(variant))
            zip.delete()
            if (picked == null) return fail(ActionsMsg.BAD_ZIP)
            say("Saved $picked")
            return RemoteOutcome("success", "", log.toString())
        } catch (e: GitHubException) {
            say(e.msg); return fail(e.msg)
        } catch (e: GitException) {
            say(e.msg); return fail(e.msg)
        } catch (e: InterruptedException) {
            return fail(ActionsMsg.CANCELLED, "cancelled")
        } catch (e: Exception) {
            val m = e.message ?: e.javaClass.simpleName
            say(m); return fail(m)
        }
    }

    private fun sleep(ms: Long) {
        // Wake up early when the person presses Stop.
        var left = ms
        while (left > 0 && !cancelled()) { Thread.sleep(minOf(left, 250)); left -= 250 }
    }

}

/** Facts about the GitHub repository of a project, for the screens. */
object ActionsRepo {
    /** "owner/name" of the GitHub remote, or null when the project is not on GitHub. */
    fun fullName(dir: File): String? = runCatching {
        if (!GitRepo.isRepo(dir)) return null
        val r = GitRepo.open(dir).remotes()
        val remote = r.firstOrNull { it.name == "origin" } ?: r.firstOrNull() ?: return null
        GitHubApi.parseRepoUrl(remote.url)?.let { "${it.first}/${it.second}" }
    }.getOrNull()

    fun secretsUrl(full: String) = "https://github.com/$full/settings/secrets/actions"
    fun actionsUrl(full: String) = "https://github.com/$full/actions"
}
