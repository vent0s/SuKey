// SPDX-License-Identifier: GPL-3.0-only
package org.sukey.ime.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.sukey.ime.engine.CandidateItem
import org.sukey.ime.session.EnglishShiftState
import org.sukey.ime.session.InputScene
import org.sukey.ime.session.LayoutMode
import org.sukey.ime.session.SessionViewState
import org.sukey.ime.session.SubLayer
import org.sukey.ime.settings.HapticLevel
import org.sukey.ime.settings.KeyFeedbackController
import org.sukey.ime.settings.KeySoundRole
import org.sukey.ime.settings.OneHandedMode
import org.sukey.ime.settings.SoundProfile
import kotlin.math.max
import kotlin.math.min

/**
 * Full offline touch keyboard view implementing the finalized Sogou-benchmark clean UX:
 * - Mist-Light & Graphite-Dark dual themes
 * - De-bloated top quick toolbar (Quick Control Drawer, Layout, OpenCC Simp/Trad, Cursor Edit Pad, Emoji, Symbols, Settings, Hide)
 * - 26-key full pinyin & English with 3-row swipe-up / long-press top numbers & symbols, dual comma/period flanking spacebar
 * - 9-key T9 pinyin with left scrollable syllable disambiguation rail & backspace unlock
 * - Expandable multi-row candidate grid & long-press floating candidate menu (delete single learned word / pin candidate)
 * - 9-category symbol & special-symbol + 7-category Emoji hub (kaomoji excluded, explicit "选完回键盘 / 锁定面板" toggle)
 * - Singleton capture-safe touch timer guard preventing orphaned backspace repeat loops
 */
class SuKeyKeyboardView(
  context: Context,
  private val feedbackController: KeyFeedbackController,
  private val dispatchIntent: (KeyIntent) -> Boolean,
) : FrameLayout(context) {

  private val mainHandler = Handler(Looper.getMainLooper())
  private var activeHoldRunnable: Runnable? = null
  private var activeRepeatRunnable: Runnable? = null
  private var activeLongPressRunnable: Runnable? = null
  private var popupDismissRunnable: Runnable? = null
  private var isPointerHeldDown: Boolean = false
  private var lastShiftTapMs: Long = 0L

  private var expandedCandidates: Boolean = false
  private var selectedSymbolCatId: String = "common"
  private var selectedEmojiCatId: String = "smileys"

  private var currentState: SessionViewState? = null
  private var currentPrefs: KeyboardPreferencesSnapshot? = null
  private var palette: SuKeyPalette = SuKeyThemePalette.MIST_LIGHT

  private val rootColumn = LinearLayout(context).apply {
    orientation = LinearLayout.VERTICAL
    layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
  }

  private val topBarContainer = FrameLayout(context).apply {
    layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
  }

  private val bodyContainer = FrameLayout(context).apply {
    layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
  }

  // Overlay 1: Key-press preview bubble (FrameLayout overlay avoids OEM BadTokenException)
  private val keyPopupBubble = TextView(context).apply {
    visibility = View.GONE
    gravity = Gravity.CENTER
    setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f)
    typeface = Typeface.DEFAULT_BOLD
    elevation = dp(10).toFloat()
  }

  // Overlay 2: Long-press candidate floating popover + click-away backdrop
  private val popoverBackdrop = View(context).apply {
    visibility = View.GONE
    setBackgroundColor(0x24000000)
    setOnClickListener { hideCandidatePopover() }
  }

  private val candidatePopoverCard = LinearLayout(context).apply {
    orientation = LinearLayout.VERTICAL
    visibility = View.GONE
    elevation = dp(14).toFloat()
    setPadding(dp(10), dp(9), dp(10), dp(9))
  }

  init {
    clipChildren = false
    clipToPadding = false
    rootColumn.addView(topBarContainer)
    rootColumn.addView(bodyContainer)
    addView(rootColumn)
    addView(
      popoverBackdrop,
      LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
    )
    addView(
      candidatePopoverCard,
      LayoutParams(dp(224), LayoutParams.WRAP_CONTENT),
    )
    addView(
      keyPopupBubble,
      LayoutParams(dp(50), dp(54)),
    )
  }

  fun cancelAllPendingTouchTimers() {
    isPointerHeldDown = false
    activeHoldRunnable?.let { mainHandler.removeCallbacks(it) }
    activeRepeatRunnable?.let { mainHandler.removeCallbacks(it) }
    activeLongPressRunnable?.let { mainHandler.removeCallbacks(it) }
    activeHoldRunnable = null
    activeRepeatRunnable = null
    activeLongPressRunnable = null
  }

  override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
    when (ev.actionMasked) {
      MotionEvent.ACTION_UP,
      MotionEvent.ACTION_CANCEL -> {
        cancelAllPendingTouchTimers()
      }
    }
    return super.dispatchTouchEvent(ev)
  }

  override fun onDetachedFromWindow() {
    cancelAllPendingTouchTimers()
    popupDismissRunnable?.let { mainHandler.removeCallbacks(it) }
    hideCandidatePopover()
    super.onDetachedFromWindow()
  }

  override fun onWindowVisibilityChanged(visibility: Int) {
    if (visibility != View.VISIBLE) {
      cancelAllPendingTouchTimers()
      hideCandidatePopover()
    }
    super.onWindowVisibilityChanged(visibility)
  }

  override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
    if (!hasWindowFocus) {
      cancelAllPendingTouchTimers()
    }
    super.onWindowFocusChanged(hasWindowFocus)
  }

  fun render(state: SessionViewState, prefs: KeyboardPreferencesSnapshot) {
    val prevEpoch = currentState?.editorEpoch
    if (prevEpoch != null && prevEpoch != state.editorEpoch) {
      cancelAllPendingTouchTimers()
      popupDismissRunnable?.let { mainHandler.removeCallbacks(it) }
      keyPopupBubble.visibility = View.GONE
      keyPopupBubble.text = ""
      hideCandidatePopover()
      expandedCandidates = false
    }
    if (state.rawInput.isEmpty()) {
      expandedCandidates = false
      hideCandidatePopover()
    }

    currentState = state
    currentPrefs = prefs
    palette = SuKeyThemePalette.resolve(context, prefs.themeMode)

    setBackgroundColor(palette.kbTray)
    val sideInset = when (prefs.oneHandedMode) {
      OneHandedMode.NONE -> 0
      OneHandedMode.LEFT -> dp(52)
      OneHandedMode.RIGHT -> dp(52)
    }
    val leftPad = if (prefs.oneHandedMode == OneHandedMode.RIGHT) sideInset else 0
    val rightPad = if (prefs.oneHandedMode == OneHandedMode.LEFT) sideInset else 0
    rootColumn.setPadding(leftPad, 0, rightPad, 0)

    contentDescription = "SuKey:${state.layoutMode.name}:${if (state.traditionalMode) "TRAD" else "SIMP"}"

    renderTopBar(state, prefs)
    renderBody(state, prefs)
  }

  private fun playFeedback(role: KeySoundRole, anchor: View? = this, isLongPress: Boolean = false) {
    val prefs = currentPrefs ?: return
    feedbackController.performFeedback(
      targetView = anchor ?: this,
      role = role,
      soundProfile = prefs.soundProfile,
      volumePercent = prefs.soundVolumePercent,
      hapticLevel = prefs.hapticLevel,
      isLongPress = isLongPress,
    )
  }

  private fun showKeyPreviewBubble(anchor: View, label: String) {
    val prefs = currentPrefs ?: return
    if (currentState?.scene == InputScene.PASSWORD || !prefs.keyPopupEnabled || label.isEmpty()) return
    val rootLoc = IntArray(2)
    val keyLoc = IntArray(2)
    getLocationInWindow(rootLoc)
    anchor.getLocationInWindow(keyLoc)

    keyPopupBubble.text = label
    keyPopupBubble.setTextColor(palette.keyText)
    keyPopupBubble.background = roundedRect(
      fill = palette.popupBg,
      cornerDp = 11f,
      strokeColor = palette.borderLine,
      strokeWidthPx = dp(1),
    )

    val bubbleW = max(dp(48), dp(22) + label.length * dp(14))
    val bubbleH = dp(52)
    val lp = keyPopupBubble.layoutParams as LayoutParams
    lp.width = bubbleW
    lp.height = bubbleH
    val centerX = (keyLoc[0] - rootLoc[0]) + anchor.width / 2
    lp.leftMargin = (centerX - bubbleW / 2).coerceIn(dp(4), max(dp(4), width - bubbleW - dp(4)))
    lp.topMargin = max(dp(2), (keyLoc[1] - rootLoc[1]) - bubbleH - dp(4))
    keyPopupBubble.layoutParams = lp
    keyPopupBubble.visibility = View.VISIBLE

    popupDismissRunnable?.let { mainHandler.removeCallbacks(it) }
    val dismiss = Runnable { keyPopupBubble.visibility = View.GONE }
    popupDismissRunnable = dismiss
    mainHandler.postDelayed(dismiss, 180L)
  }

  private fun hideCandidatePopover() {
    popoverBackdrop.visibility = View.GONE
    candidatePopoverCard.visibility = View.GONE
    candidatePopoverCard.removeAllViews()
  }

  private fun showCandidatePopover(anchor: View, cand: CandidateItem, state: SessionViewState) {
    playFeedback(KeySoundRole.FN, anchor, isLongPress = true)
    candidatePopoverCard.removeAllViews()
    candidatePopoverCard.background = roundedRect(
      fill = palette.popoverBg,
      cornerDp = 13f,
      strokeColor = palette.borderLine,
      strokeWidthPx = dp(1),
    )

    val titleRow = TextView(context).apply {
      text = if (cand.isUserPhrase) "“${cand.text}” · 本地词频" else "“${cand.text}” · 基础词库"
      setTextColor(palette.popoverText)
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
      typeface = Typeface.DEFAULT_BOLD
      setPadding(dp(4), dp(2), dp(4), dp(6))
    }
    candidatePopoverCard.addView(titleRow)

    if (cand.isUserPhrase && state.learningPermitted) {
      val delBtn = makePopoverActionButton(
        label = "删除该本地词条",
        bgColor = 0x42DC4437,
        textColor = 0xFFFFB4AB.toInt(),
      ) {
        playFeedback(KeySoundRole.FN, this)
        hideCandidatePopover()
        dispatchIntent(KeyIntent.DeleteLearnedCandidate(cand.index, state.editorEpoch))
      }
      candidatePopoverCard.addView(delBtn)
    } else if (!cand.isUserPhrase) {
      val hintView = TextView(context).apply {
        text = "系统预编译基础词条（不可直接删除）"
        setTextColor(0xCCFFFFFF.toInt())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
        setPadding(dp(6), dp(3), dp(6), dp(5))
      }
      candidatePopoverCard.addView(hintView)
    }

    if (state.learningPermitted && cand.index > 0) {
      val pinBtn = makePopoverActionButton(
        label = "置顶到首选（记入本地词频）",
        bgColor = 0x22FFFFFF,
        textColor = palette.popoverText,
      ) {
        playFeedback(KeySoundRole.COMMIT, this)
        hideCandidatePopover()
        dispatchIntent(KeyIntent.PinCandidate(cand.index, state.editorEpoch))
      }
      candidatePopoverCard.addView(pinBtn)
    }

    val cancelBtn = makePopoverActionButton(
      label = "取消",
      bgColor = 0x16FFFFFF,
      textColor = palette.popoverText,
    ) {
      hideCandidatePopover()
    }
    candidatePopoverCard.addView(cancelBtn)

    val rootLoc = IntArray(2)
    val aLoc = IntArray(2)
    getLocationInWindow(rootLoc)
    anchor.getLocationInWindow(aLoc)

    val cardW = dp(224)
    val lp = candidatePopoverCard.layoutParams as LayoutParams
    lp.width = cardW
    val anchorCenterX = (aLoc[0] - rootLoc[0]) + anchor.width / 2
    lp.leftMargin = (anchorCenterX - cardW / 2).coerceIn(dp(6), max(dp(6), width - cardW - dp(6)))
    lp.topMargin = max(dp(6), (aLoc[1] - rootLoc[1]) + anchor.height + dp(4))
    candidatePopoverCard.layoutParams = lp

    popoverBackdrop.visibility = View.VISIBLE
    candidatePopoverCard.visibility = View.VISIBLE
  }

  private fun makePopoverActionButton(
    label: String,
    bgColor: Int,
    textColor: Int,
    onClick: () -> Unit,
  ): TextView =
    TextView(context).apply {
      text = label
      setTextColor(textColor)
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
      typeface = Typeface.DEFAULT_BOLD
      setPadding(dp(10), dp(8), dp(10), dp(8))
      background = roundedRect(bgColor, 8f)
      val lp = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
      lp.topMargin = dp(4)
      layoutParams = lp
      setOnClickListener { onClick() }
    }

  // =========================================================
  // Top Bar: De-bloated Sogou Quick Toolbar vs Composing Strip
  // =========================================================
  private fun renderTopBar(state: SessionViewState, prefs: KeyboardPreferencesSnapshot) {
    topBarContainer.removeAllViews()
    topBarContainer.setBackgroundColor(palette.kbBar)

    val isComposing = (state.scene != InputScene.PASSWORD && state.subLayer == SubLayer.MAIN && state.rawInput.isNotEmpty())
    if (!isComposing) {
      val row = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, dp(42))
        setPadding(dp(6), 0, dp(6), 0)
      }

      row.addView(
        makeToolbarChip("☷", active = state.subLayer == SubLayer.QUICK_PANEL) {
          val next = if (state.subLayer == SubLayer.QUICK_PANEL) SubLayer.MAIN else SubLayer.QUICK_PANEL
          dispatchIntent(KeyIntent.SwitchSubLayer(next))
        }
      )
      val layoutLabel = if (state.preferredChineseLayout == LayoutMode.PINYIN_T9) "九键" else "26键"
      row.addView(
        makeToolbarChip(layoutLabel, active = false) {
          val next = if (state.preferredChineseLayout == LayoutMode.PINYIN_T9) LayoutMode.QWERTY_26 else LayoutMode.PINYIN_T9
          dispatchIntent(KeyIntent.SwitchLayout(next))
        }
      )
      row.addView(
        makeToolbarChip(if (state.traditionalMode) "繁" else "简", active = state.traditionalMode) {
          dispatchIntent(KeyIntent.ToggleTraditional)
        }
      )
      row.addView(
        makeToolbarChip("I 光标", active = state.subLayer == SubLayer.EDIT_PAD) {
          val next = if (state.subLayer == SubLayer.EDIT_PAD) SubLayer.MAIN else SubLayer.EDIT_PAD
          dispatchIntent(KeyIntent.SwitchSubLayer(next))
        }
      )
      row.addView(
        makeToolbarChip("😊", active = state.subLayer == SubLayer.EMOJI) {
          val next = if (state.subLayer == SubLayer.EMOJI) SubLayer.MAIN else SubLayer.EMOJI
          dispatchIntent(KeyIntent.SwitchSubLayer(next))
        }
      )
      row.addView(
        makeToolbarChip("符", active = state.subLayer == SubLayer.SYMBOLS) {
          val next = if (state.subLayer == SubLayer.SYMBOLS) SubLayer.MAIN else SubLayer.SYMBOLS
          dispatchIntent(KeyIntent.SwitchSubLayer(next))
        }
      )

      val spacer = View(context).apply {
        layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
      }
      row.addView(spacer)

      val statusBadge = TextView(context).apply {
        val isGuard = (state.scene == InputScene.PASSWORD)
        text = when {
          isGuard -> "凭据直通"
          state.scene == InputScene.NO_PERSONALIZED_LEARNING -> "无痕"
          !state.learningEnabled -> "纯净"
          state.traditionalMode -> "繁體"
          else -> "离线"
        }
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
        setTextColor(if (isGuard) palette.warnText else palette.textSecondary)
        setPadding(dp(7), dp(2), dp(7), dp(2))
        background = roundedRect(if (isGuard) palette.warnSoft else palette.kbTray, 99f)
      }
      row.addView(statusBadge)

      row.addView(
        makeToolbarChip("⚙", active = false) {
          dispatchIntent(KeyIntent.OpenSettings)
        }
      )
      row.addView(
        makeToolbarChip("⌄", active = false) {
          dispatchIntent(KeyIntent.HideKeyboard)
        }
      )

      topBarContainer.addView(row)
      return
    }

    // Active Composing Preedit + Candidate Strip
    val col = LinearLayout(context).apply {
      orientation = LinearLayout.VERTICAL
      layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
    }

    val preeditRow = LinearLayout(context).apply {
      orientation = LinearLayout.HORIZONTAL
      gravity = Gravity.CENTER_VERTICAL
      layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(23))
      setPadding(dp(10), dp(2), dp(8), 0)
    }
    val preeditTv = TextView(context).apply {
      text = state.preedit.ifEmpty { state.rawInput }
      setTextColor(palette.brand)
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
      typeface = Typeface.MONOSPACE
      maxLines = 1
      ellipsize = TextUtils.TruncateAt.START
      layoutParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
    }
    val hasLearned = state.candidates.any { it.isUserPhrase }
    val tipTv = TextView(context).apply {
      text = if (hasLearned) "长按“本地”词可删除" else "长按候选可置顶"
      setTextColor(palette.textMuted)
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
      setPadding(dp(4), 0, dp(6), 0)
    }
    val clearTv = TextView(context).apply {
      text = "清空 ×"
      setTextColor(palette.textSecondary)
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
      setPadding(dp(6), dp(1), dp(4), dp(1))
      setOnClickListener {
        playFeedback(KeySoundRole.FN, this)
        dispatchIntent(KeyIntent.ResetComposition)
      }
    }
    preeditRow.addView(preeditTv)
    preeditRow.addView(tipTv)
    preeditRow.addView(clearTv)

    val candRow = LinearLayout(context).apply {
      orientation = LinearLayout.HORIZONTAL
      gravity = Gravity.CENTER_VERTICAL
      layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(43))
    }
    val hScroll = HorizontalScrollView(context).apply {
      isHorizontalScrollBarEnabled = false
      layoutParams = LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
    }
    val candStrip = LinearLayout(context).apply {
      orientation = LinearLayout.HORIZONTAL
      gravity = Gravity.CENTER_VERTICAL
      setPadding(dp(6), dp(3), dp(6), dp(3))
    }
    state.candidates.take(16).forEachIndexed { idx, cand ->
      candStrip.addView(makeCandidateChip(cand, isPrimary = idx == 0, state = state, inGrid = false))
    }
    hScroll.addView(candStrip)

    val expandBtn = TextView(context).apply {
      text = if (expandedCandidates) "⌃" else "⌄"
      gravity = Gravity.CENTER
      setTextColor(palette.textSecondary)
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
      layoutParams = LinearLayout.LayoutParams(dp(40), LayoutParams.MATCH_PARENT)
      setOnClickListener {
        playFeedback(KeySoundRole.FN, this)
        hideCandidatePopover()
        expandedCandidates = !expandedCandidates
        render(state, prefs)
      }
    }

    candRow.addView(hScroll)
    candRow.addView(expandBtn)
    col.addView(preeditRow)
    col.addView(candRow)
    topBarContainer.addView(col)
  }

  private fun makeToolbarChip(label: String, active: Boolean, onClick: () -> Unit): TextView =
    TextView(context).apply {
      text = label
      gravity = Gravity.CENTER
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
      typeface = Typeface.DEFAULT_BOLD
      setTextColor(if (active) palette.brandText else palette.textSecondary)
      setPadding(dp(7), dp(4), dp(7), dp(4))
      if (active) {
        background = roundedRect(palette.brandSoft, 8f)
      }
      val lp = LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, dp(31))
      lp.marginEnd = dp(2)
      layoutParams = lp
      setOnClickListener {
        playFeedback(KeySoundRole.FN, this)
        hideCandidatePopover()
        onClick()
      }
    }

  @SuppressLint("ClickableViewAccessibility")
  private fun makeCandidateChip(
    cand: CandidateItem,
    isPrimary: Boolean,
    state: SessionViewState,
    inGrid: Boolean,
  ): View {
    val box = LinearLayout(context).apply {
      orientation = LinearLayout.HORIZONTAL
      gravity = Gravity.CENTER
      setPadding(dp(11), dp(6), dp(11), dp(6))
      background = when {
        isPrimary -> roundedRect(palette.candPrimaryBg, 9f)
        inGrid -> roundedRect(palette.keyBg, 8f)
        else -> null
      }
      val lp = LinearLayout.LayoutParams(
        if (inGrid) LayoutParams.MATCH_PARENT else LayoutParams.WRAP_CONTENT,
        LayoutParams.WRAP_CONTENT,
      )
      if (!inGrid) lp.marginEnd = dp(4)
      layoutParams = lp
    }

    val wordTv = TextView(context).apply {
      text = cand.text
      setTextColor(if (isPrimary) palette.candPrimaryText else palette.keyText)
      setTextSize(TypedValue.COMPLEX_UNIT_SP, if (inGrid) 15.5f else 16.5f)
      typeface = if (isPrimary) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
      maxLines = 1
      ellipsize = TextUtils.TruncateAt.END
    }
    box.addView(wordTv)

    if (cand.isUserPhrase) {
      val badge = TextView(context).apply {
        text = "本地"
        setTextColor(palette.brandText)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
        setPadding(dp(4), dp(1), dp(4), dp(1))
        background = roundedRect(palette.brandSoft, 4f)
        val lp = LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
        lp.marginStart = dp(4)
        layoutParams = lp
      }
      box.addView(badge)
    }

    var lpFired = false
    var armed = false
    box.setOnTouchListener { v, ev ->
      when (ev.actionMasked) {
        MotionEvent.ACTION_DOWN -> {
          cancelAllPendingTouchTimers()
          isPointerHeldDown = true
          lpFired = false
          armed = true
          val r = Runnable {
            activeLongPressRunnable = null
            if (isPointerHeldDown && armed) {
              lpFired = true
              showCandidatePopover(v, cand, state)
            }
          }
          activeLongPressRunnable = r
          mainHandler.postDelayed(r, 360L)
          true
        }
        MotionEvent.ACTION_UP -> {
          val shouldSelect = armed && !lpFired
          armed = false
          cancelAllPendingTouchTimers()
          if (shouldSelect) {
            hideCandidatePopover()
            expandedCandidates = false
            playFeedback(KeySoundRole.COMMIT, v)
            dispatchIntent(KeyIntent.SelectCandidate(cand.index, state.editorEpoch))
          }
          true
        }
        MotionEvent.ACTION_CANCEL -> {
          armed = false
          cancelAllPendingTouchTimers()
          true
        }
        else -> false
      }
    }
    return box
  }

  // =========================================================
  // Dynamic Body Switcher
  // =========================================================
  private fun renderBody(state: SessionViewState, prefs: KeyboardPreferencesSnapshot) {
    bodyContainer.removeAllViews()

    if (expandedCandidates && state.rawInput.isNotEmpty() && state.scene != InputScene.PASSWORD) {
      bodyContainer.addView(buildExpandedCandidatesPanel(state, prefs))
      return
    }

    val view = when {
      state.subLayer == SubLayer.QUICK_PANEL -> buildQuickControlDrawer(state, prefs)
      state.subLayer == SubLayer.EDIT_PAD -> buildCursorEditPad(state)
      state.subLayer == SubLayer.NUMBERS -> buildNumbersKeypad()
      state.subLayer == SubLayer.SYMBOLS -> buildUnifiedHubPanel(state, prefs, isEmoji = false)
      state.subLayer == SubLayer.EMOJI -> buildUnifiedHubPanel(state, prefs, isEmoji = true)
      state.layoutMode == LayoutMode.PINYIN_T9 && state.scene != InputScene.PASSWORD -> buildT9Keyboard(state)
      state.layoutMode == LayoutMode.ENGLISH || state.scene == InputScene.PASSWORD -> buildQwertyKeyboard(state, isEnglishOrCredential = true)
      else -> buildQwertyKeyboard(state, isEnglishOrCredential = false)
    }
    bodyContainer.addView(view)
  }

  private fun buildExpandedCandidatesPanel(
    state: SessionViewState,
    prefs: KeyboardPreferencesSnapshot,
  ): View {
    val wrap = LinearLayout(context).apply {
      orientation = LinearLayout.VERTICAL
      layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, dp(216))
    }

    val middle = LinearLayout(context).apply {
      orientation = LinearLayout.HORIZONTAL
      layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
    }

    if (state.layoutMode == LayoutMode.PINYIN_T9 && (state.syllableOptions.isNotEmpty() || state.lockedSyllables.isNotEmpty())) {
      middle.addView(buildT9SyllableRail(state, widthDp = 66))
    }

    val scroll = ScrollView(context).apply {
      layoutParams = LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
    }
    val grid = GridLayout(context).apply {
      columnCount = 3
      setPadding(dp(6), dp(6), dp(6), dp(6))
    }
    for (cand in state.candidates) {
      val cell = FrameLayout(context).apply {
        setPadding(dp(3), dp(3), dp(3), dp(3))
        val glp = GridLayout.LayoutParams(
          GridLayout.spec(GridLayout.UNDEFINED, 1f),
          GridLayout.spec(GridLayout.UNDEFINED, 1f),
        )
        glp.width = 0
        layoutParams = glp
      }
      cell.addView(makeCandidateChip(cand, isPrimary = cand.index == 0, state = state, inGrid = true))
      grid.addView(cell)
    }
    scroll.addView(grid)
    middle.addView(scroll)

    val foot = LinearLayout(context).apply {
      orientation = LinearLayout.HORIZONTAL
      setPadding(dp(6), dp(4), dp(6), dp(6))
      layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(44))
    }
    val backBtn = makeFnKeyButton("⌃ 返回键盘", weight = 2.4f) {
      expandedCandidates = false
      render(state, prefs)
    }
    val bsBtn = makeBackspaceKeyButton(weight = 1f)
    foot.addView(backBtn)
    foot.addView(bsBtn)

    wrap.addView(middle)
    wrap.addView(foot)
    return wrap
  }

  // =========================================================
  // 1. 26-Key Chinese / English (Swipe-Up + Long-Press + Golden Bottom Bar)
  // =========================================================
  private fun buildQwertyKeyboard(state: SessionViewState, isEnglishOrCredential: Boolean): View {
    val wrap = LinearLayout(context).apply {
      orientation = LinearLayout.VERTICAL
      setPadding(dp(4), dp(6), dp(4), dp(8))
      layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
    }

    val isUpper = isEnglishOrCredential &&
      (state.englishShift == EnglishShiftState.ONCE || state.englishShift == EnglishShiftState.CAPS)

    // Row 1 (10 keys)
    val row1 = makeKeyRow()
    for (spec in SymbolAndEmojiCatalog.QWERTY_ROW_1) {
      row1.addView(makeQwertyLetterKey(spec, isEnglishOrCredential, isUpper))
    }
    wrap.addView(row1)

    // Row 2 (9 keys, 5% centered inset)
    val row2 = makeKeyRow(horizontalPaddingDp = 16)
    for (spec in SymbolAndEmojiCatalog.QWERTY_ROW_2) {
      row2.addView(makeQwertyLetterKey(spec, isEnglishOrCredential, isUpper))
    }
    wrap.addView(row2)

    // Row 3 (Shift or Emoji/Apostrophe + Z..M + Backspace)
    val row3 = makeKeyRow()
    if (isEnglishOrCredential) {
      val shiftLabel = when (state.englishShift) {
        EnglishShiftState.CAPS -> "⇪"
        EnglishShiftState.ONCE -> "⇧"
        EnglishShiftState.LOWER -> "⇧"
      }
      val shiftBtn = makeFnKeyButton(shiftLabel, weight = 1.4f, highlight = state.englishShift != EnglishShiftState.LOWER) {
        val now = System.currentTimeMillis()
        val doubleTap = (state.englishShift == EnglishShiftState.ONCE && (now - lastShiftTapMs) < 350L)
        lastShiftTapMs = now
        dispatchIntent(KeyIntent.CycleEnglishShift(doubleTap))
      }
      row3.addView(shiftBtn)
    } else {
      val leftLabel = if (state.rawInput.isNotEmpty()) "分词'" else "😊"
      row3.addView(
        makeFnKeyButton(leftLabel, weight = 1.4f) {
          if (state.rawInput.isNotEmpty()) {
            dispatchIntent(KeyIntent.Character('\''))
          } else {
            dispatchIntent(KeyIntent.SwitchSubLayer(SubLayer.EMOJI))
          }
        }
      )
    }
    for (spec in SymbolAndEmojiCatalog.QWERTY_ROW_3) {
      row3.addView(makeQwertyLetterKey(spec, isEnglishOrCredential, isUpper))
    }
    row3.addView(makeBackspaceKeyButton(weight = 1.4f))
    wrap.addView(row3)

    // Row 4: Sogou Golden Bottom Bar: [符] [123] [，/,] [ 空格 (简/繁) ] [。/.] [中/英] [回车]
    val row4 = makeKeyRow()
    row4.addView(
      makeFnKeyButton("符", weight = 1.05f) {
        dispatchIntent(KeyIntent.SwitchSubLayer(SubLayer.SYMBOLS))
      }
    )
    row4.addView(
      makeFnKeyButton("123", weight = 1.1f) {
        dispatchIntent(KeyIntent.SwitchSubLayer(SubLayer.NUMBERS))
      }
    )
    val leftPunct = if (isEnglishOrCredential) ',' else '，'
    row4.addView(makeSimpleCharKeyButton(leftPunct.toString(), leftPunct, weight = 0.9f))

    val spaceText = when {
      state.scene == InputScene.PASSWORD -> "空格"
      isEnglishOrCredential -> "English"
      state.rawInput.isNotEmpty() -> "选首选"
      else -> if (state.traditionalMode) "素键 · 繁" else "素键 · 简"
    }
    row4.addView(
      makeSpaceKeyButton(spaceText, weight = 3.0f) {
        dispatchIntent(KeyIntent.Space)
      }
    )

    val rightPunct = if (isEnglishOrCredential) '.' else '。'
    row4.addView(makeSimpleCharKeyButton(rightPunct.toString(), rightPunct, weight = 0.9f))

    if (state.scene == InputScene.PASSWORD) {
      row4.addView(makeSimpleCharKeyButton("@", '@', weight = 1.05f))
    } else {
      val langText = if (isEnglishOrCredential) "中/英" else "中/英"
      row4.addView(
        makeFnKeyButton(langText, weight = 1.15f, highlight = !isEnglishOrCredential) {
          dispatchIntent(KeyIntent.ToggleChineseEnglish)
        }
      )
    }

    val enterText = if (state.rawInput.isNotEmpty()) "原串 ↵" else "回车 ↵"
    row4.addView(
      makeActionKeyButton(enterText, weight = 1.45f) {
        dispatchIntent(KeyIntent.Enter)
      }
    )
    wrap.addView(row4)
    return wrap
  }

  @SuppressLint("ClickableViewAccessibility")
  private fun makeQwertyLetterKey(
    spec: QwertyKeySpec,
    isEnglishOrCredential: Boolean,
    isUpper: Boolean,
  ): View {
    val mainDisplay = if (isEnglishOrCredential) {
      if (isUpper) spec.lower.uppercaseChar().toString() else spec.lower.toString()
    } else {
      spec.lower.uppercaseChar().toString()
    }
    val commitChar = if (isEnglishOrCredential && isUpper) spec.lower.uppercaseChar() else spec.lower

    val cell = FrameLayout(context).apply {
      background = roundedKeyDrawable(palette.keyBg)
      val lp = LinearLayout.LayoutParams(0, dp(45), 1f)
      lp.setMargins(dp(2), 0, dp(2), 0)
      layoutParams = lp
    }

    val subTv = TextView(context).apply {
      text = spec.topSymbol.toString()
      setTextColor(palette.keySubText)
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
      gravity = Gravity.TOP or Gravity.END
      setPadding(0, dp(2), dp(4), 0)
      layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
    }
    val mainTv = TextView(context).apply {
      text = mainDisplay
      setTextColor(palette.keyText)
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 17.5f)
      gravity = Gravity.CENTER
      layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
    }
    cell.addView(subTv)
    cell.addView(mainTv)

    var downY = 0f
    var altCommitted = false
    var activeTouch = false
    val swipeUpThresholdPx = dp(18).toFloat()

    val commitTop = {
      if (!altCommitted && activeTouch) {
        altCommitted = true
        activeLongPressRunnable?.let { mainHandler.removeCallbacks(it) }
        activeLongPressRunnable = null
        hideCandidatePopover()
        playFeedback(KeySoundRole.LETTER, cell, isLongPress = true)
        showKeyPreviewBubble(cell, spec.topSymbol.toString())
        dispatchIntent(KeyIntent.Character(spec.topSymbol))
      }
    }

    cell.setOnTouchListener { _, ev ->
      when (ev.actionMasked) {
        MotionEvent.ACTION_DOWN -> {
          cancelAllPendingTouchTimers()
          isPointerHeldDown = true
          activeTouch = true
          altCommitted = false
          downY = ev.rawY
          cell.background = roundedKeyDrawable(palette.keyBgActive)
          val lpRun = Runnable {
            activeLongPressRunnable = null
            if (isPointerHeldDown && activeTouch && !altCommitted) {
              commitTop()
            }
          }
          activeLongPressRunnable = lpRun
          mainHandler.postDelayed(lpRun, 350L)
          true
        }
        MotionEvent.ACTION_MOVE -> {
          if (activeTouch && !altCommitted && (ev.rawY - downY) <= -swipeUpThresholdPx) {
            commitTop()
          }
          true
        }
        MotionEvent.ACTION_UP -> {
          val shouldCommitNormal = activeTouch && !altCommitted
          activeTouch = false
          cancelAllPendingTouchTimers()
          cell.background = roundedKeyDrawable(palette.keyBg)
          if (shouldCommitNormal) {
            hideCandidatePopover()
            playFeedback(KeySoundRole.LETTER, cell)
            showKeyPreviewBubble(cell, mainDisplay)
            dispatchIntent(KeyIntent.Character(commitChar))
          }
          true
        }
        MotionEvent.ACTION_CANCEL -> {
          activeTouch = false
          cancelAllPendingTouchTimers()
          cell.background = roundedKeyDrawable(palette.keyBg)
          true
        }
        else -> false
      }
    }
    return cell
  }

  // =========================================================
  // 2. 9-Key Pinyin Layout (Left Syllable Disambiguation Rail + 3x3 + Right Rail)
  // =========================================================
  private fun buildT9Keyboard(state: SessionViewState): View {
    val wrap = LinearLayout(context).apply {
      orientation = LinearLayout.VERTICAL
      setPadding(dp(4), dp(6), dp(4), dp(8))
      layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
    }

    val upper = LinearLayout(context).apply {
      orientation = LinearLayout.HORIZONTAL
      layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(158))
    }

    // Left vertical rail
    upper.addView(buildT9SyllableRail(state, widthDp = 64))

    // Center 3x3 T9 Matrix
    val centerCol = LinearLayout(context).apply {
      orientation = LinearLayout.VERTICAL
      layoutParams = LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
    }
    for (r in 0 until 3) {
      val row = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
      }
      for (c in 0 until 3) {
        val spec = SymbolAndEmojiCatalog.T9_KEYS[r * 3 + c]
        row.addView(makeT9DigitKey(spec, isComposing = state.rawInput.isNotEmpty()))
      }
      centerCol.addView(row)
    }
    upper.addView(centerCol)

    // Right vertical rail: Backspace, Clear/顿号, 中/英
    val rightCol = LinearLayout(context).apply {
      orientation = LinearLayout.VERTICAL
      layoutParams = LinearLayout.LayoutParams(dp(64), LayoutParams.MATCH_PARENT)
    }
    rightCol.addView(makeVerticalColumnBackspaceButton())
    rightCol.addView(
      makeVerticalColumnFnButton(if (state.rawInput.isNotEmpty()) "重输" else "、") {
        if (state.rawInput.isNotEmpty()) {
          dispatchIntent(KeyIntent.ResetComposition)
        } else {
          dispatchIntent(KeyIntent.Character('、'))
        }
      }
    )
    rightCol.addView(
      makeVerticalColumnFnButton("中/英", highlight = true) {
        dispatchIntent(KeyIntent.ToggleChineseEnglish)
      }
    )
    upper.addView(rightCol)
    wrap.addView(upper)

    // Bottom Row
    val bottom = makeKeyRow()
    bottom.setPadding(0, dp(5), 0, 0)
    bottom.addView(
      makeFnKeyButton("符", weight = 1.05f) {
        dispatchIntent(KeyIntent.SwitchSubLayer(SubLayer.SYMBOLS))
      }
    )
    bottom.addView(
      makeFnKeyButton("123", weight = 1.05f) {
        dispatchIntent(KeyIntent.SwitchSubLayer(SubLayer.NUMBERS))
      }
    )
    val spaceLabel = if (state.rawInput.isNotEmpty()) {
      "空格选首选"
    } else if (state.traditionalMode) {
      "素键 · 九键繁"
    } else {
      "素键 · 九键简"
    }
    bottom.addView(
      makeSpaceKeyButton(spaceLabel, weight = 3.0f) {
        dispatchIntent(KeyIntent.Space)
      }
    )
    bottom.addView(
      makeFnKeyButton("😊", weight = 1.0f) {
        dispatchIntent(KeyIntent.SwitchSubLayer(SubLayer.EMOJI))
      }
    )
    bottom.addView(
      makeActionKeyButton("回车 ↵", weight = 1.4f) {
        dispatchIntent(KeyIntent.Enter)
      }
    )
    wrap.addView(bottom)
    return wrap
  }

  private fun buildT9SyllableRail(state: SessionViewState, widthDp: Int): View {
    val scroll = ScrollView(context).apply {
      isVerticalScrollBarEnabled = false
      background = roundedKeyDrawable(palette.keyFnBg)
      val lp = LinearLayout.LayoutParams(dp(widthDp), LayoutParams.MATCH_PARENT)
      lp.marginEnd = dp(3)
      layoutParams = lp
    }
    val col = LinearLayout(context).apply {
      orientation = LinearLayout.VERTICAL
      setPadding(dp(4), dp(4), dp(4), dp(4))
    }

    if (state.rawInput.isNotEmpty()) {
      for (locked in state.lockedSyllables) {
        val btn = TextView(context).apply {
          text = "$locked ✓"
          gravity = Gravity.CENTER
          setTextColor(0xFFFFFFFF.toInt())
          setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
          typeface = Typeface.DEFAULT_BOLD
          background = roundedRect(palette.brand, 7f)
          val lp = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(34))
          lp.bottomMargin = dp(4)
          layoutParams = lp
          setOnClickListener {
            playFeedback(KeySoundRole.FN, this)
            dispatchIntent(KeyIntent.Backspace)
          }
        }
        col.addView(btn)
      }
      for (syl in state.syllableOptions) {
        val btn = TextView(context).apply {
          text = syl
          gravity = Gravity.CENTER
          setTextColor(palette.keyText)
          setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
          typeface = Typeface.DEFAULT_BOLD
          val lp = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(34))
          lp.bottomMargin = dp(3)
          layoutParams = lp
          setOnClickListener {
            playFeedback(KeySoundRole.FN, this)
            dispatchIntent(KeyIntent.LockT9Syllable(syl))
          }
        }
        col.addView(btn)
      }
    } else {
      for (punct in SymbolAndEmojiCatalog.T9_IDLE_RAIL_PUNCTUATION) {
        val btn = TextView(context).apply {
          text = punct
          gravity = Gravity.CENTER
          setTextColor(palette.keyText)
          setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
          val lp = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(34))
          lp.bottomMargin = dp(3)
          layoutParams = lp
          setOnClickListener {
            playFeedback(KeySoundRole.LETTER, this)
            dispatchIntent(KeyIntent.CommitSymbol(punct))
          }
        }
        col.addView(btn)
      }
    }

    scroll.addView(col)
    return scroll
  }

  private fun makeT9DigitKey(spec: T9KeySpec, isComposing: Boolean): View {
    val box = LinearLayout(context).apply {
      orientation = LinearLayout.VERTICAL
      gravity = Gravity.CENTER
      background = roundedKeyDrawable(palette.keyBg)
      val lp = LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
      lp.setMargins(dp(2), dp(2), dp(2), dp(2))
      layoutParams = lp
    }
    val mainLabel = if (isComposing) spec.composeLabel else spec.idleLabel
    val mainTv = TextView(context).apply {
      text = mainLabel
      setTextColor(palette.keyText)
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f)
      typeface = Typeface.DEFAULT_BOLD
      gravity = Gravity.CENTER
    }
    val subTv = TextView(context).apply {
      text = spec.subLabel
      setTextColor(palette.keySubText)
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
      gravity = Gravity.CENTER
    }
    box.addView(mainTv)
    box.addView(subTv)
    box.setOnClickListener {
      hideCandidatePopover()
      playFeedback(KeySoundRole.LETTER, box)
      showKeyPreviewBubble(box, mainLabel)
      dispatchIntent(KeyIntent.Character(spec.digit))
    }
    return box
  }

  // =========================================================
  // 3. Numbers 123 Keypad
  // =========================================================
  private fun buildNumbersKeypad(): View {
    val wrap = LinearLayout(context).apply {
      orientation = LinearLayout.VERTICAL
      setPadding(dp(4), dp(6), dp(4), dp(8))
      layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
    }

    val upper = LinearLayout(context).apply {
      orientation = LinearLayout.HORIZONTAL
      layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(158))
    }

    val leftCol = LinearLayout(context).apply {
      orientation = LinearLayout.VERTICAL
      layoutParams = LinearLayout.LayoutParams(dp(62), LayoutParams.MATCH_PARENT)
    }
    for (ch in listOf('+', '-', ':', '!')) {
      leftCol.addView(
        makeVerticalColumnFnButton(ch.toString()) {
          dispatchIntent(KeyIntent.Character(ch))
        }
      )
    }
    upper.addView(leftCol)

    val centerCol = LinearLayout(context).apply {
      orientation = LinearLayout.VERTICAL
      layoutParams = LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
    }
    val digits = listOf('1', '2', '3', '4', '5', '6', '7', '8', '9')
    for (r in 0 until 3) {
      val row = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
      }
      for (c in 0 until 3) {
        val d = digits[r * 3 + c]
        val btn = TextView(context).apply {
          text = d.toString()
          gravity = Gravity.CENTER
          setTextColor(palette.keyText)
          setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
          typeface = Typeface.DEFAULT_BOLD
          background = roundedKeyDrawable(palette.keyBg)
          val lp = LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
          lp.setMargins(dp(2), dp(2), dp(2), dp(2))
          layoutParams = lp
          setOnClickListener {
            playFeedback(KeySoundRole.LETTER, this)
            showKeyPreviewBubble(this, d.toString())
            dispatchIntent(KeyIntent.Character(d))
          }
        }
        row.addView(btn)
      }
      centerCol.addView(row)
    }
    upper.addView(centerCol)

    val rightCol = LinearLayout(context).apply {
      orientation = LinearLayout.VERTICAL
      layoutParams = LinearLayout.LayoutParams(dp(64), LayoutParams.MATCH_PARENT)
    }
    rightCol.addView(makeVerticalColumnBackspaceButton())
    rightCol.addView(
      makeVerticalColumnFnButton("空格") {
        dispatchIntent(KeyIntent.Space)
      }
    )
    rightCol.addView(
      makeVerticalColumnFnButton("符") {
        dispatchIntent(KeyIntent.SwitchSubLayer(SubLayer.SYMBOLS))
      }
    )
    upper.addView(rightCol)
    wrap.addView(upper)

    val bottom = makeKeyRow()
    bottom.setPadding(0, dp(5), 0, 0)
    bottom.addView(
      makeFnKeyButton("← 返回", weight = 1.4f) {
        dispatchIntent(KeyIntent.SwitchSubLayer(SubLayer.MAIN))
      }
    )
    bottom.addView(makeSimpleCharKeyButton(".", '.', weight = 1.0f))
    bottom.addView(makeSimpleCharKeyButton("0", '0', weight = 2.0f))
    bottom.addView(makeSimpleCharKeyButton("@", '@', weight = 1.0f))
    bottom.addView(
      makeActionKeyButton("回车 ↵", weight = 1.4f) {
        dispatchIntent(KeyIntent.Enter)
      }
    )
    wrap.addView(bottom)
    return wrap
  }

  // =========================================================
  // 4. Unified 9-Category Symbol & 7-Category Emoji Hub (No Kaomoji)
  // =========================================================
  private fun buildUnifiedHubPanel(
    state: SessionViewState,
    prefs: KeyboardPreferencesSnapshot,
    isEmoji: Boolean,
  ): View {
    val wrap = LinearLayout(context).apply {
      orientation = LinearLayout.VERTICAL
      setPadding(dp(4), dp(5), dp(4), dp(7))
      layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, dp(216))
    }

    val upper = LinearLayout(context).apply {
      orientation = LinearLayout.HORIZONTAL
      layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
    }

    val catalog = if (isEmoji) {
      SymbolAndEmojiCatalog.buildEmojiCategories(prefs.recentEmojis)
    } else {
      SymbolAndEmojiCatalog.SYMBOL_CATEGORIES
    }
    val activeCatId = if (isEmoji) selectedEmojiCatId else selectedSymbolCatId
    val activeCat = catalog.firstOrNull { it.id == activeCatId } ?: catalog.first()

    // Left vertical category sidebar
    val catScroll = ScrollView(context).apply {
      isVerticalScrollBarEnabled = false
      background = roundedKeyDrawable(palette.keyFnBg)
      val lp = LinearLayout.LayoutParams(dp(76), LayoutParams.MATCH_PARENT)
      lp.marginEnd = dp(5)
      layoutParams = lp
    }
    val catCol = LinearLayout(context).apply {
      orientation = LinearLayout.VERTICAL
      setPadding(dp(4), dp(4), dp(4), dp(4))
    }
    for (cat in catalog) {
      val selected = (cat.id == activeCat.id)
      val btn = TextView(context).apply {
        text = cat.label
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        setTextColor(if (selected) palette.brand else palette.textSecondary)
        if (selected) {
          background = roundedRect(palette.keyBg, 6f)
        }
        val lp = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(33))
        lp.bottomMargin = dp(3)
        layoutParams = lp
        setOnClickListener {
          playFeedback(KeySoundRole.FN, this)
          if (isEmoji) selectedEmojiCatId = cat.id else selectedSymbolCatId = cat.id
          render(state, prefs)
        }
      }
      catCol.addView(btn)
    }
    catScroll.addView(catCol)
    upper.addView(catScroll)

    // Right symbol / emoji grid
    val gridScroll = ScrollView(context).apply {
      layoutParams = LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
    }
    val cols = if (isEmoji) 6 else 5
    val grid = GridLayout(context).apply {
      columnCount = cols
    }
    for (item in activeCat.items) {
      val keyTv = TextView(context).apply {
        text = item
        gravity = Gravity.CENTER
        setTextColor(palette.keyText)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, if (isEmoji) 20f else 16f)
        background = roundedKeyDrawable(palette.keyBg)
        val glp = GridLayout.LayoutParams(
          GridLayout.spec(GridLayout.UNDEFINED, 1f),
          GridLayout.spec(GridLayout.UNDEFINED, 1f),
        )
        glp.width = 0
        glp.height = dp(39)
        glp.setMargins(dp(2), dp(2), dp(2), dp(2))
        layoutParams = glp
        setOnClickListener {
          playFeedback(KeySoundRole.LETTER, this)
          dispatchIntent(KeyIntent.CommitSymbol(item, fromEmoji = isEmoji))
        }
      }
      grid.addView(keyTv)
    }
    gridScroll.addView(grid)
    upper.addView(gridScroll)
    wrap.addView(upper)

    // Bottom bar: [← 返回] | [符 符号] | [😊 Emoji] | [↩ 选完回键盘 / 🔒 锁定面板  OR  空格] | [⌫]
    val foot = makeKeyRow()
    foot.setPadding(0, dp(5), 0, 0)
    foot.addView(
      makeFnKeyButton("← 返回", weight = 1.2f) {
        dispatchIntent(KeyIntent.SwitchSubLayer(SubLayer.MAIN))
      }
    )
    foot.addView(
      makeFnKeyButton("符 符号", weight = 1.15f, highlight = !isEmoji) {
        dispatchIntent(KeyIntent.SwitchSubLayer(SubLayer.SYMBOLS))
      }
    )
    foot.addView(
      makeFnKeyButton("😊 Emoji", weight = 1.2f, highlight = isEmoji) {
        dispatchIntent(KeyIntent.SwitchSubLayer(SubLayer.EMOJI))
      }
    )
    if (!isEmoji) {
      val lockLabel = if (state.symbolPanelLocked) "🔒 锁定面板" else "↩ 选完回键盘"
      foot.addView(
        makeFnKeyButton(lockLabel, weight = 1.55f, highlight = state.symbolPanelLocked) {
          dispatchIntent(KeyIntent.SetSymbolPanelLocked(!state.symbolPanelLocked))
        }
      )
    } else {
      foot.addView(
        makeFnKeyButton("空格", weight = 1.55f) {
          dispatchIntent(KeyIntent.Space)
        }
      )
    }
    foot.addView(makeBackspaceKeyButton(weight = 1.0f))
    wrap.addView(foot)
    return wrap
  }

  // =========================================================
  // 5. Quick Control Grid Drawer [☷] & Cursor Edit Pad [I]
  // =========================================================
  private fun buildQuickControlDrawer(
    state: SessionViewState,
    prefs: KeyboardPreferencesSnapshot,
  ): View {
    val wrap = LinearLayout(context).apply {
      orientation = LinearLayout.VERTICAL
      setPadding(dp(6), dp(6), dp(6), dp(8))
      layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, dp(216))
    }

    val soundLabel = when (prefs.soundProfile) {
      SoundProfile.OFF -> "音效:静音"
      SoundProfile.CRISP -> "音效:清脆"
      SoundProfile.WARM -> "音效:温润"
      SoundProfile.MECH -> "音效:机械"
    }
    val hapticLabel = when (prefs.hapticLevel) {
      HapticLevel.OFF -> "振动:关"
      HapticLevel.LIGHT -> "振动:轻柔"
      HapticLevel.MEDIUM -> "振动:适中"
      HapticLevel.STRONG -> "振动:清脆"
    }
    val oneHandLabel = when (prefs.oneHandedMode) {
      OneHandedMode.NONE -> "单手:关闭"
      OneHandedMode.LEFT -> "单手:靠左"
      OneHandedMode.RIGHT -> "单手:靠右"
    }

    data class QuickTile(val title: String, val active: Boolean, val action: () -> Unit)
    val tiles = listOf(
      QuickTile(
        title = if (state.preferredChineseLayout == LayoutMode.PINYIN_T9) "布局:九键" else "布局:26键",
        active = true,
        action = {
          val next = if (state.preferredChineseLayout == LayoutMode.PINYIN_T9) LayoutMode.QWERTY_26 else LayoutMode.PINYIN_T9
          dispatchIntent(KeyIntent.SwitchLayout(next))
        },
      ),
      QuickTile(
        title = if (state.traditionalMode) "简繁:繁體" else "简繁:简体",
        active = state.traditionalMode,
        action = { dispatchIntent(KeyIntent.ToggleTraditional) },
      ),
      QuickTile(
        title = soundLabel,
        active = prefs.soundProfile != SoundProfile.OFF,
        action = { dispatchIntent(KeyIntent.CycleSoundProfile) },
      ),
      QuickTile(
        title = hapticLabel,
        active = prefs.hapticLevel != HapticLevel.OFF,
        action = { dispatchIntent(KeyIntent.CycleHapticLevel) },
      ),
      QuickTile(
        title = if (palette.isDark) "主题:石墨" else "主题:雾白",
        active = palette.isDark,
        action = { dispatchIntent(KeyIntent.ToggleDarkLightTheme) },
      ),
      QuickTile(
        title = oneHandLabel,
        active = prefs.oneHandedMode != OneHandedMode.NONE,
        action = { dispatchIntent(KeyIntent.CycleOneHandedMode) },
      ),
      QuickTile(
        title = "I 光标编辑",
        active = false,
        action = { dispatchIntent(KeyIntent.SwitchSubLayer(SubLayer.EDIT_PAD)) },
      ),
      QuickTile(
        title = "⚙ 全部设置",
        active = false,
        action = { dispatchIntent(KeyIntent.OpenSettings) },
      ),
    )

    for (r in 0 until 2) {
      val row = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
      }
      for (c in 0 until 4) {
        val tile = tiles[r * 4 + c]
        val tv = TextView(context).apply {
          text = tile.title
          gravity = Gravity.CENTER
          setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
          typeface = Typeface.DEFAULT_BOLD
          setTextColor(if (tile.active) palette.brandText else palette.keyText)
          background = roundedKeyDrawable(if (tile.active) palette.brandSoft else palette.keyBg)
          val lp = LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
          lp.setMargins(dp(3), dp(3), dp(3), dp(3))
          layoutParams = lp
          setOnClickListener {
            tile.action()
            playFeedback(KeySoundRole.FN, this)
          }
        }
        row.addView(tv)
      }
      wrap.addView(row)
    }

    val backRow = makeKeyRow()
    backRow.setPadding(0, dp(4), 0, 0)
    backRow.addView(
      makeFnKeyButton("← 收起面板返回打字", weight = 1f) {
        dispatchIntent(KeyIntent.SwitchSubLayer(SubLayer.MAIN))
      }
    )
    wrap.addView(backRow)
    return wrap
  }

  private fun buildCursorEditPad(state: SessionViewState): View {
    val wrap = LinearLayout(context).apply {
      orientation = LinearLayout.HORIZONTAL
      setPadding(dp(5), dp(6), dp(5), dp(8))
      layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, dp(216))
    }

    val dpadCol = LinearLayout(context).apply {
      orientation = LinearLayout.VERTICAL
      layoutParams = LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1.35f)
    }

    val dpadSpec = listOf(
      listOf(
        "行首" to { dispatchIntent(KeyIntent.JumpCursorEdge(toStart = true)) },
        "← 左移" to { dispatchIntent(KeyIntent.MoveCursor(-1)) },
        "行尾" to { dispatchIntent(KeyIntent.JumpCursorEdge(toStart = false)) },
      ),
      listOf(
        "清空框" to { dispatchIntent(KeyIntent.ClearCurrentField) },
        "返回" to { dispatchIntent(KeyIntent.SwitchSubLayer(SubLayer.MAIN)) },
        "右移 →" to { dispatchIntent(KeyIntent.MoveCursor(1)) },
      ),
    )

    for (rowItems in dpadSpec) {
      val row = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
      }
      for ((label, act) in rowItems) {
        val btn = TextView(context).apply {
          text = label
          gravity = Gravity.CENTER
          setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
          typeface = Typeface.DEFAULT_BOLD
          setTextColor(palette.keyText)
          background = roundedKeyDrawable(if (label.contains("移")) palette.keyBg else palette.keyFnBg)
          val lp = LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
          lp.setMargins(dp(2), dp(2), dp(2), dp(2))
          layoutParams = lp
          setOnClickListener {
            playFeedback(KeySoundRole.FN, this)
            act()
          }
        }
        row.addView(btn)
      }
      dpadCol.addView(row)
    }

    val bottomDpad = LinearLayout(context).apply {
      orientation = LinearLayout.HORIZONTAL
      layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
    }
    bottomDpad.addView(
      makeVerticalColumnFnButton("空格", weightInRow = 1.4f) {
        dispatchIntent(KeyIntent.Space)
      }
    )
    bottomDpad.addView(makeBackspaceKeyButton(weight = 1f, matchParentHeight = true))
    dpadCol.addView(bottomDpad)
    wrap.addView(dpadCol)

    val actionsCol = LinearLayout(context).apply {
      orientation = LinearLayout.VERTICAL
      val lp = LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
      lp.marginStart = dp(5)
      layoutParams = lp
    }
    val isCredentialField = (state.scene == InputScene.PASSWORD)
    actionsCol.addView(
      makeVerticalColumnFnButton(if (isCredentialField) "凭据禁复制" else "复制全文") {
        if (!isCredentialField) dispatchIntent(KeyIntent.CopyAll)
      }
    )
    actionsCol.addView(
      makeVerticalColumnFnButton(if (isCredentialField) "凭据禁剪贴" else "粘贴剪贴板") {
        if (!isCredentialField) dispatchIntent(KeyIntent.PasteClipboard)
      }
    )
    val returnBtn = TextView(context).apply {
      text = "← 返回键盘"
      gravity = Gravity.CENTER
      setTextColor(palette.keyActionText)
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
      typeface = Typeface.DEFAULT_BOLD
      background = roundedKeyDrawable(palette.keyActionBg)
      val lp = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
      lp.setMargins(dp(2), dp(2), dp(2), dp(2))
      layoutParams = lp
      setOnClickListener {
        playFeedback(KeySoundRole.FN, this)
        dispatchIntent(KeyIntent.SwitchSubLayer(SubLayer.MAIN))
      }
    }
    actionsCol.addView(returnBtn)
    wrap.addView(actionsCol)
    return wrap
  }

  // =========================================================
  // Shared Keycap Builders & Backspace Repeat Protection
  // =========================================================
  private fun makeKeyRow(horizontalPaddingDp: Int = 0): LinearLayout =
    LinearLayout(context).apply {
      orientation = LinearLayout.HORIZONTAL
      setPadding(dp(horizontalPaddingDp), dp(3), dp(horizontalPaddingDp), dp(3))
      layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
    }

  private fun makeSimpleCharKeyButton(label: String, ch: Char, weight: Float): View =
    TextView(context).apply {
      text = label
      gravity = Gravity.CENTER
      setTextColor(palette.keyText)
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
      background = roundedKeyDrawable(palette.keyBg)
      val lp = LinearLayout.LayoutParams(0, dp(45), weight)
      lp.setMargins(dp(2), 0, dp(2), 0)
      layoutParams = lp
      setOnClickListener {
        hideCandidatePopover()
        playFeedback(KeySoundRole.LETTER, this)
        showKeyPreviewBubble(this, label)
        dispatchIntent(KeyIntent.Character(ch))
      }
    }

  private fun makeFnKeyButton(
    label: String,
    weight: Float,
    highlight: Boolean = false,
    onClick: () -> Unit,
  ): View =
    TextView(context).apply {
      text = label
      gravity = Gravity.CENTER
      setTextColor(if (highlight) palette.brandText else palette.keyText)
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
      typeface = Typeface.DEFAULT_BOLD
      background = roundedKeyDrawable(if (highlight) palette.brandSoft else palette.keyFnBg)
      val lp = LinearLayout.LayoutParams(0, dp(45), weight)
      lp.setMargins(dp(2), 0, dp(2), 0)
      layoutParams = lp
      setOnClickListener {
        hideCandidatePopover()
        playFeedback(KeySoundRole.FN, this)
        onClick()
      }
    }

  private fun makeSpaceKeyButton(label: String, weight: Float, onClick: () -> Unit): View =
    TextView(context).apply {
      text = label
      gravity = Gravity.CENTER
      setTextColor(palette.textSecondary)
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
      typeface = Typeface.DEFAULT_BOLD
      background = roundedKeyDrawable(palette.keyBg)
      val lp = LinearLayout.LayoutParams(0, dp(45), weight)
      lp.setMargins(dp(2), 0, dp(2), 0)
      layoutParams = lp
      setOnClickListener {
        hideCandidatePopover()
        playFeedback(KeySoundRole.COMMIT, this)
        onClick()
      }
    }

  private fun makeActionKeyButton(label: String, weight: Float, onClick: () -> Unit): View =
    TextView(context).apply {
      text = label
      gravity = Gravity.CENTER
      setTextColor(palette.keyActionText)
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
      typeface = Typeface.DEFAULT_BOLD
      background = roundedKeyDrawable(palette.keyActionBg)
      val lp = LinearLayout.LayoutParams(0, dp(45), weight)
      lp.setMargins(dp(2), 0, dp(2), 0)
      layoutParams = lp
      setOnClickListener {
        hideCandidatePopover()
        playFeedback(KeySoundRole.COMMIT, this)
        onClick()
      }
    }

  private fun makeVerticalColumnFnButton(
    label: String,
    highlight: Boolean = false,
    weightInRow: Float? = null,
    onClick: () -> Unit,
  ): View =
    TextView(context).apply {
      text = label
      gravity = Gravity.CENTER
      setTextColor(if (highlight) palette.brand else palette.keyText)
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
      typeface = Typeface.DEFAULT_BOLD
      background = roundedKeyDrawable(palette.keyFnBg)
      val lp = if (weightInRow != null) {
        LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, weightInRow)
      } else {
        LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
      }
      lp.setMargins(dp(2), dp(2), dp(2), dp(2))
      layoutParams = lp
      setOnClickListener {
        hideCandidatePopover()
        playFeedback(KeySoundRole.FN, this)
        onClick()
      }
    }

  private fun makeVerticalColumnBackspaceButton(): View =
    makeBackspaceKeyButton(weight = 1f, verticalColumn = true)

  @SuppressLint("ClickableViewAccessibility")
  private fun makeBackspaceKeyButton(
    weight: Float,
    verticalColumn: Boolean = false,
    matchParentHeight: Boolean = false,
  ): View =
    TextView(context).apply {
      text = "⌫"
      contentDescription = "退格"
      gravity = Gravity.CENTER
      setTextColor(palette.keyText)
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
      typeface = Typeface.DEFAULT_BOLD
      background = roundedKeyDrawable(palette.keyFnBg)
      val lp = when {
        verticalColumn -> LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
        matchParentHeight -> LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, weight)
        else -> LinearLayout.LayoutParams(0, dp(45), weight)
      }
      lp.setMargins(dp(2), if (verticalColumn || matchParentHeight) dp(2) else 0, dp(2), if (verticalColumn || matchParentHeight) dp(2) else 0)
      layoutParams = lp

      setOnTouchListener { v, ev ->
        when (ev.actionMasked) {
          MotionEvent.ACTION_DOWN -> {
            // Kill any previous hold/repeat callbacks BEFORE dispatching intent (which may re-render views!)
            cancelAllPendingTouchTimers()
            isPointerHeldDown = true
            v.background = roundedKeyDrawable(palette.keyFnActive)
            hideCandidatePopover()
            playFeedback(KeySoundRole.FN, this@SuKeyKeyboardView)
            val deletedFirst = dispatchIntent(KeyIntent.Backspace)
            if (deletedFirst && isPointerHeldDown) {
              val holdRun = Runnable {
                activeHoldRunnable = null
                if (!isPointerHeldDown) {
                  cancelAllPendingTouchTimers()
                  return@Runnable
                }
                val repeatRun = object : Runnable {
                  override fun run() {
                    if (!isPointerHeldDown) {
                      cancelAllPendingTouchTimers()
                      return
                    }
                    playFeedback(KeySoundRole.FN, this@SuKeyKeyboardView)
                    val stillDeleting = dispatchIntent(KeyIntent.Backspace)
                    if (stillDeleting && isPointerHeldDown) {
                      mainHandler.postDelayed(this, 88L)
                    } else {
                      cancelAllPendingTouchTimers()
                    }
                  }
                }
                activeRepeatRunnable = repeatRun
                mainHandler.post(repeatRun)
              }
              activeHoldRunnable = holdRun
              mainHandler.postDelayed(holdRun, 420L)
            }
            true
          }
          MotionEvent.ACTION_UP,
          MotionEvent.ACTION_CANCEL -> {
            cancelAllPendingTouchTimers()
            v.background = roundedKeyDrawable(palette.keyFnBg)
            true
          }
          else -> false
        }
      }
    }

  private fun roundedKeyDrawable(fillColor: Int): GradientDrawable =
    GradientDrawable().apply {
      shape = GradientDrawable.RECTANGLE
      cornerRadius = dp(8).toFloat()
      setColor(fillColor)
      setStroke(1, palette.kbBarBorder)
    }

  private fun roundedRect(
    fill: Int,
    cornerDp: Float,
    strokeColor: Int = 0,
    strokeWidthPx: Int = 0,
  ): GradientDrawable =
    GradientDrawable().apply {
      shape = GradientDrawable.RECTANGLE
      cornerRadius = dpFloat(cornerDp)
      setColor(fill)
      if (strokeWidthPx > 0) {
        setStroke(strokeWidthPx, strokeColor)
      }
    }

  private fun dp(value: Int): Int =
    TypedValue.applyDimension(
      TypedValue.COMPLEX_UNIT_DIP,
      value.toFloat(),
      resources.displayMetrics,
    ).toInt()

  private fun dpFloat(value: Float): Float =
    TypedValue.applyDimension(
      TypedValue.COMPLEX_UNIT_DIP,
      value,
      resources.displayMetrics,
    )
}
