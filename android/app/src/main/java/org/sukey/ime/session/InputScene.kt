// SPDX-License-Identifier: GPL-3.0-only
package org.sukey.ime.session

enum class InputScene {
  NORMAL,
  NO_PERSONALIZED_LEARNING,
  PASSWORD,
}

/**
 * Classifies Android EditorInfo bitmasks without coupling pure JVM session logic to Android Views.
 * Unknown or unverified input classes conservatively fall back to [InputScene.NO_PERSONALIZED_LEARNING].
 */
object EditorSceneClassifier {
  const val TYPE_MASK_CLASS = 0x0000000f
  const val TYPE_MASK_VARIATION = 0x00000ff0

  const val TYPE_NULL = 0x00000000
  const val TYPE_CLASS_TEXT = 0x00000001
  const val TYPE_CLASS_NUMBER = 0x00000002

  const val IME_FLAG_NO_PERSONALIZED_LEARNING = 0x01000000

  // Android InputType variation bitmasks for hidden, visible, web, and numeric credential fields.
  private fun isCredentialField(clazz: Int, variation: Int): Boolean {
    if (clazz == TYPE_CLASS_TEXT) {
      return variation == 0x00000080 || variation == 0x00000090 || variation == 0x000000e0
    }
    if (clazz == TYPE_CLASS_NUMBER) {
      return variation == 0x00000010
    }
    return false
  }

  fun classify(inputType: Int, imeOptions: Int): InputScene {
    val clazz = inputType and TYPE_MASK_CLASS
    val variation = inputType and TYPE_MASK_VARIATION

    if (isCredentialField(clazz, variation)) {
      return InputScene.PASSWORD
    }
    if ((imeOptions and IME_FLAG_NO_PERSONALIZED_LEARNING) != 0) {
      return InputScene.NO_PERSONALIZED_LEARNING
    }
    if (clazz != TYPE_CLASS_TEXT) {
      return InputScene.NO_PERSONALIZED_LEARNING
    }
    return InputScene.NORMAL
  }
}
