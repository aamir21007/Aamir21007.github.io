package io.github.aamir21007.dolls.stage

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.ParcelFileDescriptor
import android.os.Process
import android.os.SystemClock
import android.system.Os
import android.util.Log
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.KeywordSpotter
import com.k2fsa.sherpa.onnx.KeywordSpotterConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineStream
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import io.github.aamir21007.dolls.sys
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.log10
import kotlin.math.sqrt

/**
 * The dolls' own ears. They wait for "hey" and a name, all by themselves on this phone: nothing is stored, and nothing
 * leaves it. The last half minute is kept in memory and overwritten all the time, so that whoever writes down what is
 * said ([Scribe], or the phone's speech service) gets it from its very first word.
 */
class Mic(private val context: Context, /** Somebody has called [id]: the sentence began about there, and here it was noticed. */ private val called: (id: String, since: Long, at: Long) -> Unit) {
    private val main = Handler(context.mainLooper)
    private val audio = context.sys<AudioManager>()

    /** The last half minute. Samples are numbered from the first one on, so a moment has a number. */
    private val ring = ShortArray(RATE * 30); private var total = 0L; private var stamp = 0L
    private val lock = Object()
    /** The number of the next sample. */
    val now: Long get() = synchronized(lock) { total }
    /** The oldest one that is still there. */
    val oldest: Long get() = synchronized(lock) { (total - ring.size + BLOCK).coerceAtLeast(0) }
    /** When sample [n] was heard, on the clock that counts since the phone was started. */
    fun time(n: Long): Long = synchronized(lock) { stamp - (total - n) * 1000 / RATE }
    /** The number of the sample that belongs to the moment [time]. That may still be to come. */
    fun at(time: Long): Long = now + (time - SystemClock.elapsedRealtime()) * RATE / 1000
    /** Waits until all samples before [to] are there, but not longer than [ms]. */
    fun wait(to: Long, ms: Long): Boolean = synchronized(lock) { if (total < to && !over) lock.wait(ms); total >= to }
    /** Copies samples from [at] on. False if some of them are not there yet, or not any more. */
    fun copy(at: Long, into: FloatArray): Boolean = synchronized(lock) {
        if (at + into.size > total || at < total - ring.size || at < 0) return false
        for (i in into.indices) into[i] = ring[((at + i) % ring.size).toInt()] / 32768f; true
    }
    /** The microphone is in our hands right now. */
    @Volatile var open = false; private set
    /** How loud it is, from 0 to 1. */
    @Volatile var level = 0f; private set

    @Volatile private var calls: List<String> = emptyList()
    @Volatile private var lent = false
    @Volatile private var over = false
    @Volatile private var waiting: (() -> Unit)? = null
    private var thread: Thread? = null
    private fun nudge() = synchronized(lock) { lock.notifyAll() }

    /** Waits for these names from now on, see [dolls.voice.Sounds.calls]. Without any, the microphone stays off. */
    fun listen(to: List<String>) {
        if (to == calls && (thread != null || to.isEmpty())) return
        calls = to; if (thread == null) thread = Thread(::work, "ears").apply { isDaemon = true; start() }; nudge()
    }

    /** Lets somebody else have the microphone: [then] is called as soon as it is free. */
    fun lend(then: () -> Unit) { main.removeCallbacks(returned); lent = true; if (!open) main.post(then) else { waiting = then; nudge() } }
    /** It is ours again. The other one gets a moment to put it down. */
    fun back() { waiting = null; if (lent) { main.removeCallbacks(returned); main.postDelayed(returned, 350) } }

    /** Somebody wants to hear everything, not only names. */
    @Volatile private var held = false; @Volatile private var holder: ((Long?) -> Unit)? = null
    /**
     * Keeps the microphone open until [release], names or no names. [then] gets the number of the first sample worth
     * reading, or null if the microphone cannot be had. If it was open all along, that is a moment ago: people begin to
     * speak while their finger is still on its way.
     */
    fun hold(then: (Long?) -> Unit) {
        main.removeCallbacks(returned); lent = false; held = true
        if (open) { val at = (now - RATE * 3 / 10).coerceAtLeast(oldest); main.post { then(at) }; return }
        holder = then; if (thread == null) thread = Thread(::work, "ears").apply { isDaemon = true; start() }; nudge()
    }
    fun release() { held = false; holder = null; nudge() }
    private fun give(at: Long?) { val h = holder ?: return; holder = null; main.post { h(at) } }
    private val returned = Runnable { lent = false; nudge() }

    fun close() { over = true; waiting = null; main.removeCallbacks(returned); nudge() }

    // ---- Recording -----------------------------------------------------------------------------------

    /** Sound that is not from the microphone, for trying things out. */
    private val pretend = ConcurrentLinkedQueue<ShortArray>()
    fun play(sound: ShortArray) { for (i in sound.indices step BLOCK) pretend += sound.copyOfRange(i, minOf(i + BLOCK, sound.size)); nudge() }

    private fun work() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_DISPLAY)
        val block = ShortArray(BLOCK); var r: AudioRecord? = null; var bad = 0; var n = 0; var talking = false
        while (!over) {
            val made = pretend.poll(); if (made != null) { take(made, made.size); continue }
            // On the phone with somebody: none of our business, and the line needs the microphone.
            if (n++ % 20 == 0 || talking) talking = audio.mode.let { it == AudioManager.MODE_IN_CALL || it == AudioManager.MODE_IN_COMMUNICATION }
            if (calls.isEmpty() && !held || lent || talking) {
                r?.let(::drop); r = null; open = false; level = 0f; waiting?.let { waiting = null; main.post(it) }; if (talking) give(null)
                synchronized(lock) { if (!over && pretend.isEmpty()) lock.wait(if (talking) 1500 else 20_000) }; continue
            }
            val m = r ?: start()
            if (m == null) { if (bad > 0) give(null); synchronized(lock) { if (!over) lock.wait(if (holder != null) 250 else minOf(30_000L, 1000L shl minOf(bad, 5))) }; bad++; continue }
            r = m; bad = 0; if (!open) { open = true; give(now) } else if (holder != null) give(now)
            val got = runCatching { m.read(block, 0, BLOCK) }.getOrDefault(-1)
            if (got <= 0) { drop(m); r = null; open = false; synchronized(lock) { lock.wait(500) }; continue }
            take(block, got)
        }
        r?.let(::drop); open = false; stream?.release(); stream = null; ears?.release(); ears = null
    }

    @SuppressLint("MissingPermission")
    private fun start(): AudioRecord? {
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return null
        val size = maxOf(AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT), RATE * 4)
        val r = runCatching { AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, size) }.getOrNull() ?: return null
        if (r.state == AudioRecord.STATE_INITIALIZED) runCatching { r.startRecording() }
        return if (r.recordingState == AudioRecord.RECORDSTATE_RECORDING) r else { r.release(); null }
    }
    private fun drop(r: AudioRecord) { runCatching { r.stop() }; r.release() }

    // ---- Noticing a name -----------------------------------------------------------------------------

    /** How quiet it gets in here, when there was last something to hear, and how much quiet voices are lifted. */
    private var hush = 1f; private var still = 99; private var peak = 0f; private var gain = 1f; private var near = false
    private val before = ArrayDeque<ShortArray>()

    private fun take(b: ShortArray, n: Int) {
        synchronized(lock) { for (i in 0 until n) ring[((total + i) % ring.size).toInt()] = b[i]; total += n; stamp = SystemClock.elapsedRealtime(); lock.notifyAll() }
        val loud = strength(b, n); level = ((20 * log10(loud + 1e-6f) + 58f) / 40f).coerceIn(0f, 1f)
        if (calls.isEmpty()) return
        hush = if (loud < hush) loud else hush + (loud - hush) * 0.005f
        before.addLast(b.copyOf(n)); while (before.size > 12) before.removeFirst()
        // As long as nothing can be heard there is nothing to think about: an empty room costs next to no battery.
        still = if (loud > hush * 1.5f + 0.0002f) 0 else still + 1
        if (still > 24) { if (near) { near = false; peak = 0f; again() }; return }
        if (!ready()) return
        if (near) think(before.last()) else { near = true; before.forEach(::think) }
    }
    private fun strength(b: ShortArray, n: Int): Float { var s = 0.0; for (i in 0 until n) { val v = b[i] / 32768.0; s += v * v }; return sqrt(s / n.coerceAtLeast(1)).toFloat() }

    private var ears: KeywordSpotter? = null; private var stream: OnlineStream? = null; private var knows: List<String>? = null; private var lines = ""
    private val canary = Canary("ears"); private var broken = !canary.fit; private var tried = false
    private fun ready(): Boolean {
        if (broken) return false; val want = calls; if (knows === want) return stream != null
        try {
            // The library ends the whole app if one of its files is missing, so that is looked at first.
            for (f in listOf("encoder.onnx", "decoder.onnx", "joiner.onnx", "tokens.txt", "none.txt")) context.assets.open("$HOME/$f").close()
            val k = ears ?: canary.careful { KeywordSpotter(context.assets, KeywordSpotterConfig(FeatureConfig(RATE, 80), OnlineModelConfig(transducer = OnlineTransducerModelConfig("$HOME/encoder.onnx", "$HOME/decoder.onnx", "$HOME/joiner.onnx"), tokens = "$HOME/tokens.txt", numThreads = 1, modelType = "zipformer2"), keywordsFile = "$HOME/none.txt", numTrailingBlanks = 1)) }.also { ears = it }
            val sounds = context.assets.open("$HOME/tokens.txt").bufferedReader().useLines { l -> l.map { it.substringBefore(' ') }.toHashSet() }
            lines = want.filter { l -> l.substringBefore(" :").split(' ').all { it in sounds } }.joinToString("/")
            knows = want; stream?.release(); stream = null; if (lines.isNotEmpty()) stream = k.createStream(lines)
        } catch (t: Throwable) { Log.w("dolls", "no ears", t); broken = true }
        return stream != null
    }
    /** After a pause everything that was heard before it is forgotten. */
    private fun again() { val k = ears ?: return; stream?.release(); stream = null; if (lines.isNotEmpty()) stream = runCatching { k.createStream(lines) }.getOrNull() }

    private fun think(b: ShortArray) {
        val k = ears ?: return; val s = stream ?: return
        // Somebody at the other end of the room is only a whisper by the time it gets here.
        peak = maxOf(strength(b, b.size), peak * 0.9925f); val want = (0.2f / maxOf(peak, 1e-5f)).coerceIn(0.5f, 60f); gain = if (want < gain) want else gain + (want - gain) * 0.3f
        s.acceptWaveform(FloatArray(b.size) { (b[it] / 32768f * gain).coerceIn(-1f, 1f) }, RATE)
        while (k.isReady(s)) {
            if (tried) k.decode(s) else { canary.careful { k.decode(s) }; tried = true }; val id = k.getResult(s).keyword; if (id.isEmpty()) continue
            k.reset(s); val since = (now - RATE * 19 / 10).coerceAtLeast(0); Log.i("dolls", "called: $id"); val at = now; main.post { if (!over) called(id, since, at) }
        }
    }

    // ---- Passing it on -------------------------------------------------------------------------------

    /** A stream of everything from sample [at] on, as it comes, for the phone's speech service. With [to] it ends there. */
    inner class Pour(at: Long, to: Long = Long.MAX_VALUE) {
        private val ends = ParcelFileDescriptor.createPipe()
        /** The end to drink from. */
        val source: ParcelFileDescriptor get() = ends[0]
        private val out = ParcelFileDescriptor.AutoCloseOutputStream(ends[1])
        /** A small pipe tells sooner whether anybody drinks from it at all. */
        private val room = if (Build.VERSION.SDK_INT >= 30) runCatching { Os.fcntlInt(ends[1].fileDescriptor, 1031, 8192) }.getOrDefault(65_536).coerceAtLeast(4096) else 65_536
        @Volatile private var sent = 0L; @Volatile private var last = to
        /** The number of the next sample to go out. */
        @Volatile var at = at; private set
        /** The other side has started to take it. */
        val flows get() = sent > room + 3200

        init { Thread(::run, "pour").apply { isDaemon = true; start() } }
        private fun run() {
            val b = ByteArray(BLOCK * 2)
            runCatching {
                while (true) {
                    var n = 0
                    synchronized(lock) {
                        while (at >= total && last == Long.MAX_VALUE && !over) lock.wait(500)
                        val end = minOf(total, last); if (over || at >= end) return@runCatching
                        at = maxOf(at, total - ring.size + BLOCK); n = minOf(BLOCK.toLong(), end - at).toInt().coerceAtLeast(0)
                        for (i in 0 until n) { val v = ring[((at + i) % ring.size).toInt()].toInt(); b[2 * i] = v.toByte(); b[2 * i + 1] = (v shr 8).toByte() }
                    }
                    out.write(b, 0, n * 2); at += n; sent += n * 2
                }
            }
            runCatching { out.close() }
        }
        /** That was all: what is still on its way goes out, then the stream ends. */
        fun end() { synchronized(lock) { if (last == Long.MAX_VALUE) last = total; lock.notifyAll() } }
        fun close() { end(); runCatching { out.close() }; runCatching { ends[0].close() } }
    }

    companion object {
        const val RATE = 16000
        /** A twentieth of a second. */
        private const val BLOCK = 800
        private const val HOME = "speech/ears"
    }
}
