package dev.appbuilder

import android.annotation.SuppressLint
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import java.io.File

/** The page of a Web project, shown from the project folder so its CSS, scripts and images load by relative path. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebPreviewScreen(project: Project, onBack: () -> Unit) {
    val page = remember(project) {
        File(project.dir, "index.html").takeIf { it.exists() }
            ?: project.dir.walkTopDown().maxDepth(3).firstOrNull { it.isFile && it.extension.lowercase() in setOf("html", "htm") }
    }
    var web by remember { mutableStateOf<WebView?>(null) }
    Column(Modifier.fillMaxSize()) {
        TopBar(project.name, page?.relativeTo(project.dir)?.path ?: "No page", onBack = onBack, actions = {
            IconBtn(I.refresh, "Reload", { web?.reload() })
        })
        if (page == null) {
            Txt("This project has no .html file.", T.body, LocalPalette.current.secondary, Modifier.padding(20.dp))
        } else AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { c ->
                WebView(c).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = true
                    settings.allowContentAccess = false
                    webViewClient = WebViewClient()
                    loadUrl("file://" + page.absolutePath)
                    web = this
                }
            },
            onRelease = { it.destroy() },
        )
    }
}
