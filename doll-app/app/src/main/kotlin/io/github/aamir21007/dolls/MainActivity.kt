package io.github.aamir21007.dolls

import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.aamir21007.dolls.doer.Phone
import io.github.aamir21007.dolls.platform.faces
import io.github.aamir21007.dolls.stage.DollService
import io.github.aamir21007.dolls.ui.Edges
import io.github.aamir21007.dolls.ui.Everything
import io.github.aamir21007.dolls.ui.LocalFaces
import java.time.LocalTime

class MainActivity : ComponentActivity() {
    private val store get() = DollApp.store
    private lateinit var real: Real
    private val main = Handler(Looper.getMainLooper())
    private var route by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        shade(store.dark(resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES, LocalTime.now().hour.toFloat()))
        if (resources.configuration.smallestScreenWidthDp < 600) requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        real = Real(this); if (savedInstanceState == null) route = intent.getStringExtra("go")
        setContent {
            val bars = WindowInsets.systemBars.union(WindowInsets.displayCutout).asPaddingValues()
            CompositionLocalProvider(LocalFaces provides faces) { Everything(store, real, Edges(bars.calculateTopPadding(), bars.calculateBottomPadding()), isSystemInDarkTheme(), real::feel, route, { route = null }) }
        }
    }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); intent.getStringExtra("go")?.let { route = it } }

    override fun onStart() { super.onStart(); main.removeCallbacks(swap); real.front(true) }
    override fun onResume() {
        super.onResume(); real.back()
        // Dolls that should be out but were put to sleep by the phone come back when the app is opened.
        if (store.on && store.welcomed && !DollService.running && Phone.overlay(this)) DollService.start(this, seen = true)
    }
    override fun onStop() { super.onStop(); real.front(false); if (!real.away) main.postDelayed(swap, 900) }
    override fun onDestroy() { real.close(); super.onDestroy() }
    /** A new name or icon goes to the home screen once nobody is looking. */
    private val swap = Runnable { Entry.settle(applicationContext) }

    /** Dark or light symbols in the status bar, to match the sky. */
    fun shade(dark: Boolean) { val s = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT); enableEdgeToEdge(s, s) }

    // ---- Android's permission questions --------------------------------------------------------------

    private var asked = ""; private var askedAt = 0L
    private val question = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        real.refresh()
        // Android stops asking after two refusals. The answer then comes back at once, and only the settings can help.
        if (!ok && SystemClock.elapsedRealtime() - askedAt < 450 && !shouldShowRequestPermissionRationale(asked)) { real.away = true; Phone.open(this, Phone.about(this)) }
    }
    fun ask(permission: String) { asked = permission; askedAt = SystemClock.elapsedRealtime(); runCatching { question.launch(permission) } }
}
