// SPDX-License-Identifier: GPL-3.0-only
package org.sukey.ime.keyboard

import org.sukey.ime.session.LayoutMode
import org.sukey.ime.session.SubLayer
import org.sukey.ime.settings.HapticLevel
import org.sukey.ime.settings.OneHandedMode
import org.sukey.ime.settings.SoundProfile
import org.sukey.ime.settings.ThemeMode

sealed interface KeyIntent {
  data class Character(val ch: Char) : KeyIntent
  data class CommitSymbol(val text: String, val fromEmoji: Boolean = false) : KeyIntent
  data class SelectCandidate(val index: Int, val editorEpoch: Long) : KeyIntent
  data class DeleteLearnedCandidate(val index: Int, val editorEpoch: Long) : KeyIntent
  data class PinCandidate(val index: Int, val editorEpoch: Long) : KeyIntent
  data class LockT9Syllable(val syllable: String) : KeyIntent
  data object Backspace : KeyIntent
  data object Space : KeyIntent
  data object Enter : KeyIntent
  data object ResetComposition : KeyIntent
  data class SwitchLayout(val target: LayoutMode) : KeyIntent
  data object ToggleChineseEnglish : KeyIntent
  data class CycleEnglishShift(val doubleTap: Boolean) : KeyIntent
  data class SwitchSubLayer(val target: SubLayer) : KeyIntent
  data object ToggleTraditional : KeyIntent
  data class SetSymbolPanelLocked(val locked: Boolean) : KeyIntent
  data object CycleSoundProfile : KeyIntent
  data object CycleHapticLevel : KeyIntent
  data object ToggleDarkLightTheme : KeyIntent
  data object CycleOneHandedMode : KeyIntent
  data class MoveCursor(val delta: Int) : KeyIntent
  data class JumpCursorEdge(val toStart: Boolean) : KeyIntent
  data object CopyAll : KeyIntent
  data object PasteClipboard : KeyIntent
  data object ClearCurrentField : KeyIntent
  data object OpenSettings : KeyIntent
  data object HideKeyboard : KeyIntent
}

data class KeyboardPreferencesSnapshot(
  val themeMode: ThemeMode,
  val soundProfile: SoundProfile,
  val soundVolumePercent: Int,
  val hapticLevel: HapticLevel,
  val keyPopupEnabled: Boolean,
  val oneHandedMode: OneHandedMode,
  val recentEmojis: List<String>,
)
