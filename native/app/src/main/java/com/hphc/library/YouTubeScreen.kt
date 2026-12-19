package com.hphc.library

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import android.graphics.Color as AndroidColor

private val VIDEO_ID = Regex("[A-Za-z0-9_-]{11}")
private const val PUBLISHER = "https://www.ipeacetv.com"
private val englishEdition = Regex("""^HJ Global News\s*\((\d{2}\.\d{2}\.\d{4})\)$""", RegexOption.IGNORE_CASE)
private val indexEntries = Regex("""<li\b[^>]*\btitle\s*=\s*["']([^"']+)["'][^>]*>([\s\S]*?)</li>""", RegexOption.IGNORE_CASE)
private val editionHref = Regex("""href\s*=\s*["'](?:\./)?vod_view\.asp\?vId=([0-9]{1,9})(?:&(?:amp;)?[^"']*)?["']""", RegexOption.IGNORE_CASE)

internal fun peaceTvEdition(id: String): String? = when (id) {
    "0uSYzE7hGjc" -> "$PUBLISHER/vod_view/16504"
    "RFPB5VoPg4E" -> "$PUBLISHER/vod_view/16510"
    else -> null
}

/** Match only an exact English edition on the publisher's own archive. */
internal fun matchPeaceTvEdition(title: String, page: String): String? {
    val date = englishEdition.matchEntire(title.trim())?.groupValues?.get(1) ?: return null
    val matches = indexEntries.findAll(page).filter { entry ->
        englishEdition.matchEntire(entry.groupValues[1].trim())?.groupValues?.get(1) == date
    }.mapNotNull { entry -> editionHref.find(entry.groupValues[2])?.groupValues?.get(1) }
        .distinct().take(2).toList()
    return matches.singleOrNull()?.let { "$PUBLISHER/vod_view/$it" }
}

private fun fetchPublisherEdition(item: NewsItem): String? {
    peaceTvEdition(item.id)?.let { return it }
    if (!englishEdition.matches(item.title.trim())) return null
    return runCatching {
        val conn = URL("$PUBLISHER/vod/vod_list.asp?mId=B04").openConnection() as HttpsURLConnection
        conn.instanceFollowRedirects = false
        conn.connectTimeout = 5500
        conn.readTimeout = 7000
        try {
            if (conn.responseCode != 200) return null
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                val result = StringBuilder()
                val buffer = CharArray(8192)
                while (result.length < 650_000) {
                    val len = reader.read(buffer)
                    if (len < 0) break
                    result.append(buffer, 0, len)
                }
                result.toString()
            }
            matchPeaceTvEdition(item.title, body)
        } finally { conn.disconnect() }
    }.getOrNull()
}

private fun launchViewingTab(ctx: Context, url: String) {
    val uri = Uri.parse(url)
    try {
        CustomTabsIntent.Builder().setShowTitle(true).build().apply {
            if (ctx.findActivity() == null) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }.launchUrl(ctx, uri)
    } catch (_: ActivityNotFoundException) {
        try {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(ctx, "No browser can open this edition.", Toast.LENGTH_SHORT).show()
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun YouTubeScreen(item: NewsItem) {
    val ctx = LocalContext.current
    val valid = VIDEO_ID.matches(item.id)
    val publisher by produceState(peaceTvEdition(item.id), item.id, item.title) {
        if (value == null) value = withContext(Dispatchers.IO) { fetchPublisherEdition(item) }
    }
    val cover by produceState<ImageBitmap?>(null, item.id) {
        if (valid) value = withContext(Dispatchers.IO) {
            Data.thumbFile(ctx.applicationContext, item.id)?.let {
                BitmapFactory.decodeFile(it.absolutePath)?.asImageBitmap()
            }
        }
    }
    var showPublisher by remember(item.id) { mutableStateOf(false) }
    val source = publisher
    if (showPublisher && source != null) {
        PublisherPlayer(source, onClose = { showPublisher = false })
        return
    }

    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(20.dp)).background(
                Brush.linearGradient(listOf(Color(0xFF5C4332), Color(0xFF251C17))),
            ),
            contentAlignment = Alignment.Center,
        ) {
            cover?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            if (cover == null) Text("HJ GLOBAL NEWS", color = Color(0xFFFFDDA2), style = MaterialTheme.typography.titleLarge)
        }
        Text(item.title, style = MaterialTheme.typography.headlineMedium)
        if (source != null) {
            Button(onClick = { showPublisher = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.PlayCircle, null)
                Spacer(Modifier.width(8.dp))
                Text("Watch in app · PeaceTV")
            }
            OutlinedButton(onClick = { launchViewingTab(ctx, source) }, modifier = Modifier.fillMaxWidth()) {
                Text("Open PeaceTV in browser")
            }
        }
        if (valid) {
            if (source == null) {
                Button(onClick = { launchViewingTab(ctx, Data.youtubeUrl(item.id)) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Open on YouTube")
                }
            } else {
                TextButton(onClick = { launchViewingTab(ctx, Data.youtubeUrl(item.id)) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Open on YouTube")
                }
            }
        }
        if (!valid && source == null) Text(
            "No viewing link is available.",
            style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
        )
    }
}

/** Layout only, applied to the verified PeaceTV page, never to its player iframe. */
internal val peaceTvMobileStyle = """
    @media (max-width: 760px) {
      main,.container,.vodContent,.subContent,.bbsContent,.bbsContentInner,.tableStyle4,#contTextPart{
        box-sizing:border-box!important;
        width:100%!important;max-width:100%!important;min-width:0!important;margin-inline:0!important;
      }
      .container{display:block!important}
      .bbsContent > div{float:none!important}
      iframe#vPlayer,iframe#youtubesrc{
        display:block!important;width:100%!important;max-width:100%!important;
        height:auto!important;aspect-ratio:634/354;
      }
      iframe#frame1{width:100%!important;max-width:100%!important}
      .hNaivInner{position:static!important}
    }
""".trimIndent()

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun PublisherPlayer(url: String, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var ready by remember(url) { mutableStateOf(false) }
    var failed by remember(url) { mutableStateOf(false) }
    var fullscreen by remember(url) { mutableStateOf(false) }
    val chrome = remember(url) { FullscreenChrome(ctx.findActivity()) { fullscreen = it } }
    BackHandler { if (fullscreen) chrome.onHideCustomView() else onClose() }

    LaunchedEffect(url) {
        delay(18_000)
        if (!ready) failed = true
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = onClose) { Text("Back to edition") }
            TextButton(onClick = { launchViewingTab(ctx, url) }) { Text("Open in browser") }
        }
        if (failed) {
            Text("PeaceTV couldn’t load here. Try opening it in your browser.",
                modifier = Modifier.padding(18.dp), style = MaterialTheme.typography.bodyLarge)
        } else {
            if (!ready) LinearProgressIndicator(Modifier.fillMaxWidth())
            AndroidView(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                factory = { c ->
                    WebView(c).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        settings.mediaPlaybackRequiresUserGesture = true
                        settings.useWideViewPort = true
                        settings.loadWithOverviewMode = false
                        settings.builtInZoomControls = true
                        settings.displayZoomControls = false
                        webChromeClient = chrome
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                if (!request.isForMainFrame) return false
                                val target = request.url
                                val original = Uri.parse(url)
                                return target.scheme != "https" || target.host != original.host || target.path != original.path
                            }
                            override fun onPageCommitVisible(view: WebView, url: String) { ready = true }
                            override fun onPageFinished(view: WebView, loadedUrl: String) {
                                val actual = Uri.parse(loadedUrl)
                                val expected = Uri.parse(url)
                                if (actual.scheme != "https" || actual.host != "www.ipeacetv.com" ||
                                    actual.host != expected.host || actual.path != expected.path ||
                                    actual.getQueryParameter("vId") != expected.getQueryParameter("vId")) return
                                val css = org.json.JSONObject.quote(peaceTvMobileStyle)
                                view.evaluateJavascript("""
                                    (() => {
                                      if (!document.head || document.getElementById('hphc-mobile-layout')) return;
                                      const style = document.createElement('style');
                                      style.id = 'hphc-mobile-layout';
                                      style.textContent = $css;
                                      document.head.appendChild(style);
                                    })();
                                """.trimIndent(), null)
                            }
                            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                                if (request.isForMainFrame) failed = true
                            }
                            override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
                                if (request.isForMainFrame) failed = true
                            }
                            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                                failed = true
                                return true
                            }
                        }
                        loadUrl(url)
                    }
                },
                onReset = null,
                onRelease = { view -> chrome.onHideCustomView(); view.stopLoading(); view.destroy() },
            )
        }
    }
}

/** Sends the embed's fullscreen request to a view layered over the activity. */
private class FullscreenChrome(
    private val activity: Activity?,
    private val onFullscreenChanged: (Boolean) -> Unit,
) : WebChromeClient() {

    private var fullscreen: View? = null
    private var callback: CustomViewCallback? = null

    override fun onShowCustomView(view: View, callback: CustomViewCallback) {
        val root = activity?.findViewById<ViewGroup>(android.R.id.content)
        if (root == null || fullscreen != null) {
            callback.onCustomViewHidden()
            return
        }
        fullscreen = view
        this.callback = callback
        (view.parent as? ViewGroup)?.removeView(view)
        view.setBackgroundColor(AndroidColor.BLACK)
        root.addView(
            view,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
        onFullscreenChanged(true)
    }

    override fun onHideCustomView() {
        val view = fullscreen ?: return
        (view.parent as? ViewGroup)?.removeView(view)
        fullscreen = null
        val hiddenCallback = callback
        callback = null
        onFullscreenChanged(false)
        hiddenCallback?.onCustomViewHidden()
    }
}
