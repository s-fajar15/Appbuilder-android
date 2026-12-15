package dev.appbuilder

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/**
 * "Where to build": on this phone or on GitHub Actions. For GitHub it explains what happens and, for release builds,
 * helps put the signing key into the repository secrets.
 */
@Composable
fun BuildWhereChooser(project: Project, prefs: Prefs, where: BuildWhere, onWhere: (BuildWhere) -> Unit, release: Boolean) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    var sheet by remember { mutableStateOf(false) }
    Segmented(BuildWhere.values().map { it.label }, where.label, { onWhere(BuildWhere.fromLabel(it)) })
    if (where == BuildWhere.GITHUB) {
        Txt("Your changes are committed and pushed, the app is built on GitHub, then downloaded here.", T.secondary, p.secondary)
        if (release) Btn("Release signing on GitHub", { sheet = true }, Modifier.fillMaxWidth(), solid = false)
    }
    if (sheet) {
        val signing = remember { prefs.signing() }
        val full = remember(project) { ActionsRepo.fullName(project.dir) }
        fun copy(label: String, text: String) { copyText(ctx, label, text); Toast.makeText(ctx, tr("Copied"), Toast.LENGTH_SHORT).show() }
        Sheet({ sheet = false }) {
            Txt("Release signing on GitHub", T.section, modifier = Modifier.padding(20.dp))
            Txt(ActionsMsg.SECRETS_HINT, T.body, p.secondary, Modifier.padding(horizontal = 20.dp))
            Spacer(Modifier.height(8.dp))
            if (signing == null) Txt("Create or import a signing key first, then copy it here.", T.body, p.secondary, Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            else {
                SheetItem("Copy keystore (AB_KEYSTORE_BASE64)") {
                    runCatching { android.util.Base64.encodeToString(signing.file.readBytes(), android.util.Base64.NO_WRAP) }
                        .onSuccess { copy("AB_KEYSTORE_BASE64", it) }
                        .onFailure { Toast.makeText(ctx, tr("Could not read the signing key"), Toast.LENGTH_LONG).show() }
                }
                SheetItem("Copy password (AB_STORE_PASS, AB_KEY_PASS)") { copy("Password", signing.password) }
                SheetItem("Copy key alias (AB_KEY_ALIAS)") { copy("AB_KEY_ALIAS", signing.alias) }
            }
            if (full != null) SheetItem("Open the repository secrets page") {
                sheet = false
                runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(ActionsRepo.secretsUrl(full))).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
        }
    }
}
