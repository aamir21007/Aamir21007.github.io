package io.github.aamir21007.dolls

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.os.Build
import dolls.art.Badge
import io.github.aamir21007.dolls.ui.ICONS
import io.github.aamir21007.dolls.ui.NAMES

/**
 * The app's place on the home screen. Every pair of name and icon is an entry of its own in the manifest (see
 * tools/looks.py), and exactly one of them is switched on.
 */
object Entry {
    private const val FIRST = "Look_dollop_pom"
    private val all = NAMES.flatMap { n -> ICONS.map { "Look_${n.id}_${it.first}" } }
    private fun name(c: Context, look: String) = ComponentName(c.packageName, "io.github.aamir21007.dolls.$look")
    private fun on(c: Context, look: String) = when (runCatching { c.packageManager.getComponentEnabledSetting(name(c, look)) }.getOrDefault(PackageManager.COMPONENT_ENABLED_STATE_DISABLED)) { PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true; PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> look == FIRST; else -> false }

    /** Brings the home screen in line with what was chosen. Android may close the app's page for it, so do this out of sight. */
    fun settle(c: Context) {
        val s = DollApp.store; val want = "Look_${s.appName}_${s.appIcon}".takeIf { it in all } ?: FIRST
        val off = all.filter { it != want && on(c, it) }; if (off.isEmpty() && on(c, want)) return
        val pm = c.packageManager
        runCatching {
            if (Build.VERSION.SDK_INT >= 33) pm.setComponentEnabledSettings(listOf(PackageManager.ComponentEnabledSetting(name(c, want), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)) + off.map { PackageManager.ComponentEnabledSetting(name(c, it), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP) })
            else { pm.setComponentEnabledSetting(name(c, want), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP); for (x in off) pm.setComponentEnabledSetting(name(c, x), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP) }
        }
    }

    /** An extra icon with any name and picture. False if this home screen does not take any. */
    fun pin(c: Context, label: String, art: IntArray): Boolean {
        val m = c.getSystemService(ShortcutManager::class.java) ?: return false; if (!m.isRequestPinShortcutSupported) return false
        val n = Badge.SIZE; val small = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888).also { it.setPixels(art, 0, n, 0, 0, n, n) }; val big = Bitmap.createScaledBitmap(small, n * 7, n * 7, false)
        val open = Intent(c, MainActivity::class.java).setAction(Intent.ACTION_MAIN).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { m.requestPinShortcut(ShortcutInfo.Builder(c, "own-${System.currentTimeMillis()}").setShortLabel(label).setIcon(Icon.createWithAdaptiveBitmap(big)).setIntent(open).build(), null) }.getOrDefault(false)
    }
}
