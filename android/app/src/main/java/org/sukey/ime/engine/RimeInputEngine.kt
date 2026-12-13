// SPDX-License-Identifier: GPL-3.0-only
package org.sukey.ime.engine

import java.io.File

class RimeInputEngine(
  private val maxCandidates: Int = 36,
) : InputEngine {
  private var sharedDir: File? = null
  private var userDir: File? = null
  private var initialized = false

  @Synchronized
  override fun initialize(sharedDataDir: File, userDataDir: File): Boolean {
    RimeJniBridge.ensureLoaded()
    sharedDataDir.mkdirs()
    userDataDir.mkdirs()
    val ok = RimeJniBridge.nativeInitialize(sharedDataDir.absolutePath, userDataDir.absolutePath)
    if (ok) {
      sharedDir = sharedDataDir
      userDir = userDataDir
      initialized = true
    }
    return ok
  }

  @Synchronized
  override fun replaceInput(
    schema: EngineSchemaKind,
    mode: EngineSessionMode,
    input: String,
  ): EngineSnapshot {
    check(initialized) { "RimeInputEngine is not initialized" }
    val id = resolveSchemaId(schema, mode)
    if (input.isEmpty()) {
      RimeJniBridge.nativeResetSession(id)
      return EngineSnapshot()
    }
    return decodeSnapshot(RimeJniBridge.nativeReplaceInput(id, input, maxCandidates))
  }

  @Synchronized
  override fun selectCandidate(
    schema: EngineSchemaKind,
    mode: EngineSessionMode,
    index: Int,
  ): EngineSnapshot {
    check(initialized) { "RimeInputEngine is not initialized" }
    require(index >= 0) { "Candidate index must be non-negative" }
    val id = resolveSchemaId(schema, mode)
    return decodeSnapshot(RimeJniBridge.nativeSelectCandidate(id, index, maxCandidates))
  }

  @Synchronized
  override fun confirmCommit(
    schema: EngineSchemaKind,
    mode: EngineSessionMode,
  ) {
    if (!initialized) return
    if (mode == EngineSessionMode.LEARNING_ALLOWED) {
      RimeJniBridge.nativeConfirmCommit(resolveSchemaId(schema, mode))
    }
  }

  @Synchronized
  override fun rollbackPendingCommit(
    schema: EngineSchemaKind,
    mode: EngineSessionMode,
  ) {
    if (!initialized) return
    val id = resolveSchemaId(schema, mode)
    if (mode == EngineSessionMode.LEARNING_ALLOWED) {
      RimeJniBridge.nativeRollbackCommit(id)
    }
    RimeJniBridge.nativeResetSession(id)
  }

  @Synchronized
  override fun resetSession(
    schema: EngineSchemaKind,
    mode: EngineSessionMode,
  ) {
    if (!initialized) return
    RimeJniBridge.nativeResetSession(resolveSchemaId(schema, mode))
  }

  @Synchronized
  override fun clearPersonalData(): Boolean {
    val sDir = sharedDir ?: return false
    val uDir = userDir ?: return false
    if (initialized) {
      RimeJniBridge.nativeFinalize()
      initialized = false
    }
    var allDeleted = true
    uDir.listFiles()?.forEach { child ->
      if (!child.deleteRecursively()) {
        allDeleted = false
      }
    }
    uDir.mkdirs()
    val reinit = RimeJniBridge.nativeInitialize(sDir.absolutePath, uDir.absolutePath)
    initialized = reinit
    return allDeleted && reinit
  }

  @Synchronized
  override fun close() {
    if (initialized) {
      RimeJniBridge.nativeFinalize()
      initialized = false
    }
  }

  companion object {
    internal fun resolveSchemaId(schema: EngineSchemaKind, mode: EngineSessionMode): String =
      when (schema) {
        EngineSchemaKind.FULL_PINYIN_26 ->
          if (mode == EngineSessionMode.LEARNING_ALLOWED) "sukey_pinyin" else "sukey_pinyin_clean"
        EngineSchemaKind.NINE_KEY_T9 ->
          if (mode == EngineSessionMode.LEARNING_ALLOWED) "sukey_t9_pinyin" else "sukey_t9_pinyin_clean"
      }

    internal fun decodeSnapshot(payload: Array<String>): EngineSnapshot {
      if (payload.size < 3) return EngineSnapshot()
      val rawInput = payload[0]
      val preedit = payload[1]
      val committed = payload[2].takeIf { it.isNotEmpty() }
      val list = ArrayList<CandidateItem>((payload.size - 3) / 2)
      var i = 3
      var idx = 0
      while (i + 1 < payload.size) {
        list.add(CandidateItem(index = idx++, text = payload[i], comment = payload[i + 1]))
        i += 2
      }
      return EngineSnapshot(
        rawInput = rawInput,
        preedit = preedit,
        candidates = list,
        committedText = committed,
      )
    }
  }
}
