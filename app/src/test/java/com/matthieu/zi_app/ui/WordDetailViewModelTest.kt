package com.matthieu.zi_app.ui

import androidx.test.core.app.ApplicationProvider
import com.matthieu.zi_app.Vocabulary
import com.matthieu.zi_app.data.local.AndZiDatabase
import com.matthieu.zi_app.data.local.entity.CharacterDecompositionEntity
import com.matthieu.zi_app.data.local.entity.CharacterStrokeEntity
import com.matthieu.zi_app.data.local.entity.HskVocabEntity
import com.matthieu.zi_app.data.repository.StudyRepository
import com.matthieu.zi_app.data.repository.VocabularyRepository
import com.matthieu.zi_app.ui.detail.WordDetailViewModel
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WordDetailViewModelTest {

    private lateinit var dictDb: AndZiDatabase
    private lateinit var userDb: AndZiDatabase
    private lateinit var dictRepo: VocabularyRepository
    private lateinit var userVocRepo: VocabularyRepository
    private lateinit var studyRepo: StudyRepository

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        dictDb = AndZiDatabase.createInMemory(context)
        userDb = AndZiDatabase.createInMemory(context)
        dictRepo = VocabularyRepository(dictDb.vocabularyDao())
        userVocRepo = VocabularyRepository(userDb.vocabularyDao())
        studyRepo = StudyRepository(userDb.leitnerDao())
    }

    @After
    fun tearDown() {
        dictDb.close()
        userDb.close()
    }

    @Test
    fun testCompoundWordDetails_loadsConstituentsAndTranslations() = runBlocking {
        // Seed dictionary with compound word and constituents
        val school = Vocabulary("学校", "xue2xiao4", arrayListOf("school"))
        val learn = Vocabulary("学", "xue2", arrayListOf("to learn", "to study"))
        val xiao = Vocabulary("校", "xiao4", arrayListOf("school", "proofread"))

        dictRepo.addVocabulary(school)
        dictRepo.addVocabulary(learn)
        dictRepo.addVocabulary(xiao)
        dictRepo.insertHskVocab(
            listOf(
                HskVocabEntity("学校", hskLevel = 1, freqRank = 50, isChar = 0),
                HskVocabEntity("学", hskLevel = 1, freqRank = 10, isChar = 1)
            )
        )

        val viewModel = WordDetailViewModel(
            targetHanzi = "学校",
            targetPinyin = "xue2xiao4",
            dictionaryRepository = dictRepo,
            localVocabularyRepository = userVocRepo,
            studyRepository = studyRepo
        )

        val state = withTimeout(3000) {
            viewModel.uiState.filter { !it.isLoading && it.word != null }.first()
        }

        assertEquals("学校", state.word?.chinese)
        assertEquals("xue2xiao4", state.word?.pinyin)
        assertEquals(1, state.hskLevel)
        assertFalse(state.isInStudy)

        // Verify constituents
        assertEquals(2, state.constituents.size)
        assertEquals("学", state.constituents[0].hanzi)
        assertEquals("xue2", state.constituents[0].pinyin)
        assertEquals("to learn", state.constituents[0].firstDefinition)

        assertEquals("校", state.constituents[1].hanzi)
        assertEquals("xiao4", state.constituents[1].pinyin)

        // Toggle study for "学校"
        viewModel.toggleStudy()
        val studiedState = withTimeout(3000) {
            viewModel.uiState.filter { it.isInStudy }.first()
        }
        assertTrue(studiedState.isInStudy)
        assertEquals(0, studiedState.currentBox)
        assertEquals(1, studiedState.selectedTranslations.size)
        assertTrue(studiedState.selectedTranslations.contains("school"))
    }

    @Test
    fun testSingleCharacterDetails_loadsStrokesCompoundsAndPolyReadings() = runBlocking {
        // Seed dictionary with single char and containing compounds
        val learn = Vocabulary("学", "xue2", arrayListOf("to learn; to study"))
        val student = Vocabulary("学生", "xue2sheng1", arrayListOf("student"))
        val studyWord = Vocabulary("学习", "xue2xi2", arrayListOf("to study"))

        dictRepo.addVocabulary(learn)
        dictRepo.addVocabulary(student)
        dictRepo.addVocabulary(studyWord)

        // Seed character stroke
        dictDb.vocabularyDao().insertCharacterStrokes(
            listOf(
                CharacterStrokeEntity(
                    hanzi = "学",
                    strokeCount = 8,
                    strokes = "[\"M0 0\"]",
                    medians = "[[[0,0]]]"
                )
            )
        )

        val viewModel = WordDetailViewModel(
            targetHanzi = "学",
            targetPinyin = "xue2",
            dictionaryRepository = dictRepo,
            localVocabularyRepository = userVocRepo,
            studyRepository = studyRepo
        )

        val state = withTimeout(3000) {
            viewModel.uiState.filter { !it.isLoading && it.word != null }.first()
        }

        assertEquals("学", state.word?.chinese)
        assertEquals(8, state.strokeCount)
        assertTrue(state.constituents.isEmpty()) // Single character has no constituents

        // Compounds containing "学"
        assertTrue("Expected containing compounds to include '学生'", state.compounds.any { it.vocabulary.chinese == "学生" })
        assertTrue("Expected containing compounds to include '学习'", state.compounds.any { it.vocabulary.chinese == "学习" })
    }

    @Test
    fun testTranslationToggleAndCustomDefinition() = runBlocking {
        val word = Vocabulary("看", "kan4", arrayListOf("to see", "to look at", "to read"))
        dictRepo.addVocabulary(word)

        val viewModel = WordDetailViewModel(
            targetHanzi = "看",
            targetPinyin = "kan4",
            dictionaryRepository = dictRepo,
            localVocabularyRepository = userVocRepo,
            studyRepository = studyRepo
        )

        withTimeout(3000) { viewModel.uiState.filter { !it.isLoading }.first() }

        // Toggle first translation
        viewModel.toggleTranslation("to see")
        val state1 = withTimeout(3000) {
            viewModel.uiState.filter { it.selectedTranslations.contains("to see") }.first()
        }
        assertTrue(state1.isInStudy)
        assertTrue(state1.selectedTranslations.contains("to see"))

        // Add custom translation
        viewModel.addCustomTranslation("to watch")
        val state2 = withTimeout(3000) {
            viewModel.uiState.filter { it.selectedTranslations.contains("to watch") }.first()
        }
        assertTrue(state2.selectedTranslations.contains("to watch"))
        assertTrue(state2.word?.english?.contains("to watch") == true)
    }

    @Test
    fun testSingleCharacter_loadsCharacterDecomposition() = runBlocking {
        val word = Vocabulary("晴", "qing2", arrayListOf("clear", "fine"))
        dictRepo.addVocabulary(word)

        val decompJson = """
            [
                {"glyph":"日","role":"semantic","meaning":"sun, day","pinyin":"rì"},
                {"glyph":"青","role":"phonetic","meaning":"nature's color","pinyin":"qīng","hint":"gives sound qīng"}
            ]
        """.trimIndent()
        val decompEntity = CharacterDecompositionEntity(
            hanzi = "晴",
            type = "pictophonetic",
            hint = "A sun 日 indicates clear weather; 青 provides the sound qīng",
            semantic = "日",
            phonetic = "青",
            decomposition = "⿰日青",
            components = decompJson
        )
        dictDb.vocabularyDao().insertCharacterDecompositions(listOf(decompEntity))

        val viewModel = WordDetailViewModel(
            targetHanzi = "晴",
            targetPinyin = "qing2",
            dictionaryRepository = dictRepo,
            localVocabularyRepository = userVocRepo,
            studyRepository = studyRepo
        )

        val state = withTimeout(3000) { viewModel.uiState.filter { !it.isLoading }.first() }

        assertNotNull(state.decomposition)
        assertEquals("晴", state.decomposition?.hanzi)
        assertEquals("pictophonetic", state.decomposition?.type)
        assertEquals("日", state.decomposition?.semantic)
        assertEquals("青", state.decomposition?.phonetic)
        assertEquals(2, state.decomposition?.components?.size)
        assertEquals("日", state.decomposition?.components?.get(0)?.glyph)
        assertEquals("semantic", state.decomposition?.components?.get(0)?.role)
        assertEquals("青", state.decomposition?.components?.get(1)?.glyph)
        assertEquals("phonetic", state.decomposition?.components?.get(1)?.role)
    }
}
