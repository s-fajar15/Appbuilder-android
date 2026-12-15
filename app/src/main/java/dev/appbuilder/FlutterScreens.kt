package dev.appbuilder

import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** A toolchain whose progress goes to the same status line (and notification) as every other install. */
private fun toolbox(env: BuildEnvironment, key: String, label: String): FlutterToolchain {
    val say = { m: String -> EnvStatus.set(key, m) }
    val prov = Provisioner(env.root, say) { pct, _, _ -> if (pct >= 0) EnvStatus.set(key, "Downloading $label $pct%") }
    return FlutterToolchain(prov, say)
}

/**
 * Toolchain screen part for Flutter and Dart: the Linux environment they run in (a chroot, needs root),
 * the installed SDK versions (tap one to make it active) and the version lists.
 */
@Composable
fun FlutterSection(env: BuildEnvironment, refresh: Int, onChanged: () -> Unit, onTerminal: (String?) -> Unit) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val msgs by EnvStatus.messages.collectAsState()
    var linuxMenu by remember { mutableStateOf(false) }
    var confirmLinux by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<Installed?>(null) }
    var manageFor by remember { mutableStateOf<String?>(null) }
    var local by remember { mutableIntStateOf(0) }

    val scan by produceState<Triple<Boolean, List<Installed>, List<Installed>>?>(null, refresh, local, msgs.isEmpty()) {
        value = withContext(Dispatchers.IO) {
            val sz: (File) -> Long = { StorageUtil.dirSize(it) }
            val fa = FlutterSdk.active(env.root); val da = DartSdk.active(env.root)
            val ready = File(env.root, "rootfs/.ab-ready").exists()
            Triple(
                ready,
                FlutterSdk.installed(env.root).map { Installed("flutter", it, "Flutter $it", sz(File(env.root, "flutter/$it")), it == fa) },
                DartSdk.installed(env.root).map { Installed("dart", it, "Dart $it", sz(File(env.root, "dart/$it")), it == da) },
            )
        }
    }
    val ready = scan?.first == true
    val none = if (scan == null) "Scanning…" else "Not installed"
    val linuxBusy = msgs["linux"]

    fun work(key: String, label: String, block: (FlutterToolchain) -> Unit) {
        scope.launch {
            withContext(Dispatchers.IO) { env.runSafely(key) { block(toolbox(env, key, label)) } }
            local++; onChanged()
        }
    }

    SectionHead("Flutter and Dart", "arm64 · chroot")
    Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().card()) {
        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).tap({ if (linuxBusy == null || linuxBusy.startsWith("Failed")) linuxMenu = true }, "Linux environment").padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Txt("Linux environment", T.body)
                Txt("Ubuntu ARM64 · needs root", T.secondary, p.secondary)
            }
            Txt(linuxBusy ?: if (scan == null) "…" else if (ready) "Ready" else "Not installed", T.secondary, if (linuxBusy?.startsWith("Failed") == true) p.error else p.secondary)
        }
    }
    SectionHead("Flutter SDK", if (scan == null) "…" else "${scan!!.second.size} installed")
    VersionRows(
        scan?.second.orEmpty(), none, { removing = it }, { onTerminal(if (ready) "ab install flutter " else null) },
        onPick = { v -> if (!v.active) scope.launch { withContext(Dispatchers.IO) { runCatching { FlutterSdk.setActive(env.root, v.id) } }; local++ } },
    )
    SectionHead("Dart SDK", if (scan == null) "…" else "${scan!!.third.size} installed")
    VersionRows(
        scan?.third.orEmpty(), none, { removing = it }, { onTerminal(if (ready) "ab install dart " else null) },
        onPick = { v -> if (!v.active) scope.launch { withContext(Dispatchers.IO) { runCatching { DartSdk.setActive(env.root, v.id) } }; local++ } },
    )
    Spacer(Modifier.height(12.dp))
    Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().card()) {
        listOf("flutter" to "Flutter versions", "dart" to "Dart versions").forEachIndexed { i, (k, label) ->
            Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).tap({ manageFor = k }, label).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Txt(label, T.body, modifier = Modifier.weight(1f))
                Ico(I.chevron, tint = p.secondary, size = 18.dp)
            }
            if (i == 0) Divider()
        }
    }

    if (linuxMenu) Sheet({ linuxMenu = false }) {
        Txt("Linux environment", T.section, modifier = Modifier.padding(20.dp))
        Txt(
            if (ready) "Flutter and Dart run inside this Ubuntu ARM64 filesystem, started with root (chroot)."
            else "Flutter and Dart are Linux programs. They run inside an Ubuntu ARM64 filesystem on your phone, started with root (chroot). Setting it up downloads about 400 MB.",
            T.body, p.secondary, Modifier.padding(horizontal = 20.dp),
        )
        Spacer(Modifier.height(8.dp))
        if (!ready) {
            SheetItem("Install") { linuxMenu = false; work("linux", "Linux") { it.installLinux() } }
            SheetItem("Install in terminal", icon = I.terminal) { linuxMenu = false; onTerminal("ab install linux") }
        } else {
            SheetItem("Open Linux terminal", icon = I.terminal) { linuxMenu = false; onTerminal("ab box") }
            SheetItem("Stop mounts") {
                linuxMenu = false
                work("linux", "Linux") { it.unmountAll() }
            }
            SheetItem("Remove", danger = true) { linuxMenu = false; confirmLinux = true }
        }
    }
    if (confirmLinux) Sheet({ confirmLinux = false }) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Txt("Remove the Linux environment?", T.section)
            Txt("This deletes the Ubuntu filesystem. Flutter and Dart SDKs stay, but cannot run until Linux is installed again.", T.body, p.secondary)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Btn("Cancel", { confirmLinux = false }, Modifier.weight(1f), solid = false)
                Btn("Remove", { confirmLinux = false; work("linux", "Linux") { it.removeLinux() } }, Modifier.weight(1f), danger = true)
            }
        }
    }
    removing?.let { v ->
        Sheet({ removing = null }) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Txt("Remove ${v.label}?", T.section)
                Txt("This deletes ${StorageUtil.format(v.sizeBytes)} from this device.", T.body, p.secondary)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Btn("Cancel", { removing = null }, Modifier.weight(1f), solid = false)
                    Btn("Remove", {
                        removing = null
                        scope.launch {
                            val r = withContext(Dispatchers.IO) { runCatching { toolbox(env, "${v.kind}-${v.id}", v.label).remove(v.kind, v.id) } }
                            r.exceptionOrNull()?.let { Toast.makeText(ctx, tr("Failed: ${it.message}"), Toast.LENGTH_LONG).show() }
                            local++; onChanged()
                        }
                    }, Modifier.weight(1f), danger = true)
                }
            }
        }
    }
    manageFor?.let { k -> FlutterVersionManager(env, k, ready, { manageFor = null; local++; onChanged() }, { cmd -> manageFor = null; onTerminal(cmd) }) }
}

/** Every Flutter or Dart version, installed ones marked; tap one to install, use or remove it. Same shape as the Gradle list. */
@Composable
fun FlutterVersionManager(env: BuildEnvironment, kind: String, linuxReady: Boolean, onClose: () -> Unit, onTerminal: (String) -> Unit) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val msgs by EnvStatus.messages.collectAsState()
    var tick by remember { mutableIntStateOf(0) }
    var action by remember { mutableStateOf<PkgEntry?>(null) }
    val name = if (kind == "flutter") "Flutter" else "Dart"
    val list by produceState<PkgList?>(null, kind, tick) {
        value = withContext(Dispatchers.IO) {
            val box = FlutterToolchain(Provisioner(env.root))
            val all = box.available(kind)
            val online = all.any { !it.second } || all.isEmpty()
            PkgList(all.map { (v, inst, mb) -> PkgEntry(v, v, inst, mb) }, offline = !online)
        }
    }
    fun key(e: PkgEntry) = "$kind-${e.id}"

    fun install(e: PkgEntry) {
        if (!linuxReady) { Toast.makeText(ctx, tr("Set up the Linux environment first"), Toast.LENGTH_LONG).show(); return }
        scope.launch {
            withContext(Dispatchers.IO) {
                env.runSafely(key(e)) {
                    val box = toolbox(env, key(e), "$name ${e.id}")
                    if (kind == "flutter") box.installFlutter(e.id) else box.installDart(e.id)
                }
            }
            tick++
        }
    }

    Sheet(onClose) {
        Txt("$name versions", T.section, modifier = Modifier.padding(20.dp))
        list?.takeIf { it.entries.isNotEmpty() }?.let { l0 ->
            val newest = l0.entries.first()
            Txt("Installed: ${l0.entries.count { it.installed }}", T.secondary, p.secondary, Modifier.padding(horizontal = 20.dp))
            Spacer(Modifier.height(10.dp))
            Box(Modifier.padding(horizontal = 20.dp)) {
                if (newest.installed) Txt("Latest installed", T.secondary, p.secondary)
                else Btn("Install latest ${newest.label}", { install(newest) }, Modifier.fillMaxWidth(), icon = I.download, accent = true)
            }
            Spacer(Modifier.height(10.dp))
        }
        Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
            val l = list
            if (l == null) Txt("Loading...", T.body, p.secondary, Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
            else {
                if (l.offline) Txt("Offline: showing installed versions only.", T.secondary, p.secondary, Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
                l.entries.forEach { e ->
                    val busy = msgs[key(e)]
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 52.dp)
                            .tap({ if (busy == null || busy.startsWith("Failed")) action = e }, e.label).padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Txt(e.label, T.body, modifier = Modifier.weight(1f))
                        Txt(busy ?: if (e.installed) "Installed" else "", T.secondary, if (busy?.startsWith("Failed") == true) p.error else p.secondary)
                    }
                    Divider()
                }
            }
        }
    }
    action?.let { e ->
        Sheet({ action = null }) {
            Txt("$name ${e.label}", T.section, modifier = Modifier.padding(20.dp))
            if (e.installed) {
                SheetItem("Use this version") {
                    action = null
                    scope.launch { withContext(Dispatchers.IO) { runCatching { FlutterToolchain(Provisioner(env.root)).use(kind, e.id) } }; tick++ }
                }
                SheetItem("Remove", danger = true) {
                    action = null
                    scope.launch { withContext(Dispatchers.IO) { runCatching { FlutterToolchain(Provisioner(env.root)).remove(kind, e.id) } }; tick++ }
                }
            } else {
                SheetItem("Install") { action = null; install(e) }
                SheetItem("Install in terminal", icon = I.terminal) { action = null; onTerminal("ab install $kind ${e.id}") }
            }
        }
    }
}
