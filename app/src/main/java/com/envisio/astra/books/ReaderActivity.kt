package com.envisio.astra.books

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.os.Bundle
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.envisio.astra.presentation.theme.AstraTheme
import com.envisio.astra.presentation.theme.MatteBlack
import com.envisio.astra.presentation.theme.TextPrimary

class ReaderActivity : ComponentActivity() {
    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val url = intent.getStringExtra(EXTRA_URL).orEmpty()
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        setContent {
            AstraTheme {
                val webView = remember {
                    WebView(this).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                if (url?.startsWith("https://") != true) view?.stopLoading()
                            }
                        }
                        loadUrl(url)
                    }
                }
                DisposableEffect(Unit) { onDispose { webView.destroy() } }
                Scaffold(
                    containerColor = MatteBlack,
                    topBar = {
                        Row {
                            IconButton(onClick = { finish() }) { Icon(Icons.Default.ArrowBack, "Back", tint = TextPrimary) }
                            Text(title, color = TextPrimary)
                        }
                    }
                ) { padding ->
                    AndroidView(factory = { webView }, modifier = Modifier.fillMaxSize())
                }
            }
        }
    }

    companion object {
        const val EXTRA_URL = "reader_url"
        const val EXTRA_TITLE = "reader_title"
    }
}
