package io.github.aamir21007.dolls.core

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** A button inside a bubble. */
class Chip(val label: String, val main: Boolean = false, val go: () -> Unit)

/** What a doll's bubble is showing. */
sealed interface Speech {
    /** A spoken line, with [dolls.talk.Marks] in it. */
    class Line(val text: String, val chips: List<Chip> = emptyList()) : Speech
    /** Hearing a person out; the words appear as they are understood. */
    class Hearing : Speech { var words by mutableStateOf(""); var level by mutableFloatStateOf(0f); var held by mutableStateOf(false) }
    /** Busy with something. */
    class Busy(val what: String) : Speech
    /** About to do something that cannot be taken back. */
    class Careful(val text: String, val detail: String, val seconds: Float, val go: () -> Unit, val stop: () -> Unit) : Speech
    /** A list on a little notepad. */
    class Paper(val title: String, val lines: List<String>, val chips: List<Chip>) : Speech
}
