package io.github.aamir21007.dolls.stage

import android.app.Activity
import android.app.ActivityManager
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.PowerManager
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.aamir21007.dolls.DollApp
import io.github.aamir21007.dolls.MainActivity
import io.github.aamir21007.dolls.R
import io.github.aamir21007.dolls.doer.Laters
import io.github.aamir21007.dolls.doer.Phone
import io.github.aamir21007.dolls.sys
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalTime

/** Keeps the dolls on screen while other apps are in front. */
class DollService : Service() {
    private val store get() = DollApp.store
    private var stage: Show? = null
    private var ears = false
    private var ending = false

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        // Android starts it again after a crash. If that keeps happening, stay away until somebody opens the app.
        if (i == null && DollApp.shaky) { store.on = false; stopSelf(); return START_NOT_STICKY }
        // Before the note is made, so that it says how things are now.
        if (i?.action == QUIET) store.silent = !store.silent
        if (!front(i?.getBooleanExtra("seen", false) == true)) { stopSelf(); return START_NOT_STICKY }
        if (!Phone.overlay(this)) { store.on = false; stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(); return START_NOT_STICKY }
        ending = false
        if (stage == null) {
            stage = Show(this, store).also { it.open(); show = it }; running = true
            val f = IntentFilter(Intent.ACTION_SCREEN_ON).apply { addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_USER_PRESENT); addAction(Intent.ACTION_BATTERY_CHANGED) }
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(phone, f, RECEIVER_EXPORTED) else registerReceiver(phone, f)
            val p = IntentFilter(Intent.ACTION_PACKAGE_ADDED).apply { addAction(Intent.ACTION_PACKAGE_REMOVED); addAction(Intent.ACTION_PACKAGE_CHANGED); addDataScheme("package") }
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(apps, p, RECEIVER_EXPORTED) else registerReceiver(apps, p)
        }
        when (i?.action) {
            TALK, HEADSET, HANDSFREE -> stage?.talk(); STOP -> end()
            SAY -> i.getStringExtra("text")?.let { stage?.order(it) }; ECHO -> stage?.echo(i.getStringExtra("text").orEmpty(), i.getBooleanExtra("earphones", false))
        }
        waiting?.let { waiting = null; if (canHear()) it() }
        // Android posts the note of a starting service in its own time, sometimes over a newer one. A moment later the right one is put up again.
        late.removeCallbacksAndMessages(null); late.postDelayed({ if (stage != null) { said = ""; refresh() } }, 1500)
        return START_STICKY
    }

    /** Foreground with the microphone if the system allows it at this moment, without it otherwise. */
    private fun front(seen: Boolean): Boolean {
        val n = note(); val special = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        if (Build.VERSION.SDK_INT < 30) { ears = true; return runCatching { startForeground(1, n) }.isSuccess }
        if (Phone.mic(this) && (seen || ears)) { if (runCatching { startForeground(1, n, special or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE) }.isSuccess) { ears = true; return true } }
        if (ears && stage != null) return true
        ears = false
        return runCatching { if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, special) else startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_NONE) }.isSuccess
    }

    fun canHear() = ears && Phone.mic(this)
    private var waiting: (() -> Unit)? = null
    /** Android only hands over the microphone to something visible, so a see-through page blinks past. */
    fun needEars(then: () -> Unit) { waiting = then; startActivity(Intent(this, Blink::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)) }

    fun dark() = store.dark(resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES, LocalTime.now().let { it.hour + it.minute / 60f })

    private fun note(): Notification {
        val m = sys<NotificationManager>()
        m.createNotificationChannel(NotificationChannel("out", "Dolls on screen", NotificationManager.IMPORTANCE_LOW).apply { description = "Shown while dolls are out. Holds the quick buttons."; setShowBadge(false) })
        fun act(a: String, n: Int) = PendingIntent.getService(this, n, Intent(this, DollService::class.java).setAction(a), PendingIntent.FLAG_IMMUTABLE)
        fun button(label: String, a: String, n: Int) = Notification.Action.Builder(null, label, act(a, n)).build()
        val names = store.out.map { it.name }; val who = when (names.size) { 0 -> "Nobody is out"; 1 -> "${names[0]} is out"; else -> names.dropLast(1).joinToString(", ") + " and ${names.last()} are out" }
        return Notification.Builder(this, "out").setSmallIcon(R.drawable.stat_doll).setContentTitle(who).setContentText(if (rockets()) (if (store.silent) "Skydive and Silent Mode: say what you want, nobody talks back" else "Skydive Mode: just say what you want") else if (store.silent) "Silent Mode: listening and doing, no chatter" else if (store.answers > 0 && canHear()) "Say “Hey ${store.doll(store.lead).takeIf { it.out }?.name ?: names.firstOrNull() ?: "Pom"}” and what you want" else "Tap for a chat, hold to give a command")
            .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)).setOngoing(true).setCategory(Notification.CATEGORY_SERVICE).setVisibility(Notification.VISIBILITY_PUBLIC).setShowWhen(false)
            .addAction(button("Talk", TALK, 1)).addAction(button(if (store.silent) "Unmute" else "Silent", QUIET, 2)).addAction(button("Send home", STOP, 3))
            .apply { if (Build.VERSION.SDK_INT >= 31) setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE) }.build()
    }
    /** Skydive Mode is on, and nothing is missing for it. */
    private fun rockets() = store.skydive && canHear() && io.github.aamir21007.dolls.doer.Hands.now != null
    private var said = ""
    private val late = android.os.Handler(android.os.Looper.getMainLooper())
    fun refresh() {
        val s = "${store.out.map { it.name }}${store.silent}${store.answers}${store.lead}${canHear()}${rockets()}"; if (s == said || stage == null && said.isNotEmpty()) return; said = s
        runCatching { sys<NotificationManager>().notify(1, note()) }
        runCatching { TileService.requestListeningState(this, android.content.ComponentName(this, OutTile::class.java)); TileService.requestListeningState(this, android.content.ComponentName(this, SilentTile::class.java)) }
    }

    private val phone = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                Intent.ACTION_SCREEN_OFF -> stage?.screen(false); Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> stage?.screen(true)
                Intent.ACTION_BATTERY_CHANGED -> { val l = i.getIntExtra(BatteryManager.EXTRA_LEVEL, 50) * 100 / i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1); stage?.power(l, i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0) }
            }
        }
    }
    /** A new app is known at once, and one that is gone is not looked for any more. */
    private val apps = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { stage?.shelves() } }
    override fun onConfigurationChanged(c: Configuration) { super.onConfigurationChanged(c); stage?.turned() }

    /** Lets everyone say goodbye first. */
    fun end() { if (ending) return; ending = true; store.on = false; val s = stage ?: return stopSelf(); s.farewell { if (ending) { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() } } }

    /** "Close yourself": the dolls, the notification, the ears and the app's own page. It stays off until somebody opens it. */
    fun quit() { runCatching { sys<ActivityManager>().appTasks.forEach { it.finishAndRemoveTask() } }; end() }

    override fun onDestroy() { late.removeCallbacksAndMessages(null); runCatching { unregisterReceiver(phone) }; runCatching { unregisterReceiver(apps) }; stage?.close(); stage = null; show = null; running = false; super.onDestroy() }

    companion object {
        const val TALK = "talk"; const val QUIET = "quiet"; const val STOP = "stop"; const val SAY = "say"; const val ECHO = "echo"
        /** The long press on a headset that asks for an assistant. */
        private const val HEADSET = Intent.ACTION_VOICE_COMMAND; private const val HANDSFREE = android.speech.RecognizerIntent.ACTION_VOICE_SEARCH_HANDS_FREE
        /** The running show, if the dolls are out. */
        var show: Show? = null; private set
        var running by mutableStateOf(false); private set

        /** [seen] = called from something visible, so the microphone may come along. */
        fun start(c: Context, action: String? = null, seen: Boolean = false, text: String? = null): Boolean {
            if (!Phone.overlay(c)) return false
            DollApp.store.on = true
            return runCatching { c.startForegroundService(Intent(c, DollService::class.java).setAction(action).putExtra("seen", seen).putExtra("text", text)) }.isSuccess
        }
        fun stop(c: Context) { DollApp.store.on = false; if (running) runCatching { c.startService(Intent(c, DollService::class.java).setAction(STOP)) } }
    }
}

/** Invisible for the blink of an eye; exists so the service may use the microphone. */
class Blink : Activity() {
    /** On a slow phone this page can come to the front twice before it is gone. What it was opened for happens once. */
    private var done = false
    override fun onRequestPermissionsResult(code: Int, asked: Array<out String>, answers: IntArray) { super.onRequestPermissionsResult(code, asked, answers); answer?.complete(answers.firstOrNull() == PackageManager.PERMISSION_GRANTED); leave() }
    override fun onDestroy() { super.onDestroy(); if (isFinishing) answer?.complete(false) }
    private fun leave() { finish(); @Suppress("DEPRECATION") overridePendingTransition(0, 0) }
    override fun onCreate(b: Bundle?) { super.onCreate(b); if (intent.hasExtra("wake")) shine() }
    /** Turns the screen on, and asks for whatever it takes to unlock it. */
    private fun shine() {
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) } else @Suppress("DEPRECATION") window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        sys<KeyguardManager>().requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() { answer?.complete(true); leave() }
            override fun onDismissCancelled() { answer?.complete(false); leave() }
            override fun onDismissError() { answer?.complete(!sys<KeyguardManager>().isKeyguardLocked); leave() }
        })
    }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); intent = i; done = false; if (i.hasExtra("wake")) shine() }
    override fun onResume() {
        super.onResume(); if (done || intent.hasExtra("wake")) return; done = true; val s = DollApp.store
        intent.getStringExtra("allow")?.let { requestPermissions(arrayOf(it), 7); return }
        // The shortcut for Silent Mode works without calling anybody out.
        if (intent.action == DollService.QUIET && !DollService.running) { s.silent = !s.silent; Toast.makeText(this, if (s.silent) "Silent Mode is on" else "Silent Mode is off", Toast.LENGTH_SHORT).show() }
        else if (intent.hasExtra("later") && !Laters.settle(this, intent.getIntExtra("later", 0))) Unit
        else if (!DollService.start(this, intent.action, seen = true, text = intent.getStringExtra("text"))) startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        window.decorView.postDelayed({ leave() }, 60)
    }
    companion object {
        private var answer: CompletableDeferred<Boolean>? = null
        /** Asks for a permission in the middle of a job, on top of whatever is open. True once it is there. */
        suspend fun allow(c: Context, permission: String): Boolean {
            if (Phone.has(c, permission)) return true
            val a = CompletableDeferred<Boolean>(); answer = a
            if (!Phone.open(c, Intent(c, Blink::class.java).putExtra("allow", permission).addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION))) return false
            withTimeoutOrNull(60_000) { a.await() }; return Phone.has(c, permission)
        }
        /** Wakes the phone up and unlocks it, together with the person if it takes a finger or a code. */
        suspend fun wake(c: Context): Boolean {
            val guard = c.sys<KeyguardManager>(); if (!guard.isKeyguardLocked && c.sys<PowerManager>().isInteractive) return true
            val a = CompletableDeferred<Boolean>(); answer = a
            if (!Phone.open(c, Intent(c, Blink::class.java).putExtra("wake", true).addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION))) return false
            // Some phones never say how it went, so have a look as well.
            withTimeoutOrNull(90_000) { while (!a.isCompleted && (guard.isKeyguardLocked || !c.sys<PowerManager>().isInteractive)) delay(300); if (a.isCompleted) a.await() }; return !guard.isKeyguardLocked
        }
    }
}

/** Dolls back on screen after a restart, and forgotten timers rung. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action != Intent.ACTION_BOOT_COMPLETED && i.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        Laters.restore(c); val s = DollApp.store; if (s.on && (s.boot || i.action == Intent.ACTION_MY_PACKAGE_REPLACED) && !DollApp.shaky) DollService.start(c)
    }
}

/** Quick settings: dolls on or off. */
class OutTile : TileService() {
    override fun onStartListening() = paint()
    override fun onClick() {
        if (DollService.running) DollService.stop(this)
        else if (!DollService.start(this, seen = true)) { val i = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_IMMUTABLE)) else @Suppress("DEPRECATION") startActivityAndCollapse(i) }
        paint()
    }
    private fun paint() { qsTile?.apply { state = if (DollApp.store.on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE; updateTile() } }
}

/** Quick settings: Silent Mode. */
class SilentTile : TileService() {
    override fun onStartListening() = paint()
    override fun onClick() { DollApp.store.let { it.silent = !it.silent }; paint() }
    private fun paint() { qsTile?.apply { state = if (DollApp.store.silent) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE; updateTile() } }
}
