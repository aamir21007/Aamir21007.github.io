package io.github.aamir21007.dolls.doer

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.aamir21007.dolls.DollApp
import io.github.aamir21007.dolls.core.Gemini

/**
 * The person's own key for Gemini. It lives in a file of its own that only this app can open, and that backups
 * leave out (res/xml/backup.xml). It goes to Google with every question and nowhere else.
 */
object Secret {
    private val disk = DollApp.self.getSharedPreferences("secret", Context.MODE_PRIVATE)
    var key by mutableStateOf(disk.getString("gemini", "").orEmpty()); private set
    /** The models this key may use, best first. */
    val models: List<String> get() = disk.getString("models", "").orEmpty().split(' ').filter { it.isNotEmpty() }.ifEmpty { Gemini.USUAL }
    /** The list is a week old: time to ask for newer ones. */
    val stale get() = System.currentTimeMillis() - disk.getLong("at", 0) > 7 * 86_400_000L

    fun keep(k: String, models: List<String>) { disk.edit().putString("gemini", k.trim()).putString("models", models.joinToString(" ")).putLong("at", System.currentTimeMillis()).apply(); key = k.trim() }
    fun forget() { disk.edit().clear().apply(); key = "" }
}
