package dolls.art

import dolls.core.Hue
import dolls.core.Lch
import kotlin.math.floor
import kotlin.math.sqrt

/** Draws home-screen icons: a face that fills the frame, with light pooled behind it. */
object Badge {
    /** Dots along one side. Home screens crop this to about two thirds. */
    const val SIZE = 62
    private const val SOLID = 0xFF000000.toInt()

    fun back(top: Int, low: Int): IntArray = IntArray(SIZE * SIZE) { i ->
        val x = i % SIZE; val y = i / SIZE
        // Light pooled behind the head, in clean dithered steps.
        val d = sqrt((x - 30.5f) * (x - 30.5f) + (y - 25f) * (y - 25f)) / 40f
        val bayer = BAYER[(y and 3) * 4 + (x and 3)] / 16f - 0.5f
        val k = (floor((d * 5f + bayer * 0.55f).coerceIn(0f, 4.99f)) / 4f)
        Hue.mix(top or SOLID, low or SOLID, k)
    }
    /** The same for one colour, with its darker neighbour around it. */
    fun back(colour: Int): IntArray { val c = Lch.of(colour); return back(Lch((c.l + 0.05f).coerceAtMost(0.97f), c.c * 0.9f, c.h).toRgb(), Lch((c.l - 0.11f).coerceAtLeast(0.12f), c.c * 1.12f, c.h - 0.10f).toRgb()) }

    /** Head centred, shoulders running out of the bottom. */
    fun front(m: DollModel, look: Look, eyes: Eyes = Eyes.OPEN, mouth: Mouth = Mouth.SMILE, turn: Float = 0.14f, tilt: Float = 0.05f, dx: Float = 0f, dy: Float = -4f, brows: Brows = Brows.NONE): Canvas {
        val c = Canvas(SIZE, SIZE, SIZE / 2 + dx.toInt(), 0); val mid = m.frame.headY + m.skull.b * (if (m.id == "pom") 0.42f else 0.62f)
        c.oy = (33 + mid + dy).toInt(); c.clear()
        DollPainter(m, look).draw(c, Pose().apply { this.turn = turn; this.tilt = tilt; lift = 0f }, Mood(eyes = eyes, mouth = mouth, brows = brows))
        return c
    }

    /** Both layers in one picture. */
    fun whole(m: DollModel, look: Look, colour: Int, eyes: Eyes = Eyes.OPEN): IntArray {
        val b = back(colour); val f = front(m, look, eyes).argb
        for (i in b.indices) if (f[i] ushr 24 > 127) b[i] = f[i]
        return b
    }

    private val BAYER = floatArrayOf(0f, 8f, 2f, 10f, 12f, 4f, 14f, 6f, 3f, 11f, 1f, 9f, 15f, 7f, 13f, 5f)
}
