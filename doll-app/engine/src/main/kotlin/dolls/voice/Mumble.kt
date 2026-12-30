package dolls.voice

import dolls.core.Dice
import dolls.core.Ease
import dolls.core.TAU
import dolls.core.clamp
import dolls.core.clamp01
import dolls.core.lerp
import dolls.mind.Sound
import dolls.motion.Soul
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/** Finished sound: 16-bit mono, plus how open the mouth is 60 times a second. */
class Wave(val pcm: ShortArray, val mouth: FloatArray) {
    val seconds get() = pcm.size / RATE.toFloat()
    companion object { const val RATE = 24000 }
}

/** Mouth shapes as resonances of an average mouth, in Hz. */
private enum class V(val f1: Float, val f2: Float, val f3: Float, val nose: Float = 0f) {
    A(760f, 1280f, 2550f), E(500f, 1850f, 2550f), I(300f, 2250f, 3000f), O(470f, 850f, 2500f), U(320f, 780f, 2300f), UH(520f, 1250f, 2450f),
    AE(680f, 1700f, 2450f), M(360f, 1120f, 2250f, 1f), N(380f, 1500f, 2450f, 1f), R(400f, 1200f, 1700f)
}

private enum class On { SOFT, H, B, T }

/** One syllable: a glide between two mouth shapes with its own little melody (in semitones). */
private class Syl(
    val long: Float, val from: V, val to: V, val p0: Float, val p1: Float, val p2: Float,
    val on: On = On.SOFT, val loud: Float = 1f, val gap: Float = 0.035f, val air: Float = 0f, val creak: Float = 0f, val voiced: Float = 1f,
    /** When the mouth moves from the first shape to the second, 0..1. */
    val turn: Float = 0.35f, val nasal: Float = 0f,
)

/**
 * The dolls' voices. A buzzing source runs through resonators shaped like a mouth and a nose, which gives
 * hums, grunts and giggles instead of words. Everything is made on the fly from a few numbers per doll,
 * so no two mumbles are the same and no recordings are needed.
 */
object Mumble {
    private const val R = Wave.RATE

    /**
     * @param words how much it has to say (CHAT only)
     * @param question ends on a rising note
     * @param shift personal pitch setting, in semitones
     */
    fun make(sound: Sound, soul: Soul, seed: Long = System.nanoTime(), words: Int = 6, question: Boolean = false, shift: Float = 0f): Wave {
        val dice = Dice(seed)
        return when (sound) {
            Sound.POP -> pop(); Sound.BELL -> bell(); Sound.LISTEN -> blips(listOf(0f, 7f), 0.055f, 0.5f); Sound.DING -> blips(listOf(0f, 4f, 7f, 12f), 0.075f, 0.6f)
            Sound.NOPE -> blips(listOf(5f, 0f), 0.10f, 0.5f); Sound.SENT -> whoosh(); Sound.MUNCH -> munch(dice); Sound.WHOOSH -> zoom(dice); Sound.BUCKLE -> buckle()
            else -> sing(phrase(sound, soul, dice, words, question), soul, dice, shift)
        }
    }

    // ---- What to say ---------------------------------------------------------------------------------

    private fun phrase(s: Sound, soul: Soul, d: Dice, words: Int, question: Boolean): List<Syl> {
        val l = soul.lilt
        fun r(a: Float, b: Float) = d.range(a, b)
        return when (s) {
            Sound.HUH -> listOf(Syl(r(0.20f, 0.26f), V.N, V.UH, -2f, 0f, 6f * l, On.H, nasal = 0.6f))
            Sound.YES -> listOf(Syl(0.11f, V.M, V.M, 0f, 0f, 0f, gap = 0.03f), Syl(0.20f, V.M, V.M, 4f, 6f * l, 4f, On.H))
            Sound.NO -> listOf(Syl(0.13f, V.N, V.UH, 3f, 3f, 1f, nasal = 0.7f), Syl(0.24f, V.N, V.UH, -1f, -2f, -5f, nasal = 0.7f))
            Sound.HMM -> listOf(Syl(r(0.55f, 0.8f), V.M, V.M, 1f, -2f * l, r(0f, 3f), On.H, creak = 0.35f))
            Sound.GIGGLE -> {
                val n = 4 + d.int(3); val top = r(4f, 7f)
                List(n) { i -> Syl(0.075f, V.E, V.AE, top - i * 1.1f + r(-0.6f, 0.6f), top - i * 1.1f + 1f, top - i * 1.1f - 2f, On.H, loud = 1f - i * 0.09f, gap = 0.045f, air = 0.25f, nasal = 0.25f) } + Syl(0.17f, V.M, V.M, 1f, 2f, 0f, loud = 0.7f)
            }
            Sound.WHEE -> listOf(Syl(r(0.7f, 0.95f), V.U, V.E, 0f, 10f, 4f, turn = 0.12f, air = 0.12f))
            Sound.OOF -> listOf(Syl(0.17f, V.UH, V.U, 3f, -3f, -8f, On.B, air = 0.45f, creak = 0.2f))
            Sound.YAWN -> listOf(Syl(r(1.2f, 1.6f), V.A, V.U, -3f, 5f * l, -7f, On.H, air = 0.5f, turn = 0.55f), Syl(0.22f, V.M, V.M, -6f, -5f, -7f, loud = 0.5f))
            Sound.SNORE -> listOf(Syl(0.62f, V.R, V.R, -11f, -10f, -10f, air = 0.7f, creak = 0.55f, voiced = 0.40f, loud = 0.42f, gap = 0.18f), Syl(0.55f, V.U, V.U, -2f, -4f, -8f, On.H, air = 1.5f, voiced = 0.05f, loud = 0.30f))
            Sound.SNEEZE -> listOf(
                Syl(0.20f, V.A, V.A, 1f, 2f, 4f, On.H, air = 0.6f, gap = 0.10f), Syl(0.26f, V.A, V.A, 3f, 5f, 8f, On.H, air = 0.6f, gap = 0.12f),
                Syl(0.20f, V.I, V.U, 9f, 4f, -4f, On.T, air = 0.9f, loud = 1.2f))
            Sound.GASP -> listOf(Syl(0.16f, V.A, V.I, 4f, 8f, 9f, On.H, air = 0.8f, voiced = 0.65f))
            Sound.TADA -> listOf(Syl(0.12f, V.A, V.A, 0f, 0f, 0f, On.T, gap = 0.04f), Syl(0.46f, V.A, V.A, 7f, 7.4f, 7f, On.B, air = 0.08f))
            Sound.GRUMBLE -> listOf(Syl(0.18f, V.R, V.M, -3f, -4f, -5f, creak = 0.8f), Syl(0.12f, V.M, V.UH, -2f, -3f, -4f, creak = 0.7f, nasal = 0.6f), Syl(0.34f, V.UH, V.M, -4f, -6f, -9f, creak = 0.9f, nasal = 0.6f))
            Sound.AWW -> listOf(Syl(0.62f, V.A, V.O, 3f, 5f * l, -2f, air = 0.12f))
            Sound.OUCH -> listOf(Syl(0.09f, V.A, V.A, 6f, 9f, 9f, On.H, air = 0.35f, gap = 0.02f), Syl(r(0.32f, 0.42f), V.A, V.U, 10f, 5f, -3f, air = 0.15f, creak = 0.2f, turn = 0.5f))
            // A long wail that wobbles, then little hiccups for air.
            Sound.SOB -> { val top = r(5f, 8f)
                List(3) { i -> Syl(0.22f, V.UH, V.A, top - i * 0.6f, top + 2.2f - i, top - 1f - i, if (i == 0) On.H else On.SOFT, loud = 1f - i * 0.08f, gap = 0.012f, air = 0.22f, nasal = 0.35f, turn = 0.2f) } +
                    List(3) { i -> Syl(0.085f, V.E, V.UH, top + 1f - i, top + 2f - i, top - 1f - i, On.H, loud = 0.62f - i * 0.10f, gap = 0.075f, air = 0.95f, voiced = 0.55f, nasal = 0.4f) } }
            Sound.SNIFF -> listOf(Syl(0.17f, V.N, V.N, 0f, 1f, 3f, On.H, air = 2.2f, voiced = 0.04f, gap = 0.13f), Syl(0.15f, V.N, V.N, 1f, 2f, 4f, On.H, air = 2.2f, voiced = 0.04f, gap = 0.10f), Syl(0.26f, V.M, V.M, 3f, 1f, -2f, loud = 0.7f, nasal = 0.6f))
            Sound.HUM -> {
                // A small tune of its own, wandering over five notes.
                val scale = floatArrayOf(-5f, -3f, 0f, 2f, 4f, 7f, 9f); var at = 2 + d.int(2); val beat = r(0.20f, 0.27f)
                List(6 + d.int(3)) { i -> at = (at + d.int(3) - 1 + (if (d.chance(0.3f)) d.int(3) - 1 else 0)).coerceIn(0, scale.size - 1); val long = if (d.chance(0.3f) || i == 5) beat * 1.9f else beat
                    Syl(long, V.M, if (d.chance(0.25f)) V.UH else V.M, scale[at] - 0.4f, scale[at], scale[at], gap = 0.03f, nasal = 0.6f) }
            }
            else -> chat(l, d, words, question)
        }
    }

    /** Pretend words with a believable sentence melody. */
    private fun chat(l: Float, d: Dice, words: Int, question: Boolean): List<Syl> {
        val n = clamp(words * 0.62f + d.range(-0.5f, 1.2f), 2f, 9f).toInt()
        val out = ArrayList<Syl>(n)
        for (i in 0 until n) {
            val along = i / max(1f, n - 1f); val last = i == n - 1
            val base = lerp(2.4f, -1.8f, along) * l + d.range(-2.4f, 2.4f) * l
            val end = if (last) (if (question) base + 6f * l else base - 5f * l) else base + d.range(-2.5f, 2.5f)
            val long = (if (last) d.range(0.20f, 0.30f) else d.range(0.09f, 0.17f)); val gap = if (d.chance(0.16f)) 0.11f else d.range(0.008f, 0.034f)
            val loud = lerp(1f, 0.82f, along) * d.range(0.85f, 1.08f)
            out += when (d.int(9)) {
                0 -> Syl(long * 1.2f, V.M, V.M, base, base + d.range(-1f, 2f), end, On.H, loud, gap)
                1 -> Syl(long, V.N, V.UH, base - 1f, base + 1f, end, On.SOFT, loud, gap, nasal = 0.65f)
                2 -> Syl(long, V.UH, V.M, base + 1f, base, end, On.H, loud, gap, nasal = 0.55f, turn = 0.55f)
                3 -> Syl(long, V.U, V.A, base - 2f, base, end, On.B, loud, gap, nasal = 0.4f)
                4 -> Syl(long, V.M, V.E, base, base + 2f, end, On.SOFT, loud, gap, nasal = 0.55f)
                5 -> Syl(long * 1.15f, V.R, V.M, base - 1f, base - 2f, end, On.H, loud, gap, creak = 0.4f, nasal = 0.6f)
                6 -> Syl(long, V.O, V.U, base + 1f, base, end, On.B, loud, gap, nasal = 0.35f)
                7 -> Syl(long, V.N, V.AE, base, base + 1f, end, On.SOFT, loud, gap, nasal = 0.7f)
                else -> Syl(long, V.UH, V.UH, base, base - 1f, end, On.H, loud, gap, nasal = 0.6f)
            }
        }
        return out
    }

    // ---- The voice itself ----------------------------------------------------------------------------

    /** Two-pole resonator with unity gain at 0 Hz, and its mirror image for the nose. */
    private class Pole {
        private var a = 1f; private var b = 0f; private var c = 0f; private var y1 = 0f; private var y2 = 0f
        fun tune(f: Float, bw: Float) { c = -exp(-TAU * bw / R); b = 2f * exp(-PI.toFloat() * bw / R) * cos(TAU * min(f, R * 0.46f) / R); a = 1f - b - c }
        fun run(x: Float): Float { val y = a * x + b * y1 + c * y2; y2 = y1; y1 = y; return y }
        private var x1 = 0f; private var x2 = 0f
        fun notch(x: Float): Float { val y = (x - b * x1 - c * x2) / a; x2 = x1; x1 = x; return y }
    }

    private fun sing(syls: List<Syl>, soul: Soul, d: Dice, shift: Float): Wave {
        val base = soul.pitch * 2f.pow(shift / 12f)
        val size = ((syls.sumOf { (it.long + it.gap).toDouble() } + 0.16) * R).toInt()
        val out = FloatArray(size); val robot = soul.buzz > 0.6f
        val p1 = Pole(); val p2 = Pole(); val p3 = Pole(); val p4 = Pole(); val np = Pole(); val nz = Pole(); val b2 = Pole(); val b3 = Pole(); var last = 0f
        var at = (0.012f * R).toInt()
        var phase = 0f; var count = 0; var jitter = 0f; var shimmer = 1f; var tilt = 0f; var hiss = 0f; var vib = d.range(0f, 1f)
        var f1 = syls[0].from.f1; var f2 = syls[0].from.f2; var f3 = syls[0].from.f3; var nose = 0f
        for (s in syls) {
            val n = (s.long * R).toInt(); val tail = (min(0.055f, s.long * 0.45f) * R).toInt(); val total = n + tail
            val head = when (s.on) { On.SOFT -> 0.028f; On.H -> 0.020f; On.B -> 0.010f; On.T -> 0.006f } * R
            for (i in 0 until total) {
                val u = min(1f, i / n.toFloat()); val sec = i / R.toFloat()
                if (i and 31 == 0) {
                    val mix = Ease.inOut((u - s.turn + 0.22f) / 0.44f)
                    val open = if (s.on == On.B) Ease.out(sec / 0.045f) else 1f
                    val k = 0.16f
                    f1 += (lerp(s.from.f1, s.to.f1, mix) * lerp(0.55f, 1f, open) - f1) * k; f2 += (lerp(s.from.f2, s.to.f2, mix) - f2) * k; f3 += (lerp(s.from.f3, s.to.f3, mix) - f3) * k
                    nose += (max(lerp(s.from.nose, s.to.nose, mix), s.nasal) - nose) * k
                    val m = soul.mouth
                    // High voices would lose their first resonance between two harmonics; keep it at least at the pitch.
                    p1.tune(max(f1 * m, base * 1.02f), 80f + 70f * nose); p2.tune(f2 * m, 110f + 120f * nose); p3.tune(f3 * m, 170f + 120f * nose); p4.tune(3500f * m, 280f)
                    np.tune(400f * m, 150f); nz.tune(lerp(400f, 640f, nose) * m, 150f)
                    b2.tune(f2 * m, 150f); b3.tune(f3 * m, 220f)
                }
                val melody = if (u < 0.5f) lerp(s.p0, s.p1, Ease.inOut(u * 2f)) else lerp(s.p1, s.p2, Ease.inOut(u * 2f - 1f))
                vib += 5.6f / R
                // Dot has no throat to wobble: its pitch moves in clean steps, like a toy keyboard.
                val note = if (robot) kotlin.math.round(melody) else melody + sin(vib * TAU) * 0.22f * clamp01(sec / 0.25f) + jitter
                val hz = base * 2f.pow(note / 12f)
                phase += hz / R
                if (phase >= 1f) { phase -= 1f; count++; jitter = d.range(-0.10f, 0.10f) * (1f + s.creak * 3f); shimmer = 1f + d.range(-0.05f, 0.05f) - (if (count and 1 == 0) (s.creak * 0.55f + soul.buzz * 0.30f) else 0f) }
                // Folds open slowly, snap shut: the derivative of that is what we hear.
                val pulse = if (robot) (if (phase < 0.25f) 0.95f else -0.32f) else if (phase < 0.42f) sin(phase / 0.42f * PI.toFloat()) * 0.62f else if (phase < 0.60f) -sin((phase - 0.42f) / 0.18f * PI.toFloat()) * 1.45f else 0f
                hiss += (d.range(-1f, 1f) - hiss) * 0.62f
                val breath = soul.breath * 0.5f + s.air * 0.55f + (if (s.on == On.H) (1f - clamp01(sec / 0.055f)) * 1.3f else 0f) + (if (s.on == On.T) (1f - clamp01(sec / 0.03f)) * 3.2f else 0f)
                tilt += (pulse * (if (robot) 1f else shimmer) * s.voiced - tilt) * 0.78f
                val source = tilt + hiss * breath * (if (phase < 0.6f) 0.42f else 0.20f)
                var y = p4.run(p3.run(p2.run(p1.run(np.run(nz.notch(source))))))
                // The same mouth heard from the front: its upper resonances on their own, so hums stay clear on a phone.
                val edge = source - last; last = source
                y = y * 0.5f + b2.run(edge) * 0.75f + b3.run(edge) * 0.55f
                val env = Ease.inOut(i / head) * (if (i > n) Ease.inOut(1f - (i - n) / tail.toFloat()) else 1f) * lerp(1f, 0.86f, u)
                y *= env * s.loud
                if (at + i < size) out[at + i] += y
            }
            at += n + (s.gap * R).toInt()
        }
        brighten(out)
        if (robot) speaker(out, base)
        return finish(out, 0.155f)
    }

    /** Phone speakers swallow everything low, so lift the part of the voice that carries. */
    private fun brighten(x: FloatArray) {
        var low = 0f; var air = 0f
        for (i in x.indices) { val v = x[i]; low += (v - low) * 0.17f; air += (v - air) * 0.52f; x[i] = v * 0.22f + (v - low) * 2.2f + (v - air) * 0.7f }
    }

    /** Dot speaks through a tiny speaker with a gentle flutter. */
    private fun speaker(x: FloatArray, base: Float) {
        var peak = 1e-6f; for (v in x) peak = max(peak, abs(v))
        var held = 0f; var soft = 0f
        for (i in x.indices) {
            if (i and 1 == 0) held = kotlin.math.round(x[i] / peak * 40f) / 40f
            soft += (held - soft) * 0.46f
            x[i] = soft * (0.78f + 0.22f * sin(i * TAU * base * 0.125f / R))
        }
    }

    // ---- Objects rather than voices ------------------------------------------------------------------

    private fun pop(): Wave {
        val x = FloatArray((0.12f * R).toInt()); var ph = 0f
        for (i in x.indices) { val t = i / R.toFloat(); ph += lerp(980f, 210f, Ease.out(t / 0.05f)) / R; x[i] = sin(ph * TAU) * exp(-t * 46f) }
        return finish(x, 0.10f)
    }

    private fun ring(x: FloatArray, at: Float, hz: Float, amp: Float, decay: Float, parts: FloatArray) {
        val from = (at * R).toInt()
        for (i in from until x.size) {
            val t = (i - from) / R.toFloat(); var v = 0f
            for (k in parts.indices step 2) v += parts[k + 1] * sin(t * TAU * hz * parts[k]) * exp(-t * decay * (0.6f + 0.4f * parts[k]))
            x[i] += v * amp * min(1f, t / 0.002f)
        }
    }

    private fun bell(): Wave { val x = FloatArray((1.5f * R).toInt()); for (k in 0..3) ring(x, k * 0.15f, if (k % 2 == 0) 1318f else 1568f, 1f, 5.2f, BELL); return finish(x, 0.09f) }

    /** Soft wooden notes for "listening", "done" and "no luck". */
    private fun blips(notes: List<Float>, gap: Float, amp: Float): Wave {
        val x = FloatArray(((notes.size * gap + 0.34f) * R).toInt())
        notes.forEachIndexed { i, n -> ring(x, i * gap, 587f * 2f.pow(n / 12f), amp, 13f, WOOD) }
        return finish(x, 0.075f)
    }

    private fun whoosh(): Wave {
        val x = FloatArray((0.42f * R).toInt()); val d = Dice(5); val a = Pole(); val b = Pole()
        for (i in x.indices) { val u = i / x.size.toFloat(); if (i and 31 == 0) { a.tune(lerp(500f, 2600f, u * u), 260f); b.tune(lerp(900f, 3900f, u * u), 500f) }; x[i] = b.run(a.run(d.range(-1f, 1f))) * Ease.hump(u) * (1 - u * 0.4f) }
        return finish(x, 0.05f)
    }

    /** A toy rocket going past: air, a little rumble, and a whistle that slides up. */
    private fun zoom(d: Dice): Wave {
        val x = FloatArray((0.40f * R).toInt()); val a = Pole(); val b = Pole(); val low = Pole(); var ph = 0f; val top = d.range(1180f, 1420f)
        for (i in x.indices) {
            val u = i / x.size.toFloat(); if (i and 31 == 0) { a.tune(lerp(700f, 2300f, Ease.hump(u * 0.8f)), 420f); b.tune(lerp(1500f, 3600f, u), 900f); low.tune(150f, 120f) }
            ph += lerp(420f, top, Ease.out(u)) / R; val n = d.range(-1f, 1f); val swell = min(1f, u / 0.10f) * (1f - u) * (1f - u * 0.4f)
            x[i] = (b.run(a.run(n)) + low.run(n) * 0.5f + sin(ph * TAU) * 0.10f * (1f - u)) * swell
        }
        return finish(x, 0.05f)
    }

    /** Click-clack: something has been strapped on. */
    private fun buckle(): Wave { val x = FloatArray((0.30f * R).toInt()); ring(x, 0f, 1760f, 0.8f, 62f, WOOD); ring(x, 0.075f, 880f, 1f, 40f, WOOD); ring(x, 0.078f, 220f, 0.7f, 26f, WOOD); return finish(x, 0.07f) }

    private fun munch(d: Dice): Wave {
        val x = FloatArray((1.35f * R).toInt()); val a = Pole(); val b = Pole()
        repeat(5) { k ->
            val from = ((0.02f + k * 0.25f + d.range(0f, 0.03f)) * R).toInt(); a.tune(d.range(900f, 1500f), 500f); b.tune(d.range(2300f, 3200f), 900f)
            for (i in 0 until (0.11f * R).toInt()) if (from + i < x.size) { val t = i / R.toFloat(); val grain = if (d.chance(0.05f)) 3f else 0.35f; x[from + i] += b.run(a.run(d.range(-1f, 1f) * grain)) * exp(-t * 34f) * min(1f, t / 0.004f) }
        }
        return finish(x, 0.05f)
    }

    /** Evens out loudness, rounds off peaks, trims rumble, and measures the mouth. */
    private fun finish(x: FloatArray, target: Float): Wave {
        var low = 0f; var prev = 0f
        for (i in x.indices) { low = 0.965f * (low + x[i] - prev); prev = x[i]; x[i] = low }
        // Loudness of the loud parts only, so pauses do not make a phrase louder.
        val block = 480; var sum = 0.0; var n = 0; val levels = ArrayList<Float>()
        for (b in 0 until x.size / block) { var e = 0f; for (i in 0 until block) { val v = x[b * block + i]; e += v * v }; levels += e / block }
        val top = (levels.maxOrNull() ?: 0f) * 0.08f
        for (e in levels) if (e > top) { sum += e; n++ }
        val gain = target / sqrt((sum / max(1, n)).toFloat()).coerceAtLeast(1e-6f)
        val pcm = ShortArray(x.size)
        val fade = (0.006f * R).toInt()
        for (i in x.indices) {
            var v = tanh(x[i] * gain * 1.15f)
            if (i < fade) v *= i / fade.toFloat()
            if (i > x.size - fade) v *= (x.size - i) / fade.toFloat()
            pcm[i] = (clamp(v, -0.98f, 0.98f) * 32767f).toInt().toShort()
        }
        val hop = R / 60; val mouth = FloatArray(pcm.size / hop + 1)
        for (k in mouth.indices) { var e = 0f; var c = 0; for (i in k * hop until min(pcm.size, k * hop + hop * 2)) { val v = pcm[i] / 32768f; e += v * v; c++ }; mouth[k] = clamp01(sqrt(e / max(1, c)) / (target * 1.5f)) }
        return Wave(pcm, mouth)
    }

    private val BELL = floatArrayOf(1f, 1f, 2f, 0.55f, 2.76f, 0.42f, 5.40f, 0.22f, 8.93f, 0.08f)
    private val WOOD = floatArrayOf(1f, 1f, 3.93f, 0.22f, 9.2f, 0.05f)
}
