package it.mauronofrio.modwatch.ui

import it.mauronofrio.modwatch.tr
import it.mauronofrio.modwatch.R
import android.annotation.SuppressLint
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import it.mauronofrio.modwatch.link.WatchHub
import it.mauronofrio.modwatch.update.Updater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File

/**
 * L'editor dei quadranti e della lingua (la pagina web di ModWatch) dentro l'app: al posto del
 * Bluetooth del browser usa il collegamento dell'app con questo orologio (window.ModWatchApp).
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun EditorScreen(address: String, onBack: () -> Unit) {
    val ctx = LocalContext.current
    var dir by remember { mutableStateOf<File?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        runCatching {
            Updater.refresh()
            val a = (Updater.check.value as? Updater.Check.Found)?.available ?: error(tr(R.string.no_internet_github))
            Updater.editor(ctx, a) ?: error(tr(R.string.no_editor))
        }.onSuccess { dir = it }.onFailure { error = it.message }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()) {
        Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 6.dp)) { TopBar(tr(R.string.faces), onBack = onBack) }
        val d = dir
        when {
            error != null -> Text(error!!, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(20.dp))
            d == null -> Text(tr(R.string.preparing_editor), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(20.dp))
            else -> AndroidView(modifier = Modifier.fillMaxSize(), factory = { c ->
                WebView(c).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true          // l'editor tiene i quadranti in localStorage
                    settings.allowFileAccess = true
                    addJavascriptInterface(Bridge(this, address), "ModWatchApp")
                    // Nell'app l'editor serve solo a scegliere, mandare, eliminare e aprire da file i quadranti:
                    // la lingua è in Orologio > Lingua, crearli e modificarli spetterà a un programma per PC
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView, url: String?) = view.evaluateJavascript(APP_MODE, null)
                        // Solo i file dell'editor: il ponte con l'orologio (ModWatchApp) non va mai a pagine di altri
                        override fun shouldOverrideUrlLoading(view: WebView, req: android.webkit.WebResourceRequest) =
                            !req.url.toString().startsWith(d.toURI().toString())
                    }
                    loadUrl(File(d, "index.html").toURI().toString())
                }
            })
        }
    }
}

private const val APP_MODE = """(function(){
  function hide(e){ if (e) e.hidden = true; }
  hide(document.querySelector('nav[role=tablist]'));
  hide(document.getElementById('copy'));
  hide(document.getElementById('link'));
  var c = document.getElementById('screen');
  c.style.pointerEvents = 'none'; c.removeAttribute('tabindex');
  window.tab = function () {};
})()"""

/** Il ponte: l'editor chiede, l'app chiede all'orologio e risponde con __mwReply(id, json, errore). */
private class Bridge(private val web: WebView, private val address: String) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    @JavascriptInterface
    fun ask(id: Int, expr: String) {
        scope.launch {
            val link = WatchHub.links[address]
            // Come nel browser: gli errori dell'orologio tornano come {e: messaggio}
            val wrapped = "(function(){try{return {v:($expr)}}catch(e){return {e:''+e}}})()"
            val (json, err) = if (link == null) null to tr(R.string.watch_not_connected)
            else runCatching { link.ask(wrapped, 30_000) }.fold({ it to null }, { null to tr(R.string.no_response_closer) })
            web.evaluateJavascript("__mwReply($id, ${JSONObject.quote(json ?: "null")}, ${if (err == null) "null" else JSONObject.quote(err)})", null)
        }
    }
}
