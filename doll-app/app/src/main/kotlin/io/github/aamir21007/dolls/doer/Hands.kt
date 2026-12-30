package io.github.aamir21007.dolls.doer

import android.graphics.Bitmap
import android.graphics.Rect
import android.view.WindowManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dolls.brain.Dir
import dolls.brain.Press

/** Pressing buttons in other apps. The "full" edition brings these along as an accessibility service. */
interface Hands {
    /** Package name of the app in front. */
    val front: String?
    /** Upper edge of the keyboard on screen, or of the text field right above it. Null while the keyboard is closed. */
    val keyboard: Int?

    fun press(p: Press): Boolean
    /** Finds the control that best fits [label] and where it is. */
    fun find(label: String): Target?
    /** The same for things that are on the page but just outside of the screen, and asks them to come into view. */
    fun reveal(label: String): Target?
    fun tap(t: Target, long: Boolean = false): Boolean
    /** Little numbers on everything that can be pressed. Returns how many there are. */
    fun numbers(show: Boolean): Int
    /** Whether the numbers are showing. */
    val numbered: Boolean
    fun number(n: Int): Target?
    fun type(text: String): Boolean
    /** The cursor is in a line that can be written in. */
    val cursor: Boolean
    fun scroll(dir: Dir): Boolean
    fun swipe(dir: Dir)
    /** The send button of the messaging app in front. */
    fun sendButton(): Target?
    /** Flips the main switch on a settings page, or the one in the row that says [near]. Null when there is none; false when it was already so. */
    fun flip(on: Boolean, near: String? = null): Boolean?
    /** Reads out what is on the screen, shortened. */
    fun read(): String
    /** Draws a spark from the doll to the thing it is about to press. */
    fun spark(fromX: Int, fromY: Int, t: Target)
    /** Puts a frame around something for a few seconds: here it is! */
    fun frame(t: Target)
    /** A little cloud from a rocket, [size] pixels wide, that stays behind in the air. */
    fun puff(x: Float, y: Float, size: Float)
    /**
     * Carries the picture of a flying doll across the screen, its upper left corner at [x] and [y], each of its pixels
     * [scale] wide. That is much smoother than moving a window. Null: it has landed, or is somewhere else.
     */
    fun carry(who: Any, picture: Bitmap?, x: Int = 0, y: Int = 0, scale: Int = 1)

    // Skydive Mode:

    /** Puts up windows that no other app can hide. */
    val glass: WindowManager
    /**
     * Follows what happens on the screen all the time, instead of only looking when there is something to do. Every
     * change is read once and forgotten with the next one. Nothing of it is written down or leaves the phone.
     */
    fun watch(on: Boolean)
    /** What is on the screen right now, if it has been read since the last change. */
    val sight: Page?

    // Finding the way through an app nobody has explained:

    /** Everything on the screen in words. What can be pressed has a number: its place in [Page.items], counted from 1. */
    fun look(): Page
    /** Writes into [into], or wherever the cursor is, replacing what is there. Never into a password. */
    fun fill(into: Target?, text: String): Boolean

    /** [secret]: a password goes in here. [field]: any text does. */
    class Target(val label: String, val at: Rect, val node: Any?, val field: Boolean = false, val secret: Boolean = false, /** Null: there is nothing to tick. */ val ticked: Boolean? = null)
    class Page(val app: String, val text: String, val items: List<Target>, /** A password is being asked for. */ val secret: Boolean, /** The cursor is in a line, and whether something stands in it. */ val cursor: Boolean = false, val draft: Boolean = false)

    companion object {
        /** Set while the accessibility service is switched on. */
        var now by mutableStateOf<Hands?>(null)
        /** Told on the main thread whenever a new page has been read, while somebody is watching. */
        var seen: ((Page) -> Unit)? = null
        /** Something at this place is about to be touched. Dolls that stand in front of it step aside; true if there are any. */
        var aside: ((Float, Float) -> Boolean)? = null
    }
}
