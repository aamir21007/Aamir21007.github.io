package io.github.aamir21007.dolls.stage

import io.github.aamir21007.dolls.BuildConfig
import io.github.aamir21007.dolls.DollApp

/**
 * When native code goes wrong it takes the whole app down with it, and nobody gets to write down why. So it leaves a
 * note before it is tried and takes it away again afterwards. What has died twice in this version is left alone, and
 * the dolls get by without it.
 */
class Canary(what: String) {
    private val key = "died-$what-${BuildConfig.VERSION_CODE}"
    val fit get() = DollApp.trouble.getInt(key, 0) < 2
    fun <T> careful(body: () -> T): T {
        val p = DollApp.trouble; val before = p.getInt(key, 0); p.edit().putInt(key, before + 1).commit()
        try { return body() } finally { p.edit().remove(key).apply() }
    }
}
