package com.duressunlock.decoy.apps

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.webkit.JavascriptInterface
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.duressunlock.data.FakeRepo
import com.duressunlock.data.HistoryEntry
import com.duressunlock.data.Ids
import com.duressunlock.decoy.DecoyBackHandler
import com.duressunlock.decoy.FakeTextField
import com.duressunlock.decoy.KbType
import com.duressunlock.decoy.KeyboardState
import com.duressunlock.decoy.ListRow
import com.duressunlock.decoy.LocalDecoy
import com.duressunlock.decoy.LocalImeScope
import com.duressunlock.decoy.LocalPassive
import com.duressunlock.decoy.TextTarget
import com.duressunlock.decoy.TimeFmt
import org.json.JSONObject

/**
 * A working browser: a real WebView with its own cookies/cache (this app's private
 * WebView profile) and its own history (stored with the decoy data, never Chrome's).
 *
 * Typing: the platform keyboard draws under the overlay, so the WebView never opens an
 * input connection; instead page focus is reported from JS and the built-in keyboard
 * types into the focused field with insertText/delete, with Enter sent as a real key.
 * Links to other apps (intent:, tel:, market:...) are swallowed so nothing real launches
 * from the lock screen.
 */
private object BrowserSession {
    var web: DecoyWebView? = null
    var onPage by mutableStateOf(false)
    var url by mutableStateOf("")
    var title by mutableStateOf("")
    var progress by mutableIntStateOf(100)
    var canGoBack by mutableStateOf(false)
    var showHistory by mutableStateOf(false)

    fun webFor(ctx: Context): DecoyWebView = web ?: DecoyWebView(ctx.applicationContext).also { web = it }
}

private class DecoyWebView(ctx: Context) : WebView(ctx) {
    /** False: the built-in keyboard types via JS, so never talk to the real IME. */
    var realIme = true
    override fun onCheckIsTextEditor(): Boolean = realIme && super.onCheckIsTextEditor()
    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection? =
        if (realIme) super.onCreateInputConnection(outAttrs) else null
}

private const val FOCUS_JS = """
(function(){
  if (window.__duWired) return; window.__duWired = true;
  function editable(e){
    if (!e) return false;
    if (e.isContentEditable) return true;
    if (e.tagName === 'TEXTAREA') return true;
    if (e.tagName !== 'INPUT') return false;
    return !/^(button|submit|checkbox|radio|range|color|file|image|reset|hidden)$/i.test(e.type || '');
  }
  function kind(e){ return (e.type === 'tel' || e.type === 'number') ? 'phone' : 'text'; }
  document.addEventListener('focusin', function(ev){ if (editable(ev.target)) DuKb.focus(kind(ev.target)); }, true);
  document.addEventListener('focusout', function(){ DuKb.blur(); }, true);
  if (editable(document.activeElement)) DuKb.focus(kind(document.activeElement));
})();
"""

private fun toUrl(q: String): String {
    val query = q.trim()
    val looksLikeUrl = (query.contains('.') || query.startsWith("localhost")) && !query.contains(' ')
    return when {
        query.startsWith("http://") || query.startsWith("https://") -> query
        looksLikeUrl -> "https://$query"
        else -> "https://www.google.com/search?q=" + java.net.URLEncoder.encode(query, "UTF-8")
    }
}

private fun recordHistory(url: String, title: String) {
    if (!url.startsWith("http")) return
    FakeRepo.update { d ->
        val top = d.history.maxByOrNull { it.time }
        if (top != null && top.url == url) {
            // Same page reported again (title arrived later): just refresh the title.
            d.copy(history = d.history.map { if (it.id == top.id && title.isNotBlank()) it.copy(title = title) else it })
        } else {
            d.copy(history = listOf(HistoryEntry(Ids.next(), title.ifBlank { url }, url, System.currentTimeMillis())) + d.history)
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
private fun DecoyWebView.wire(kb: KeyboardState, imeScope: String, realIme: Boolean) {
    this.realIme = realIme
    val main = Handler(Looper.getMainLooper())
    val view = this
    val webId = this // focus owner key for the keyboard

    val target = TextTarget(
        scope = imeScope,
        type = KbType.TEXT,
        enterIsSend = false,
        onType = { s -> view.evaluateJavascript("document.execCommand('insertText', false, ${JSONObject.quote(s)})", null) },
        onBackspace = { view.evaluateJavascript("document.execCommand('delete', false)", null) },
        onEnter = {
            view.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
            view.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
        },
    )
    val phoneTarget = TextTarget(imeScope, KbType.PHONE, false, target.onType, target.onBackspace, target.onEnter)

    settings.javaScriptEnabled = true
    settings.domStorageEnabled = true
    settings.loadWithOverviewMode = true
    settings.useWideViewPort = true
    settings.builtInZoomControls = true
    settings.displayZoomControls = false
    settings.setSupportMultipleWindows(false)
    // Look like mobile Chrome rather than an embedded WebView ("; wv").
    settings.userAgentString = settings.userAgentString.replace("; wv)", ")").replace(Regex(" Version/\\d+\\.\\d+"), "")

    removeJavascriptInterface("DuKb")
    addJavascriptInterface(object {
        @JavascriptInterface fun focus(kind: String) = main.post {
            if (!realIme) kb.focus(webId, if (kind == "phone") phoneTarget else target)
        }.let { }
        @JavascriptInterface fun blur() = main.postDelayed({
            if (kb.focusedId === webId) kb.hide()
        }, 120).let { }
    }, "DuKb")

    webViewClient = object : WebViewClient() {
        override fun shouldOverrideUrlLoading(v: WebView, req: WebResourceRequest): Boolean {
            val scheme = req.url.scheme?.lowercase()
            return scheme != "http" && scheme != "https" && scheme != "about" && scheme != "data"
        }
        override fun onPageStarted(v: WebView, url: String, favicon: Bitmap?) {
            BrowserSession.url = url
            BrowserSession.canGoBack = v.canGoBack()
        }
        override fun onPageFinished(v: WebView, url: String) {
            BrowserSession.url = url
            BrowserSession.title = v.title.orEmpty()
            BrowserSession.canGoBack = v.canGoBack()
            v.evaluateJavascript(FOCUS_JS, null)
            recordHistory(url, v.title.orEmpty())
        }
        override fun doUpdateVisitedHistory(v: WebView, url: String, isReload: Boolean) {
            BrowserSession.url = url
            BrowserSession.canGoBack = v.canGoBack()
        }
    }
    webChromeClient = object : WebChromeClient() {
        override fun onProgressChanged(v: WebView, p: Int) { BrowserSession.progress = p }
        override fun onReceivedTitle(v: WebView, title: String?) {
            BrowserSession.title = title.orEmpty()
            recordHistory(v.url.orEmpty(), title.orEmpty())
        }
        // No Activity to host dialogs: decline JS dialogs quietly.
        override fun onJsAlert(v: WebView, u: String?, m: String?, r: JsResult): Boolean { r.cancel(); return true }
        override fun onJsConfirm(v: WebView, u: String?, m: String?, r: JsResult): Boolean { r.cancel(); return true }
        override fun onJsPrompt(v: WebView, u: String?, m: String?, d: String?, r: JsPromptResult): Boolean { r.cancel(); return true }
    }
}

@Composable
fun BrowserApp() {
    val ctx = LocalContext.current
    val passive = LocalPassive.current
    val kb = LocalDecoy.current.keyboard
    val imeScope = LocalImeScope.current
    var address by remember { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    val s = BrowserSession

    fun go(q: String) {
        if (q.isBlank()) return
        address = ""
        kb.hide()
        s.showHistory = false
        s.onPage = true
        s.webFor(ctx).loadUrl(toUrl(q))
    }

    fun home() {
        s.showHistory = false
        s.onPage = false
    }

    DecoyBackHandler(enabled = s.showHistory || s.onPage) {
        val web = s.web
        when {
            s.showHistory -> s.showHistory = false
            web != null && web.canGoBack() -> web.goBack()
            else -> home()
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = ::home) { Icon(Icons.Outlined.Home, "Home") }
            Row(
                Modifier.weight(1f).height(46.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    if (s.onPage && !s.showHistory) Icons.Outlined.Lock else Icons.Outlined.Search, null,
                    Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(8.dp))
                FakeTextField(
                    value = address,
                    onValueChange = { address = it },
                    placeholder = if (s.onPage && !s.showHistory) s.url.removePrefix("https://").removePrefix("www.").trimEnd('/')
                    else "Search or type URL",
                    modifier = Modifier.weight(1f),
                    onDone = { go(address) },
                )
            }
            Box(Modifier.padding(horizontal = 10.dp).size(22.dp).clip(RoundedCornerShape(5.dp))
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)), contentAlignment = Alignment.Center) {
                Text("1", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "Menu") }
                DropdownMenu(menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Reload") }, leadingIcon = { Icon(Icons.Outlined.Refresh, null) },
                        onClick = { menu = false; s.web?.reload() })
                    DropdownMenuItem(text = { Text("History") }, onClick = { menu = false; s.showHistory = true })
                    DropdownMenuItem(text = { Text("Clear browsing data") }, onClick = {
                        menu = false
                        s.web?.apply { clearHistory(); clearCache(true) }
                        android.webkit.CookieManager.getInstance().removeAllCookies(null)
                        FakeRepo.update { it.copy(history = emptyList()) }
                    })
                }
            }
        }
        if (s.onPage && s.progress < 100 && !s.showHistory) {
            LinearProgressIndicator(progress = { s.progress / 100f }, modifier = Modifier.fillMaxWidth().height(2.dp))
        }
        Box(Modifier.weight(1f)) {
            when {
                passive -> NewTabPage(onGo = {})      // Recents thumbnail: no second WebView
                s.showHistory -> HistoryPage(onOpen = ::go)
                s.onPage -> WebPage(kb, imeScope)
                else -> NewTabPage(onGo = ::go)
            }
        }
    }
}

@Composable
private fun WebPage(kb: KeyboardState, imeScope: String) {
    val ctx = LocalContext.current
    val web = remember { BrowserSession.webFor(ctx) }
    val kbState by rememberUpdatedState(kb)
    val realIme = com.duressunlock.decoy.LocalRealIme.current
    DisposableEffect(web) {
        web.wire(kbState, imeScope, realIme)
        onDispose {
            // Keep the WebView (and its page) for next time; just detach it.
            (web.parent as? ViewGroup)?.removeView(web)
            if (kb.focusedId === web) kb.hide()
        }
    }
    AndroidView(
        factory = { (web.parent as? ViewGroup)?.removeView(web); web },
        modifier = Modifier.fillMaxSize(),
    )
}

@Composable
private fun NewTabPage(onGo: (String) -> Unit) {
    val data = fakeData()
    val tiles = listOf(
        "YouTube" to "youtube.com", "Wikipedia" to "wikipedia.org", "Weather" to "weather", "News" to "news.google.com",
        "Maps" to "maps.google.com", "Reddit" to "reddit.com", "ESPN" to "espn.com", "Amazon" to "amazon.com",
    )
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(48.dp))
        Text("Google", fontSize = 44.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(36.dp))
        tiles.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                row.forEach { (t, q) ->
                    Column(Modifier.width(76.dp).clickable { onGo(q) }.padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
                            Text(t.take(1), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        }
                        Text(t, fontSize = 12.sp, maxLines = 1, modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        if (data.history.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            Text("Continue browsing", style = MaterialTheme.typography.titleSmall, modifier = Modifier.fillMaxWidth())
            data.history.sortedByDescending { it.time }.take(3).forEach { h ->
                ListRow(h.title, h.url.removePrefix("https://").substringBefore('/'), onClick = { onGo(h.url) })
            }
        }
    }
}

@Composable
private fun HistoryPage(onOpen: (String) -> Unit) {
    val ctx = LocalContext.current
    val data = fakeData()
    val list = data.history.sortedByDescending { it.time }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { BrowserSession.showHistory = false }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") }
                Text("History", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                if (list.isNotEmpty()) TextButton(onClick = { FakeRepo.update { it.copy(history = emptyList()) } }) { Text("Clear") }
            }
        }
        if (list.isEmpty()) item {
            Text("Pages you visit appear here", Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(list, key = { it.id }) { h ->
            ListRow(
                h.title, h.url.removePrefix("https://").removePrefix("www."),
                trailing = { Text(TimeFmt.list(ctx, h.time), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) },
                onClick = { onOpen(h.url) },
            )
        }
    }
}
