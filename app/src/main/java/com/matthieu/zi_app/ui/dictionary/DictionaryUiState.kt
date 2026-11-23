package com.matthieu.zi_app.ui.dictionary

import com.matthieu.zi_app.CharacterDecomposition
import com.matthieu.zi_app.Vocabulary
import com.matthieu.zi_app.ui.hsk.HskLevelProgress

enum class DictionaryStudyFilter(val label: String) {
    ALL("All"),
    UNLEARNED("Unlearned"),
    IN_STUDY("In Study"),
    BOX_0("Box 0"),
    BOX_1_3("Box 1–3"),
    BOX_4_6("Box 4–6"),
    BOX_7_PLUS("Box 7+")
}

data class DictionaryWordItem(
    val vocabulary: Vocabulary,
    val hskLevel: Int? = null,
    val isStudied: Boolean = false,
    val leitnerBox: Int? = null
)

data class DictionaryUiState(
    val query: String = "",
    val results: List<Vocabulary> = emptyList(),
    val items: List<DictionaryWordItem> = emptyList(),
    val selectedHskLevel: Int? = null,
    val selectedStudyFilter: DictionaryStudyFilter = DictionaryStudyFilter.ALL,
    val selectedWord: Vocabulary? = null,
    val selectedCharReadings: List<Vocabulary> = emptyList(),
    val containingCompounds: List<Vocabulary> = emptyList(),
    val constituentCharacters: List<String> = emptyList(),
    val selectedCharacterDecomposition: CharacterDecomposition? = null,
    val isInStudyQueue: Boolean = false,
    val currentBox: Int? = null,
    val selectedTranslations: Set<String> = emptySet(),
    val isSearching: Boolean = false,
    val errorMessage: String? = null,
    val suggestedWord: String? = null,
    val suggestionReason: String? = null,
    val isAutoSuggested: Boolean = false,
    val hskLevelStats: Map<Int, HskLevelProgress> = emptyMap()
)
