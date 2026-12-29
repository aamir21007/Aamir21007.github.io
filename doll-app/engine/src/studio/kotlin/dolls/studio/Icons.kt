package dolls.studio

import dolls.art.*
import dolls.core.Hue
import java.awt.Color
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage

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
    IconArt("rumpus", "rumpus", 0xBFE3C4, 0x5FAE9C, Eyes.WINK, Mouth.GRIN, turn = -0.18f, tilt = -0.10f, dy = -5f),
    IconArt("night", "pom", 0x2C5563, 0x12303C, Eyes.SHUT, Mouth.SMILE, turn = 0.12f, tilt = 0.12f, dy = -4f, look = Look(hat = Hat.NIGHTCAP)),
)

private const val ICON = Badge.SIZE
private fun front(a: IconArt) = Badge.front(Cast.byId(a.doll), a.look, a.eyes, a.mouth, a.turn, a.tilt, a.dx, a.dy, a.brows)

private fun scale(px: IntArray, k: Int): BufferedImage { val o = BufferedImage(432, 432, BufferedImage.TYPE_INT_ARGB); val pad = (432 - ICON * k) / 2; for (y in 0 until 432) for (x in 0 until 432) { val p = px[((y - pad).floorDiv(k)).coerceIn(0, ICON - 1) * ICON + ((x - pad).floorDiv(k)).coerceIn(0, ICON - 1)]; o.setRGB(x, y, p) }; return o }

/** Adaptive-icon layers into [res], and a contact sheet as launchers would show them. */
fun icons(res: String, sheet: String) {
    val tiles = ArrayList<BufferedImage>()
    for (a in ICONS) {
        val b = scale(Badge.back(a.top, a.low), 7); val c = front(a); val f = scale(c.argb, 7)
        save(b, "$res/ic_${a.id}_back.png"); save(f, "$res/ic_${a.id}_front.png")
        val mono = IntArray(ICON * ICON) { i -> val p = c.argb[i]; if (p ushr 24 < 128) 0 else { val l = Hue.lightness(p); if (l < 0.42f) 0x33FFFFFF else OPQ or 0xFFFFFF } }
        save(scale(mono, 7), "$res/ic_${a.id}_mono.png")
        val t = BufferedImage(432, 432, BufferedImage.TYPE_INT_ARGB); val g = t.createGraphics(); g.drawImage(b, 0, 0, null); g.drawImage(f, 0, 0, null)
        val v = BufferedImage(288, 288, BufferedImage.TYPE_INT_ARGB); val h = v.createGraphics(); h.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON)
        h.clip = RoundRectangle2D.Float(0f, 0f, 288f, 288f, 150f, 150f); h.drawImage(t, -72, -72, null); tiles += v
    }
    // The status bar shows a small white cut-out: just the lead doll's face.
    val m = front(ICONS[0]); val w = 48; val dots = StringBuilder()
    fun on(x: Int, y: Int): Boolean { if (x >= w) return false; val p = m.argb[(y + 7) * ICON + x + 7]; return (p ushr 24) > 127 && Hue.lightness(p) >= 0.42f }
    for (y in 0 until w) {
        var x = 0
        while (x < w) { if (!on(x, y)) { x++; continue }; val from = x; while (on(x, y)) x++; val n = x - from; dots.append("M$from,${y}h${n}v1h-${n}z") }
    }
    java.io.File(res).resolveSibling("drawable").also { it.mkdirs() }.resolve("stat_doll.xml").writeText("""<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="24dp" android:height="24dp" android:viewportWidth="$w" android:viewportHeight="$w">
    <path android:fillColor="#FFFFFF" android:pathData="$dots" />
</vector>
""")
    val o = BufferedImage(6 * 320, ((tiles.size + 5) / 6) * 320, BufferedImage.TYPE_INT_ARGB); val g = o.createGraphics(); g.color = Color(0xE9EDEB); g.fillRect(0, 0, o.width, o.height)
    tiles.forEachIndexed { i, t -> g.drawImage(t, (i % 6) * 320 + 16, (i / 6) * 320 + 16, null) }
    save(o, sheet)
}
