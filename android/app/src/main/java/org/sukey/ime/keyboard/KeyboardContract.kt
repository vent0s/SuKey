// SPDX-License-Identifier: GPL-3.0-only
package org.sukey.ime.keyboard

import android.content.Context
import android.view.View
import org.sukey.ime.session.LayoutMode
import org.sukey.ime.session.SessionViewState

sealed interface KeyIntent {
  data class Character(val ch: Char) : KeyIntent
  data class SelectCandidate(val index: Int, val editorEpoch: Long) : KeyIntent
  data class LockT9Syllable(val syllable: String) : KeyIntent
  data object Backspace : KeyIntent
  data class SwitchLayout(val target: LayoutMode) : KeyIntent
}

/**
 * Minimal Step 1 skeleton placeholder view. Full 26-key and nine-key touch keyboards
 * are scheduled for the subsequent `phase1-keyboard-and-session` workspace.
 */
object KeyboardSkeletonViewFactory {
  fun createPlaceholderView(context: Context): View =
    View(context).apply {
      minimumHeight = 1
    }

  fun renderState(view: View, state: SessionViewState) {
    view.contentDescription = "SuKey:${state.layoutMode.name}"
  }
}
