package dolls.voice

/**
 * Where somebody speaks, and where they stop for breath. It is told for every [STEP] samples how likely it is that
 * there is a voice in them, and cuts the sound into stretches that can be written down one by one. Places are numbers
 * of samples.
 */
class Breaths(from: Long) {
    class Stretch(val from: Long, val to: Long)

    /** Where the next samples belong. */
    var at = from; private set
    /** Somebody is in the middle of saying something. */
    var speaking = false; private set
    /** Where that began, a little before the first sound of it. */
    var start = from; private set
    /** Where a voice was heard last. */
    var last = -1L; private set

    private var first = 0L; private var hits = 0; private var misses = 0; private var free = from
    private var low = 2f; private var lowAt = 0L

    /** [p] is how likely it is, from 0 to 1. Gives back a stretch as soon as the pause behind it is long enough. */
    fun step(p: Float): Stretch? {
        val here = at; at += STEP
        if (!speaking) {
            if (p >= ON) { if (hits++ == 0) first = here; misses = 0 } else if (p < OFF && ++misses > 1) hits = 0
            if (hits < SURE) return null
            speaking = true; start = maxOf(free, first - LEAD); last = at; low = 2f; return null
        }
        if (p >= OFF) last = at
        if (at - last >= GAP) { speaking = false; hits = 0; misses = 0; free = last + TAIL; return Stretch(start, free) }
        // Somebody who never stops is cut where it was quietest.
        if (at - start > LONG - CALM && p <= low) { low = p; lowAt = here + STEP / 2 }
        if (at - start >= LONG) { val s = Stretch(start, lowAt); start = lowAt; free = lowAt; low = 2f; return s }
        return null
    }
    /** What came before [to] is lost. */
    fun skip(to: Long) { at = to; start = to; free = to; speaking = false; hits = 0; misses = 0 }

    companion object {
        /** 32 milliseconds. */
        const val STEP = 512
        private const val RATE = 16_000
        private const val ON = 0.5f; private const val OFF = 0.35f
        /** That many in a row are a voice, and not just a door. */
        private const val SURE = 3
        private const val LEAD = RATE * 3L / 10; private const val TAIL = RATE / 4L
        /** This much quiet ends a stretch. It is less than the pause that ends a command, so the words are there by then. */
        const val GAP = RATE * 4L / 10
        private const val LONG = RATE * 14L; private const val CALM = RATE * 5L
    }
}
