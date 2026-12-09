package com.matthieu.zi_app.ui.dictionary

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.setValue
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.matthieu.zi_app.Vocabulary
import com.matthieu.zi_app.ui.theme.AndZiThemeCustom
import com.matthieu.zi_app.ui.theme.buildPinyinToneAnnotatedString
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DictionaryScreen(
    viewModel: DictionaryViewModel,
    onNavigateToWord: (hanzi: String, pinyin: String) -> Unit = { _, _ -> },
    onOpenHskBrowser: (Int) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val initialScroll = remember(viewModel) {
        viewModel.resolveRestoredScrollPosition(uiState.items)
    }
    val wordsListState = remember(viewModel) {
        LazyListState(
            firstVisibleItemIndex = initialScroll.first,
            firstVisibleItemScrollOffset = initialScroll.second
        )
    }
    var hasRestoredScroll by remember(viewModel) {
        mutableStateOf(
            uiState.items.isNotEmpty() ||
                (viewModel.savedScrollIndex == 0 && viewModel.savedScrollOffset == 0)
        )
    }
    val isWordsListScrollable by remember(wordsListState) {
        derivedStateOf { wordsListState.canScrollForward || wordsListState.canScrollBackward }
    }

    LaunchedEffect(uiState.items.isNotEmpty()) {
        if (!hasRestoredScroll && uiState.items.isNotEmpty()) {
            val (restoredIdx, restoredOffset) = viewModel.resolveRestoredScrollPosition(uiState.items)
            wordsListState.scrollToItem(restoredIdx, restoredOffset)
            hasRestoredScroll = true
        }
    }

    val currentFilterKey = Triple(uiState.query, uiState.selectedHskLevel, uiState.selectedStudyFilter)
    var lastFilterKey by remember(viewModel) { mutableStateOf(currentFilterKey) }
    LaunchedEffect(currentFilterKey) {
        if (lastFilterKey != currentFilterKey) {
            lastFilterKey = currentFilterKey
            hasRestoredScroll = true
            wordsListState.scrollToItem(0)
        }
    }

    val currentItemsState = rememberUpdatedState(uiState.items)
    val isSearchingState = rememberUpdatedState(uiState.isSearching)
    LaunchedEffect(wordsListState, hasRestoredScroll) {
        if (!hasRestoredScroll) return@LaunchedEffect
        snapshotFlow {
            Triple(
                wordsListState.firstVisibleItemIndex,
                wordsListState.firstVisibleItemScrollOffset,
                wordsListState.layoutInfo.visibleItemsInfo.isNotEmpty()
            )
        }.collect { (index, offset, hasVisibleItems) ->
            val items = currentItemsState.value
            if (hasVisibleItems && !isSearchingState.value && items.isNotEmpty()) {
                val anchorKeys = items
                    .drop(index.coerceIn(0, items.lastIndex))
                    .take(5)
                    .map { "${it.vocabulary.chinese}_${it.vocabulary.pinyin}" }
                viewModel.updateScrollPosition(index, offset, anchorKeys)
            }
        }
    }

    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose { }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        modifier = modifier
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            // Search Input Header
            OutlinedTextField(
                value = uiState.query,
                onValueChange = { viewModel.onSearchQueryChanged(it) },
                modifier = Modifier.fillMaxWidth(),
                placeholder = {
                    Text(
                        text = "Search Hanzi, Pinyin (ni3hao3), or English...",
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Search",
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { viewModel.refreshSuggestion() },
                            modifier = Modifier.semantics {
                                stateDescription = "Dice face ${uiState.diceFace}"
                            }
                        ) {
                            Icon(
                                imageVector = diceFaceImageVector(uiState.diceFace),
                                contentDescription = "Suggest another word",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (uiState.query.isNotEmpty()) {
                            IconButton(onClick = { viewModel.onSearchQueryChanged("") }) {
                                Icon(
                                    imageVector = Icons.Default.Clear,
                                    contentDescription = "Clear",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface
                )
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Filter Row 1: HSK Curriculum Level Filter
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val isAllLevels = uiState.selectedHskLevel == null
                FilterChip(
                    selected = isAllLevels,
                    onClick = { viewModel.selectHskLevel(null) },
                    label = {
                        Text(
                            text = "All Words",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (isAllLevels) FontWeight.Bold else FontWeight.Normal
                            )
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                )

                for (lvl in 1..7) {
                    val isSelected = uiState.selectedHskLevel == lvl
                    val label = if (lvl == 7) "HSK 7+" else "HSK $lvl"
                    val progress = uiState.hskLevelStats[lvl]
                    val chipText = if (progress != null && progress.totalWords > 0) {
                        "$label (${progress.percentageInt}%)"
                    } else label

                    FilterChip(
                        selected = isSelected,
                        onClick = { viewModel.selectHskLevel(lvl) },
                        label = {
                            Text(
                                text = chipText,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                )
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Filter Row 2: Study Status & Leitner Box Filter
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DictionaryStudyFilter.values().forEach { filter ->
                    val isSelected = uiState.selectedStudyFilter == filter
                    FilterChip(
                        selected = isSelected,
                        onClick = { viewModel.selectStudyFilter(filter) },
                        label = {
                            Text(
                                text = filter.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                )
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Contextual Suggestion Banner
            if (uiState.isAutoSuggested && !uiState.suggestionReason.isNullOrBlank()) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { viewModel.refreshSuggestion() },
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = "Suggestion",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "✨ Suggested for you",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = uiState.suggestionReason!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = diceFaceImageVector(uiState.diceFace),
                            contentDescription = "Suggest another",
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // Results Section
            when {
                uiState.isSearching -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }

                uiState.items.isEmpty() -> {
                    if (uiState.query.isEmpty() && uiState.selectedHskLevel == null) {
                        // Discovery View: Show HSK Curriculum Levels to browse
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentPadding = PaddingValues(vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            item {
                                Column(modifier = Modifier.padding(top = 4.dp, bottom = 4.dp)) {
                                    Text(
                                        text = "HSK Curriculum",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                    Text(
                                        text = "Select a level to browse vocabulary or search above",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            items((1..7).toList()) { lvl ->
                                val progress = uiState.hskLevelStats[lvl]
                                val label = if (lvl == 7) "HSK 7–9 (Advanced)" else "HSK $lvl"
                                HskLevelOverviewCard(
                                    level = lvl,
                                    label = label,
                                    progress = progress,
                                    onClick = { viewModel.selectHskLevel(lvl) }
                                )
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "No matching words found",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (uiState.selectedHskLevel != null || uiState.selectedStudyFilter != DictionaryStudyFilter.ALL) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    OutlinedButton(
                                        onClick = {
                                            viewModel.selectHskLevel(null)
                                            viewModel.selectStudyFilter(DictionaryStudyFilter.ALL)
                                        }
                                    ) {
                                        Text("Clear Filters")
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    // Words List
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        LazyColumn(
                            state = wordsListState,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(end = if (isWordsListScrollable) 12.dp else 0.dp),
                            contentPadding = PaddingValues(vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(uiState.items, key = { "${it.vocabulary.chinese}_${it.vocabulary.pinyin}" }) { item ->
                                DictionaryWordItemCard(
                                    item = item,
                                    onClick = { onNavigateToWord(item.vocabulary.chinese, item.vocabulary.pinyin) },
                                    onToggleStudy = { viewModel.quickToggleStudy(item) }
                                )
                            }
                        }

                        if (isWordsListScrollable) {
                            VerticalLazyScrollbar(
                                listState = wordsListState,
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .fillMaxHeight()
                                    .padding(vertical = 4.dp)
                                    .testTag("dictionary_vocab_scrollbar")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DictionaryWordItemCard(
    item: DictionaryWordItem,
    onClick: () -> Unit,
    onToggleStudy: () -> Unit,
    modifier: Modifier = Modifier
) {
    val word = item.vocabulary
    val annotatedPinyin = buildPinyinToneAnnotatedString(word.pinyin, AndZiThemeCustom.toneColors)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Chinese Hanzi
            Text(
                text = word.chinese,
                style = if (word.chinese.length > 3) AndZiThemeCustom.chineseTypography.hanziMedium.copy(fontSize = 20.sp) else AndZiThemeCustom.chineseTypography.hanziMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.widthIn(min = 55.dp, max = 100.dp)
            )

            Spacer(modifier = Modifier.width(10.dp))

            // Pinyin, English, and Badges
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = annotatedPinyin,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                    )
                    if (item.hskLevel != null) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                        ) {
                            Text(
                                text = "H${item.hskLevel}",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                Text(
                    text = word.english.joinToString("; "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Action: In Deck status vs. Add button
            if (item.isStudied) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                    modifier = Modifier.clickable { onToggleStudy() }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "In Deck",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (item.leitnerBox != null) "Box ${item.leitnerBox}" else "In Deck",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            } else {
                OutlinedButton(
                    onClick = onToggleStudy,
                    shape = RoundedCornerShape(20.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Add",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Add",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }
    }
}

@Composable
fun DictionaryResultCard(
    word: Vocabulary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    DictionaryWordItemCard(
        item = DictionaryWordItem(vocabulary = word),
        onClick = onClick,
        onToggleStudy = {},
        modifier = modifier
    )
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun WordDetailSheetContent(
    word: Vocabulary,
    polyReadings: List<Vocabulary>,
    constituents: List<String>,
    compounds: List<Vocabulary>,
    isInStudy: Boolean,
    currentBox: Int?,
    selectedTranslations: Set<String>,
    onToggleStudy: () -> Unit,
    onToggleTranslation: (String) -> Unit,
    onSelectConstituent: (String) -> Unit,
    onSelectCompound: (Vocabulary) -> Unit,
    modifier: Modifier = Modifier,
    onAddCustomTranslation: (String) -> Unit = {},
    decomposition: com.matthieu.zi_app.CharacterDecomposition? = null,
    onSelectComponent: ((com.matthieu.zi_app.CharacterComponent) -> Unit)? = null
) {
    val annotatedPinyin = buildPinyinToneAnnotatedString(word.pinyin, AndZiThemeCustom.toneColors)
    var customTranslationInput by androidx.compose.runtime.remember(word.chinese, word.pinyin) { androidx.compose.runtime.mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = 24.dp, end = 24.dp, bottom = 32.dp)
    ) {
        // Top Overview Row: Hanzi + Pinyin stacked vertically on the left, Study button on the right
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 16.dp)
            ) {
                val hanziStyle = when {
                    word.chinese.length <= 1 -> AndZiThemeCustom.chineseTypography.hanziCard
                    word.chinese.length <= 3 -> AndZiThemeCustom.chineseTypography.hanziLarge
                    else -> AndZiThemeCustom.chineseTypography.hanziMedium
                }

                Text(
                    text = word.chinese,
                    style = hanziStyle,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = annotatedPinyin,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold)
                )

                if (currentBox != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "SRS: Box $currentBox",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Button(
                onClick = onToggleStudy,
                shape = RoundedCornerShape(12.dp),
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = if (isInStudy) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.primary,
                    contentColor = if (isInStudy) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onPrimary
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Icon(
                    imageVector = if (isInStudy) Icons.Default.Check else Icons.Default.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = if (isInStudy) "Studying" else "Study")
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Definitions",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Tap definition to add/remove",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Spacer(modifier = Modifier.height(8.dp))

        word.english.forEachIndexed { index, def ->
            val isSelected = selectedTranslations.contains(def)
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isSelected) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                },
                border = BorderStroke(
                    width = if (isSelected) 1.5.dp else 1.dp,
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onToggleTranslation(def) }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (isSelected) Icons.Default.Check else Icons.Default.Add,
                        contentDescription = if (isSelected) "Included in study" else "Tap to include in study",
                        tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "${index + 1}. $def",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                        ),
                        color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    if (isSelected) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                        ) {
                            Text(
                                text = "In Study",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = customTranslationInput,
                onValueChange = { customTranslationInput = it },
                placeholder = {
                    Text(
                        text = "Add custom translation...",
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = {
                    if (customTranslationInput.isNotBlank()) {
                        onAddCustomTranslation(customTranslationInput)
                        customTranslationInput = ""
                    }
                },
                enabled = customTranslationInput.isNotBlank(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(text = "Add")
            }
        }

        if (decomposition != null && decomposition.components.isNotEmpty()) {
            Spacer(modifier = Modifier.height(16.dp))
            com.matthieu.zi_app.ui.detail.CharacterDecompositionSection(
                decomposition = decomposition,
                onComponentClick = { comp ->
                    onSelectComponent?.invoke(comp) ?: onSelectConstituent(comp.baseRadical ?: comp.glyph)
                }
            )
        }

        if (constituents.isNotEmpty()) {
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Constituent Characters",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                constituents.forEach { char ->
                    Card(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelectConstituent(char) },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = char,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }
            }
        }

        if (compounds.isNotEmpty()) {
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Common Compound Words (${compounds.size})",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                compounds.take(12).forEach { compound ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelectCompound(compound) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = compound.chinese,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = buildPinyinToneAnnotatedString(compound.pinyin, AndZiThemeCustom.toneColors),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun HskLevelOverviewCard(
    level: Int,
    label: String,
    progress: com.matthieu.zi_app.ui.hsk.HskLevelProgress?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = "$level",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.size(20.dp)
                )
            }

            if (progress != null && progress.totalWords > 0) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${progress.studiedWords} / ${progress.totalWords} words",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${progress.percentageInt}%",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { progress.percentage },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    strokeCap = StrokeCap.Round
                )
            }
        }
    }
}

private data class ScrollbarMetrics(
    val scrollFraction: Float,
    val thumbFraction: Float,
    val totalScrollRange: Float,
    val itemPitch: Float,
    val totalItemsCount: Int
)

private fun computeScrollbarMetrics(layoutInfo: LazyListLayoutInfo): ScrollbarMetrics? {
    val visibleItems = layoutInfo.visibleItemsInfo
    val totalItems = layoutInfo.totalItemsCount
    val viewportHeight = (layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset).toFloat()
    if (visibleItems.isEmpty() || totalItems <= 0 || viewportHeight <= 0f) return null

    val spacing = layoutInfo.mainAxisItemSpacing.toFloat()
    val avgItemSize = visibleItems.sumOf { it.size }.toFloat() / visibleItems.size
    val itemPitch = (avgItemSize + spacing).coerceAtLeast(1f)

    val firstItem = visibleItems.first()
    val estimatedScrollOffset = (
        firstItem.index * itemPitch +
            (layoutInfo.viewportStartOffset - firstItem.offset).toFloat()
    ).coerceAtLeast(0f)

    val lastItem = visibleItems.last()
    val remainingItemsBelow = (totalItems - 1 - lastItem.index).coerceAtLeast(0)
    val bottomItemOverflow = (
        lastItem.offset + lastItem.size + layoutInfo.afterContentPadding - layoutInfo.viewportEndOffset
    ).coerceAtLeast(0).toFloat()
    val estimatedRemainingScroll = (remainingItemsBelow * itemPitch + bottomItemOverflow).coerceAtLeast(0f)

    val totalScrollRange = estimatedScrollOffset + estimatedRemainingScroll
    if (totalScrollRange <= 0.5f) return null

    val scrollFraction = (estimatedScrollOffset / totalScrollRange).coerceIn(0f, 1f)
    val thumbFraction = (viewportHeight / (viewportHeight + totalScrollRange)).coerceIn(0.05f, 1f)

    return ScrollbarMetrics(
        scrollFraction = scrollFraction,
        thumbFraction = thumbFraction,
        totalScrollRange = totalScrollRange,
        itemPitch = itemPitch,
        totalItemsCount = totalItems
    )
}

@Composable
fun VerticalLazyScrollbar(
    listState: LazyListState,
    modifier: Modifier = Modifier,
    thumbWidth: Dp = 5.dp,
    touchTargetWidth: Dp = 12.dp,
    minThumbHeight: Dp = 36.dp,
    thumbColor: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.14f)
) {
    val metrics by remember(listState) {
        derivedStateOf {
            if (!listState.canScrollForward && !listState.canScrollBackward) {
                null
            } else {
                computeScrollbarMetrics(listState.layoutInfo)
            }
        }
    }
    val activeMetrics = metrics ?: return

    val density = LocalDensity.current
    val minThumbPx = with(density) { minThumbHeight.toPx() }
    var trackHeightPx by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    val isActive = listState.isScrollInProgress || isDragging
    val thumbAlpha by animateFloatAsState(
        targetValue = if (isActive) 0.85f else 0.45f,
        label = "scrollbarThumbAlpha"
    )

    val currentMetricsState = rememberUpdatedState(activeMetrics)
    val currentTrackHeightState = rememberUpdatedState(trackHeightPx)

    Canvas(
        modifier = modifier
            .width(touchTargetWidth)
            .semantics {
                stateDescription = "${(activeMetrics.scrollFraction * 100).toInt()}%"
            }
            .onSizeChanged { trackHeightPx = it.height.toFloat() }
            .pointerInput(listState) {
                var grabOffsetInThumb = 0f
                var pointerY = 0f

                fun scrollToPointer() {
                    val m = currentMetricsState.value
                    val tHeight = currentTrackHeightState.value
                    if (tHeight <= 0f) return
                    val clampedMin = minThumbPx.coerceAtMost(tHeight * 0.5f)
                    val thHeight = (tHeight * m.thumbFraction).coerceIn(clampedMin, tHeight)
                    val maxTop = (tHeight - thHeight).coerceAtLeast(1f)
                    val targetFraction = ((pointerY - grabOffsetInThumb) / maxTop).coerceIn(0f, 1f)
                    val targetPixel = targetFraction * m.totalScrollRange
                    val targetIndex = (targetPixel / m.itemPitch)
                        .toInt()
                        .coerceIn(0, (m.totalItemsCount - 1).coerceAtLeast(0))
                    val targetOffset = (targetPixel - targetIndex * m.itemPitch)
                        .toInt()
                        .coerceAtLeast(0)
                    coroutineScope.launch {
                        listState.scrollToItem(targetIndex, targetOffset)
                    }
                }

                detectVerticalDragGestures(
                    onDragStart = { startOffset ->
                        isDragging = true
                        pointerY = startOffset.y
                        val m = currentMetricsState.value
                        val tHeight = currentTrackHeightState.value
                        if (tHeight > 0f) {
                            val clampedMin = minThumbPx.coerceAtMost(tHeight * 0.5f)
                            val thHeight = (tHeight * m.thumbFraction).coerceIn(clampedMin, tHeight)
                            val maxTop = (tHeight - thHeight).coerceAtLeast(0f)
                            val curTop = maxTop * m.scrollFraction
                            if (startOffset.y in curTop..(curTop + thHeight)) {
                                grabOffsetInThumb = startOffset.y - curTop
                            } else {
                                grabOffsetInThumb = thHeight / 2f
                                scrollToPointer()
                            }
                        }
                    },
                    onDragEnd = { isDragging = false },
                    onDragCancel = { isDragging = false },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        pointerY += dragAmount
                        scrollToPointer()
                    }
                )
            }
    ) {
        val barWidthPx = thumbWidth.toPx().coerceAtMost(size.width)
        val barLeft = size.width - barWidthPx
        val cornerRadius = CornerRadius(barWidthPx / 2f, barWidthPx / 2f)

        // Track
        drawRoundRect(
            color = trackColor,
            topLeft = Offset(barLeft, 0f),
            size = Size(barWidthPx, size.height),
            cornerRadius = cornerRadius
        )

        // Thumb
        val clampedMin = minThumbPx.coerceAtMost(size.height * 0.5f)
        val thumbHeightPx = (size.height * activeMetrics.thumbFraction).coerceIn(clampedMin, size.height)
        val maxThumbTopPx = (size.height - thumbHeightPx).coerceAtLeast(0f)
        val thumbTopPx = maxThumbTopPx * activeMetrics.scrollFraction

        drawRoundRect(
            color = thumbColor.copy(alpha = thumbAlpha),
            topLeft = Offset(barLeft, thumbTopPx),
            size = Size(barWidthPx, thumbHeightPx),
            cornerRadius = cornerRadius
        )
    }
}

private val diceFaceVectors: Map<Int, ImageVector> by lazy {
    VALID_DICE_FACES.associateWith { face -> buildDiceFaceVector(face) }
}

fun diceFaceImageVector(face: Int): ImageVector {
    val validFace = if (face in VALID_DICE_FACES) face else 5
    return diceFaceVectors.getValue(validFace)
}

private fun buildDiceFaceVector(face: Int): ImageVector {
    val pips: List<Pair<Float, Float>> = when (face) {
        1 -> listOf(12f to 12f)
        2 -> listOf(7.5f to 16.5f, 16.5f to 7.5f)
        3 -> listOf(7.5f to 16.5f, 12f to 12f, 16.5f to 7.5f)
        5 -> listOf(7.5f to 7.5f, 7.5f to 16.5f, 12f to 12f, 16.5f to 7.5f, 16.5f to 16.5f)
        6 -> listOf(
            7.5f to 7.5f,
            7.5f to 12f,
            7.5f to 16.5f,
            16.5f to 7.5f,
            16.5f to 12f,
            16.5f to 16.5f
        )
        else -> listOf(7.5f to 7.5f, 7.5f to 16.5f, 12f to 12f, 16.5f to 7.5f, 16.5f to 16.5f)
    }
    val pipRadius = if (face == 1) 1.8f else 1.5f

    return ImageVector.Builder(
        name = "DiceFace$face",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            fill = SolidColor(Color.Black),
            pathFillType = PathFillType.EvenOdd
        ) {
            // Outer rounded square matching Material Design 24dp icon grid (3..21, corner radius 2)
            moveTo(19f, 3f)
            horizontalLineTo(5f)
            curveTo(3.9f, 3f, 3f, 3.9f, 3f, 5f)
            verticalLineToRelative(14f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(14f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            verticalLineTo(5f)
            curveTo(21f, 3.9f, 20.1f, 3f, 19f, 3f)
            close()

            for ((cx, cy) in pips) {
                moveTo(cx - pipRadius, cy)
                arcToRelative(
                    a = pipRadius,
                    b = pipRadius,
                    theta = 0f,
                    isMoreThanHalf = true,
                    isPositiveArc = true,
                    dx1 = 2f * pipRadius,
                    dy1 = 0f
                )
                arcToRelative(
                    a = pipRadius,
                    b = pipRadius,
                    theta = 0f,
                    isMoreThanHalf = true,
                    isPositiveArc = true,
                    dx1 = -2f * pipRadius,
                    dy1 = 0f
                )
                close()
            }
        }
    }.build()
}
