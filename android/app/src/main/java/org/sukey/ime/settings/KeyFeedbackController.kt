// SPDX-License-Identifier: GPL-3.0-only
package org.sukey.ime.settings

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.View
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh

enum class KeySoundRole {
  LETTER,
  FN,
  COMMIT,
}

/**
 * Zero-permission system haptic feedback and offline finite-buffer PCM audio synthesizer.
 *
 * - Haptics rely exclusively on standard [View.performHapticFeedback] constants so the APK
 *   maintains zero `<uses-permission>` entries in `AndroidManifest.xml`.
 * - Keypress click sounds use pre-baked 15-22ms static PCM [AudioTrack] buffers (`MODE_STATIC`)
 *   with a 24ms rate-limiter and smooth decay to 0, preventing audio loops or file I/O.
 */
class KeyFeedbackController {
  private val staticTracks = HashMap<String, AudioTrack>()
  private var lastSoundUptimeMs: Long = 0L

  fun performFeedback(
    targetView: View?,
    role: KeySoundRole,
    soundProfile: SoundProfile,
    volumePercent: Int,
    hapticLevel: HapticLevel,
    isLongPress: Boolean = false,
  ) {
    if (targetView != null && hapticLevel != HapticLevel.OFF) {
      val constant = when {
        isLongPress -> HapticFeedbackConstants.LONG_PRESS
        hapticLevel == HapticLevel.LIGHT -> HapticFeedbackConstants.CLOCK_TICK
        hapticLevel == HapticLevel.MEDIUM -> HapticFeedbackConstants.KEYBOARD_TAP
        else -> HapticFeedbackConstants.VIRTUAL_KEY
      }
      runCatching {
        targetView.performHapticFeedback(constant, HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING)
      }
    }

    if (soundProfile == SoundProfile.OFF || volumePercent <= 0) return
    val now = SystemClock.uptimeMillis()
    if (now - lastSoundUptimeMs < MIN_SOUND_INTERVAL_MS) return
    lastSoundUptimeMs = now

    runCatching {
      val track = getOrCreateStaticTrack(soundProfile, role) ?: return
      if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
        track.stop()
      }
      track.reloadStaticData()
      val gain = (volumePercent.coerceIn(1, 100) / 100f) * 0.42f
      track.setVolume(gain)
      track.play()
    }
  }

  @Synchronized
  fun release() {
    for (track in staticTracks.values) {
      runCatching {
        track.stop()
        track.release()
      }
    }
    staticTracks.clear()
  }

  @Synchronized
  private fun getOrCreateStaticTrack(profile: SoundProfile, role: KeySoundRole): AudioTrack? {
    val key = "${profile.name}:${role.name}"
    staticTracks[key]?.let { return it }

    val pcm = synthesizePcm16(profile, role)
    val byteCount = pcm.size * 2
    val attrs = AudioAttributes.Builder()
      .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
      .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
      .build()
    val format = AudioFormat.Builder()
      .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
      .setSampleRate(SAMPLE_RATE)
      .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
      .build()

    val track = AudioTrack(
      attrs,
      format,
      byteCount,
      AudioTrack.MODE_STATIC,
      0,
    )
    if (track.state == AudioTrack.STATE_UNINITIALIZED) {
      track.release()
      return null
    }
    val written = track.write(pcm, 0, pcm.size)
    if (written <= 0) {
      track.release()
      return null
    }
    staticTracks[key] = track
    return track
  }

  companion object {
    private const val SAMPLE_RATE = 24000
    private const val MIN_SOUND_INTERVAL_MS = 24L

    internal fun synthesizePcm16(profile: SoundProfile, role: KeySoundRole): ShortArray {
      if (profile == SoundProfile.OFF) return ShortArray(0)
      val startFreq: Double
      val endFreq: Double
      val durSec: Double

      when (profile) {
        SoundProfile.CRISP -> {
          startFreq = when (role) {
            KeySoundRole.FN -> 760.0
            KeySoundRole.COMMIT -> 860.0
            KeySoundRole.LETTER -> 1120.0
          }
          endFreq = if (role == KeySoundRole.FN) 210.0 else 280.0
          durSec = 0.017
        }
        SoundProfile.WARM -> {
          startFreq = if (role == KeySoundRole.FN) 420.0 else 540.0
          endFreq = 145.0
          durSec = 0.022
        }
        SoundProfile.MECH -> {
          startFreq = if (role == KeySoundRole.FN) 1260.0 else 1540.0
          endFreq = 330.0
          durSec = 0.015
        }
        SoundProfile.OFF -> return ShortArray(0)
      }

      val samples = (SAMPLE_RATE * durSec).toInt().coerceAtLeast(64)
      val out = ShortArray(samples)
      var phase = 0.0
      for (i in 0 until samples) {
        val t = i.toDouble() / samples.toDouble()
        val freq = startFreq * (endFreq / startFreq).pow(t)
        phase += (2.0 * PI * freq) / SAMPLE_RATE.toDouble()
        val env = (1.0 - t).pow(2.6) * cos(t * PI * 0.5)
        val wave = when (profile) {
          SoundProfile.WARM -> sin(phase)
          SoundProfile.CRISP -> (2.0 / PI) * asin(sin(phase))
          SoundProfile.MECH -> 0.7 * tanh(2.2 * sin(phase)) + 0.3 * sin(phase * 2.1)
          SoundProfile.OFF -> 0.0
        }
        val scaled = (wave * env * Short.MAX_VALUE * 0.85).toInt().coerceIn(-32767, 32767)
        out[i] = scaled.toShort()
      }
      out[samples - 1] = 0
      return out
    }
  }
}
