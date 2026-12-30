package io.github.aamir21007.dolls.stage

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import dolls.mind.Sound
import dolls.motion.Soul
import dolls.voice.Mumble
import dolls.voice.Wave
import io.github.aamir21007.dolls.core.Store
import io.github.aamir21007.dolls.sys

/** Something that is being said: how far the mouth is open right now, and whether that was all. */
interface Mouth { val over: Boolean; val mouth: Float }

/** Plays mumbles and moves the mouths along with them. */
class Voice(context: Context, private val store: Store) {
    private val audio = context.sys<AudioManager>()
    private val thread = HandlerThread("voice").apply { start() }
    private val work = Handler(thread.looper)
    private val main = Handler(context.mainLooper)
    private val ready = HashMap<String, Playing>()
    /** What could be heard in the room lately, by the clock that counts since the phone was started. */
    private class Span(val from: Long, var to: Long, val mumble: Boolean)
    private val spans = ArrayDeque<Span>()
    /** Whether there was a [mumble] or else a signal tone at the moment [at]. */
    fun heard(at: Long, mumble: Boolean) = synchronized(spans) { spans.any { it.mumble == mumble && at in it.from..it.to } }
    /** Until when the last mumble can be heard. */
    val until get() = synchronized(spans) { spans.filter { it.mumble }.maxOfOrNull { it.to } ?: 0L }

    /** One mumble in progress; [mouth] gives the opening for right now. */
    class Playing internal constructor(private val wave: Wave, private val track: AudioTrack?) : Mouth {
        private val began = System.nanoTime()
        private val now get() = (System.nanoTime() - began) / 1e9f - 0.03f
        override val over get() = now > wave.seconds
        override val mouth: Float get() = wave.mouth.getOrElse((now * 60).toInt()) { 0f }
        internal fun stop() { runCatching { track?.pause(); track?.release() } }
    }

    /** Whether anything should be audible at the moment. */
    fun audible(alarm: Boolean = false): Boolean = alarm || !store.silent && store.volume > 0.01f && !(store.polite && audio.ringerMode != AudioManager.RINGER_MODE_NORMAL)

    /** Why a mumble cannot be heard, although the dolls are not in Silent Mode. */
    fun muffled(): String? = when {
        store.silent -> null
        store.polite && audio.ringerMode != AudioManager.RINGER_MODE_NORMAL -> "I'm *whispering,*| your phone is on silent!"
        audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0 -> "Psst!| Your phone's *volume* is all the way down."
        else -> null
    }

    /** Makes the sound off the main thread and hands back the moving mouth once it plays. */
    fun play(who: String, sound: Sound, soul: Soul, words: Int = 6, question: Boolean = false, shift: Float = 0f, alarm: Boolean = false, moving: (Playing) -> Unit = {}) {
        if (!audible(alarm)) return
        val loud = store.volume * (if (audio.isMusicActive) 0.6f else 1f)
        work.post {
            val wave = Mumble.make(sound, soul, words = words, question = question, shift = shift)
            val track = runCatching { track(wave, if (alarm) maxOf(loud, 0.6f) else loud, alarm) }.getOrNull()
            val p = Playing(wave, track); if (track != null) { val t = SystemClock.elapsedRealtime(); synchronized(spans) { spans.addLast(Span(t - EARLY, t + (wave.seconds * 1000).toLong() + ROOM, sound.moves)); while (spans.size > 24) spans.removeFirst() } }
            main.post { ready.put(who, p)?.stop(); moving(p) }
            work.postDelayed({ main.post { if (ready[who] === p) { ready.remove(who); p.stop() } } }, (wave.seconds * 1000).toLong() + 250)
        }
    }

    private fun track(w: Wave, volume: Float, alarm: Boolean): AudioTrack {
        val t = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(if (alarm) AudioAttributes.USAGE_ALARM else Phones.usage(AudioAttributes.USAGE_GAME)).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(Wave.RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(w.pcm.size * 2).build()
        t.write(w.pcm, 0, w.pcm.size); t.setVolume(volume.coerceIn(0f, 1f)); t.play(); return t
    }

    fun hush() { ready.values.forEach { it.stop() }; ready.clear(); val t = SystemClock.elapsedRealtime() + ROOM; synchronized(spans) { spans.forEach { it.to = minOf(it.to, t) } } }
    fun close() { hush(); thread.quitSafely() }

    companion object {
        /** So long a sound is still in the loudspeaker and in the room after it has been played. */
        const val ROOM = 300L
        /** So much too early our scribe may date the first word it hears. */
        private const val EARLY = 400L
    }
}
