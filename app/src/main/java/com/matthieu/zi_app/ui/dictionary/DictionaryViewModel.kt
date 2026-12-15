package com.matthieu.zi_app.ui.dictionary

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.matthieu.zi_app.Vocabulary
import com.matthieu.zi_app.toCodePointStrings
import com.matthieu.zi_app.data.repository.StudyRepository
import com.matthieu.zi_app.data.repository.VocabularyRepository
import com.matthieu.zi_app.domain.recommendation.WordRecommendationEngine
import com.matthieu.zi_app.domain.srs.ReviewGrade
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class DictionaryViewModel(
    private val dictionaryRepository: VocabularyRepository,
    private val localVocabularyRepository: VocabularyRepository,
    private val studyRepository: StudyRepository,
    private val wordRecommendationEngine: WordRecommendationEngine = WordRecommendationEngine(dictionaryRepository),
    private val debounceMillis: Long = 150L,
    initialHskLevel: Int? = null,
    private val random: kotlin.random.Random = kotlin.random.Random.Default
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        DictionaryUiState(
            selectedHskLevel = initialHskLevel,
            diceFace = rollDiceFace(random)
        )
    )
    val uiState: StateFlow<DictionaryUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null
    private var suggestionJob: Job? = null
    private val recentSuggestions = ArrayDeque<String>()
    private var rawLevelWords: List<Vocabulary> = emptyList()
    private var rawSearchResults: List<Vocabulary> = emptyList()
    private var currentStudyRecords: Map<String, com.matthieu.zi_app.LeitnerState> = emptyMap()

    var savedScrollIndex: Int = 0
        private set
    var savedScrollOffset: Int = 0
        private set
    private var savedAnchorKeys: List<String> = emptyList()

    fun updateScrollPosition(index: Int, offset: Int, visibleKeys: List<String>) {
        savedScrollIndex = index.coerceAtLeast(0)
        savedScrollOffset = offset.coerceAtLeast(0)
        if (visibleKeys.isNotEmpty()) {
            savedAnchorKeys = visibleKeys
        }
    }

    fun resetScrollPosition() {
        savedScrollIndex = 0
        savedScrollOffset = 0
        savedAnchorKeys = emptyList()
    }

    fun resolveRestoredScrollPosition(items: List<DictionaryWordItem>): Pair<Int, Int> {
        if (items.isEmpty()) return 0 to 0
        if (savedScrollIndex == 0 && savedScrollOffset == 0 && savedAnchorKeys.isEmpty()) {
            return 0 to 0
        }

        if (savedAnchorKeys.isNotEmpty()) {
            val keyToIndex = HashMap<String, Int>(items.size)
            items.forEachIndexed { idx, item ->
                keyToIndex["${item.vocabulary.chinese}_${item.vocabulary.pinyin}"] = idx
            }

            val topAnchor = savedAnchorKeys.first()
            val exactIndex = keyToIndex[topAnchor]
            if (exactIndex != null) {
                return exactIndex to savedScrollOffset
            }

            for (neighborKey in savedAnchorKeys.drop(1)) {
                val neighborIndex = keyToIndex[neighborKey]
                if (neighborIndex != null) {
                    return neighborIndex to 0
                }
            }
        }

        return savedScrollIndex.coerceIn(0, items.lastIndex) to savedScrollOffset
    }

    init {
        loadHskStats()
        viewModelScope.launch {
            studyRepository.getAllRecordsFlow().collect { records ->
                currentStudyRecords = records.associateBy { it.hanzi }
                refreshHskStats(records)
                reapplyFilters()
            }
        }
        if (initialHskLevel != null) {
            loadHskWords(initialHskLevel)
        }
    }

    fun selectHskLevel(level: Int?) {
        val newLevel = if (_uiState.value.selectedHskLevel == level) null else level
        resetScrollPosition()
        _uiState.update { it.copy(selectedHskLevel = newLevel) }
        val currentQuery = _uiState.value.query.trim()
        if (currentQuery.isNotEmpty()) {
            executeSearch(currentQuery, skipDebounce = true)
        } else if (newLevel != null) {
            loadHskWords(newLevel)
        } else {
            _uiState.update { it.copy(items = emptyList(), results = emptyList(), isSearching = false) }
        }
    }

    fun selectStudyFilter(filter: DictionaryStudyFilter) {
        if (_uiState.value.selectedStudyFilter != filter) {
            resetScrollPosition()
        }
        _uiState.update { it.copy(selectedStudyFilter = filter) }
        val currentQuery = _uiState.value.query.trim()
        val currentHsk = _uiState.value.selectedHskLevel
        if (currentQuery.isNotEmpty()) {
            executeSearch(currentQuery, skipDebounce = true)
        } else if (currentHsk != null) {
            loadHskWords(currentHsk)
        }
    }

    private fun loadHskWords(level: Int, showLoading: Boolean = true) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            if (showLoading) {
                _uiState.update { it.copy(isSearching = true) }
            }
            try {
                val (rawVocab, words) = withContext(Dispatchers.IO) {
                    val raw = dictionaryRepository.getVocabularyForHskLevel(level)
                    val studyRecords = studyRepository.getAllRecords().associateBy { it.hanzi }
                    currentStudyRecords = studyRecords
                    val filter = _uiState.value.selectedStudyFilter

                    val mapped = raw.map { vocab ->
                        val record = studyRecords[vocab.chinese]
                        DictionaryWordItem(
                            vocabulary = vocab,
                            hskLevel = level,
                            isStudied = record != null,
                            leitnerBox = record?.box
                        )
                    }

                    Pair(raw, filterWordItems(mapped, filter))
                }

                rawLevelWords = rawVocab
                _uiState.update {
                    it.copy(
                        items = words,
                        results = words.map { item -> item.vocabulary },
                        isSearching = false,
                        errorMessage = null
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isSearching = false,
                        errorMessage = "Failed to load HSK $level words: ${e.message}"
                    )
                }
            }
        }
    }

    private fun filterWordItems(items: List<DictionaryWordItem>, filter: DictionaryStudyFilter): List<DictionaryWordItem> {
        return items.filter { item ->
            when (filter) {
                DictionaryStudyFilter.ALL -> true
                DictionaryStudyFilter.UNLEARNED -> !item.isStudied
                DictionaryStudyFilter.IN_STUDY -> item.isStudied
                DictionaryStudyFilter.BOX_0 -> item.isStudied && item.leitnerBox == 0
                DictionaryStudyFilter.BOX_1_3 -> item.isStudied && item.leitnerBox in 1..3
                DictionaryStudyFilter.BOX_4_6 -> item.isStudied && item.leitnerBox in 4..6
                DictionaryStudyFilter.BOX_7_PLUS -> item.isStudied && (item.leitnerBox ?: 0) >= 7
            }
        }
    }

    fun quickToggleStudy(item: DictionaryWordItem) {
        viewModelScope.launch {
            val vocab = item.vocabulary
            val hanzi = vocab.chinese
            val currentlyStudied = item.isStudied

            withContext(Dispatchers.IO) {
                if (!currentlyStudied) {
                    localVocabularyRepository.addVocabulary(vocab)
                    studyRepository.recordReviewGrade(hanzi, ReviewGrade.AGAIN)
                    val newState = studyRepository.getLeitnerState(hanzi)
                    val newBox = newState?.box ?: 0

                    _uiState.update { state ->
                        val updated = state.items.map {
                            if (it.vocabulary.chinese == hanzi) it.copy(isStudied = true, leitnerBox = newBox) else it
                        }
                        state.copy(items = updated, results = updated.map { it.vocabulary })
                    }
                } else {
                    studyRepository.deleteRecord(hanzi)
                    localVocabularyRepository.deleteWord(hanzi, vocab.pinyin)
                    if (hanzi.codePointCount(0, hanzi.length) == 1) {
                        localVocabularyRepository.deleteCharacter(hanzi)
                    }

                    _uiState.update { state ->
                        val updated = state.items.map {
                            if (it.vocabulary.chinese == hanzi) it.copy(isStudied = false, leitnerBox = null) else it
                        }
                        state.copy(items = updated, results = updated.map { it.vocabulary })
                    }
                }
            }
            loadHskStats()
        }
    }

    fun loadHskStats() {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val totalCounts = dictionaryRepository.getHskLevelCounts()
                    val studyRecords = studyRepository.getAllRecords()
                    val studiedHanzi = studyRecords.map { it.hanzi }.distinct()
                    val hskEntities = dictionaryRepository.getHskVocabForWords(studiedHanzi)

                    val studiedPerLevel = mutableMapOf<Int, MutableSet<String>>()
                    for (entity in hskEntities) {
                        if (entity.hskLevel in 1..7) {
                            studiedPerLevel.getOrPut(entity.hskLevel) { mutableSetOf() }.add(entity.hanzi)
                        }
                    }

                    val stats = (1..7).associateWith { lvl ->
                        val total = totalCounts[lvl] ?: 0
                        val studied = studiedPerLevel[lvl]?.size ?: 0
                        com.matthieu.zi_app.ui.hsk.HskLevelProgress(level = lvl, totalWords = total, studiedWords = studied)
                    }

                    _uiState.update { it.copy(hskLevelStats = stats) }
                }
            } catch (e: Exception) {
                // Ignore stats load failure
            }
        }
    }

    fun randomizeDiceFace() {
        _uiState.update { it.copy(diceFace = rollDiceFace(random)) }
    }

    fun refreshSuggestion() {
        suggestionJob?.cancel()
        resetScrollPosition()
        val nextDiceFace = rollDiceFace(random)
        suggestionJob = viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val knownChars = localVocabularyRepository.getAllDistinctHanzi().toSet()
                    val deckRecords = studyRepository.getAllRecords().map { it.hanzi }.toSet()
                    val allUserVoc = localVocabularyRepository.getAllVocabulary().map { it.chinese }.toSet()
                    val deckWords = deckRecords + allUserVoc
                    val excluded = (recentSuggestions + listOfNotNull(_uiState.value.suggestedWord)).toSet()

                    val recommendation = wordRecommendationEngine.recommendNextWord(
                        knownCharacters = knownChars,
                        deckWords = deckWords,
                        excludedWords = excluded,
                        random = random
                    )
                    recentSuggestions.addLast(recommendation.word)
                    while (recentSuggestions.size > 25) {
                        recentSuggestions.removeFirst()
                    }

                    _uiState.update {
                        it.copy(
                            query = recommendation.word,
                            suggestedWord = recommendation.word,
                            suggestionReason = recommendation.reason.formatDisplay(),
                            isAutoSuggested = true,
                            selectedHskLevel = null,
                            selectedStudyFilter = DictionaryStudyFilter.ALL,
                            diceFace = nextDiceFace
                        )
                    }
                }
                executeSearch(_uiState.value.query, skipDebounce = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(diceFace = nextDiceFace) }
            }
        }
    }

    fun onSearchQueryChanged(newQuery: String) {
        suggestionJob?.cancel()
        if (newQuery != _uiState.value.query) {
            resetScrollPosition()
        }
        val isSuggested = newQuery == _uiState.value.suggestedWord && _uiState.value.suggestedWord != null
        _uiState.update {
            it.copy(
                query = newQuery,
                isAutoSuggested = isSuggested,
                suggestionReason = if (isSuggested) it.suggestionReason else null
            )
        }
        executeSearch(newQuery, skipDebounce = false)
    }

    private fun executeSearch(searchQuery: String, skipDebounce: Boolean, showLoading: Boolean = true) {
        searchJob?.cancel()

        val trimmed = searchQuery.trim()
        val hskFilter = _uiState.value.selectedHskLevel
        val studyFilter = _uiState.value.selectedStudyFilter

        if (trimmed.isEmpty()) {
            if (hskFilter != null) {
                loadHskWords(hskFilter, showLoading = showLoading)
            } else {
                _uiState.update { it.copy(items = emptyList(), results = emptyList(), isSearching = false) }
            }
            return
        }

        searchJob = viewModelScope.launch {
            if (!skipDebounce && debounceMillis > 0) {
                delay(debounceMillis)
            }
            if (showLoading) {
                _uiState.update { it.copy(isSearching = true) }
            }
            try {
                val (rawResults, searchItems) = withContext(Dispatchers.IO) {
                    val searchResults = dictionaryRepository.search(trimmed, limit = 80)
                    val hanziList = searchResults.map { it.chinese }.distinct()
                    val hskMap = dictionaryRepository.getHskVocabForWords(hanziList).associateBy { it.hanzi }
                    val studyRecords = studyRepository.getAllRecords().associateBy { it.hanzi }
                    currentStudyRecords = studyRecords

                    val mapped = searchResults.map { vocab ->
                        val hskLvl = hskMap[vocab.chinese]?.hskLevel?.takeIf { it in 1..7 }
                        val record = studyRecords[vocab.chinese]
                        DictionaryWordItem(
                            vocabulary = vocab,
                            hskLevel = hskLvl,
                            isStudied = record != null,
                            leitnerBox = record?.box
                        )
                    }

                    // Apply HSK filter if selected
                    val hskFiltered = if (hskFilter != null) {
                        mapped.filter { it.hskLevel == hskFilter }
                    } else {
                        mapped
                    }

                    Pair(searchResults, filterWordItems(hskFiltered, studyFilter))
                }

                rawSearchResults = rawResults
                _uiState.update {
                    it.copy(
                        items = searchItems,
                        results = searchItems.map { item -> item.vocabulary },
                        isSearching = false,
                        errorMessage = null
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isSearching = false,
                        errorMessage = e.localizedMessage ?: "Search failed"
                    )
                }
            }
        }
    }

    fun refresh() {
        randomizeDiceFace()
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val records = studyRepository.getAllRecords()
                currentStudyRecords = records.associateBy { it.hanzi }
                refreshHskStats(records)
            }
            val currentQuery = _uiState.value.query.trim()
            val currentHsk = _uiState.value.selectedHskLevel
            val showLoading = _uiState.value.items.isEmpty()
            if (currentQuery.isNotEmpty()) {
                executeSearch(currentQuery, skipDebounce = true, showLoading = showLoading)
            } else if (currentHsk != null) {
                loadHskWords(currentHsk, showLoading = showLoading)
            }
        }
    }

    private fun reapplyFilters() {
        val currentQuery = _uiState.value.query.trim()
        val currentHsk = _uiState.value.selectedHskLevel
        val filter = _uiState.value.selectedStudyFilter

        if (currentQuery.isNotEmpty()) {
            if (rawSearchResults.isNotEmpty()) {
                val hanziList = rawSearchResults.map { it.chinese }.distinct()
                viewModelScope.launch(Dispatchers.IO) {
                    val hskMap = dictionaryRepository.getHskVocabForWords(hanziList).associateBy { it.hanzi }
                    val mapped = rawSearchResults.map { vocab ->
                        val hskLvl = hskMap[vocab.chinese]?.hskLevel?.takeIf { it in 1..7 }
                        val record = currentStudyRecords[vocab.chinese]
                        DictionaryWordItem(
                            vocabulary = vocab,
                            hskLevel = hskLvl,
                            isStudied = record != null,
                            leitnerBox = record?.box
                        )
                    }
                    val hskFiltered = if (currentHsk != null) mapped.filter { it.hskLevel == currentHsk } else mapped
                    val filtered = filterWordItems(hskFiltered, filter)
                    _uiState.update {
                        it.copy(items = filtered, results = filtered.map { item -> item.vocabulary })
                    }
                }
            }
        } else if (currentHsk != null) {
            if (rawLevelWords.isNotEmpty()) {
                val mapped = rawLevelWords.map { vocab ->
                    val record = currentStudyRecords[vocab.chinese]
                    DictionaryWordItem(
                        vocabulary = vocab,
                        hskLevel = currentHsk,
                        isStudied = record != null,
                        leitnerBox = record?.box
                    )
                }
                val filtered = filterWordItems(mapped, filter)
                _uiState.update {
                    it.copy(items = filtered, results = filtered.map { item -> item.vocabulary })
                }
            }
        }
    }

    private fun refreshHskStats(studyRecords: List<com.matthieu.zi_app.LeitnerState>) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val totalCounts = dictionaryRepository.getHskLevelCounts()
                val studiedHanzi = studyRecords.map { it.hanzi }.distinct()
                val hskEntities = dictionaryRepository.getHskVocabForWords(studiedHanzi)

                val studiedPerLevel = mutableMapOf<Int, MutableSet<String>>()
                for (entity in hskEntities) {
                    if (entity.hskLevel in 1..7) {
                        studiedPerLevel.getOrPut(entity.hskLevel) { mutableSetOf() }.add(entity.hanzi)
                    }
                }

                val stats = (1..7).associateWith { lvl ->
                    val total = totalCounts[lvl] ?: 0
                    val studied = studiedPerLevel[lvl]?.size ?: 0
                    com.matthieu.zi_app.ui.hsk.HskLevelProgress(level = lvl, totalWords = total, studiedWords = studied)
                }

                _uiState.update { it.copy(hskLevelStats = stats) }
            } catch (e: Exception) {
                // Ignore stats load failure
            }
        }
    }

    fun selectWord(vocabulary: Vocabulary) {
        viewModelScope.launch {
            val hanzi = vocabulary.chinese
            val charCount = hanzi.codePointCount(0, hanzi.length)

            val polyReadings = if (charCount == 1) {
                dictionaryRepository.getVocabularyForChinese(hanzi)
            } else emptyList()

            val containingCompounds = if (charCount == 1) {
                dictionaryRepository.getWordsContainingCharacter(hanzi).take(30)
            } else emptyList()

            val constituents = if (charCount > 1) hanzi.toCodePointStrings() else emptyList()

            val decomposition = if (charCount == 1) {
                dictionaryRepository.getCharacterDecomposition(hanzi)
            } else null

            val leitnerState = studyRepository.getLeitnerState(hanzi)
            val localVocabs = localVocabularyRepository.getVocabularyForChinese(hanzi)
            val localMatching = localVocabs.find { it.pinyin == vocabulary.pinyin } ?: localVocabs.firstOrNull()

            val isStudying = localMatching != null && localMatching.english.isNotEmpty()
            val selectedTranslations = if (isStudying) {
                localMatching!!.english.toSet()
            } else {
                emptySet()
            }

            val mergedEnglish = ArrayList((vocabulary.english + (localMatching?.english ?: emptyList())).distinct())
            val displayWord = Vocabulary(
                chinese = vocabulary.chinese,
                pinyin = vocabulary.pinyin.ifEmpty { localMatching?.pinyin ?: "" },
                english = mergedEnglish
            )

            _uiState.update {
                it.copy(
                    selectedWord = displayWord,
                    selectedCharReadings = polyReadings,
                    containingCompounds = containingCompounds,
                    constituentCharacters = constituents,
                    selectedCharacterDecomposition = decomposition,
                    isInStudyQueue = isStudying,
                    currentBox = if (isStudying) (leitnerState?.box ?: 0) else null,
                    selectedTranslations = selectedTranslations
                )
            }
        }
    }

    fun selectCharacterFromConstituent(char: String) {
        clearSelection()
        suggestionJob?.cancel()
        resetScrollPosition()
        val isSuggested = char == _uiState.value.suggestedWord && _uiState.value.suggestedWord != null
        _uiState.update {
            it.copy(
                query = char,
                isAutoSuggested = isSuggested,
                suggestionReason = if (isSuggested) it.suggestionReason else null
            )
        }
        executeSearch(char, skipDebounce = true)
    }

    fun selectComponent(component: com.matthieu.zi_app.CharacterComponent) {
        val target = component.baseRadical ?: component.glyph
        selectCharacterFromConstituent(target)
    }

    fun clearSelection() {
        _uiState.update {
            it.copy(
                selectedWord = null,
                selectedCharReadings = emptyList(),
                containingCompounds = emptyList(),
                constituentCharacters = emptyList(),
                selectedCharacterDecomposition = null,
                selectedTranslations = emptySet()
            )
        }
    }

    fun toggleTranslationForStudy(translation: String) {
        val word = _uiState.value.selectedWord ?: return
        viewModelScope.launch {
            val cleanTrans = translation.trim()
            if (cleanTrans.isEmpty()) return@launch

            val currentSelected = _uiState.value.selectedTranslations
            val isSelected = currentSelected.contains(cleanTrans)

            val newSelected = if (isSelected) {
                currentSelected - cleanTrans
            } else {
                currentSelected + cleanTrans
            }

            if (isSelected) {
                localVocabularyRepository.removeTranslation(word.chinese, word.pinyin, cleanTrans)
            } else {
                localVocabularyRepository.addTranslation(word.chinese, word.pinyin, cleanTrans)
            }

            var isInStudy = _uiState.value.isInStudyQueue
            var box = _uiState.value.currentBox
            if (!isSelected && !isInStudy) {
                studyRepository.recordReviewGrade(word.chinese, ReviewGrade.AGAIN)
                val newState = studyRepository.getLeitnerState(word.chinese)
                isInStudy = true
                box = newState?.box ?: 0
            }

            _uiState.update {
                it.copy(
                    selectedTranslations = newSelected,
                    isInStudyQueue = isInStudy,
                    currentBox = box
                )
            }
        }
    }

    fun addCustomTranslation(customText: String) {
        val word = _uiState.value.selectedWord ?: return
        viewModelScope.launch {
            val cleanTrans = customText.trim()
            if (cleanTrans.isEmpty()) return@launch

            localVocabularyRepository.addTranslation(word.chinese, word.pinyin, cleanTrans)

            var isInStudy = _uiState.value.isInStudyQueue
            var box = _uiState.value.currentBox
            if (!isInStudy) {
                studyRepository.recordReviewGrade(word.chinese, ReviewGrade.AGAIN)
                val newState = studyRepository.getLeitnerState(word.chinese)
                isInStudy = true
                box = newState?.box ?: 0
            }

            val updatedEnglish = ArrayList((word.english + cleanTrans).distinct())
            val updatedWord = Vocabulary(
                chinese = word.chinese,
                pinyin = word.pinyin,
                english = updatedEnglish
            )
            val newSelected = _uiState.value.selectedTranslations + cleanTrans

            _uiState.update {
                it.copy(
                    selectedWord = updatedWord,
                    selectedTranslations = newSelected,
                    isInStudyQueue = isInStudy,
                    currentBox = box
                )
            }
        }
    }

    fun toggleAddToStudy(vocabulary: Vocabulary) {
        viewModelScope.launch {
            val hanzi = vocabulary.chinese
            val currentState = studyRepository.getLeitnerState(hanzi)
            val isCurrentlyStudying = _uiState.value.isInStudyQueue || currentState != null

            if (!isCurrentlyStudying) {
                val translationsToUse = if (_uiState.value.selectedTranslations.isNotEmpty()) {
                    _uiState.value.selectedTranslations.toList()
                } else {
                    vocabulary.english
                }

                localVocabularyRepository.addVocabulary(
                    Vocabulary(chinese = vocabulary.chinese, pinyin = vocabulary.pinyin, english = ArrayList(translationsToUse))
                )
                studyRepository.recordReviewGrade(hanzi, ReviewGrade.AGAIN)
                val newState = studyRepository.getLeitnerState(hanzi)

                _uiState.update {
                    it.copy(
                        isInStudyQueue = true,
                        currentBox = newState?.box ?: 0,
                        selectedTranslations = translationsToUse.toSet()
                    )
                }
            } else {
                studyRepository.deleteRecord(hanzi)
                localVocabularyRepository.deleteWord(hanzi, vocabulary.pinyin)
                if (hanzi.codePointCount(0, hanzi.length) == 1) {
                    localVocabularyRepository.deleteCharacter(hanzi)
                }

                _uiState.update {
                    it.copy(
                        isInStudyQueue = false,
                        currentBox = null,
                        selectedTranslations = emptySet()
                    )
                }
            }
            loadHskStats()
        }
    }

    companion object {
        fun provideFactory(
            dictionaryRepository: VocabularyRepository,
            localVocabularyRepository: VocabularyRepository,
            studyRepository: StudyRepository,
            wordRecommendationEngine: WordRecommendationEngine = WordRecommendationEngine(dictionaryRepository),
            initialHskLevel: Int? = null
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return DictionaryViewModel(
                    dictionaryRepository,
                    localVocabularyRepository,
                    studyRepository,
                    wordRecommendationEngine = wordRecommendationEngine,
                    initialHskLevel = initialHskLevel
                ) as T
            }
        }
    }
}
