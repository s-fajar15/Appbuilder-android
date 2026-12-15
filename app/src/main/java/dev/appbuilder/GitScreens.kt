package dev.appbuilder

import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun kindMark(k: ChangeKind) = when (k) {
    ChangeKind.ADDED -> "A"; ChangeKind.MODIFIED -> "M"; ChangeKind.DELETED -> "D"
    ChangeKind.UNTRACKED -> "?"; ChangeKind.RENAMED -> "R"; ChangeKind.CONFLICT -> "!"
}

@Composable
private fun DiffText(diff: String) {
    val p = LocalPalette.current
    if (diff.isBlank()) { Txt("No changes", T.body, p.secondary); return }
    Column(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
        diff.lines().take(2500).forEach { l ->
            val c = when {
                l.startsWith("+") && !l.startsWith("+++") -> p.success
                l.startsWith("-") && !l.startsWith("---") -> p.error
                l.startsWith("@@") -> p.secondary
                else -> p.ink
            }
            androidx.compose.foundation.text.BasicText(l.ifEmpty { " " }, style = T.code.copy(fontSize = 11.sp, color = c), softWrap = false)
        }
    }
}

/** Git for one project: changes, history, branches, remotes. Every repo call runs off the main thread. */
@Composable
fun GitScreen(project: Project, onBack: () -> Unit, onOpenGitHub: () -> Unit) {
    val ctx = LocalContext.current
    val p = LocalPalette.current
    val scope = rememberCoroutineScope()
    val session = remember { GitHubSession(ctx) }
    var tick by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf<String?>(null) }
    var tab by remember { mutableStateOf("Changes") }
    var message by remember { mutableStateOf("") }
    var amend by remember { mutableStateOf(false) }
    var diff by remember { mutableStateOf<Pair<String, String>?>(null) }
    var discard by remember { mutableStateOf<String?>(null) }
    var branchSheet by remember { mutableStateOf<GitBranch?>(null) }
    var newBranch by remember { mutableStateOf(false) }
    var addRemote by remember { mutableStateOf(false) }
    var ignoreEdit by remember { mutableStateOf<String?>(null) }
    var commitView by remember { mutableStateOf<GitCommit?>(null) }
    val isRepo = remember(tick) { GitRepo.isRepo(project.dir) }

    class Snap(val status: GitStatus, val log: List<GitCommit>, val branches: List<GitBranch>, val remotes: List<GitRemote>, val user: Pair<String, String>?)
    val snap by produceState<Snap?>(null, tick, isRepo) {
        value = if (!isRepo) null else withContext(Dispatchers.IO) {
            runCatching { GitRepo.open(project.dir).let { Snap(it.status(), runCatching { it.log(60) }.getOrDefault(emptyList()), it.branches(), it.remotes(), it.getUser()) } }.getOrNull()
        }
    }
    var name by remember(snap) { mutableStateOf(snap?.user?.first ?: "") }
    var email by remember(snap) { mutableStateOf(snap?.user?.second ?: "") }

    fun work(label: String, block: () -> String?) {
        if (busy != null) return
        busy = label
        scope.launch {
            val res = withContext(Dispatchers.IO) { try { block() } catch (e: GitException) { e.msg } catch (e: Exception) { GitMsg.generic(e.message ?: e.toString()) } }
            busy = null; tick++
            if (!res.isNullOrBlank()) Toast.makeText(ctx, tr(res), Toast.LENGTH_LONG).show()
        }
    }
    fun repo() = GitRepo.open(project.dir)
    val progress: (String, Int) -> Unit = { m, _ -> busy = m }

    Column(Modifier.fillMaxSize()) {
        TopBar("Git", project.name, onBack = onBack, actions = { IconBtn(I.more, "More", { ignoreEdit = GitIgnore.read(project.dir) }) })
        if (!isRepo) {
            Column(Modifier.weight(1f).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Txt("Not a Git repository", T.title.copy(fontSize = 26.sp))
                Txt("This project is not a Git repository yet.", T.body, p.secondary)
                Btn("Init repository", {
                    work("Init repository") { GitIgnore.ensure(project.dir); GitRepo.init(project.dir); null }
                }, Modifier.fillMaxWidth(), accent = true, enabled = busy == null)
            }
        } else {
            val s = snap
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier.weight(1f).height(44.dp).card().padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Ico(I.branch, size = 20.dp)
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Txt(if (s == null) "…" else if (s.status.detached) "Detached HEAD" else s.status.branch ?: "?", T.code.copy(fontSize = 13.sp), maxLines = 1)
                            if (s?.status?.upstream != null) Txt(s.status.upstream, T.code.copy(fontSize = 10.sp), p.secondary, maxLines = 1)
                        }
                    }
                    Spacer(Modifier.width(4.dp))
                    IconBtn(I.fetch, "Fetch", { work("Fetching...") { repo().fetch(session.auth(), progress) } }, enabled = busy == null)
                    BadgeBox(s?.status?.behind ?: 0) { IconBtn(I.pull, "Pull", { work("Pulling...") { repo().pull(session.auth(), progress) } }, enabled = busy == null) }
                    BadgeBox(s?.status?.ahead ?: 0) {
                        IconBtn(I.push, "Push", {
                            if (session.auth() == null && s?.remotes?.any { it.url.startsWith("https://") } == true) Toast.makeText(ctx, tr("Sign in to GitHub in Settings to push."), Toast.LENGTH_LONG).show()
                            else work("Push") { repo().push(session.auth(), onProgress = progress) }
                        }, enabled = busy == null)
                    }
                }
                busy?.let { Txt(it, T.secondary, p.secondary) }
                if (s?.remotes?.isEmpty() == true && session.signedIn) Btn("Publish to GitHub", onOpenGitHub, Modifier.fillMaxWidth(), solid = false)
                if (s?.status?.conflicts?.isNotEmpty() == true || (s != null && runCatching { repo().isMerging() }.getOrDefault(false)))
                    Btn("Abort merge", { work("Abort merge") { repo().abortMerge(); null } }, Modifier.fillMaxWidth(), solid = false)
                GitTabs(listOf("Changes", "History", "Branches", "Remotes"), tab, (s?.status?.let { it.staged.size + it.unstaged.size + it.untracked.size + it.conflicts.size } ?: 0)) { tab = it }
                when (tab) {
                    "Changes" -> if (s != null) {
                        val st = s.status
                        if (st.clean) Txt("Working tree clean", T.body, p.secondary)
                        if (st.conflicts.isNotEmpty()) { Label("Conflicts", color = p.error); st.conflicts.forEach { f -> Txt(f, T.code, p.error, Modifier.tap({ diff = f to "" })) } }
                        if (st.staged.isNotEmpty()) {
                            GroupLabel("Staged · ${st.staged.size}")
                            ChangeGroup {
                                st.staged.forEachIndexed { i, c ->
                                    if (i > 0) RowDivider()
                                    ChangeRow(kindMark(c.kind), c.path, "Unstage", { work("Unstage") { repo().unstage(listOf(c.path)); null } }, {
                                        scope.launch { diff = c.path to withContext(Dispatchers.IO) { runCatching { repo().diff(c.path, true) }.getOrDefault("") } }
                                    }, staged = true)
                                }
                            }
                        }
                        if (st.unstaged.isNotEmpty()) {
                            GroupLabel("Unstaged · ${st.unstaged.size}")
                            ChangeGroup {
                                st.unstaged.forEachIndexed { i, c ->
                                    if (i > 0) RowDivider()
                                    ChangeRow(kindMark(c.kind), c.path, "Stage", { work("Stage") { repo().stage(listOf(c.path)); null } }, {
                                        scope.launch { diff = c.path to withContext(Dispatchers.IO) { runCatching { repo().diff(c.path, false) }.getOrDefault("") } }
                                    }, onLong = { discard = c.path })
                                }
                            }
                        }
                        if (st.untracked.isNotEmpty()) {
                            GroupLabel("Untracked · ${st.untracked.size}")
                            ChangeGroup {
                                st.untracked.forEachIndexed { i, f ->
                                    if (i > 0) RowDivider()
                                    ChangeRow("?", f, "Stage", { work("Stage") { repo().stage(listOf(f)); null } }, {})
                                }
                            }
                        }
                        if (!st.clean) Btn("Stage all", { work("Stage") { repo().stageAll(); null } }, Modifier.fillMaxWidth(), solid = false)
                    }
                    "History" -> s?.log?.let { log ->
                        if (log.isEmpty()) Txt("No commits yet", T.body, p.secondary)
                        log.forEach { c ->
                            Column(Modifier.fillMaxWidth().card().tap({ commitView = c }).padding(14.dp)) {
                                Txt(c.summary, T.body, maxLines = 2)
                                Txt("${c.shortId} · ${c.author} · ${timeAgo(c.time)}", T.code.copy(fontSize = 11.sp), p.secondary)
                            }
                        }
                    }
                    "Branches" -> s?.branches?.let { bs ->
                        Btn("New branch", { newBranch = true }, Modifier.fillMaxWidth(), solid = false, icon = I.plus)
                        Label("Local branches")
                        bs.filter { !it.remote }.forEach { b -> BranchRow(b) { branchSheet = b } }
                        Label("Remote branches")
                        bs.filter { it.remote }.forEach { b -> BranchRow(b) { branchSheet = b } }
                    }
                    else -> s?.remotes?.let { rs ->
                        rs.forEach { r -> Column(Modifier.fillMaxWidth().card().padding(14.dp)) { Txt(r.name, T.section); Txt(r.url.replace(Regex("//[^/@]+@"), "//"), T.code.copy(fontSize = 11.sp), p.secondary) } }
                        Btn("Add remote", { addRemote = true }, Modifier.fillMaxWidth(), solid = false, icon = I.plus)
                        Btn("Edit .gitignore", { ignoreEdit = GitIgnore.read(project.dir) }, Modifier.fillMaxWidth(), solid = false)
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
            if (tab == "Changes" && s != null) {
                val st = s.status
                Column(Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(p.card).navigationBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (s.user == null) {
                        Field("Author name", name, { name = it }); Field("Author email", email, { email = it })
                    }
                    Field("Commit message", message, { message = it })
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        FilterChip("Amend last commit", amend) { amend = !amend }
                    }
                    Btn(
                        if (amend) "Amend last commit" else if (st.staged.isNotEmpty()) "Commit ${st.staged.size} " + (if (st.staged.size == 1) "file" else "files") else "Commit",
                        {
                            val n = if (s.user != null) s.user.first else name; val e = if (s.user != null) s.user.second else email
                            work("Commit") { val r = repo(); if (s.user == null && n.isNotBlank() && e.isNotBlank()) r.setUser(n, e); val c = r.commit(message, n, e, amend); message = ""; amend = false; "Committed ${c.shortId}" }
                        },
                        Modifier.fillMaxWidth().height(52.dp), accent = true, enabled = busy == null && message.isNotBlank(), icon = I.commit,
                    )
                }
            }
        }
    }

    diff?.let { (f, text) -> Sheet({ diff = null }) {
        Txt("Diff", T.secondary, p.secondary, Modifier.padding(start = 20.dp, top = 12.dp))
        Txt(f, T.section, modifier = Modifier.padding(horizontal = 20.dp), maxLines = 1)
        Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()).padding(20.dp)) { DiffText(text) }
    } }
    commitView?.let { c ->
        val text by produceState("", c) { value = withContext(Dispatchers.IO) { runCatching { GitRepo.open(project.dir).diffCommit(c.id) }.getOrDefault("") } }
        Sheet({ commitView = null }) {
            Txt(c.summary, T.section, modifier = Modifier.padding(20.dp), maxLines = 2)
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp)) { DiffText(text) }
        }
    }
    discard?.let { f -> Sheet({ discard = null }) {
        Txt("Discard changes to $f?", T.section, modifier = Modifier.padding(20.dp))
        Txt("This cannot be undone.", T.body, p.secondary, Modifier.padding(horizontal = 20.dp))
        Row(Modifier.padding(20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Btn("Cancel", { discard = null }, Modifier.weight(1f), solid = false)
            Btn("Discard", { discard = null; work("Discard") { repo().discard(listOf(f)); null } }, Modifier.weight(1f))
        }
    } }
    branchSheet?.let { b -> Sheet({ branchSheet = null }) {
        Txt(b.name, T.section, modifier = Modifier.padding(20.dp))
        if (!b.current && !b.remote) {
            SheetItem("Switch branch") { branchSheet = null; work("Switch") { repo().checkout(b.name); null } }
            SheetItem("Merge") { branchSheet = null; work("Merge") { repo().mergeBranch(b.name) } }
            SheetItem("Delete branch", danger = true) { branchSheet = null; work("Delete") { try { repo().deleteBranch(b.name); null } catch (e: GitException) { if (e.msg.contains("not fully merged")) { repo().deleteBranch(b.name, true); null } else throw e } } }
        } else if (b.remote) SheetItem("Switch branch") { branchSheet = null; work("Switch") { repo().checkout(b.name.substringAfter('/')); null } }
        else Txt("Current", T.body, p.secondary, Modifier.padding(20.dp))
    } }
    if (newBranch) { var n by remember { mutableStateOf("") }; Sheet({ newBranch = false }) {
        Txt("New branch", T.section, modifier = Modifier.padding(20.dp))
        Box(Modifier.padding(horizontal = 20.dp)) { Field("Branch name", n, { n = it }, mono = true) }
        Row(Modifier.padding(20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Btn("Cancel", { newBranch = false }, Modifier.weight(1f), solid = false)
            Btn("Create", { newBranch = false; work("Create") { repo().createBranch(n.trim(), true); null } }, Modifier.weight(1f), enabled = n.isNotBlank())
        }
    } }
    if (addRemote) { var n by remember { mutableStateOf("origin") }; var u by remember { mutableStateOf("") }; Sheet({ addRemote = false }) {
        Txt("Add remote", T.section, modifier = Modifier.padding(20.dp))
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { Field("Branch name", n, { n = it }, mono = true); Field("Remote URL", u, { u = it }, mono = true) }
        Row(Modifier.padding(20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Btn("Cancel", { addRemote = false }, Modifier.weight(1f), solid = false)
            Btn("Add", { addRemote = false; work("Add") { repo().setRemote(n.trim(), u.trim()); "Remote added" } }, Modifier.weight(1f), enabled = u.isNotBlank())
        }
    } }
    ignoreEdit?.let { initial -> var t by remember(initial) { mutableStateOf(initial) }; Sheet({ ignoreEdit = null }) {
        Txt(".gitignore", T.section, modifier = Modifier.padding(20.dp))
        Box(Modifier.padding(horizontal = 20.dp).heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
            androidx.compose.foundation.text.BasicTextField(t, { t = it }, textStyle = T.code.copy(fontSize = 13.sp, color = p.ink), cursorBrush = androidx.compose.ui.graphics.SolidColor(p.accent), modifier = Modifier.fillMaxWidth().card().padding(12.dp))
        }
        Row(Modifier.padding(20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Btn("Cancel", { ignoreEdit = null }, Modifier.weight(1f), solid = false)
            Btn("Save", { GitIgnore.write(project.dir, t); ignoreEdit = null; tick++ }, Modifier.weight(1f))
        }
    } }
}

@Composable
private fun ChangeRow(mark: String, path: String, action: String, onAction: () -> Unit, onOpen: () -> Unit, onLong: (() -> Unit)? = null, staged: Boolean = false) {
    val p = LocalPalette.current
    val c = when (mark) { "A" -> p.success; "D", "!" -> p.error; "M", "R" -> if (p.dark) Color(0xFF9DB8FF) else Color(0xFF2B50C8); else -> p.secondary }
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(28.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(9.dp)).background(c), contentAlignment = Alignment.Center) { Txt(mark, T.code.copy(fontSize = 13.sp), if (p.dark) Color(0xFF14171C) else Color.White) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).tap(onOpen, path).padding(vertical = 8.dp)) {
            Txt(path.substringAfterLast('/'), T.code.copy(fontSize = 13.sp), maxLines = 1)
            if ('/' in path) Txt(path.substringBeforeLast('/'), T.code.copy(fontSize = 10.sp), p.secondary, maxLines = 1)
        }
        Box(Modifier.size(44.dp).tap(onAction, action), contentAlignment = Alignment.Center) {
            Box(Modifier.size(24.dp).clip(androidx.compose.foundation.shape.CircleShape).background(if (staged) p.ink else Color.Transparent)
                .then(if (staged) Modifier else Modifier.border(2.dp, p.secondary, androidx.compose.foundation.shape.CircleShape)), contentAlignment = Alignment.Center) {
                if (staged) Ico(I.check, tint = p.onInk, size = 14.dp)
            }
        }
        if (onLong != null) IconBtn(I.trash, "Discard", onLong, tint = p.error)
    }
}

/** Segmented tabs of design v3: a tonal track with a white pill under the active tab. */
@Composable
private fun GitTabs(items: List<String>, selected: String, changes: Int, onSelect: (String) -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(22.dp)).background(p.surface).padding(4.dp)) {
        items.forEach { label ->
            val on = label == selected
            Box(
                Modifier.weight(if (label == "Changes") 1.3f else 1f).height(36.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
                    .background(if (on) p.card else p.surface).tap({ onSelect(label) }, label),
                contentAlignment = Alignment.Center,
            ) {
                Txt(if (label == "Changes" && changes > 0) tr(label) + " $changes" else label, T.button.copy(fontSize = 14.sp, fontWeight = if (on) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.Medium), if (on) p.ink else p.secondary, maxLines = 1)
            }
        }
    }
}

@Composable
private fun GroupLabel(text: String) {
    Txt(text, T.secondary.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), LocalPalette.current.secondary, Modifier.padding(start = 8.dp, top = 6.dp))
}

/** One card holding the rows of a group, separated by thin lines instead of one box per row. */
@Composable
private fun ChangeGroup(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().card(), content = content)
}

@Composable
private fun RowDivider() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(LocalPalette.current.bg))
}

/** Small count badge in the corner of an icon button (e.g. commits to push). */
@Composable
private fun BadgeBox(count: Int, content: @Composable () -> Unit) {
    val p = LocalPalette.current
    Box {
        content()
        if (count > 0) Box(
            Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = 2.dp).heightIn(min = 16.dp).widthIn(min = 16.dp)
                .background(p.ink, androidx.compose.foundation.shape.CircleShape).padding(horizontal = 5.dp),
            contentAlignment = Alignment.Center,
        ) { Txt(if (count > 99) "99+" else "$count", T.code.copy(fontSize = 10.sp), p.onInk) }
    }
}

@Composable
private fun BranchRow(b: GitBranch, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().card().tap(onClick, b.name).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Ico(I.branch, tint = if (b.current) p.ink else p.secondary, size = 18.dp)
        Spacer(Modifier.width(10.dp))
        Txt(b.name, T.code, modifier = Modifier.weight(1f), maxLines = 1)
        if (b.current) Tag("Current", p.success) else b.headShort?.let { Txt(it, T.code.copy(fontSize = 11.sp), p.secondary) }
    }
}
