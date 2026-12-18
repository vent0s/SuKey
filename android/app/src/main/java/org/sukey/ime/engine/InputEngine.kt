// SPDX-License-Identifier: GPL-3.0-only
package org.sukey.ime.engine

import java.io.File

data class CandidateItem(
  val index: Int,
  val text: String,
  val comment: String = "",
  val isUserPhrase: Boolean = false,
)

data class EngineSnapshot(
  val rawInput: String = "",
  val preedit: String = "",
  val candidates: List<CandidateItem> = emptyList(),
  val committedText: String? = null,
)

enum class EngineSessionMode {
  LEARNING_ALLOWED,
  CLEAN_READ_ONLY,
}

enum class EngineSchemaKind {
  FULL_PINYIN_26,
  NINE_KEY_T9,
}

interface InputEngine {
  fun initialize(sharedDataDir: File, userDataDir: File): Boolean

  fun replaceInput(
    schema: EngineSchemaKind,
    mode: EngineSessionMode,
    input: String,
  ): EngineSnapshot

  fun getSnapshot(
    schema: EngineSchemaKind,
    mode: EngineSessionMode,
  ): EngineSnapshot

  fun selectCandidate(
    schema: EngineSchemaKind,
    mode: EngineSessionMode,
    index: Int,
  ): EngineSnapshot

  fun deleteCandidate(
    schema: EngineSchemaKind,
    mode: EngineSessionMode,
    index: Int,
  ): Pair<Boolean, EngineSnapshot>

  fun pinCandidate(
    schema: EngineSchemaKind,
    mode: EngineSessionMode,
    query: String,
    index: Int,
  ): Pair<Boolean, EngineSnapshot>

  fun setTraditionalMode(enabled: Boolean)

  fun confirmCommit(
    schema: EngineSchemaKind,
    mode: EngineSessionMode,
  )

  fun rollbackPendingCommit(
    schema: EngineSchemaKind,
    mode: EngineSessionMode,
  )

  fun resetSession(
    schema: EngineSchemaKind,
    mode: EngineSessionMode,
  )

  fun clearPersonalData(): Boolean

  fun close()
}
