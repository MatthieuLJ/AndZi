package com.matthieu.zi_app.ui

import androidx.compose.foundation.layout.size
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.matthieu.zi_app.ComposeTestActivity
import com.matthieu.zi_app.Vocabulary
import com.matthieu.zi_app.ui.dictionary.DictionaryResultCard
import com.matthieu.zi_app.ui.dictionary.WordDetailSheetContent
import com.matthieu.zi_app.ui.theme.AndZiTheme
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class DictionaryScreenTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComposeTestActivity>()

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        com.matthieu.zi_app.Pinyin.prepare_pinyin_process()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testWordDetailSheetContent_displaysMultiCharWordAndPinyinBelow() {
        val word = Vocabulary(
            "普通话",
            "pu3tong1hua4",
            arrayListOf("Mandarin Chinese", "Standard Chinese")
        )

        var studyClicked = false
        var toggledTranslation: String? = null

        composeTestRule.setContent {
            AndZiTheme {
                WordDetailSheetContent(
                    word = word,
                    polyReadings = emptyList(),
                    constituents = listOf("普", "通", "话"),
                    compounds = emptyList(),
                    isInStudy = false,
                    currentBox = null,
                    selectedTranslations = setOf("Mandarin Chinese"),
                    onToggleStudy = { studyClicked = true },
                    onToggleTranslation = { toggledTranslation = it },
                    onSelectConstituent = {},
                    onSelectCompound = {}
                )
            }
        }

        // Verify Chinese word, Pinyin, and Definitions
        composeTestRule.onNodeWithText("普通话").assertExists()
        composeTestRule.onNodeWithText("pǔtōnghuà").assertExists()
        composeTestRule.onNodeWithText("1. Mandarin Chinese").assertExists()
        composeTestRule.onNodeWithText("In Study").assertExists()
        composeTestRule.onNodeWithText("2. Standard Chinese").assertExists()

        // Verify clicking translation triggers onToggleTranslation
        composeTestRule.onNodeWithText("2. Standard Chinese").performClick()
        org.junit.Assert.assertEquals("Standard Chinese", toggledTranslation)

        // Verify Study button exists and can be clicked
        val studyButton = composeTestRule.onNodeWithText("Study").assertExists()
        studyButton.performClick()
        assertTrue(studyClicked)
    }

    @Test
    fun testWordDetailSheetContent_whenStudying_showsStudyingButtonAndBoxBadge() {
        val word = Vocabulary(
            "图书馆",
            "tu2shu1guan3",
            arrayListOf("library")
        )

        composeTestRule.setContent {
            AndZiTheme {
                WordDetailSheetContent(
                    word = word,
                    polyReadings = emptyList(),
                    constituents = listOf("图", "书", "馆"),
                    compounds = emptyList(),
                    isInStudy = true,
                    currentBox = 3,
                    selectedTranslations = setOf("library"),
                    onToggleStudy = {},
                    onToggleTranslation = {},
                    onSelectConstituent = {},
                    onSelectCompound = {}
                )
            }
        }

        // Verify Chinese word and Pinyin
        composeTestRule.onNodeWithText("图书馆").assertExists()
        composeTestRule.onNodeWithText("túshūguǎn").assertExists()

        // Verify "SRS: Box 3" badge and "Studying" button
        composeTestRule.onNodeWithText("SRS: Box 3").assertExists()
        composeTestRule.onNodeWithText("Studying").assertExists().assertHasClickAction()
    }

    @Test
    fun testDictionaryResultCard_rendersMultiCharWord() {
        val word = Vocabulary(
            "对不起",
            "dui4bu5qi3",
            arrayListOf("I'm sorry", "excuse me")
        )

        var cardClicked = false

        composeTestRule.setContent {
            AndZiTheme {
                DictionaryResultCard(
                    word = word,
                    onClick = { cardClicked = true }
                )
            }
        }

        composeTestRule.onNodeWithText("对不起").assertExists()
        composeTestRule.onNodeWithText("duìbuqǐ").assertExists()
        composeTestRule.onNodeWithText("I'm sorry; excuse me").assertExists()

        composeTestRule.onNodeWithText("对不起").performClick()
        assertTrue(cardClicked)
    }

    @Test
    fun testDictionaryScreen_startsEmptyAndSuggestsOnlyWhenDiceClicked() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val dictDb = com.matthieu.zi_app.data.local.AndZiDatabase.createInMemory(context)
        val userDb = com.matthieu.zi_app.data.local.AndZiDatabase.createInMemory(context)
        val dictRepo = com.matthieu.zi_app.data.repository.VocabularyRepository(dictDb.vocabularyDao())
        val userVocRepo = com.matthieu.zi_app.data.repository.VocabularyRepository(userDb.vocabularyDao())
        val studyRepo = com.matthieu.zi_app.data.repository.StudyRepository(userDb.leitnerDao())

        kotlinx.coroutines.runBlocking {
            dictRepo.insertHskVocab(
                listOf(
                    com.matthieu.zi_app.data.local.entity.HskVocabEntity("学生", hskLevel = 1, freqRank = 100, isChar = 0)
                )
            )
            dictRepo.addVocabulary(Vocabulary("学生", "xue2sheng1", arrayListOf("student")))
        }

        val viewModel = com.matthieu.zi_app.ui.dictionary.DictionaryViewModel(
            dictRepo,
            userVocRepo,
            studyRepo,
            debounceMillis = 0L,
            random = kotlin.random.Random(7)
        )

        val showScreen = androidx.compose.runtime.mutableStateOf(true)

        composeTestRule.setContent {
            AndZiTheme {
                if (showScreen.value) {
                    com.matthieu.zi_app.ui.dictionary.DictionaryScreen(viewModel = viewModel)
                }
            }
        }
        composeTestRule.waitForIdle()

        // 1. Initially search bar is empty: no suggestion banner, HSK Curriculum view is visible
        org.junit.Assert.assertEquals("", viewModel.uiState.value.query)
        org.junit.Assert.assertFalse(viewModel.uiState.value.isAutoSuggested)
        composeTestRule.onNodeWithText("Search Hanzi, Pinyin (ni3hao3), or English...").assertExists()
        composeTestRule.onNodeWithText("HSK Curriculum").assertExists()
        composeTestRule.onNodeWithText("✨ Suggested for you").assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription("Clear").assertDoesNotExist()

        // Dice face is valid and never 4
        val initialFace = viewModel.uiState.value.diceFace
        assertTrue(initialFace in com.matthieu.zi_app.ui.dictionary.VALID_DICE_FACES)
        org.junit.Assert.assertNotEquals(4, initialFace)

        val diceButton = composeTestRule.onNodeWithContentDescription("Suggest another word")
            .assertExists()
            .assertHasClickAction()
        val stateDesc = diceButton.fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.StateDescription]
        org.junit.Assert.assertEquals("Dice face $initialFace", stateDesc)

        // 2. Reopening the screen multiple times rolls random faces and never 4
        val facesAcrossOpens = mutableSetOf(initialFace)
        repeat(25) {
            composeTestRule.runOnIdle { showScreen.value = false }
            composeTestRule.waitForIdle()
            composeTestRule.runOnIdle { showScreen.value = true }
            composeTestRule.waitForIdle()

            val face = viewModel.uiState.value.diceFace
            org.junit.Assert.assertNotEquals(4, face)
            assertTrue(face in com.matthieu.zi_app.ui.dictionary.VALID_DICE_FACES)
            facesAcrossOpens.add(face)
        }
        assertTrue("Dice should show multiple random faces across page opens", facesAcrossOpens.size > 1)

        // Still empty before clicking the dice!
        org.junit.Assert.assertEquals("", viewModel.uiState.value.query)
        composeTestRule.onNodeWithText("✨ Suggested for you").assertDoesNotExist()

        // 3. Clicking the dice suggests a word
        composeTestRule.onNodeWithContentDescription("Suggest another word").performClick()

        composeTestRule.waitUntil(3000) {
            viewModel.uiState.value.isAutoSuggested && viewModel.uiState.value.suggestedWord != null && !viewModel.uiState.value.isSearching
        }
        composeTestRule.waitForIdle()

        org.junit.Assert.assertEquals("学生", viewModel.uiState.value.query)
        composeTestRule.onNodeWithText("✨ Suggested for you").assertExists()
        composeTestRule.onNodeWithText("student").assertExists()

        // Defensive check: diceFaceImageVector never returns DiceFace4
        org.junit.Assert.assertNotEquals("DiceFace4", com.matthieu.zi_app.ui.dictionary.diceFaceImageVector(4).name)

        dictDb.close()
        userDb.close()
    }

    @Test
    fun testWordDetailSheetContent_withManyTranslations_canScrollAndSelect() {
        val word = Vocabulary(
            "等",
            "deng3",
            arrayListOf(
                "class; rank; grade",
                "equal to; same as",
                "to wait for; to await",
                "et cetera; and so on",
                "after (a condition is satisfied); once",
                "plural suffix for pronouns and nouns"
            )
        )
        var toggledTranslation: String? = null

        composeTestRule.setContent {
            AndZiTheme {
                WordDetailSheetContent(
                    word = word,
                    polyReadings = emptyList(),
                    constituents = emptyList(),
                    compounds = listOf(Vocabulary("等等", "deng3deng3", arrayListOf("etc."))),
                    isInStudy = true,
                    currentBox = 0,
                    selectedTranslations = setOf("to wait for; to await", "class; rank; grade"),
                    onToggleStudy = {},
                    onToggleTranslation = { toggledTranslation = it },
                    onSelectConstituent = {},
                    onSelectCompound = {}
                )
            }
        }

        composeTestRule.onNodeWithText("等").assertExists()
        composeTestRule.onNodeWithText("děng").assertExists()
        composeTestRule.onNodeWithText("SRS: Box 0").assertExists()

        // Verify last definition exists and can be scrolled to and clicked
        val lastDef = composeTestRule.onNodeWithText("6. plural suffix for pronouns and nouns")
        lastDef.performScrollTo()
        lastDef.assertExists()
        lastDef.performClick()
        org.junit.Assert.assertEquals("plural suffix for pronouns and nouns", toggledTranslation)

        // Verify compound words are also reachable via scroll
        val compoundNode = composeTestRule.onNodeWithText("等等")
        compoundNode.performScrollTo()
        compoundNode.assertExists()
    }

    @Test
    fun testWordDetailSheetContent_canTypeAndAddCustomTranslation() {
        val word = Vocabulary(
            "照顾",
            "zhao4gu5",
            arrayListOf("to take care of")
        )
        var addedCustomTranslation: String? = null

        composeTestRule.setContent {
            AndZiTheme {
                WordDetailSheetContent(
                    word = word,
                    polyReadings = emptyList(),
                    constituents = listOf("照", "顾"),
                    compounds = emptyList(),
                    isInStudy = true,
                    currentBox = 0,
                    selectedTranslations = setOf("to take care of"),
                    onToggleStudy = {},
                    onToggleTranslation = {},
                    onSelectConstituent = {},
                    onSelectCompound = {},
                    onAddCustomTranslation = { addedCustomTranslation = it }
                )
            }
        }

        val inputField = composeTestRule.onNodeWithText("Add custom translation...")
        inputField.performScrollTo()
        inputField.assertExists()
        inputField.performTextInput("to care for")

        val addButton = composeTestRule.onNodeWithText("Add")
        addButton.performScrollTo()
        addButton.performClick()

        org.junit.Assert.assertEquals("to care for", addedCustomTranslation)
    }

    @Test
    fun testWordDetailSheetContent_rendersCharacterDecompositionAndHandlesClicks() {
        val word = Vocabulary("清", "qing1", arrayListOf("clean", "clear"))
        val decomp = com.matthieu.zi_app.CharacterDecomposition(
            hanzi = "清",
            type = "pictophonetic",
            hint = "Water 氵 indicates clarity; 青 provides the sound qīng",
            semantic = "氵",
            phonetic = "青",
            decomposition = "⿰氵青",
            components = listOf(
                com.matthieu.zi_app.CharacterComponent(
                    glyph = "氵",
                    role = "semantic",
                    pinyin = "shuǐ",
                    meaning = "water",
                    baseRadical = "水"
                ),
                com.matthieu.zi_app.CharacterComponent(
                    glyph = "青",
                    role = "phonetic",
                    pinyin = "qīng",
                    meaning = "nature's color"
                )
            )
        )

        var clickedComponent: com.matthieu.zi_app.CharacterComponent? = null

        composeTestRule.setContent {
            AndZiTheme {
                WordDetailSheetContent(
                    word = word,
                    polyReadings = emptyList(),
                    constituents = emptyList(),
                    compounds = emptyList(),
                    isInStudy = false,
                    currentBox = null,
                    selectedTranslations = emptySet(),
                    onToggleStudy = {},
                    onToggleTranslation = {},
                    onSelectConstituent = {},
                    onSelectCompound = {},
                    decomposition = decomp,
                    onSelectComponent = { clickedComponent = it }
                )
            }
        }

        composeTestRule.onNodeWithText("Components & Etymology").performScrollTo().assertExists()
        composeTestRule.onNodeWithText("形声 Phono-Semantic").assertExists()
        composeTestRule.onNodeWithText("Water 氵 indicates clarity; 青 provides the sound qīng").assertExists()
        composeTestRule.onNodeWithText("意 (Meaning)").assertExists()
        composeTestRule.onNodeWithText("声 (Sound)").assertExists()
        composeTestRule.onNodeWithText("Variant form of radical 水 • Tap to explore").assertExists()

        // Tap the radical component
        composeTestRule.onNodeWithText("氵").performScrollTo().performClick()
        org.junit.Assert.assertNotNull(clickedComponent)
        org.junit.Assert.assertEquals("氵", clickedComponent?.glyph)
        org.junit.Assert.assertEquals("水", clickedComponent?.baseRadical)
    }

    @Test
    fun testDictionaryScreen_scrollbarHiddenWhenShortAndShownWhenScrollable() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val dictDb = com.matthieu.zi_app.data.local.AndZiDatabase.createInMemory(context)
        val userDb = com.matthieu.zi_app.data.local.AndZiDatabase.createInMemory(context)
        val dictRepo = com.matthieu.zi_app.data.repository.VocabularyRepository(dictDb.vocabularyDao())
        val userVocRepo = com.matthieu.zi_app.data.repository.VocabularyRepository(userDb.vocabularyDao())
        val studyRepo = com.matthieu.zi_app.data.repository.StudyRepository(userDb.leitnerDao())

        kotlinx.coroutines.runBlocking {
            // HSK 1: only 2 words (short list, fits without scrolling)
            val shortWords = listOf(
                Vocabulary("你", "ni3", arrayListOf("you")),
                Vocabulary("好", "hao3", arrayListOf("good"))
            )
            shortWords.forEach { dictRepo.addVocabulary(it) }
            dictRepo.insertHskVocab(
                shortWords.mapIndexed { idx, w ->
                    com.matthieu.zi_app.data.local.entity.HskVocabEntity(w.chinese, hskLevel = 1, freqRank = idx + 1, isChar = 1)
                }
            )

            // HSK 2: 25 words (long list, requires vertical scrolling)
            val hsk2Entities = mutableListOf<com.matthieu.zi_app.data.local.entity.HskVocabEntity>()
            for (i in 1..25) {
                val hanzi = (0x4E00 + i).toChar().toString()
                dictRepo.addVocabulary(Vocabulary(hanzi, "zi4", arrayListOf("word $i")))
                hsk2Entities.add(
                    com.matthieu.zi_app.data.local.entity.HskVocabEntity(hanzi, hskLevel = 2, freqRank = 100 + i, isChar = 1)
                )
            }
            dictRepo.insertHskVocab(hsk2Entities)
        }

        val viewModel = com.matthieu.zi_app.ui.dictionary.DictionaryViewModel(
            dictRepo,
            userVocRepo,
            studyRepo,
            debounceMillis = 0L,
            initialHskLevel = 1
        )

        composeTestRule.setContent {
            AndZiTheme {
                androidx.compose.foundation.layout.Box(
                    modifier = androidx.compose.ui.Modifier.size(width = 400.dp, height = 700.dp)
                ) {
                    com.matthieu.zi_app.ui.dictionary.DictionaryScreen(viewModel = viewModel)
                }
            }
        }

        composeTestRule.waitUntil(3000) {
            !viewModel.uiState.value.isSearching && viewModel.uiState.value.items.size == 2
        }
        composeTestRule.waitForIdle()

        // 1. Short vocabulary list (2 items in 700dp screen) -> scrollbar must NOT exist
        composeTestRule.onNode(androidx.compose.ui.test.hasTestTag("dictionary_vocab_scrollbar")).assertDoesNotExist()

        // 2. Switch to HSK 2 (25 items in 700dp screen) -> scrollbar MUST appear at 0%
        viewModel.selectHskLevel(2)
        composeTestRule.waitUntil(3000) {
            !viewModel.uiState.value.isSearching && viewModel.uiState.value.items.size == 25
        }
        composeTestRule.waitForIdle()

        val scrollbarNode = composeTestRule.onNode(androidx.compose.ui.test.hasTestTag("dictionary_vocab_scrollbar"))
        scrollbarNode.assertExists()
        val topState = scrollbarNode.fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.StateDescription]
        org.junit.Assert.assertEquals("0%", topState)

        // 3. Scroll down to the last word -> scrollbar remains visible and updates progress to 100%
        composeTestRule.onNode(androidx.compose.ui.test.hasScrollToIndexAction())
            .performScrollToIndex(24)
        composeTestRule.waitForIdle()

        val bottomState = composeTestRule.onNode(androidx.compose.ui.test.hasTestTag("dictionary_vocab_scrollbar"))
            .assertExists()
            .fetchSemanticsNode()
            .config[androidx.compose.ui.semantics.SemanticsProperties.StateDescription]
        org.junit.Assert.assertEquals("100%", bottomState)

        dictDb.close()
        userDb.close()
    }

    @Test
    fun testDictionaryScreen_preservesScrollPositionAfterNavigatingToWordDetailAndRefreshing() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val dictDb = com.matthieu.zi_app.data.local.AndZiDatabase.createInMemory(context)
        val userDb = com.matthieu.zi_app.data.local.AndZiDatabase.createInMemory(context)
        val dictRepo = com.matthieu.zi_app.data.repository.VocabularyRepository(dictDb.vocabularyDao())
        val userVocRepo = com.matthieu.zi_app.data.repository.VocabularyRepository(userDb.vocabularyDao())
        val studyRepo = com.matthieu.zi_app.data.repository.StudyRepository(userDb.leitnerDao())

        kotlinx.coroutines.runBlocking {
            val hsk1Entities = mutableListOf<com.matthieu.zi_app.data.local.entity.HskVocabEntity>()
            for (i in 1..30) {
                val hanzi = (0x4E00 + i).toChar().toString()
                dictRepo.addVocabulary(Vocabulary(hanzi, "zi4", arrayListOf("meaning_$i")))
                hsk1Entities.add(
                    com.matthieu.zi_app.data.local.entity.HskVocabEntity(hanzi, hskLevel = 1, freqRank = i, isChar = 1)
                )
            }
            dictRepo.insertHskVocab(hsk1Entities)
        }

        val viewModel = com.matthieu.zi_app.ui.dictionary.DictionaryViewModel(
            dictRepo,
            userVocRepo,
            studyRepo,
            debounceMillis = 0L,
            initialHskLevel = 1
        )
        viewModel.selectStudyFilter(com.matthieu.zi_app.ui.dictionary.DictionaryStudyFilter.UNLEARNED)

        val showDictionary = androidx.compose.runtime.mutableStateOf(true)
        var navigatedHanzi: String? = null

        composeTestRule.setContent {
            AndZiTheme {
                androidx.compose.foundation.layout.Box(
                    modifier = androidx.compose.ui.Modifier.size(width = 400.dp, height = 650.dp)
                ) {
                    if (showDictionary.value) {
                        com.matthieu.zi_app.ui.dictionary.DictionaryScreen(
                            viewModel = viewModel,
                            onNavigateToWord = { hanzi, _ ->
                                navigatedHanzi = hanzi
                                showDictionary.value = false
                            }
                        )
                    }
                }
            }
        }

        composeTestRule.waitUntil(3000) {
            !viewModel.uiState.value.isSearching && viewModel.uiState.value.items.size == 30
        }
        composeTestRule.waitForIdle()

        // Scroll down to item index 17 ("meaning_18")
        composeTestRule.onNode(androidx.compose.ui.test.hasScrollToIndexAction())
            .performScrollToIndex(17)
        composeTestRule.waitForIdle()

        // Verify item 18 is on screen and item 1 is off screen
        composeTestRule.onNodeWithText("meaning_18").assertExists()
        composeTestRule.onNodeWithText("meaning_1").assertDoesNotExist()
        assertTrue(viewModel.savedScrollIndex > 10)

        // Tap item 18 -> navigates to WordDetail (unmounting DictionaryScreen)
        composeTestRule.onNodeWithText("meaning_18").performClick()
        composeTestRule.waitForIdle()
        val targetHanzi = navigatedHanzi!!

        // Simulate adding that word to study inside WordDetailScreen (removing it from UNLEARNED)
        kotlinx.coroutines.runBlocking {
            userVocRepo.addVocabulary(Vocabulary(targetHanzi, "zi4", arrayListOf("meaning_18")))
            studyRepo.recordReviewGrade(targetHanzi, com.matthieu.zi_app.domain.srs.ReviewGrade.AGAIN)
        }

        // Navigate back to DictionaryScreen -> list refreshes (29 items) AND stays near meaning_19 instead of jumping to top!
        composeTestRule.runOnIdle { showDictionary.value = true }
        composeTestRule.waitUntil(3000) {
            !viewModel.uiState.value.isSearching && viewModel.uiState.value.items.size == 29
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("meaning_18").assertDoesNotExist()
        composeTestRule.onNodeWithText("meaning_1").assertDoesNotExist()
        composeTestRule.onNodeWithText("meaning_19").assertExists()

        dictDb.close()
        userDb.close()
    }
}
