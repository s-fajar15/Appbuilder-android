package dev.appbuilder

import java.io.File
import java.util.zip.ZipInputStream

/** Every user-facing English message of a build on GitHub Actions. Translations live in [ActionsTexts]. */
object ActionsMsg {
    const val SIGN_IN = "Sign in to GitHub in Settings to build with GitHub Actions."
    const val NO_REPO = "This project is not on GitHub yet. Publish it first (project menu > Git, or Settings > GitHub)."
    const val NOT_GITHUB = "The remote of this project is not a GitHub repository."
    const val DETACHED = "Switch to a branch first. GitHub Actions builds a branch."
    const val UPLOADING = "Uploading the project"
    const val COMMITTING = "Saving your changes in a commit"
    const val WAITING_RUNNER = "Waiting for a GitHub runner"
    const val STARTING = "Starting on GitHub"
    const val DOWNLOADING = "Downloading the app"
    const val NO_RUN = "GitHub did not start the build. Open the Actions tab of the repository to see why."
    const val NO_ARTIFACT = "The build finished but produced no app file."
    const val EXPIRED = "The app file has expired on GitHub. Build again."
    const val BAD_ZIP = "The downloaded app file could not be opened."
    const val SECRETS_HINT = "A release build needs these repository secrets: AB_KEYSTORE_BASE64, AB_STORE_PASS, AB_KEY_ALIAS, AB_KEY_PASS."
    const val NO_DISPATCH = "GitHub cannot start this workflow yet. Push the workflow file to the default branch of the repository, then try again."
    const val CANCELLED = "Cancelled"
    const val WORKFLOW_ADDED = "Added the App Builder workflow file"
    fun timedOut(min: Int) = "GitHub is taking longer than $min minutes. The build keeps running on GitHub."
    fun runStarted(n: Long) = "GitHub run #$n"
    fun repoLine(full: String, branch: String) = "Building $branch of $full on GitHub"
}

/** Looks of the five steps shown while a GitHub build runs. */
object RemoteSteps {
    val labels = listOf("Upload", "Queue", "Set up", "Build", "Download")

    /** The step of the screen a GitHub job step belongs to. [name] is a step name of the generated workflow. */
    fun classify(name: String): Int = when {
        name.startsWith("Build") || name.startsWith("Upload app") -> 3
        name.startsWith("Complete job") || name.startsWith("Post ") -> 3
        else -> 2
    }

    /** 0..1 over the five steps; [inStep] is how far the current step is (0..1). */
    fun progress(step: Int, inStep: Float): Float {
        val edges = floatArrayOf(0f, 0.10f, 0.16f, 0.34f, 0.92f, 1f)
        val s = step.coerceIn(0, 4)
        return edges[s] + (edges[s + 1] - edges[s]) * inStep.coerceIn(0f, 1f)
    }

    /** "Set up JDK (4 s)" style line for the build log. */
    fun stepLine(name: String, status: String, conclusion: String?, seconds: Long?): String {
        val mark = when {
            status != "completed" -> if (status == "in_progress") "..." else "-"
            conclusion == "success" -> "ok"
            conclusion == "skipped" -> "skipped"
            else -> conclusion ?: "?"
        }
        return "[$mark] $name" + if (seconds != null && status == "completed" && conclusion != "skipped") " (${seconds} s)" else ""
    }
}

/** Where a project's build runs. Stored per project. */
enum class BuildWhere(val label: String, val key: String) {
    LOCAL("This phone", "local"), GITHUB("GitHub Actions", "github");

    companion object {
        fun fromKey(k: String?): BuildWhere = values().firstOrNull { it.key == k } ?: LOCAL
        fun fromLabel(l: String): BuildWhere = values().firstOrNull { it.label == l } ?: LOCAL
    }
}

object ActionsWorkflow {
    const val FILE = ".github/workflows/appbuilder.yml"
    const val NAME = "App Builder"
    const val FILE_NAME = "appbuilder.yml"
    val SECRETS = listOf("AB_KEYSTORE_BASE64", "AB_STORE_PASS", "AB_KEY_ALIAS", "AB_KEY_PASS")

    /** The `variant` input of the workflow for a build variant. */
    fun input(v: BuildVariant): String = when (v) {
        BuildVariant.DEBUG -> "debug"
        BuildVariant.RELEASE_APK -> "release-apk"
        BuildVariant.RELEASE_AAB -> "release-aab"
    }

    fun artifactName(v: BuildVariant) = "appbuilder-${input(v)}"

    class Options(
        val flutter: Boolean = false,
        val javaVersion: Int = 17,
        /** Android: the project has gradlew; otherwise Gradle [gradleVersion] is installed on the runner. */
        val hasWrapper: Boolean = true,
        val gradleVersion: String? = null,
        val flutterVersion: String? = null,
        val hasAndroidDir: Boolean = true,
        val flutterName: String = "app",
    )

    private val versionOk = Regex("^\\d+(\\.\\d+){1,2}([-+][A-Za-z0-9.]+)?$")

    private fun indent(text: String, n: Int): String = text.trimEnd('\n').lines().joinToString("\n") { if (it.isBlank()) "" else " ".repeat(n) + it }

    fun generate(o: Options): String {
        val sb = StringBuilder()
        fun line(s: String = "") { sb.append(s).append('\n') }
        line("# Made by App Builder. Run it from the app (Build > GitHub Actions) or from the Actions tab.")
        line("name: $NAME")
        line("on:")
        line("  workflow_dispatch:")
        line("    inputs:")
        line("      variant:")
        line("        description: What to build")
        line("        required: true")
        line("        default: debug")
        line("        type: choice")
        line("        options:")
        line("          - debug")
        line("          - release-apk")
        line("          - release-aab")
        line("jobs:")
        line("  build:")
        line("    runs-on: ubuntu-latest")
        line("    timeout-minutes: 60")
        line("    steps:")
        line("      - name: Check out")
        line("        uses: actions/checkout@v4")
        line("      - name: Set up JDK")
        line("        uses: actions/setup-java@v4")
        line("        with:")
        line("          distribution: temurin")
        line("          java-version: '${o.javaVersion}'")
        if (o.flutter) {
            line("      - name: Set up Flutter")
            line("        uses: subosito/flutter-action@v2")
            line("        with:")
            line("          channel: stable")
            o.flutterVersion?.takeIf { versionOk.matches(it) }?.let { line("          flutter-version: '$it'") }
            line("          cache: true")
        } else {
            line("      - name: Set up Gradle")
            line("        uses: gradle/actions/setup-gradle@v4")
            if (!o.hasWrapper) o.gradleVersion?.takeIf { versionOk.matches(it) }?.let {
                line("        with:")
                line("          gradle-version: '$it'")
            }
        }
        line("      - name: Set up signing")
        line("        if: inputs.variant != 'debug'")
        line("        env:")
        line("          KEYSTORE_BASE64: \${{ secrets.AB_KEYSTORE_BASE64 }}")
        line("        run: |")
        line("          if [ -z \"\$KEYSTORE_BASE64\" ]; then")
        line("            echo \"::error::Add the repository secrets AB_KEYSTORE_BASE64, AB_STORE_PASS, AB_KEY_ALIAS and AB_KEY_PASS to build a release.\"")
        line("            exit 1")
        line("          fi")
        line("          echo \"\$KEYSTORE_BASE64\" | base64 -d > \"\$RUNNER_TEMP/release.jks\"")
        line("          mkdir -p \"\$HOME/.gradle/init.d\"")
        line("          cat > \"\$HOME/.gradle/init.d/appbuilder-signing.gradle\" <<'APPBUILDER_EOF'")
        line(indent(GradleInit.SIGNING, 10))
        line("          APPBUILDER_EOF")
        line("      - name: Build")
        line("        env:")
        line("          VARIANT: \${{ inputs.variant }}")
        line("          AB_STORE: \${{ runner.temp }}/release.jks")
        line("          AB_STORE_PASS: \${{ secrets.AB_STORE_PASS }}")
        line("          AB_KEY_ALIAS: \${{ secrets.AB_KEY_ALIAS }}")
        line("          AB_KEY_PASS: \${{ secrets.AB_KEY_PASS }}")
        line("        run: |")
        line("          if [ \"\$VARIANT\" = debug ]; then unset AB_STORE; fi")
        if (o.flutter) {
            if (!o.hasAndroidDir) {
                line("          flutter create --platforms=android --project-name ${Pubspec.packageName(o.flutterName)} --org com.example .")
                // flutter create allows internet only in debug builds; most apps need it in release too.
                line("          M=android/app/src/main/AndroidManifest.xml")
                line("          grep -q 'android.permission.INTERNET' \"\$M\" || sed -i 's#<application#<uses-permission android:name=\"android.permission.INTERNET\"/>\\n    <application#' \"\$M\"")
            }
            line("          flutter pub get")
            if (!o.hasAndroidDir) {
                // The launcher icon is made from the project's own images, when the project asks for it.
                line("          if grep -q '^flutter_launcher_icons:' pubspec.yaml; then dart run flutter_launcher_icons || echo 'Icon generation skipped'; fi")
            }
            line("          case \"\$VARIANT\" in")
            line("            debug) flutter build apk --debug ;;")
            line("            release-apk) flutter build apk --release ;;")
            line("            release-aab) flutter build appbundle --release ;;")
            line("          esac")
        } else {
            val gradle = if (o.hasWrapper) "./gradlew" else "gradle"
            if (o.hasWrapper) line("          chmod +x gradlew")
            line("          case \"\$VARIANT\" in")
            line("            debug) $gradle --no-daemon assembleDebug ;;")
            line("            release-apk) $gradle --no-daemon assembleRelease ;;")
            line("            release-aab) $gradle --no-daemon bundleRelease ;;")
            line("          esac")
        }
        line("      - name: Upload app")
        line("        uses: actions/upload-artifact@v4")
        line("        with:")
        line("          name: appbuilder-\${{ inputs.variant }}")
        line("          if-no-files-found: error")
        line("          retention-days: 7")
        line("          path: |")
        if (o.flutter) {
            line("            build/app/outputs/flutter-apk/*.apk")
            line("            build/app/outputs/bundle/release/*.aab")
        } else {
            line("            app/build/outputs/apk/debug/*.apk")
            line("            app/build/outputs/apk/release/*.apk")
            line("            app/build/outputs/bundle/release/*.aab")
        }
        return sb.toString()
    }

    /** True when the file in the project is the one this app would write now (so it needs no new commit). */
    fun upToDate(current: String?, o: Options): Boolean = current != null && current.replace("\r\n", "\n") == generate(o)
}

data class GhStep(val number: Int, val name: String, val status: String, val conclusion: String?, val seconds: Long?)
data class GhJob(val id: Long, val name: String, val status: String, val conclusion: String?, val steps: List<GhStep>)
data class GhArtifact(val id: Long, val name: String, val sizeBytes: Long, val expired: Boolean)

/** Choosing and following the run a dispatch started. Pure, so it is tested on the JVM. */
object ActionsRun {
    /** The run started by our dispatch: the newest one that did not exist before it. */
    fun pick(runs: List<GhRun>, beforeId: Long): GhRun? = runs.filter { it.id > beforeId }.maxByOrNull { it.id }

    fun highestId(runs: List<GhRun>): Long = runs.maxOfOrNull { it.id } ?: 0L

    fun finished(run: GhRun) = run.status == "completed"

    fun result(run: GhRun): String = when (run.conclusion) {
        "success" -> "success"
        "cancelled" -> "cancelled"
        else -> "failed"
    }

    /** Screen step (1..3) and the fraction inside it, from the jobs of a run. */
    fun position(run: GhRun?, jobs: List<GhJob>): Pair<Int, Float> {
        if (run == null || run.status == "queued" || run.status == "waiting" || run.status == "pending") return 1 to 0.5f
        val steps = jobs.flatMap { it.steps }
        if (steps.isEmpty()) return 1 to 1f
        val cur = steps.firstOrNull { it.status == "in_progress" } ?: steps.firstOrNull { it.status != "completed" }
        val done = steps.count { it.status == "completed" }
        val at = cur?.let { RemoteSteps.classify(it.name) } ?: 3
        val group = steps.filter { RemoteSteps.classify(it.name) == at }
        val inGroup = group.count { it.status == "completed" }
        return at to (if (group.isEmpty()) done.toFloat() / steps.size else inGroup.toFloat() / group.size)
    }

    /** The artifact of the build we asked for. */
    fun artifact(list: List<GhArtifact>, v: BuildVariant): GhArtifact? =
        list.firstOrNull { it.name == ActionsWorkflow.artifactName(v) }

    private val stamp = Regex("^[\\uFEFF\\u200B]*\\d{4}-\\d\\d-\\d\\dT[\\d:.]+Z ?")

    /** A GitHub job log without the timestamp (and the invisible byte-order mark) in front of every line. */
    fun cleanJobLog(text: String): String = text.lineSequence().joinToString("\n") { it.replace(stamp, "") }

    /** Log lines of all steps, finished or running: what the screen shows while GitHub works. */
    fun stepLog(jobs: List<GhJob>): String = jobs.joinToString("\n") { j ->
        (listOf("== ${j.name} (${j.status})") + j.steps.map { RemoteSteps.stepLine(it.name, it.status, it.conclusion, it.seconds) }).joinToString("\n")
    }
}

object ZipPick {
    /** Writes the first entry whose name ends with one of [exts] to [out] and returns its name. Entries with ".." are ignored. */
    fun extractFirst(zip: File, exts: Set<String>, out: File): String? {
        ZipInputStream(zip.inputStream().buffered()).use { z ->
            while (true) {
                val e = z.nextEntry ?: return null
                val n = e.name
                if (e.isDirectory || n.contains("..")) continue
                if (exts.any { n.endsWith(it, ignoreCase = true) }) {
                    out.parentFile?.mkdirs()
                    val tmp = File(out.path + ".part")
                    tmp.outputStream().use { z.copyTo(it) }
                    if (out.exists()) out.delete()
                    if (!tmp.renameTo(out)) { tmp.copyTo(out, overwrite = true); tmp.delete() }
                    return n
                }
            }
        }
    }
}
