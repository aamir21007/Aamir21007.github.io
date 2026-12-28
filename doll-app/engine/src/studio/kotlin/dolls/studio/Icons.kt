package dolls.studio

import dolls.art.*
import dolls.core.Hue
import java.awt.Color
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import kotlin.math.sqrt

/** One home-screen icon: who is on it, how it looks at you, and the light behind it. */
class IconArt(val id: String, val doll: String, val top: Int, val low: Int, val eyes: Eyes, val mouth: Mouth, val turn: Float = 0f, val tilt: Float = 0f, val dx: Float = 0f, val dy: Float = 0f, val look: Look = Look(), val brows: Brows = Brows.NONE)

val ICONS = listOf(
    IconArt("pom", "pom", 0xFFC76B, 0xF08A4B, Eyes.OPEN, Mouth.SMILE, turn = 0.16f, tilt = 0.06f, dy = -3f),
    IconArt("miso", "miso", 0x7CC4B8, 0x2F8C84, Eyes.HAPPY, Mouth.SMILE, turn = -0.14f, tilt = -0.07f, dy = -4f),
    IconArt("lolo", "lolo", 0xCDEBE2, 0x79C6C9, Eyes.OPEN, Mouth.BIG_O, turn = 0.10f, dy = -8f),
    IconArt("boba", "boba", 0xF3DFC0, 0xE2A66B, Eyes.HAPPY, Mouth.SMILE, turn = 0.12f, dy = -4f),
    IconArt("puddle", "puddle", 0xF7D36C, 0xE9A23B, Eyes.OPEN, Mouth.SMILE, turn = -0.12f),
    IconArt("ember", "ember", 0x9ED8C6, 0x3F9A8E, Eyes.WINK, Mouth.GRIN, turn = 0.24f, tilt = 0.08f, dy = -5f),
    IconArt("dot", "dot", 0xFF9B7A, 0xE4574C, Eyes.HAPPY, Mouth.SMILE, turn = -0.14f, tilt = 0.05f, dy = -4f),
    IconArt("quip", "quip", 0xFFD45E, 0xF29A38, Eyes.OPEN, Mouth.GRIN, turn = 0.22f, tilt = 0.09f, dy = -4f),
    IconArt("coral", "coral", 0x8EDCD6, 0x2FA7AE, Eyes.WINK, Mouth.GRIN, turn = -0.2f, tilt = -0.09f, dy = -7f),
    IconArt("dune", "dune", 0xFFC58A, 0xF2745F, Eyes.OPEN, Mouth.SMILE, turn = 0.14f, tilt = 0.05f, dy = -9f),
    IconArt("night", "pom", 0x2C5563, 0x12303C, Eyes.SHUT, Mouth.SMILE, turn = 0.12f, tilt = 0.12f, dy = -4f, look = Look(hat = Hat.NIGHTCAP)),
)

const val ICON = 62

private fun back(top: Int, low: Int): IntArray = IntArray(ICON * ICON) { i ->
    val x = i % ICON; val y = i / ICON
    // Light pooled behind the head, in clean dithered steps.
    val d = sqrt((x - 30.5f) * (x - 30.5f) + (y - 25f) * (y - 25f)) / 40f
    val bayer = floatArrayOf(0f, 8f, 2f, 10f, 12f, 4f, 14f, 6f, 3f, 11f, 1f, 9f, 15f, 7f, 13f, 5f)[(y and 3) * 4 + (x and 3)] / 16f - 0.5f
    val k = (kotlin.math.floor((d * 5f + bayer * 0.55f).coerceIn(0f, 4.99f)) / 4f)
    Hue.mix(top or OPQ, low or OPQ, k)
}

private fun front(a: IconArt): Canvas {
    val m = Cast.byId(a.doll); val c = Canvas(ICON, ICON, ICON / 2 + a.dx.toInt(), 0)
    val p = DollPainter(m, a.look)
    // Head centred, shoulders running out of the bottom.
    val mid = m.frame.headY + m.skull.b * (if (a.doll == "pom") 0.42f else 0.62f)
    c.oy = (33 + mid + a.dy).toInt()
    c.clear(); p.draw(c, Pose().apply { turn = a.turn; tilt = a.tilt; lift = 0f }, Mood(eyes = a.eyes, mouth = a.mouth, brows = a.brows))
    return c
}

private fun scale(px: IntArray, k: Int): BufferedImage { val o = BufferedImage(432, 432, BufferedImage.TYPE_INT_ARGB); val pad = (432 - ICON * k) / 2; for (y in 0 until 432) for (x in 0 until 432) { val p = px[((y - pad).floorDiv(k)).coerceIn(0, ICON - 1) * ICON + ((x - pad).floorDiv(k)).coerceIn(0, ICON - 1)]; o.setRGB(x, y, p) }; return o }

/** Adaptive-icon layers into [res], and a contact sheet as launchers would show them. */
fun icons(res: String, sheet: String) {
    val tiles = ArrayList<BufferedImage>()
    for (a in ICONS) {
        val b = scale(back(a.top, a.low), 7); val c = front(a); val f = scale(c.argb, 7)
        save(b, "$res/ic_${a.id}_back.png"); save(f, "$res/ic_${a.id}_front.png")
        val mono = IntArray(ICON * ICON) { i -> val p = c.argb[i]; if (p ushr 24 < 128) 0 else { val l = Hue.lightness(p); if (l < 0.42f) 0x33FFFFFF else OPQ or 0xFFFFFF } }
        save(scale(mono, 7), "$res/ic_${a.id}_mono.png")
        val t = BufferedImage(432, 432, BufferedImage.TYPE_INT_ARGB); val g = t.createGraphics(); g.drawImage(b, 0, 0, null); g.drawImage(f, 0, 0, null)
        val v = BufferedImage(288, 288, BufferedImage.TYPE_INT_ARGB); val h = v.createGraphics(); h.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON)
        h.clip = RoundRectangle2D.Float(0f, 0f, 288f, 288f, 150f, 150f); h.drawImage(t, -72, -72, null); tiles += v
    }
    val o = BufferedImage(6 * 320, ((tiles.size + 5) / 6) * 320, BufferedImage.TYPE_INT_ARGB); val g = o.createGraphics(); g.color = Color(0xE9EDEB); g.fillRect(0, 0, o.width, o.height)
    tiles.forEachIndexed { i, t -> g.drawImage(t, (i % 6) * 320 + 16, (i / 6) * 320 + 16, null) }
    save(o, sheet)
}
