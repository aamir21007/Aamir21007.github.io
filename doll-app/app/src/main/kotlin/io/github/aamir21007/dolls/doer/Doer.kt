package io.github.aamir21007.dolls.doer

import android.Manifest
import android.app.NotificationManager
import android.app.SearchManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Rect
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.CallLog
import android.provider.MediaStore
import android.provider.Settings
import android.telecom.TelecomManager
import android.telecom.VideoProfile
import android.telephony.PhoneNumberUtils
import android.util.Log
import android.view.KeyEvent
import dolls.brain.*
import dolls.motion.Clip
import io.github.aamir21007.dolls.core.Chip
import io.github.aamir21007.dolls.core.Mode
import io.github.aamir21007.dolls.core.Speech
import io.github.aamir21007.dolls.core.Store
import io.github.aamir21007.dolls.stage.Blink
import io.github.aamir21007.dolls.sys
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * How something went. [say] is a line for the bubble, [quiet] hides it in Silent Mode, and [paper] goes on the notepad
 * instead. [shown]: it has already put something in the bubble itself. [stop]: whatever comes after it is off.
 */
class Outcome(val ok: Boolean, val say: String? = null, val clip: Clip? = null, val quiet: Boolean = true, val stop: Boolean = false, val shown: Boolean = false, val chips: List<Chip> = emptyList(), val paper: Speech.Paper? = null,
    /** What to ask when an answer could get it going again, and the likeliest answers. */ val stuck: String? = null, val options: List<String> = emptyList(),
    /** What comes next, now that this is done or that question has been answered. */ val then: List<Act> = emptyList(),
    /** Something to keep an eye on while life goes on. */ val tend: (suspend () -> Unit)? = null) {
    fun with(more: List<Act>) = Outcome(ok, say, clip, quiet, stop, shown, chips, paper, stuck, options, then + more, tend)
}

/** Carries out everything that happens outside the doll itself. */
class Doer(private val c: Context, private val store: Store) {
    private val audio = c.sys<AudioManager>()
    private val pm = c.packageManager
    private val hands get() = Hands.now

    private val done = Outcome(true)
    private fun ok(say: String, quiet: Boolean = true, clip: Clip? = null) = Outcome(true, say, clip, quiet)
    private fun no(say: String) = Outcome(false, say, quiet = false)
    private fun go(vararg tries: Intent): Boolean = Phone.open(c, *tries)
    private val FILM = Regex("\\b(?:movies?|films?|series|season|episode|web ?series|show|serial|cinema)\\b", RegexOption.IGNORE_CASE)
    /** Numbers for calls for help. */
    private val HELP = setOf("112", "911", "999", "15", "1122", "115", "100", "101", "102", "108", "110", "118", "119", "000", "111")
    private fun view(u: String, app: String? = null) = Intent(Intent.ACTION_VIEW, Uri.parse(u)).apply { if (app != null) setPackage(app) }
    private fun enc(s: String) = Uri.encode(s)
    private val noHands get() = if (io.github.aamir21007.dolls.BuildConfig.HANDS) no("I need my *hands* for that.| Switch them on in the settings!") else no("I can't press buttons in this edition.| Everything else works!")

    /** A short description of what is about to happen, for the "busy" bubble. */
    fun title(a: Act): String = when (a) {
        is Act.Open -> "Opening ${a.app.label}"; is Act.Agenda -> "Opening your calendar"; is Act.Snooze -> "Snoozing"; is Act.Search -> if (a.what.startsWith("site:")) "Looking for “${a.what.substringAfter(' ')}” on ${a.what.substring(5).substringBefore(' ')}" else "Looking for “${a.what}”" + (a.app?.let { " in ${it.label}" } ?: ""); is Act.Go -> "Finding the way"; is Act.Play -> if (a.what.isBlank()) "Music!" else "Playing ${a.what}"; is Act.Watch -> "Finding “${a.what}”"; is Act.Media -> "On it"
        is Act.Call -> "Calling ${a.who.name}"; is Act.About -> "Finding ${a.app.label}"; is Act.Send -> "Writing to ${a.who.name}"; is Act.Mail -> "Writing an email"; is Act.Tap, is Act.TapNumber -> "Pressing it"; is Act.Pick -> if (a.what.isBlank()) "Picking that one" else "Picking the right one"; is Act.Start -> "Pressing play"; is Act.Part -> "Opening ${a.name.removePrefix("my ")}" + (a.app?.let { " in ${it.label}" } ?: ""); is Act.Talk -> "Opening the chat with ${a.who.name}"; is Act.Skip -> "Getting that out of the way"; is Act.Site -> "Opening ${a.address}"; is Act.Type -> "Typing"; is Act.Scroll, is Act.Swipe -> "Scrolling"; is Act.Panel -> "Finding ${a.sheet.label}"
        is Act.Wait -> "Waiting ${Times.show(a.seconds)}"; is Act.Here -> if (a.text.isEmpty()) "Sending it" else if (a.comment) "Writing a comment" else "Writing it here"; is Act.Show -> "Looking for “${a.what}”"; is Act.Each -> if (a.what.isBlank()) "Picking them all" else "Picking “${a.what}”"
        is Act.Shoot -> when (a.kind) { "photo" -> "Taking a picture"; "voice" -> "Opening the recorder"; else -> "Opening the camera" }
        else -> "On it"
    }

    suspend fun act(a: Act, spark: suspend (Hands.Target) -> Unit): Outcome = carry(a, spark).also { note("${if (it.ok) "did" else if (it.stuck != null) "asks about" else "gave up on"} ${a.javaClass.name.substringAfterLast('$').substringAfterLast('.')}") }
    private suspend fun carry(a: Act, spark: suspend (Hands.Target) -> Unit): Outcome = when (a) {
        is Act.Open -> launch(a.app, spark)
        is Act.Here -> here(a, spark)
        is Act.Show -> show(a, spark)
        is Act.Each -> each(a, spark)
        is Act.Search -> search(a, spark)
        is Act.Site -> site(a)
        is Act.Pick -> { val app = a.app; if (app != null) { val o = open(app); if (o.ok) { waitFor(7000) { hands?.front == app.id.substringBefore('/') }; rest(1500); pick(a, spark) } else o } else pick(a, spark) }
        is Act.Part -> part(a, spark)
        is Act.Talk -> { val app = chat(); if (if (a.via == Via.WHATSAPP && app != null) go(view("https://api.whatsapp.com/send?phone=${international(a.who.number).removePrefix("+")}", app)) else go(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", a.who.number, null)))) done else no("I couldn't open that chat.") }
        is Act.Start -> start(spark)
        is Act.Skip -> skip(spark)
        is Act.Go -> if (go(*(if (a.near) arrayOf(view("geo:0,0?q=${enc(a.place)}")) else if (a.place.isBlank()) arrayOf(view("geo:0,0")) else arrayOf(view("google.navigation:q=${enc(a.place)}"), view("geo:0,0?q=${enc(a.place)}"))), view("https://www.google.com/maps/search/?api=1&query=${enc(a.place)}"))) done else no("I couldn't find a map app.")
        is Act.Play -> play(a, spark)
        is Act.Watch -> watch(a, spark)
        is Act.Media -> { key(when (a.key) { Key.PLAY -> KeyEvent.KEYCODE_MEDIA_PLAY; Key.PAUSE -> KeyEvent.KEYCODE_MEDIA_PAUSE; Key.NEXT -> KeyEvent.KEYCODE_MEDIA_NEXT; Key.PREVIOUS -> KeyEvent.KEYCODE_MEDIA_PREVIOUS; Key.STOP -> KeyEvent.KEYCODE_MEDIA_STOP; Key.FORWARD -> KeyEvent.KEYCODE_MEDIA_FAST_FORWARD; Key.REWIND -> KeyEvent.KEYCODE_MEDIA_REWIND }); if (a.key == Key.PLAY && !waitFor(2600) { playing }) play(Act.Play(""), spark) else done }
        is Act.Call -> call(a, spark)
        is Act.Send -> send(a, spark)
        is Act.Mail -> if (go(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${a.who?.email.orEmpty()}")).putExtra(Intent.EXTRA_SUBJECT, a.subject).putExtra(Intent.EXTRA_TEXT, a.body))) done else no("I couldn't find an email app.")
        is Act.Alarm -> alarm(a)
        is Act.Timer -> { Laters.add(c, System.currentTimeMillis() + a.seconds * 1000L, a.label, true); ok("*${Times.show(a.seconds)}*.| Starting… *now!*", clip = Clip.SALUTE) }
        is Act.Remind -> { val at = a.at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(); Laters.add(c, at, a.what, false, a.days, a.everySeconds); ok("I'll remind you *${whenever(a.at, a.days)}*.", clip = Clip.SALUTE) }
        is Act.At -> { Laters.add(c, a.at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), a.say, false, a.days, order = true); ok("*${whenever(a.at, a.days).replaceFirstChar { it.uppercase() }}*:| “${a.say}”. Leave it to me!", clip = Clip.SALUTE) }
        is Act.Event -> { val i = Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI).putExtra(CalendarContract.Events.TITLE, a.title); a.at?.let { i.putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, it.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()) }; if (go(i)) done else no("I couldn't find a calendar app.") }
        is Act.Snooze -> if (go(Intent(AlarmClock.ACTION_SNOOZE_ALARM).putExtra(AlarmClock.EXTRA_ALARM_SNOOZE_DURATION, a.minutes))) done else no("Your clock app doesn't let me *snooze.*")
        is Act.Calls -> if (go(Intent(Intent.ACTION_VIEW).setType(CallLog.Calls.CONTENT_TYPE), Intent(Intent.ACTION_DIAL))) done else no("I couldn't find the *phone* app.")
        is Act.Agenda -> { val at = a.day.atTime(8, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(); if (go(view("content://com.android.calendar/time/$at"), Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR))) done else no("I couldn't find a calendar app.") }
        is Act.Unset, is Act.Left -> if (go(Intent(AlarmClock.ACTION_SHOW_ALARMS))) ok("Alarms live in your *clock app.*| Here they are!", quiet = false) else no("I couldn't find a clock app.")
        is Act.Torch -> torch(a.on)
        is Act.Turn -> tweak { r -> Settings.System.putInt(r, Settings.System.ACCELEROMETER_ROTATION, if (a.on) 1 else 0); ok(if (a.on) "Now turn the phone *sideways!*" else "The screen stays _put._") }
        is Act.Letters -> tweak { r ->
            val now = Settings.System.getFloat(r, Settings.System.FONT_SCALE, 1f); val to = when (a.level) { Level.UP -> now + 0.15f; Level.DOWN -> now - 0.15f; else -> 1f }.coerceIn(0.85f, 1.6f)
            Settings.System.putFloat(r, Settings.System.FONT_SCALE, to); ok("Letters at *${Math.round(to * 100)}%*.")
        }
        is Act.About -> if (go(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", a.app.id.substringBefore('/'), null)))) ok("Here's its page.| *Uninstall* is up to you!", quiet = false) else no("I couldn't open that page.")
        is Act.Volume -> volume(a)
        is Act.Bright -> bright(a)
        is Act.Ringer -> ringer(a.mode)
        is Act.Quiet -> { val n = c.sys<NotificationManager>(); if (!n.isNotificationPolicyAccessGranted) { Phone.askQuiet(c); no("Flip the switch next to my name,| then ask me again.") } else { n.setInterruptionFilter(if (a.on) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL); ok(if (a.on) "_Do not disturb._| Shh." else "The world may call again!") } }
        is Act.Panel -> (if (swift && a.sheet == Sheet.SETTINGS) entry(Intent(Settings.ACTION_SETTINGS))?.takeIf { hands?.front != it.id.substringBefore('/') } else null)?.let { launch(it, spark) } ?: panel(a)
        is Act.Shoot -> shoot(a.kind, spark)
        is Act.Hand -> hand(a.press)
        is Act.Tap -> tap(a, spark)
        is Act.TapNumber -> { val h = hands; if (h == null) noHands else { val t = h.number(a.n); if (t == null) no("I can't see a number ${a.n}.") else { spark(t); h.numbers(false); if (h.tap(t)) done else no("Number ${a.n} won't budge.") } } }
        is Act.Type -> { val h = hands; if (h == null) noHands else if (h.type(a.text) || write(h, a.text, spark)) done else no(if (shut(h)) alone else "Tap into a text box first,| then I'll type.") }
        is Act.Scroll -> { val h = hands; if (h == null) noHands else { var moved = h.scroll(a.dir); if (a.toEnd) { var n = 0; while (moved && n++ < 40) { delay(160); moved = h.scroll(a.dir) }; moved = true }; if (h.numbered) { delay(600); h.numbers(true) }; if (moved) done else no("That's as far as it goes.") } }
        is Act.Swipe -> { val h = hands; if (h == null) noHands else { h.swipe(a.dir); done } }
        is Act.Note -> { store.notes = listOf(a.text) + store.notes; ok("Noted!| “${a.text}”", clip = Clip.SALUTE) }
        is Act.ListAdd -> { store.list = store.list + a.items.filter { i -> store.list.none { it.equals(i, true) } }; ok(if (a.items.size == 1) "*${a.items[0]}*: on the list." else "${a.items.size} things on the list.", clip = Clip.SALUTE) }
        is Act.ListCut -> {
            val gone = store.list.filter { i -> a.items.any { it.equals(i, true) || Like.score(Like.plain(it), i) > 0.86f } }
            if (gone.isEmpty()) no("“${a.items.firstOrNull().orEmpty()}” isn't on the list.") else { store.list = store.list.filter { it !in gone }; ok("*${gone.joinToString(", ")}*: crossed off." + if (store.list.isEmpty()) "| That was the *last* one!" else "", clip = Clip.PROUD) }
        }
        is Act.ListClear -> { store.list = emptyList(); ok("A fresh list!| Crumple, *toss*.") }
        is Act.Tell -> tell(a.fact)
        is Act.Say -> Outcome(true, a.text, Clip.entries.firstOrNull { it.name == a.clip }, quiet = false)
        is Act.Cannot -> no(a.why)
        is Act.Silent -> { store.silent = a.on; if (a.on) Outcome(true, clip = Clip.NOD) else ok("My voice is *back!*") }
        is Act.Theme -> { store.mode = when (a.dark) { true -> Mode.NIGHT; false -> Mode.DAY; null -> if (store.mode == Mode.NIGHT) Mode.DAY else Mode.NIGHT }; ok(if (store.mode == Mode.NIGHT) "Lights _down._" else "Lights *up!*") }
        is Act.Wait -> { delay(a.seconds * 1000L); done }
        else -> done
    }

    private inline fun tweak(what: (android.content.ContentResolver) -> Outcome): Outcome { if (!Phone.brightness(c)) { Phone.askBrightness(c); return no("Allow me to change that,| then ask me again.") }; return runCatching { what(c.contentResolver) }.getOrElse { no("The phone won't let me change that.") } }

    /** Waits until a call is over: nobody wants music or another app in the middle of it. */
    suspend fun over() { if (waitFor(12_000) { audio.mode != AudioManager.MODE_NORMAL }) { while (audio.mode != AudioManager.MODE_NORMAL) delay(700); delay(900) } }

    private suspend fun call(a: Act.Call, spark: suspend (Hands.Target) -> Unit): Outcome {
        val chat = if (a.via == Via.WHATSAPP) listOf("com.whatsapp", "com.whatsapp.w4b").firstOrNull { pm.getLaunchIntentForPackage(it) != null } else null
        if (chat != null) {
            val n = international(a.who.number); Phone.chatCall(c, chat, n, a.video)?.let { if (go(it)) return done }
            // WhatsApp has no entry for this number: open the chat, where the button is.
            if (!go(view("https://api.whatsapp.com/send?phone=${n.removePrefix("+")}", chat))) return no("WhatsApp won't open.")
            val h = hands; var t: Hands.Target? = null; if (h != null) waitFor(7000) { t = h.find(if (a.video) "video call" else "voice call"); t != null }
            val b = t ?: return ok("Here's the chat.| The call button is at the *top!*", quiet = false)
            spark(b); return if (h!!.tap(b)) done else ok("Here's the chat.| The call button is at the *top!*", quiet = false)
        }
        if (a.via == Via.WHATSAPP && !a.video) return no("WhatsApp isn't on this phone.")
        val u = Uri.fromParts("tel", a.who.number, null)
        // Android leaves calls for help to the person's own finger. The number stands there, ready to go.
        if (a.who.number in HELP) return if (go(Intent(Intent.ACTION_DIAL, u))) ok("Press the *green button!*| 112 gets you help in most countries.", quiet = false) else no("This phone can't make calls.")
        val tries = if (Phone.calls(c)) listOf(Intent(Intent.ACTION_CALL, u), Intent(Intent.ACTION_DIAL, u)) else listOf(Intent(Intent.ACTION_DIAL, u))
        if (a.video) tries.forEach { it.putExtra(TelecomManager.EXTRA_START_CALL_WITH_VIDEO_STATE, VideoProfile.STATE_BIDIRECTIONAL) }
        return if (go(*tries.toTypedArray())) done else no("This phone can't make calls.")
    }

    /** Whoever answers to [i], as the app it is on the home screen. With a rocket on, that is where the way leads. */
    private fun entry(i: Intent): App? = if (!swift) null else runCatching {
        val pack = pm.resolveActivity(i, 0)?.activityInfo?.packageName; val e = pack?.let(pm::getLaunchIntentForPackage)?.component
        e?.let { App(pm.getActivityInfo(it, 0).loadLabel(pm).toString(), it.flattenToString()) }
    }.getOrNull()
    private fun open(a: App): Outcome {
        val (pack, cls) = a.id.split('/', limit = 2).let { it[0] to it.getOrNull(1) }
        val tries = listOfNotNull(cls?.let { Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(ComponentName(pack, it)).addFlags(Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED) }, pm.getLaunchIntentForPackage(pack))
        return if (go(*tries.toTypedArray())) done else no("${a.label} won't open.")
    }

    private suspend fun search(a: Act.Search, spark: suspend (Hands.Target) -> Unit): Outcome {
        val q = enc(a.what); val ok = when (a.where) {
            Where.WEB -> go(Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, a.what), view("https://www.google.com/search?q=$q"))
            Where.IMAGES -> go(view("https://www.google.com/search?tbm=isch&q=$q"))
            Where.YOUTUBE -> go(Intent(Intent.ACTION_SEARCH).setPackage("com.google.android.youtube").putExtra("query", a.what), view("https://www.youtube.com/results?search_query=$q"))
            Where.MAPS -> go(view("geo:0,0?q=$q"), view("https://www.google.com/maps/search/?api=1&query=$q"))
            Where.STORE -> go(view("market://search?q=$q"), view("https://play.google.com/store/search?q=$q"))
            Where.SPOTIFY -> go(view("spotify:search:$q"), view("https://open.spotify.com/search/$q"))
            Where.WIKI -> go(view("https://en.wikipedia.org/w/index.php?search=$q"))
            Where.APP -> return inside(a, spark)
        }
        if (ok) sought(a.what.substringAfter(' ').takeIf { a.what.startsWith("site:") } ?: a.what)
        return if (ok) done else no("I couldn't find anything to search with.")
    }

    // ---- Finding the way through an app that nobody has explained --------------------------------------

    /** Skydive Mode: no waiting for its own sake, and apps are opened by their picture on the home screen. */
    var swift = false
    /** Reading a page takes a moment. The doll goes on moving meanwhile. In Skydive Mode it has often been read already. */
    private suspend fun see(h: Hands) = h.sight ?: quick { h.look() }
    private suspend fun <T> quick(f: () -> T): T = withContext(Dispatchers.Default) { f() }
    /** A page gets a moment to follow. Whatever comes next looks again anyway until it is there, so this is short. */
    private suspend fun rest(ms: Long) = delay(if (swift) maxOf(60, ms / 4) else ms / 2)
    /** Tries again and again until there is something, or [ms] are over. */
    private suspend fun <T : Any> within(ms: Long, f: suspend () -> T?): T? { val end = System.currentTimeMillis() + ms; while (true) { f()?.let { return it }; if (System.currentTimeMillis() >= end) return null; delay(if (swift) 60 else 120) } }
    private fun Hands.Page.things(): List<Pick.Thing> { val m = c.resources.displayMetrics; val w = m.widthPixels.toFloat(); val h = m.heightPixels.toFloat(); return items.map { Pick.Thing(it.label, it.at.left / w, it.at.top / h, it.at.width() / w, it.at.height() / h, it.field) } }
    /** Something about [what] is there, and not only in the line it was typed into. */
    private fun Hands.Page.shows(what: String) = what.lowercase().split(' ').filter { it.length > 2 }.ifEmpty { listOf(what.lowercase()) }.let { w -> items.any { !it.field && it.label.lowercase().let { l -> w.any { x -> x in l } } } }
    /** Looks for something until it is there and has come to rest: lists jump about while they load. [over]: the page itself says that nothing will come. */
    private suspend fun spot(h: Hands, ms: Long, over: (Hands.Page) -> Boolean = { false }, what: (List<Pick.Thing>) -> Int?): Hands.Target? {
        var last: Hands.Target? = null; val end = System.currentTimeMillis() + ms
        while (true) {
            val p = see(h); val now = what(p.things())?.let { p.items[it] }; val was = last
            if (now != null && was != null && now.label == was.label && Math.abs(now.at.top - was.at.top) < 8) return now
            last = now; if (System.currentTimeMillis() > end || now == null && over(p)) return now; delay(if (swift) 110 else 260)
        }
    }
    private suspend fun press(h: Hands, t: Hands.Target, spark: suspend (Hands.Target) -> Unit): Boolean { spark(t); return h.tap(t).also { note("pressed “${t.label.take(80)}”: $it") } }
    /** What is on somebody's screen has no place in a log. Only the test robot asks for it. */
    private fun note(what: String) { if (Log.isLoggable("dolls", Log.DEBUG)) Log.d("dolls", "step $what") }
    /** Some app is playing a song or a film. The dolls' own noises do not count. */
    private val playing get() = audio.activePlaybackConfigurations.any { it.audioAttributes.usage == AudioAttributes.USAGE_MEDIA }

    /** What was looked for last. Nothing is picked before the page shows it: until then the old one is still there. */
    private var sought = ""; private var since = 0L
    private fun sought(what: String) { sought = what; since = System.currentTimeMillis() }
    /** The website that was opened last. */
    private var place = ""

    private suspend fun site(a: Act.Site): Outcome {
        val i = view("https://${a.address}"); val web = pm.resolveActivity(i, 0)?.activityInfo?.packageName; if (!go(i)) return no("I couldn't open a browser.")
        place = a.address.substringBefore('/'); val h = hands; if (h != null) { waitFor(6000) { h.front == web }; rest(1400) }; return done
    }

    /** Searches inside an app: by the front door if it has one, by hand if not. Without an app, on the page that is open. */
    private suspend fun inside(a: Act.Search, spark: suspend (Hands.Target) -> Unit): Outcome {
        val app = a.app; val pack = app?.id?.substringBefore('/')
        if (app != null) {
            val i = Intent(Intent.ACTION_SEARCH).setPackage(pack).putExtra(SearchManager.QUERY, a.what).putExtra("query", a.what)
            if (pm.queryIntentActivities(i, 0).isNotEmpty() && go(i)) { sought(a.what); return done }
            val opened = open(app); if (!opened.ok) return opened; val h = hands ?: return ok("Here's ${app.label}.| The searching is up to you!", quiet = false)
            waitFor(7000) { h.front == pack }; rest(700)
        }
        // The browser can search a single website just as well.
        suspend fun web() = search(Act.Search((if (place.isEmpty()) "" else "site:$place ") + a.what, Where.WEB), spark)
        val h = hands ?: return web(); var tries = 0; var back = 0
        val begun = System.currentTimeMillis(); val end = begun + 9000; var round = -1
        while (++round < 5 || System.currentTimeMillis() < end) {
            val p = see(h); val all = p.things()
            Pick.family(p.text, all).takeIf { it.isNotEmpty() }?.let { return Outcome(false, "Who's watching?", stuck = "*Who's watching?*", options = it, then = listOf(Act.Wait(2), a.copy(app = null))) }
            val t = Pick.search(all)?.let { p.items[it] }
            // The cursor is waiting already, or here is a line to write in.
            if (t?.field == true || tries > 0 && h.cursor) { if (t?.field == true) press(h, t, spark); rest(250); if (h.fill(t?.takeIf { it.field }, a.what)) { note("wrote ${a.what}"); rest(450); enter(h, a.what, spark); sought(a.what); return done } }
            if (t != null && !t.field && tries < 3) { tries++; press(h, t, spark); waitFor(2200) { h.cursor } }
            else {
                val off = Pick.away(all)
                if (off != null) press(h, p.items[off], spark)
                // Apps come back on the page they were left on, and that may be deep inside. From there it goes back step by step, until the search is in sight.
                else if (app != null && t == null && back < 4 && all.size > 3 && h.front == pack && (round > 0 && Pick.deep(all) || System.currentTimeMillis() - begun > 3500)) {
                    back++; h.press(Press.BACK); rest(700); note("one page back")
                    if (home(h.front)) { back = 4; open(app); waitFor(4000) { h.front == pack } }
                }
                if (app == null && round >= 2 && Pick.web(all)) return web(); rest(900)
            }
            rest(300)
        }
        h.numbers(true); return Outcome(false, "I can't find the *search* here.", stuck = "I can't find the *search* here.| Which *number* is it?", options = listOf("Skip it"), then = listOf(Act.Wait(1), Act.Type(a.what), Act.Hand(Press.ENTER)))
    }
    /** Nobody has tapped into a line yet: into the one that asks for words, then. */
    private suspend fun write(h: Hands, text: String, spark: suspend (Hands.Target) -> Unit): Boolean {
        val p = see(h); val t = p.items.firstOrNull { it.field && !it.secret && it.label != Pick.ADDRESS } ?: p.items.lastOrNull { LINE.matches(it.label.trim()) } ?: painted(h) ?: return false
        press(h, t, spark); waitFor(2500) { h.cursor }; rest(250); return h.type(text)
    }
    /** Some apps only paint a text box, and put a real one in its place once a finger touches it. Its words are there, but nothing that could be pressed. */
    private suspend fun painted(h: Hands): Hands.Target? = quick { BOXES.firstNotNullOfOrNull { n -> h.find(n)?.takeIf { LINE.matches(it.label.trim()) } } }
    private val BOXES = listOf("Text message", "RCS message", "Chat message", "Type a message", "Write a message", "Message")
    /** The app for texts is open, and it lets nobody write in there. Texts can go out without it. */
    private fun shut(h: Hands) = h.front.let { it != null && it == runCatching { android.provider.Telephony.Sms.getDefaultSmsPackage(c) }.getOrNull() }
    private val alone = "This app won't let me *write* in here.| Say “text Mom I'm on my way”, and I send it *myself.*"
    private val LINE = Regex("(?:(?:text|rcs|sms|chat|type|write|enter|send)(?: an?| your)? ?message|message|(?:add|write|leave) an? (?:public )?(?:comment|reply|note|caption|review|message)|comment|reply|(?:type|write) (?:here|something)|note|title|aa|search\\b.{0,40})[ .…:]*", RegexOption.IGNORE_CASE)
    /** Sends off what has been written: with the key on the keyboard, or with whatever the page has for it. */
    private suspend fun enter(h: Hands, what: String, spark: suspend (Hands.Target) -> Unit) {
        if (h.press(Press.ENTER)) return; val p = see(h); val i = p.items.indexOfFirst { !it.field && it.label.lowercase() in SENDS }.takeIf { it >= 0 } ?: p.items.indexOfFirst { !it.field && it.label.equals(what, true) }
        if (i >= 0) press(h, p.items[i], spark)
    }

    private suspend fun pick(a: Act.Pick, spark: suspend (Hands.Target) -> Unit): Outcome {
        val h = hands ?: return noHands; val named = a.what.isNotBlank(); val choose = { all: List<Pick.Thing> -> if (named) Pick.best(all, a.what) else Pick.nth(all, a.place) }
        if (System.currentTimeMillis() - since > 60_000) sought = ""
        // "No results": some pages say that for a moment while they are still looking, so it has to stay that way.
        var empty = 0L; val barren = { p: Hands.Page -> val now = System.currentTimeMillis(); if (sought.isEmpty() || !Pick.nothing(p.text)) empty = 0 else if (empty == 0L) empty = now; empty > 0 && now - empty > 2200 }
        if (sought.isNotEmpty() && System.currentTimeMillis() - since < 15_000) { val end = System.currentTimeMillis() + if (swift) 3500 else 4500; while (System.currentTimeMillis() < end) { val p = see(h); if (p.shows(sought) || barren(p)) break; delay(120) }; if (empty == 0L) rest(700) }
        var t = spot(h, if (named && a.place != 0) 5000 else if (swift) 6000 else 8000, barren, choose)
        if (t == null && barren(see(h))) { val x = sought; sought = ""; return Outcome(false, "*Nothing* came up for “$x”.", quiet = false) }
        // Something may be in the way, or it is further down.
        if (t == null) { val p = see(h); if (sought.isEmpty() || !p.shows(sought)) Pick.away(p.things())?.let { press(h, p.items[it], spark); rest(900); t = spot(h, 2500, what = choose) } }
        if (t == null && named && a.place != 0) t = spot(h, 1500) { Pick.nth(it, a.place) }
        if (t == null && named && h.scroll(Dir.DOWN)) { rest(900); t = spot(h, 2500, what = choose) }
        val x = t; if (x == null) { h.numbers(true); return Outcome(false, "I can't tell which one that is.", stuck = (if (named) "I can't see “${a.what}” here." else "I can't tell which one that is.") + "| Which *number* is it?", options = listOf("Skip it")) }
        press(h, x, spark)
        // That was only a suggestion for the search if the line still stands there, with the same words in it.
        if (named && x.label.equals(sought, true)) { delay(if (swift) 700 else 1200); val p = see(h); if (p.items.any { it.field && it.label.equals(sought, true) }) spot(h, 4000) { all -> Pick.best(all, a.what)?.takeIf { !all[it].label.equals(sought, true) } }?.let { press(h, it, spark) } }
        sought = ""; val app = h.front; note("picked in $app"); return Outcome(true, tend = if (app == Phone.TUBE || app in Phone.FILMS) ({ ads(h, app) }) else null)
    }
    /** To a part of an app: by its tab, or through what is one's own there. What has no button is searched for. */
    private suspend fun part(a: Act.Part, spark: suspend (Hands.Target) -> Unit): Outcome {
        val app = a.app; if (app != null) { val o = open(app); if (!o.ok) return o }
        val h = hands ?: return if (app == null) noHands else ok("Here's ${app.label}.| The way to *${a.name}* is yours!", quiet = false)
        if (app != null) { waitFor(7000) { h.front == app.id.substringBefore('/') }; rest(700) }
        if (app != null && !Pick.known(a.name)) {
            spot(h, 1600) { Pick.part(it, a.name) }?.let { return if (press(h, it, spark)) done else no("That won't budge.") }
            return search(Brain.inside(app, a.name.replace(KIND, "")), spark).let { if (it.ok) it.with(listOf(Act.Pick(a.name))) else it }
        }
        var own = false; var pages = 0
        for (round in 0..7) {
            spot(h, if (round == 0) 3500 else 1300) { Pick.part(it, a.name) }?.let { return if (press(h, it, spark)) done else no("That won't budge.") }
            val p = see(h); val all = p.things()
            Pick.family(p.text, all).takeIf { it.isNotEmpty() }?.let { return Outcome(false, "Who's watching?", stuck = "*Who's watching?*", options = it, then = listOf(Act.Wait(2), a.copy(app = null))) }
            val away = Pick.away(all); val me = if (own) null else Pick.mine(all)
            if (away != null) { press(h, p.items[away], spark); rest(900) } else if (me != null) { own = true; press(h, p.items[me], spark); rest(1300) } else if (pages++ < 3 && h.scroll(Dir.DOWN)) rest(700) else break
        }
        h.numbers(true); return Outcome(false, "I can't find “${a.name}”.", stuck = "I can't see “${a.name}” here.| Which *number* is it?", options = listOf("Skip it"))
    }
    private val KIND = Regex(" (?:profile|account|page|channel)$", RegexOption.IGNORE_CASE)
    /** Presses play on the page of a film. Some start all by themselves. */
    private suspend fun start(spark: suspend (Hands.Target) -> Unit): Outcome {
        val h = hands ?: return done; rest(1200); val end = System.currentTimeMillis() + 6000
        while (!playing && System.currentTimeMillis() < end) { val p = see(h); val i = Pick.start(p.things()); if (i != null && !playing) { press(h, p.items[i], spark); break }; delay(200) }
        return done
    }
    private suspend fun skip(spark: suspend (Hands.Target) -> Unit): Outcome {
        val h = hands ?: return noHands
        // The button for it often takes a few seconds to appear.
        val t = spot(h, 12_000) { Pick.skip(it) ?: Pick.away(it) } ?: return no("I can't see anything to *skip* here.")
        return if (press(h, t, spark)) done else no("That won't budge.")
    }
    /** Advertisements in front of a film are skipped as soon as the app allows it. */
    private suspend fun ads(h: Hands, app: String?) {
        val end = System.currentTimeMillis() + 75_000; delay(3000)
        while (System.currentTimeMillis() < end && h.front == app) { val p = see(h); Pick.skip(p.things())?.let { p.items[it] }?.takeIf { app == Phone.TUBE || AD.containsMatchIn(it.label) }?.let { h.tap(it); delay(1500) }; delay(1100) }
    }
    private val AD = Regex("\\bad(?:s|vertisement)?\\b", RegexOption.IGNORE_CASE); private val SENDS = setOf("search", "go", "submit", "done", "enter", "submit search", "search button")

    private suspend fun play(a: Act.Play, spark: suspend (Hands.Target) -> Unit): Outcome {
        val app = a.app ?: Phone.players(c).let { l -> l.firstOrNull { it.id == store.player } ?: l.firstOrNull() }; val fits = Outcome(true, clip = Clip.DANCE_BOUNCE)
        if (app == null) return if (go(view("https://www.youtube.com/results?search_query=${enc(a.what.ifBlank { MIX })}"))) done else no("I couldn't find a music app.")
        val pack = app.id.substringBefore('/'); if (pack == Phone.TUBE) return watch(Act.Watch(a.what.ifBlank { MIX }, app), spark)
        fun ask(what: String) = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).setPackage(pack).putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*").putExtra(SearchManager.QUERY, what)
        if (a.what.isBlank()) { if (!go(ask("")) && !open(app).ok) return no("${app.label} won't open."); if (!waitFor(5000) { playing }) key(KeyEvent.KEYCODE_MEDIA_PLAY); return fits }
        if (playing) { key(KeyEvent.KEYCODE_MEDIA_PAUSE); waitFor(1500) { !playing } }
        if (!go(ask(a.what))) return inside(Act.Search(a.what, Where.APP, app), spark).let { if (hands == null) it else it.with(listOf(Act.Pick(a.what, 1), Act.Start)) }
        // Most of them start by themselves. The others show what they have found.
        return if (waitFor(8000) { playing } || hands == null) fits else fits.with(listOf(Act.Pick(a.what, 1), Act.Start))
    }
    /** For "play some music", when there is only YouTube to play it. */
    private val MIX = "music mix"

    private fun key(code: Int) { audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code)); audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code)) }

    /** Where to look for [what]: films have apps of their own, YouTube has everything else. */
    fun cinemas(what: String): List<App> = Phone.cinemas(c).let { l -> if (FILM.containsMatchIn(what)) l else l.filter { it.id.startsWith("${Phone.TUBE}/") } }
    private suspend fun watch(a: Act.Watch, spark: suspend (Hands.Target) -> Unit): Outcome {
        val app = a.app; val what = a.what.replace(Regex(" (?:full )?(?:movie|film)$", RegexOption.IGNORE_CASE), "")
        val r = if (app == null || app.id.startsWith("${Phone.TUBE}/")) search(Act.Search(a.what, Where.YOUTUBE), spark) else inside(Act.Search(what, Where.APP, app), spark)
        return if (hands != null) r.with(listOf(Act.Pick(what, 1), Act.Start)) else if (r.ok && r.say == null) ok("Here's what I've *found.*| Tap the one you like!", quiet = false) else r
    }

    /** Whether there is a WhatsApp to send with. */
    val chats get() = chat() != null
    private fun chat(): String? = listOf("com.whatsapp", "com.whatsapp.w4b").firstOrNull { pm.getLaunchIntentForPackage(it) != null }
    private suspend fun send(a: Act.Send, spark: suspend (Hands.Target) -> Unit): Outcome {
        val sent = Outcome(true, "Sent to *${a.who.name}!*", Clip.SEND)
        if (a.via == Via.SMS) {
            // Straight from here if Android allows it: nothing opens, and nobody has to press anything.
            if (Texts.possible(c) && Texts.needs.all { Blink.allow(c, it) }) return Texts.send(c, a.who.number, a.body)?.let { why -> Outcome(false, "Not sent.| $why", stuck = "“${a.body}” didn't go out.| $why", options = if (chat() != null) listOf("Try again", "Send it on WhatsApp") else listOf("Try again")) } ?: sent
            if (!go(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", a.who.number, null)).putExtra("sms_body", a.body))) return no("I couldn't find a messages app.")
        } else {
            val app = chat() ?: return Outcome(false, "WhatsApp isn't on this phone.", stuck = "WhatsApp isn't on this phone.| Send it as a *text* instead?", options = listOf("Yes, as a text"))
            if (!go(view("https://api.whatsapp.com/send?phone=${international(a.who.number).removePrefix("+")}&text=${enc(a.body)}", app))) return no("WhatsApp won't open.")
        }
        val h = hands ?: return Outcome(true, "It's all written.| Just press *send!*", quiet = false)
        val pack = if (a.via == Via.WHATSAPP) chat() else null
        // Wait for the chat to open with the words in it, then press the button everyone knows.
        var t: Hands.Target? = null; var gone = false
        waitFor(14_000) { t = if (pack == null || h.front == pack) h.sendButton() else null; if (t == null && pack != null && h.front == pack) gone = h.read().let { "on WhatsApp" in it && ("isn't" in it || "isn’t" in it || "not on" in it) }; t != null || gone }
        if (gone) { h.find("OK")?.let(h::tap); return Outcome(false, "*${a.who.name}* isn't on WhatsApp.", stuck = "*${a.who.name}* isn't on WhatsApp.| Send it as a *text* instead?", options = listOf("Yes, as a text")) }
        val b = t ?: return Outcome(false, "I can't find the *send* button.", stuck = "It's written, but I can't find the *send* button.| What should I press?")
        spark(b)
        // The button goes away once the message is out. If it stays, it gets another press.
        repeat(3) { val now = h.sendButton() ?: return sent; h.tap(now); if (waitFor(1600) { h.sendButton() == null }) return sent }
        return Outcome(false, "The *send* button won't budge.", quiet = false)
    }
    private fun international(n: String): String {
        val iso = Phone.lands(c).firstOrNull() ?: Locale.getDefault().country.ifBlank { "US" }
        return PhoneNumberUtils.formatNumberToE164(n, iso) ?: n.filter { it.isDigit() || it == '+' }
    }

    private fun alarm(a: Act.Alarm): Outcome {
        val days = ArrayList(a.days.map { it.value % 7 + 1 })
        val i = Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, a.hour).putExtra(AlarmClock.EXTRA_MINUTES, a.minute).putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        if (a.label.isNotBlank()) i.putExtra(AlarmClock.EXTRA_MESSAGE, a.label); if (days.isNotEmpty()) i.putIntegerArrayListExtra(AlarmClock.EXTRA_DAYS, days)
        return if (go(i)) ok("Alarm set for *${clock(LocalTime.of(a.hour, a.minute))}*.", clip = Clip.SALUTE) else no("I couldn't find a clock app.")
    }

    private var lit = false
    private fun torch(on: Boolean?): Outcome = runCatching {
        val m = c.sys<CameraManager>(); val id = m.cameraIdList.first { m.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
        val want = on ?: !lit; m.setTorchMode(id, want); lit = want; if (want) ok("Let there be *light!*") else ok("_Lights out._")
    }.getOrElse { no("This phone has no torch I can reach.") }

    private fun volume(a: Act.Volume): Outcome {
        val s = AudioManager.STREAM_MUSIC; val max = audio.getStreamMaxVolume(s); val now = audio.getStreamVolume(s); val step = maxOf(1, max / 6)
        val to = when (a.level) { Level.SET -> (max * a.percent / 100f + 0.5f).toInt(); Level.UP -> now + (if (a.percent > 0) max * a.percent / 100 else step); Level.DOWN -> now - (if (a.percent > 0) max * a.percent / 100 else step); Level.MAX -> max; Level.MIN -> 1; Level.MUTE -> 0; Level.UNMUTE -> if (now == 0) max / 2 else now }.coerceIn(0, max)
        return runCatching { audio.setStreamVolume(s, to, AudioManager.FLAG_SHOW_UI); ok(if (to == 0) "_Silence._" else if (to == max) "*FULL POWER!*" else "Volume ${to * 100 / max}%.") }.getOrElse { no("The phone won't let me touch the volume right now.") }
    }

    private fun bright(a: Act.Bright): Outcome {
        if (!Phone.brightness(c)) { Phone.askBrightness(c); return no("Allow me to change that,| then ask me again.") }
        val r = c.contentResolver; val now = Settings.System.getInt(r, Settings.System.SCREEN_BRIGHTNESS, 128)
        // The scale is not even: the lower half of the range is where most of the visible change happens.
        fun value(p: Int) = (255 * Math.pow(p / 100.0, 2.2)).toInt().coerceIn(3, 255)
        val percent = (Math.pow(now / 255.0, 1 / 2.2) * 100).toInt()
        val to = when (a.level) { Level.SET -> a.percent; Level.UP -> percent + (if (a.percent > 0) a.percent else 20); Level.DOWN -> percent - (if (a.percent > 0) a.percent else 20); Level.MAX, Level.UNMUTE -> 100; Level.MIN, Level.MUTE -> 5 }.coerceIn(3, 100)
        Settings.System.putInt(r, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL); Settings.System.putInt(r, Settings.System.SCREEN_BRIGHTNESS, value(to))
        return ok("Brightness $to%.")
    }

    private fun ringer(mode: Int): Outcome {
        if (mode == 0 && !Phone.quiet(c)) { Phone.askQuiet(c); return no("Flip the switch next to my name,| then ask me again.") }
        return runCatching { audio.ringerMode = when (mode) { 0 -> AudioManager.RINGER_MODE_SILENT; 1 -> AudioManager.RINGER_MODE_VIBRATE; else -> AudioManager.RINGER_MODE_NORMAL }; ok(when (mode) { 0 -> "_Shhh._"; 1 -> "^Bzzz^ mode."; else -> "Ring ring!| It's *on.*" }) }.getOrElse { Phone.askQuiet(c); no("The phone needs your okay for that first.") }
    }

    private suspend fun panel(a: Act.Panel): Outcome {
        val q = Build.VERSION.SDK_INT >= 29
        fun s(action: String) = Intent(action)
        val i = when (a.sheet) {
            Sheet.WIFI -> if (q) arrayOf(s(Settings.Panel.ACTION_WIFI), s(Settings.ACTION_WIFI_SETTINGS)) else arrayOf(s(Settings.ACTION_WIFI_SETTINGS))
            Sheet.DATA -> if (q) arrayOf(s(Settings.Panel.ACTION_INTERNET_CONNECTIVITY), s(Settings.ACTION_DATA_ROAMING_SETTINGS)) else arrayOf(s(Settings.ACTION_DATA_ROAMING_SETTINGS))
            Sheet.NFC -> if (q) arrayOf(s(Settings.Panel.ACTION_NFC), s(Settings.ACTION_NFC_SETTINGS)) else arrayOf(s(Settings.ACTION_NFC_SETTINGS))
            Sheet.SOUND -> arrayOf(s(Settings.ACTION_SOUND_SETTINGS)); Sheet.BLUETOOTH -> arrayOf(s(Settings.ACTION_BLUETOOTH_SETTINGS)); Sheet.PLANE -> arrayOf(s(Settings.ACTION_AIRPLANE_MODE_SETTINGS))
            Sheet.HOTSPOT -> arrayOf(Intent().setClassName("com.android.settings", "com.android.settings.TetherSettings"), s(Settings.ACTION_WIRELESS_SETTINGS))
            Sheet.LOCATION -> arrayOf(s(Settings.ACTION_LOCATION_SOURCE_SETTINGS)); Sheet.BATTERY -> arrayOf(s(Intent.ACTION_POWER_USAGE_SUMMARY), s(Settings.ACTION_BATTERY_SAVER_SETTINGS)); Sheet.DISPLAY, Sheet.DARK -> arrayOf(s(Settings.ACTION_DISPLAY_SETTINGS)); Sheet.APPS -> arrayOf(s(Settings.ACTION_APPLICATION_SETTINGS))
            Sheet.STORAGE -> arrayOf(s(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)); Sheet.LANGUAGE -> arrayOf(s(Settings.ACTION_LOCALE_SETTINGS)); Sheet.ACCESSIBILITY -> arrayOf(s(Settings.ACTION_ACCESSIBILITY_SETTINGS)); Sheet.PRIVACY -> arrayOf(s("android.settings.PRIVACY_SETTINGS"), s(Settings.ACTION_SECURITY_SETTINGS))
            Sheet.DATE -> arrayOf(s(Settings.ACTION_DATE_SETTINGS)); Sheet.UPDATE -> arrayOf(s("android.settings.SYSTEM_UPDATE_SETTINGS")); Sheet.WALLPAPER -> arrayOf(s(Intent.ACTION_SET_WALLPAPER)); Sheet.SETTINGS -> arrayOf()
        }
        if (a.sheet == Sheet.DARK && a.on == night) return ok("It's already *${if (night) "dark" else "light"}!*")
        if (!go(*i, s(Settings.ACTION_SETTINGS))) return no("I couldn't open that page.")
        val on = a.on ?: return done; val h = hands ?: return ok("Here's the switch.| It's yours to flip!", quiet = false)
        if (a.sheet == Sheet.DARK) return dark(h, on)
        delay(700); val r = within(1600) { h.flip(on) } ?: return ok("Here's the page.| The switch is yours!", quiet = false)
        delay(450); h.press(Press.BACK)
        return ok(if (r) "${a.sheet.label.replaceFirstChar { it.uppercase() }} is *${if (on) "on" else "off"}*." else "It was already ${if (on) "on" else "off"}!")
    }

    private val night get() = Resources.getSystem().configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    /** Every maker has another place for it: a switch in the row, a page of its own, or two pictures to choose from. */
    private suspend fun dark(h: Hands, on: Boolean): Outcome {
        delay(1100); val end = Outcome(true, if (on) "*Dark* it is." else "*Light* again!"); suspend fun there(ms: Long = 2200) = waitFor(ms) { night == on }
        repeat(3) { round ->
            if (h.flip(on, "dark") == true && there()) { delay(400); h.press(Press.BACK); return end }
            val p = see(h); val name = if (on) DARK else LIGHT
            p.items.firstOrNull { name.containsMatchIn(it.label) }?.let { h.tap(it); if (there(1300)) { delay(400); h.press(Press.BACK); return end }; delay(500); if (h.flip(on) == true && there()) { delay(400); h.press(Press.BACK); h.press(Press.BACK); return end }; if (see(h).text != p.text) h.press(Press.BACK) }
            if (round < 2) { h.scroll(Dir.DOWN); delay(700) }
        }
        return ok("Here's the page.| The switch is yours!", quiet = false)
    }
    private val DARK = Regex("^(?:dark|night)(?: (?:mode|theme))?\\b", RegexOption.IGNORE_CASE); private val LIGHT = Regex("^(?:light|day)(?: (?:mode|theme))?(?:,|$)|^dark (?:mode|theme)\\b", RegexOption.IGNORE_CASE)

    private suspend fun shoot(kind: String, spark: suspend (Hands.Target) -> Unit): Outcome {
        val h = hands
        // With the camera open already, or as soon as it is: that is a job for a finger.
        suspend fun snap(ms: Long): Boolean { val t = if (h == null) null else within(ms) { quick { SHUTTER.firstNotNullOfOrNull { n -> h.find(n)?.takeIf { it.label.length < 40 } } } }; return t != null && press(h!!, t, spark) }
        if (kind == "photo" && h != null && camera(quick { h.front }) && snap(900)) return Outcome(true, clip = Clip.SELFIE)
        if (kind == "voice") { val i = Intent(MediaStore.Audio.Media.RECORD_SOUND_ACTION); return entry(i)?.let { launch(it, spark) } ?: if (go(i)) done else no("I couldn't find a *recorder* app.") }
        if (kind == "camera") entry(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))?.let { return launch(it, spark) }
        val i = if (kind == "video") Intent(MediaStore.INTENT_ACTION_VIDEO_CAMERA) else Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
        if (kind == "selfie") i.putExtra("android.intent.extras.CAMERA_FACING", 1).putExtra("android.intent.extras.LENS_FACING_FRONT", 1).putExtra("android.intent.extra.USE_FRONT_CAMERA", true)
        if (!go(i)) return no("I couldn't find a camera app.")
        if (kind == "photo" && h != null && waitFor(3500) { camera(h.front) }) { delay(900); if (snap(2500)) return Outcome(true, clip = Clip.SELFIE) }
        return Outcome(true, if (kind == "selfie") "Say *cheese!*" else null, if (kind == "selfie") Clip.SELFIE else null)
    }

    private val SHUTTER = listOf("Shutter", "Take photo", "Take picture", "Capture", "Shutter button", "Capture photo")
    private fun camera(app: String?) = app != null && ("camera" in app.lowercase() || app == pm.resolveActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), 0)?.activityInfo?.packageName)

    private suspend fun hand(p: Press): Outcome {
        if (p == Press.HOME) return if (go(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))) done else no("Home is hiding.")
        val h = hands ?: return noHands
        return when (p) {
            Press.NUMBERS -> { val n = h.numbers(true); if (n == 0) no("I can't see any buttons here.") else ok("Say “tap” and a number!", quiet = false) }
            Press.NUMBERS_OFF -> { h.numbers(false); done }
            Press.READ -> h.read().let { if (it.isBlank()) no("I can't read this page.") else Outcome(true, it, Clip.READ, quiet = false) }
            Press.CLEAR -> {
                if (!h.press(Press.RECENTS)) return no("I can't get to them.")
                delay(1200); var n = 0
                // Some phones keep the button for it behind the last app.
                while (true) { val p = see(h); val i = Pick.clear(p.things()); if (i != null) { delay(200); h.tap(p.items[i]); delay(700); return ok("All *tidied* away.", clip = Clip.PROUD) }; if (EMPTY.containsMatchIn(p.text)) { h.press(Press.HOME); return ok("Nothing was open!") }; if (n++ >= 12) break; h.swipe(Dir.RIGHT); delay(480) }
                h.press(Press.HOME); no("There's no button for that on this phone.")
            }
            Press.SHOT -> { delay(350); if (h.press(p)) done else no("Screenshots aren't allowed here.") }
            else -> if (h.press(p)) done else no("That button won't budge.")
        }
    }

    private val EMPTY = Regex("\\bno (?:recent|recently|open|running)\\b", RegexOption.IGNORE_CASE)

    private suspend fun tap(a: Act.Tap, spark: suspend (Hands.Target) -> Unit): Outcome {
        val h = hands ?: return noHands
        if ((a.label == "answer" || a.label == "decline" || a.label == "end call") && ringing(a.label)) return done
        CONTROLS[a.label]?.let { return control(h, a.label, it, spark) }
        // Not in sight? It may be just outside of the screen or further down the page. Come back if it is not there either.
        suspend fun look() = quick { h.find(a.label) ?: h.reveal(a.label) }?.let { r -> if (visible(r)) r else { delay(if (swift) 350 else 650); quick { h.find(a.label) } ?: r } }
        // A page that has only just been opened gets time to appear.
        var t = within(if (System.currentTimeMillis() - moved < 4000) 2200 else if (swift) 500 else 0) { quick { h.find(a.label) } } ?: look(); var pages = 0
        while (t == null && pages < 4 && quick { h.scroll(Dir.DOWN) }) { pages++; delay(if (swift) 420 else 650); t = look() }
        if (t == null) { repeat(pages) { quick { h.scroll(Dir.UP) }; delay(260) }; h.numbers(true); return Outcome(false, "I can't find “${a.label}”.", stuck = "I can't see “${a.label}” here.| Which *number* is it?", options = listOf("Skip it")) }
        spark(t)
        return if (h.tap(t, a.long)) { moved = System.currentTimeMillis(); note("tapped “${t.label.take(80)}”"); done } else no("“${t.label}” won't budge.")
    }
    /** When something was opened or pressed last: what comes now may still be on its way. */
    private var moved = 0L
    private fun visible(t: Hands.Target): Boolean { val m = c.resources.displayMetrics; return !t.at.isEmpty && t.at.top >= 0 && t.at.bottom <= m.heightPixels + 200 }

    /** What can be said about the page that is open: what stands on it, and whether somebody's chat is waiting for words. */
    fun scene(p: Hands.Page): Scene {
        val send = p.items.any { !it.field && POST.matches(it.label.trim()) }
        val chat = p.items.any { it.field && !it.secret && LINE.matches(it.label.trim()) && !SHELF.matches(it.label.trim()) } || p.cursor && send
        return Scene(p.app, p.items.filter { !it.secret && !it.field && it.label.isNotBlank() }.map { it.label }, chat, p.draft && send, home(p.app))
    }

    // ---- Skydive Mode --------------------------------------------------------------------------------

    /** The apps that can show the home screen. The settings call themselves one as well, but only for the moment before a phone is unlocked for the first time. */
    @Volatile private var homes = emptySet<String>(); @Volatile private var homesAt = 0L
    fun home(app: String?): Boolean {
        if (app == null) return false; val now = System.currentTimeMillis()
        if (now - homesAt > if (homes.isEmpty()) 5000 else 600_000) {
            homesAt = now; homes = runCatching { pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY).map { it.activityInfo }.filter { it.packageName != "com.android.settings" && !it.name.endsWith("FallbackHome") }.map { it.packageName }.toSet() }.getOrDefault(homes)
        }
        return app in homes
    }
    private val SHELF = Regex("^(?:search|find|suche)\\b.{0,30}$", RegexOption.IGNORE_CASE)

    /**
     * To the app's own picture, on the home screen or in the list of all apps, and presses it. Whatever cannot be found
     * that way within a few seconds is opened straight away.
     */
    private suspend fun launch(a: App, spark: suspend (Hands.Target) -> Unit): Outcome {
        val h = hands; val pack = a.id.substringBefore('/'); moved = System.currentTimeMillis()
        if (!swift || h == null) return open(a)
        if (quick { h.front } == pack) return done
        val end = System.currentTimeMillis() + 4200; fun left() = end - System.currentTimeMillis()
        fun icon(p: Hands.Page): Hands.Target? { val all = p.items.filter { !it.field }; val i = Find.best(all.map { Find.Name(it.label.substringBefore(',')) }, a.label, 0.93f) ?: return null; return all[i].takeIf { visible(it) } }
        suspend fun go(t: Hands.Target): Boolean { val ok = press(h, t, spark); moved = System.currentTimeMillis(); return ok && waitFor(2200) { h.front.let { it != null && !home(it) } } }
        // Maybe it is in sight already. If not: home.
        var p = see(h)
        if (!home(p.app)) { h.press(Press.HOME); p = within(1600) { quick { h.look() }.takeIf { home(it.app) && it.items.size > 1 } } ?: return open(a); delay(120); p = quick { h.look() } }
        icon(p)?.let { note("its picture is on the home screen"); return if (go(it)) done else open(a) }
        // All apps are one swipe away. Where there is a line to search them, that is quicker than leafing through.
        h.swipe(Dir.UP); delay(420); var n = 0
        while (left() > 0 && n++ < 7) {
            p = quick { h.look() }; if (!home(p.app)) break
            icon(p)?.let { note("its picture is among all apps"); return if (go(it)) done else open(a) }
            val line = p.items.firstOrNull { it.field }
            if (line != null && n < 3) { if (quick { h.fill(line, a.label) }) { delay(450); continue } }
            if (!quick { h.scroll(Dir.DOWN) } && !quick { h.scroll(Dir.RIGHT) }) break; delay(320)
        }
        return open(a)
    }

    /** Writes into the chat that is open, or below the post, and sends it. Without words it sends what stands there. */
    private suspend fun here(a: Act.Here, spark: suspend (Hands.Target) -> Unit): Outcome {
        val h = hands ?: return noHands; val sent = Outcome(true, if (a.comment) "*Posted!*" else "*Sent!*", Clip.SEND)
        fun button(p: Hands.Page, before: Boolean = false): Hands.Target? = (if (before) null else h.sendButton()) ?: p.items.filter { !it.field && POST.matches(it.label.trim()) }.maxByOrNull { it.at.centerX() + it.at.centerY() / 4 }
        if (a.text.isEmpty()) {
            val p = see(h); if (!p.draft && p.items.any { it.field }) return Outcome(false, "There's nothing to send yet.", stuck = "The line is *empty.*| What should I write?", options = listOf("Skip it"))
            val b = quick { button(p) } ?: return Outcome(false, "I can't find the *send* button.", stuck = "I can't find the *send* button here.| What should I press?")
            return if (press(h, b, spark)) sent else no("The *send* button won't budge.")
        }
        var p = see(h); var line = p.items.lastOrNull { it.field && !it.secret && it.label != Pick.ADDRESS && !SHELF.matches(it.label.trim()) } ?: p.items.lastOrNull { !it.field && LINE.matches(it.label.trim()) }
        // Under a video or a post the line often hides behind a button.
        if (line == null) { val i = Find.best(p.items.map { Find.Name(it.label) }, if (a.comment) "comment" else "reply", 0.8f) ?: Find.best(p.items.map { Find.Name(it.label) }, if (a.comment) "reply" else "message", 0.8f); if (i != null) { press(h, p.items[i], spark); line = within(2500) { p = quick { h.look() }; p.items.lastOrNull { (it.field || LINE.matches(it.label.trim())) && !it.secret && it.label != Pick.ADDRESS } } } }
        if (line == null) line = painted(h)
        if (line == null && shut(h)) return no(alone)
        val l = line ?: return Outcome(false, "I can't find a line to write in.", stuck = "I can't find a *line to write in* here.| Which *number* is it?", options = listOf("Skip it"), then = listOf(Act.Wait(1), a)).also { h.numbers(true) }
        if (!h.cursor || !l.field) { press(h, l, spark); waitFor(1800) { h.cursor } }
        if (!quick { h.type(a.text) } && !quick { h.fill(l.takeIf { it.field }, a.text) }) return no(if (shut(h)) alone else "I can't write in here.")
        note("wrote ${a.text}")
        val b = within(2500) { quick { button(h.look()) } } ?: return Outcome(false, "It's written, but I can't find the button.", stuck = "It's written, but I can't find the *send* button.| What should I press?")
        return if (press(h, b, spark)) { moved = System.currentTimeMillis(); sent } else no("The *send* button won't budge.")
    }
    private val POST = Regex("(?:send|post|reply|comment|publish|submit|share now|tweet)(?: (?:message|comment|reply|post|sms|text|now|button))?|(?:post|send) (?:your |a )?(?:comment|reply|message)", RegexOption.IGNORE_CASE)

    /** Shows where something is, without pressing it. */
    private suspend fun show(a: Act.Show, spark: suspend (Hands.Target) -> Unit): Outcome {
        val h = hands ?: return noHands
        val t = quick { h.find(a.what) ?: h.reveal(a.what) }?.let { r -> if (visible(r)) r else { delay(500); quick { h.find(a.what) } ?: r } } ?: return no("I can't see “${a.what}” here.")
        spark(t); h.frame(t); note("showed “${t.label.take(80)}”"); return ok("*Here* it is!", clip = Clip.PROUD)
    }

    /** Ticks or presses everything that says what was asked for, page after page. */
    private suspend fun each(a: Act.Each, spark: suspend (Hands.Target) -> Unit): Outcome {
        val h = hands ?: return noHands; val had = HashSet<String>(); var n = 0
        if (a.what.isBlank()) quick { h.find("select all") }?.let { return if (press(h, it, spark)) done else no("That won't budge.") }
        for (page in 0..11) {
            while (n < 200) {
                val p = quick { h.look() }; val hits = if (a.what.isBlank()) p.items.indices.filter { p.items[it].ticked == false } else Find.all(p.items.map { Find.Name(it.label, field = it.field) }, a.what)
                val i = hits.firstOrNull { k -> val t = p.items[k]; t.ticked != true && visible(t) && key(t) !in had } ?: break
                had += key(p.items[i]); if (!press(h, p.items[i], spark)) break; n++; delay(if (swift) 60 else 150)
            }
            if (!quick { h.scroll(Dir.DOWN) }) break; delay(if (swift) 380 else 600)
        }
        moved = System.currentTimeMillis(); return if (n == 0) no(if (a.what.isBlank()) "I can't see anything to tick here." else "I can't see “${a.what}” here.") else ok("*$n* ${if (n == 1) "is" else "are"} picked.", quiet = false)
    }
    private fun key(t: Hands.Target) = t.label.replace(Regex(", (?:selected|checked|ticked|not checked|unchecked)\\b"), "")

    /** Calls are taken and ended by Android itself, if it lets us. That works even from across the room. */
    private suspend fun ringing(what: String): Boolean {
        if (audio.mode == AudioManager.MODE_NORMAL || !Blink.allow(c, android.Manifest.permission.ANSWER_PHONE_CALLS)) return false
        val t = c.sys<android.telecom.TelecomManager>()
        @Suppress("DEPRECATION", "MissingPermission") return runCatching { if (what == "answer") { t.acceptRingingCall(); waitFor(2500) { audio.mode == AudioManager.MODE_IN_CALL } } else Build.VERSION.SDK_INT >= 28 && t.endCall() }.getOrDefault(false)
    }

    /** The buttons on a film hide until somebody touches the picture. */
    private suspend fun control(h: Hands, name: String, what: Regex, spark: suspend (Hands.Target) -> Unit): Outcome {
        for (round in 0..2) {
            spot(h, if (round == 0) 300 else 1100) { all -> all.indices.firstOrNull { !all[it].field && what.containsMatchIn(all[it].label) } }?.let { return if (press(h, it, spark)) done else no("That won't budge.") }
            val m = c.resources.displayMetrics; val screen = see(h).items.firstOrNull { it.label.contains("video player", true) || it.label.contains("player view", true) }
            h.tap(screen ?: Hands.Target("", Rect(0, m.heightPixels / 12, m.widthPixels, if (m.widthPixels > m.heightPixels) m.heightPixels * 11 / 12 else m.heightPixels / 12 + m.widthPixels * 9 / 16), null)); delay(250)
        }
        return no("I can't see the button for *$name.*")
    }
    private val CONTROLS = mapOf("full screen" to Regex("\\b(?:full ?screen|maximi[sz]e)\\b", RegexOption.IGNORE_CASE), "captions" to Regex("\\b(?:captions?|subtitles?|cc)\\b", RegexOption.IGNORE_CASE))

    private fun tell(f: Fact): Outcome {
        val now = LocalDateTime.now()
        return when (f) {
            Fact.TIME -> ok("It's *${clock(now.toLocalTime())}*.", quiet = false)
            Fact.DATE -> ok("It's *${now.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH))}*.", quiet = false)
            Fact.BATTERY -> { val b = Phone.battery(c); ok(if (b < 20) "Only *$b%* left.| ^Feed me.^" else "*$b%* full.", quiet = false) }
            Fact.STORAGE -> { val s = StatFs(Environment.getDataDirectory().path); val free = s.availableBytes / 1e9; val all = s.totalBytes / 1e9; ok("*%.0f GB* free| out of %.0f.".format(Locale.ENGLISH, free, all), quiet = false) }
            else -> done
        }
    }

    /** "tomorrow at 9:00", "every day at 8:00", "every Monday and Friday at 18:30". */
    private fun whenever(at: LocalDateTime, days: Set<DayOfWeek>) = (if (days.isEmpty()) Times.day(at.toLocalDate(), LocalDate.now()) else Times.days(days)) + " at " + clock(at.toLocalTime())
    private fun clock(t: LocalTime) = Times.clock(t, android.text.format.DateFormat.is24HourFormat(c))
    private suspend fun waitFor(ms: Long, test: () -> Boolean): Boolean { val end = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < end) { if (test()) return true; delay(120) }; return false }
}
