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
    assertTrue("Precompiled OpenCC sukey_s2t.json must exist", File(sharedRimeDir, "opencc/sukey_s2t.json").isFile)
    assertTrue("Precompiled OpenCC STPhrases.ocd2 must exist", File(sharedRimeDir, "opencc/STPhrases.ocd2").isFile)
    assertTrue("Precompiled OpenCC STCharacters.ocd2 must exist", File(sharedRimeDir, "opencc/STCharacters.ocd2").isFile)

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
    session.startSession(InputScene.NORMAL, LayoutMode.QWERTY_26, userLearningEnabled = true)
    val qwertyState = session.onTextSequence("nihao")
    val qwertyTexts = qwertyState.candidates.take(9).map { it.text }
    assertTrue("26-key 'nihao' first screen must contain 你好, actual=$qwertyTexts", "你好" in qwertyTexts)

    val niHaoIdx26 = qwertyState.candidates.indexOfFirst { it.text == "你好" }
    val afterSelect26 = session.selectCandidate(niHaoIdx26)
    assertEquals(listOf("你好"), committedHistory)
    assertEquals("", afterSelect26.rawInput)
    assertTrue(afterSelect26.candidates.isEmpty())

    val (consumedAfterCommit, _) = session.onBackspace()
    assertFalse(consumedAfterCommit)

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

    val s64 = session.onTextSequence("64")
    assertTrue("Syllable options for 64 must include ni", "ni" in s64.syllableOptions)
    assertTrue("Syllable options for 64 must include mi", "mi" in s64.syllableOptions)

    val lockedNi = session.lockT9Syllable("ni")
    assertEquals(listOf("ni"), lockedNi.lockedSyllables)
    assertTrue("Locking 'ni' must surface 你", lockedNi.candidates.any { it.text == "你" })
    assertFalse("Locking 'ni' must exclude 米", lockedNi.candidates.take(5).any { it.text == "米" })

    val (consumedUnlock, unlocked64) = session.onBackspace()
    assertTrue(consumedUnlock)
    assertTrue(unlocked64.lockedSyllables.isEmpty())
    assertEquals("64", unlocked64.rawInput)

    val lockedMi = session.lockT9Syllable("mi")
    assertEquals(listOf("mi"), lockedMi.lockedSyllables)
    assertTrue("Locking 'mi' must surface 米", lockedMi.candidates.any { it.text == "米" })
    assertFalse("Locking 'mi' must exclude 你", lockedMi.candidates.take(5).any { it.text == "你" })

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

    fun composeSyntheticPhrase(pinyin: String, chars: List<String>) {
      var st = session.onTextSequence(pinyin)
      for (targetChar in chars) {
        val idx = st.candidates.indexOfFirst { it.text == targetChar }
        assertTrue("Expected candidate '$targetChar' in ${st.candidates.map { it.text }}", idx >= 0)
        st = session.selectCandidate(idx)
      }
    }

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

    session.startSession(InputScene.NORMAL, LayoutMode.QWERTY_26, userLearningEnabled = true)
    composeSyntheticPhrase("sujianceshi", listOf("素", "键", "测", "试"))
    assertEquals(listOf("素键测试"), committedHistory)

    val learnedNormal = session.onTextSequence("sujianceshi")
    assertTrue(
      "Confirmed normal commit MUST learn 素键测试: ${learnedNormal.candidates.take(5).map { it.text }}",
      learnedNormal.candidates.any { it.text == "素键测试" },
    )
    session.finishSession()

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

    committedHistory.clear()
    session.startSession(InputScene.NORMAL, LayoutMode.QWERTY_26, userLearningEnabled = true)
    session.selectCandidate(index = 0, expectedEditorEpoch = stateEpochA.editorEpoch)
    assertTrue("Stale editor epoch selection must be rejected", committedHistory.isEmpty())

    preferences.setLearningEnabled(true, session)
    assertTrue("clearAllPersonalData must succeed", preferences.clearAllPersonalData(engine, session))

    session.startSession(InputScene.NORMAL, LayoutMode.QWERTY_26, userLearningEnabled = true)
    val afterErase = session.onTextSequence("sujianceshi")
    assertFalse(
      "clearAllPersonalData must erase 素键测试 and restore clean baseline",
      afterErase.candidates.any { it.text == "素键测试" },
    )
  }

  @Test
  fun recentEmojiRequiresSuccessfulDeliveryAndPersonalization() {
    session.startSession(InputScene.NORMAL, userLearningEnabled = true)
    val (delivered, normal) = session.onSymbolText("🌙")
    assertTrue(delivered)
    preferences.recordRecentEmoji("🌙", normal.learningPermitted)
    assertEquals("🌙", preferences.getRecentEmojis(normal.learningPermitted).first())

    allowCommitDelivery = false
    assertFalse(session.onSymbolText("🎁").first)
    allowCommitDelivery = true
    for (scene in listOf(InputScene.PASSWORD, InputScene.NO_PERSONALIZED_LEARNING, InputScene.NORMAL)) {
      val restricted = session.startSession(scene, userLearningEnabled = scene != InputScene.NORMAL)
      assertFalse(restricted.learningPermitted)
      assertEquals(LocalPreferences.DEFAULT_RECENT_EMOJIS, preferences.getRecentEmojis(restricted.learningPermitted))
      preferences.recordRecentEmoji("🎁", restricted.learningPermitted)
    }
    val reloaded = LocalPreferences(File(tempUserRoot, "prefs/sukey.properties"))
    assertEquals("🌙", reloaded.getRecentEmojis(learningPermitted = true).first())
    assertFalse("🎁" in reloaded.getRecentEmojis(learningPermitted = true))
  }

  @Test
  fun ks01_singleLearnedCandidateDeletionPinningAndSafetyGuards() {
    session.startSession(InputScene.NORMAL, LayoutMode.QWERTY_26, userLearningEnabled = true)

    // 1. Builtin system dictionary candidate must NOT be deletable
    val builtinNiHao = session.onTextSequence("nihao")
    val builtinIdx = builtinNiHao.candidates.indexOfFirst { it.text == "你好" }
    assertTrue(builtinIdx >= 0)
    assertFalse("Builtin dictionary candidate must not be flagged isUserPhrase", builtinNiHao.candidates[builtinIdx].isUserPhrase)
    val (deletedBuiltin, afterBuiltinAttempt) = session.deleteLearnedCandidate(builtinIdx)
    assertFalse("Deleting builtin dictionary entry must be rejected", deletedBuiltin)
    assertTrue("Builtin 你好 must remain present", afterBuiltinAttempt.candidates.any { it.text == "你好" })
    session.resetComposition()

    // 2. Compose custom phrase 素键测试, confirm it is flagged isUserPhrase, then delete ONLY that single word
    var st = session.onTextSequence("sujianceshi")
    for (ch in listOf("素", "键", "测", "试")) {
      val idx = st.candidates.indexOfFirst { it.text == ch }
      assertTrue(idx >= 0)
      st = session.selectCandidate(idx)
    }

    val learnedState = session.onTextSequence("sujianceshi")
    val learnedIdx = learnedState.candidates.indexOfFirst { it.text == "素键测试" }
    assertTrue("Learned phrase 素键测试 must appear, actual=${learnedState.candidates.take(5)}", learnedIdx >= 0)
    assertTrue("Learned phrase 素键测试 must carry isUserPhrase=true", learnedState.candidates[learnedIdx].isUserPhrase)

    // Incognito session must reject deleteLearnedCandidate
    session.startSession(InputScene.NO_PERSONALIZED_LEARNING, LayoutMode.QWERTY_26, userLearningEnabled = true)
    session.onTextSequence("nihao")
    val (deletedInIncognito, _) = session.deleteLearnedCandidate(0)
    assertFalse("Incognito session must reject deleteLearnedCandidate", deletedInIncognito)

    // Back in normal session: delete 素键测试 in-place while composing
    session.startSession(InputScene.NORMAL, LayoutMode.QWERTY_26, userLearningEnabled = true)
    val beforeDel = session.onTextSequence("sujianceshi")
    val delIdx = beforeDel.candidates.indexOfFirst { it.text == "素键测试" }
    assertTrue(delIdx >= 0)
    val (deletedOk, afterDel) = session.deleteLearnedCandidate(delIdx)
    assertTrue("Single user phrase deletion must succeed", deletedOk)
    assertEquals("Active rawInput must stay intact after candidate deletion", "sujianceshi", afterDel.rawInput)
    assertFalse(
      "Deleted user phrase 素键测试 must disappear immediately from candidates: ${afterDel.candidates.take(5)}",
      afterDel.candidates.any { it.text == "素键测试" },
    )
    session.resetComposition()

    // 3. Pin a non-primary single-syllable candidate to #0 without committing to editor, then unpin/delete it
    committedHistory.clear()
    val niBeforePin = session.onTextSequence("ni")
    assertTrue(niBeforePin.candidates.size >= 3)
    val targetPinWord = niBeforePin.candidates[2].text
    val (pinnedOk, niAfterPin) = session.pinCandidateToTop(2)
    assertTrue("Pinning candidate must succeed", pinnedOk)
    assertTrue("Pinning must NOT commit text to editor", committedHistory.isEmpty())
    assertEquals("Pinned candidate must move to #0", targetPinWord, niAfterPin.candidates.first().text)
    assertTrue("Pinned candidate must now be marked isUserPhrase", niAfterPin.candidates.first().isUserPhrase)

    val (unpinnedOk, niAfterUnpin) = session.deleteLearnedCandidate(0)
    assertTrue("Deleting pinned candidate must restore default baseline", unpinnedOk)
    assertFalse(niAfterUnpin.candidates.first().text == targetPinWord && niAfterUnpin.candidates.first().isUserPhrase)
  }

  @Test
  fun ks01_openCcPhraseLevelSimplifiedToTraditionalAndMidCompositionSwitch() {
    // 1. Mid-composition switch from Simplified to Traditional
    session.startSession(
      InputScene.NORMAL,
      LayoutMode.QWERTY_26,
      userLearningEnabled = true,
      initialTraditional = false,
    )
    val simpSentence = session.onTextSequence("jintiantianqihenhao")
    assertTrue(
      "Simplified sentence must contain 今天天气很好, actual=${simpSentence.candidates.take(5).map { it.text }}",
      simpSentence.candidates.take(5).any { it.text == "今天天气很好" },
    )

    val tradMidSwitch = session.setTraditionalMode(true)
    assertTrue(tradMidSwitch.traditionalMode)
    assertEquals("jintiantianqihenhao", tradMidSwitch.rawInput)
    assertTrue(
      "Mid-composition Traditional switch must convert to 今天天氣很好, actual=${tradMidSwitch.candidates.take(5).map { it.text }}",
      tradMidSwitch.candidates.take(5).any { it.text == "今天天氣很好" },
    )
    session.resetComposition()

    // 2. OpenCC phrase-level polysemy disambiguation: 發現 vs 頭髮 vs 後面
    val faXian = session.onTextSequence("faxian")
    assertTrue(
      "OpenCC must convert 发现 -> 發現, actual=${faXian.candidates.take(5).map { it.text }}",
      faXian.candidates.take(5).any { it.text == "發現" },
    )
    session.resetComposition()

    val touFa = session.onTextSequence("toufa")
    assertTrue(
      "OpenCC must disambiguate 头发 -> 頭髮 (not 頭發), actual=${touFa.candidates.take(5).map { it.text }}",
      touFa.candidates.take(5).any { it.text == "頭髮" },
    )
    assertFalse(
      "OpenCC must NOT misconvert 头发 to 頭發",
      touFa.candidates.take(3).any { it.text == "頭發" },
    )
    session.resetComposition()

    val houMian = session.onTextSequence("houmian")
    assertTrue(
      "OpenCC must disambiguate 后面 -> 後面, actual=${houMian.candidates.take(5).map { it.text }}",
      houMian.candidates.take(5).any { it.text == "後面" },
    )
    session.resetComposition()

    // 3. Nine-key (T9) Traditional output also works via shared OpenCC filter
    session.switchLayout(LayoutMode.PINYIN_T9)
    val t9FaXian = session.onTextSequence("329426")
    assertTrue(
      "9-key 329426 in Traditional mode must surface 發現, actual=${t9FaXian.candidates.take(8).map { it.text }}",
      t9FaXian.candidates.take(8).any { it.text == "發現" },
    )
  }
}
