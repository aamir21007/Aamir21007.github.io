package dolls

import dolls.art.*
import dolls.motion.*
import kotlin.test.Test
import kotlin.test.assertTrue

class MotionTest {
    private val w = 112; private val h = 124

    private fun edges(c: Canvas): String? {
        // Outlines touching the border mean the drawing was cut off.
        val g = c.group
        for (x in 0 until w) { if (g[x].toInt() != 0) return "top at $x"; if (g[(h - 1) * w + x].toInt() != 0) return "bottom at $x" }
        for (y in 0 until h) { if (g[y * w].toInt() != 0) return "left at $y"; if (g[y * w + w - 1].toInt() != 0) return "right at $y" }
        return null
    }

    @Test fun `every clip stays inside the canvas for every doll`() {
        val c = Canvas(w, h, w / 2, h - 16)
        val bad = ArrayList<String>()
        for (m in Cast.all) {
            val soul = Souls.of(m.id)
            for (clip in Clip.entries) for (dir in floatArrayOf(1f, -1f)) {
                val p = Puppet(m, gait = soul.gait, seed = 3); p.facing = dir
                p.play(clip, 0.01f)
                var t = 0f; val end = clip.length.coerceAtMost(4f); var frame = 0
                while (t < end) {
                    if (clip == Clip.WALK || clip == Clip.RUN || clip == Clip.CLIMB) { p.stride = soul.pace / soul.stride / 30f; p.speed = 1f }
                    p.update(1 / 30f); t += 1 / 30f
                    for (v in p.pose.v) assertTrue(v.isFinite() && kotlin.math.abs(v) < 90f, "${m.id} $clip $v")
                    if (frame++ % 5 == 0) { p.draw(c); edges(c)?.let { bad += "${m.id} $clip $dir @%.2f: $it".format(t) } }
                }
            }
        }
        assertTrue(bad.isEmpty(), bad.distinctBy { it.substringBefore('@') }.take(20).joinToString("\n"))
    }

    @Test fun `every look draws and changes the picture`() {
        val c = Canvas(w, h, w / 2, h - 16)
        for (m in Cast.all) {
            fun shot(l: Look): Int { c.clear(); DollPainter(m, l).draw(c, Pose(), Mood()); return c.argb.contentHashCode() }
            val plain = shot(Look(hat = Hat.NONE, glasses = Glasses.NONE, neck = Neckwear.NONE, back = Backwear.NONE))
            for (x in Hat.entries) if (x != Hat.OWN && x != Hat.NONE) assertTrue(shot(Look(hat = x, glasses = Glasses.NONE, neck = Neckwear.NONE, back = Backwear.NONE)) != plain, "${m.id} $x")
            for (x in Glasses.entries) if (x != Glasses.OWN && x != Glasses.NONE) assertTrue(shot(Look(hat = Hat.NONE, glasses = x, neck = Neckwear.NONE, back = Backwear.NONE)) != plain, "${m.id} $x")
            for (x in Neckwear.entries) if (x != Neckwear.OWN && x != Neckwear.NONE) assertTrue(shot(Look(hat = Hat.NONE, glasses = Glasses.NONE, neck = x, back = Backwear.NONE)) != plain, "${m.id} $x")
            m.tints.forEachIndexed { i, t -> assertTrue(shot(Look(mapOf(i to 0x7A4FD0), hat = Hat.OWN)) != shot(Look()), "${m.id} ${t.label}") }
        }
    }

    @Test fun `gait ground curves start at zero, end at one and never go backwards`() {
        for (g in Gait.entries) {
            var last = -1e-4f
            for (i in 0..200) { val v = g.ground(i / 200f); assertTrue(v >= last - 1e-3f, "$g at $i"); last = v }
            assertTrue(kotlin.math.abs(g.ground(0f)) < 1e-3f && kotlin.math.abs(g.ground(1f) - 1f) < 2e-2f, "$g ends")
        }
    }
}
