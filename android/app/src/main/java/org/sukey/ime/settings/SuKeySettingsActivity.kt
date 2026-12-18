// SPDX-License-Identifier: GPL-3.0-only
package org.sukey.ime.settings

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import org.sukey.ime.keyboard.SuKeyPalette
import org.sukey.ime.keyboard.SuKeyThemePalette
import org.sukey.ime.session.LayoutMode

/**
 * Zero-account, zero-network SuKey onboarding wizard, tactile/script/theme preferences,
 * personal userdb erasure, and offline open-source notices screen.
 */
class SuKeySettingsActivity : Activity() {
  private enum class Tab { WIZARD, PREFS_AND_PRIVACY, LICENSES }

  private lateinit var preferences: LocalPreferences
  private lateinit var feedbackController: KeyFeedbackController
  private lateinit var rootLayout: LinearLayout
  private var activeTab: Tab = Tab.WIZARD
  private var confirmingErase: Boolean = false
  private var bannerMessage: String = ""

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    preferences = LocalPreferences.forContext(this)
    feedbackController = KeyFeedbackController()

    // Default to preferences tab if SuKey is already enabled and selected as current IME
    if (isImeEnabled() && isImeCurrentDefault()) {
      activeTab = Tab.PREFS_AND_PRIVACY
    }

    rootLayout = LinearLayout(this).apply {
      orientation = LinearLayout.VERTICAL
      layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
    }
    setContentView(rootLayout)
    rebuildUi()
  }

  override fun onResume() {
    super.onResume()
    preferences.reloadIfModified()
    rebuildUi()
  }

  override fun onDestroy() {
    if (::feedbackController.isInitialized) {
      feedbackController.release()
    }
    super.onDestroy()
  }

  private fun isImeEnabled(): Boolean {
    val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager ?: return false
    return runCatching {
      imm.enabledInputMethodList.any { it.packageName == packageName }
    }.getOrDefault(false)
  }

  private fun isImeCurrentDefault(): Boolean {
    val current = runCatching {
      Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
    }.getOrNull().orEmpty()
    return current.startsWith("$packageName/")
  }

  private fun previewClick(anchor: View, role: KeySoundRole = KeySoundRole.FN) {
    feedbackController.performFeedback(
      targetView = anchor,
      role = role,
      soundProfile = preferences.getSoundProfile(),
      volumePercent = preferences.getSoundVolumePercent(),
      hapticLevel = preferences.getHapticLevel(),
    )
  }

  private fun rebuildUi() {
    val pal = SuKeyThemePalette.resolve(this, preferences.getThemeMode())
    window.statusBarColor = pal.cardBg
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
      @Suppress("DEPRECATION")
      window.decorView.systemUiVisibility = if (pal.isDark) 0 else View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
    }

    rootLayout.removeAllViews()
    rootLayout.setBackgroundColor(pal.pageBg)

    // Header
    val header = LinearLayout(this).apply {
      orientation = LinearLayout.VERTICAL
      setBackgroundColor(pal.cardBg)
      setPadding(dp(18), dp(14), dp(18), dp(12))
    }
    val titleTv = TextView(this).apply {
      text = "SuKey · 素键输入法"
      setTextColor(pal.keyText)
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
      typeface = Typeface.DEFAULT_BOLD
    }
    val subTv = TextView(this).apply {
      text = "0.1.0-prealpha · 零联网权限 · 离线纯净版"
      setTextColor(pal.brand)
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
      setPadding(0, dp(2), 0, dp(10))
    }
    header.addView(titleTv)
    header.addView(subTv)

    // Tab Switcher
    val tabRow = LinearLayout(this).apply {
      orientation = LinearLayout.HORIZONTAL
    }
    val tabs = listOf(
      Tab.WIZARD to "启用向导",
      Tab.PREFS_AND_PRIVACY to "手感、简繁与隐私",
      Tab.LICENSES to "开源声明",
    )
    for ((tab, label) in tabs) {
      val selected = (activeTab == tab)
      val btn = TextView(this).apply {
        text = label
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(if (selected) pal.brandText else pal.textSecondary)
        background = rounded(
          fill = if (selected) pal.brandSoft else pal.pageBg,
          cornerDp = 9f,
          stroke = if (selected) pal.brand else pal.borderLine,
        )
        setPadding(dp(8), dp(8), dp(8), dp(8))
        val lp = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        lp.marginEnd = dp(5)
        layoutParams = lp
        setOnClickListener {
          previewClick(this)
          activeTab = tab
          bannerMessage = ""
          rebuildUi()
        }
      }
      tabRow.addView(btn)
    }
    header.addView(tabRow)
    rootLayout.addView(header)

    val divider = View(this).apply {
      setBackgroundColor(pal.borderLine)
      layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(1))
    }
    rootLayout.addView(divider)

    val scroll = ScrollView(this).apply {
      layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
    }
    val content = LinearLayout(this).apply {
      orientation = LinearLayout.VERTICAL
      setPadding(dp(14), dp(12), dp(14), dp(24))
    }

    when (activeTab) {
      Tab.WIZARD -> buildWizardPane(content, pal)
      Tab.PREFS_AND_PRIVACY -> buildPrefsAndPrivacyPane(content, pal)
      Tab.LICENSES -> buildLicensesPane(content, pal)
    }

    scroll.addView(content)
    rootLayout.addView(scroll)
  }

  private fun buildWizardPane(container: LinearLayout, pal: SuKeyPalette) {
    val card1 = makeCard(pal)
    card1.addView(makeCardTitle("欢迎使用素键 · 熟悉手感，纯粹输入", pal))
    card1.addView(makeCardDesc("无账号、无联网权限、无广告与热词弹窗。预编译简化字与 OpenCC 简繁词典已随包就绪，三步即可离线打字。", pal))

    val enabled = isImeEnabled()
    card1.addView(
      makeActionRow(
        title = "1. 在系统设置中启用素键",
        subtitle = "仅注册系统 InputMethodService",
        btnLabel = if (enabled) "已启用 ✓" else "前往启用",
        btnActive = enabled,
        pal = pal,
      ) {
        runCatching {
          startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }
      }
    )

    val selected = isImeCurrentDefault()
    card1.addView(
      makeActionRow(
        title = "2. 切换当前输入法为素键",
        subtitle = "随时可切回系统原有键盘",
        btnLabel = if (selected) "已选素键 ✓" else "切换输入法",
        btnActive = selected,
        pal = pal,
      ) {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.showInputMethodPicker()
      }
    )
    container.addView(card1)

    val card2 = makeCard(pal)
    card2.addView(makeCardTitle("3. 选择顺手的默认中文布局", pal))
    card2.addView(makeCardDesc("无需编辑配置文件，点选立即同步到键盘：", pal))

    val layoutRow = LinearLayout(this).apply {
      orientation = LinearLayout.HORIZONTAL
      setPadding(0, dp(10), 0, dp(4))
    }
    val curLayout = preferences.getDefaultLayout()
    layoutRow.addView(
      makeLayoutOptionCard(
        title = "26 键全拼",
        desc = "三排顶标上滑数符、双标点夹空格",
        selected = curLayout == LayoutMode.QWERTY_26,
        pal = pal,
      ) {
        preferences.setDefaultLayout(LayoutMode.QWERTY_26)
        previewClick(layoutRow)
        rebuildUi()
      }
    )
    layoutRow.addView(
      makeLayoutOptionCard(
        title = "九键拼音",
        desc = "单手大热区，左侧纵向音节筛选",
        selected = curLayout == LayoutMode.PINYIN_T9,
        pal = pal,
      ) {
        preferences.setDefaultLayout(LayoutMode.PINYIN_T9)
        previewClick(layoutRow)
        rebuildUi()
      }
    )
    card2.addView(layoutRow)
    container.addView(card2)

    val card3 = makeCard(pal)
    card3.addView(makeCardTitle("应用内离线试打框", pal))
    card3.addView(makeCardDesc("启用并切换为素键后，点击下方输入框即可直接弹出键盘体验：", pal))
    val sandboxInput = EditText(this).apply {
      hint = "点击此处唤起素键离线键盘试打…"
      setHintTextColor(pal.textMuted)
      setTextColor(pal.keyText)
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
      background = rounded(pal.pageBg, 10f, pal.borderLine)
      setPadding(dp(12), dp(10), dp(12), dp(10))
      val lp = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
      lp.topMargin = dp(8)
      layoutParams = lp
    }
    card3.addView(sandboxInput)
    container.addView(card3)
  }

  private fun buildPrefsAndPrivacyPane(container: LinearLayout, pal: SuKeyPalette) {
    // Card 1: Layout, OpenCC Simp/Trad, Theme, One-handed
    val card1 = makeCard(pal)
    card1.addView(makeCardTitle("布局、简繁与外观", pal))

    card1.addView(
      makeSegmentedSettingRow(
        label = "默认中文布局",
        options = listOf(
          "26 键" to (preferences.getDefaultLayout() == LayoutMode.QWERTY_26),
          "九键" to (preferences.getDefaultLayout() == LayoutMode.PINYIN_T9),
        ),
        pal = pal,
      ) { idx ->
        preferences.setDefaultLayout(if (idx == 0) LayoutMode.QWERTY_26 else LayoutMode.PINYIN_T9)
        rebuildUi()
      }
    )

    card1.addView(
      makeSegmentedSettingRow(
        label = "中文输出字符集（OpenCC）",
        options = listOf(
          "简体" to !preferences.isTraditionalEnabled(),
          "繁體" to preferences.isTraditionalEnabled(),
        ),
        pal = pal,
      ) { idx ->
        preferences.setTraditionalEnabled(idx == 1)
        rebuildUi()
      }
    )

    card1.addView(
      makeSegmentedSettingRow(
        label = "键盘外观主题",
        options = listOf(
          "跟随系统" to (preferences.getThemeMode() == ThemeMode.SYSTEM),
          "雾白浅色" to (preferences.getThemeMode() == ThemeMode.MIST_LIGHT),
          "石墨深色" to (preferences.getThemeMode() == ThemeMode.GRAPHITE_DARK),
        ),
        pal = pal,
      ) { idx ->
        val mode = when (idx) {
          0 -> ThemeMode.SYSTEM
          1 -> ThemeMode.MIST_LIGHT
          else -> ThemeMode.GRAPHITE_DARK
        }
        preferences.setThemeMode(mode)
        rebuildUi()
      }
    )

    card1.addView(
      makeSegmentedSettingRow(
        label = "单手键盘模式",
        options = listOf(
          "关闭" to (preferences.getOneHandedMode() == OneHandedMode.NONE),
          "靠左" to (preferences.getOneHandedMode() == OneHandedMode.LEFT),
          "靠右" to (preferences.getOneHandedMode() == OneHandedMode.RIGHT),
        ),
        pal = pal,
      ) { idx ->
        val mode = when (idx) {
          0 -> OneHandedMode.NONE
          1 -> OneHandedMode.LEFT
          else -> OneHandedMode.RIGHT
        }
        preferences.setOneHandedMode(mode)
        rebuildUi()
      }
    )
    container.addView(card1)

    // Card 2: Offline Key Sound, Volume Slider, Zero-Permission Haptics, Key Popup
    val card2 = makeCard(pal)
    card2.addView(makeCardTitle("按键音效、振动与视觉反馈", pal))

    card2.addView(
      makeSegmentedSettingRow(
        label = "按键音效（点击即时试听）",
        options = listOf(
          "静音" to (preferences.getSoundProfile() == SoundProfile.OFF),
          "清脆" to (preferences.getSoundProfile() == SoundProfile.CRISP),
          "温润" to (preferences.getSoundProfile() == SoundProfile.WARM),
          "机械" to (preferences.getSoundProfile() == SoundProfile.MECH),
        ),
        pal = pal,
      ) { idx ->
        val profile = when (idx) {
          0 -> SoundProfile.OFF
          1 -> SoundProfile.CRISP
          2 -> SoundProfile.WARM
          else -> SoundProfile.MECH
        }
        preferences.setSoundProfile(profile)
        previewClick(card2, KeySoundRole.LETTER)
        rebuildUi()
      }
    )

    val volRow = LinearLayout(this).apply {
      orientation = LinearLayout.HORIZONTAL
      gravity = Gravity.CENTER_VERTICAL
      setPadding(0, dp(6), 0, dp(6))
    }
    val volTitle = TextView(this).apply {
      text = "音效音量 ${preferences.getSoundVolumePercent()}%"
      setTextColor(pal.textSecondary)
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
      layoutParams = LinearLayout.LayoutParams(dp(96), LayoutParams.WRAP_CONTENT)
    }
    val seek = SeekBar(this).apply {
      max = 100
      progress = preferences.getSoundVolumePercent()
      layoutParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
      setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
        override fun onProgressChanged(sb: SeekBar?, value: Int, fromUser: Boolean) {
          if (fromUser) {
            preferences.setSoundVolumePercent(value)
            volTitle.text = "音效音量 ${value}%"
          }
        }
        override fun onStartTrackingTouch(sb: SeekBar?) = Unit
        override fun onStopTrackingTouch(sb: SeekBar?) {
          previewClick(this@apply, KeySoundRole.LETTER)
        }
      })
    }
    volRow.addView(volTitle)
    volRow.addView(seek)
    card2.addView(volRow)

    card2.addView(
      makeSegmentedSettingRow(
        label = "系统键盘振动反馈（无需额外权限）",
        options = listOf(
          "关闭" to (preferences.getHapticLevel() == HapticLevel.OFF),
          "轻柔" to (preferences.getHapticLevel() == HapticLevel.LIGHT),
          "适中" to (preferences.getHapticLevel() == HapticLevel.MEDIUM),
          "清脆" to (preferences.getHapticLevel() == HapticLevel.STRONG),
        ),
        pal = pal,
      ) { idx ->
        val lvl = when (idx) {
          0 -> HapticLevel.OFF
          1 -> HapticLevel.LIGHT
          2 -> HapticLevel.MEDIUM
          else -> HapticLevel.STRONG
        }
        preferences.setHapticLevel(lvl)
        previewClick(card2, KeySoundRole.FN)
        rebuildUi()
      }
    )

    val popOn = preferences.isKeyPopupEnabled()
    card2.addView(
      makeActionRow(
        title = "按键放大气泡",
        subtitle = "点按或上滑字母时显示键帽预览气泡",
        btnLabel = if (popOn) "已开启" else "已关闭",
        btnActive = popOn,
        pal = pal,
      ) {
        preferences.setKeyPopupEnabled(!popOn)
        rebuildUi()
      }
    )
    container.addView(card2)

    // Card 3: Local Word-Frequency Learning & Full Physical Erase
    val card3 = makeCard(pal)
    card3.addView(makeCardTitle("本机词频学习与彻底清除", pal))
    val learnOn = preferences.isLearningEnabled()
    card3.addView(
      makeActionRow(
        title = "允许本机词频学习",
        subtitle = "关闭后统一切入零用户库纯净方案；开启时可在候选栏长按单条删除自造词。",
        btnLabel = if (learnOn) "开启中" else "已关闭",
        btnActive = learnOn,
        pal = pal,
      ) {
        preferences.setLearningEnabled(!learnOn)
        bannerMessage = if (!learnOn) "已开启本机词频学习" else "已关闭词频学习，所有输入均走零用户库纯净方案"
        rebuildUi()
      }
    )

    val eraseBtn = TextView(this).apply {
      text = "一键彻底清除全部个人词频与常用表情"
      gravity = Gravity.CENTER
      setTextColor(pal.danger)
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
      typeface = Typeface.DEFAULT_BOLD
      background = rounded(pal.dangerSoft, 9f, pal.danger)
      setPadding(dp(12), dp(9), dp(12), dp(9))
      val lp = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
      lp.topMargin = dp(10)
      layoutParams = lp
      setOnClickListener {
        confirmingErase = true
        bannerMessage = ""
        rebuildUi()
      }
    }
    card3.addView(eraseBtn)

    if (confirmingErase) {
      val confirmBox = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = rounded(pal.dangerSoft, 9f, pal.danger)
        setPadding(dp(10), dp(8), dp(10), dp(8))
        val lp = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        lp.topMargin = dp(8)
        layoutParams = lp
      }
      val promptTv = TextView(this).apply {
        text = "确认物理删除本地用户词库与最近表情？"
        setTextColor(pal.keyText)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        layoutParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
      }
      val yesBtn = makePillButton("确认清除", active = false, pal = pal).apply {
        setTextColor(0xFFFFFFFF.toInt())
        background = rounded(pal.danger, 99f)
        setOnClickListener {
          preferences.clearPersonalDataOnDisk(LocalPreferences.userRimeDir(this@SuKeySettingsActivity))
          confirmingErase = false
          bannerMessage = "已物理清除全部个人词频数据与本地最近表情，词序已恢复初始干净基线。"
          previewClick(this)
          rebuildUi()
        }
      }
      val noBtn = makePillButton("取消", active = false, pal = pal).apply {
        setOnClickListener {
          confirmingErase = false
          rebuildUi()
        }
      }
      confirmBox.addView(promptTv)
      confirmBox.addView(yesBtn)
      confirmBox.addView(noBtn)
      card3.addView(confirmBox)
    }

    if (bannerMessage.isNotEmpty()) {
      val toastTv = TextView(this).apply {
        text = bannerMessage
        setTextColor(pal.brandText)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        typeface = Typeface.DEFAULT_BOLD
        background = rounded(pal.brandSoft, 8f)
        setPadding(dp(10), dp(8), dp(10), dp(8))
        val lp = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        lp.topMargin = dp(8)
        layoutParams = lp
      }
      card3.addView(toastTv)
    }
    container.addView(card3)

    // Card 4: Hard Privacy Guarantees Summary
    val card4 = makeCard(pal)
    card4.addView(makeCardTitle("安装包隐私硬边界", pal))
    card4.addView(makeCardDesc("• 网络与后台权限申请数量为 0（无 INTERNET 权限）\n• 系统云端与设备迁移备份已设为 allowBackup=false\n• 原生引擎内部文件日志已在编译期关闭", pal))
    container.addView(card4)
  }

  private fun buildLicensesPane(container: LinearLayout, pal: SuKeyPalette) {
    val introCard = makeCard(pal)
    introCard.addView(makeCardTitle("离线开源许可声明", pal))
    introCard.addView(makeCardDesc("素键不依赖任何专有闭源 SDK。以下为随安装包编译与分发的全部开源组件授权摘要：", pal))
    container.addView(introCard)

    for (entry in OpenSourceNoticesText.ENTRIES) {
      val card = makeCard(pal)
      card.addView(makeCardTitle("${entry.component} · ${entry.spdxLicense}", pal))
      card.addView(makeCardDesc("${entry.copyrightHolder}\n${entry.summary}", pal))
      container.addView(card)
    }
  }

  // =========================================================
  // UI Helper Builders
  // =========================================================
  private fun makeCard(pal: SuKeyPalette): LinearLayout =
    LinearLayout(this).apply {
      orientation = LinearLayout.VERTICAL
      background = rounded(pal.cardBg, 14f, pal.borderLine)
      setPadding(dp(14), dp(13), dp(14), dp(13))
      val lp = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
      lp.bottomMargin = dp(10)
      layoutParams = lp
    }

  private fun makeCardTitle(textStr: String, pal: SuKeyPalette): TextView =
    TextView(this).apply {
      text = textStr
      setTextColor(pal.keyText)
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
      typeface = Typeface.DEFAULT_BOLD
      setPadding(0, 0, 0, dp(3))
    }

  private fun makeCardDesc(textStr: String, pal: SuKeyPalette): TextView =
    TextView(this).apply {
      text = textStr
      setTextColor(pal.textSecondary)
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
      setLineSpacing(dp(2).toFloat(), 1f)
    }

  private fun makeActionRow(
    title: String,
    subtitle: String,
    btnLabel: String,
    btnActive: Boolean,
    pal: SuKeyPalette,
    onClick: () -> Unit,
  ): View {
    val row = LinearLayout(this).apply {
      orientation = LinearLayout.HORIZONTAL
      gravity = Gravity.CENTER_VERTICAL
      setPadding(0, dp(10), 0, dp(4))
    }
    val textCol = LinearLayout(this).apply {
      orientation = LinearLayout.VERTICAL
      layoutParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
    }
    textCol.addView(
      TextView(this).apply {
        text = title
        setTextColor(pal.keyText)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
        typeface = Typeface.DEFAULT_BOLD
      }
    )
    textCol.addView(
      TextView(this).apply {
        text = subtitle
        setTextColor(pal.textSecondary)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
      }
    )
    val btn = makePillButton(btnLabel, btnActive, pal).apply {
      setOnClickListener {
        previewClick(this)
        onClick()
      }
    }
    row.addView(textCol)
    row.addView(btn)
    return row
  }

  private fun makeSegmentedSettingRow(
    label: String,
    options: List<Pair<String, Boolean>>,
    pal: SuKeyPalette,
    onSelect: (Int) -> Unit,
  ): View {
    val col = LinearLayout(this).apply {
      orientation = LinearLayout.VERTICAL
      setPadding(0, dp(9), 0, dp(4))
    }
    col.addView(
      TextView(this).apply {
        text = label
        setTextColor(pal.keyText)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        typeface = Typeface.DEFAULT_BOLD
        setPadding(0, 0, 0, dp(6))
      }
    )
    val pillsRow = LinearLayout(this).apply {
      orientation = LinearLayout.HORIZONTAL
    }
    options.forEachIndexed { idx, (optLabel, selected) ->
      val pill = makePillButton(optLabel, selected, pal).apply {
        setOnClickListener {
          onSelect(idx)
        }
      }
      pillsRow.addView(pill)
    }
    col.addView(pillsRow)
    return col
  }

  private fun makeLayoutOptionCard(
    title: String,
    desc: String,
    selected: Boolean,
    pal: SuKeyPalette,
    onClick: () -> Unit,
  ): View =
    LinearLayout(this).apply {
      orientation = LinearLayout.VERTICAL
      background = rounded(
        fill = if (selected) pal.brandSoft else pal.pageBg,
        cornerDp = 11f,
        stroke = if (selected) pal.brand else pal.borderLine,
      )
      setPadding(dp(11), dp(10), dp(11), dp(10))
      val lp = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
      lp.marginEnd = dp(6)
      layoutParams = lp
      addView(
        TextView(context).apply {
          text = if (selected) "$title ✓" else title
          setTextColor(if (selected) pal.brandText else pal.keyText)
          setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
          typeface = Typeface.DEFAULT_BOLD
        }
      )
      addView(
        TextView(context).apply {
          text = desc
          setTextColor(pal.textSecondary)
          setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
          setPadding(0, dp(3), 0, 0)
        }
      )
      setOnClickListener { onClick() }
    }

  private fun makePillButton(label: String, active: Boolean, pal: SuKeyPalette): TextView =
    TextView(this).apply {
      text = label
      gravity = Gravity.CENTER
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
      typeface = Typeface.DEFAULT_BOLD
      setTextColor(if (active) 0xFFFFFFFF.toInt() else pal.keyText)
      background = rounded(
        fill = if (active) pal.brand else pal.pageBg,
        cornerDp = 99f,
        stroke = if (active) pal.brand else pal.borderLine,
      )
      setPadding(dp(12), dp(6), dp(12), dp(6))
      val lp = LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
      lp.marginStart = dp(4)
      lp.marginEnd = dp(4)
      layoutParams = lp
    }

  private fun rounded(fill: Int, cornerDp: Float, stroke: Int = 0): GradientDrawable =
    GradientDrawable().apply {
      shape = GradientDrawable.RECTANGLE
      cornerRadius = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, cornerDp, resources.displayMetrics)
      setColor(fill)
      if (stroke != 0) {
        setStroke(dp(1), stroke)
      }
    }

  private fun dp(v: Int): Int =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()
}
