package com.matthieu.zi_app.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.matthieu.zi_app.Vocabulary
import com.matthieu.zi_app.data.repository.StudyRepository
import com.matthieu.zi_app.data.repository.VocabularyRepository
import com.matthieu.zi_app.domain.srs.ReviewGrade
import com.matthieu.zi_app.toCodePointStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class WordDetailViewModel(
    val targetHanzi: String,
    val targetPinyin: String = "",
    private val dictionaryRepository: VocabularyRepository,
    private val localVocabularyRepository: VocabularyRepository,
    private val studyRepository: StudyRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        WordDetailUiState(
            hanzi = targetHanzi,
            pinyin = targetPinyin
        )
    )
    val uiState: StateFlow<WordDetailUiState> = _uiState.asStateFlow()

    init {
        loadWordDetails()
    }

    fun loadWordDetails() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                withContext(Dispatchers.IO) {
                    val charCount = targetHanzi.codePointCount(0, targetHanzi.length)
                    val isChar = charCount == 1

                    // 1. Get vocabularies from dictionary and local
                    val dictVocabs = dictionaryRepository.getVocabularyForChinese(targetHanzi)
                    val localVocabs = localVocabularyRepository.getVocabularyForChinese(targetHanzi)

                    val matched = if (targetPinyin.isNotBlank()) {
                        dictVocabs.find { it.pinyin == targetPinyin } ?: localVocabs.find { it.pinyin == targetPinyin }
                    } else null

                    val baseVocab = matched ?: dictVocabs.firstOrNull() ?: localVocabs.firstOrNull() ?: Vocabulary(
                        chinese = targetHanzi,
                        pinyin = targetPinyin,
                        english = arrayListOf()
                    )

                    // Find if user is currently studying this
                    val localMatching = localVocabs.find { it.pinyin == baseVocab.pinyin } ?: localVocabs.firstOrNull()
                    val isStudied = localMatching != null && localMatching.english.isNotEmpty()
                    val selectedTranslations = if (isStudied) localMatching!!.english.toSet() else emptySet()
                    val mergedEnglish = (baseVocab.english + (localMatching?.english ?: emptyList())).distinct()

                    val displayWord = Vocabulary(
                        chinese = targetHanzi,
                        pinyin = baseVocab.pinyin.ifEmpty { targetPinyin },
                        english = ArrayList(mergedEnglish)
                    )

                    // 2. Leitner state & HSK info
                    val leitnerState = studyRepository.getLeitnerState(targetHanzi)
                    val currentBox = if (isStudied) (leitnerState?.box ?: 0) else null
                    val hskEntity = dictionaryRepository.getHskVocabForWord(targetHanzi)
                    val hskLevel = hskEntity?.hskLevel?.takeIf { it in 1..7 }

                    // 3. Polyphonic readings & Stroke count for single character
                    val polyReadings = if (isChar) dictVocabs else emptyList()
                    val strokeCount = if (isChar) dictionaryRepository.getCharacterStroke(targetHanzi)?.strokeCount else null
                    val decomposition = if (isChar) dictionaryRepository.getCharacterDecomposition(targetHanzi) else null

                    // 4. Containing compound words for single character
                    val compoundInfos = if (isChar) {
                        val compounds = dictionaryRepository.getWordsContainingCharacter(targetHanzi).take(30)
                        val compHanziList = compounds.map { it.chinese }.distinct()
                        val compHskMap = dictionaryRepository.getHskVocabForWords(compHanziList).associateBy { it.hanzi }
                        val allStudyRecords = studyRepository.getAllRecords().associateBy { it.hanzi }

                        compounds.map { comp ->
                            val record = allStudyRecords[comp.chinese]
                            CompoundWordInfo(
                                vocabulary = comp,
                                hskLevel = compHskMap[comp.chinese]?.hskLevel?.takeIf { it in 1..7 },
                                isStudied = record != null,
                                leitnerBox = record?.box
                            )
                        }
                    } else emptyList()

                    // 5. Constituent characters for multi-character compound word
                    val constituentInfos = if (!isChar) {
                        val chars = targetHanzi.toCodePointStrings()
                        val allStudyRecords = studyRepository.getAllRecords().associateBy { it.hanzi }

                        chars.map { char ->
                            val charVoc = dictionaryRepository.getVocabularyForChinese(char).firstOrNull()
                                ?: localVocabularyRepository.getVocabularyForChinese(char).firstOrNull()
                            val charPinyin = charVoc?.pinyin
                                ?: dictionaryRepository.getCharPinyinsForHanzi(char).firstOrNull()?.pinyin
                                ?: ""
                            val firstDef = charVoc?.english?.firstOrNull() ?: ""
                            val record = allStudyRecords[char]
                            ConstituentCharInfo(
                                hanzi = char,
                                pinyin = charPinyin,
                                firstDefinition = firstDef,
                                isStudied = record != null,
                                leitnerBox = record?.box
                            )
                        }
                    } else emptyList()

                    _uiState.update {
                        it.copy(
                            word = displayWord,
                            pinyin = displayWord.pinyin,
                            polyReadings = polyReadings,
                            constituents = constituentInfos,
                            compounds = compoundInfos,
                            decomposition = decomposition,
                            strokeCount = strokeCount,
                            hskLevel = hskLevel,
                            isInStudy = isStudied,
                            currentBox = currentBox,
                            selectedTranslations = selectedTranslations,
                            isLoading = false
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = e.localizedMessage ?: "Failed to load word details"
                    )
                }
            }
        }
    }

    fun toggleStudy() {
        val word = _uiState.value.word ?: return
        viewModelScope.launch {
            val currentlyStudied = _uiState.value.isInStudy
            withContext(Dispatchers.IO) {
                if (!currentlyStudied) {
                    localVocabularyRepository.addVocabulary(word)
                    studyRepository.recordReviewGrade(word.chinese, ReviewGrade.AGAIN)
                    val newState = studyRepository.getLeitnerState(word.chinese)
                    val localVocabs = localVocabularyRepository.getVocabularyForChinese(word.chinese)
                    val localMatching = localVocabs.find { it.pinyin == word.pinyin } ?: localVocabs.firstOrNull()
                    val selected = localMatching?.english?.toSet() ?: word.english.toSet()

                    _uiState.update {
                        it.copy(
                            isInStudy = true,
                            currentBox = newState?.box ?: 0,
                            selectedTranslations = selected
                        )
                    }
                } else {
                    studyRepository.deleteRecord(word.chinese)
                    localVocabularyRepository.deleteWord(word.chinese, word.pinyin)
                    if (word.chinese.codePointCount(0, word.chinese.length) == 1) {
                        localVocabularyRepository.deleteCharacter(word.chinese)
                    }

                    _uiState.update {
                        it.copy(
                            isInStudy = false,
                            currentBox = null,
                            selectedTranslations = emptySet()
                        )
                    }
                }
            }
        }
    }

    fun toggleTranslation(translation: String) {
        val word = _uiState.value.word ?: return
        viewModelScope.launch {
            val clean = translation.trim()
            if (clean.isEmpty()) return@launch

            withContext(Dispatchers.IO) {
                val currentSelected = _uiState.value.selectedTranslations
                val isSelected = currentSelected.contains(clean)

                if (isSelected) {
                    localVocabularyRepository.removeTranslation(word.chinese, word.pinyin, clean)
                } else {
                    localVocabularyRepository.addTranslation(word.chinese, word.pinyin, clean)
                }

                val localVocabs = localVocabularyRepository.getVocabularyForChinese(word.chinese)
                val localMatching = localVocabs.find { it.pinyin == word.pinyin } ?: localVocabs.firstOrNull()
                val newSelected = localMatching?.english?.toSet() ?: emptySet()

                val currentRecord = studyRepository.getLeitnerState(word.chinese)
                var isInStudy = currentRecord != null
                var box = currentRecord?.box

                if (!isSelected && !isInStudy) {
                    // Added a translation to an unstudied word -> add to study
                    studyRepository.recordReviewGrade(word.chinese, ReviewGrade.AGAIN)
                    val newState = studyRepository.getLeitnerState(word.chinese)
                    isInStudy = true
                    box = newState?.box ?: 0
                } else if (isSelected && newSelected.isEmpty() && isInStudy) {
                    // Removed all translations -> remove from study
                    studyRepository.deleteRecord(word.chinese)
                    localVocabularyRepository.deleteWord(word.chinese, word.pinyin)
                    if (word.chinese.codePointCount(0, word.chinese.length) == 1) {
                        localVocabularyRepository.deleteCharacter(word.chinese)
                    }
                    isInStudy = false
                    box = null
                }

                _uiState.update {
                    it.copy(
                        selectedTranslations = newSelected,
                        isInStudy = isInStudy,
                        currentBox = box
                    )
                }
            }
        }
    }

    fun addCustomTranslation(customText: String) {
        val word = _uiState.value.word ?: return
        val clean = customText.trim()
        if (clean.isEmpty()) return

        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                localVocabularyRepository.addTranslation(word.chinese, word.pinyin, clean)

                val currentRecord = studyRepository.getLeitnerState(word.chinese)
                var isInStudy = currentRecord != null
                var box = currentRecord?.box
                if (!isInStudy) {
                    studyRepository.recordReviewGrade(word.chinese, ReviewGrade.AGAIN)
                    val newState = studyRepository.getLeitnerState(word.chinese)
                    isInStudy = true
                    box = newState?.box ?: 0
                }

                val localVocabs = localVocabularyRepository.getVocabularyForChinese(word.chinese)
                val localMatching = localVocabs.find { it.pinyin == word.pinyin } ?: localVocabs.firstOrNull()
                val selected = localMatching?.english?.toSet() ?: emptySet()
                val mergedEnglish = (word.english + listOf(clean)).distinct()

                _uiState.update {
                    it.copy(
                        word = it.word?.copy(english = ArrayList(mergedEnglish)),
                        selectedTranslations = selected,
                        isInStudy = isInStudy,
                        currentBox = box
                    )
                }
            }
        }
    }

    fun resetSrs() {
        val word = _uiState.value.word ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                studyRepository.restartStudy(word.chinese)
                val newState = studyRepository.getLeitnerState(word.chinese)
                _uiState.update { it.copy(currentBox = newState?.box ?: 0) }
            }
        }
    }

    companion object {
        fun provideFactory(
            hanzi: String,
            pinyin: String = "",
            dictionaryRepository: VocabularyRepository,
            localVocabularyRepository: VocabularyRepository,
            studyRepository: StudyRepository
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return WordDetailViewModel(
                    targetHanzi = hanzi,
                    targetPinyin = pinyin,
                    dictionaryRepository = dictionaryRepository,
                    localVocabularyRepository = localVocabularyRepository,
                    studyRepository = studyRepository
                ) as T
            }
        }
    }
}
