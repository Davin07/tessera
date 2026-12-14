package com.tessera.app

import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableIntStateOf
import androidx.lifecycle.lifecycleScope
import com.tessera.app.data.TesseraStore
import com.tessera.app.ui.TesseraApp
import com.tessera.app.ui.TesseraTheme
import com.tessera.app.widget.refreshTesseraWidgets
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    /**
     * Ticks when something asks for the week through this activity, so the
     * shell can close a ritual or a sheet that was left open. The widget's
     * click is one such request; the app's own icon is not.
     */
    private val openHome = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (intent?.action == ACTION_OPEN_HOME) openHome.intValue++
        val store = TesseraStore(applicationContext)
        // Warm the store while the window is still being laid out: the first
        // composition then has data instead of waiting for a disk read.
        // The launcher keeps a widget's first composition until something
        // asks it to repaint, and a theme flip does not always reach the
        // shell. Opening the app is the moment the widget is guaranteed
        // to catch up with the night flag.
        lifecycleScope.launch {
            store.settings.first()
            refreshTesseraWidgets(applicationContext)
        }
        setContent {
            TesseraTheme {
                TesseraApp(store, openHome = openHome.intValue)
            }
        }
    }

    /**
     * A widget tap while the app is alive lands here rather than on a second
     * copy of the shell: the activity is single-top, so the launcher's intent
     * arrives as this callback.
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == ACTION_OPEN_HOME) openHome.intValue++
    }

    /**
     * The widget is a snapshot: a theme switch while the app was away leaves
     * it on the old paper until something re-renders it. The activity is the
     * one place both themes are seen, so it re-renders the widget when the
     * night flag has moved since the last look.
     */
    override fun onResume() {
        super.onResume()
        val night = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val prefs = getSharedPreferences("tessera_widget", MODE_PRIVATE)
        if (prefs.getBoolean("night", !night) != night) {
            prefs.edit().putBoolean("night", night).apply()
            lifecycleScope.launch { refreshTesseraWidgets(applicationContext) }
        }
    }

    companion object {
        /** The widget opens the week, not wherever the last visit stopped. */
        const val ACTION_OPEN_HOME = "com.tessera.app.OPEN_HOME"
    }
}
