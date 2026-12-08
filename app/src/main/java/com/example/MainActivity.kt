package com.example

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.MusicViewModel
import com.example.ui.SonoraApp
import com.example.ui.screens.LockScreenPlayerActivity
import com.example.ui.theme.SonoraTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MusicViewModel by viewModels()
    private var isWindowForeground = false

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF &&
                isWindowForeground &&
                viewModel.lockScreenModeEnabled.value &&
                viewModel.playbackState.value.isPlaying
            ) {
                startActivity(
                    Intent(this@MainActivity, LockScreenPlayerActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    }
                )
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        registerReceiver(screenOffReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF))
        setContent {
            val isDarkTheme by viewModel.darkTheme.collectAsStateWithLifecycle()
            SonoraTheme(darkTheme = isDarkTheme) {
                SonoraApp(viewModel = viewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        isWindowForeground = true
    }

    override fun onPause() {
        isWindowForeground = false
        super.onPause()
    }

    override fun onDestroy() {
        try {
            unregisterReceiver(screenOffReceiver)
        } catch (_: IllegalArgumentException) {
        }
        super.onDestroy()
    }
}
