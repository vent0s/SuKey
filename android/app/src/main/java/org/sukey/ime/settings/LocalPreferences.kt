// SPDX-License-Identifier: GPL-3.0-only
package org.sukey.ime.settings

import org.sukey.ime.engine.InputEngine
import org.sukey.ime.session.InputSessionController
import org.sukey.ime.session.LayoutMode
import java.io.File
import java.util.Properties

/**
 * Stores local preferences inside a no-backup private directory and coordinates full personal data erasure.
 */
class LocalPreferences(
  private val storageFile: File,
) {
  private var defaultLayout: LayoutMode = LayoutMode.QWERTY_26
  private var learningEnabled: Boolean = true

  init {
    load()
  }

  @Synchronized
  fun isLearningEnabled(): Boolean = learningEnabled

  @Synchronized
  fun setLearningEnabled(enabled: Boolean, sessionController: InputSessionController? = null) {
    learningEnabled = enabled
    persist()
    sessionController?.setLearningEnabled(enabled)
  }

  @Synchronized
  fun getDefaultLayout(): LayoutMode = defaultLayout

  @Synchronized
  fun setDefaultLayout(layout: LayoutMode) {
    defaultLayout = layout
    persist()
  }

  @Synchronized
  fun clearAllPersonalData(
    engine: InputEngine,
    sessionController: InputSessionController? = null,
  ): Boolean {
    sessionController?.finishSession()
    return engine.clearPersonalData()
  }

  private fun load() {
    if (!storageFile.isFile) return
    val props = Properties()
    storageFile.inputStream().use { props.load(it) }
    learningEnabled = props.getProperty("learning_enabled", "true").toBooleanStrictOrNull() ?: true
    defaultLayout = runCatching {
      LayoutMode.valueOf(props.getProperty("default_layout", LayoutMode.QWERTY_26.name))
    }.getOrDefault(LayoutMode.QWERTY_26)
  }

  private fun persist() {
    storageFile.parentFile?.mkdirs()
    val props = Properties()
    props.setProperty("learning_enabled", learningEnabled.toString())
    props.setProperty("default_layout", defaultLayout.name)
    storageFile.outputStream().use { props.store(it, "SuKey local preferences") }
  }
}
