// SPDX-License-Identifier: GPL-3.0-only
package org.sukey.ime.session

import org.sukey.ime.engine.CandidateItem
import org.sukey.ime.engine.EngineSchemaKind
import org.sukey.ime.engine.EngineSessionMode
import org.sukey.ime.engine.EngineSnapshot
import org.sukey.ime.engine.InputEngine

fun interface CommitSink {
  fun commitText(editorEpoch: Long, text: String): Boolean
}

data class SessionViewState(
  val editorEpoch: Long,
  val snapshotVersion: Long,
  val scene: InputScene,
  val layoutMode: LayoutMode,
  val learningPermitted: Boolean,
  val rawInput: String,
  val preedit: String,
  val lockedSyllables: List<String>,
  val syllableOptions: List<String>,
  val candidates: List<CandidateItem>,
)

/**
 * Owns composition buffer, nine-key syllable disambiguation, stale snapshot protection,
 * sensitive scene isolation, and commit-before-learn transaction confirmation.
 */
class InputSessionController(
  private val engine: InputEngine,
  private val commitSink: CommitSink,
) {
  private data class LockedSyllable(val pinyin: String, val digitLength: Int)

  private var editorEpoch: Long = 0L
  private var snapshotVersion: Long = 0L
  private var scene: InputScene = InputScene.NO_PERSONALIZED_LEARNING
  private var layoutMode: LayoutMode = LayoutMode.QWERTY_26
  private var learningEnabled: Boolean = true

  private val rawInput = StringBuilder()
  private val lockedT9Syllables = ArrayList<LockedSyllable>()
  private var latestCandidates: List<CandidateItem> = emptyList()
  private var latestPreedit: String = ""

  @Synchronized
  fun startSession(
    newScene: InputScene,
    initialLayout: LayoutMode = layoutMode,
    userLearningEnabled: Boolean = learningEnabled,
  ): SessionViewState {
    clearActiveEngineCompositions()
    editorEpoch++
    snapshotVersion++
    scene = newScene
    layoutMode = initialLayout
    learningEnabled = userLearningEnabled
    resetBuffers()
    return buildViewState()
  }

  @Synchronized
  fun finishSession(): SessionViewState {
    clearActiveEngineCompositions()
    editorEpoch++
    snapshotVersion++
    resetBuffers()
    return buildViewState()
  }

  @Synchronized
  fun switchLayout(newLayout: LayoutMode): SessionViewState {
    if (layoutMode != newLayout) {
      clearActiveEngineCompositions()
      resetBuffers()
      layoutMode = newLayout
      snapshotVersion++
    }
    return buildViewState()
  }

  @Synchronized
  fun setLearningEnabled(enabled: Boolean): SessionViewState {
    if (learningEnabled != enabled) {
      clearActiveEngineCompositions()
      resetBuffers()
      learningEnabled = enabled
      snapshotVersion++
    }
    return buildViewState()
  }

  @Synchronized
  fun onCharacterKey(ch: Char): SessionViewState {
    val activeEpoch = editorEpoch
    if (scene == InputScene.PASSWORD || layoutMode == LayoutMode.ENGLISH) {
      commitSink.commitText(activeEpoch, ch.toString())
      snapshotVersion++
      return buildViewState()
    }

    when (layoutMode) {
      LayoutMode.QWERTY_26 -> {
        val lower = ch.lowercaseChar()
        if (lower in 'a'..'z' || lower == '\'') {
          rawInput.append(lower)
          refreshFromEngine(activeEpoch)
        } else {
          if (rawInput.isNotEmpty()) {
            flushOrCancelComposition()
          }
          commitSink.commitText(activeEpoch, ch.toString())
        }
      }
      LayoutMode.PINYIN_T9 -> {
        if (ch in '2'..'9') {
          rawInput.append(ch)
          refreshFromEngine(activeEpoch)
        } else {
          if (rawInput.isNotEmpty()) {
            flushOrCancelComposition()
          }
          commitSink.commitText(activeEpoch, ch.toString())
        }
      }
      LayoutMode.ENGLISH -> Unit
    }
    snapshotVersion++
    return buildViewState()
  }

  @Synchronized
  fun onTextSequence(sequence: String): SessionViewState {
    var state = buildViewState()
    for (ch in sequence) {
      state = onCharacterKey(ch)
    }
    return state
  }

  /**
   * Locks a nine-key syllable (such as `"ni"` or `"mi"` for `"64"`, or `"xing"` / `"ying"` for `"9464"`)
   * without switching to the 26-key layout.
   */
  @Synchronized
  fun lockT9Syllable(syllable: String): SessionViewState {
    if (scene == InputScene.PASSWORD || layoutMode != LayoutMode.PINYIN_T9) {
      return buildViewState()
    }
    val norm = syllable.trim().lowercase()
    val expectedDigits = T9SyllableTable.toT9Digits(norm)
    val unlocked = unlockedT9Tail()
    if (expectedDigits.isEmpty() || !unlocked.startsWith(expectedDigits)) {
      return buildViewState()
    }
    lockedT9Syllables.add(LockedSyllable(pinyin = norm, digitLength = expectedDigits.length))
    refreshFromEngine(editorEpoch)
    snapshotVersion++
    return buildViewState()
  }

  /**
   * Backspace behavior: in nine-key mode, if at least one syllable was locked, unlocks the most
   * recent syllable first so the user can re-disambiguate; otherwise removes the last input char.
   * Returns `true` if the session consumed the backspace inside composition, `false` if editor should handle it.
   */
  @Synchronized
  fun onBackspace(): Pair<Boolean, SessionViewState> {
    if (scene == InputScene.PASSWORD || layoutMode == LayoutMode.ENGLISH || rawInput.isEmpty()) {
      return false to buildViewState()
    }
    if (layoutMode == LayoutMode.PINYIN_T9 && lockedT9Syllables.isNotEmpty()) {
      lockedT9Syllables.removeAt(lockedT9Syllables.lastIndex)
      refreshFromEngine(editorEpoch)
      snapshotVersion++
      return true to buildViewState()
    }
    rawInput.deleteCharAt(rawInput.length - 1)
    if (rawInput.isEmpty()) {
      clearActiveEngineCompositions()
      resetBuffers()
    } else {
      refreshFromEngine(editorEpoch)
    }
    snapshotVersion++
    return true to buildViewState()
  }

  /**
   * Selects candidate at [index], optionally validating [expectedEditorEpoch] so stale UI events
   * from a previous input box can never commit into a newly focused editor.
   */
  @Synchronized
  fun selectCandidate(
    index: Int,
    expectedEditorEpoch: Long = editorEpoch,
  ): SessionViewState {
    if (expectedEditorEpoch != editorEpoch || scene == InputScene.PASSWORD || rawInput.isEmpty()) {
      return buildViewState()
    }
    val schema = currentSchemaKind() ?: return buildViewState()
    val mode = effectiveEngineMode()
    val snap = engine.selectCandidate(schema, mode, index)
    applyEngineSnapshot(expectedEditorEpoch, schema, mode, snap)
    snapshotVersion++
    return buildViewState()
  }

  @Synchronized
  fun currentState(): SessionViewState = buildViewState()

  private fun refreshFromEngine(activeEpoch: Long) {
    val schema = currentSchemaKind() ?: return
    val mode = effectiveEngineMode()
    val query = buildEngineQueryString()
    val snap = engine.replaceInput(schema, mode, query)
    applyEngineSnapshot(activeEpoch, schema, mode, snap)
  }

  private fun applyEngineSnapshot(
    expectedEpoch: Long,
    schema: EngineSchemaKind,
    mode: EngineSessionMode,
    snap: EngineSnapshot,
  ) {
    val committed = snap.committedText
    if (committed != null) {
      val epochMatches = (expectedEpoch == editorEpoch)
      val delivered = epochMatches && commitSink.commitText(expectedEpoch, committed)
      if (delivered) {
        engine.confirmCommit(schema, mode)
      } else {
        engine.rollbackPendingCommit(schema, mode)
      }
      resetBuffers()
      return
    }
    latestPreedit = snap.preedit
    latestCandidates = snap.candidates
  }

  private fun buildEngineQueryString(): String {
    if (layoutMode != LayoutMode.PINYIN_T9 || lockedT9Syllables.isEmpty()) {
      return rawInput.toString()
    }
    val tail = unlockedT9Tail()
    val lockedJoined = lockedT9Syllables.joinToString("'") { it.pinyin }
    return if (tail.isEmpty()) lockedJoined else "$lockedJoined'$tail"
  }

  private fun unlockedT9Tail(): String {
    val consumed = lockedT9Syllables.sumOf { it.digitLength }.coerceAtMost(rawInput.length)
    return rawInput.substring(consumed)
  }

  private fun currentSchemaKind(): EngineSchemaKind? =
    when (layoutMode) {
      LayoutMode.QWERTY_26 -> EngineSchemaKind.FULL_PINYIN_26
      LayoutMode.PINYIN_T9 -> EngineSchemaKind.NINE_KEY_T9
      LayoutMode.ENGLISH -> null
    }

  private fun effectiveEngineMode(): EngineSessionMode =
    if (scene == InputScene.NORMAL && learningEnabled) {
      EngineSessionMode.LEARNING_ALLOWED
    } else {
      EngineSessionMode.CLEAN_READ_ONLY
    }

  private fun flushOrCancelComposition() {
    clearActiveEngineCompositions()
    resetBuffers()
  }

  private fun clearActiveEngineCompositions() {
    for (s in EngineSchemaKind.entries) {
      for (m in EngineSessionMode.entries) {
        engine.resetSession(s, m)
      }
    }
  }

  private fun resetBuffers() {
    rawInput.setLength(0)
    lockedT9Syllables.clear()
    latestPreedit = ""
    latestCandidates = emptyList()
  }

  private fun buildViewState(): SessionViewState {
    val syllableOpts =
      if (scene != InputScene.PASSWORD && layoutMode == LayoutMode.PINYIN_T9) {
        T9SyllableTable.matchLeadingSyllables(unlockedT9Tail())
      } else {
        emptyList()
      }
    return SessionViewState(
      editorEpoch = editorEpoch,
      snapshotVersion = snapshotVersion,
      scene = scene,
      layoutMode = layoutMode,
      learningPermitted = (effectiveEngineMode() == EngineSessionMode.LEARNING_ALLOWED && scene == InputScene.NORMAL),
      rawInput = rawInput.toString(),
      preedit = latestPreedit,
      lockedSyllables = lockedT9Syllables.map { it.pinyin },
      syllableOptions = syllableOpts,
      candidates = latestCandidates,
    )
  }
}
