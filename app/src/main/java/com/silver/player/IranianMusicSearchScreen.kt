package com.silver.player

import android.content.Intent
import android.speech.RecognizerIntent
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONObject

private data class IranianMusicSource(
    val id: String,
    val title: String,
    val homeUrl: String,
    val allowedHosts: Set<String>
)

private val iranianMusicSources = listOf(
    IranianMusicSource("navaak", "نواک", "https://navaak.com/",
        setOf("navaak.com", "www.navaak.com", "static.navaak.com")),
    IranianMusicSource("iranseda", "ایران‌صدا", "https://music.iranseda.ir/",
        setOf("music.iranseda.ir", "player.iranseda.ir", "iranseda.ir"))
)

private fun isAllowedIranianMusicHost(host: String?, source: IranianMusicSource): Boolean {
    val normalized = host?.lowercase() ?: return false
    return source.allowedHosts.any { normalized == it || normalized.endsWith(".$it") }
}

@Composable
fun IranianMusicVoiceSearchScreen(accent: Color, isLightTheme: Boolean) {
    val context = LocalContext.current
    var selectedSource by remember { mutableStateOf(iranianMusicSources.first()) }
    var query by remember { mutableStateOf("") }
    var pendingQuery by remember { mutableStateOf<String?>(null) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    var pageLoading by remember { mutableStateOf(true) }
    var pageError by remember { mutableStateOf(false) }
    var voiceError by remember { mutableStateOf("") }
    val primaryText = if (isLightTheme) Color(0xFF202431) else Color.White
    val secondaryText = if (isLightTheme) Color(0xFF687080) else Color(0xFF9BA3AC)

    fun submitSearch(text: String) {
        val clean = text.trim()
        if (clean.isBlank()) return
        query = clean
        voiceError = ""
        if (pageLoading || webView == null) {
            pendingQuery = clean
            return
        }
        val quoted = JSONObject.quote(clean)
        val script = """
            (function() {
              var q = $quoted;
              var fields = Array.from(document.querySelectorAll('input:not([type=hidden]), textarea'));
              var target = fields.find(function(el) {
                var hint = ((el.placeholder || '') + ' ' + (el.getAttribute('aria-label') || '') + ' ' + (el.name || '')).toLowerCase();
                return /جست|search|آهنگ|خواننده/.test(hint) || el.type === 'search';
              }) || fields.find(function(el) { return el.offsetParent !== null; });
              if (!target) return 'SEARCH_FIELD_NOT_FOUND';
              var setter = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value');
              if (target.tagName.toLowerCase() === 'textarea') target.value = q;
              else if (setter && setter.set) setter.set.call(target, q);
              else target.value = q;
              target.dispatchEvent(new Event('input', { bubbles: true }));
              target.dispatchEvent(new Event('change', { bubbles: true }));
              var form = target.form;
              if (form) {
                if (form.requestSubmit) form.requestSubmit();
                else form.submit();
                return 'SUBMITTED';
              }
              target.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', code: 'Enter', keyCode: 13, which: 13, bubbles: true }));
              target.dispatchEvent(new KeyboardEvent('keyup', { key: 'Enter', code: 'Enter', keyCode: 13, which: 13, bubbles: true }));
              return 'ENTER_SENT';
            })();
        """.trimIndent()
        webView?.evaluateJavascript(script) { result ->
            if (result?.contains("NOT_FOUND") == true) {
                voiceError = "کادر جست‌وجوی سایت پیدا نشد؛ می‌توانی داخل خود سایت جست‌وجو کنی."
            }
        }
    }

    val speechLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.trim()
        if (!spoken.isNullOrBlank()) submitSearch(spoken)
        else voiceError = "فرمان صوتی تشخیص داده نشد."
    }

    fun startVoiceSearch() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fa-IR")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "نام آهنگ یا خواننده را بگو")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        runCatching { speechLauncher.launch(intent) }
            .onFailure { voiceError = "سرویس تشخیص گفتار فارسی در این دستگاه در دسترس نیست." }
    }

    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("جست‌وجوی صوتی موسیقی ایرانی", color = primaryText, style = MaterialTheme.typography.titleMedium)
        Text(
            "نام آهنگ یا خواننده را بگو؛ جست‌وجو در وب‌سایت رسمی هر سرویس انجام می‌شود و پخش از پلیر خود همان سرویس داخل برنامه صورت می‌گیرد.",
            color = secondaryText, style = MaterialTheme.typography.bodySmall
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            iranianMusicSources.forEach { source ->
                FilterChip(
                    selected = selectedSource.id == source.id,
                    onClick = {
                        if (selectedSource.id != source.id) {
                            selectedSource = source
                            pageLoading = true
                            pageError = false
                            pendingQuery = query.takeIf { it.isNotBlank() }
                        }
                    },
                    label = { Text(source.title) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = accent.copy(alpha = 0.18f),
                        selectedLabelColor = accent
                    )
                )
            }
        }
        OutlinedTextField(
            value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(),
            singleLine = true, placeholder = { Text("نام آهنگ یا خواننده…") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = accent) },
            shape = RoundedCornerShape(14.dp)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { submitSearch(query) }, enabled = query.isNotBlank() && !pageLoading,
                modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = accent)
            ) {
                Icon(Icons.Default.Search, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("جست‌وجو")
            }
            OutlinedButton(
                onClick = { startVoiceSearch() }, modifier = Modifier.weight(1f),
                border = BorderStroke(1.dp, accent)
            ) {
                Icon(Icons.Default.Mic, contentDescription = null, tint = accent)
                Spacer(Modifier.width(6.dp))
                Text("فرمان صوتی", color = primaryText)
            }
        }
        if (voiceError.isNotBlank()) {
            Text(voiceError, color = Color(0xFFD7A85A), style = MaterialTheme.typography.bodySmall)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (pageLoading) CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp, color = accent)
            Text(
                if (pageLoading) "در حال بارگذاری ${selectedSource.title}…" else "منبع: ${selectedSource.title}",
                color = secondaryText, style = MaterialTheme.typography.labelSmall
            )
        }
        if (pageError) {
            Text("بارگذاری این سرویس انجام نشد. اتصال اینترنت یا دسترسی منطقه‌ای را بررسی کن.", color = secondaryText)
        }
        AndroidView(
            modifier = Modifier.fillMaxWidth().height(620.dp),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.mediaPlaybackRequiresUserGesture = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    settings.javaScriptCanOpenWindowsAutomatically = false
                    webChromeClient = WebChromeClient()
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                            val uri = request.url
                            return uri.scheme != "https" || !isAllowedIranianMusicHost(uri.host, selectedSource)
                        }
                        override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                            pageLoading = true
                            pageError = false
                        }
                        override fun onPageFinished(view: WebView, url: String?) {
                            pageLoading = false
                            val queued = pendingQuery
                            if (!queued.isNullOrBlank()) {
                                pendingQuery = null
                                submitSearch(queued)
                            }
                        }
                        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: android.webkit.WebResourceError) {
                            if (request.isForMainFrame) {
                                pageLoading = false
                                pageError = true
                            }
                        }
                    }
                    webView = this
                    tag = selectedSource.id
                    loadUrl(selectedSource.homeUrl)
                }
            },
            update = { view ->
                if (view.tag != selectedSource.id) {
                    view.tag = selectedSource.id
                    pageLoading = true
                    view.loadUrl(selectedSource.homeUrl)
                }
            }
        )
        Text(
            "ورود، اشتراک و محدودیت‌های هر سایت تابع قوانین همان سرویس است. این بخش از پلیر رسمی سایت استفاده می‌کند و محدودیت‌های آن را دور نمی‌زند.",
            color = secondaryText, style = MaterialTheme.typography.labelSmall
        )
    }
}
