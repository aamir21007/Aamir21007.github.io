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
        "scene" -> scene(args[1])
        "hear" -> hear(args[1])
        "icons" -> icons(args[1], args[2])
        "speed" -> speed()
        "effort" -> effort()
        "ask" -> ask(File(args[1]))
        "life" -> life(args[1], args[2], args[3].toLong(), args[4])
        else -> println("cast <file>")
    }
}

/** How long one picture of each doll takes to draw. */
fun speed() {
    val c = Canvas(112, 124, 56, 108); val all = ArrayList<Pair<String, Double>>()
    for (round in 0..2) { all.clear(); for (d in Cast.all) { val p = dolls.motion.Puppet(d, Look(), dolls.motion.Souls.of(d.id).gait); p.play(dolls.motion.Clip.WALK); val t = System.nanoTime(); repeat(200) { p.update(0.033f); p.draw(c) }; all += d.id to (System.nanoTime() - t) / 200e6 } }
    println(all.joinToString { "%s %.2f ms".format(it.first, it.second) } + "  average %.2f ms".format(all.sumOf { it.second } / all.size))
}

/** Twenty minutes in the life of a doll nobody touches: how many pictures it asks for, and how many of them are new. */
fun effort() {
    for (id in listOf("pom", "miso", "quip")) {
        val world = dolls.mind.World(270f, 560f); val c = dolls.mind.Critter(Cast.all.first { it.id == id }, Look(), world, dolls.mind.Habits(), dolls.mind.Senses(), seed = 5L); c.enter(0.5f)
        val a = Canvas(112, 124, 56, 108); val b = Canvas(112, 124, 56, 108); var turn = false; var owed = 0f; var drawn = 0; var fresh = 0; var x = 0; var y = 0; val by = HashMap<String, IntArray>(); val total = 20 * 60
        for (i in 0 until total * 60) {
            owed += 1 / 60f; if (owed < 1f / c.fps - 0.006f) continue
            var left = owed; owed = 0f; while (left > 0.0001f) { val s = minOf(left, 0.034f); c.update(s); left -= s }
            val now = if (turn) a else b; turn = !turn; c.puppet.draw(now); val nx = (c.x * 4).toInt(); val ny = (c.y * 4).toInt()
            val new = !a.argb.contentEquals(b.argb) || nx != x || ny != y; x = nx; y = ny; drawn++; if (new) fresh++
            by.getOrPut(c.state.name) { IntArray(2) }.let { it[0]++; if (new) it[1]++ }
        }
        println("$id: %.1f pictures a second, %.1f of them new  ".format(drawn / total.toFloat(), fresh / total.toFloat()) + by.entries.sortedByDescending { it.value[0] }.joinToString { "${it.key} ${it.value[0] / total.toFloat()}/${it.value[1] / total.toFloat()}" })
    }
}

/** What the dolls make of each line of a file, for trying out phrases. Below 0.72 they ask back instead of doing it. */
fun ask(file: File) {
    val book = dolls.brain.Book(
        listOf("YouTube", "YouTube Music", "WhatsApp", "Chrome", "Gmail", "Google Maps", "Camera", "Instagram", "Facebook", "Spotify", "Settings", "Calculator", "Clock", "Calendar", "Photos", "Files", "Play Store", "Netflix", "Telegram", "Snapchat", "TikTok", "X", "Messenger", "PUBG MOBILE", "Free Fire", "Phone", "Contacts", "Messages").map { dolls.brain.App(it, it) },
        listOf("Mom", "Dad", "Sam Carter", "Sara Khan", "Ali Raza", "Ahmed", "Uncle Bilal", "Dr. Smith").map { dolls.brain.Person(it, "+1555010" + it.length) }, Cast.all.associate { it.id to listOf(it.name) })
    for (l in file.readLines().filter { it.isNotBlank() }) { val p = dolls.brain.Brain(book).understand(listOf(l), java.time.LocalDateTime.of(2026, 3, 11, 15, 20)); println((if (p == null) "----" else "%.2f".format(p.score) + if (p.score < 0.72f) "?" else " ") + "  $l   →   " + (p?.steps?.joinToString(" + ") ?: "nothing")) }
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
    val cols = (Cast.all.size + 1) / 2
    val img = BufferedImage(CW * k * cols, CH * k * 4, BufferedImage.TYPE_INT_ARGB)
    val g = img.createGraphics()
    val c = Canvas(CW, CH, CW / 2, CH - 8)
    Cast.all.forEachIndexed { i, m ->
        val col = i % cols; val row = i / cols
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

/** Film strip: one row per clip, ten evenly spaced moments. [who] is a doll, "mix", or "each" for one row per doll. */
fun clips(path: String, who: String, names: List<String>) {
    val k = 2
    val cols = 12
    val list = if (names.isEmpty()) dolls.motion.Clip.entries else if (who == "each") Cast.all.map { dolls.motion.Clip.valueOf(names[0]) } else names.map { dolls.motion.Clip.valueOf(it) }
    val w = 104; val h = 112
    val perRow = if (list.size > 12) 2 else 1
    val rows = (list.size + perRow - 1) / perRow
    val img = BufferedImage(w * k * cols * perRow, h * k * rows, BufferedImage.TYPE_INT_ARGB)
    val g = img.createGraphics()
    list.forEachIndexed { i, clip ->
        val m = if (who == "mix" || who == "each") Cast.all[i % Cast.all.size] else Cast.byId(who)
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
                // A pretend voice, so that listening looks alive.
                if (clip == dolls.motion.Clip.LISTEN) pup.level = if (t > total * 0.4f) 0.5f + 0.5f * kotlin.math.sin(t * 9f) else 0f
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
    val img = BufferedImage(w * k * looks.size * 2, h * k * ((Cast.all.size + 1) / 2), BufferedImage.TYPE_INT_ARGB)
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

/** The landscape at each place and at several hours. */
fun scene(path: String) {
    val w = 216; val h = 480; val m = dolls.scene.Meadow(w, h); val hours = floatArrayOf(10f, 6.2f, 18.4f, 22f)
    val img = BufferedImage((w + 6) * 8, (h + 6) * 2, BufferedImage.TYPE_INT_ARGB); val g = img.createGraphics()
    var t0 = System.nanoTime(); repeat(100) { m.draw(dolls.scene.Light.at(12f + it * 0.001f), it * 0.1f) }; println("frame ${(System.nanoTime() - t0) / 1e8} ms")
    for (k in 0 until 16) {
        val row = k / 8; val col = k % 8
        if (row == 0) { m.camera = (col % 4).toFloat(); m.draw(dolls.scene.Light.at(if (col < 4) 10f else 22f), 40f) } else { m.camera = if (col < 4) 0f else 1.5f; m.draw(dolls.scene.Light.at(hours[col % 4]), 60f) }
        val b = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB); b.setRGB(0, 0, w, h, m.argb, 0, w); g.drawImage(b, col * (w + 6), row * (h + 6), null)
    }
    save(img, path)
    // A closer look at each place.
    val big = BufferedImage(w * 4 * 2, 250 * 2, BufferedImage.TYPE_INT_ARGB); val gg = big.createGraphics()
    for (k in 0 until 4) { m.camera = k.toFloat(); m.draw(dolls.scene.Light.at(if (k == 3) 19.7f else 11f), 60f); val b = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB); b.setRGB(0, 0, w, h, m.argb, 0, w); gg.drawImage(b, k * w * 2, 0, k * w * 2 + w * 2, 500, 0, 150, w, 400, null) }
    save(big, path.replace(".png", "-near.png"))
}
