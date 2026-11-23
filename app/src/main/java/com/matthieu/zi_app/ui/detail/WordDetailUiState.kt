package com.matthieu.zi_app.ui.detail

import com.matthieu.zi_app.CharacterDecomposition
import com.matthieu.zi_app.Vocabulary

data class ConstituentCharInfo(
    val hanzi: String,
    val pinyin: String = "",
    val firstDefinition: String = "",
    val isStudied: Boolean = false,
    val leitnerBox: Int? = null
)

data class CompoundWordInfo(
    val vocabulary: Vocabulary,
    val hskLevel: Int? = null,
    val isStudied: Boolean = false,
    val leitnerBox: Int? = null
)

data class WordDetailUiState(
    val hanzi: String = "",
    val pinyin: String = "",
    val word: Vocabulary? = null,
    val polyReadings: List<Vocabulary> = emptyList(),
    val constituents: List<ConstituentCharInfo> = emptyList(),
    val compounds: List<CompoundWordInfo> = emptyList(),
    val decomposition: CharacterDecomposition? = null,
    val strokeCount: Int? = null,
    val hskLevel: Int? = null,
    val isInStudy: Boolean = false,
    val currentBox: Int? = null,
    val selectedTranslations: Set<String> = emptySet(),
    val isLoading: Boolean = true,
    val errorMessage: String? = null
)
