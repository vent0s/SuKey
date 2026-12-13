// SPDX-License-Identifier: GPL-3.0-only
package org.sukey.ime.ime

import android.inputmethodservice.InputMethodService
import android.view.View
import android.view.inputmethod.EditorInfo
import org.sukey.ime.engine.InputEngine
import org.sukey.ime.engine.RimeInputEngine
import org.sukey.ime.keyboard.KeyboardSkeletonViewFactory
import org.sukey.ime.session.EditorSceneClassifier
import org.sukey.ime.session.InputSessionController
import org.sukey.ime.settings.LocalPreferences
import java.io.File

/**
 * System InputMethodService skeleton managing editor focus lifecycle, no-backup offline storage,
 * and single-commit delivery through the active InputConnection.
 */
class SuKeyInputMethodService : InputMethodService() {
  private lateinit var engine: InputEngine
  private lateinit var preferences: LocalPreferences
  private lateinit var sessionController: InputSessionController
  private var activeEditorEpoch: Long = -1L
  private var keyboardView: View? = null

  override fun onCreate() {
    super.onCreate()
    val noBackupRoot = noBackupFilesDir
    val sharedDir = File(noBackupRoot, "rime-shared")
    val userDir = File(noBackupRoot, "rime-user")
    RimeAssetDeployer.ensureDeployed(assets, sharedDir)

    preferences = LocalPreferences(File(noBackupRoot, "prefs/sukey.properties"))
    engine = RimeInputEngine().also {
      it.initialize(sharedDir, userDir)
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
    val view = KeyboardSkeletonViewFactory.createPlaceholderView(this)
    keyboardView = view
    KeyboardSkeletonViewFactory.renderState(view, sessionController.currentState())
    return view
  }

  override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
    super.onStartInput(attribute, restarting)
    val scene = if (attribute == null) {
      EditorSceneClassifier.classify(EditorSceneClassifier.TYPE_NULL, 0)
    } else {
      EditorSceneClassifier.classify(attribute.inputType, attribute.imeOptions)
    }
    val state = sessionController.startSession(
      newScene = scene,
      initialLayout = preferences.getDefaultLayout(),
      userLearningEnabled = preferences.isLearningEnabled(),
    )
    activeEditorEpoch = state.editorEpoch
    keyboardView?.let { KeyboardSkeletonViewFactory.renderState(it, state) }
  }

  override fun onFinishInput() {
    activeEditorEpoch = -1L
    if (::sessionController.isInitialized) {
      val state = sessionController.finishSession()
      keyboardView?.let { KeyboardSkeletonViewFactory.renderState(it, state) }
    }
    super.onFinishInput()
  }

  override fun onDestroy() {
    activeEditorEpoch = -1L
    if (::sessionController.isInitialized) {
      sessionController.finishSession()
    }
    if (::engine.isInitialized) {
      engine.close()
    }
    super.onDestroy()
  }
}
