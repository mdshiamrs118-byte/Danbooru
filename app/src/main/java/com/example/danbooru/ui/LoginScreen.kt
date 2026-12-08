package com.example.danbooru.ui

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.viewinterop.AndroidView
import com.example.danbooru.DanbooruApi
import com.example.danbooru.Session
import kotlinx.coroutines.launch

/**
 * Log in / sign up through Danbooru's own pages. When a page finishes loading and the session
 * cookie belongs to a real account, the app takes over the session and closes this screen.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LoginScreen(onDone: () -> Unit, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var web by remember { mutableStateOf<WebView?>(null) }
    var finished by remember { mutableStateOf(false) }
    var signup by remember { mutableStateOf(false) }

    BackHandler {
        val w = web
        if (w != null && w.canGoBack()) w.goBack() else onClose()
    }

    Column(Modifier.fillMaxSize().background(AppBackground).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Close") }
            TextButton(onClick = { signup = false; web?.loadUrl("${DanbooruApi.BASE}/session/new") }) {
                Text("Log in", fontWeight = if (!signup) FontWeight.Bold else FontWeight.Normal)
            }
            TextButton(onClick = { signup = true; web?.loadUrl("${DanbooruApi.BASE}/users/new") }) {
                Text("Sign up", fontWeight = if (signup) FontWeight.Bold else FontWeight.Normal)
            }
        }
        AndroidView(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, url: String?) {
                            super.onPageFinished(view, url)
                            val u = url.orEmpty()
                            if (finished || "/session" in u || "/users/new" in u) return
                            val c = CookieManager.getInstance().getCookie(DanbooruApi.BASE).orEmpty()
                            if (c.isBlank()) return
                            scope.launch {
                                val p = DanbooruApi.profile(c)
                                if (p != null && !finished) {
                                    finished = true
                                    Session.login(c, p)
                                    onDone()
                                }
                            }
                        }
                    }
                    loadUrl("${DanbooruApi.BASE}/session/new")
                    web = this
                }
            },
            onRelease = { it.destroy() },
        )
    }
}
