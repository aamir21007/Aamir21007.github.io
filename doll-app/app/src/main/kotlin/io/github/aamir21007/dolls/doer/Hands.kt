package io.github.aamir21007.dolls.doer

import android.graphics.Rect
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

    // Finding the way through an app nobody has explained:

    /** Everything on the screen in words. What can be pressed has a number: its place in [Page.items], counted from 1. */
    fun look(): Page
    /** Writes into [into], or wherever the cursor is, replacing what is there. Never into a password. */
    fun fill(into: Target?, text: String): Boolean

    /** [secret]: a password goes in here. [field]: any text does. */
    class Target(val label: String, val at: Rect, val node: Any?, val field: Boolean = false, val secret: Boolean = false)
    class Page(val app: String, val text: String, val items: List<Target>, /** A password is being asked for. */ val secret: Boolean)

    companion object {
        /** Set while the accessibility service is switched on. */
        var now by mutableStateOf<Hands?>(null)
    }
}
