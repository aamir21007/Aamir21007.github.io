package io.github.aamir21007.dolls.stage

import android.content.Context
import android.os.Handler
import android.os.Process
import android.os.SystemClock
import android.util.Log
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig
import dolls.voice.Breaths
import dolls.voice.Script
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Writes down what is said, all by itself and on this phone alone. It begins with the very first word, because the
 * sound of the last half minute is still there; it can tell a voice from a fan; and it knows within a moment that
 * somebody has stopped speaking. It understands English.
 */
class Scribe(private val context: Context, private val mic: Mic) {
    /** Told on the main thread. Moments are those of [SystemClock.elapsedRealtime]. */
    interface Reader {
        /** A voice was there until then. */
        fun voice(until: Long)
        /** What sounded like a voice after that moment was none: a fan, a machine, a film in the next room. */
        fun quiet(since: Long)
        /** What is being said right now, as far as it goes. It begins at [from] in the sound. */
        fun draft(line: Script.Line, from: Long)
        /** What was said from one pause to the next, for good. Null: that sound is gone, and nobody will ever know. [from] and [to] say where it is in the sound. */
        fun line(line: Script.Line?, from: Long, to: Long)
    }

    private val main = Handler(context.mainLooper)
    private val canary = Canary("scribe"); @Volatile private var broken = !canary.fit
    // The library ends the whole app if one of its files is missing, so that is looked at first.
    private val here by lazy { PARTS.all { f -> runCatching { context.assets.open("$HOME/$f").close() }.isSuccess } }
    /** Whether it can do its work on this phone. */
    val fit get() = !broken && here
    /** Words that are likely right now, see [Script.hints]. */
    @Volatile var hints = ""

    /** A stretch of sound that waits to be written down. [unsure]: it was taken for a noise until its end. */
    private class Piece(val from: Long, val to: Long, val unsure: Boolean)
    private class Round(val from: Long, val reader: Reader, /** How many times as long as it takes to write a long draft it rests before the next one. */ val rest: Int) {
        val ready = ConcurrentLinkedQueue<Piece>(); val breaths = Breaths(from)
        @Volatile var speaking = false; @Volatile var start = 0L; @Volatile var at = from; @Volatile var last = -1L
        /** There were no words any more in what sounds like a voice. Until there are some again, it does not count. */
        @Volatile var doubt = false
        /** So many times in a row there was no word at all. */
        @Volatile var barren = 0
        fun see() { speaking = breaths.speaking; start = breaths.start; last = breaths.last; at = breaths.at }
        /** The words have come to an end, the sound has not. False: a pause was quicker. */
        fun cut(from: Long, to: Long): Boolean = synchronized(breaths) { breaths.cut(from, to).also { if (it) { doubt = true; see() } } }
        /** Pieces that are being written down, or whose words are still on their way to the reader. */
        val under = AtomicInteger()
    }
    @Volatile private var round: Round? = null; @Volatile private var over = false; @Volatile private var wanted = false
    private val lock = Object(); private var busy = false
    private fun nudge() = synchronized(lock) { lock.notifyAll() }
    /** Something here goes on and on without being a voice. That is remembered for a minute, also while the doll itself speaks. */
    private val noisy get() = SystemClock.elapsedRealtime() < drone
    @Volatile private var drone = 0L

    /** Writes down everything from sample [from] on, until [stop]. [always]: this goes on for hours, so nothing is wasted on a talk that never ends. */
    fun start(from: Long, reader: Reader, always: Boolean = false) { round = Round(from, reader, if (always) 4 else 1); work() }
    fun stop() { round = null }
    /** Gets everything ready, so that the first words come quickly. */
    fun warm() { wanted = true; work() }
    fun close() { over = true; round = null; nudge() }
    private fun work() { if (!busy) { busy = true; Thread(::listen, "breaths").apply { isDaemon = true; start() }; Thread(::write, "scribe").apply { isDaemon = true; start() } }; nudge() }

    /** Nobody is speaking any more, and all of it has been written down. */
    val settled: Boolean get() { val r = round ?: return true; return (!r.speaking || r.doubt) && r.ready.isEmpty() && r.under.get() == 0 && mic.now - r.at < Mic.RATE / 3 }

    // ---- Is that a voice? ----------------------------------------------------------------------------

    private fun listen() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_DISPLAY)
        val b = FloatArray(Breaths.STEP); var ears: Vad? = null; var r: Round? = null; var peak = 0f; var told = 0L; var still = 0
        try {
            while (!over) {
                val now = round
                if (now == null) { r = null; synchronized(lock) { if (round == null && !over) lock.wait(30_000) }; continue }
                val w = now.breaths; if (now !== r) { r = now; synchronized(w) { w.skip(maxOf(now.from, mic.oldest)) }; peak = 0f; told = 0; still = 0; ears?.reset() }
                val v = ears ?: canary.careful { Vad(context.assets, VadModelConfig(SileroVadModelConfig("$HOME/voice.onnx", 0.5f, 0.25f, 0.25f, Breaths.STEP, 20f), sampleRate = Mic.RATE, numThreads = 1)) }.also { ears = it }
                if (!mic.wait(w.at + b.size, 250)) continue
                // Fell behind by half a minute? Then the rest of it is history.
                if (!mic.copy(w.at, b)) { synchronized(w) { w.skip(maxOf(w.at + b.size, mic.oldest)) }; continue }
                // Somebody at the other end of the room is only a whisper by the time it gets here.
                var s = 0f; for (x in b) s += x * x; val loud = sqrt(s / b.size); peak = maxOf(loud, peak * 0.997f); val g = (0.12f / maxOf(peak, 1e-5f)).coerceIn(0.8f, 24f)
                // An empty room costs next to no battery.
                still = if (loud > 0.0006f) 0 else still + 1
                val p = if (still > 30 && !w.speaking) 0f else { for (i in b.indices) b[i] = (b[i] * g).coerceIn(-1f, 1f); v.compute(b) }
                val was = now.speaking; val done = synchronized(w) { w.step(p).also { if (it != null) now.ready += Piece(it.from, it.to, now.doubt); now.see() } }
                // After a real pause a new sound is believed, unless it was nothing at all several times in a row.
                if (!was && now.speaking) now.doubt = now.barren > 1
                if (done != null || now.speaking && now.under.get() == 0) nudge()
                if (now.doubt) told = w.last else if (w.last > 0 && (w.last - told > Mic.RATE / 12 || done != null)) { told = w.last; val u = mic.time(w.last); main.post { if (round === now) now.reader.voice(u) } }
            }
        } catch (t: Throwable) { Log.w("dolls", "no ear for voices", t); broken = true }
        runCatching { ears?.release() }
    }

    // ---- Writing it down -----------------------------------------------------------------------------

    private var own: OfflineRecognizer? = null; private var tried = false
    private fun writer(): OfflineRecognizer = own ?: run {
        val t = SystemClock.elapsedRealtime(); val n = if (Runtime.getRuntime().availableProcessors() >= 6) 2 else 1
        canary.careful { OfflineRecognizer(context.assets, OfflineRecognizerConfig(featConfig = FeatureConfig(Mic.RATE, 80), modelConfig = OfflineModelConfig(transducer = OfflineTransducerModelConfig("$HOME/encoder.onnx", "$HOME/decoder.onnx", "$HOME/joiner.onnx"), tokens = "$HOME/tokens.txt", numThreads = n, modelType = "transducer", modelingUnit = "bpe", bpeVocab = "$HOME/bpe.vocab"), decodingMethod = "modified_beam_search", maxActivePaths = PATHS, hotwordsScore = PUSH)) }
            .also { own = it; Log.i("dolls", "scribe: ready after ${SystemClock.elapsedRealtime() - t} ms") }
    }

    private fun write() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_DISPLAY); var used = SystemClock.elapsedRealtime(); var drafted = 0L; var pace = 0L
        try {
            while (!over) {
                val r = round
                if (wanted) { wanted = false; writer(); used = SystemClock.elapsedRealtime(); continue }
                if (r == null) {
                    // It takes up a good deal of memory. When nobody has said anything for a while, it goes.
                    if (own != null && SystemClock.elapsedRealtime() - used > REST) { own?.release(); own = null }
                    synchronized(lock) { if (round == null && !over && !wanted) lock.wait(if (own != null) 30_000 else 600_000) }; continue
                }
                val piece = r.ready.peek()
                if (piece != null) {
                    r.under.incrementAndGet(); r.ready.poll(); val line = read(piece.from, piece.to); used = SystemClock.elapsedRealtime()
                    if (hand(r, line, piece.from, piece.to, piece.unsure)) r.doubt = false; continue
                }
                // The words so far, again and again. Not in a pause: then the real thing is about to come.
                val from = r.start; val to = r.at
                if (r.speaking && to - from > Mic.RATE / 2 && to - maxOf(from, drafted) > maxOf(Mic.RATE * 3 / 10L * (1 + r.barren), pace) && to - r.last < Breaths.STEP * 4) {
                    val t = SystemClock.elapsedRealtime(); val line = read(from, to); drafted = to; used = SystemClock.elapsedRealtime(); pace = (used - t) * Mic.RATE / 1000 * 5 / 4 * (if (to - from > Mic.RATE * 7L) r.rest else 1)
                    if (line == null) continue
                    val some = says(line); val word = if (some) place(line, from) else -1; val unsure = r.doubt; val end = if (some && word < 0) -1 else Breaths.end(from, to, word, noisy)
                    if (end >= 0 && r.cut(from, end)) { drone = SystemClock.elapsedRealtime() + 60_000; Log.d("dolls", "scribe: ${if (some) "the words have ended, the sound has not" else "a noise"}"); r.under.incrementAndGet(); hand(r, line, from, end, unsure, true); continue }
                    if (!some) continue
                    r.barren = 0; if (unsure) { r.doubt = false; main.post { if (round === r) began(r, line, from) } }
                    main.post { if (round === r && r.start == from && r.ready.isEmpty() && r.speaking) r.reader.draft(line, from) }; continue
                }
                if (drafted > to) drafted = 0
                synchronized(lock) { if (r.ready.isEmpty() && !over && round === r) lock.wait(if (r.speaking) 50 else 1000) }
            }
        } catch (t: Throwable) { Log.w("dolls", "no scribe", t); broken = true }
        runCatching { own?.release() }; own = null
    }

    /** Where the last word of a [line] that begins at [from] was heard; -1 if nobody knows. */
    private fun place(line: Script.Line, from: Long) = if (line.last < 0f) -1L else from + (line.last * Mic.RATE).toLong()
    /** Whether somebody has said something there. In a noisy place a little word alone is no proof of it. */
    private fun says(line: Script.Line) = line.text.isNotEmpty() && !(noisy && Script.slip(line.text))
    /** There are words again in what was taken for a noise. */
    private fun began(r: Round, line: Script.Line, from: Long) { val word = place(line, from); if (word >= 0) { r.reader.voice(mic.time(from + (line.first * Mic.RATE).toLong())); r.reader.voice(mic.time(word + Breaths.AFTER)) } }
    /**
     * A stretch is over. If there was no voice in it, or none after its last word, that is said as well. [unsure]: it was
     * taken for a noise so far. [on]: the sound goes on. It counts as under way until it has arrived. Gives back whether there were words in it.
     */
    private fun hand(r: Round, line: Script.Line?, from: Long, to: Long, unsure: Boolean, on: Boolean = false): Boolean {
        val some = line != null && says(line); val word = if (some) place(line!!, from) else -1L; r.barren = if (some || line == null) 0 else minOf(r.barren + 1, 4)
        val since = if (line == null) -1L else if (!some) mic.time(from) else if (word >= 0 && (on || Breaths.idle(to, word, noisy))) mic.time(word + Breaths.AFTER) else -1L
        main.post { if (round === r) { if (some && unsure) began(r, line!!, from); if (since >= 0) r.reader.quiet(since); r.reader.line(if (some || line == null) line else Script.Line(""), from, to) }; r.under.decrementAndGet() }
        return some
    }

    private fun read(from: Long, to: Long): Script.Line? {
        val a = FloatArray((to - from).toInt().coerceAtLeast(0)); if (a.size < Mic.RATE / 5) return Script.Line(""); if (!mic.copy(from, a)) return null
        // Quiet voices are lifted, loud ones left alone. A click does not count as loud.
        val top = FloatArray(a.size / 160 + 1); for (i in a.indices) top[i / 160] = maxOf(top[i / 160], abs(a[i])); top.sort(); val g = (0.5f / maxOf(top[top.size * 97 / 100], 1e-4f)).coerceIn(1f, 50f); if (g > 1.05f) for (i in a.indices) a[i] = (a[i] * g).coerceIn(-1f, 1f)
        val w = writer(); val t = SystemClock.elapsedRealtime(); val s = hints.let { if (it.isEmpty()) w.createStream() else w.createStream(it) }
        try {
            s.acceptWaveform(a, Mic.RATE); if (tried) w.decode(s) else { canary.careful { w.decode(s) }; tried = true }
            val x = w.getResult(s); return (if (x.tokens.isEmpty()) Script.Line(Script.tidy(x.text)) else Script.line(x.tokens, x.timestamps)).also { Log.d("dolls", "scribe: ${a.size * 10 / Mic.RATE / 10f} s of sound in ${SystemClock.elapsedRealtime() - t} ms") }
        } finally { s.release() }
    }

    private companion object {
        const val HOME = "speech/scribe"; const val REST = 300_000L
        /** How many ways of hearing a sentence are followed at once, and how much the hints weigh. */
        const val PATHS = 5; const val PUSH = 2f
        val PARTS = listOf("encoder.onnx", "decoder.onnx", "joiner.onnx", "tokens.txt", "bpe.vocab", "voice.onnx")
    }
}
