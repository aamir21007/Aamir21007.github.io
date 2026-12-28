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
    /** A clock that runs: a stopwatch, or the rest of a timer when there is a moment it runs [until]. */
    class Watch(val title: String, val until: Long? = null, val chips: (Watch) -> List<Chip>) : Speech {
        private var began = System.currentTimeMillis(); private var kept = 0L
        var going by mutableStateOf(true); private set
        val millis: Long get() = if (until != null) (until - System.currentTimeMillis()).coerceAtLeast(0) else if (going) kept + System.currentTimeMillis() - began else kept
        fun stop() { kept = millis; going = false }
        fun go() { began = System.currentTimeMillis(); going = true }
        val text: String get() { val m = millis; val s = (if (until != null) m + 999 else m) / 1000; val two = { n: Long -> n.toString().padStart(2, '0') }
            return (if (s >= 3600) "${s / 3600}:${two(s / 60 % 60)}" else "${s / 60}") + ":" + two(s % 60) + if (until == null) ".${m / 100 % 10}" else "" }
    }
    /** A list on a little notepad. */
    class Paper(val title: String, val lines: List<String>, val chips: List<Chip>) : Speech
}
