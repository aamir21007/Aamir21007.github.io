package io.github.aamir21007.dolls.ui

import androidx.compose.runtime.staticCompositionLocalOf
import dolls.brain.App
import dolls.mind.Critter
import dolls.mind.Sound

/** What the phone has agreed to so far. */
data class Access(
    val overlay: Boolean = false, val mic: Boolean = false, val notes: Boolean = false, val hands: Boolean = false, val people: Boolean = false,
    val calls: Boolean = false, val quiet: Boolean = false, val bright: Boolean = false, val exact: Boolean = true, val awake: Boolean = false,
    /** Some makers have one more switch, for opening other apps from the background. */
    val popup: Boolean = true,
    /** Text messages go out without another app. */
    val texts: Boolean = false,
)
/** Turning speech into text without the internet: it works, needs a language pack, is on its way, cannot be done, or only the phone knows. */
enum class Ears { READY, MISSING, COMING, NONE, UNSURE }
enum class Need { OVERLAY, MIC, NOTES, HANDS, PEOPLE, CALLS, TEXTS, QUIET, BRIGHT, EXACT, AWAKE, POPUP, ABOUT }

/** Everything the screens need from the world outside them. */
interface Outside {
    val access: Access
    /** A phone whose maker added switches of its own: background windows, starting by itself. */
    val fussy: Boolean get() = false
    /** This edition can press buttons in other apps. */
    val canPress: Boolean
    /** The dolls are out right now. */
    val out: Boolean
    val version: String
    /** Details of the last crash, if there was one. */
    val trouble: String?

    fun ask(n: Need)
    fun send(out: Boolean)
    fun say(text: String)
    fun talk()
    /** A mumble inside the app. */
    fun mumble(c: Critter, s: Sound, words: Int, question: Boolean, pitch: Float)
    fun mumble(id: String, s: Sound, words: Int = 5, question: Boolean = false)
    /** Why nobody can hear a mumble right now, as a line for a bubble; null if they can. */
    fun muffled(): String?
    /** Mouth opening of a doll that is mumbling inside the app. */
    fun mouth(id: String): Float
    /** Dolls that are out stand this far above the lower edge while the app is open; null keeps them out of the way. */
    fun ledge(px: Int?)
    /** Dark sky behind the status bar. */
    fun shade(dark: Boolean)
    fun wear(name: String, icon: String)
    /** Puts an icon of the person's own on the home screen: [art] is a square of [dolls.art.Badge.SIZE] dots. */
    fun pin(label: String, art: IntArray)
    /** Whether a typed command means anything. */
    suspend fun understands(text: String): Boolean
    fun copy(text: String)
    fun forgetTrouble()

    // Ears and places
    val ears: Ears
    /** Other apps can use the microphone while the dolls listen for their names. */
    val sharesMic: Boolean get() = true
    /** Lets the lead doll say something in real words. */
    fun sample()
    /** Has the phone fetch its English language pack. */
    fun fetchEars()
    /** Apps on this phone that play songs or, with [films], films. */
    fun players(films: Boolean): List<App>
    /** The town a clock like this one belongs to. */
    val guess: String
    fun cancel(later: Int)
    fun open(link: String)
    fun clock(at: Long): String
}
val LocalOutside = staticCompositionLocalOf<Outside> { error("nothing outside") }
