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

enum class SubLayer {
  MAIN,
  NUMBERS,
  SYMBOLS,
  EMOJI,
  QUICK_PANEL,
  EDIT_PAD,
}

enum class EnglishShiftState {
  LOWER,
  ONCE,
  CAPS,
}

data class SessionViewState(
  val editorEpoch: Long,
  val snapshotVersion: Long,
  val scene: InputScene,
  val layoutMode: LayoutMode,
  val preferredChineseLayout: LayoutMode,
  val subLayer: SubLayer,
  val englishShift: EnglishShiftState,
  val symbolPanelLocked: Boolean,
  val traditionalMode: Boolean,
  val learningEnabled: Boolean,
  val learningPermitted: Boolean,
  val rawInput: String,
  val preedit: String,
  val lockedSyllables: List<String>,
  val syllableOptions: List<String>,
  val candidates: List<CandidateItem>,
)

/**
 * Owns composition buffer, nine-key syllable disambiguation, OpenCC script state,
 * single user-phrase deletion/pinning, sub-layer navigation, sensitive scene isolation,
 * and commit-before-learn transaction confirmation.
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
  private var preferredChineseLayout: LayoutMode = LayoutMode.QWERTY_26
  private var subLayer: SubLayer = SubLayer.MAIN
  private var englishShift: EnglishShiftState = EnglishShiftState.LOWER
  private var symbolPanelLocked: Boolean = false
  private var traditionalMode: Boolean = false
  private var learningEnabled: Boolean = true

  private val rawInput = StringBuilder()
  private val lockedT9Syllables = ArrayList<LockedSyllable>()
  private var latestCandidates: List<CandidateItem> = emptyList()
  private var latestPreedit: String = ""

  @Synchronized
  fun startSession(
    newScene: InputScene,
    initialLayout: LayoutMode = preferredChineseLayout,
    userLearningEnabled: Boolean = learningEnabled,
    initialTraditional: Boolean = traditionalMode,
  ): SessionViewState {
    clearActiveEngineCompositions()
    editorEpoch++
    snapshotVersion++
    scene = newScene
    if (initialLayout == LayoutMode.QWERTY_26 || initialLayout == LayoutMode.PINYIN_T9) {
      preferredChineseLayout = initialLayout
    }
    layoutMode = initialLayout
    subLayer = SubLayer.MAIN
    englishShift = EnglishShiftState.LOWER
    learningEnabled = userLearningEnabled
    if (traditionalMode != initialTraditional) {
      traditionalMode = initialTraditional
      engine.setTraditionalMode(initialTraditional)
    }
    resetBuffers()
    return buildViewState()
  }

  @Synchronized
  fun finishSession(): SessionViewState {
    clearActiveEngineCompositions()
    editorEpoch++
    snapshotVersion++
    subLayer = SubLayer.MAIN
    englishShift = EnglishShiftState.LOWER
    resetBuffers()
    return buildViewState()
  }

  @Synchronized
  fun switchLayout(newLayout: LayoutMode): SessionViewState {
    if (newLayout == LayoutMode.QWERTY_26 || newLayout == LayoutMode.PINYIN_T9) {
      preferredChineseLayout = newLayout
    }
    if (layoutMode != newLayout || subLayer != SubLayer.MAIN) {
      clearActiveEngineCompositions()
      resetBuffers()
      layoutMode = newLayout
      subLayer = SubLayer.MAIN
      englishShift = EnglishShiftState.LOWER
      snapshotVersion++
    }
    return buildViewState()
  }

  @Synchronized
  fun toggleChineseEnglish(): SessionViewState {
    val target = if (layoutMode == LayoutMode.ENGLISH) preferredChineseLayout else LayoutMode.ENGLISH
    return switchLayout(target)
  }

  @Synchronized
  fun setSubLayer(target: SubLayer): SessionViewState {
    if (target != SubLayer.MAIN && rawInput.isNotEmpty()) {
      clearActiveEngineCompositions()
      resetBuffers()
    }
    subLayer = target
    snapshotVersion++
    return buildViewState()
  }

  @Synchronized
  fun setSymbolPanelLocked(locked: Boolean): SessionViewState {
    symbolPanelLocked = locked
    snapshotVersion++
    return buildViewState()
  }

  @Synchronized
  fun cycleEnglishShift(doubleTap: Boolean = false): SessionViewState {
    englishShift = when {
      doubleTap -> EnglishShiftState.CAPS
      englishShift == EnglishShiftState.LOWER -> EnglishShiftState.ONCE
      else -> EnglishShiftState.LOWER
    }
    snapshotVersion++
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
  fun setTraditionalMode(enabled: Boolean): SessionViewState {
    if (traditionalMode != enabled) {
      traditionalMode = enabled
      engine.setTraditionalMode(enabled)
      if (rawInput.isNotEmpty() && scene != InputScene.PASSWORD && subLayer == SubLayer.MAIN) {
        val schema = currentSchemaKind()
        if (schema != null) {
          val snap = engine.getSnapshot(schema, effectiveEngineMode())
          latestPreedit = snap.preedit
          latestCandidates = snap.candidates
        }
      }
      snapshotVersion++
    }
    return buildViewState()
  }

  @Synchronized
  fun onCharacterKey(ch: Char): SessionViewState {
    val activeEpoch = editorEpoch
    if (scene == InputScene.PASSWORD) {
      val out = applyShiftIfNeeded(ch)
      commitSink.commitText(activeEpoch, out.toString())
      if (englishShift == EnglishShiftState.ONCE && ch.isLetter()) {
        englishShift = EnglishShiftState.LOWER
      }
      snapshotVersion++
      return buildViewState()
    }

    if (subLayer != SubLayer.MAIN) {
      commitSink.commitText(activeEpoch, ch.toString())
      if (subLayer == SubLayer.SYMBOLS && !symbolPanelLocked) {
        subLayer = SubLayer.MAIN
      }
      snapshotVersion++
      return buildViewState()
    }

    if (layoutMode == LayoutMode.ENGLISH) {
      val out = applyShiftIfNeeded(ch)
      commitSink.commitText(activeEpoch, out.toString())
      if (englishShift == EnglishShiftState.ONCE && ch.isLetter()) {
        englishShift = EnglishShiftState.LOWER
      }
      snapshotVersion++
      return buildViewState()
    }

    when (layoutMode) {
      LayoutMode.QWERTY_26 -> {
        val lower = ch.lowercaseChar()
        if (lower in 'a'..'z' || lower == '\'') {
          if (lower == '\'' && rawInput.isEmpty()) {
            commitSink.commitText(activeEpoch, "'")
          } else {
            rawInput.append(lower)
            refreshFromEngine(activeEpoch)
          }
        } else {
          if (rawInput.isNotEmpty()) {
            if (latestCandidates.isNotEmpty()) {
              selectCandidate(0, activeEpoch)
            } else {
              flushOrCancelComposition()
            }
          }
          commitSink.commitText(activeEpoch, ch.toString())
        }
      }
      LayoutMode.PINYIN_T9 -> {
        if (ch in '2'..'9') {
          rawInput.append(ch)
          refreshFromEngine(activeEpoch)
        } else if (ch == '1' || ch == '\'') {
          if (rawInput.isNotEmpty()) {
            if (!rawInput.endsWith("'")) {
              rawInput.append('\'')
              refreshFromEngine(activeEpoch)
            }
          } else {
            commitSink.commitText(activeEpoch, "，")
          }
        } else {
          if (rawInput.isNotEmpty()) {
            if (latestCandidates.isNotEmpty()) {
              selectCandidate(0, activeEpoch)
            } else {
              flushOrCancelComposition()
            }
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
  fun onSymbolText(text: String): Pair<Boolean, SessionViewState> {
    val activeEpoch = editorEpoch
    if (rawInput.isNotEmpty()) {
      flushOrCancelComposition()
    }
    val delivered = commitSink.commitText(activeEpoch, text)
    if (subLayer == SubLayer.SYMBOLS && !symbolPanelLocked) {
      subLayer = SubLayer.MAIN
    }
    snapshotVersion++
    return (delivered && activeEpoch == editorEpoch) to buildViewState()
  }

  @Synchronized
  fun onSpaceKey(): SessionViewState {
    val activeEpoch = editorEpoch
    if (scene != InputScene.PASSWORD && subLayer == SubLayer.MAIN && rawInput.isNotEmpty()) {
      if (latestCandidates.isNotEmpty()) {
        return selectCandidate(0, activeEpoch)
      }
    }
    commitSink.commitText(activeEpoch, " ")
    snapshotVersion++
    return buildViewState()
  }

  /**
   * Handles Enter key. When actively composing pinyin, commits the raw ASCII input string and
   * returns `true` (consumed). Otherwise returns `false` so the IME service can perform the editor action.
   */
  @Synchronized
  fun onEnterKey(): Pair<Boolean, SessionViewState> {
    val activeEpoch = editorEpoch
    if (scene != InputScene.PASSWORD && subLayer == SubLayer.MAIN && rawInput.isNotEmpty()) {
      val plain = rawInput.toString().replace("'", "")
      if (plain.isNotEmpty()) {
        commitSink.commitText(activeEpoch, plain)
      }
      flushOrCancelComposition()
      snapshotVersion++
      return true to buildViewState()
    }
    return false to buildViewState()
  }

  @Synchronized
  fun resetComposition(): SessionViewState {
    if (rawInput.isNotEmpty()) {
      flushOrCancelComposition()
      snapshotVersion++
    }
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

  @Synchronized
  fun lockT9Syllable(syllable: String): SessionViewState {
    if (scene == InputScene.PASSWORD || layoutMode != LayoutMode.PINYIN_T9) {
      return buildViewState()
    }
    val norm = syllable.trim().lowercase()
    val expectedDigits = T9SyllableTable.toT9Digits(norm)
    val unlocked = unlockedT9Tail()
    val cleanUnlocked = unlocked.removePrefix("'")
    if (expectedDigits.isEmpty() || !cleanUnlocked.startsWith(expectedDigits)) {
      return buildViewState()
    }
    val leadSep = if (unlocked.startsWith("'")) 1 else 0
    val trailSep = if (cleanUnlocked.substring(expectedDigits.length).startsWith("'")) 1 else 0
    lockedT9Syllables.add(
      LockedSyllable(
        pinyin = norm,
        digitLength = leadSep + expectedDigits.length + trailSep,
      )
    )
    refreshFromEngine(editorEpoch)
    snapshotVersion++
    return buildViewState()
  }

  @Synchronized
  fun onBackspace(): Pair<Boolean, SessionViewState> {
    if (scene == InputScene.PASSWORD || subLayer != SubLayer.MAIN || layoutMode == LayoutMode.ENGLISH || rawInput.isEmpty()) {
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

  /**
   * Long-press candidate action: deletes a user-learned entry at [index] from local userdb
   * (strictly rejected in incognito / learning-disabled / credential scenes or for builtin words).
   */
  @Synchronized
  fun deleteLearnedCandidate(
    index: Int,
    expectedEditorEpoch: Long = editorEpoch,
  ): Pair<Boolean, SessionViewState> {
    if (expectedEditorEpoch != editorEpoch || !isLearningPermittedNow() || rawInput.isEmpty()) {
      return false to buildViewState()
    }
    val schema = currentSchemaKind() ?: return false to buildViewState()
    val (deleted, snap) = engine.deleteCandidate(schema, EngineSessionMode.LEARNING_ALLOWED, index)
    if (deleted) {
      latestPreedit = snap.preedit
      latestCandidates = snap.candidates
      snapshotVersion++
    }
    return deleted to buildViewState()
  }

  /**
   * Long-press candidate action: boosts a full-span candidate to #0 in local userdb without committing text.
   */
  @Synchronized
  fun pinCandidateToTop(
    index: Int,
    expectedEditorEpoch: Long = editorEpoch,
  ): Pair<Boolean, SessionViewState> {
    if (expectedEditorEpoch != editorEpoch || !isLearningPermittedNow() || rawInput.isEmpty()) {
      return false to buildViewState()
    }
    val schema = currentSchemaKind() ?: return false to buildViewState()
    val query = buildEngineQueryString()
    val (pinned, snap) = engine.pinCandidate(schema, EngineSessionMode.LEARNING_ALLOWED, query, index)
    latestPreedit = snap.preedit
    latestCandidates = snap.candidates
    snapshotVersion++
    return pinned to buildViewState()
  }

  @Synchronized
  fun currentState(): SessionViewState = buildViewState()

  private fun applyShiftIfNeeded(ch: Char): Char {
    if (!ch.isLetter()) return ch
    return if (englishShift == EnglishShiftState.ONCE || englishShift == EnglishShiftState.CAPS) {
      ch.uppercaseChar()
    } else {
      ch
    }
  }

  private fun isLearningPermittedNow(): Boolean =
    (scene == InputScene.NORMAL && learningEnabled)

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
    val tail = unlockedT9Tail().removePrefix("'")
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
    if (isLearningPermittedNow()) {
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
      if (scene != InputScene.PASSWORD && subLayer == SubLayer.MAIN && layoutMode == LayoutMode.PINYIN_T9) {
        T9SyllableTable.matchLeadingSyllables(unlockedT9Tail().removePrefix("'"))
      } else {
        emptyList()
      }
    return SessionViewState(
      editorEpoch = editorEpoch,
      snapshotVersion = snapshotVersion,
      scene = scene,
      layoutMode = layoutMode,
      preferredChineseLayout = preferredChineseLayout,
      subLayer = subLayer,
      englishShift = englishShift,
      symbolPanelLocked = symbolPanelLocked,
      traditionalMode = traditionalMode,
      learningEnabled = learningEnabled,
      learningPermitted = isLearningPermittedNow(),
      rawInput = rawInput.toString(),
      preedit = latestPreedit,
      lockedSyllables = lockedT9Syllables.map { it.pinyin },
      syllableOptions = syllableOpts,
      candidates = latestCandidates,
    )
  }
}
