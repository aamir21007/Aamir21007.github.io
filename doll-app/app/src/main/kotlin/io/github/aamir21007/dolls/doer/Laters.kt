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
import dolls.brain.Act
import dolls.brain.Brain
import io.github.aamir21007.dolls.DollApp
import io.github.aamir21007.dolls.MainActivity
import io.github.aamir21007.dolls.R
import io.github.aamir21007.dolls.core.Later
import io.github.aamir21007.dolls.stage.Blink
import io.github.aamir21007.dolls.stage.DollService
import io.github.aamir21007.dolls.sys
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/** Timers, reminders and commands for later. They go off even if the app was closed or the phone restarted. */
object Laters {
    private const val CHANNEL = "later"

    fun add(c: Context, at: Long, what: String, timer: Boolean, days: Set<DayOfWeek> = emptySet(), every: Int = 0, order: Boolean = false): Later {
        val store = DollApp.store; val id = (store.later.maxOfOrNull { it.id } ?: 100) + 1
        val l = Later(id, at, what, timer, days.map { it.value }.toSet(), every, order)
        store.later = store.later + l; schedule(c, l); return l
    }
    fun cancel(c: Context, id: Int) { val store = DollApp.store; c.sys<AlarmManager>().cancel(ring(c, id)); store.later = store.later.filter { it.id != id }; owed.remove(id); c.sys<NotificationManager>().cancel(id) }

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
            if (l.order) { due(c, l, this); return }
            // A doll on screen rings a bell for it; otherwise a normal notification has to do.
            val shown = DollService.show?.ring(l) ?: false
            notify(c, l, shown)
        }
    }

    // ---- Commands whose time has come ----------------------------------------------------------------

    /** After this many milliseconds a command is too old to be done without asking. */
    const val LATE = 600_000L
    /** Commands nobody could see to yet: the phone was locked, or no doll was out. */
    private val owed = LinkedHashMap<Int, Later>()
    private val settled = HashSet<Int>()
    val waiting: List<Later> get() = owed.values.toList()
    /** Whoever takes care of a command calls this first. False if somebody else already has. */
    fun settle(c: Context, id: Int): Boolean { owed.remove(id); c.sys<NotificationManager>().cancel(id); return settled.add(id) }

    private fun due(c: Context, l: Later, bell: BroadcastReceiver) {
        settled.remove(l.id); val late = System.currentTimeMillis() - l.at > LATE
        // A doll does it in front of your eyes if it can. Light and sound need nobody to look; everything else waits for you.
        if (!late && DollService.show?.due(l) == true) { settled += l.id; return }
        val small = if (late) null else runCatching { Brain().understand(listOf(l.what)) }.getOrNull()?.steps?.takeIf { s -> s.all(::small) }
        if (small == null) { owed[l.id] = l; notify(c, l, false); return }
        val hold = bell.goAsync(); val doer = Doer(c, DollApp.store)
        MainScope().launch {
            try { if (small.all { a -> withTimeoutOrNull(8000) { doer.act(a) {} }?.ok == true }) settled += l.id else { owed[l.id] = l; notify(c, l, false) } }
            catch (e: Exception) { android.util.Log.w("dolls", "later", e) } finally { hold.finish() }
        }
    }
    private fun small(a: Act) = a is Act.Torch || a is Act.Volume || a is Act.Bright || a is Act.Ringer || a is Act.Quiet || a is Act.Media || a is Act.Turn || a is Act.Silent || a is Act.Theme

    private fun notify(c: Context, l: Later, quietly: Boolean) {
        val m = c.sys<NotificationManager>(); val name = if (quietly) "$CHANNEL-quiet" else CHANNEL
        m.createNotificationChannel(NotificationChannel(name, if (quietly) "Timers and reminders (doll is ringing)" else "Timers and reminders", if (quietly) NotificationManager.IMPORTANCE_LOW else NotificationManager.IMPORTANCE_HIGH).apply {
            if (!quietly) { setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()); enableVibration(true) }
        })
        // A tap on a command gets it done.
        val open = if (l.order) PendingIntent.getActivity(c, l.id, Intent(c, Blink::class.java).setAction(DollService.SAY).putExtra("text", l.what).putExtra("later", l.id), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT) else PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        runCatching { m.notify(l.id, Notification.Builder(c, name).setSmallIcon(R.drawable.stat_doll).setContentTitle(if (l.timer) "Time’s up" else if (l.order) l.what else "Reminder").setContentText(if (!l.order) l.what.ifBlank { "Your timer has finished." } else if (System.currentTimeMillis() - l.at > LATE) "I couldn’t do this in time. Tap, and I’ll still do it." else "It’s time! Tap, and I’ll do it.").setContentIntent(open).setAutoCancel(true).setCategory(Notification.CATEGORY_ALARM).setTimeoutAfter(if (l.timer) 60_000L else if (l.order) 12 * 3_600_000L else 30 * 60_000L).build()) }
    }
}
