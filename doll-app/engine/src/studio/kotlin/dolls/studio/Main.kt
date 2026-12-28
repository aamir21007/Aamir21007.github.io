package dolls.studio

import dolls.art.*
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

fun main(args: Array<String>) {
    when (args.getOrNull(0)) {
        "cast" -> cast(args.getOrElse(1) { "out/cast.png" })
        "clips" -> clips(args[1], args[2], args.drop(3))
        "wear" -> wear(args[1])
        "hear" -> hear(args[1])
        "icons" -> icons(args[1], args[2])
        "life" -> life(args[1], args[2], args[3].toLong(), args[4])
        else -> println("cast <file>")
    }
}

const val CW = 84
const val CH = 84

fun blit(img: BufferedImage, c: Canvas, dx: Int, dy: Int, k: Int) {
    for (y in 0 until c.h * k) for (x in 0 until c.w * k) {
        val p = c.argb[(y / k) * c.w + x / k]
        if (p ushr 24 == 255) img.setRGB(dx + x, dy + y, p)
        else if (p ushr 24 > 0) img.setRGB(dx + x, dy + y, dolls.core.Hue.mix(img.getRGB(dx + x, dy + y), p or OPQ, (p ushr 24) / 255f))
    }
}

const val OPQ = 0xFF000000.toInt()

fun save(img: BufferedImage, path: String) {
    val f = File(path); f.absoluteFile.parentFile.mkdirs(); ImageIO.write(img, "png", f)
}

/** Every doll from the front, turned, and from behind. */
fun cast(path: String) {
    val k = 4
    val turns = floatArrayOf(0f, 0.55f, 1.1f, 3.1416f)
    val img = BufferedImage(CW * k * Cast.all.size / 2, CH * k * 4, BufferedImage.TYPE_INT_ARGB)
    val g = img.createGraphics()
    val c = Canvas(CW, CH, CW / 2, CH - 8)
    Cast.all.forEachIndexed { i, m ->
        val col = i % 5; val row = i / 5
        val painter = DollPainter(m)
        for (t in 0 until 2) {
            val x = col * CW * k; val y = (row * 2 + t) * CH * k
            g.color = if ((col + row + t) % 2 == 0) Color(0xC9D9D6) else Color(0xB9CDCB); g.fillRect(x, y, CW * k, CH * k)
            c.clear()
            painter.draw(c, Pose().apply { turn = turns[t] }, Mood())
            blit(img, c, x, y, k)
        }
    }
    save(img, path)
}

/** Film strip: one row per clip, ten evenly spaced moments. */
fun clips(path: String, who: String, names: List<String>) {
    val k = 2
    val cols = 12
    val list = if (names.isEmpty()) dolls.motion.Clip.entries else names.map { dolls.motion.Clip.valueOf(it) }
    val w = 104; val h = 112
    val perRow = if (list.size > 12) 2 else 1
    val rows = (list.size + perRow - 1) / perRow
    val img = BufferedImage(w * k * cols * perRow, h * k * rows, BufferedImage.TYPE_INT_ARGB)
    val g = img.createGraphics()
    list.forEachIndexed { i, clip ->
        val m = if (who == "mix") Cast.all[i % Cast.all.size] else Cast.byId(who)
        val soul = dolls.motion.Souls.of(m.id)
        val pup = dolls.motion.Puppet(m, gait = soul.gait, seed = 7)
        val c = Canvas(w, h, w / 2, h - 14)
        val row = i / perRow; val base = (i % perRow) * cols
        pup.play(clip, 0.01f)
        val steps = 24; val dt = clip.length / (cols * steps / 4f).coerceAtLeast(1f)
        val fine = 1f / 60f
        val total = if (clip.loop) maxOf(clip.length, 1.2f) else clip.length
        var t = 0f
        for (col in 0 until cols) {
            val until = total * (col + 0.6f) / cols
            while (t < until) {
                if (clip == dolls.motion.Clip.WALK || clip == dolls.motion.Clip.RUN || clip == dolls.motion.Clip.CLIMB) { pup.stride = fine * soul.pace / soul.stride; pup.speed = soul.pace / soul.stride }
                pup.update(fine); t += fine
            }
            pup.draw(c)
            val x = (base + col) * w * k; val y = row * h * k
            g.color = if ((row + col) % 2 == 0) Color(0xC9D9D6) else Color(0xBFD1CE); g.fillRect(x, y, w * k, h * k)
            blit(img, c, x, y, k)
            if (col == 0) { g.color = Color(0x22302E); g.drawString("${m.name} ${clip.name}", x + 4, y + 12) }
        }
    }
    save(img, path)
}

/** Wardrobe spot check: a few looks per doll, front and turned. */
fun wear(path: String) {
    val k = 2
    val looks = listOf(
        Look(hat = Hat.HEADPHONES, neck = Neckwear.SCARF), Look(hat = Hat.HALO, back = Backwear.WINGS), Look(hat = Hat.BEANIE, neck = Neckwear.BANDANA),
        Look(hat = Hat.NONE, neck = Neckwear.BOWTIE, glasses = Glasses.ROUND), Look(hat = Hat.NIGHTCAP, back = Backwear.CAPE), Look(neck = Neckwear.MEDAL, back = Backwear.BACKPACK), Look(hat = Hat.NONE, neck = Neckwear.NONE, glasses = Glasses.NONE),
    )
    val w = 92; val h = 100
    val img = BufferedImage(w * k * looks.size * 2, h * k * Cast.all.size / 2, BufferedImage.TYPE_INT_ARGB)
    val g = img.createGraphics()
    val c = Canvas(w, h, w / 2, h - 10)
    Cast.all.forEachIndexed { r, m -> looks.forEachIndexed { i, l ->
        val painter = DollPainter(m, l)
        c.clear()
        painter.draw(c, Pose().apply { turn = if (i == 4 || i == 5) 0.95f else 0f }, Mood())
        val x = (i + (r % 2) * looks.size) * w * k; val y = r / 2 * h * k
        g.color = if ((r + i) % 2 == 0) Color(0xC9D9D6) else Color(0xBFD1CE); g.fillRect(x, y, w * k, h * k)
        blit(img, c, x, y, k)
    } }
    save(img, path)
}

/** A phone-sized world over time: waits until [until] happens, then shows what follows. */
fun life(path: String, who: String, seed: Long, until: String) {
    val world = dolls.mind.World(180f, 330f); val m = Cast.byId(who)
    val c = dolls.mind.Critter(m, Look(), world, dolls.mind.Habits(), dolls.mind.Senses(night = until == "ASLEEP"), seed = seed)
    val cv = Canvas(112, 124, 56, 108)
    var n = 0
    while (n < 900 * 60 && c.state.name != until && c.puppet.clip.name != until) { c.tick(1 / 60f); c.update(1 / 60f); n++ }
    val shots = 14; val sw = 180; val sh = 340
    val img = BufferedImage(sw * shots, sh, BufferedImage.TYPE_INT_ARGB); val g = img.createGraphics()
    for (i in 0 until shots) {
        repeat(36) { c.tick(1 / 60f); c.update(1 / 60f) }
        g.color = if (i % 2 == 0) Color(0xC9D9D6) else Color(0xBFD1CE); g.fillRect(i * sw, 0, sw, sh); g.color = Color(0x9FB5B1); g.fillRect(i * sw, 330, sw, 10)
        c.puppet.draw(cv)
        val x0 = i * sw + c.x.toInt() - cv.ox; val y0 = 330 - c.y.toInt() - cv.oy
        for (y in 0 until cv.h) for (x in 0 until cv.w) { val p = cv.argb[y * cv.w + x]; val px = x0 + x; val py = y0 + y; if (p ushr 24 > 127 && px in i * sw until (i + 1) * sw && py in 0 until sh) img.setRGB(px, py, p) }
        g.color = Color(0x22302E); g.drawString("${c.state} ${c.puppet.clip}", i * sw + 4, 12)
    }
    save(img, path); println("$who found $until after ${n / 60}s")
}
