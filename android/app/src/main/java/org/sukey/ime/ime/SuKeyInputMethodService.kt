// SPDX-License-Identifier: GPL-3.0-only
package org.sukey.ime.ime

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.inputmethodservice.InputMethodService
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import org.sukey.ime.engine.InputEngine
import org.sukey.ime.engine.RimeInputEngine
import org.sukey.ime.keyboard.KeyIntent
import org.sukey.ime.keyboard.KeyboardPreferencesSnapshot
import org.sukey.ime.keyboard.SuKeyKeyboardView
import org.sukey.ime.keyboard.SuKeyThemePalette
import org.sukey.ime.session.EditorSceneClassifier
import org.sukey.ime.session.InputScene
import org.sukey.ime.session.InputSessionController
import org.sukey.ime.session.LayoutMode
import org.sukey.ime.session.SessionViewState
import org.sukey.ime.settings.KeyFeedbackController
import org.sukey.ime.settings.LocalPreferences
import org.sukey.ime.settings.SuKeySettingsActivity
import org.sukey.ime.settings.ThemeMode
import java.io.File

/**
 * System InputMethodService managing editor focus lifecycle, no-backup offline storage,
 * OpenCC script and dual-session privacy isolation, and single-commit delivery via InputConnection.
 */
class SuKeyInputMethodService : InputMethodService() {
  private lateinit var engine: InputEngine
  private lateinit var preferences: LocalPreferences
  private lateinit var feedbackController: KeyFeedbackController
  private lateinit var sessionController: InputSessionController
  private var activeEditorEpoch: Long = -1L
  private var lastSeenEraseGeneration: Long = 0L
  private var keyboardView: SuKeyKeyboardView? = null

  override fun onCreate() {
    super.onCreate()
    val noBackupRoot = noBackupFilesDir
    val sharedDir = File(noBackupRoot, "rime-shared")
    val userDir = File(noBackupRoot, "rime-user")
    RimeAssetDeployer.ensureDeployed(assets, sharedDir)

    preferences = LocalPreferences(File(noBackupRoot, "prefs/sukey.properties"))
    lastSeenEraseGeneration = preferences.getEraseGeneration()
    feedbackController = KeyFeedbackController()
    engine = RimeInputEngine().also {
      it.initialize(sharedDir, userDir)
      it.setTraditionalMode(preferences.isTraditionalEnabled())
    }
    sessionController = InputSessionController(engine) { epoch, text ->
      if (epoch != activeEditorEpoch) {
        false
      } else {
        currentInputConnection?.commitText(text, 1) == true
      }
    }
  }

  override fun onCreateInputView(): View {
    val view = SuKeyKeyboardView(
      context = this,
      feedbackController = feedbackController,
      dispatchIntent = ::handleKeyIntent,
    )
    keyboardView = view
    renderKeyboard(sessionController.currentState())
    return view
  }

  override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
    super.onStartInput(attribute, restarting)
    syncPreferencesAndEraseState()

    val scene = if (attribute == null) {
      EditorSceneClassifier.classify(EditorSceneClassifier.TYPE_NULL, 0)
    } else {
      EditorSceneClassifier.classify(attribute.inputType, attribute.imeOptions)
    }

    val initialLayout = resolveInitialLayoutFromSubtype()
    val state = sessionController.startSession(
      newScene = scene,
      initialLayout = initialLayout,
      userLearningEnabled = preferences.isLearningEnabled(),
      initialTraditional = preferences.isTraditionalEnabled(),
    )
    activeEditorEpoch = state.editorEpoch
    renderKeyboard(state)
  }

  override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
    super.onStartInputView(info, restarting)
    syncPreferencesAndEraseState()
    renderKeyboard(sessionController.currentState())
  }

  override fun onFinishInputView(finishingInput: Boolean) {
    keyboardView?.cancelAllPendingTouchTimers()
    super.onFinishInputView(finishingInput)
  }

  override fun onFinishInput() {
    activeEditorEpoch = -1L
    keyboardView?.cancelAllPendingTouchTimers()
    if (::sessionController.isInitialized) {
      val state = sessionController.finishSession()
      renderKeyboard(state)
    }
    super.onFinishInput()
  }

  override fun onDestroy() {
    activeEditorEpoch = -1L
    keyboardView?.cancelAllPendingTouchTimers()
    if (::sessionController.isInitialized) {
      sessionController.finishSession()
    }
    if (::feedbackController.isInitialized) {
      feedbackController.release()
    }
    if (::engine.isInitialized) {
      engine.close()
    }
    super.onDestroy()
  }

  private fun syncPreferencesAndEraseState() {
    preferences.reloadIfModified()
    val currentEraseGen = preferences.getEraseGeneration()
    if (currentEraseGen != lastSeenEraseGeneration) {
      lastSeenEraseGeneration = currentEraseGen
      engine.clearPersonalData()
    }
    sessionController.setLearningEnabled(preferences.isLearningEnabled())
    sessionController.setTraditionalMode(preferences.isTraditionalEnabled())
  }

  private fun resolveInitialLayoutFromSubtype(): LayoutMode {
    val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
    val subtype = imm?.currentInputMethodSubtype
    val extra = subtype?.extraValue.orEmpty()
    val locale = subtype?.languageTag?.ifEmpty {
      @Suppress("DEPRECATION")
      subtype.locale
    }.orEmpty()
    return when {
      locale.startsWith("en") -> LayoutMode.ENGLISH
      extra.contains("layout=t9") -> LayoutMode.PINYIN_T9
      else -> preferences.getDefaultLayout()
    }
  }

  private fun handleKeyIntent(intent: KeyIntent): Boolean {
    when (intent) {
      is KeyIntent.Character -> {
        renderKeyboard(sessionController.onCharacterKey(intent.ch))
        return true
      }
      is KeyIntent.CommitSymbol -> {
        val (delivered, state) = sessionController.onSymbolText(intent.text)
        if (intent.fromEmoji && delivered) {
          preferences.recordRecentEmoji(intent.text, state.learningPermitted)
        }
        renderKeyboard(state)
        return delivered
      }
      is KeyIntent.SelectCandidate -> {
        renderKeyboard(sessionController.selectCandidate(intent.index, intent.editorEpoch))
        return true
      }
      is KeyIntent.DeleteLearnedCandidate -> {
        val (deleted, st) = sessionController.deleteLearnedCandidate(intent.index, intent.editorEpoch)
        renderKeyboard(st)
        return deleted
      }
      is KeyIntent.PinCandidate -> {
        val (pinned, st) = sessionController.pinCandidateToTop(intent.index, intent.editorEpoch)
        renderKeyboard(st)
        return pinned
      }
      is KeyIntent.LockT9Syllable -> {
        renderKeyboard(sessionController.lockT9Syllable(intent.syllable))
        return true
      }
      KeyIntent.Backspace -> {
        val (consumed, st) = sessionController.onBackspace()
        renderKeyboard(st)
        if (consumed) return true
        return deleteFromTargetEditor()
      }
      KeyIntent.Space -> {
        renderKeyboard(sessionController.onSpaceKey())
        return true
      }
      KeyIntent.Enter -> {
        val (consumed, st) = sessionController.onEnterKey()
        renderKeyboard(st)
        if (!consumed) {
          performEditorEnterAction()
        }
        return true
      }
      KeyIntent.ResetComposition -> {
        renderKeyboard(sessionController.resetComposition())
        return true
      }
      is KeyIntent.SwitchLayout -> {
        if (intent.target == LayoutMode.QWERTY_26 || intent.target == LayoutMode.PINYIN_T9) {
          preferences.setDefaultLayout(intent.target)
        }
        renderKeyboard(sessionController.switchLayout(intent.target))
        return true
      }
      KeyIntent.ToggleChineseEnglish -> {
        renderKeyboard(sessionController.toggleChineseEnglish())
        return true
      }
      is KeyIntent.CycleEnglishShift -> {
        renderKeyboard(sessionController.cycleEnglishShift(intent.doubleTap))
        return true
      }
      is KeyIntent.SwitchSubLayer -> {
        renderKeyboard(sessionController.setSubLayer(intent.target))
        return true
      }
      KeyIntent.ToggleTraditional -> {
        val next = !sessionController.currentState().traditionalMode
        preferences.setTraditionalEnabled(next, sessionController)
        renderKeyboard(sessionController.currentState())
        return true
      }
      is KeyIntent.SetSymbolPanelLocked -> {
        renderKeyboard(sessionController.setSymbolPanelLocked(intent.locked))
        return true
      }
      KeyIntent.CycleSoundProfile -> {
        preferences.cycleSoundProfile()
        renderKeyboard(sessionController.currentState())
        return true
      }
      KeyIntent.CycleHapticLevel -> {
        preferences.cycleHapticLevel()
        renderKeyboard(sessionController.currentState())
        return true
      }
      KeyIntent.ToggleDarkLightTheme -> {
        val currentlyDark = SuKeyThemePalette.resolve(this, preferences.getThemeMode()).isDark
        preferences.setThemeMode(if (currentlyDark) ThemeMode.MIST_LIGHT else ThemeMode.GRAPHITE_DARK)
        renderKeyboard(sessionController.currentState())
        return true
      }
      KeyIntent.CycleOneHandedMode -> {
        preferences.cycleOneHandedMode()
        renderKeyboard(sessionController.currentState())
        return true
      }
      is KeyIntent.MoveCursor -> {
        moveEditorCursor(intent.delta)
        return true
      }
      is KeyIntent.JumpCursorEdge -> {
        jumpEditorCursorEdge(intent.toStart)
        return true
      }
      KeyIntent.CopyAll -> {
        if (sessionController.currentState().scene != InputScene.PASSWORD) {
          copyEditorTextToClipboard()
        }
        return true
      }
      KeyIntent.PasteClipboard -> {
        if (sessionController.currentState().scene != InputScene.PASSWORD) {
          pasteFromClipboard()
        }
        return true
      }
      KeyIntent.ClearCurrentField -> {
        clearEditorText()
        return true
      }
      KeyIntent.OpenSettings -> {
        val launch = Intent(this, SuKeySettingsActivity::class.java).apply {
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { startActivity(launch) }
        return true
      }
      KeyIntent.HideKeyboard -> {
        requestHideSelf(0)
        return true
      }
    }
  }

  private fun deleteFromTargetEditor(): Boolean {
    val ic: InputConnection = currentInputConnection ?: return false
    if (sessionController.currentState().scene == InputScene.PASSWORD) {
      // Let the editor handle selections and code points without requesting credential text.
      sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
      return true
    }
    val selected = ic.getSelectedText(0)
    if (!selected.isNullOrEmpty()) {
      return ic.commitText("", 1)
    }
    val before = ic.getTextBeforeCursor(2, 0)
    if (before.isNullOrEmpty()) {
      return false
    }
    val codePoint = Character.codePointBefore(before, before.length)
    val charCount = Character.charCount(codePoint)
    return ic.deleteSurroundingText(charCount, 0)
  }

  private fun performEditorEnterAction() {
    val info = currentInputEditorInfo
    val ic = currentInputConnection ?: return
    if (info != null) {
      val actionId = info.imeOptions and EditorInfo.IME_MASK_ACTION
      val noEnterAction = (info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
      if (!noEnterAction && actionId != EditorInfo.IME_ACTION_NONE && actionId != EditorInfo.IME_ACTION_UNSPECIFIED) {
        if (ic.performEditorAction(actionId)) return
      }
    }
    sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
  }

  private fun moveEditorCursor(delta: Int) {
    val keyCode = if (delta < 0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
    sendDownUpKeyEvents(keyCode)
  }

  private fun jumpEditorCursorEdge(toStart: Boolean) {
    if (sessionController.currentState().scene == InputScene.PASSWORD) {
      sendDownUpKeyEvents(if (toStart) KeyEvent.KEYCODE_MOVE_HOME else KeyEvent.KEYCODE_MOVE_END)
      return
    }
    val ic = currentInputConnection ?: return
    val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)
    if (extracted?.text != null) {
      val pos = if (toStart) 0 else extracted.text.length
      ic.setSelection(pos, pos)
    } else {
      sendDownUpKeyEvents(if (toStart) KeyEvent.KEYCODE_MOVE_HOME else KeyEvent.KEYCODE_MOVE_END)
    }
  }

  private fun copyEditorTextToClipboard() {
    val ic = currentInputConnection ?: return
    val textToCopy = ic.getSelectedText(0)?.takeIf { it.isNotEmpty() }
      ?: ic.getExtractedText(ExtractedTextRequest(), 0)?.text
      ?: return
    if (textToCopy.isEmpty()) return
    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText("SuKey", textToCopy))
  }

  private fun pasteFromClipboard() {
    val ic = currentInputConnection ?: return
    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    val clip = cm.primaryClip ?: return
    if (clip.itemCount <= 0) return
    val text = clip.getItemAt(0).coerceToText(this)?.toString().orEmpty()
    if (text.isNotEmpty()) {
      ic.commitText(text, 1)
    }
  }

  private fun clearEditorText() {
    val ic = currentInputConnection ?: return
    if (sessionController.currentState().scene == InputScene.PASSWORD) {
      if (ic.performContextMenuAction(android.R.id.selectAll)) ic.commitText("", 1)
      return
    }
    val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)?.text ?: return
    if (extracted.isNotEmpty()) {
      ic.setSelection(0, extracted.length)
      ic.commitText("", 1)
    }
  }

  private fun renderKeyboard(state: SessionViewState) {
    val view = keyboardView ?: return
    val prefsSnap = KeyboardPreferencesSnapshot(
      themeMode = preferences.getThemeMode(),
      soundProfile = preferences.getSoundProfile(),
      soundVolumePercent = preferences.getSoundVolumePercent(),
      hapticLevel = preferences.getHapticLevel(),
      keyPopupEnabled = preferences.isKeyPopupEnabled(),
      oneHandedMode = preferences.getOneHandedMode(),
      recentEmojis = preferences.getRecentEmojis(state.learningPermitted),
    )
    view.render(state, prefsSnap)
  }
}
