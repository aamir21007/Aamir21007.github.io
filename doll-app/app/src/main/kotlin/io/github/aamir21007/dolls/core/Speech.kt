package io.github.aamir21007.dolls.core

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** A button inside a bubble. */
class Chip(val label: String, val main: Boolean = false, val go: () -> Unit)

/** What a doll's bubble is showing. */
sealed interface Speech {
    companion object { /** Seconds it takes to read a line. */ fun reading(text: String) = 2.6f + dolls.talk.Marks.words(text) * 0.34f }
    /** A spoken line, with [dolls.talk.Marks] in it. */
    class Line(val text: String, val chips: List<Chip> = emptyList()) : Speech
    /**
     * What goes on in a doll's head: first the words of whoever is talking, while they are being said, then what it
     * makes of them. One and the same cloud from the first word until the job is done.
     */
    class Thought(words: String = "", heard: Boolean = false) : Speech {
        /** What has been understood so far. Everything from [loose] on may still change. */
        var words by mutableStateOf(words); private set
        var loose by mutableIntStateOf(0); private set
        var level by mutableFloatStateOf(0f)
        /** A finger is still on the doll. */
        var held by mutableStateOf(false)
        /** Nobody is talking any more; now it is about doing. */
        var heard by mutableStateOf(heard)
        /** What it is doing right now, and what it has done before that. */
        var doing by mutableStateOf(""); private set
        var past by mutableStateOf(emptyList<String>()); private set
        /** Commands waiting for their turn. */
        var next by mutableStateOf("")
        /** Throws the words away while listening, and ends the job later on. */
        var stop by mutableStateOf<(() -> Unit)?>(null)

        /** The next guess at what was said. Words that stayed the same since the last one count as certain. */
        fun hear(now: String) { var n = 0; val old = words; while (n < old.length && n < now.length && old[n].equals(now[n], true)) n++; while (n > 0 && n < now.length && now[n - 1] != ' ') n--; loose = if (n == now.length) maxOf(loose, now.lastIndexOf(' ') + 1).coerceAtMost(now.length) else n; words = now }
        /** That was all. */
        fun heard(all: String) { words = all; loose = all.length; heard = true; level = 0f }
        fun step(what: String) { if (what == doing) return; if (doing.isNotBlank()) past = (past + doing).takeLast(2); doing = what }
    }
    /** About to do something that cannot be taken back. */
    class Careful(val text: String, val detail: String, val seconds: Float, val go: () -> Unit, val stop: () -> Unit) : Speech
    /** A clock that runs: a stopwatch, or the rest of a timer when there is a moment it runs [until]. */
    class Watch(val title: String, val until: Long? = null, val chips: (Watch) -> List<Chip>) : Speech {
        private var began = System.currentTimeMillis(); private var kept = 0L
        var going by mutableStateOf(true); private set
        val millis: Long get() = if (until != null) (until - System.currentTimeMillis()).coerceAtLeast(0) else if (going) kept + System.currentTimeMillis() - began else kept
        /** When it was stopped. */
        var halted = 0L; private set
        fun stop() { kept = millis; going = false; halted = System.currentTimeMillis() }
        fun go() { began = System.currentTimeMillis(); going = true }
        val text: String get() { val m = millis; val s = (if (until != null) m + 999 else m) / 1000; val two = { n: Long -> n.toString().padStart(2, '0') }
            return (if (s >= 3600) "${s / 3600}:${two(s / 60 % 60)}" else "${s / 60}") + ":" + two(s % 60) + if (until == null) ".${m / 100 % 10}" else "" }
    }
    /** A list on a little notepad. [tap] is for lines that lead somewhere. */
    class Paper(val title: String, val lines: List<String>, val chips: List<Chip>, val tap: ((Int) -> Unit)? = null) : Speech
}
