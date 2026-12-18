// SPDX-License-Identifier: GPL-3.0-only
package org.sukey.ime.settings

import android.content.Context
import org.sukey.ime.engine.InputEngine
import org.sukey.ime.session.InputSessionController
import org.sukey.ime.session.LayoutMode
import java.io.File
import java.util.Properties

enum class ThemeMode {
  SYSTEM,
  MIST_LIGHT,
  GRAPHITE_DARK,
}

enum class SoundProfile {
  OFF,
  CRISP,
  WARM,
  MECH,
}

enum class HapticLevel {
  OFF,
  LIGHT,
  MEDIUM,
  STRONG,
}

enum class OneHandedMode {
  NONE,
  LEFT,
  RIGHT,
}

/**
 * Stores local preferences inside a no-backup private directory and coordinates full personal data erasure.
 */
class LocalPreferences(
  private val storageFile: File,
) {
  private var defaultLayout: LayoutMode = LayoutMode.QWERTY_26
  private var learningEnabled: Boolean = true
  private var traditionalEnabled: Boolean = false
  private var themeMode: ThemeMode = ThemeMode.MIST_LIGHT
  private var soundProfile: SoundProfile = SoundProfile.CRISP
  private var soundVolumePercent: Int = 55
  private var hapticLevel: HapticLevel = HapticLevel.LIGHT
  private var keyPopupEnabled: Boolean = true
  private var oneHandedMode: OneHandedMode = OneHandedMode.NONE
  private var recentEmojis: List<String> = DEFAULT_RECENT_EMOJIS
  private var eraseGeneration: Long = 0L
  private var lastLoadedMtime: Long = -1L

  init {
    load()
  }

  @Synchronized
  fun reloadIfModified() {
    if (!storageFile.isFile) return
    val mtime = storageFile.lastModified()
    if (mtime != lastLoadedMtime) {
      load()
    }
  }

  @Synchronized
  fun isLearningEnabled(): Boolean = learningEnabled

  @Synchronized
  fun setLearningEnabled(enabled: Boolean, sessionController: InputSessionController? = null) {
    learningEnabled = enabled
    persist()
    sessionController?.setLearningEnabled(enabled)
  }

  @Synchronized
  fun isTraditionalEnabled(): Boolean = traditionalEnabled

  @Synchronized
  fun setTraditionalEnabled(enabled: Boolean, sessionController: InputSessionController? = null) {
    traditionalEnabled = enabled
    persist()
    sessionController?.setTraditionalMode(enabled)
  }

  @Synchronized
  fun getDefaultLayout(): LayoutMode = defaultLayout

  @Synchronized
  fun setDefaultLayout(layout: LayoutMode, sessionController: InputSessionController? = null) {
    if (layout == LayoutMode.QWERTY_26 || layout == LayoutMode.PINYIN_T9) {
      defaultLayout = layout
      persist()
      sessionController?.switchLayout(layout)
    }
  }

  @Synchronized
  fun getThemeMode(): ThemeMode = themeMode

  @Synchronized
  fun setThemeMode(mode: ThemeMode) {
    themeMode = mode
    persist()
  }

  @Synchronized
  fun getSoundProfile(): SoundProfile = soundProfile

  @Synchronized
  fun setSoundProfile(profile: SoundProfile) {
    soundProfile = profile
    persist()
  }

  @Synchronized
  fun cycleSoundProfile(): SoundProfile {
    val entries = SoundProfile.entries
    val next = entries[(entries.indexOf(soundProfile) + 1) % entries.size]
    setSoundProfile(next)
    return next
  }

  @Synchronized
  fun getSoundVolumePercent(): Int = soundVolumePercent

  @Synchronized
  fun setSoundVolumePercent(percent: Int) {
    soundVolumePercent = percent.coerceIn(0, 100)
    persist()
  }

  @Synchronized
  fun getHapticLevel(): HapticLevel = hapticLevel

  @Synchronized
  fun setHapticLevel(level: HapticLevel) {
    hapticLevel = level
    persist()
  }

  @Synchronized
  fun cycleHapticLevel(): HapticLevel {
    val entries = HapticLevel.entries
    val next = entries[(entries.indexOf(hapticLevel) + 1) % entries.size]
    setHapticLevel(next)
    return next
  }

  @Synchronized
  fun isKeyPopupEnabled(): Boolean = keyPopupEnabled

  @Synchronized
  fun setKeyPopupEnabled(enabled: Boolean) {
    keyPopupEnabled = enabled
    persist()
  }

  @Synchronized
  fun getOneHandedMode(): OneHandedMode = oneHandedMode

  @Synchronized
  fun setOneHandedMode(mode: OneHandedMode) {
    oneHandedMode = mode
    persist()
  }

  @Synchronized
  fun cycleOneHandedMode(): OneHandedMode {
    val entries = OneHandedMode.entries
    val next = entries[(entries.indexOf(oneHandedMode) + 1) % entries.size]
    setOneHandedMode(next)
    return next
  }

  @Synchronized
  fun getRecentEmojis(learningPermitted: Boolean): List<String> =
    if (learningPermitted) recentEmojis else DEFAULT_RECENT_EMOJIS

  /**
   * Records a recently tapped emoji ONLY when [learningPermitted] is true
   * (never records in incognito/no-personalized-learning, credential fields, or when learning is disabled).
   */
  @Synchronized
  fun recordRecentEmoji(emoji: String, learningPermitted: Boolean) {
    if (!learningPermitted || emoji.isBlank()) return
    val updated = ArrayList<String>(MAX_RECENT_EMOJIS)
    updated.add(emoji)
    for (item in recentEmojis) {
      if (item != emoji && updated.size < MAX_RECENT_EMOJIS) {
        updated.add(item)
      }
    }
    recentEmojis = updated
    persist()
  }

  @Synchronized
  fun getEraseGeneration(): Long = eraseGeneration

  @Synchronized
  fun clearAllPersonalData(
    engine: InputEngine,
    sessionController: InputSessionController? = null,
  ): Boolean {
    sessionController?.finishSession()
    recentEmojis = DEFAULT_RECENT_EMOJIS
    eraseGeneration++
    persist()
    return engine.clearPersonalData()
  }

  /**
   * Invoked from Settings Activity when the IME service might or might not be currently bound:
   * physically deletes the userdb directory contents, resets recent emojis, and bumps [eraseGeneration]
   * so any active IME service instance also reinitializes its native session cleanly.
   */
  @Synchronized
  fun clearPersonalDataOnDisk(userRimeDir: File): Boolean {
    recentEmojis = DEFAULT_RECENT_EMOJIS
    eraseGeneration++
    persist()
    var ok = true
    if (userRimeDir.exists()) {
      userRimeDir.listFiles()?.forEach { child ->
        if (!child.deleteRecursively()) {
          ok = false
        }
      }
    }
    userRimeDir.mkdirs()
    return ok
  }

  private fun load() {
    if (!storageFile.isFile) return
    val props = Properties()
    storageFile.inputStream().use { props.load(it) }
    learningEnabled = props.getProperty("learning_enabled", "true").toBooleanStrictOrNull() ?: true
    traditionalEnabled = props.getProperty("traditional_enabled", "false").toBooleanStrictOrNull() ?: false
    defaultLayout = runCatching {
      LayoutMode.valueOf(props.getProperty("default_layout", LayoutMode.QWERTY_26.name))
    }.getOrDefault(LayoutMode.QWERTY_26).let {
      if (it == LayoutMode.ENGLISH) LayoutMode.QWERTY_26 else it
    }
    themeMode = runCatching {
      ThemeMode.valueOf(props.getProperty("theme_mode", ThemeMode.MIST_LIGHT.name))
    }.getOrDefault(ThemeMode.MIST_LIGHT)
    soundProfile = runCatching {
      SoundProfile.valueOf(props.getProperty("sound_profile", SoundProfile.CRISP.name))
    }.getOrDefault(SoundProfile.CRISP)
    soundVolumePercent = (props.getProperty("sound_volume", "55").toIntOrNull() ?: 55).coerceIn(0, 100)
    hapticLevel = runCatching {
      HapticLevel.valueOf(props.getProperty("haptic_level", HapticLevel.LIGHT.name))
    }.getOrDefault(HapticLevel.LIGHT)
    keyPopupEnabled = props.getProperty("key_popup_enabled", "true").toBooleanStrictOrNull() ?: true
    oneHandedMode = runCatching {
      OneHandedMode.valueOf(props.getProperty("one_handed_mode", OneHandedMode.NONE.name))
    }.getOrDefault(OneHandedMode.NONE)
    val rawEmojis = props.getProperty("recent_emojis", "").trim()
    recentEmojis = if (rawEmojis.isEmpty()) {
      DEFAULT_RECENT_EMOJIS
    } else {
      rawEmojis.split(",").map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { DEFAULT_RECENT_EMOJIS }
    }
    eraseGeneration = props.getProperty("erase_generation", "0").toLongOrNull() ?: 0L
    lastLoadedMtime = storageFile.lastModified()
  }

  private fun persist() {
    storageFile.parentFile?.mkdirs()
    val props = Properties()
    props.setProperty("learning_enabled", learningEnabled.toString())
    props.setProperty("traditional_enabled", traditionalEnabled.toString())
    props.setProperty("default_layout", defaultLayout.name)
    props.setProperty("theme_mode", themeMode.name)
    props.setProperty("sound_profile", soundProfile.name)
    props.setProperty("sound_volume", soundVolumePercent.toString())
    props.setProperty("haptic_level", hapticLevel.name)
    props.setProperty("key_popup_enabled", keyPopupEnabled.toString())
    props.setProperty("one_handed_mode", oneHandedMode.name)
    props.setProperty("recent_emojis", recentEmojis.joinToString(","))
    props.setProperty("erase_generation", eraseGeneration.toString())
    storageFile.outputStream().use { props.store(it, "SuKey local preferences") }
    lastLoadedMtime = storageFile.lastModified()
  }

  companion object {
    private const val MAX_RECENT_EMOJIS = 18
    val DEFAULT_RECENT_EMOJIS: List<String> = listOf("😊", "👍", "🎉", "❤️", "😂", "🙏", "✨", "🔥")

    fun forContext(context: Context): LocalPreferences =
      LocalPreferences(File(context.noBackupFilesDir, "prefs/sukey.properties"))

    fun userRimeDir(context: Context): File =
      File(context.noBackupFilesDir, "rime-user")
  }
}
