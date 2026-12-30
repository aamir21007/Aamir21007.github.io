package io.github.aamir21007.dolls

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.util.Log
import io.github.aamir21007.dolls.core.Store

class DollApp : Application() {
    override fun onCreate() {
        super.onCreate(); self = this
        // Earlier versions could be given the key of an AI service. It is gone, and so is the key.
        if (java.io.File(applicationInfo.dataDir, "shared_prefs/secret.xml").exists()) deleteSharedPreferences("secret")
        // The last crash is kept, so that it can be copied from the settings page.
        val then = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching {
                val now = System.currentTimeMillis(); val again = now - trouble.getLong("at", 0) < 60_000
                trouble.edit().putString("last", "${BuildConfig.VERSION_NAME}, Android ${Build.VERSION.RELEASE}, ${Build.MANUFACTURER} ${Build.MODEL}\n${Log.getStackTraceString(e).take(6000)}").putLong("at", now).putInt("n", if (again) trouble.getInt("n", 0) + 1 else 1).commit()
            }
            then?.uncaughtException(t, e)
        }
    }

    companion object {
        lateinit var self: DollApp; private set
        val trouble: SharedPreferences get() = self.getSharedPreferences("trouble", Context.MODE_PRIVATE)
        /** Crashed three times within a minute: better stay home than keep popping up. */
        val shaky get() = trouble.getInt("n", 0) >= 3 && System.currentTimeMillis() - trouble.getLong("at", 0) < 60_000

        /** Everything the person has chosen. */
        val store: Store by lazy {
            val p = self.getSharedPreferences("dolls", Context.MODE_PRIVATE)
            Store(object : Store.Disk { override fun read() = p.getString("all", null); override fun write(text: String) = p.edit().putString("all", text).apply() })
        }
    }
}
