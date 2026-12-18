// SPDX-License-Identifier: GPL-3.0-only
package org.sukey.ime.keyboard

import android.content.Context
import android.content.res.Configuration
import org.sukey.ime.settings.ThemeMode

data class SuKeyPalette(
  val isDark: Boolean,
  val pageBg: Int,
  val cardBg: Int,
  val cardActiveBg: Int,
  val borderLine: Int,
  val kbTray: Int,
  val kbBar: Int,
  val kbBarBorder: Int,
  val keyBg: Int,
  val keyBgActive: Int,
  val keyFnBg: Int,
  val keyFnActive: Int,
  val keyActionBg: Int,
  val keyActionText: Int,
  val keyShadow: Int,
  val keyText: Int,
  val keySubText: Int,
  val textSecondary: Int,
  val textMuted: Int,
  val brand: Int,
  val brandSoft: Int,
  val brandText: Int,
  val candPrimaryBg: Int,
  val candPrimaryText: Int,
  val warnSoft: Int,
  val warnText: Int,
  val danger: Int,
  val dangerSoft: Int,
  val popupBg: Int,
  val popoverBg: Int,
  val popoverText: Int,
)

object SuKeyThemePalette {
  val MIST_LIGHT = SuKeyPalette(
    isDark = false,
    pageBg = 0xFFF6F8F5.toInt(),
    cardBg = 0xFFFFFFFF.toInt(),
    cardActiveBg = 0xFFEDF7F1.toInt(),
    borderLine = 0xFFD5E0D8.toInt(),
    kbTray = 0xFFE4E9E4.toInt(),
    kbBar = 0xFFEDF1EC.toInt(),
    kbBarBorder = 0xFFD3DCD4.toInt(),
    keyBg = 0xFFFFFFFF.toInt(),
    keyBgActive = 0xFFDAE7DF.toInt(),
    keyFnBg = 0xFFD4DCD6.toInt(),
    keyFnActive = 0xFFC2CEC5.toInt(),
    keyActionBg = 0xFF11654F.toInt(),
    keyActionText = 0xFFFFFFFF.toInt(),
    keyShadow = 0x2910241D,
    keyText = 0xFF172B24.toInt(),
    keySubText = 0xFF7A8D86.toInt(),
    textSecondary = 0xFF51665F.toInt(),
    textMuted = 0xFF7B8E87.toInt(),
    brand = 0xFF11654F.toInt(),
    brandSoft = 0xFFE1F1E8.toInt(),
    brandText = 0xFF0D5240.toInt(),
    candPrimaryBg = 0xFFDCEFE4.toInt(),
    candPrimaryText = 0xFF0C523F.toInt(),
    warnSoft = 0xFFFDF2E8.toInt(),
    warnText = 0xFF9B4B24.toInt(),
    danger = 0xFFBF392C.toInt(),
    dangerSoft = 0xFFFDECEB.toInt(),
    popupBg = 0xFFFFFFFF.toInt(),
    popoverBg = 0xFF1D2623.toInt(),
    popoverText = 0xFFF3F8F6.toInt(),
  )

  val GRAPHITE_DARK = SuKeyPalette(
    isDark = true,
    pageBg = 0xFF121615.toInt(),
    cardBg = 0xFF1A201E.toInt(),
    cardActiveBg = 0xFF1C2F29.toInt(),
    borderLine = 0xFF29332F.toInt(),
    kbTray = 0xFF171C1A.toInt(),
    kbBar = 0xFF1E2422.toInt(),
    kbBarBorder = 0xFF2A3330.toInt(),
    keyBg = 0xFF2A322F.toInt(),
    keyBgActive = 0xFF394641.toInt(),
    keyFnBg = 0xFF202724.toInt(),
    keyFnActive = 0xFF2F3935.toInt(),
    keyActionBg = 0xFF22876B.toInt(),
    keyActionText = 0xFFFFFFFF.toInt(),
    keyShadow = 0x80000000.toInt(),
    keyText = 0xFFEDF4F1.toInt(),
    keySubText = 0xFF82968E.toInt(),
    textSecondary = 0xFF9BB0A8.toInt(),
    textMuted = 0xFF6E827A.toInt(),
    brand = 0xFF248D70.toInt(),
    brandSoft = 0xFF1A352D.toInt(),
    brandText = 0xFF8EE3C9.toInt(),
    candPrimaryBg = 0xFF1D3C32.toInt(),
    candPrimaryText = 0xFF96E8CF.toInt(),
    warnSoft = 0xFF332419.toInt(),
    warnText = 0xFFF0AD82.toInt(),
    danger = 0xFFE26255.toInt(),
    dangerSoft = 0xFF381E1C.toInt(),
    popupBg = 0xFF333E3A.toInt(),
    popoverBg = 0xFF28322F.toInt(),
    popoverText = 0xFFF4FAF7.toInt(),
  )

  fun resolve(context: Context, mode: ThemeMode): SuKeyPalette =
    when (mode) {
      ThemeMode.MIST_LIGHT -> MIST_LIGHT
      ThemeMode.GRAPHITE_DARK -> GRAPHITE_DARK
      ThemeMode.SYSTEM -> {
        val nightMask = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        if (nightMask == Configuration.UI_MODE_NIGHT_YES) GRAPHITE_DARK else MIST_LIGHT
      }
    }
}
