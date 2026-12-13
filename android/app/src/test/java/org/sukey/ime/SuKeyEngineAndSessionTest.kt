// SPDX-License-Identifier: GPL-3.0-only
package org.sukey.ime

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.sukey.ime.engine.RimeInputEngine
import org.sukey.ime.session.EditorSceneClassifier
import org.sukey.ime.session.InputScene
import org.sukey.ime.session.InputSessionController
import org.sukey.ime.session.LayoutMode
import org.sukey.ime.settings.LocalPreferences
import java.io.File
import java.nio.file.Files

class SuKeyEngineAndSessionTest {
  private lateinit var tempUserRoot: File
  private lateinit var sharedRimeDir: File
  private lateinit var engine: RimeInputEngine
  private lateinit var preferences: LocalPreferences
  private val committedHistory = ArrayList<String>()
  private var allowCommitDelivery = true
  private lateinit var session: InputSessionController

  @Before
  fun setUp() {
    val prebuiltProp = System.getProperty("sukey.prebuilt.rime.dir").orEmpty()
    require(prebuiltProp.isNotEmpty()) { "Missing sukey.prebuilt.rime.dir system property" }
    sharedRimeDir = File(prebuiltProp)
    assertTrue("Precompiled table.bin must exist", File(sharedRimeDir, "build/pinyin_simp.table.bin").isFile)
    assertTrue("Precompiled 26-key prism.bin must exist", File(sharedRimeDir, "build/sukey_pinyin.prism.bin").isFile)
    assertTrue("Precompiled 9-key prism.bin must exist", File(sharedRimeDir, "build/sukey_t9_pinyin.prism.bin").isFile)

    tempUserRoot = Files.createTempDirectory("sukey-rime-unit-").toFile()
    val userRimeDir = File(tempUserRoot, "rime-user")
    preferences = LocalPreferences(File(tempUserRoot, "prefs/sukey.properties"))
    engine = RimeInputEngine()
    assertTrue("RimeInputEngine failed to initialize", engine.initialize(sharedRimeDir, userRimeDir))

    committedHistory.clear()
    allowCommitDelivery = true
    session = InputSessionController(engine) { _, text ->
      if (allowCommitDelivery) {
        committedHistory.add(text)
        true
      } else {
        false
      }
    }
  }

  @After
  fun tearDown() {
    if (::engine.isInitialized) {
      engine.close()
    }
    if (::tempUserRoot.isInitialized) {
      tempUserRoot.deleteRecursively()
    }
  }

  @Test
  fun cs01_fullPinyin26KeyAndNineKey64426ProduceNiHaoAndSingleCommit() {
    // 1. 26-key full Pinyin: nihao -> 你好
    session.startSession(InputScene.NORMAL, LayoutMode.QWERTY_26, userLearningEnabled = true)
    val qwertyState = session.onTextSequence("nihao")
    val qwertyTexts = qwertyState.candidates.take(9).map { it.text }
    assertTrue("26-key 'nihao' first screen must contain 你好, actual=$qwertyTexts", "你好" in qwertyTexts)

    val niHaoIdx26 = qwertyState.candidates.indexOfFirst { it.text == "你好" }
    val afterSelect26 = session.selectCandidate(niHaoIdx26)
    assertEquals(listOf("你好"), committedHistory)
    assertEquals("", afterSelect26.rawInput)
    assertTrue(afterSelect26.candidates.isEmpty())

    // Backspace after commit should not consume composition (delegates to editor delete)
    val (consumedAfterCommit, _) = session.onBackspace()
    assertFalse(consumedAfterCommit)

    // 2. 9-key T9 Pinyin: 64426 -> 你好
    committedHistory.clear()
    session.switchLayout(LayoutMode.PINYIN_T9)
    val t9State = session.onTextSequence("64426")
    val t9Texts = t9State.candidates.take(9).map { it.text }
    assertTrue("9-key '64426' first screen must contain 你好, actual=$t9Texts", "你好" in t9Texts)

    val niHaoIdxT9 = t9State.candidates.indexOfFirst { it.text == "你好" }
    val afterSelectT9 = session.selectCandidate(niHaoIdxT9)
    assertEquals(listOf("你好"), committedHistory)
    assertEquals("", afterSelectT9.rawInput)
  }

  @Test
  fun cs02_nineKeyAmbiguity64And9464SyllableLockAndBackspaceUnlock() {
    session.startSession(InputScene.NORMAL, LayoutMode.PINYIN_T9, userLearningEnabled = true)

    // 1. Ambiguous 64 -> ni vs mi
    val s64 = session.onTextSequence("64")
    assertTrue("Syllable options for 64 must include ni", "ni" in s64.syllableOptions)
    assertTrue("Syllable options for 64 must include mi", "mi" in s64.syllableOptions)

    val lockedNi = session.lockT9Syllable("ni")
    assertEquals(listOf("ni"), lockedNi.lockedSyllables)
    assertTrue("Locking 'ni' must surface 你", lockedNi.candidates.any { it.text == "你" })
    assertFalse("Locking 'ni' must exclude 米", lockedNi.candidates.take(5).any { it.text == "米" })

    // Backspace unlocks 'ni' back to raw '64' without switching to 26-key layout
    val (consumedUnlock, unlocked64) = session.onBackspace()
    assertTrue(consumedUnlock)
    assertTrue(unlocked64.lockedSyllables.isEmpty())
    assertEquals("64", unlocked64.rawInput)

    val lockedMi = session.lockT9Syllable("mi")
    assertEquals(listOf("mi"), lockedMi.lockedSyllables)
    assertTrue("Locking 'mi' must surface 米", lockedMi.candidates.any { it.text == "米" })
    assertFalse("Locking 'mi' must exclude 你", lockedMi.candidates.take(5).any { it.text == "你" })

    // 2. Ambiguous 9464 -> xing vs ying
    session.startSession(InputScene.NORMAL, LayoutMode.PINYIN_T9, userLearningEnabled = true)
    val s9464 = session.onTextSequence("9464")
    assertTrue("Syllable options for 9464 must include xing", "xing" in s9464.syllableOptions)
    assertTrue("Syllable options for 9464 must include ying", "ying" in s9464.syllableOptions)

    val lockedXing = session.lockT9Syllable("xing")
    assertTrue("Locking 'xing' must surface 行", lockedXing.candidates.any { it.text == "行" })

    session.onBackspace()
    val lockedYing = session.lockT9Syllable("ying")
    assertTrue("Locking 'ying' must surface 赢", lockedYing.candidates.any { it.text == "赢" })
  }

  @Test
  fun cs06_dualSessionLearningIsolationRollbackCredentialPassThroughAndErase() {
    // 1. Credential scene classification and direct pass-through (zero candidates, zero engine learning)
    val credentialScene = EditorSceneClassifier.classify(
      inputType = EditorSceneClassifier.TYPE_CLASS_TEXT or 0x00000080,
      imeOptions = 0,
    )
    assertEquals(InputScene.PASSWORD, credentialScene)

    session.startSession(credentialScene, LayoutMode.QWERTY_26, userLearningEnabled = true)
    val credState = session.onTextSequence("abc1")
    assertTrue(credState.candidates.isEmpty())
    assertEquals("", credState.rawInput)
    assertEquals(listOf("a", "b", "c", "1"), committedHistory)
    committedHistory.clear()

    // Helper that composes a custom 4-character synthetic phrase step by step in the active session
    fun composeSyntheticPhrase(pinyin: String, chars: List<String>) {
      var st = session.onTextSequence(pinyin)
      for (targetChar in chars) {
        val idx = st.candidates.indexOfFirst { it.text == targetChar }
        assertTrue("Expected candidate '$targetChar' in ${st.candidates.map { it.text }}", idx >= 0)
        st = session.selectCandidate(idx)
      }
    }

    // 2. Failed commitText must rollback pending transaction and NOT pollute userdb
    session.startSession(InputScene.NORMAL, LayoutMode.QWERTY_26, userLearningEnabled = true)
    allowCommitDelivery = false
    repeat(3) {
      composeSyntheticPhrase("sujianceshi", listOf("素", "键", "测", "试"))
    }
    assertTrue("No text should be recorded when commitSink fails", committedHistory.isEmpty())

    allowCommitDelivery = true
    val afterRollbackCheck = session.onTextSequence("sujianceshi")
    assertFalse(
      "Rolled-back commit must NOT learn 素键测试: ${afterRollbackCheck.candidates.take(5).map { it.text }}",
      afterRollbackCheck.candidates.any { it.text == "素键测试" },
    )
    session.finishSession()

    // 3. Normal editor with learning enabled learns synthetic phrase after confirmed commit
    session.startSession(InputScene.NORMAL, LayoutMode.QWERTY_26, userLearningEnabled = true)
    composeSyntheticPhrase("sujianceshi", listOf("素", "键", "测", "试"))
    assertEquals(listOf("素键测试"), committedHistory)

    val learnedNormal = session.onTextSequence("sujianceshi")
    assertTrue(
      "Confirmed normal commit MUST learn 素键测试: ${learnedNormal.candidates.take(5).map { it.text }}",
      learnedNormal.candidates.any { it.text == "素键测试" },
    )
    session.finishSession()

    // 4. IME_FLAG_NO_PERSONALIZED_LEARNING must NEITHER read NOR write personal userdb
    val noLearnScene = EditorSceneClassifier.classify(
      inputType = EditorSceneClassifier.TYPE_CLASS_TEXT,
      imeOptions = EditorSceneClassifier.IME_FLAG_NO_PERSONALIZED_LEARNING,
    )
    assertEquals(InputScene.NO_PERSONALIZED_LEARNING, noLearnScene)

    session.startSession(noLearnScene, LayoutMode.QWERTY_26, userLearningEnabled = true)
    val cleanQuery = session.onTextSequence("sujianceshi")
    assertFalse(
      "NO_PERSONALIZED_LEARNING must NOT read personal learned phrase 素键测试",
      cleanQuery.candidates.any { it.text == "素键测试" },
    )
    session.finishSession()

    // Compose another synthetic phrase inside NO_PERSONALIZED_LEARNING and verify zero write
    committedHistory.clear()
    session.startSession(noLearnScene, LayoutMode.QWERTY_26, userLearningEnabled = true)
    composeSyntheticPhrase("ceshisujian", listOf("测", "试", "素", "键"))
    assertEquals(listOf("测试素键"), committedHistory)
    session.finishSession()

    session.startSession(InputScene.NORMAL, LayoutMode.QWERTY_26, userLearningEnabled = true)
    val verifyZeroWrite = session.onTextSequence("ceshisujian")
    assertFalse(
      "NO_PERSONALIZED_LEARNING must NOT write 测试素键 into personal userdb",
      verifyZeroWrite.candidates.any { it.text == "测试素键" },
    )
    session.finishSession()

    // 5. Turning learning switch OFF also isolates personal userdb; stale epoch cannot commit
    preferences.setLearningEnabled(false, session)
    val stateEpochA = session.startSession(
      InputScene.NORMAL,
      LayoutMode.QWERTY_26,
      userLearningEnabled = preferences.isLearningEnabled(),
    )
    val offQuery = session.onTextSequence("sujianceshi")
    assertFalse(
      "Disabling learning switch must stop reading personal userdb",
      offQuery.candidates.any { it.text == "素键测试" },
    )

    // Switch editor (advancing epoch) and confirm stale epoch selection is dropped
    committedHistory.clear()
    session.startSession(InputScene.NORMAL, LayoutMode.QWERTY_26, userLearningEnabled = true)
    session.selectCandidate(index = 0, expectedEditorEpoch = stateEpochA.editorEpoch)
    assertTrue("Stale editor epoch selection must be rejected", committedHistory.isEmpty())

    // 6. Full personal data erasure restores clean baseline even when learning is re-enabled
    preferences.setLearningEnabled(true, session)
    assertTrue("clearAllPersonalData must succeed", preferences.clearAllPersonalData(engine, session))

    session.startSession(InputScene.NORMAL, LayoutMode.QWERTY_26, userLearningEnabled = true)
    val afterErase = session.onTextSequence("sujianceshi")
    assertFalse(
      "clearAllPersonalData must erase 素键测试 and restore clean baseline",
      afterErase.candidates.any { it.text == "素键测试" },
    )
  }
}
