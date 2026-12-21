package com.silentchaos.holdon.audio

import android.content.Context
import android.media.AudioManager

/**
 * The alarm stream's volume, as a percentage.
 *
 * One place for this, because two screens need it: the home screen warns when
 * it is too low, and Settings is where it is actually changed. HoldOn's alarm
 * plays on [AudioManager.STREAM_ALARM] on purpose — silent mode and Do Not
 * Disturb do not quiet that stream, which is the whole point of an anti-theft
 * alarm.
 */
object AlarmVolume {

    /** Below this, the alarm is unlikely to be heard over a street or a train. */
    const val TOO_QUIET = 50

    fun percent(context: Context): Int {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)
        if (max <= 0) return 0
        val current = audio.getStreamVolume(AudioManager.STREAM_ALARM)
        return ((current.toFloat() / max) * 100).toInt()
    }

    fun setPercent(context: Context, percent: Float): Int {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)
        val clamped = percent.coerceIn(0f, 100f)
        audio.setStreamVolume(
            AudioManager.STREAM_ALARM,
            ((clamped / 100f) * max).toInt(),
            0
        )
        return clamped.toInt()
    }

    fun isTooQuiet(percent: Int): Boolean = percent < TOO_QUIET
}
