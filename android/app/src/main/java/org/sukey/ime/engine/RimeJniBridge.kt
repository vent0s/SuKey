// SPDX-License-Identifier: GPL-3.0-only
package org.sukey.ime.engine

import java.io.File

internal object RimeJniBridge {
  @Volatile
  private var loaded = false

  @Synchronized
  fun ensureLoaded() {
    if (loaded) return
    val explicitPath = System.getProperty("sukey.native.lib.path")?.trim().orEmpty()
    if (explicitPath.isNotEmpty()) {
      val file = File(explicitPath)
      require(file.isFile) { "Configured sukey.native.lib.path does not exist" }
      System.load(file.absolutePath)
    } else {
      System.loadLibrary("sukey_rime_jni")
    }
    loaded = true
  }

  @JvmStatic
  external fun nativeInitialize(sharedDataDir: String, userDataDir: String): Boolean

  /**
   * Replaces composition input in the session bound to [schemaId] and returns an encoded array:
   * `[0] = rawInput`, `[1] = preedit`, `[2] = committedText (or empty)`,
   * followed by triples `[text_i, comment_i, isUserPhrase_i ("1"|"0")]` for each candidate.
   */
  @JvmStatic
  external fun nativeReplaceInput(schemaId: String, input: String, maxCandidates: Int): Array<String>

  @JvmStatic
  external fun nativeGetSnapshot(schemaId: String, maxCandidates: Int): Array<String>

  @JvmStatic
  external fun nativeSelectCandidate(schemaId: String, index: Int, maxCandidates: Int): Array<String>

  @JvmStatic
  external fun nativeDeleteCandidate(schemaId: String, index: Int): Boolean

  @JvmStatic
  external fun nativeSetTraditional(enabled: Boolean)

  @JvmStatic
  external fun nativeConfirmCommit(schemaId: String)

  @JvmStatic
  external fun nativeRollbackCommit(schemaId: String): Boolean

  @JvmStatic
  external fun nativeResetSession(schemaId: String)

  @JvmStatic
  external fun nativeFinalize()
}
