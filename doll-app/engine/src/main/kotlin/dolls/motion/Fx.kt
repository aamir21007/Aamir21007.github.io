package dolls.motion

import dolls.art.Canvas
import dolls.art.Stamp
import dolls.core.Dice
import dolls.core.Hue
import dolls.core.TAU
import dolls.core.clamp01
import kotlin.math.roundToInt
import kotlin.math.sin

/** Little pictures that pop out of a doll. */
enum class Puff(val life: Float) {
    HEART(1.5f), SPARKLE(0.9f), STAR(1.1f), NOTE(1.6f), ZZZ(2.2f), SWEAT(0.9f), DUST(0.45f), BANG(0.9f), ASK(1.1f), ANGER(0.9f),
    CRUMB(0.6f), CONFETTI(1.7f), BUBBLE(1.8f), STEAM(0.9f), SPARK(0.4f), WAVE(0.7f), DROP(0.6f), LEAF(2.0f), GEAR(1.2f), PIXEL(0.8f), PLANE(1.1f), TEAR(0.9f), KNOCK(0.5f),
    /** What a rocket leaves behind. It stays where it was let go, while the doll is long gone. */
    SMOKE(0.55f), EMBER(0.30f),
    /** Air rushing past somebody who falls. */
    WIND(0.32f)
}

/** Pixel-art particles, drawn on the same grid as the doll. Fixed pool, no garbage. */
class FxLayer(private val dice: Dice, size: Int = 64) {
    private class P {
        var kind = Puff.HEART; var x = 0f; var y = 0f; var vx = 0f; var vy = 0f
        var age = 0f; var life = 0f; var seed = 0f; var tint = 0; var on = false; var side = 1f
    }

    private val pool = Array(size) { P() }
    var alive = 0; private set

    fun clear() { pool.forEach { it.on = false }; alive = 0 }

    /** [x], [y] are canvas pixels. */
    fun add(kind: Puff, x: Float, y: Float, side: Float = dice.sign(), tint: Int = 0, spread: Float = 1f) {
        val p = pool.firstOrNull { !it.on } ?: return
        p.on = true; p.kind = kind; p.age = 0f; p.life = kind.life * dice.range(0.85f, 1.15f)
        p.seed = dice.f(); p.side = side; p.x = x; p.y = y; p.tint = tint
        when (kind) {
            Puff.HEART -> { p.vx = side * dice.range(3f, 10f) * spread; p.vy = -dice.range(12f, 20f) }
            Puff.SPARKLE, Puff.STAR -> { p.vx = side * dice.range(4f, 16f) * spread; p.vy = -dice.range(4f, 16f) }
            Puff.NOTE -> { p.vx = side * dice.range(4f, 9f); p.vy = -dice.range(12f, 17f) }
            Puff.ZZZ -> { p.vx = side * 5.5f; p.vy = -9f }
            Puff.SWEAT -> { p.vx = side * 14f; p.vy = -16f }
            Puff.DUST -> { p.vx = side * dice.range(10f, 22f) * spread; p.vy = -dice.range(1f, 6f) }
            Puff.BANG, Puff.ASK, Puff.ANGER -> { p.vx = 0f; p.vy = -6f }
            Puff.CRUMB -> { p.vx = dice.range(-14f, 14f); p.vy = -dice.range(4f, 14f) }
            Puff.CONFETTI -> { p.vx = dice.range(-30f, 30f); p.vy = -dice.range(28f, 52f) }
            Puff.BUBBLE -> { p.vx = side * dice.range(9f, 20f); p.vy = -dice.range(10f, 17f) }
            Puff.STEAM -> { p.vx = side * 14f; p.vy = -5f }
            Puff.SPARK -> { p.vx = dice.range(-26f, 26f); p.vy = dice.range(-26f, 8f) }
            Puff.WAVE -> { p.vx = side * 15f; p.vy = 0f }
            Puff.DROP -> { p.vx = dice.range(-5f, 5f); p.vy = -10f }
            Puff.LEAF -> { p.vx = side * 5f; p.vy = 7f }
            Puff.GEAR -> { p.vx = side * 6f; p.vy = -9f }
            Puff.PIXEL -> { p.vx = dice.range(-18f, 18f); p.vy = -dice.range(6f, 26f) }
            Puff.PLANE -> { p.vx = side * 16f; p.vy = -8f }
            Puff.TEAR -> { p.vx = side * dice.range(16f, 30f) * spread; p.vy = -dice.range(16f, 30f) }
            Puff.KNOCK -> { p.vx = 0f; p.vy = 0f }
            Puff.SMOKE -> { p.vx = dice.range(-9f, 9f); p.vy = dice.range(-7f, 5f) }
            Puff.EMBER -> { p.vx = dice.range(-16f, 16f); p.vy = dice.range(4f, 22f) }
            Puff.WIND -> { p.vx = 0f; p.vy = -dice.range(260f, 380f) }
        }
        alive++
    }

    fun step(dt: Float) {
        for (p in pool) {
            if (!p.on) continue
            p.age += dt
            if (p.age >= p.life) { p.on = false; alive--; continue }
            when (p.kind) {
                Puff.HEART, Puff.NOTE, Puff.BUBBLE -> p.x += sin((p.age * 1.2f + p.seed) * TAU) * 7f * dt
                Puff.ZZZ -> p.x += sin((p.age * 0.7f) * TAU) * 5f * dt
                Puff.SWEAT, Puff.CRUMB, Puff.DROP, Puff.PIXEL, Puff.TEAR -> p.vy += 90f * dt
                Puff.CONFETTI -> { p.vy += 62f * dt; p.vx *= 1f - 1.4f * dt; p.x += sin((p.age * 2.2f + p.seed) * TAU) * 9f * dt }
                Puff.SPARKLE, Puff.STAR, Puff.DUST, Puff.STEAM, Puff.SMOKE -> { p.vx *= 1f - 3f * dt; p.vy *= 1f - 3f * dt }
                Puff.LEAF -> p.x += sin((p.age * 0.9f + p.seed) * TAU) * 14f * dt
                Puff.PLANE -> { p.vx += p.side * 46f * dt; p.vy -= 46f * dt }
                else -> {}
            }
            p.x += p.vx * dt; p.y += p.vy * dt
        }
    }

    /** The doll has moved by so much, in art pixels, and everything in the air is to stay where it is. */
    fun leave(dx: Float, dy: Float) { for (p in pool) if (p.on) { p.x -= dx; p.y += dy } }

    /** The visible part of the canvas; particles dissolve as they reach its edge instead of being cut. */
    var left = 0; var top = 0; var right = Int.MAX_VALUE

    fun draw(c: Canvas) {
        for (p in pool) if (p.on) draw(c, p)
    }

    private fun draw(c: Canvas, p: P) {
        val u = p.age / p.life
        var fade = if (u > 0.72f) clamp01((1f - u) / 0.28f) else 1f
        val room = minOf(p.x - left, minOf(right, c.w) - p.x, p.y - top)
        if (room < 7f) fade *= clamp01((room - 1f) / 6f)
        // Fades by dropping pixels in a pattern, as pixel art does, rather than by going see-through.
        val x = p.x.roundToInt(); val y = p.y.roundToInt()
        val art: Stamp = when (p.kind) {
            Puff.HEART -> if (u < 0.12f) heartS else heart
            Puff.SPARKLE -> if (u < 0.2f || u > 0.75f) sparkS else spark
            Puff.STAR -> star
            Puff.NOTE -> if (p.seed < 0.5f) note else notes
            Puff.ZZZ -> if (u < 0.33f) zS else if (u < 0.66f) zM else zL
            Puff.SWEAT, Puff.DROP, Puff.TEAR -> drop
            Puff.KNOCK -> if (u < 0.4f) knockS else knock
            Puff.DUST -> if (u < 0.4f) dustL else dustS
            Puff.BANG -> bang; Puff.ASK -> ask; Puff.ANGER -> anger
            Puff.CRUMB, Puff.PIXEL -> dot2
            Puff.CONFETTI -> if (((p.age * 9 + p.seed * 4).toInt() and 1) == 0) dot2 else bar
            Puff.BUBBLE -> if (p.seed < 0.5f) bubbleS else bubble
            Puff.STEAM -> dustL
            Puff.SMOKE -> if (u < 0.25f) cloudL else if (u < 0.55f) cloud else if (u < 0.8f) dustL else dustS
            Puff.EMBER -> if (u < 0.5f) dot2 else dot1
            Puff.WIND -> gust
            Puff.SPARK -> dot1
            Puff.WAVE -> wave
            Puff.LEAF -> leaf
            Puff.GEAR -> gear
            Puff.PLANE -> plane
        }
        val main = if (p.tint != 0) p.tint else when (p.kind) {
            Puff.HEART -> 0xFFF0506E.toInt()
            Puff.SPARKLE -> 0xFFFFE08A.toInt(); Puff.STAR -> 0xFFFFC94D.toInt()
            Puff.NOTE -> 0xFFFFD36B.toInt()
            Puff.ZZZ -> 0xFFEAF6F4.toInt()
            Puff.SWEAT, Puff.DROP, Puff.TEAR -> 0xFF7CCBEA.toInt()
            Puff.KNOCK -> 0xFFFFF7E6.toInt()
            Puff.DUST, Puff.STEAM -> 0xFFE9E2D6.toInt()
            Puff.SMOKE -> if (p.seed < 0.4f) 0xFFFFF7E9.toInt() else 0xFFE9E2D6.toInt()
            Puff.EMBER -> if (u < 0.4f) 0xFFFFE07A.toInt() else 0xFFFF8A3C.toInt()
            Puff.WIND -> if (p.seed < 0.5f) 0xFFFFFFFF.toInt() else 0xFFA9DCE8.toInt()
            Puff.BANG -> 0xFFE8574A.toInt(); Puff.ASK -> 0xFFFFF1D6.toInt(); Puff.ANGER -> 0xFFE8574A.toInt()
            Puff.CRUMB -> 0xFFB9804D.toInt()
            Puff.CONFETTI, Puff.PIXEL -> party[(p.seed * party.size).toInt().coerceAtMost(party.size - 1)]
            Puff.BUBBLE -> 0xFFBFE8EC.toInt()
            Puff.SPARK -> 0xFFFFE08A.toInt()
            Puff.PLANE -> 0xFFFFF7E6.toInt()
            Puff.WAVE -> 0xFFFFF7E6.toInt()
            Puff.LEAF -> 0xFF7DB55A.toInt()
            Puff.GEAR -> 0xFFB9C3C6.toInt()
        }
        val line = if (p.kind == Puff.ZZZ || p.kind == Puff.WAVE || p.kind == Puff.PLANE || p.kind == Puff.ASK || p.kind == Puff.NOTE || p.kind == Puff.KNOCK) DARK_LINE else Hue.ink(main)
        val flip = p.side < 0 && (p.kind == Puff.WAVE || p.kind == Puff.NOTE || p.kind == Puff.LEAF || p.kind == Puff.PLANE)
        for (sy in 0 until art.h) for (sx in 0 until art.w) {
            val ch = art.cells[sy * art.w + if (flip) art.w - 1 - sx else sx]
            if (ch == '.' || ch == ' ') continue
            val px = x - art.ax + sx; val py = y - art.ay + sy
            if (px < 0 || py < 0 || px >= c.w || py >= c.h) continue
            if (fade < 1f && BAYER[(py and 3) * 4 + (px and 3)] >= fade * 16f) continue
            c.argb[py * c.w + px] = when (ch) { '#' -> line; 'o' -> 0xFFFFFFFF.toInt(); else -> main }
        }
    }

    companion object {
        private const val DARK_LINE = 0xFF2B3A42.toInt()
        private val BAYER = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)
        val party = intArrayOf(0xFFF0605A.toInt(), 0xFFFFC94D.toInt(), 0xFF2FA9A3.toInt(), 0xFFF79AB2.toInt(), 0xFF8CC06A.toInt(), 0xFFFFF7E6.toInt())

        private val heart = Stamp(
            """
            .##.##.
            #oh#hh#
            #ohhhh#
            #hhhhh#
            .#hhh#.
            ..#h#..
            ...#...
            """)
        private val heartS = Stamp(
            """
            .#.#.
            #h#h#
            #hhh#
            .#h#.
            ..#..
            """)
        private val spark = Stamp(
            """
            ...h...
            ...h...
            ..hoh..
            hhooohh
            ..hoh..
            ...h...
            ...h...
            """)
        private val sparkS = Stamp(
            """
            .h.
            hoh
            .h.
            """)
        private val star = Stamp(
            """
            ...#...
            ..#h#..
            ###o###
            #hohhh#
            .#hhh#.
            #hh#hh#
            ##...##
            """)
        private val note = Stamp(
            """
            ..##..
            ..#h#.
            ..##h#
            ..#.##
            .##...
            #hh#..
            .##...
            """)
        private val notes = Stamp(
            """
            .######
            .#hhhh#
            .##..##
            .#....#
            ##..##.
            h#.#h#.
            #..##..
            """)
        /** Adds a drop shadow, so light letters read on any wallpaper. */
        private fun shaded(art: String): Stamp {
            val r = art.trimIndent().trim('\n').split('\n'); val w = r.maxOf { it.length } + 1; val h = r.size + 1
            fun lit(x: Int, y: Int) = r.getOrNull(y)?.getOrNull(x) == 'h'
            return Stamp((0 until h).joinToString("\n") { y -> String(CharArray(w) { x -> if (lit(x, y)) 'h' else if (lit(x - 1, y - 1) || lit(x - 1, y)) '#' else '.' }) })
        }
        private val zS = shaded(
            """
            hhh
            .h.
            hhh
            """)
        private val zM = shaded(
            """
            hhhh
            ..h.
            .h..
            hhhh
            """)
        private val zL = shaded(
            """
            hhhhh
            ...h.
            ..h..
            .h...
            hhhhh
            """)
        private val drop = Stamp(
            """
            ..#..
            .#h#.
            #oh h#
            #hhh#
            .###.
            """.replace("#oh h#", "#ohh#"))
        private val dustL = Stamp(
            """
            .hh.
            hoho
            .hh.
            """)
        private val dustS = Stamp(
            """
            hh
            hh
            """)
        private val gust = Stamp(
            """
            h
            h
            h
            h
            h
            h
            h
            h
            h
            """)
        private val cloud = Stamp(
            """
            .hhh.
            hoohh
            hohhh
            .hhh.
            """)
        private val cloudL = Stamp(
            """
            ..hhh..
            .hoohh.
            hoohhhh
            hohhhhh
            .hhhhh.
            ..hhh..
            """)
        private val bang = Stamp(
            """
            .##.
            #hh#
            #hh#
            #hh#
            .##.
            #hh#
            .##.
            """)
        private val ask = Stamp(
            """
            .###.
            #hhh#
            ###h#
            .#h#.
            ..#..
            .#h#.
            ..#..
            """)
        private val anger = Stamp(
            """
            .h.h.
            hh.hh
            .....
            hh.hh
            .h.h.
            """)
        private val dot1 = Stamp("h")
        private val dot2 = Stamp(
            """
            hh
            hh
            """)
        private val bar = Stamp("hhh")
        private val bubble = Stamp(
            """
            ..###..
            .#...#.
            #.oo..#
            #.o...#
            #.....#
            .#...#.
            ..###..
            """)
        private val bubbleS = Stamp(
            """
            .##.
            #o.#
            #..#
            .##.
            """)
        private val wave = Stamp(
            """
            ##...
            #h##.
            .#hh#
            ..#h#
            ..#h#
            ..#h#
            .#hh#
            #h##.
            ##...
            """)
        private val leaf = Stamp(
            """
            ..##
            .#h#
            #ho#
            #h#.
            #...
            """)
        private val plane = Stamp(
            """
            ........##
            .....##hh#
            ..###hhh#.
            ##hhh#hh#.
            .##h#hhh#.
            ...##hh#..
            ....#hh#..
            ....#h#...
            ....##....
            """)
        /** Rings on the glass where a fist has just knocked. */
        private val knockS = shaded(
            """
            ..hhh..
            .h...h.
            h.....h
            h.....h
            h.....h
            .h...h.
            ..hhh..
            """)
        private val knock = shaded(
            """
            ...hhhhh...
            .hh.....hh.
            .h.......h.
            h.........h
            h.........h
            h.........h
            h.........h
            h.........h
            .h.......h.
            .hh.....hh.
            ...hhhhh...
            """)
        private val gear = Stamp(
            """
            ..#.#..
            .#h#h#.
            #hhhhh#
            .#h.h#.
            #hhhhh#
            .#h#h#.
            ..#.#..
            """)
    }
}
