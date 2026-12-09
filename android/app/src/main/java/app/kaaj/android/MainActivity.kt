package app.kaaj.android

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.kaaj.android.push.PushNotifications
import app.kaaj.android.push.PushTarget
import app.kaaj.android.ui.KaajRoot
import app.kaaj.android.ui.common.LocalAppContainer
import app.kaaj.android.ui.theme.KaajTheme

/**
 * The only Activity. It is an AppCompatActivity so the in-app language switch (বাংলা / English)
 * works on every Android version; everything on screen is Jetpack Compose.
 */
class MainActivity : AppCompatActivity() {
    private var pending by mutableStateOf<PushTarget?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pending = PushNotifications.target(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pending = PushNotifications.target(intent)
        enableEdgeToEdge()
        val container = (application as KaajApp).container
        setContent {
            KaajTheme {
                CompositionLocalProvider(LocalAppContainer provides container) {
                    KaajRoot(pending) {
                        pending = null
                        setIntent(Intent(this@MainActivity, MainActivity::class.java))
                    }
                }
            }
        }
    }
}
