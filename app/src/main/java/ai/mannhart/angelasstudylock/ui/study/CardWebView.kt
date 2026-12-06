package ai.mannhart.angelasstudylock.ui.study

import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import ai.mannhart.angelasstudylock.util.AnkiImporter

/**
 * Shows a card [page] (CardDocument.page) as Anki does, with its deck's CSS. Scripts and network
 * are off; only the imported images in the app's own files can load. The page scrolls itself.
 */
@Composable
fun CardWebView(page: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val baseUrl = remember { "file://${AnkiImporter.getMediaDir(context).absolutePath}/" }
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                settings.javaScriptEnabled = false
                settings.allowFileAccess = true // imported images (file:// in anki_media)
                settings.allowContentAccess = false
                settings.blockNetworkLoads = true
                settings.isAlgorithmicDarkeningAllowed = false // the page is dark already
                webViewClient = object : WebViewClient() {
                    // Links in cards don't navigate away from the card
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
                }
            }
        },
        update = { webView ->
            if (webView.tag != page) {
                webView.tag = page
                webView.loadDataWithBaseURL(baseUrl, page, "text/html", "utf-8", null)
            }
        },
        onRelease = { it.destroy() }
    )
}
