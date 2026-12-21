package com.akhilesh.vdownloader

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.akhilesh.vdownloader.ui.AppTheme
import com.akhilesh.vdownloader.ui.MainScreen

class MainActivity : ComponentActivity() {

    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handleIntent(intent)

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }

        setContent { AppTheme { MainScreen(vm) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    /** Links shared from YouTube / Instagram / browser land here. */
    private fun handleIntent(intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)?.let(vm::onSharedText)
            ACTION_PLAY -> {
                val uri = intent.getStringExtra(EXTRA_URI) ?: return
                val mime = intent.getStringExtra(EXTRA_MIME)
                vm.play(
                    PlayItem(
                        uri = uri, title = intent.getStringExtra(EXTRA_TITLE).orEmpty(),
                        thumbnail = intent.getStringExtra(EXTRA_THUMB).orEmpty(),
                        isAudio = mime?.startsWith("audio") == true, mime = mime,
                    )
                )
            }
        }
    }

    companion object {
        const val ACTION_PLAY = "com.akhilesh.vdownloader.PLAY"
        const val EXTRA_URI = "uri"
        const val EXTRA_MIME = "mime"
        const val EXTRA_TITLE = "title"
        const val EXTRA_THUMB = "thumb"
    }
}
