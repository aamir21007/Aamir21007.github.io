package io.github.aamir21007.dolls.doer

import android.Manifest
import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import io.github.aamir21007.dolls.sys
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

/** Text messages, sent straight from here. No other app opens, and it works while the phone is locked. */
object Texts {
    fun possible(c: Context) = c.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)
    /** What Android wants to have been asked for. Version 8.0 insists on one thing more. */
    val needs = listOf(Manifest.permission.SEND_SMS) + if (Build.VERSION.SDK_INT == 26) listOf(Manifest.permission.READ_PHONE_STATE) else emptyList()
    fun allowed(c: Context) = needs.all { Phone.has(c, it) }

    /** With two SIM cards: the one for messages, or else the one for calls. */
    private fun manager(c: Context): SmsManager {
        val card = listOf(SubscriptionManager.getDefaultSmsSubscriptionId(), SubscriptionManager.getDefaultVoiceSubscriptionId(), SubscriptionManager.getDefaultSubscriptionId(), SubscriptionManager.getDefaultDataSubscriptionId()).firstOrNull { it != SubscriptionManager.INVALID_SUBSCRIPTION_ID }
        if (Build.VERSION.SDK_INT >= 31) return c.sys<SmsManager>().let { if (card == null) it else it.createForSubscriptionId(card) }
        @Suppress("DEPRECATION") return if (card == null) SmsManager.getDefault() else SmsManager.getSmsManagerForSubscriptionId(card)
    }

    /** Sends it and waits for the network to say that it is gone. Null when all went well, otherwise what was in the way. */
    suspend fun send(c: Context, number: String, body: String): String? {
        val end = CompletableDeferred<Int>(); val action = "${c.packageName}.SENT.${System.nanoTime()}"; var left = 1; var bad = Activity.RESULT_OK
        val r = object : BroadcastReceiver() { override fun onReceive(x: Context, i: Intent) { if (resultCode != Activity.RESULT_OK) bad = resultCode; if (--left == 0) end.complete(bad) } }
        try {
            val m = manager(c); val parts = m.divideMessage(body); left = parts.size
            if (Build.VERSION.SDK_INT >= 33) c.registerReceiver(r, IntentFilter(action), Context.RECEIVER_NOT_EXPORTED) else c.registerReceiver(r, IntentFilter(action))
            val done = ArrayList(parts.indices.map { PendingIntent.getBroadcast(c, it, Intent(action).setPackage(c.packageName), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT) })
            m.sendMultipartTextMessage(number, null, parts, done, null)
            // No word after a while: the phone keeps trying by itself.
            return when (withTimeoutOrNull(12_000) { end.await() } ?: Activity.RESULT_OK) {
                Activity.RESULT_OK -> null
                SmsManager.RESULT_ERROR_RADIO_OFF -> "The phone is in *flight mode.*"; SmsManager.RESULT_ERROR_NO_SERVICE -> "There’s *no signal* right now."
                SmsManager.RESULT_ERROR_LIMIT_EXCEEDED -> "The phone says that’s *too many* texts at once."
                else -> "The network *didn’t take it.*"
            }
        } catch (x: SecurityException) { return "I’m not *allowed* to send texts." } catch (x: Exception) { android.util.Log.w("dolls", "text", x); return "This phone *can’t* send texts." }
        finally { runCatching { c.unregisterReceiver(r) } }
    }
}
