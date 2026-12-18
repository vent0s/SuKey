// SPDX-License-Identifier: GPL-3.0-only
package org.sukey.ime.engine

import java.io.File

class RimeInputEngine(
  private val maxCandidates: Int = 36,
) : InputEngine {
  private var sharedDir: File? = null
  private var userDir: File? = null
  private var initialized = false
  private var traditionalEnabled = false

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
      RimeJniBridge.nativeSetTraditional(traditionalEnabled)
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
  override fun getSnapshot(
    schema: EngineSchemaKind,
    mode: EngineSessionMode,
  ): EngineSnapshot {
    check(initialized) { "RimeInputEngine is not initialized" }
    val id = resolveSchemaId(schema, mode)
    return decodeSnapshot(RimeJniBridge.nativeGetSnapshot(id, maxCandidates))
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
  override fun deleteCandidate(
    schema: EngineSchemaKind,
    mode: EngineSessionMode,
    index: Int,
  ): Pair<Boolean, EngineSnapshot> {
    check(initialized) { "RimeInputEngine is not initialized" }
    if (mode != EngineSessionMode.LEARNING_ALLOWED || index < 0) {
      return false to getSnapshot(schema, mode)
    }
    val id = resolveSchemaId(schema, mode)
    val deleted = RimeJniBridge.nativeDeleteCandidate(id, index)
    val snap = decodeSnapshot(RimeJniBridge.nativeGetSnapshot(id, maxCandidates))
    return deleted to snap
  }

  @Synchronized
  override fun pinCandidate(
    schema: EngineSchemaKind,
    mode: EngineSessionMode,
    query: String,
    index: Int,
  ): Pair<Boolean, EngineSnapshot> {
    check(initialized) { "RimeInputEngine is not initialized" }
    if (mode != EngineSessionMode.LEARNING_ALLOWED || index < 0 || query.isEmpty()) {
      return false to replaceInput(schema, mode, query)
    }
    val id = resolveSchemaId(schema, mode)
    val before = decodeSnapshot(RimeJniBridge.nativeGetSnapshot(id, maxCandidates))
    val targetText = before.candidates.getOrNull(index)?.text ?: return false to before

    // Select candidate once; if it resolves the full query, confirm into userdb without editor commit,
    // boost a second time so its dynamic user weight overtakes high-frequency base entries, then restore query.
    val firstSelect = decodeSnapshot(RimeJniBridge.nativeSelectCandidate(id, index, maxCandidates))
    if (firstSelect.committedText == null) {
      // Partial segment candidate: abort without modifying userdb and restore active composition.
      RimeJniBridge.nativeResetSession(id)
      return false to decodeSnapshot(RimeJniBridge.nativeReplaceInput(id, query, maxCandidates))
    }
    RimeJniBridge.nativeConfirmCommit(id)

    repeat(2) {
      val again = decodeSnapshot(RimeJniBridge.nativeReplaceInput(id, query, maxCandidates))
      val matchIdx = again.candidates.indexOfFirst { it.text == targetText }
      if (matchIdx >= 0) {
        val sel = decodeSnapshot(RimeJniBridge.nativeSelectCandidate(id, matchIdx, maxCandidates))
        if (sel.committedText != null) {
          RimeJniBridge.nativeConfirmCommit(id)
        }
      }
    }

    val refreshed = decodeSnapshot(RimeJniBridge.nativeReplaceInput(id, query, maxCandidates))
    return true to refreshed
  }

  @Synchronized
  override fun setTraditionalMode(enabled: Boolean) {
    traditionalEnabled = enabled
    if (initialized) {
      RimeJniBridge.nativeSetTraditional(enabled)
    }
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
    if (reinit) {
      RimeJniBridge.nativeSetTraditional(traditionalEnabled)
    }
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
      val list = ArrayList<CandidateItem>((payload.size - 3) / 3)
      var i = 3
      var idx = 0
      while (i + 2 < payload.size) {
        list.add(
          CandidateItem(
            index = idx++,
            text = payload[i],
            comment = payload[i + 1],
            isUserPhrase = payload[i + 2] == "1",
          )
        )
        i += 3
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
