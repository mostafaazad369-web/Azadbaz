package com.looti.player.ui

import android.net.Uri
import android.os.Build
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceError
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

private val TAKTUBE_PAGE_HOSTS = setOf("www.taktube.net", "taktube.net")

private fun isAllowedTaktubePlaybackPage(value: String): Boolean {
    val uri = runCatching { Uri.parse(value) }.getOrNull() ?: return false
    return uri.scheme.equals("https", true) &&
        uri.host?.lowercase() in TAKTUBE_PAGE_HOSTS &&
        uri.userInfo.isNullOrBlank()
}

/**
 * Plays a previously imported public Taktube page in a normal WebView.
 * This intentionally does not inspect cross-origin frames, extract protected
 * streams, or bridge page JavaScript into the Android application.
 */
@Composable
fun TaktubePagePlayerScreen(
    url: String,
    title: String,
    onOpened: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var pageError by remember(url) { mutableStateOf<String?>(null) }

    val allowedPage = remember(url) { isAllowedTaktubePlaybackPage(url) }
    val webView = remember(url, allowedPage) {
        if (!allowedPage) null else WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.javaScriptCanOpenWindowsAutomatically = false
            settings.setSupportMultipleWindows(false)
            settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.loadsImagesAutomatically = true
            settings.blockNetworkImage = false
            settings.setGeolocationEnabled(false)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                settings.safeBrowsingEnabled = true
            }
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

            webViewClient = object : WebViewClient() {
                override fun onPageStarted(view: WebView?, pageUrl: String?, favicon: android.graphics.Bitmap?) {
                    pageError = null
                }

                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val navigation = request ?: return true
                    // Cross-origin player frames are allowed to render normally;
                    // only top-level navigation is restricted to the Taktube site.
                    if (!navigation.isForMainFrame) return false
                    return !isAllowedTaktubePlaybackPage(navigation.url.toString())
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?
                ) {
                    if (request?.isForMainFrame == true) {
                        pageError = "بارگذاری صفحه پخش ناموفق بود: ${error?.description ?: "خطای شبکه"}"
                    }
                }

                override fun onReceivedHttpError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    errorResponse: android.webkit.WebResourceResponse?
                ) {
                    if (request?.isForMainFrame == true && (errorResponse?.statusCode ?: 0) >= 400) {
                        pageError = "سرور صفحه پخش خطای HTTP ${errorResponse?.statusCode} برگرداند."
                    }
                }
            }
            webChromeClient = WebChromeClient()
            loadUrl(url)
        }
    }

    LaunchedEffect(url) { onOpened() }

    BackHandler(enabled = webView?.canGoBack() == true) {
        webView?.goBack()
    }

    DisposableEffect(webView) {
        onDispose {
            webView?.stopLoading()
            if (webView != null) {
                webView.webChromeClient = null
                webView.webViewClient = WebViewClient()
                webView.destroy()
            }
        }
    }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            TextButton(onClick = onBack) { Text("بازگشت") }
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, modifier = Modifier.weight(1f))
            Text("پخش آنلاین", style = MaterialTheme.typography.labelSmall)
        }
        if (!allowedPage) {
            Text(
                "این صفحه برای پخش آنلاین مجاز نیست. فقط HTTPS در دامنه taktube.net پشتیبانی می‌شود.",
                modifier = Modifier.padding(16.dp),
                color = MaterialTheme.colorScheme.error
            )
        } else if (webView != null) {
            AndroidView(
                factory = { webView },
                modifier = Modifier.fillMaxWidth().weight(1f)
            )
            pageError?.let { message ->
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        message,
                        color = MaterialTheme.colorScheme.error
                    )
                    TextButton(onClick = {
                        pageError = null
                        webView?.reload()
                    }) {
                        Text("تلاش مجدد")
                    }
                }
            }
        }
    }
}
