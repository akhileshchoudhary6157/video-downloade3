package com.akhilesh.vdownloader

import android.annotation.SuppressLint
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.akhilesh.vdownloader.ui.AppTheme

/** Lets you sign in to Instagram inside the app; the session is then used for downloads. */
class LoginActivity : ComponentActivity() {

    private var finished = false

    @OptIn(ExperimentalMaterial3Api::class)
    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AppTheme {
                Scaffold(
                    topBar = {
                        TopAppBar(
                            title = { Text("Sign in to Instagram") },
                            navigationIcon = {
                                IconButton(onClick = { finish() }) { Icon(Icons.Default.Close, "Close") }
                            },
                            actions = { TextButton(onClick = { complete() }) { Text("Done") } },
                        )
                    },
                ) { pad ->
                    AndroidView(
                        modifier = Modifier.padding(pad).fillMaxSize(),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                CookieManager.getInstance().setAcceptCookie(true)
                                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                webViewClient = object : WebViewClient() {
                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        // Close automatically once Instagram has signed you in.
                                        if (CookieStore.isLoggedIn() && url?.contains("/accounts/login") != true) complete()
                                    }
                                }
                                loadUrl("https://www.instagram.com/accounts/login/")
                            }
                        },
                    )
                }
            }
        }
    }

    private fun complete() {
        if (finished) return
        finished = true
        val n = CookieStore.export(this)
        val ok = CookieStore.isLoggedIn() && n > 0
        Toast.makeText(this, if (ok) "Signed in to Instagram" else "Not signed in yet", Toast.LENGTH_SHORT).show()
        setResult(if (ok) RESULT_OK else RESULT_CANCELED)
        finish()
    }
}
