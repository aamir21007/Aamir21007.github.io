package io.github.aamir21007.dolls.doer

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.app.Notification
import io.github.aamir21007.dolls.DollApp
import io.github.aamir21007.dolls.MainActivity
import io.github.aamir21007.dolls.R
import io.github.aamir21007.dolls.core.Later
import io.github.aamir21007.dolls.stage.DollService
import io.github.aamir21007.dolls.sys
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/** Timers and reminders. They go off even if the app was closed or the phone restarted. */
object Laters {
    private const val CHANNEL = "later"

    fun add(c: Context, at: Long, what: String, timer: Boolean, days: Set<DayOfWeek> = emptySet(), every: Int = 0): Later {
        val store = DollApp.store; val id = (store.later.maxOfOrNull { it.id } ?: 100) + 1
        val l = Later(id, at, what, timer, days.map { it.value }.toSet(), every)
        store.later = store.later + l; schedule(c, l); return l
    }
    fun cancel(c: Context, id: Int) { val store = DollApp.store; c.sys<AlarmManager>().cancel(ring(c, id)); store.later = store.later.filter { it.id != id }; c.sys<NotificationManager>().cancel(id) }

    private fun ring(c: Context, id: Int) = PendingIntent.getBroadcast(c, id, Intent(c, Bell::class.java).setAction("ring").putExtra("id", id), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    private fun schedule(c: Context, l: Later) {
        val m = c.sys<AlarmManager>(); val show = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        runCatching { if (Phone.exact(c)) m.setAlarmClock(AlarmManager.AlarmClockInfo(l.at, show), ring(c, l.id)) else m.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, l.at, ring(c, l.id)) }
            .onFailure { m.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, l.at, ring(c, l.id)) }
    }
    /** After a restart nothing is scheduled any more. Missed ones ring shortly. */
    fun restore(c: Context) { val now = System.currentTimeMillis(); DollApp.store.later.forEach { schedule(c, if (it.at < now) it.copy(at = now + 4000) else it) } }

    /** When a repeating reminder is due again, or null if that was the last time. */
    private fun next(l: Later): Long? {
        val now = System.currentTimeMillis()
        if (l.every > 0) { var t = l.at; while (t <= now) t += l.every * 1000L; return t }
        if (l.days.isEmpty()) return null
        var t: ZonedDateTime = Instant.ofEpochMilli(l.at).atZone(ZoneId.systemDefault())
        do t = t.plusDays(1) while (t.toInstant().toEpochMilli() <= now || t.dayOfWeek.value !in l.days)
        return t.toInstant().toEpochMilli()
    }

    class Bell : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val store = DollApp.store; val id = i.getIntExtra("id", 0); val l = store.later.firstOrNull { it.id == id } ?: return
            val again = next(l)
            if (again == null) store.later = store.later.filter { it.id != id } else { val n = l.copy(at = again); store.later = store.later.map { if (it.id == id) n else it }; schedule(c, n) }
            // A doll on screen rings a bell for it; otherwise a normal notification has to do.
            val shown = DollService.show?.ring(l) ?: false
            notify(c, l, shown)
        }
    }

    private fun notify(c: Context, l: Later, quietly: Boolean) {
        val m = c.sys<NotificationManager>(); val name = if (quietly) "$CHANNEL-quiet" else CHANNEL
        m.createNotificationChannel(NotificationChannel(name, if (quietly) "Timers and reminders (doll is ringing)" else "Timers and reminders", if (quietly) NotificationManager.IMPORTANCE_LOW else NotificationManager.IMPORTANCE_HIGH).apply {
            if (!quietly) { setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()); enableVibration(true) }
        })
        val open = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        runCatching { m.notify(l.id, Notification.Builder(c, name).setSmallIcon(R.drawable.stat_doll).setContentTitle(if (l.timer) "Time’s up" else "Reminder").setContentText(l.what.ifBlank { "Your timer has finished." }).setContentIntent(open).setAutoCancel(true).setCategory(Notification.CATEGORY_ALARM).setTimeoutAfter(if (l.timer) 60_000 else 30 * 60_000L).build()) }
    }
}
