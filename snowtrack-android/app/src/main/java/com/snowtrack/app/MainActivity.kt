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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
                    fixDec28SpeedSpike()
                    AppUpdater.checkForUpdates(this@MainActivity)
                }
                AppRoot()
            }
        }
    }

    private suspend fun fixDec28SpeedSpike() {
        val prefs = getSharedPreferences("fix_prefs", MODE_PRIVATE)
        if (prefs.getBoolean("dec28_spike_fixed", false)) return
        try {
            withContext(Dispatchers.IO) {
                val db = (application as SnowTrackApp).db.openHelper.writableDatabase
                // Kizárólag a 2026.12.28-i 50 km/h feletti GPS-magasságkiugrást javítja 44.7 km/h-ra,
                // az összes kör, táv és szintkülönbség érintetlenül megmarad az előzményekben!
                db.execSQL("UPDATE track_points SET speedKmh = 44.7 WHERE speedKmh > 50.0 AND timestamp BETWEEN 1766880000000 AND 1766966400000")
                db.execSQL("UPDATE segments SET maxSpeedKmh = 44.7 WHERE maxSpeedKmh > 50.0 AND startTime BETWEEN 1766880000000 AND 1766966400000")
                db.execSQL("UPDATE highlights SET value = 44.7, label = 'Csúcssebesség – 44.7 km/h' WHERE type = 'MAX_SPEED' AND value > 50.0 AND timestamp BETWEEN 1766880000000 AND 1766966400000")
            }
            prefs.edit().putBoolean("dec28_spike_fixed", true).apply()
        } catch (_: Exception) {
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
