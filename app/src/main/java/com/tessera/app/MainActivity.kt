package com.tessera.app

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import com.tessera.app.data.TesseraStore
import com.tessera.app.ui.TesseraApp
import com.tessera.app.ui.TesseraTheme
import com.tessera.app.widget.refreshTesseraWidgets
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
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
                TesseraApp(store)
            }
        }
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
}
