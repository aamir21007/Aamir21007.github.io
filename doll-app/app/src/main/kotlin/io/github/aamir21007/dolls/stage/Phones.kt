package io.github.aamir21007.dolls.stage

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Build
import android.os.Handler
import android.util.Log
import io.github.aamir21007.dolls.sys

/** Earphones: whether somebody has them in, and the microphone of those without a cable. */
class Phones(private val context: Context, private val changed: () -> Unit) {
    private val audio = context.sys<AudioManager>()
    /** Something is in or over the ears. */
    var on = false; private set
    /** It has no cable, so its microphone has to be asked for. */
    private var blue = false
    private val watch = object : AudioDeviceCallback() { override fun onAudioDevicesAdded(d: Array<out AudioDeviceInfo>?) = look(); override fun onAudioDevicesRemoved(d: Array<out AudioDeviceInfo>?) = look() }

    /** Some app is playing music or a film. */
    private var music = false
    private val players = object : AudioManager.AudioPlaybackCallback() { override fun onPlaybackConfigChanged(all: MutableList<AudioPlaybackConfiguration>?) { val now = all.orEmpty().any { it.audioAttributes.usage == AudioAttributes.USAGE_MEDIA || it.audioAttributes.usage == AudioAttributes.USAGE_UNKNOWN }; if (now != music) { music = now; settle() } } }

    fun open() { val h = Handler(context.mainLooper); audio.registerAudioDeviceCallback(watch, h); audio.registerAudioPlaybackCallback(players, h); players.onPlaybackConfigChanged(audio.activePlaybackConfigurations); look() }
    fun close() { audio.unregisterAudioDeviceCallback(watch); audio.unregisterAudioPlaybackCallback(players); hold(false) }

    fun look() {
        val all = runCatching { audio.getDevices(AudioManager.GET_DEVICES_ALL).map { it.type } }.getOrDefault(emptyList())
        blue = AudioDeviceInfo.TYPE_BLUETOOTH_SCO in all || Build.VERSION.SDK_INT >= 31 && AudioDeviceInfo.TYPE_BLE_HEADSET in all
        val now = pretend || blue || all.any { it == AudioDeviceInfo.TYPE_WIRED_HEADSET || it == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || it == AudioDeviceInfo.TYPE_USB_HEADSET || it == AudioDeviceInfo.TYPE_HEARING_AID }
        if (!blue) held = false; settle(); if (now != on) { on = now; changed() }
    }

    /**
     * Listens through the earphones instead of through the phone, or stops doing so. Cables need no asking. Bluetooth
     * earphones go into call mode for it, which is no way to hear music, so they are left alone while something plays.
     */
    fun hold(want: Boolean) { wanted = want; settle() }
    private var wanted = false
    private fun settle() {
        val want = wanted && blue && !music; if (want == held) return
        runCatching {
            if (Build.VERSION.SDK_INT >= 31) {
                if (!want) audio.clearCommunicationDevice()
                held = want && audio.availableCommunicationDevices.let { l -> l.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLE_HEADSET } ?: l.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO } }?.let { audio.setCommunicationDevice(it) } == true
            } else @Suppress("DEPRECATION") {
                if (want && !audio.isBluetoothScoAvailableOffCall) return
                if (want) audio.startBluetoothSco() else audio.stopBluetoothSco(); audio.isBluetoothScoOn = want; held = want
            }
        }.onFailure { Log.w("dolls", "earphones", it); held = false }
    }

    companion object {
        /** For trying it out on a phone without any. */
        var pretend = false
        /** The earphones are in call mode for us, so whatever is meant for them has to be sent as if it were a call. */
        @Volatile var held = false; private set
        /** What kind of sound this is, for Android to send it the right way. */
        fun usage(otherwise: Int) = if (held) AudioAttributes.USAGE_VOICE_COMMUNICATION else otherwise
    }
}
