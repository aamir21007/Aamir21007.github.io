package dolls.brain

import java.util.concurrent.ConcurrentHashMap
import dolls.mind.Trick
import java.time.DayOfWeek
import java.time.LocalDateTime

/** An app on the phone. [id] is whatever the phone needs to start it. */
data class App(val label: String, val id: String)
/** Someone in the address book. */
data class Person(val name: String, val number: String, val email: String = "", val kind: String = "")
/** A home-made command: say any of [says], and the [steps] run one after another. */
data class Recipe(val name: String, val says: List<String>, val steps: List<String>, val on: Boolean = true)

/** Everything a phrase can refer to. */
class Book(
    val apps: List<App> = emptyList(),
    val people: List<Person> = emptyList(),
    /** Doll id → names it answers to. */
    val dolls: Map<String, List<String>> = emptyMap(),
    val recipes: List<Recipe> = emptyList(),
) {
    val names = dolls.values.flatten().map { Like.plain(it) }.filter { ' ' !in it }
    /** Who and what has been looked for already. One sentence asks for the same few words dozens of times. */
    internal val met = ConcurrentHashMap<String, List<Pair<Person, Float>>>()
    internal val seen = ConcurrentHashMap<String, Array<Pair<App, Float>?>>()
}

enum class Where { WEB, YOUTUBE, MAPS, STORE, IMAGES, SPOTIFY, WIKI, APP }
enum class Via { SMS, WHATSAPP }
enum class Dir { UP, DOWN, LEFT, RIGHT }
enum class Sheet(val label: String) { WIFI("Wi-Fi"), BLUETOOTH("Bluetooth"), DATA("mobile data"), PLANE("airplane mode"), HOTSPOT("hotspot"), LOCATION("location"), NFC("NFC"), BATTERY("battery"), DISPLAY("display"), SOUND("sound"), APPS("apps"), STORAGE("storage"), LANGUAGE("language"), ACCESSIBILITY("accessibility"), PRIVACY("privacy"), DATE("date and time"), UPDATE("system update"), WALLPAPER("wallpaper"), DARK("dark theme"), SETTINGS("settings") }
enum class Key { PLAY, PAUSE, NEXT, PREVIOUS, STOP, FORWARD, REWIND }
enum class Press { BACK, HOME, RECENTS, NOTIFICATIONS, QUICK, SHOT, LOCK, POWER, SPLIT, ENTER, CLOSE, NUMBERS, NUMBERS_OFF, READ, /** Every app that is still open is put away. */ CLEAR }
enum class Fact { TIME, DATE, BATTERY, STORAGE, JOKE, FACT, THOUGHT, HELLO, THANKS, WHO, HOW, LOVE, BYE, MORNING, NIGHT, PRAISE, SORRY }
/** Things that are waiting to go off. */
enum class Due(val label: String) { TIMER("timer"), REMINDER("reminder"), ALARM("alarm") }
enum class Level { SET, UP, DOWN, MAX, MIN, MUTE, UNMUTE }

/** One thing to do. */
sealed interface Act {
    /** Reaches another person. Happens at once like everything else, unless a pause is switched on in the settings. */
    val careful: Boolean get() = false

    data class Open(val app: App) : Act
    /** The list of calls: who rang, and who was missed. */
    data object Calls : Act
    /** [Where.APP] without an app: right here, on the page that is open. */
    data class Search(val what: String, val where: Where, val app: App? = null) : Act
    /** A website. */
    data class Site(val address: String) : Act
    /** A question for the internet: the doll finds out and says the answer itself. */
    data class Look(val what: String) : Act
    data class Go(val place: String, val near: Boolean = false) : Act
    data class Play(val what: String, val app: App? = null) : Act
    /** A film, a show or a video: found, opened and started. */
    data class Watch(val what: String, val app: App? = null) : Act
    data class Media(val key: Key) : Act
    data class Call(val who: Person, val via: Via = Via.SMS, val video: Boolean = false) : Act { override val careful get() = true }
    data class Send(val who: Person, val body: String, val via: Via) : Act { override val careful get() = true }
    data class Mail(val who: Person?, val subject: String, val body: String) : Act
    data class Alarm(val hour: Int, val minute: Int, val days: Set<DayOfWeek>, val label: String) : Act
    data class Timer(val seconds: Int, val label: String) : Act
    data class Remind(val at: LocalDateTime, val what: String, val days: Set<DayOfWeek>, val everySeconds: Int = 0) : Act
    data class Event(val title: String, val at: LocalDateTime?) : Act
    /** Another command, [say], that is carried out by itself when the time has come. */
    data class At(val at: LocalDateTime, val say: String, val days: Set<DayOfWeek> = emptySet()) : Act
    /** The alarm that is ringing comes back in this many minutes. */
    data class Snooze(val minutes: Int) : Act
    /** The calendar, open at this day. */
    data class Agenda(val day: java.time.LocalDate) : Act
    /** Calls off the last timer, reminder or alarm, or [all] of them. */
    data class Unset(val what: Due, val all: Boolean = false) : Act
    /** What is running or planned. */
    data class Left(val what: Due) : Act
    data class Stopwatch(val on: Boolean) : Act
    data class Torch(val on: Boolean?) : Act
    data class Volume(val level: Level, val percent: Int = 0) : Act
    data class Bright(val level: Level, val percent: Int = 0) : Act
    /** 0 = silent, 1 = vibrate, 2 = ring. */
    data class Ringer(val mode: Int) : Act
    data class Quiet(val on: Boolean) : Act
    /** Lets the screen turn with the phone. */
    data class Turn(val on: Boolean) : Act
    /** The size of all writing on the phone. */
    data class Letters(val level: Level) : Act
    /** An app's page in the phone's settings, where it can be removed. */
    data class About(val app: App) : Act
    data class Panel(val sheet: Sheet, val on: Boolean? = null) : Act
    /** [kind]: "photo", "selfie", "video" or "voice". "camera" only opens it: nobody wants to be photographed for that. */
    data class Shoot(val kind: String) : Act
    data class Hand(val press: Press) : Act
    data class Tap(val label: String, val long: Boolean = false) : Act
    data class TapNumber(val n: Int) : Act
    /** Takes the entry that fits [what] from the list on the screen, or the one at [place]: 1 is the first, -1 the last. With both, the place is for when nothing fits. */
    data class Pick(val what: String, val place: Int = 0, /** Open this first. */ val app: App? = null) : Act
    /** A part of an app, or of the page that is open: the reels in Instagram, the cart at a shop. What no app has a button for is looked for in it. */
    data class Part(val app: App?, val name: String) : Act
    /** The chat with somebody. Nothing is written. */
    data class Talk(val who: Person, val via: Via) : Act
    /** Presses play on the page of a film, unless it runs already. */
    data object Start : Act
    /** Skips an advertisement, or closes whatever else is in the way. */
    data object Skip : Act
    data class Type(val text: String) : Act
    /** Says [text] in the chat that is open, or under the post: written and sent. Without any text, what stands there already is sent. */
    data class Here(val text: String, /** Under this post, even if the line for it is not to be seen yet. */ val comment: Boolean = false) : Act
    /** Shows where something is on the screen, without pressing it. */
    data class Show(val what: String) : Act
    /** Presses everything on the screen that says [what], one after the other. */
    data class Each(val what: String) : Act
    /** Skydive Mode: the rocket is on, the doll listens all the time and flies to whatever it presses. */
    data class Skydive(val on: Boolean) : Act
    data class Scroll(val dir: Dir, val toEnd: Boolean = false) : Act
    data class Swipe(val dir: Dir) : Act
    data class Note(val text: String) : Act
    data class ListAdd(val items: List<String>) : Act
    data class ListCut(val items: List<String>) : Act
    data object ListShow : Act
    data object ListClear : Act
    data class Tell(val fact: Fact) : Act
    /** A personal question; the doll answers for itself, see [dolls.talk.Lines.asked]. */
    data class Chat(val about: String) : Act
    /** The answer is already known; just say it. */
    data class Say(val text: String, val clip: String = "") : Act
    data class Count(val from: Int) : Act
    data class Do(val trick: Trick) : Act
    /** 0 = left edge, 1 = right edge. */
    data class Walk(val place: Float) : Act
    data class Doll(val id: String, val on: Boolean) : Act
    data class AllDolls(val on: Boolean) : Act
    /** "Close yourself": everything off, until the app is opened again. */
    data object Quit : Act
    data class Nap(val on: Boolean) : Act
    /** Stay on this very spot, or walk about freely again. */
    data class Stay(val on: Boolean) : Act
    /** The doll physics switch: falling, getting hurt, losing its temper. */
    data class Physics(val on: Boolean) : Act
    data class Hide(val minutes: Int = 10) : Act
    /** Makes a noise until it is found. */
    data object Ring : Act
    /** Rock, paper, scissors: the person's choice. */
    data class Duel(val hand: String) : Act
    data class Silent(val on: Boolean) : Act
    data class Theme(val dark: Boolean?) : Act
    /** Dress up: "hat", "glasses", "neck" or "back", and the item's name. */
    data class Wear(val slot: String, val item: String) : Act
    /** Opens a page of the dolls' own app: "home", "dress", "name" or "settings". */
    data class Page(val name: String) : Act
    /** How tall the dolls are, one step up or down. */
    data class Size(val level: Level) : Act
    data class Wait(val seconds: Int) : Act
    /** Another doll-side question before anything can happen. */
    data class Ask(val question: String, val gap: Gap, val options: List<String> = emptyList(), val people: List<Person> = emptyList(), val via: Via = Via.SMS, val body: String = "", val call: Boolean = false, val video: Boolean = false) : Act
    data object Again : Act
    data object Cancel : Act
    data object Help : Act
    /** The part of a longer request that made no sense: it is asked about when its turn comes. */
    data class Huh(val said: String) : Act
    /** Not possible, and why. */
    data class Cannot(val why: String, /** What to ask, if an answer could still save it. */ val ask: Ask? = null) : Act
}

/** What a question is waiting for. */
enum class Gap { PERSON, BODY, WHICH, SURE, TIMER, REMIND_WHAT, REMIND_WHEN, ALARM, HAND, NOTE, LIST, /** An app that is not here. */ SHOP, /** The words for the chat that is open. */ HERE, /** An app the doll has thought of itself. */ APP }

/** What a phrase came to mean. */
class Plan(val steps: List<Act>, val score: Float, val heard: String)

/** What is on the screen at this moment, as far as words can point at it. */
class Scene(
    /** The app in front. */ val app: String = "",
    /** The names of everything that can be pressed, from top to bottom. */ val labels: List<String> = emptyList(),
    /** Somebody's chat, or a line for a comment: a line to write in, and a button that sends it. */ val chat: Boolean = false,
    /** Words are waiting in that line. */ val draft: Boolean = false,
    /** The home screen. */ val home: Boolean = false,
)
