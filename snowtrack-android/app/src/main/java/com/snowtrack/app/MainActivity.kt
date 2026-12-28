package com.snowtrack.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.lifecycleScope
import com.snowtrack.app.social.AddOutcome
import com.snowtrack.app.social.FriendLink
import com.snowtrack.app.ui.AppRoot
import com.snowtrack.app.ui.theme.SnowTrackTheme
import com.snowtrack.app.util.AppUpdater
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        handleLink(intent)
        setContent {
            SnowTrackTheme {
                LaunchedEffect(Unit) {
                    AppUpdater.checkForUpdates(this@MainActivity)
                }
                AppRoot()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleLink(intent)
    }

    private fun handleLink(intent: Intent?) {
        val data = intent?.dataString ?: return
        if (!data.startsWith("snowtrack://")) return
        val app = application as SnowTrackApp
        lifecycleScope.launch {
            val result = FriendLink.addFriend(app, data)
            val msg = when (result.outcome) {
                AddOutcome.ADDED -> "${result.nickname} hozzáadva a barátokhoz"
                AddOutcome.UPDATED -> "${result.nickname} már a barátlistán van"
                AddOutcome.SELF -> "Ez a saját QR-kódod"
                AddOutcome.INVALID -> "Érvénytelen QR-kód"
            }
            Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show()
        }
    }
}
