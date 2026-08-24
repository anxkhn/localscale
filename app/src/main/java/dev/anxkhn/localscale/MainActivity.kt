package dev.anxkhn.localscale

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.anxkhn.localscale.ui.nav.AppRoot
import dev.anxkhn.localscale.ui.theme.LocalScaleTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as LocalScaleApp
        setContent {
            val settings by app.settings.settings.collectAsStateWithLifecycle(
                initialValue = dev.anxkhn.localscale.data.AppSettings(),
            )
            LocalScaleTheme(themePref = settings.theme) {
                AppRoot(app)
            }
        }
    }
}
