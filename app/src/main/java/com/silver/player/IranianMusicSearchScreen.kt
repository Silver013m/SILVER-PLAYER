package com.silver.player

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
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
    val lifecycleOwner = LocalLifecycleOwner.current
    var microphoneGranted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    var listening by remember { mutableStateOf(false) }
    var voiceStatus by remember { mutableStateOf("در انتظار اجازه میکروفون") }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        microphoneGranted = granted
        voiceStatus = if (granted) "آماده دریافت نام آهنگ" else "برای جست‌وجوی خودکار باید اجازه میکروفون داده شود."
    }
    LaunchedEffect(Unit) {
        if (!microphoneGranted) permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }
    var selectedSource by remember { mutableStateOf(iranianMusicSources.first()) }
    val currentSource by rememberUpdatedState(selectedSource)
    var query by remember { mutableStateOf("") }
    var pendingQuery by remember { mutableStateOf<String?>(null) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    var pageLoading by remember { mutableStateOf(true) }
    var pageError by remember { mutableStateOf(false) }
    var voiceError by remember { mutableStateOf("") }
    val primaryText = if (isLightTheme) Color(0xFF202431) else Color.White
    val secondaryText = if (isLightTheme) Color(0xFF687080) else Color(0xFF9BA3AC)

    fun submitSearch(text: String, pageJustFinished: Boolean = false) {
        val clean = text.trim()
        if (clean.isBlank()) return
        query = clean
        voiceError = ""
        if ((!pageJustFinished && pageLoading) || webView == null) {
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

    val latestSubmitSearch = rememberUpdatedState<(String) -> Unit>({ submitSearch(it) })
    DisposableEffect(lifecycleOwner, microphoneGranted) {
        if (!microphoneGranted || !SpeechRecognizer.isRecognitionAvailable(context)) {
            voiceStatus = if (!microphoneGranted) "اجازه میکروفون لازم است" else "تشخیص گفتار در این دستگاه در دسترس نیست"
            onDispose { }
        } else {
            val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
            val handler = Handler(Looper.getMainLooper())
            var active = false
            var disposed = false
            lateinit var beginListening: () -> Unit
            val restart = Runnable { if (active && !disposed) beginListening() }
            beginListening = {
                if (active && !disposed) {
                    runCatching {
                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fa-IR")
                            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                        }
                        recognizer.startListening(intent)
                        listening = true
                        voiceStatus = "در حال گوش‌دادن؛ نام آهنگ یا خواننده را بگو"
                    }.onFailure {
                        listening = false
                        voiceStatus = "شروع میکروفون ناموفق بود"
                    }
                }
            }
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) { listening = true }
                override fun onBeginningOfSpeech() { voiceStatus = "صدایت دریافت شد…" }
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() { listening = false }
                override fun onError(error: Int) {
                    listening = false
                    if (active && !disposed) handler.postDelayed(restart, 650)
                }
                override fun onResults(results: Bundle?) {
                    listening = false
                    val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim()
                    if (!spoken.isNullOrBlank()) latestSubmitSearch.value(spoken)
                    if (active && !disposed) handler.postDelayed(restart, 500)
                }
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_START -> {
                        active = true
                        handler.removeCallbacks(restart)
                        beginListening()
                    }
                    Lifecycle.Event.ON_STOP -> {
                        active = false
                        handler.removeCallbacks(restart)
                        runCatching { recognizer.cancel() }
                        listening = false
                        voiceStatus = "شنود با خروج از برنامه متوقف شد"
                    }
                    else -> Unit
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                active = true
                beginListening()
            }
            onDispose {
                disposed = true
                active = false
                handler.removeCallbacks(restart)
                lifecycleOwner.lifecycle.removeObserver(observer)
                runCatching { recognizer.cancel(); recognizer.destroy() }
                listening = false
            }
        }
    }

    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("جست‌وجوی صوتی موسیقی ایرانی", color = primaryText, style = MaterialTheme.typography.titleMedium)
        Text(
            "نام آهنگ یا خواننده را بگو؛ میکروفون فقط هنگام بازبودن این صفحه و فعال‌بودن برنامه کار می‌کند.",
            color = secondaryText, style = MaterialTheme.typography.bodySmall
        )
        Text(voiceStatus, color = if (listening) accent else secondaryText, style = MaterialTheme.typography.labelSmall)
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
                onClick = { submitSearch(query) }, enabled = query.isNotBlank(),
                modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = accent)
            ) {
                Icon(Icons.Default.Search, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("جست‌وجو")
            }
            OutlinedButton(
                onClick = { if (!microphoneGranted) permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                modifier = Modifier.weight(1f), border = BorderStroke(1.dp, accent),
                enabled = !microphoneGranted
            ) {
                Icon(Icons.Default.Mic, contentDescription = null, tint = accent)
                Spacer(Modifier.width(6.dp))
                Text(if (microphoneGranted) "میکروفون خودکار" else "فعال‌سازی میکروفون", color = primaryText)
            }
        }
        if (voiceError.isNotBlank()) {
            Text(voiceError, color = Color(0xFFD7A85A), style = MaterialTheme.typography.bodySmall)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (pageLoading) CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp, color = accent)
            Text(
                if (pageLoading) "در حال بارگذاری ${selectedSource.title}… (جست‌وجو در صف می‌ماند)" else "منبع: ${selectedSource.title}",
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
                    settings.loadsImagesAutomatically = true
                    settings.mediaPlaybackRequiresUserGesture = false
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    settings.javaScriptCanOpenWindowsAutomatically = false
                    android.webkit.CookieManager.getInstance().setAcceptCookie(true)
                    android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    webChromeClient = WebChromeClient()
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                            if (!request.isForMainFrame) return false
                            // Allow HTTPS redirects used by provider login and player flows.
                            // Non-HTTPS top-level navigation remains blocked.
                            return request.url.scheme != "https"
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
                                submitSearch(queued, pageJustFinished = true)
                            }
                        }
                        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: android.webkit.WebResourceError) {
                            if (request.isForMainFrame) {
                                pageLoading = false
                                pageError = true
                                voiceError = "خطای اتصال به سایت (" + error.errorCode + "). اتصال اینترنت یا دسترسی سایت را بررسی کن."
                            }
                        }
                        override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, errorResponse: android.webkit.WebResourceResponse) {
                            if (request.isForMainFrame) {
                                pageLoading = false
                                pageError = true
                                voiceError = "سایت پاسخ خطا داد: HTTP " + errorResponse.statusCode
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
