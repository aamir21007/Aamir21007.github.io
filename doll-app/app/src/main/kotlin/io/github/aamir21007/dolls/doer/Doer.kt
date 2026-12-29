package io.github.aamir21007.dolls.doer

import android.Manifest
import android.app.NotificationManager
import android.app.SearchManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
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
import android.view.KeyEvent
import dolls.brain.*
import dolls.motion.Clip
import io.github.aamir21007.dolls.core.Chip
import io.github.aamir21007.dolls.core.Mode
import io.github.aamir21007.dolls.core.Speech
import io.github.aamir21007.dolls.core.Store
import io.github.aamir21007.dolls.stage.Blink
import io.github.aamir21007.dolls.sys
import kotlinx.coroutines.delay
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
    /** What to ask when an answer could get it going again, and the likeliest answers. */ val stuck: String? = null, val options: List<String> = emptyList())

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
    private val CINEMAS = listOf("in.startv.hotstar", "com.netflix.mediaclient", "com.amazon.avod.thirdpartyclient", "com.sonyliv", "com.graymatrix.did", "com.jio.media.ondemand", "com.disney.disneyplus", "com.mxtech.videoplayer.ad", "com.google.android.videos", "com.hulu.plus", "com.wbd.stream", "com.plexapp.android")
    /** Numbers for calls for help. */
    private val HELP = setOf("112", "911", "999", "15", "1122", "115", "100", "101", "102", "108", "110", "118", "119", "000", "111")
    private fun view(u: String, app: String? = null) = Intent(Intent.ACTION_VIEW, Uri.parse(u)).apply { if (app != null) setPackage(app) }
    private fun enc(s: String) = Uri.encode(s)
    private val noHands get() = if (io.github.aamir21007.dolls.BuildConfig.HANDS) no("I need my *hands* for that.| Switch them on in the settings!") else no("I can't press buttons in this edition.| Everything else works!")

    /** A short description of what is about to happen, for the "busy" bubble. */
    fun title(a: Act): String = when (a) {
        is Act.Open -> "Opening ${a.app.label}"; is Act.Agenda -> "Opening your calendar"; is Act.Snooze -> "Snoozing"; is Act.Search -> "Looking for “${a.what}”"; is Act.Go -> "Finding the way"; is Act.Play -> if (a.what.isBlank()) "Music!" else "Playing ${a.what}"; is Act.Watch -> "Finding “${a.what}”"; is Act.Media -> "On it"
        is Act.Call -> "Calling ${a.who.name}"; is Act.About -> "Finding ${a.app.label}"; is Act.Send -> "Writing to ${a.who.name}"; is Act.Mail -> "Writing an email"; is Act.Tap, is Act.TapNumber -> "Pressing it"; is Act.Type -> "Typing"; is Act.Scroll, is Act.Swipe -> "Scrolling"; is Act.Panel -> "Finding ${a.sheet.label}"
        is Act.Wait -> "Waiting ${Times.show(a.seconds)}"
        else -> "On it"
    }

    suspend fun act(a: Act, spark: (Hands.Target) -> Unit): Outcome = when (a) {
        is Act.Open -> open(a.app)
        is Act.Search -> search(a)
        is Act.Go -> if (go(*(if (a.near) arrayOf(view("geo:0,0?q=${enc(a.place)}")) else if (a.place.isBlank()) arrayOf(view("geo:0,0")) else arrayOf(view("google.navigation:q=${enc(a.place)}"), view("geo:0,0?q=${enc(a.place)}"))), view("https://www.google.com/maps/search/?api=1&query=${enc(a.place)}"))) done else no("I couldn't find a map app.")
        is Act.Play -> play(a)
        is Act.Watch -> watch(a)
        is Act.Media -> { key(when (a.key) { Key.PLAY -> KeyEvent.KEYCODE_MEDIA_PLAY; Key.PAUSE -> KeyEvent.KEYCODE_MEDIA_PAUSE; Key.NEXT -> KeyEvent.KEYCODE_MEDIA_NEXT; Key.PREVIOUS -> KeyEvent.KEYCODE_MEDIA_PREVIOUS; Key.STOP -> KeyEvent.KEYCODE_MEDIA_STOP }); done }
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
        is Act.Panel -> panel(a)
        is Act.Shoot -> shoot(a.kind)
        is Act.Hand -> hand(a.press)
        is Act.Tap -> tap(a, spark)
        is Act.TapNumber -> { val h = hands; if (h == null) noHands else { val t = h.number(a.n); if (t == null) no("I can't see a number ${a.n}.") else { spark(t); delay(420); h.numbers(false); if (h.tap(t)) done else no("Number ${a.n} won't budge.") } } }
        is Act.Type -> { val h = hands; if (h == null) noHands else if (h.type(a.text)) done else no("Tap into a text box first,| then I'll type.") }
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

    private suspend fun call(a: Act.Call, spark: (Hands.Target) -> Unit): Outcome {
        val chat = if (a.via == Via.WHATSAPP) listOf("com.whatsapp", "com.whatsapp.w4b").firstOrNull { pm.getLaunchIntentForPackage(it) != null } else null
        if (chat != null) {
            val n = international(a.who.number); Phone.chatCall(c, chat, n, a.video)?.let { if (go(it)) return done }
            // WhatsApp has no entry for this number: open the chat, where the button is.
            if (!go(view("https://api.whatsapp.com/send?phone=${n.removePrefix("+")}", chat))) return no("WhatsApp won't open.")
            val h = hands; var t: Hands.Target? = null; if (h != null) waitFor(7000) { t = h.find(if (a.video) "video call" else "voice call"); t != null }
            val b = t ?: return ok("Here's the chat.| The call button is at the *top!*", quiet = false)
            spark(b); delay(480); return if (h!!.tap(b)) done else ok("Here's the chat.| The call button is at the *top!*", quiet = false)
        }
        if (a.via == Via.WHATSAPP && !a.video) return no("WhatsApp isn't on this phone.")
        val u = Uri.fromParts("tel", a.who.number, null)
        // Android leaves calls for help to the person's own finger. The number stands there, ready to go.
        if (a.who.number in HELP) return if (go(Intent(Intent.ACTION_DIAL, u))) ok("Press the *green button!*| 112 gets you help in most countries.", quiet = false) else no("This phone can't make calls.")
        val tries = if (Phone.calls(c)) listOf(Intent(Intent.ACTION_CALL, u), Intent(Intent.ACTION_DIAL, u)) else listOf(Intent(Intent.ACTION_DIAL, u))
        if (a.video) tries.forEach { it.putExtra(TelecomManager.EXTRA_START_CALL_WITH_VIDEO_STATE, VideoProfile.STATE_BIDIRECTIONAL) }
        return if (go(*tries.toTypedArray())) done else no("This phone can't make calls.")
    }

    private fun open(a: App): Outcome {
        val (pack, cls) = a.id.split('/', limit = 2).let { it[0] to it.getOrNull(1) }
        val tries = listOfNotNull(cls?.let { Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(ComponentName(pack, it)).addFlags(Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED) }, pm.getLaunchIntentForPackage(pack))
        return if (go(*tries.toTypedArray())) done else no("${a.label} won't open.")
    }

    private suspend fun search(a: Act.Search): Outcome {
        val q = enc(a.what); val ok = when (a.where) {
            Where.WEB -> go(Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, a.what), view("https://www.google.com/search?q=$q"))
            Where.IMAGES -> go(view("https://www.google.com/search?tbm=isch&q=$q"))
            Where.YOUTUBE -> go(Intent(Intent.ACTION_SEARCH).setPackage("com.google.android.youtube").putExtra("query", a.what), view("https://www.youtube.com/results?search_query=$q"))
            Where.MAPS -> go(view("geo:0,0?q=$q"), view("https://www.google.com/maps/search/?api=1&query=$q"))
            Where.STORE -> go(view("market://search?q=$q"), view("https://play.google.com/store/search?q=$q"))
            Where.SPOTIFY -> go(view("spotify:search:$q"), view("https://open.spotify.com/search/$q"))
            Where.WIKI -> go(view("https://en.wikipedia.org/w/index.php?search=$q"))
            Where.APP -> return inside(a)
        }
        return if (ok) done else no("I couldn't find anything to search with.")
    }

    /** Searches inside an app: by the front door if it has one, by hand if not. */
    private suspend fun inside(a: Act.Search): Outcome {
        val app = a.app ?: return search(a.copy(where = Where.WEB)); val pack = app.id.substringBefore('/')
        val i = Intent(Intent.ACTION_SEARCH).setPackage(pack).putExtra(SearchManager.QUERY, a.what)
        if (pm.queryIntentActivities(i, 0).isNotEmpty() && go(i)) return done
        val opened = open(app); val h = hands ?: return if (opened.ok) ok("Here's ${app.label}.| The searching is up to you!", quiet = false) else opened
        if (!opened.ok) return opened
        if (!waitFor(6000) { h.front == pack }) return done
        delay(900)
        val t = h.find("search") ?: return ok("I couldn't spot a search box here.", quiet = false)
        h.tap(t); delay(800); if (!h.type(a.what)) { h.find("search")?.let { h.tap(it) }; delay(600); if (!h.type(a.what)) return no("The search box is shy.") }
        delay(250); h.press(Press.ENTER); return done
    }

    private fun play(a: Act.Play): Outcome {
        if (a.what.isBlank()) { if (a.app != null) open(a.app!!); key(KeyEvent.KEYCODE_MEDIA_PLAY); return Outcome(true, clip = Clip.DANCE_BOUNCE) }
        val i = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*").putExtra(SearchManager.QUERY, a.what)
        val pack = a.app?.id?.substringBefore('/')
        val ok = if (pack != null) go(Intent(i).setPackage(pack), Intent(Intent.ACTION_SEARCH).setPackage(pack).putExtra(SearchManager.QUERY, a.what).putExtra("query", a.what))
            else (pm.resolveActivity(i, 0) != null && go(i)) || go(view("https://www.youtube.com/results?search_query=${enc(a.what)}"))
        return if (ok) Outcome(true, clip = Clip.DANCE_BOUNCE) else if (a.app != null) open(a.app!!) else no("I couldn't find a music app.")
    }

    private fun key(code: Int) { audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code)); audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code)) }

    /** Apps that show films, as far as they are on this phone; YouTube has everything else. */
    fun cinemas(what: String): List<App> {
        val all = Phone.apps(c); fun of(pack: String) = all.firstOrNull { it.id.startsWith("$pack/") }
        val tube = of("com.google.android.youtube"); if (!FILM.containsMatchIn(what)) return listOfNotNull(tube)
        return CINEMAS.mapNotNull(::of) + listOfNotNull(tube)
    }
    private suspend fun watch(a: Act.Watch): Outcome {
        val app = a.app ?: return search(Act.Search(a.what, Where.YOUTUBE)); val what = a.what.replace(Regex(" (?:movie|film|full movie)$", RegexOption.IGNORE_CASE), "")
        return if (app.id.startsWith("com.google.android.youtube/")) search(Act.Search(a.what, Where.YOUTUBE)) else inside(Act.Search(what, Where.APP, app))
    }

    /** Whether there is a WhatsApp to send with. */
    val chats get() = chat() != null
    private fun chat(): String? = listOf("com.whatsapp", "com.whatsapp.w4b").firstOrNull { pm.getLaunchIntentForPackage(it) != null }
    private suspend fun send(a: Act.Send, spark: (Hands.Target) -> Unit): Outcome {
        val sent = Outcome(true, "Sent to *${a.who.name}!*", Clip.SEND)
        if (a.via == Via.SMS) {
            // Straight from here if Android allows it: nothing opens, and nobody has to press anything.
            if (Texts.possible(c) && Blink.allow(c, Manifest.permission.SEND_SMS)) return Texts.send(c, a.who.number, a.body)?.let { why -> Outcome(false, "Not sent.| $why", stuck = "“${a.body}” didn't go out.| $why", options = if (chat() != null) listOf("Try again", "Send it on WhatsApp") else listOf("Try again")) } ?: sent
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
        spark(b); delay(420)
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
            Sheet.LOCATION -> arrayOf(s(Settings.ACTION_LOCATION_SOURCE_SETTINGS)); Sheet.BATTERY -> arrayOf(s(Intent.ACTION_POWER_USAGE_SUMMARY), s(Settings.ACTION_BATTERY_SAVER_SETTINGS)); Sheet.DISPLAY -> arrayOf(s(Settings.ACTION_DISPLAY_SETTINGS)); Sheet.APPS -> arrayOf(s(Settings.ACTION_APPLICATION_SETTINGS))
            Sheet.STORAGE -> arrayOf(s(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)); Sheet.LANGUAGE -> arrayOf(s(Settings.ACTION_LOCALE_SETTINGS)); Sheet.ACCESSIBILITY -> arrayOf(s(Settings.ACTION_ACCESSIBILITY_SETTINGS)); Sheet.PRIVACY -> arrayOf(s("android.settings.PRIVACY_SETTINGS"), s(Settings.ACTION_SECURITY_SETTINGS))
            Sheet.DATE -> arrayOf(s(Settings.ACTION_DATE_SETTINGS)); Sheet.UPDATE -> arrayOf(s("android.settings.SYSTEM_UPDATE_SETTINGS")); Sheet.WALLPAPER -> arrayOf(s(Intent.ACTION_SET_WALLPAPER)); Sheet.SETTINGS -> arrayOf()
        }
        if (!go(*i, s(Settings.ACTION_SETTINGS))) return no("I couldn't open that page.")
        val on = a.on ?: return done; val h = hands ?: return ok("Here's the switch.| It's yours to flip!", quiet = false)
        delay(1100); val r = h.flip(on) ?: return ok("Here's the page.| The switch is yours!", quiet = false)
        delay(700); h.press(Press.BACK)
        return ok(if (r) "${a.sheet.label.replaceFirstChar { it.uppercase() }} is *${if (on) "on" else "off"}*." else "It was already ${if (on) "on" else "off"}!")
    }

    private fun shoot(kind: String): Outcome {
        if (kind == "voice") return if (go(Intent(MediaStore.Audio.Media.RECORD_SOUND_ACTION))) done else no("I couldn't find a *recorder* app.")
        val i = if (kind == "video") Intent(MediaStore.INTENT_ACTION_VIDEO_CAMERA) else Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
        if (kind == "selfie") i.putExtra("android.intent.extras.CAMERA_FACING", 1).putExtra("android.intent.extras.LENS_FACING_FRONT", 1).putExtra("android.intent.extra.USE_FRONT_CAMERA", true)
        return if (go(i)) Outcome(true, if (kind == "selfie") "Say *cheese!*" else null, if (kind == "selfie") Clip.SELFIE else null) else no("I couldn't find a camera app.")
    }

    private suspend fun hand(p: Press): Outcome {
        if (p == Press.HOME) return if (go(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))) done else no("Home is hiding.")
        val h = hands ?: return noHands
        return when (p) {
            Press.NUMBERS -> { val n = h.numbers(true); if (n == 0) no("I can't see any buttons here.") else ok("Say “tap” and a number!", quiet = false) }
            Press.NUMBERS_OFF -> { h.numbers(false); done }
            Press.READ -> h.read().let { if (it.isBlank()) no("I can't read this page.") else Outcome(true, it, Clip.READ, quiet = false) }
            Press.SHOT -> { delay(350); if (h.press(p)) done else no("Screenshots aren't allowed here.") }
            else -> if (h.press(p)) done else no("That button won't budge.")
        }
    }

    private suspend fun tap(a: Act.Tap, spark: (Hands.Target) -> Unit): Outcome {
        val h = hands ?: return noHands
        // Not in sight? It may be just outside of the screen or further down the page. Come back if it is not there either.
        suspend fun look() = h.find(a.label) ?: h.reveal(a.label)?.let { r -> delay(650); h.find(a.label) ?: r }
        var t = look(); var pages = 0
        while (t == null && pages < 4 && h.scroll(Dir.DOWN)) { pages++; delay(650); t = look() }
        if (t == null) { repeat(pages) { h.scroll(Dir.UP); delay(260) }; h.numbers(true); return Outcome(false, "I can't find “${a.label}”.", stuck = "I can't see “${a.label}” here.| Which *number* is it?", options = listOf("Skip it")) }
        spark(t); delay(420)
        return if (h.tap(t, a.long)) done else no("“${t.label}” won't budge.")
    }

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
