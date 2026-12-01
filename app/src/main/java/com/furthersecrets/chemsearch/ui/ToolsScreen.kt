package com.furthersecrets.chemsearch.ui

import com.furthersecrets.chemsearch.R
import androidx.annotation.StringRes
import androidx.compose.ui.res.stringResource
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.furthersecrets.chemsearch.ChemViewModel
import com.furthersecrets.chemsearch.data.ApiClient
import com.furthersecrets.chemsearch.data.AiProvider
import com.furthersecrets.chemsearch.data.BalancedReactionResult
import com.furthersecrets.chemsearch.data.CompoundProperty
import com.furthersecrets.chemsearch.data.DescSource
import com.furthersecrets.chemsearch.data.StoichiometryEngine
import com.furthersecrets.chemsearch.data.StoichiometryEngine.StoichUnit
import com.furthersecrets.chemsearch.data.GeminiContent
import com.furthersecrets.chemsearch.data.GeminiPart
import com.furthersecrets.chemsearch.data.GeminiRequest
import com.furthersecrets.chemsearch.data.GhsData
import com.furthersecrets.chemsearch.data.GroqMessage
import com.furthersecrets.chemsearch.data.GroqRequest
import com.furthersecrets.chemsearch.data.PhPohInputException
import com.furthersecrets.chemsearch.data.PhPohInputType
import com.furthersecrets.chemsearch.data.SdfSource
import com.furthersecrets.chemsearch.data.balanceChemicalReaction
import com.furthersecrets.chemsearch.data.buildSdfIdentifierCandidates
import com.furthersecrets.chemsearch.data.calculateOxidationStates
import com.furthersecrets.chemsearch.data.fetchGeneratedSdfFromIdentifiers
import com.furthersecrets.chemsearch.data.calculatePhPoh
import com.furthersecrets.chemsearch.data.calculateMolarMass as calculateDomainMolarMass
import com.furthersecrets.chemsearch.data.formulaCharge
import com.furthersecrets.chemsearch.data.formatPhPohNumber
import com.furthersecrets.chemsearch.data.formatConventionalFormula
import com.furthersecrets.chemsearch.data.isUsableSdf
import com.furthersecrets.chemsearch.data.parseFormulaElementCounts
import com.furthersecrets.chemsearch.data.parseCompareCompoundInputs
import com.furthersecrets.chemsearch.data.previewComparisonCellText
import com.google.gson.JsonObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
fun ToolsScreen(
    isDark: Boolean,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    jumpToTool: Int = 0,
    jumpToToolVersion: Int = 0,
    vm: ChemViewModel = androidx.lifecycle.viewmodel.compose.viewModel(),
    defaultDescSource: DescSource = DescSource.PUBCHEM,
    aiProvider: AiProvider = AiProvider.GEMINI,
    getAiKey: (AiProvider) -> String? = { null },
    getSelectedAiModel: (AiProvider) -> String = { it.modelName },
    prefillCompareCompounds: List<String> = emptyList(),
    prefillCompareVersion: Int = 0,
    onSearchCompoundFromTool: (String) -> Unit = {}
) {
    var selectedTool by remember { mutableStateOf(0) }
    var toolSearch by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(ToolCategory.ALL) }
    var isReordering by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val prefs = remember(context) { context.getSharedPreferences("chemsearch_prefs", Context.MODE_PRIVATE) }
    var toolViewMode by remember {
        mutableStateOf(
            ToolViewMode.entries.firstOrNull { it.name == prefs.getString(TOOL_VIEW_MODE_PREF, null) }
                ?: ToolViewMode.LIST
        )
    }
    val compact = LocalCompactMode.current

    LaunchedEffect(jumpToTool, jumpToToolVersion) {
        if (jumpToTool != 0) selectedTool = jumpToTool
    }
    LaunchedEffect(selectedTool) {
        if (selectedTool != 0 && isReordering) isReordering = false
    }

    val defaultTools = DEFAULT_TOOLS
    val defaultToolIds = defaultTools.map { it.id }
    var toolOrder by remember { mutableStateOf(loadToolOrder(prefs, defaultToolIds)) }
    val toolsById = defaultTools.associateBy { it.id }
    val orderedTools = toolOrder.mapNotNull { id -> toolsById[id] }.ifEmpty { defaultTools }

    val filteredTools = remember(toolSearch, orderedTools, selectedCategory, context) {
        val categoryFiltered = if (selectedCategory == ToolCategory.ALL) orderedTools
        else orderedTools.filter { it.category == selectedCategory }
        if (toolSearch.isBlank()) categoryFiltered
        else categoryFiltered.filter {
            context.getString(it.titleRes).contains(toolSearch, ignoreCase = true) ||
                    context.getString(it.subtitleRes).contains(toolSearch, ignoreCase = true)
        }
    }
    val visibleTools = if (isReordering) orderedTools else filteredTools
    fun moveTool(fromIndex: Int, toIndex: Int) {
        if (fromIndex == toIndex) return
        if (fromIndex !in toolOrder.indices || toIndex !in toolOrder.indices) return
        val updated = toolOrder.toMutableList()
        val item = updated.removeAt(fromIndex)
        updated.add(toIndex, item)
        toolOrder = updated
        saveToolOrder(prefs, updated)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(contentPadding)
            .verticalScroll(rememberScrollState())
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            ) { focusManager.clearFocus() },
        verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = if (compact) 0.dp else 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(stringResource(R.string.ui_tools),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            if (selectedTool == 0 && defaultTools.size > 1) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ToolViewToggle(
                        viewMode = toolViewMode,
                        onViewModeChange = { mode ->
                            toolViewMode = mode
                            prefs.edit().putString(TOOL_VIEW_MODE_PREF, mode.name).apply()
                        }
                    )
                    IconButton(
                        onClick = {
                            toolOrder = defaultToolIds
                            saveToolOrder(prefs, defaultToolIds)
                            selectedCategory = ToolCategory.ALL
                            toolSearch = ""
                        },
                        modifier = Modifier.size(if (compact) 34.dp else 38.dp)
                    ) {
                        Icon(
                            Icons.Default.RestartAlt,
                            contentDescription = stringResource(R.string.ui_reset_tool_order),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(if (compact) 19.dp else 21.dp)
                        )
                    }
                    TextButton(
                        onClick = {
                            val next = !isReordering
                            isReordering = next
                            if (next) {
                                toolSearch = ""
                                selectedCategory = ToolCategory.ALL
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        Text(if (isReordering) stringResource(R.string.ui_done) else stringResource(R.string.ui_reorder))
                    }
                }
            }
        }
        if (selectedTool == 0 && isReordering) {
            Text(stringResource(R.string.ui_reorder_mode_long_press_and_drag_tools_to),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(0.55f)
            )
        }

        if (selectedTool == 0) {
            if (!isReordering) {
                Column(verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 10.dp)) {
                    OutlinedTextField(
                        value = toolSearch,
                        onValueChange = { toolSearch = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = {
                            Text(stringResource(R.string.ui_search_tools),
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
                            )
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Default.Search, contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        trailingIcon = {
                            if (toolSearch.isNotEmpty()) {
                                IconButton(onClick = { toolSearch = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.ui_clear_search),
                                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                                        modifier = Modifier.size(16.dp))
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface
                        )
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TOOL_CATEGORIES.forEach { category ->
                            CategoryPill(
                                label = stringResource(category.labelRes),
                                selected = selectedCategory == category,
                                onClick = { selectedCategory = category },
                                accent = toolCategoryAccent(category)
                            )
                        }
                    }
                }
            }

            if (!isReordering && filteredTools.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = if (compact) 20.dp else 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        stringResource(R.string.ui_no_tools_match_s, toolSearch),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                    )
                }
            } else {
                if (toolViewMode == ToolViewMode.GRID) {
                    val cardGap = if (compact) 8.dp else 10.dp
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val gridColumns = when {
                            maxWidth < 350.dp -> 2
                            maxWidth < 600.dp -> 3
                            maxWidth < 840.dp -> 4
                            else -> 5
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp)) {
                            visibleTools.chunked(gridColumns).forEachIndexed { rowIndex, rowTools ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(IntrinsicSize.Min),
                                    horizontalArrangement = Arrangement.spacedBy(cardGap)
                                ) {
                                    rowTools.forEachIndexed { columnIndex, tool ->
                                        val index = rowIndex * gridColumns + columnIndex
                                        key(tool.id) {
                                            ReorderableToolItem(
                                                index = index,
                                                itemCount = visibleTools.size,
                                                columns = gridColumns,
                                                enabled = isReordering,
                                                horizontalGap = cardGap,
                                                verticalGap = if (compact) 8.dp else 12.dp,
                                                onMove = { from, to -> moveTool(from, to) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight()
                                            ) {
                                                ToolGridCard(
                                                    icon = tool.icon,
                                                    title = stringResource(tool.titleRes),
                                                    subtitle = stringResource(tool.subtitleRes),
                                                    accent = toolCategoryAccent(tool.category),
                                                    onClick = { selectedTool = tool.id },
                                                    enableSelect = !isReordering,
                                                    showDragHandle = isReordering,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .fillMaxHeight()
                                                )
                                            }
                                        }
                                    }
                                    if (rowTools.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                } else {
                    visibleTools.forEachIndexed { index, tool ->
                        key(tool.id) {
                            ReorderableToolItem(
                                index = index,
                                itemCount = visibleTools.size,
                                columns = 1,
                                enabled = isReordering,
                                horizontalGap = 0.dp,
                                verticalGap = if (compact) 8.dp else 12.dp,
                                onMove = { from, to -> moveTool(from, to) }
                            ) {
                                ToolCard(
                                    icon = tool.icon,
                                    title = stringResource(tool.titleRes),
                                    subtitle = stringResource(tool.subtitleRes),
                                    categoryLabel = stringResource(tool.category.labelRes),
                                    accent = toolCategoryAccent(tool.category),
                                    onClick = { selectedTool = tool.id },
                                    enableSelect = !isReordering,
                                    showDragHandle = isReordering
                                )
                            }
                        }
                    }
                }
            }
        } else {
            TextButton(
                onClick = { selectedTool = 0; toolSearch = "" },
                contentPadding = PaddingValues(horizontal = 0.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.ui_back_to_tools))
            }

            when (selectedTool) {
                1 -> SdfViewerTool(isDark = isDark)
                2 -> MolarMassCalculator()
                3 -> OxidationStateFinder()
                4 -> SmilesVisualizer(isDark = isDark)
                5 -> ReactionBalancer()
                7 -> StoichiometryCalculator(
                    mode = StoichiometryMode.LIMITING,
                    titleRes = R.string.ui_limiting_reagent
                )
                8 -> StoichiometryCalculator(
                    mode = StoichiometryMode.YIELD,
                    titleRes = R.string.ui_percent_yield
                )
                9 -> StoichiometryCalculator(
                    mode = StoichiometryMode.SCALING,
                    titleRes = R.string.ui_reaction_scaling
                )
                11 -> DilutionCalculatorTool()
                12 -> IdealGasLawTool()
                13 -> CompareCompoundsTool(
                    defaultDescSource = defaultDescSource,
                    aiProvider = aiProvider,
                    getAiKey = getAiKey,
                    getSelectedAiModel = getSelectedAiModel,
                    prefillCompounds = prefillCompareCompounds,
                    prefillVersion = prefillCompareVersion,
                    onSearchCompound = onSearchCompoundFromTool
                )
                14 -> PhPohCalculatorTool()
                15 -> PrecipitatePredictorTool()
                16 -> EmpiricalFormulaFinderTool()
                17 -> ReactionPredictorTool()
            }
        }
    }
}

@Composable
private fun ReorderableToolItem(
    index: Int,
    itemCount: Int,
    columns: Int,
    enabled: Boolean,
    horizontalGap: Dp,
    verticalGap: Dp,
    onMove: (fromIndex: Int, toIndex: Int) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    val horizontalGapPx = with(density) { horizontalGap.toPx() }
    val verticalGapPx = with(density) { verticalGap.toPx() }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    var itemSize by remember { mutableStateOf(IntSize.Zero) }
    var isDragging by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .zIndex(if (isDragging) 1f else 0f)
            .graphicsLayer {
                translationX = dragOffset.x
                translationY = dragOffset.y
            }
            .onSizeChanged { itemSize = it }
            .pointerInput(enabled, index, itemCount, columns, itemSize) {
                if (!enabled) return@pointerInput
                detectDragGesturesAfterLongPress(
                    onDragStart = {
                        isDragging = true
                        dragOffset = Offset.Zero
                    },
                    onDragCancel = {
                        isDragging = false
                        dragOffset = Offset.Zero
                    },
                    onDragEnd = {
                        val targetIndex = toolReorderTargetIndex(
                            index = index,
                            itemCount = itemCount,
                            columns = columns,
                            dragOffset = dragOffset,
                            itemSize = itemSize,
                            horizontalGapPx = horizontalGapPx,
                            verticalGapPx = verticalGapPx
                        )
                        isDragging = false
                        dragOffset = Offset.Zero
                        onMove(index, targetIndex)
                    },
                    onDrag = { _, dragAmount ->
                        dragOffset = boundedToolDragOffset(
                            index = index,
                            itemCount = itemCount,
                            columns = columns,
                            nextOffset = dragOffset + dragAmount,
                            itemSize = itemSize,
                            horizontalGapPx = horizontalGapPx,
                            verticalGapPx = verticalGapPx
                        )
                    }
                )
            }
    ) {
        content()
    }
}

private fun toolReorderTargetIndex(
    index: Int,
    itemCount: Int,
    columns: Int,
    dragOffset: Offset,
    itemSize: IntSize,
    horizontalGapPx: Float,
    verticalGapPx: Float
): Int {
    if (itemCount <= 1 || itemSize.width <= 0 || itemSize.height <= 0) return index
    val safeColumns = columns.coerceAtLeast(1)
    val rowDelta = (dragOffset.y / (itemSize.height + verticalGapPx).coerceAtLeast(1f)).roundToInt()
    val columnDelta = if (safeColumns == 1) {
        0
    } else {
        (dragOffset.x / (itemSize.width + horizontalGapPx).coerceAtLeast(1f)).roundToInt()
    }
    return (index + rowDelta * safeColumns + columnDelta).coerceIn(0, itemCount - 1)
}

private fun boundedToolDragOffset(
    index: Int,
    itemCount: Int,
    columns: Int,
    nextOffset: Offset,
    itemSize: IntSize,
    horizontalGapPx: Float,
    verticalGapPx: Float
): Offset {
    if (itemCount <= 1 || itemSize.width <= 0 || itemSize.height <= 0) return Offset.Zero
    val safeColumns = columns.coerceAtLeast(1)
    val rowStep = (itemSize.height + verticalGapPx).coerceAtLeast(1f)
    val columnStep = (itemSize.width + horizontalGapPx).coerceAtLeast(1f)
    val currentRow = index / safeColumns
    val currentColumn = index % safeColumns
    val lastRow = (itemCount - 1) / safeColumns
    val minY = -currentRow * rowStep
    val maxY = (lastRow - currentRow) * rowStep
    val minX = if (safeColumns == 1) 0f else -currentColumn * columnStep
    val maxX = if (safeColumns == 1) 0f else (safeColumns - 1 - currentColumn) * columnStep
    return Offset(
        x = nextOffset.x.coerceIn(minX, maxX),
        y = nextOffset.y.coerceIn(minY, maxY)
    )
}

@Composable
private fun ToolViewToggle(
    viewMode: ToolViewMode,
    onViewModeChange: (ToolViewMode) -> Unit
) {
    val compact = LocalCompactMode.current
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(0.65f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(0.18f))
    ) {
        Row(modifier = Modifier.padding(3.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf(
                ToolViewMode.LIST to Icons.AutoMirrored.Filled.ViewList,
                ToolViewMode.GRID to Icons.Default.GridView
            ).forEach { (mode, icon) ->
                val selected = viewMode == mode
                Surface(
                    onClick = { onViewModeChange(mode) },
                    shape = CircleShape,
                    color = if (selected) MaterialTheme.colorScheme.primary.copy(0.16f) else Color.Transparent,
                    modifier = Modifier.size(if (compact) 30.dp else 32.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            icon,
                            contentDescription = if (mode == ToolViewMode.LIST) stringResource(R.string.ui_list_view) else stringResource(R.string.ui_grid_view),
                            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(0.55f),
                            modifier = Modifier.size(if (compact) 16.dp else 18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolGridCard(
    icon: ChemIconSpec,
    title: String,
    subtitle: String,
    accent: Color?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enableSelect: Boolean = true,
    showDragHandle: Boolean = false
) {
    val compact = LocalCompactMode.current
    val accentColor = accent ?: MaterialTheme.colorScheme.primary
    ChemCardSurface(
        onClick = { if (enableSelect) onClick() },
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = if (compact) 132.dp else 148.dp),
        accent = accent,
        showAccentEdge = accent != null
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .padding(if (compact) 13.dp else 15.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = if (showDragHandle) 18.dp else 0.dp),
                verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp),
                horizontalAlignment = Alignment.Start
            ) {
                ChemIconBadge(
                    icon = icon,
                    accent = accentColor,
                    badgeSize = if (compact) 42.dp else 48.dp,
                    iconSize = if (compact) 22.dp else 25.dp
                )
                Column(verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 5.dp)) {
                    Text(
                        title,
                        style = if (compact) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = if (compact) 3 else 3,
                        letterSpacing = 0.sp
                    )
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(0.52f),
                        maxLines = if (compact) 3 else 3,
                        overflow = TextOverflow.Ellipsis,
                        letterSpacing = 0.sp
                    )
                }
            }
            if (showDragHandle) {
                Icon(
                    Icons.Default.SwapHoriz,
                    contentDescription = stringResource(R.string.ui_drag_to_reorder),
                    tint = MaterialTheme.colorScheme.onSurface.copy(0.42f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(if (compact) 18.dp else 20.dp)
                )
            }
        }
    }
}

/** Accent color for a tool category; null for ALL (falls back to theme primary). */
@Composable
internal fun toolCategoryAccent(category: ToolCategory): Color? = when (category) {
    ToolCategory.ALL -> null
    ToolCategory.VISUALIZE -> chemAdaptiveAccent(Color(0xFF61AFEF))
    ToolCategory.CALCULATORS -> chemAdaptiveAccent(Color(0xFF56B6C2))
    ToolCategory.REACTIONS -> chemAdaptiveAccent(Color(0xFFE5C07B))
    ToolCategory.STOICHIOMETRY -> chemAdaptiveAccent(Color(0xFF98C379))
}

@Composable
private fun ToolCard(
    icon: ChemIconSpec,
    title: String,
    subtitle: String,
    categoryLabel: String,
    accent: Color?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enableSelect: Boolean = true,
    showReorderControls: Boolean = false,
    showDragHandle: Boolean = false,
    canMoveUp: Boolean = false,
    canMoveDown: Boolean = false,
    onMoveUp: () -> Unit = {},
    onMoveDown: () -> Unit = {}
) {
    val compact = LocalCompactMode.current
    val accentColor = accent ?: MaterialTheme.colorScheme.primary
    ChemCardSurface(
        onClick = { if (enableSelect) onClick() },
        modifier = modifier.fillMaxWidth(),
        accent = accent,
        showAccentEdge = accent != null
    ) {
        Row(
            modifier = Modifier.padding(if (compact) 12.dp else 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 14.dp)
        ) {
            ChemIconBadge(
                icon = icon,
                accent = accentColor,
                badgeSize = if (compact) 44.dp else 52.dp,
                iconSize = if (compact) 22.dp else 26.dp
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 3.dp)
            ) {
                Text(
                    title,
                    style = if (compact) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold
                )
                ToolCategoryIndicatorPill(categoryLabel, accent)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface.copy(0.5f))
            }

            if (showDragHandle) {
                Icon(
                    Icons.Default.SwapHoriz,
                    contentDescription = stringResource(R.string.ui_drag_to_reorder),
                    tint = MaterialTheme.colorScheme.onSurface.copy(0.42f),
                    modifier = Modifier.size(if (compact) 18.dp else 22.dp)
                )
            } else if (showReorderControls) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    IconButton(
                        onClick = onMoveUp,
                        enabled = canMoveUp,
                        modifier = Modifier.size(if (compact) 24.dp else 28.dp)
                    ) {
                        Icon(
                            Icons.Default.KeyboardArrowUp,
                            contentDescription = stringResource(R.string.ui_move_up),
                            tint = MaterialTheme.colorScheme.onSurface.copy(if (canMoveUp) 0.6f else 0.25f),
                            modifier = Modifier.size(if (compact) 18.dp else 24.dp)
                        )
                    }
                    IconButton(
                        onClick = onMoveDown,
                        enabled = canMoveDown,
                        modifier = Modifier.size(if (compact) 24.dp else 28.dp)
                    ) {
                        Icon(
                            Icons.Default.KeyboardArrowDown,
                            contentDescription = stringResource(R.string.ui_move_down),
                            tint = MaterialTheme.colorScheme.onSurface.copy(if (canMoveDown) 0.6f else 0.25f),
                            modifier = Modifier.size(if (compact) 18.dp else 24.dp)
                        )
                    }
                }
            } else {
                Icon(
                    Icons.Default.ChevronRight,
                    null,
                    tint = MaterialTheme.colorScheme.onSurface.copy(0.3f),
                    modifier = Modifier.size(if (compact) 18.dp else 24.dp)
                )
            }
        }
    }
}

@Composable
private fun CategoryPill(label: String, selected: Boolean, onClick: () -> Unit, accent: Color? = null) {
    val compact = LocalCompactMode.current
    val pillColor = if (selected) (accent ?: MaterialTheme.colorScheme.primary) else MaterialTheme.colorScheme.onSurface.copy(0.55f)
    val background = if (selected) pillColor.copy(0.12f) else MaterialTheme.colorScheme.surfaceVariant
    val border = if (selected) pillColor.copy(0.35f) else MaterialTheme.colorScheme.outline.copy(0.2f)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = background,
        border = BorderStroke(1.dp, border)
    ) {
        Text(
            label,
            modifier = Modifier.padding(horizontal = if (compact) 10.dp else 12.dp, vertical = if (compact) 5.dp else 6.dp),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = pillColor
        )
    }
}

@Composable
private fun ToolCategoryIndicatorPill(label: String, accent: Color? = null) {
    val compact = LocalCompactMode.current
    val pillColor = accent ?: MaterialTheme.colorScheme.primary
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = pillColor.copy(0.12f),
        border = BorderStroke(1.dp, pillColor.copy(0.25f))
    ) {
        Text(
            label,
            modifier = Modifier.padding(horizontal = if (compact) 7.dp else 8.dp, vertical = if (compact) 2.dp else 3.dp),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = pillColor
        )
    }
}

// TOOL 1 : CUSTOM 3D MOLECULE VIEWER
@Composable
fun SdfViewerTool(isDark: Boolean) {
    val context = LocalContext.current
    var sdfContent by remember { mutableStateOf<String?>(null) }
    var fileName by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val stream = context.contentResolver.openInputStream(uri)
            val content = stream?.bufferedReader()?.readText()
            stream?.close()
            if (content != null) {
                sdfContent = content
                fileName = uri.lastPathSegment?.substringAfterLast('/') ?: "file.sdf"
                error = null
            } else {
                error = context.getString(R.string.ui_could_not_read_file)
            }
        } catch (e: Exception) {
            error = context.getString(R.string.ui_error_reading_file_s, e.message)
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        var showInfo by remember { mutableStateOf(false) }
        if (showInfo) {
            InfoDialog(
                titleRes = R.string.ui_custom_3d_molecule_viewer,
                entries = listOf(
                    R.string.ui_sdf_info_what_is_sdf_term to R.string.ui_sdf_info_what_is_sdf_body,
                    R.string.ui_sdf_info_what_is_mol_term to R.string.ui_sdf_info_what_is_mol_body,
                    R.string.ui_sdf_info_how_to_get_term to R.string.ui_sdf_info_how_to_get_body,
                    R.string.ui_sdf_info_controls_term to R.string.ui_sdf_info_controls_body,
                    R.string.ui_sdf_info_cpk_term to R.string.ui_sdf_info_cpk_body
                ),
                onDismiss = { showInfo = false }
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.ui_custom_3d_molecule_viewer), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            IconButton(onClick = { showInfo = true }, modifier = Modifier.size(24.dp)) {
                Icon(Icons.Default.Info, contentDescription = stringResource(R.string.ui_info), tint = MaterialTheme.colorScheme.onSurface.copy(0.35f), modifier = Modifier.size(16.dp))
            }
        }
        if (sdfContent == null) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = chemCardShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = chemCardColor(MaterialTheme.colorScheme.surfaceVariant.copy(0.5f)))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(40.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .background(MaterialTheme.colorScheme.primary.copy(0.1f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Default.FolderOpen, null, tint = MaterialTheme.colorScheme.primary.copy(0.6f), modifier = Modifier.size(40.dp)) }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(stringResource(R.string.ui_no_file_loaded), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                        Text(stringResource(R.string.ui_load_any_sdf_or_mol_file_from_your),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(0.5f),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                    Button(
                        onClick = { filePicker.launch("*/*") },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.FolderOpen, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.ui_choose_file))
                    }
                }
            }
        } else {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = chemCardShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = chemCardColor(MaterialTheme.colorScheme.surface))
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.InsertDriveFile, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Text(fileName ?: stringResource(R.string.ui_default_sdf_file_name), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    TextButton(onClick = { filePicker.launch("*/*") }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Text(stringResource(R.string.ui_change), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = chemCardShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = chemCardColor(MaterialTheme.colorScheme.surface))
            ) {
                Box(modifier = Modifier.fillMaxWidth().height(360.dp)) {
                    Viewer3D(cid = -1L, sdfData = sdfContent!!, isDark = isDark)
                }
            }
        }

        if (error != null) {
            Card(
                shape = chemCardShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = chemCardColor(MaterialTheme.colorScheme.errorContainer.copy(0.5f)))
            ) {
                Text(error!!, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

// TOOL 2 : MOLAR MASS CALCULATOR
private data class CalcResult(
    val molarMass: Double,
    val breakdown: List<Triple<String, Int, Double>>,
    @StringRes val errorRes: Int? = null,
    val errorArgs: List<Any> = emptyList()
)

private fun parseFormulaForCalc(formula: String): Map<String, Int> =
    parseFormulaElementCounts(formula)

/** "+3", "-2", "0" — charge totals read better with an explicit sign. */
private fun signedCharge(value: Int): String = when {
    value > 0 -> "+$value"
    else -> "$value"
}

private fun calculateMolarMass(formula: String): CalcResult {
    val result = calculateDomainMolarMass(formula)
    return CalcResult(
        molarMass = result.molarMass,
        breakdown = result.breakdown.map { Triple(it.element, it.count, it.contribution) },
        errorRes = result.errorRes,
        errorArgs = result.errorArgs
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MolarMassCalculator() {
    var input by remember { mutableStateOf(TextFieldValue("")) }
    val result = remember(input.text) {
        if (input.text.isBlank()) null else calculateMolarMass(input.text)
    }
    val focusManager = LocalFocusManager.current

    val examples = listOf("H₂O", "C₆H₁₂O₆", "NaCl", "H₂SO₄", "Ca(OH)₂", "C₂H₅OH", "Fe₂O₃")

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        var showInfo by remember { mutableStateOf(false) }
        if (showInfo) {
            InfoDialog(
                titleRes = R.string.ui_molar_mass_calculator,
                entries = listOf(
                    R.string.ui_molar_info_what_is_term to R.string.ui_molar_info_what_is_body,
                    R.string.ui_molar_info_how_to_enter_term to R.string.ui_molar_info_how_to_enter_body,
                    R.string.ui_molar_info_case_sensitivity_term to R.string.ui_molar_info_case_sensitivity_body,
                    R.string.ui_molar_info_atomic_weights_term to R.string.ui_molar_info_atomic_weights_body,
                    R.string.ui_molar_info_elemental_breakdown_term to R.string.ui_molar_info_elemental_breakdown_body
                ),
                onDismiss = { showInfo = false }
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.ui_molar_mass_calculator), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            IconButton(onClick = { showInfo = true }, modifier = Modifier.size(24.dp)) {
                Icon(Icons.Default.Info, contentDescription = stringResource(R.string.ui_info), tint = MaterialTheme.colorScheme.onSurface.copy(0.35f), modifier = Modifier.size(16.dp))
            }
        }

        OutlinedTextField(
            value = input,
            onValueChange = { input = it },
            label = { Text(stringResource(R.string.ui_molecular_formula_2)) },
            placeholder = { Text(stringResource(R.string.ui_e_g_h2o_ca_oh_2_cuso4_5h2o), color = MaterialTheme.colorScheme.onSurface.copy(0.4f)) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            singleLine = true,
            visualTransformation = FormulaSubscriptTransformation,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
            trailingIcon = {
                if (input.text.isNotBlank()) {
                    IconButton(onClick = { input = TextFieldValue("") }) {
                        Icon(Icons.Default.Clear, null, modifier = Modifier.size(18.dp))
                    }
                }
            }
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(stringResource(R.string.ui_insert), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface.copy(0.45f))
            listOf("(" to "(", ")" to ")", "·" to "·").forEach { (label, insert) ->
                Surface(
                    onClick = { input = insertIntoField(input, insert) },
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(0.3f))
                ) {
                    Text(
                        label,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        result?.let { calc ->
            if (calc.errorRes != null) {
                Card(
                    shape = chemCardShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = chemCardColor(MaterialTheme.colorScheme.errorContainer.copy(
                            0.4f
                        ))
                    )
                ) {
                    Text(
                        stringResource(calc.errorRes, *calc.errorArgs.toTypedArray()),
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            } else {
                Card(
                    shape = chemCardShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = chemCardColor(MaterialTheme.colorScheme.surface))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(stringResource(R.string.ui_molar_mass), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp, color = MaterialTheme.colorScheme.onSurface.copy(0.45f))
                                Text(toSubscriptFormula(input.text), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface.copy(0.6f))
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primary.copy(0.1f),
                                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(0.4f))
                            ) {
                                Text(
                                    "${"%.4f".format(calc.molarMass)} g/mol",
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(0.12f))

                        Text(stringResource(R.string.ui_elemental_breakdown),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(0.45f)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(stringResource(R.string.ui_element), modifier = Modifier.weight(1.2f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface.copy(0.4f))
                            Text(stringResource(R.string.ui_count), modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface.copy(0.4f))
                            Text(stringResource(R.string.ui_g_mol), modifier = Modifier.weight(1.3f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface.copy(0.4f))
                            Text("%", modifier = Modifier.weight(0.7f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface.copy(0.4f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                        }

                        calc.breakdown.forEach { (el, cnt, contrib) ->
                            val pct = (contrib / calc.molarMass * 100).toFloat()
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(modifier = Modifier.weight(1.2f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Box(modifier = Modifier.size(26.dp).background(MaterialTheme.colorScheme.primary.copy(0.1f), RoundedCornerShape(6.dp)), contentAlignment = Alignment.Center) {
                                            Text(el, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, fontSize = 11.sp)
                                        }
                                    }
                                    Text("×$cnt", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurface.copy(0.7f))
                                    Text(stringResource(R.string.ui_3f).format(contrib), modifier = Modifier.weight(1.3f), style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                                    Text(stringResource(R.string.ui_1f).format(pct), modifier = Modifier.weight(0.7f), style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.primary, textAlign = androidx.compose.ui.text.style.TextAlign.End)
                                }
                                Box(modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(MaterialTheme.colorScheme.outline.copy(0.1f))) {
                                    Box(modifier = Modifier.fillMaxHeight().fillMaxWidth(pct / 100f).clip(RoundedCornerShape(2.dp)).background(MaterialTheme.colorScheme.primary.copy(0.65f)))
                                }
                            }
                        }
                    }
                }
            }
        }

        Text(stringResource(R.string.ui_examples_2),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(0.4f)
        )
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("H2O", "NaCl", "Ca(OH)2", "C6H12O6", "H2SO4", "CuSO4·5H2O", "MgSO4·7H2O", "Fe2O3").forEach { ex ->
                val isActive = input.text == ex
                FilterChip(
                    selected = isActive,
                    onClick = { input = fieldValueAtEnd(ex); focusManager.clearFocus() },
                    colors = chemFilterChipColors(),
                    label = { Text(toSubscriptFormula(ex), style = MaterialTheme.typography.labelMedium, fontFamily = FontFamily.Monospace) }
                )
            }
        }

    }
}

// TOOL 3 : OXIDATION STATE FINDER
private data class OsResult(
    val states: List<Pair<String, String>> = emptyList(),
    @StringRes val noteRes: Int? = null,
    val noteArgs: List<Any> = emptyList(),
    @StringRes val errorRes: Int? = null,
    val errorArgs: List<Any> = emptyList()
)

private fun findOxidationStates(formula: String, chargeIn: Int): OsResult {
    val result = calculateOxidationStates(formula, chargeIn)
    return OsResult(
        states = result.states,
        noteRes = result.noteRes,
        noteArgs = result.noteArgs,
        errorRes = result.errorRes,
        errorArgs = result.errorArgs
    )
}

@Composable
fun OxidationStateFinder() {
    var formula by remember { mutableStateOf("") }
    var chargeInput by remember { mutableStateOf("0") }
    var result by remember { mutableStateOf<OsResult?>(null) }
    val focusManager = LocalFocusManager.current

    val examples = listOf("KMnO4", "H2SO4", "Fe2O3", "Cr2O7" to -2, "NaCl" to 0, "HNO3" to 0)

    var showInfo by remember { mutableStateOf(false) }
    if (showInfo) {
        InfoDialog(
            titleRes = R.string.ui_oxidation_state_finder,
            entries = listOf(
                R.string.ui_os_info_what_is_term to R.string.ui_os_info_what_is_body,
                R.string.ui_os_info_rules_term to R.string.ui_os_info_rules_body,
                R.string.ui_os_info_halogen_priority_term to R.string.ui_os_info_halogen_priority_body,
                R.string.ui_os_info_special_cases_term to R.string.ui_os_info_special_cases_body,
                R.string.ui_os_info_overall_charge_term to R.string.ui_os_info_overall_charge_body,
                R.string.ui_os_info_organic_term to R.string.ui_os_info_organic_body,
                R.string.ui_limitations to R.string.ui_os_info_limitations_body,
                R.string.ui_os_info_example_term to R.string.ui_os_info_example_body
            ),
            onDismiss = { showInfo = false }
        )
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(stringResource(R.string.ui_oxidation_state_finder), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            IconButton(onClick = { showInfo = true }, modifier = Modifier.size(24.dp)) {
                Icon(Icons.Default.Info, null, tint = MaterialTheme.colorScheme.onSurface.copy(0.35f), modifier = Modifier.size(16.dp))
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = formula,
                onValueChange = { formula = it; result = null },
                label = { Text(stringResource(R.string.ui_formula)) },
                placeholder = { Text(stringResource(R.string.ui_e_g_kmno4), color = MaterialTheme.colorScheme.onSurface.copy(0.4f)) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
                singleLine = true,
                visualTransformation = FormulaSubscriptTransformation,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next)
            )
            OutlinedTextField(
                value = chargeInput,
                onValueChange = { chargeInput = it; result = null },
                label = { Text(stringResource(R.string.ui_charge)) },
                placeholder = { Text("0", color = MaterialTheme.colorScheme.onSurface.copy(0.4f)) },
                modifier = Modifier.width(90.dp),
                shape = RoundedCornerShape(14.dp),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = {
                    focusManager.clearFocus()
                    result = findOxidationStates(formula, chargeInput.toIntOrNull() ?: 0)
                })
            )
        }

        Button(
            onClick = {
                focusManager.clearFocus()
                result = findOxidationStates(formula, chargeInput.toIntOrNull() ?: 0)
            },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            enabled = formula.isNotBlank()
        ) {
            Text(stringResource(R.string.ui_find_oxidation_states))
        }

        result?.let { res ->
            if (res.errorRes != null) {
                Card(shape = chemCardShape(12.dp), colors = CardDefaults.cardColors(containerColor = chemCardColor(MaterialTheme.colorScheme.errorContainer.copy(0.4f)))) {
                    Text(stringResource(res.errorRes, *res.errorArgs.toTypedArray()), modifier = Modifier.padding(14.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            } else {
                Card(
                    shape = chemCardShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = chemCardColor(MaterialTheme.colorScheme.surface))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.ui_oxidation_states), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp, color = MaterialTheme.colorScheme.onSurface.copy(0.45f))
                            Text(
                                toSubscriptFormula(formula) + if ((chargeInput.toIntOrNull() ?: 0) != 0) " (${if ((chargeInput.toIntOrNull() ?: 0) > 0) "+${chargeInput}" else chargeInput})" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(0.5f)
                            )
                        }

                        res.states.forEach { (el, os) ->
                            val osColor = when {
                                os == "?" -> MaterialTheme.colorScheme.onSurface.copy(0.4f)
                                os.startsWith("+") && os != "+0" -> Color(0xFF3B82F6)
                                os.startsWith("-") -> Color(0xFFEF4444)
                                else -> MaterialTheme.colorScheme.onSurface.copy(0.6f)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier.size(36.dp).background(osColor.copy(0.1f), RoundedCornerShape(8.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(el, fontWeight = FontWeight.Bold, color = osColor, style = MaterialTheme.typography.bodyMedium)
                                }
                                Text(el, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                Surface(shape = RoundedCornerShape(8.dp), color = osColor.copy(0.1f), border = BorderStroke(1.dp, osColor.copy(0.4f))) {
                                    Text(
                                        os,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace,
                                        color = osColor
                                    )
                                }
                            }
                        }

                        if (res.noteRes != null) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(0.15f))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                                Icon(Icons.Default.Info, null, tint = MaterialTheme.colorScheme.primary.copy(0.6f), modifier = Modifier.size(14.dp))
                                Text(stringResource(res.noteRes, *res.noteArgs.toTypedArray()), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface.copy(0.6f), lineHeight = 17.sp)
                            }
                        }
                    }
                }
            }
        }

        Text(stringResource(R.string.ui_examples), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp, color = MaterialTheme.colorScheme.onSurface.copy(0.4f))
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("KMnO4" to 0, "H2SO4" to 0, "HOCl" to 0, "Fe2O3" to 0, "Cr2O7" to -2, "NH4" to 1, "HNO3" to 0).forEach { (f, c) ->
                FilterChip(
                    selected = formula == f && (chargeInput.toIntOrNull() ?: 0) == c,
                    onClick = { formula = f; chargeInput = c.toString(); focusManager.clearFocus(); result = findOxidationStates(f, c) },
                    colors = chemFilterChipColors(),
                    label = { Text(toSubscriptFormula(f) + if (c != 0) " (${if (c > 0) "+$c" else "$c"})" else "", style = MaterialTheme.typography.labelMedium) }
                )
            }
        }

    }
}
// TOOL 4 : SMILES VISUALIZER
@Composable
fun SmilesVisualizer(isDark: Boolean) {
    var input by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var cidResult by remember { mutableStateOf<Long?>(null) }
    var compoundName by remember { mutableStateOf<String?>(null) }
    var sdfData by remember { mutableStateOf<String?>(null) }
    var sdfSource by remember { mutableStateOf<SdfSource?>(null) }
    var sdfMessage by remember { mutableStateOf<String?>(null) }
    var activeTab by remember { mutableStateOf(0) } // 0=2D, 1=3D
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current

    val examples = listOf(
        "Aspirin"   to "CC(=O)Oc1ccccc1C(=O)O",
        "Caffeine"  to "CN1C=NC2=C1C(=O)N(C(=O)N2C)C",
        "Glucose"   to "C([C@@H]1[C@H]([C@@H]([C@H](C(O1)O)O)O)O)O",
        "Ethanol"   to "CCO",
        "Benzene"   to "c1ccccc1"
    )

    var showInfo by remember { mutableStateOf(false) }
    if (showInfo) {
        InfoDialog(
            titleRes = R.string.ui_smiles_visualizer,
            entries = listOf(
                R.string.ui_smiles_info_what_is_term to R.string.ui_smiles_info_what_is_body,
                R.string.ui_smiles_info_how_to_use_term to R.string.ui_smiles_info_how_to_use_body,
                R.string.ui_smiles_info_where_to_get_term to R.string.ui_smiles_info_where_to_get_body,
                R.string.ui_smiles_info_aromatic_term to R.string.ui_smiles_info_aromatic_body,
                R.string.ui_smiles_info_chirality_term to R.string.ui_smiles_info_chirality_body,
                R.string.ui_limitations to R.string.ui_smiles_info_limitations_body
            ),
            onDismiss = { showInfo = false }
        )
    }

    fun visualize() {
        val smiles = input.trim()
        if (smiles.isBlank()) return
        focusManager.clearFocus()
        scope.launch {
            isLoading = true
            error = null
            cidResult = null
            compoundName = null
            sdfData = null
            sdfSource = null
            sdfMessage = null
            try {
                val body = okhttp3.FormBody.Builder().add("smiles", smiles).build()
                val request = okhttp3.Request.Builder()
                    .url("https://pubchem.ncbi.nlm.nih.gov/rest/pug/compound/smiles/cids/JSON")
                    .post(body)
                    .build()
                val response = withContext(Dispatchers.IO) {
                    ApiClient.rawHttp.newCall(request).execute()
                }
                val bodyStr = response.body.string()
                if (!response.isSuccessful || bodyStr.isBlank()) {
                    error = context.getString(R.string.ui_compound_not_found_on_pubchem)
                    return@launch
                }
                val json = com.google.gson.Gson().fromJson(bodyStr, com.google.gson.JsonObject::class.java)
                val cidElement = json
                    ?.getAsJsonObject("IdentifierList")
                    ?.getAsJsonArray("CID")
                    ?.firstOrNull()
                if (cidElement == null) {
                    error = context.getString(R.string.ui_no_compound_found_for_smiles)
                    return@launch
                }
                val cid = cidElement.asJsonPrimitive.asLong
                cidResult = cid
                val props = withContext(Dispatchers.IO) {
                    runCatching { ApiClient.pubChem.getProperties(cid).propertyTable?.properties?.firstOrNull() }.getOrNull()
                }
                val syns = withContext(Dispatchers.IO) {
                    runCatching { ApiClient.pubChem.getSynonyms(cid) }.getOrNull()
                }
                compoundName = props?.title
                    ?: syns?.informationList?.information?.firstOrNull()?.synonym?.firstOrNull()
                val sdf = withContext(Dispatchers.IO) {
                    runCatching { ApiClient.pubChem.getSdf(cid).string() }.getOrNull()
                }
                if (sdf != null && isUsableSdf(sdf)) {
                    sdfData = sdf
                    sdfSource = SdfSource.PUBCHEM
                } else {
                    sdfMessage = context.getString(R.string.ui_pubchem_3d_unavailable_fallback)
                    val fallback = withContext(Dispatchers.IO) {
                        fetchGeneratedSdfFromIdentifiers(
                            buildSdfIdentifierCandidates(
                                smiles = props?.smiles ?: smiles,
                                connectivitySmiles = props?.connectivitySmiles,
                                inchi = props?.inchi,
                                inchiKey = props?.inchiKey
                            ),
                            expectedFormula = props?.molecularFormula
                        )
                    }
                    sdfData = fallback?.sdf
                    sdfSource = fallback?.source
                    sdfMessage = fallback?.let { context.getString(it.messageRes!!, *it.messageArgs.toTypedArray()) } ?: context.getString(R.string.ui_formula_matched_3d_fallback_unavailable)
                }
            } catch (e: Exception) {
                error = context.getString(R.string.ui_error_s, e.message)
            } finally {
                isLoading = false
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(stringResource(R.string.ui_smiles_visualizer), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            IconButton(onClick = { showInfo = true }, modifier = Modifier.size(24.dp)) {
                Icon(Icons.Default.Info, null, tint = MaterialTheme.colorScheme.onSurface.copy(0.35f), modifier = Modifier.size(16.dp))
            }
        }

        OutlinedTextField(
            value = input,
            onValueChange = { input = it; cidResult = null; error = null },
            label = { Text(stringResource(R.string.ui_smiles_string)) },
            placeholder = { Text(stringResource(R.string.ui_e_g_cco), color = MaterialTheme.colorScheme.onSurface.copy(0.4f)) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { visualize() }),
            trailingIcon = {
                if (input.isNotBlank()) {
                    IconButton(onClick = { input = ""; cidResult = null; error = null }) {
                        Icon(Icons.Default.Close, null, modifier = Modifier.size(18.dp))
                    }
                }
            }
        )

        Text(stringResource(R.string.ui_examples), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp, color = MaterialTheme.colorScheme.onSurface.copy(0.4f))
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            examples.forEach { (name, smiles) ->
                FilterChip(
                    selected = input == smiles,
                    onClick = { input = smiles; cidResult = null; error = null },
                    colors = chemFilterChipColors(),
                    label = { Text(name, style = MaterialTheme.typography.labelMedium) }
                )
            }
        }

        Button(
            onClick = { visualize() },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            enabled = input.isNotBlank() && !isLoading
        ) {
            if (isLoading) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                Spacer(Modifier.width(8.dp))
            }
            Text(if (isLoading) stringResource(R.string.ui_looking_up) else stringResource(R.string.ui_visualize))
        }

        if (error != null) {
            Card(shape = chemCardShape(12.dp), colors = CardDefaults.cardColors(containerColor = chemCardColor(MaterialTheme.colorScheme.errorContainer.copy(0.4f)))) {
                Text(error!!, modifier = Modifier.padding(14.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }

        if (cidResult != null) {
            Card(
                shape = chemCardShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = chemCardColor(MaterialTheme.colorScheme.surface))
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier.size(40.dp).background(MaterialTheme.colorScheme.primary.copy(0.1f), RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Science, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(compoundName?.replaceFirstChar { it.uppercase() } ?: stringResource(R.string.ui_cid_label, cidResult ?: -1L), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(stringResource(R.string.ui_pubchem_cid_s, cidResult ?: -1L), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface.copy(0.5f), fontFamily = FontFamily.Monospace)
                    }
                }
            }

            Card(
                shape = chemCardShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = chemCardColor(MaterialTheme.colorScheme.surface))
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.outline.copy(0.12f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(modifier = Modifier.padding(4.dp)) {
                                listOf(stringResource(R.string.ui_2d_structure), stringResource(R.string.ui_3d_model)).forEachIndexed { idx, label ->
                                    Surface(
                                        onClick = { activeTab = idx },
                                        shape = RoundedCornerShape(50),
                                        color = if (activeTab == idx) MaterialTheme.colorScheme.primary else Color.Transparent,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            label,
                                            modifier = Modifier.padding(vertical = 8.dp),
                                            color = if (activeTab == idx) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface.copy(0.55f),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier.fillMaxWidth().height(300.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        when (activeTab) {
                            0 -> AsyncImage(
                                model = "https://pubchem.ncbi.nlm.nih.gov/rest/pug/compound/cid/$cidResult/PNG?image_size=large",
                                contentDescription = stringResource(R.string.ui_2d_structure),
                                modifier = Modifier.fillMaxSize().padding(12.dp),
                                contentScale = ContentScale.Fit
                            )
                            1 -> if (sdfData != null) {
                                Viewer3D(cid = cidResult ?: -1L, sdfData = sdfData!!, isDark = isDark)
                                if (sdfSource == SdfSource.GENERATED) {
                                    Surface(
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(10.dp),
                                        shape = RoundedCornerShape(999.dp),
                                        color = MaterialTheme.colorScheme.surface.copy(0.92f),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(0.28f))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.AutoFixHigh,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(stringResource(R.string.ui_generated_estimate),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            } else {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Default.VisibilityOff, null, tint = MaterialTheme.colorScheme.onSurface.copy(0.3f), modifier = Modifier.size(28.dp))
                                    Text(stringResource(R.string.ui_3d_model_not_available), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface.copy(0.4f))
                                    sdfMessage?.let { message ->
                                        Text(
                                            message,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurface.copy(0.36f),
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.widthIn(max = 260.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

    }
}

// TOOL 5 : REACTION BALANCER
private data class BalancerResult(
    val reactants: List<Pair<String, Int>> = emptyList(),
    val products:  List<Pair<String, Int>> = emptyList(),
    @StringRes val errorRes: Int? = null,
    val errorArgs: List<Any> = emptyList()
)

private fun balanceReaction(equation: String): BalancerResult {
    val result: BalancedReactionResult = balanceChemicalReaction(equation)
    if (result.error != null) return BalancerResult(errorRes = result.error.messageRes, errorArgs = result.error.messageArgs)
    return BalancerResult(
        reactants = result.reactants.map { it.formula to it.coefficient },
        products = result.products.map { it.formula to it.coefficient }
    )
}

private fun reactionToDisplay(raw: String): String =
    toChemicalExpressionDisplay(raw)

private fun fieldValueAtEnd(text: String): TextFieldValue =
    TextFieldValue(text = text, selection = TextRange(text.length))

private fun insertIntoField(current: TextFieldValue, insert: String): TextFieldValue {
    val start = current.selection.start.coerceIn(0, current.text.length)
    val end = current.selection.end.coerceIn(0, current.text.length)
    val from = minOf(start, end)
    val to = maxOf(start, end)
    val newText = current.text.replaceRange(from, to, insert)
    val cursor = from + insert.length
    return TextFieldValue(text = newText, selection = TextRange(cursor))
}

private fun normalizeEquationField(value: TextFieldValue): TextFieldValue {
    val raw = value.text
    val normalized = raw.replace("->", "⟶").replace("→", "⟶")
    if (raw == normalized) return value

    val start = raw
        .substring(0, value.selection.start.coerceIn(0, raw.length))
        .replace("->", "⟶")
        .replace("→", "⟶")
        .length
    val end = raw
        .substring(0, value.selection.end.coerceIn(0, raw.length))
        .replace("->", "⟶")
        .replace("→", "⟶")
        .length
    return value.copy(text = normalized, selection = TextRange(start, end))
}

private fun swapEquationSides(input: String): String {
    val normalized = input.replace("⟶", "->").replace("→", "->")
    val parts = normalized.split("->")
    if (parts.size < 2) return input
    val left = parts.first().trim()
    val right = parts.drop(1).joinToString("->").trim()
    if (left.isBlank() || right.isBlank()) return input
    return "$right ⟶ $left"
}

@Composable
fun ReactionBalancer() {
    var input by remember { mutableStateOf(TextFieldValue("")) }
    var result by remember { mutableStateOf<BalancerResult?>(null) }
    val focusManager = LocalFocusManager.current

    val examples = listOf(
        "H2 + O2 ⟶ H2O",
        "Fe + O2 ⟶ Fe2O3",
        "C3H8 + O2 ⟶ CO2 + H2O",
        "Al + HCl ⟶ AlCl3 + H2",
        "KMnO4 + HCl ⟶ KCl + MnCl2 + H2O + Cl2",
        "Fe3+ + 3OH- ⟶ Fe(OH)3"
    )

    var showInfo by remember { mutableStateOf(false) }
    if (showInfo) {
        InfoDialog(
            titleRes = R.string.ui_reaction_balancer,
            entries = listOf(
                R.string.ui_balancer_info_how_to_enter_term to R.string.ui_balancer_info_how_to_enter_body,
                R.string.ui_balancer_info_coefficients_term to R.string.ui_balancer_info_coefficients_body,
                R.string.ui_balancer_info_how_it_works_term to R.string.ui_balancer_info_how_it_works_body,
                R.string.ui_balancer_info_supported_formulas_term to R.string.ui_balancer_info_supported_formulas_body,
                R.string.ui_limitations to R.string.ui_balancer_info_limitations_body,
                R.string.ui_balancer_info_verification_term to R.string.ui_balancer_info_verification_body
            ),
            onDismiss = { showInfo = false }
        )
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(stringResource(R.string.ui_reaction_balancer), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            IconButton(onClick = { showInfo = true }, modifier = Modifier.size(24.dp)) {
                Icon(Icons.Default.Info, null, tint = MaterialTheme.colorScheme.onSurface.copy(0.35f), modifier = Modifier.size(16.dp))
            }
        }

        OutlinedTextField(
            value = input,
            onValueChange = { new ->
                val normalized = normalizeEquationField(new)
                val textChanged = normalized.text != input.text
                input = normalized
                if (textChanged) result = null
            },
            label = { Text(stringResource(R.string.ui_chemical_equation)) },
            placeholder = { Text(stringResource(R.string.ui_h2_o2_h2o), color = MaterialTheme.colorScheme.onSurface.copy(0.4f)) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            singleLine = true,
            visualTransformation = FormulaSubscriptTransformation,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = {
                focusManager.clearFocus()
                result = balanceReaction(input.text.replace("⟶", "->").replace("→", "->"))
            }),
            trailingIcon = {
                if (input.text.isNotBlank()) {
                    IconButton(onClick = { input = TextFieldValue(""); result = null }) {
                        Icon(Icons.Default.Close, null, modifier = Modifier.size(18.dp))
                    }
                }
            }
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(stringResource(R.string.ui_insert_2),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(0.45f)
            )
            Row(
                modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf("+" to " + ", "⟶" to " ⟶ ", "(" to "(", ")" to ")").forEach { (label, insert) ->
                    Surface(
                        onClick = { input = insertIntoField(input, insert); result = null },
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(0.3f))
                    ) {
                        Text(
                            label,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = { input = fieldValueAtEnd(swapEquationSides(input.text)); result = null },
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(0.3f))
                ) {
                    Icon(
                        Icons.Default.SwapHoriz,
                        contentDescription = stringResource(R.string.ui_swap_sides),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp).size(14.dp)
                    )
                }
            }
        }

        val haptics = rememberChemHaptics()
        Button(
            onClick = {
                haptics.action()
                focusManager.clearFocus()
                result = balanceReaction(input.text.replace("⟶", "->").replace("→", "->"))
            },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            enabled = input.text.isNotBlank()
        ) {
            Icon(Icons.Default.SwapHoriz, null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.ui_balance))
        }

        result?.let { res ->
            if (res.errorRes != null) {
                Card(shape = chemCardShape(12.dp), colors = CardDefaults.cardColors(containerColor = chemCardColor(MaterialTheme.colorScheme.errorContainer.copy(0.4f)))) {
                    Text(stringResource(res.errorRes, *res.errorArgs.toTypedArray()), modifier = Modifier.padding(14.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            } else {
                Card(
                    shape = chemCardShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = chemCardColor(MaterialTheme.colorScheme.surface))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {

                        Text(stringResource(R.string.ui_balanced_equation), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp, color = MaterialTheme.colorScheme.onSurface.copy(0.45f))

                        @OptIn(ExperimentalLayoutApi::class)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            res.reactants.forEachIndexed { i, (formula, coeff) ->
                                if (i > 0) {
                                    Text("+", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface.copy(0.5f), modifier = Modifier.align(Alignment.CenterVertically))
                                }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.primary.copy(0.08f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(0.25f))
                                ) {
                                    Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        if (coeff > 1) {
                                            Text("$coeff", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                                        }
                                        Text(toSubscriptFormula(formula), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace)
                                    }
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.outline.copy(0.1f),
                                modifier = Modifier.align(Alignment.CenterVertically)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = MaterialTheme.colorScheme.onSurface.copy(0.6f), modifier = Modifier.padding(6.dp).size(16.dp))
                            }

                            res.products.forEachIndexed { i, (formula, coeff) ->
                                if (i > 0) {
                                    Text("+", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface.copy(0.5f), modifier = Modifier.align(Alignment.CenterVertically))
                                }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.secondary.copy(0.08f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(0.25f))
                                ) {
                                    Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        if (coeff > 1) {
                                            Text("$coeff", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.secondary)
                                        }
                                        Text(toSubscriptFormula(formula), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace)
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(0.15f))

                        Text(stringResource(R.string.ui_atom_count_verification), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp, color = MaterialTheme.colorScheme.onSurface.copy(0.45f))

                        val allElements = (res.reactants + res.products).flatMap { (f, _) ->
                            try { parseFormulaForCalc(f).keys } catch (e: Exception) { emptySet() }
                        }.distinct().sorted()

                        Row(modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.ui_element), modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface.copy(0.4f))
                            Text(stringResource(R.string.ui_reactants), modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary.copy(0.7f), textAlign = TextAlign.Center)
                            Text(stringResource(R.string.ui_products), modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary.copy(0.7f), textAlign = TextAlign.Center)
                            Text("✓", modifier = Modifier.width(24.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface.copy(0.4f), textAlign = TextAlign.Center)
                        }

                        allElements.forEach { el ->
                            val rCount = res.reactants.sumOf { (f, c) ->
                                try { (parseFormulaForCalc(f)[el] ?: 0) * c } catch (e: Exception) { 0 }
                            }
                            val pCount = res.products.sumOf { (f, c) ->
                                try { (parseFormulaForCalc(f)[el] ?: 0) * c } catch (e: Exception) { 0 }
                            }
                            val balanced = rCount == pCount
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Box(
                                        modifier = Modifier.size(22.dp).background(MaterialTheme.colorScheme.primary.copy(0.1f), RoundedCornerShape(5.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(el, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, fontSize = 10.sp)
                                    }
                                }
                                Text("$rCount", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, textAlign = TextAlign.Center)
                                Text("$pCount", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, textAlign = TextAlign.Center)
                                Icon(
                                    if (balanced) Icons.Default.CheckCircle else Icons.Default.Cancel,
                                    null,
                                    tint = if (balanced) Color(0xFF22C55E) else MaterialTheme.colorScheme.error,
                                    modifier = Modifier.width(24.dp).size(16.dp)
                                )
                            }
                        }

                        // Ionic equations balance on charge as well as atoms; ions are
                        // only meaningful when both sides carry the same total charge.
                        val reactantCharge = res.reactants.sumOf { (f, c) -> (formulaCharge(f) ?: 0) * c }
                        val productCharge = res.products.sumOf { (f, c) -> (formulaCharge(f) ?: 0) * c }
                        val anyChargedTerm = (res.reactants + res.products).any { (f, _) -> formulaCharge(f) != null }
                        if (anyChargedTerm) {
                            val chargeBalanced = reactantCharge == productCharge
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    stringResource(R.string.ui_charge),
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (chargeBalanced) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                )
                                Text(
                                    signedCharge(reactantCharge),
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    signedCharge(productCharge),
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    textAlign = TextAlign.Center
                                )
                                Icon(
                                    if (chargeBalanced) Icons.Default.CheckCircle else Icons.Default.Warning,
                                    contentDescription = if (chargeBalanced) null else stringResource(R.string.ui_charge),
                                    tint = if (chargeBalanced) Color(0xFF22C55E) else MaterialTheme.colorScheme.error,
                                    modifier = Modifier.width(24.dp).size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        Text(stringResource(R.string.ui_examples), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp, color = MaterialTheme.colorScheme.onSurface.copy(0.4f))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            examples.forEach { ex ->
                Surface(
                    onClick = { input = fieldValueAtEnd(ex); result = null },
                    shape = RoundedCornerShape(10.dp),
                    color = if (input.text == ex) MaterialTheme.colorScheme.primary.copy(0.1f) else MaterialTheme.colorScheme.surfaceVariant.copy(0.5f),
                    border = if (input.text == ex) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(0.4f)) else null
                ) {
                    Text(
                        reactionToDisplay(ex),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = if (input.text == ex) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(0.7f)
                    )
                }
            }
        }
    }
}

// TOOL 13 : Compare Compounds

private data class CompareCompound(
    val query: String,
    val cid: Long,
    val name: String,
    val formula: String,
    val molecularWeight: String,
    val iupacName: String,
    val smiles: String,
    val connectivitySmiles: String,
    val inchiKey: String,
    val inchi: String,
    val charge: Int?,
    val covalentUnitCount: Int?,
    val atomCount: Int?,
    val bondCount: Int?,
    val casNumber: String?,
    val description: String?,
    val descriptionSource: DescSource,
    val ghsData: GhsData?
)

private suspend fun fetchCompareCompound(
    query: String,
    descriptionSource: DescSource,
    aiProvider: AiProvider,
    aiKey: String?,
    selectedAiModel: String
): CompareCompound = withContext(Dispatchers.IO) {
    val cleanQuery = query.trim()
    val cid = cleanQuery.toLongOrNull()?.takeIf { it > 0 }
        ?: ApiClient.pubChem.getCid(cleanQuery).identifierList?.cid?.firstOrNull()
        ?: throw NoSuchElementException("No compound found for $cleanQuery")

    val props = runCatching { ApiClient.pubChem.getProperties(cid).propertyTable?.properties?.firstOrNull() }
        .getOrNull()
        ?: CompoundProperty(cid = cid)
    val name = props.title?.takeIf { it.isNotBlank() }
        ?: props.iupacName?.takeIf { it.isNotBlank() }
        ?: cleanQuery.replaceFirstChar { it.uppercase() }
    val formula = formatConventionalFormula(props.molecularFormula.orEmpty())
    val description = runCatching {
        fetchCompareDescription(
            cid = cid,
            name = name,
            formula = formula,
            source = descriptionSource,
            aiProvider = aiProvider,
            aiKey = aiKey,
            selectedAiModel = selectedAiModel
        )
    }.getOrNull()
    val synonyms = runCatching {
        ApiClient.pubChem.getSynonyms(cid).informationList?.information?.firstOrNull()?.synonym.orEmpty()
    }.getOrDefault(emptyList())
    val safety = runCatching {
        parseCompareGhsData(ApiClient.pubChemView.getSection(cid, "GHS Classification"))
    }.getOrNull()
    val structureCounts = runCatching {
        extractCompareStructureCounts(ApiClient.pubChem.getRecord(cid))
    }.getOrDefault(CompareStructureCounts())
    val casRegex = Regex("""^\d{1,7}-\d{2}-\d$""")

    CompareCompound(
        query = cleanQuery,
        cid = cid,
        name = name,
        formula = formula,
        molecularWeight = props.molecularWeight.orEmpty(),
        iupacName = props.iupacName.orEmpty(),
        smiles = props.smiles.orEmpty(),
        connectivitySmiles = props.connectivitySmiles.orEmpty(),
        inchiKey = props.inchiKey.orEmpty(),
        inchi = props.inchi.orEmpty(),
        charge = props.charge,
        covalentUnitCount = props.covalentUnitCount,
        atomCount = structureCounts.atomCount,
        bondCount = structureCounts.bondCount,
        casNumber = synonyms.firstOrNull { casRegex.matches(it) },
        description = description,
        descriptionSource = descriptionSource,
        ghsData = safety
    )
}

private data class CompareStructureCounts(
    val atomCount: Int? = null,
    val bondCount: Int? = null
)

private fun extractCompareStructureCounts(record: JsonObject?): CompareStructureCounts {
    val compound = runCatching {
        record
            ?.getAsJsonArray("PC_Compounds")
            ?.firstOrNull()
            ?.asJsonObject
    }.getOrNull() ?: return CompareStructureCounts()

    val atomCount = runCatching {
        compound
            .getAsJsonObject("atoms")
            ?.getAsJsonArray("aid")
            ?.size()
    }.getOrNull()

    val bondCount = runCatching {
        compound
            .getAsJsonObject("bonds")
            ?.getAsJsonArray("aid1")
            ?.size()
    }.getOrNull()

    return CompareStructureCounts(atomCount = atomCount, bondCount = bondCount)
}

private suspend fun fetchCompareDescription(
    cid: Long,
    name: String,
    formula: String,
    source: DescSource,
    aiProvider: AiProvider,
    aiKey: String?,
    selectedAiModel: String
): String? = when (source) {
    DescSource.PUBCHEM -> fetchComparePubChemDescription(cid)
    DescSource.WIKI -> fetchCompareWikiDescription(name)
    DescSource.AI -> fetchCompareAiDescription(name, formula, aiProvider, aiKey, selectedAiModel)
}

private suspend fun fetchComparePubChemDescription(cid: Long): String? =
    ApiClient.pubChem.getDescription(cid)
        .informationList
        ?.information
        ?.find { it.description != null }
        ?.description
        ?.let { el ->
            when {
                el.isJsonPrimitive -> el.asString
                el.isJsonArray -> el.asJsonArray.mapNotNull {
                    runCatching { it.asString }.getOrNull()
                }.joinToString("\n\n")
                else -> null
            }
        }

private suspend fun fetchCompareWikiDescription(name: String): String? {
    val cleanName = name.trim()
    if (cleanName.isBlank()) return null
    val titleCased = cleanName.split(" ")
        .joinToString(" ") { word -> word.lowercase().replaceFirstChar { it.uppercase() } }
    return runCatching { ApiClient.wiki.getSummary(titleCased).extract }.getOrNull()
        ?: runCatching { ApiClient.wiki.getSummary(cleanName.lowercase().replaceFirstChar { it.uppercase() }).extract }.getOrNull()
}

private suspend fun fetchCompareAiDescription(
    name: String,
    formula: String,
    provider: AiProvider,
    key: String?,
    selectedModel: String
): String? {
    if (key.isNullOrBlank()) return "No ${provider.shortName} API key set."
    val prompt = buildString {
        append("Write a concise 2 sentence chemistry description for $name")
        if (formula.isNotBlank()) append(" ($formula)")
        append(". Mention identity and common uses. Keep it clear.")
    }
    return if (provider == AiProvider.GEMINI) {
        val request = GeminiRequest(contents = listOf(GeminiContent(parts = listOf(GeminiPart(prompt)))))
        ApiClient.gemini.generateContent(selectedModel, key, request)
            .candidates
            ?.firstOrNull()
            ?.content
            ?.parts
            ?.firstOrNull()
            ?.text
    } else {
        val api = when (provider) {
            AiProvider.GROQ -> ApiClient.groq
            AiProvider.OPENAI -> ApiClient.openAi
            AiProvider.OPENROUTER -> ApiClient.openRouter
            AiProvider.MISTRAL -> ApiClient.mistral
            AiProvider.GEMINI -> error("Gemini uses a separate API")
        }
        val request = GroqRequest(
            model = selectedModel,
            messages = listOf(GroqMessage(role = "user", content = prompt))
        )
        api.generateContent("Bearer $key", request)
            .choices
            ?.firstOrNull()
            ?.message
            ?.content
    }
}

private fun parseCompareGhsData(json: JsonObject): GhsData? {
    val sections = json.getAsJsonObject("Record")?.getAsJsonArray("Section") ?: return null
    val flattened = mutableListOf<JsonObject>()

    fun flatten(sectionArray: com.google.gson.JsonArray) {
        sectionArray.forEach { element ->
            val section = runCatching { element.asJsonObject }.getOrNull() ?: return@forEach
            flattened.add(section)
            section.getAsJsonArray("Section")?.let(::flatten)
        }
    }

    flatten(sections)

    var signalWord: String? = null
    val hazards = mutableListOf<String>()
    val pictograms = mutableListOf<String>()

    flattened.forEach { section ->
        val heading = section.get("TOCHeading")?.asString.orEmpty()
        val information = section.getAsJsonArray("Information") ?: return@forEach
        information.forEach { infoElement ->
            val info = runCatching { infoElement.asJsonObject }.getOrNull() ?: return@forEach
            val name = info.get("Name")?.asString.orEmpty()
            val strings = info.getAsJsonObject("Value")
                ?.getAsJsonArray("StringWithMarkup")
                ?: return@forEach

            when {
                heading == "GHS Classification" && name.contains("Signal", ignoreCase = true) -> {
                    signalWord = strings.firstOrNull()?.asJsonObject?.get("String")?.asString
                }
                heading == "GHS Classification" && name.contains("Hazard Statement", ignoreCase = true) -> {
                    strings.mapNotNullTo(hazards) {
                        runCatching { it.asJsonObject.get("String")?.asString }.getOrNull()
                    }
                }
                heading == "Pictogram(s)" || name.contains("Pictogram", ignoreCase = true) -> {
                    strings.forEach { stringElement ->
                        val markup = runCatching { stringElement.asJsonObject.getAsJsonArray("Markup") }.getOrNull()
                            ?: return@forEach
                        markup.mapNotNullTo(pictograms) { markupElement ->
                            val url = runCatching { markupElement.asJsonObject.get("URL")?.asString }.getOrNull()
                            url?.let { Regex("GHS\\d{2}").find(it)?.value }
                        }
                    }
                }
            }
        }
    }

    val cleanHazards = hazards
        .filter { it.isNotBlank() && !it.equals("Not Classified", ignoreCase = true) }
        .distinct()
    if (signalWord == null && cleanHazards.isEmpty() && pictograms.isEmpty()) return null
    return GhsData(signalWord, cleanHazards.take(3), pictograms.distinct())
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CompareCompoundsTool(
    defaultDescSource: DescSource,
    aiProvider: AiProvider,
    getAiKey: (AiProvider) -> String?,
    getSelectedAiModel: (AiProvider) -> String,
    prefillCompounds: List<String> = emptyList(),
    prefillVersion: Int = 0,
    onSearchCompound: (String) -> Unit = {}
) {
    val defaultCompareFields = remember {
        listOf(
            TextFieldValue("caffeine"),
            TextFieldValue("theobromine")
        )
    }
    var compoundFields by remember {
        mutableStateOf(defaultCompareFields)
    }
    var results by remember { mutableStateOf<List<CompareCompound>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val compact = LocalCompactMode.current
    val clipboard = remember { context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager }
    var copiedLabel by remember { mutableStateOf<Int?>(null) }

    fun copyCell(label: String, value: String) {
        clipboard.setPrimaryClip(
            android.content.ClipData.newPlainText(label, value)
        )
        android.widget.Toast.makeText(context, R.string.ui_copied_to_clipboard, android.widget.Toast.LENGTH_SHORT).show()
    }

    LaunchedEffect(copiedLabel) {
        if (copiedLabel != null) {
            kotlinx.coroutines.delay(1600)
            copiedLabel = null
        }
    }

    fun runCompare(fields: List<TextFieldValue> = compoundFields) {
        val queries = fields
            .flatMap { parseCompareCompoundInputs(it.text) }
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
        if (queries.size < 2) {
            error = context.getString(R.string.ui_enter_at_least_two_compounds)
            return
        }
        isLoading = true
        error = null
        results = emptyList()
        focusManager.clearFocus()
        scope.launch {
            val loaded = mutableListOf<CompareCompound>()
            val failures = mutableListOf<String>()
            queries.take(MAX_COMPARE_COMPOUNDS).forEach { query ->
                runCatching {
                    fetchCompareCompound(
                        query = query,
                        descriptionSource = defaultDescSource,
                        aiProvider = aiProvider,
                        aiKey = getAiKey(aiProvider),
                        selectedAiModel = getSelectedAiModel(aiProvider)
                    )
                }
                    .onSuccess { loaded.add(it) }
                    .onFailure { failures.add(query) }
            }
            results = loaded
            error = when {
                loaded.size < 2 && failures.isNotEmpty() -> context.getString(R.string.ui_could_not_load_s, failures.joinToString(", "))
                failures.isNotEmpty() -> context.getString(R.string.ui_skipped_s, failures.joinToString(", "))
                else -> null
            }
            isLoading = false
        }
    }

    fun setFieldsFromExample(example: String) {
        val values = parseCompareCompoundInputs(example)
            .take(MAX_COMPARE_COMPOUNDS)
            .map { fieldValueAtEnd(it) }
        compoundFields = values.ifEmpty { compoundFields }
        runCompare(values)
    }

    LaunchedEffect(prefillVersion) {
        val values = prefillCompounds
            .flatMap { parseCompareCompoundInputs(it) }
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
            .take(MAX_COMPARE_COMPOUNDS)
            .map { fieldValueAtEnd(it) }
        if (prefillVersion > 0 && values.size >= MIN_COMPARE_COMPOUNDS) {
            compoundFields = values
            runCompare(values)
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.ui_compare_compounds), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    stringResource(R.string.ui_compare_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(0.55f)
                )
            }
            if (results.isNotEmpty() && !isLoading) {
                TextButton(onClick = {
                    results = emptyList()
                    error = null
                }) {
                    Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.ui_clear_results))
                }
            }
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            compoundFields.forEachIndexed { index, field ->
                OutlinedTextField(
                    value = field,
                    onValueChange = { value ->
                        compoundFields = compoundFields.toMutableList().also { it[index] = value }
                    },
                    label = { Text(stringResource(R.string.ui_compound_label, index + 1)) },
                    placeholder = { Text(stringResource(R.string.ui_compound_placeholder, index + 1)) },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Default.Science, null) },
                    trailingIcon = {
                        if (compoundFields.size > MIN_COMPARE_COMPOUNDS) {
                            IconButton(
                                onClick = {
                                    compoundFields = compoundFields.toMutableList().also { it.removeAt(index) }
                                    results = emptyList()
                                }
                            ) {
                                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.ui_remove_compound))
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onDone = { runCompare() }),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            FilledTonalIconButton(
                onClick = {
                    if (compoundFields.size < MAX_COMPARE_COMPOUNDS) {
                        compoundFields = compoundFields + TextFieldValue("")
                    }
                },
                enabled = compoundFields.size < MAX_COMPARE_COMPOUNDS,
                modifier = Modifier.size(if (compact) 38.dp else 42.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.ui_add_compound))
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                "caffeine vs theobromine",
                "ethanol vs methanol",
                "glucose vs fructose"
            ).forEach { example ->
                AssistChip(
                    onClick = { setFieldsFromExample(example) },
                    colors = chemAssistChipColors(),
                    border = chemAssistChipBorder(),
                    label = { Text(example, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = {
                        Icon(Icons.Default.Bolt, null, modifier = Modifier.size(14.dp))
                    }
                )
            }
        }

        Button(
            onClick = { runCompare() },
            enabled = !isLoading,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary
                )
            } else {
                Icon(Icons.AutoMirrored.Filled.CompareArrows, null, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(8.dp))
            Text(if (isLoading) stringResource(R.string.ui_comparing) else stringResource(R.string.ui_compare))
        }

        error?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }

        if (results.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AssistChip(
                    onClick = {},
                    colors = chemAssistChipColors(),
                    border = chemAssistChipBorder(),
                    label = {
                        Text(
                            stringResource(R.string.ui_comparing_n_compounds, results.size),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                )
                results.forEach { compound ->
                    AssistChip(
                        onClick = { onSearchCompound(compound.cid.toString()) },
                        colors = chemAssistChipColors(),
                        border = chemAssistChipBorder(),
                        label = { Text(compound.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                results.forEach { compound ->
                    CompareCompoundCard(compound = compound, onOpen = { onSearchCompound(compound.cid.toString()) })
                }
            }
            CompareRows(
                results = results,
                copiedLabel = copiedLabel,
                onCopied = { copiedLabel = it },
                onCopyCell = ::copyCell
            )
        }
    }
}

private const val MIN_COMPARE_COMPOUNDS = 2
private const val MAX_COMPARE_COMPOUNDS = 6

@Composable
private fun CompareCompoundCard(
    compound: CompareCompound,
    onOpen: () -> Unit
) {
    val compact = LocalCompactMode.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = chemCardShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = chemCardColor(MaterialTheme.colorScheme.surface)),
        border = chemCardBorder(MaterialTheme.colorScheme.outline.copy(0.14f))
    ) {
        Row(
            modifier = Modifier.padding(if (compact) 10.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(0.10f))
            ) {
                AsyncImage(
                    model = "https://pubchem.ncbi.nlm.nih.gov/rest/pug/compound/cid/${compound.cid}/PNG?record_type=2d&image_size=small",
                    contentDescription = stringResource(R.string.ui_structure_of, compound.name),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(if (compact) 64.dp else 78.dp).padding(4.dp)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    compound.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (compound.formula.isNotBlank()) {
                    Text(
                        toSubscriptFormula(compound.formula),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    "CID ${compound.cid}${compound.molecularWeight.takeIf { it.isNotBlank() }?.let { " · $it g/mol" } ?: ""}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(0.48f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onOpen) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = stringResource(R.string.ui_open_in_search))
            }
        }
    }
}

@Composable
private fun CompareRows(
    results: List<CompareCompound>,
    copiedLabel: Int?,
    onCopied: (Int?) -> Unit,
    onCopyCell: (String, String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.ui_comparison),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(0.45f)
        )
        CompareSectionLabel(R.string.ui_core)
        CompareInfoRow(
            R.string.ui_formula, results,
            highlightRes = R.string.ui_formula, copiedLabel = copiedLabel, onCopied = onCopied,
            onCopyCell = onCopyCell
        ) { toSubscriptFormula(it.formula.ifBlank { "—" }) }
        CompareInfoRow(
            R.string.ui_molar_mass_label, results,
            highlightRes = R.string.ui_molar_mass_label, copiedLabel = copiedLabel, onCopied = onCopied,
            onCopyCell = onCopyCell
        ) {
            it.molecularWeight.takeIf { value -> value.isNotBlank() }?.let { value -> "$value g/mol" } ?: "—"
        }
        CompareInfoRow(
            R.string.ui_compare_iupac_name, results, monospace = true,
            highlightRes = R.string.ui_compare_iupac_name, copiedLabel = copiedLabel, onCopied = onCopied,
            onCopyCell = onCopyCell
        ) { it.iupacName.ifBlank { "—" } }

        CompareSectionLabel(R.string.ui_identifiers)
        CompareInfoRow(
            R.string.ui_info_cid, results, monospace = true,
            highlightRes = R.string.ui_info_cid, copiedLabel = copiedLabel, onCopied = onCopied,
            onCopyCell = onCopyCell
        ) { it.cid.toString() }
        CompareInfoRow(
            R.string.ui_cas, results, monospace = true,
            highlightRes = R.string.ui_cas, copiedLabel = copiedLabel, onCopied = onCopied,
            onCopyCell = onCopyCell
        ) { it.casNumber ?: "—" }
        CompareInfoRow(
            R.string.ui_info_smiles, results, monospace = true,
            highlightRes = R.string.ui_info_smiles, copiedLabel = copiedLabel, onCopied = onCopied,
            onCopyCell = onCopyCell
        ) { it.smiles.ifBlank { "—" } }
        CompareInfoRow(
            R.string.ui_connectivity_smiles, results, monospace = true,
            highlightRes = R.string.ui_connectivity_smiles, copiedLabel = copiedLabel, onCopied = onCopied,
            onCopyCell = onCopyCell
        ) { it.connectivitySmiles.ifBlank { "—" } }
        CompareInfoRow(
            R.string.ui_inchikey_label, results, monospace = true,
            highlightRes = R.string.ui_inchikey_label, copiedLabel = copiedLabel, onCopied = onCopied,
            onCopyCell = onCopyCell
        ) { it.inchiKey.ifBlank { "—" } }
        CompareInfoRow(
            R.string.ui_inchi_label, results, monospace = true,
            highlightRes = R.string.ui_inchi_label, copiedLabel = copiedLabel, onCopied = onCopied,
            onCopyCell = onCopyCell
        ) { it.inchi.ifBlank { "—" } }

        CompareSectionLabel(R.string.ui_structure)
        CompareInfoRow(
            R.string.ui_charge, results,
            highlightRes = R.string.ui_charge, copiedLabel = copiedLabel, onCopied = onCopied,
            onCopyCell = onCopyCell
        ) { it.charge?.toString() ?: "—" }
        CompareInfoRow(
            R.string.ui_covalent_units, results,
            highlightRes = R.string.ui_covalent_units, copiedLabel = copiedLabel, onCopied = onCopied,
            onCopyCell = onCopyCell
        ) { it.covalentUnitCount?.toString() ?: "—" }
        CompareInfoRow(
            R.string.ui_atom_count, results,
            highlightRes = R.string.ui_atom_count, copiedLabel = copiedLabel, onCopied = onCopied,
            onCopyCell = onCopyCell
        ) { it.atomCount?.toString() ?: "—" }
        CompareInfoRow(
            R.string.ui_bond_count, results,
            highlightRes = R.string.ui_bond_count, copiedLabel = copiedLabel, onCopied = onCopied,
            onCopyCell = onCopyCell
        ) { it.bondCount?.toString() ?: "—" }

        CompareSectionLabel(R.string.ui_description_safety)
        CompareInfoRow(
            R.string.ui_safety, results,
            highlightRes = R.string.ui_safety, copiedLabel = copiedLabel, onCopied = onCopied,
            onCopyCell = onCopyCell
        ) {
            it.ghsData?.signalWord ?: it.ghsData?.hazardStatements?.firstOrNull() ?: "—"
        }
        val sourceLabelRes = results.firstOrNull()?.descriptionSource?.compareLabelRes()
        CompareDescriptionRow(
            label = if (sourceLabelRes != null) stringResource(R.string.ui_description_with_source, stringResource(sourceLabelRes)) else stringResource(R.string.ui_description),
            compounds = results
        )
    }
}

@Composable
private fun CompareSectionLabel(labelRes: Int) {
    Text(
        stringResource(labelRes).uppercase(),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.7.sp,
        color = MaterialTheme.colorScheme.primary.copy(0.72f),
        modifier = Modifier.padding(top = 6.dp)
    )
}

@Composable
private fun CompareInfoRow(
    labelRes: Int,
    compounds: List<CompareCompound>,
    monospace: Boolean = false,
    highlightRes: Int = labelRes,
    copiedLabel: Int? = null,
    onCopied: (Int?) -> Unit = {},
    onCopyCell: (String, String) -> Unit = { _, _ -> },
    valueFor: (CompareCompound) -> String
) {
    val isCopied = copiedLabel == highlightRes
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                stringResource(labelRes),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = if (isCopied) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(0.62f)
            )
            if (compounds.any { valueFor(it).isNotBlank() && valueFor(it) != "—" }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isCopied) {
                        Icon(
                            Icons.Default.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            stringResource(R.string.ui_copied_short),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = {
                            val text = compounds.mapNotNull { compound ->
                                valueFor(compound).takeIf { it.isNotBlank() && it != "—" }
                                    ?.let { "${compound.name}: $it" }
                            }.joinToString(separator = "\n")
                            if (text.isNotBlank()) onCopyCell(labelRes.toString(), text)
                            onCopied(highlightRes)
                        },
                        modifier = Modifier.size(26.dp)
                    ) {
                        Icon(
                            Icons.Default.ContentCopy,
                            contentDescription = stringResource(R.string.ui_copy_row_values),
                            tint = MaterialTheme.colorScheme.onSurface.copy(0.5f),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
        compounds.forEach { compound ->
            ExpandableCompareValueCard(
                compoundName = compound.name,
                value = valueFor(compound),
                monospace = monospace
            )
        }
    }
}

@Composable
private fun CompareDescriptionRow(
    label: String,
    compounds: List<CompareCompound>
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface.copy(0.62f)
        )
        compounds.forEach { compound ->
            ExpandableCompareValueCard(
                compoundName = compound.name,
                value = compound.description?.trim().orEmpty().ifBlank { "—" },
                maxPreviewChars = 180
            )
        }
    }
}

@Composable
private fun ExpandableCompareValueCard(
    compoundName: String,
    value: String,
    monospace: Boolean = false,
    maxPreviewChars: Int = 180
) {
    val compoundFallback = stringResource(R.string.ui_compound_fallback)
    val fullValue = remember(compoundName, value) {
        val cleanName = compoundName.trim().ifBlank { compoundFallback }
        val cleanValue = value.trim().ifBlank { "—" }
        "$cleanName: $cleanValue"
    }
    val previewValue = remember(fullValue, maxPreviewChars) {
        previewComparisonCellText(fullValue, maxPreviewChars)
    }
    val canExpand = fullValue != previewValue
    var expanded by remember(fullValue) { mutableStateOf(false) }
    val displayedValue = if (expanded || !canExpand) fullValue else previewValue

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(0.38f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(0.10f)),
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (canExpand) {
                    Modifier.clickable { expanded = !expanded }
                } else {
                    Modifier
                }
            )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                displayedValue,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = if (monospace) FontFamily.Monospace else FontFamily.Default,
                color = MaterialTheme.colorScheme.onSurface.copy(0.78f)
            )
            if (canExpand) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        if (expanded) stringResource(R.string.ui_tap_to_collapse) else stringResource(R.string.ui_tap_to_expand),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Icon(
                        if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}

private fun DescSource.compareLabelRes(): Int = when (this) {
    DescSource.PUBCHEM -> R.string.ui_pubchem
    DescSource.WIKI -> R.string.ui_wikipedia
    DescSource.AI -> R.string.ui_ai
}

private data class SolveResult(val value: Double?, @StringRes val error: Int? = null)

private enum class DilutionSolve(val labelRes: Int, val unit: String) {
    C1(R.string.ui_dilution_c1, "M"),
    V1(R.string.ui_dilution_v1, "mL"),
    C2(R.string.ui_dilution_c2, "M"),
    V2(R.string.ui_dilution_v2, "mL")
}

private fun solveDilution(
    solveFor: DilutionSolve,
    c1: String,
    v1: String,
    c2: String,
    v2: String
): SolveResult {
    val c1Val = parsePositiveNumber(c1)
    val v1Val = parsePositiveNumber(v1)
    val c2Val = parsePositiveNumber(c2)
    val v2Val = parsePositiveNumber(v2)
    return when (solveFor) {
        DilutionSolve.C1 -> {
            if (v1Val == null) SolveResult(null, R.string.ui_enter_v1)
            else if (c2Val == null) SolveResult(null, R.string.ui_enter_c2)
            else if (v2Val == null) SolveResult(null, R.string.ui_enter_v2)
            else SolveResult((c2Val * v2Val) / v1Val)
        }
        DilutionSolve.V1 -> {
            if (c1Val == null) SolveResult(null, R.string.ui_enter_c1)
            else if (c2Val == null) SolveResult(null, R.string.ui_enter_c2)
            else if (v2Val == null) SolveResult(null, R.string.ui_enter_v2)
            else SolveResult((c2Val * v2Val) / c1Val)
        }
        DilutionSolve.C2 -> {
            if (c1Val == null) SolveResult(null, R.string.ui_enter_c1)
            else if (v1Val == null) SolveResult(null, R.string.ui_enter_v1)
            else if (v2Val == null) SolveResult(null, R.string.ui_enter_v2)
            else SolveResult((c1Val * v1Val) / v2Val)
        }
        DilutionSolve.V2 -> {
            if (c1Val == null) SolveResult(null, R.string.ui_enter_c1)
            else if (v1Val == null) SolveResult(null, R.string.ui_enter_v1)
            else if (c2Val == null) SolveResult(null, R.string.ui_enter_c2)
            else SolveResult((c1Val * v1Val) / c2Val)
        }
    }
}

private const val GAS_R = 0.082057

private enum class GasSolve(val labelRes: Int, val unit: String) {
    PRESSURE(R.string.ui_gas_solve_pressure, "atm"),
    VOLUME(R.string.ui_gas_solve_volume, "L"),
    MOLES(R.string.ui_gas_solve_moles, "mol"),
    TEMPERATURE(R.string.ui_gas_solve_temperature, "K")
}

private fun solveGasLaw(
    solveFor: GasSolve,
    pressure: String,
    volume: String,
    moles: String,
    temperature: String
): SolveResult {
    val pVal = parsePositiveNumber(pressure)
    val vVal = parsePositiveNumber(volume)
    val nVal = parsePositiveNumber(moles)
    val tVal = parsePositiveNumber(temperature)
    return when (solveFor) {
        GasSolve.PRESSURE -> {
            if (nVal == null) SolveResult(null, R.string.ui_enter_moles)
            else if (tVal == null) SolveResult(null, R.string.ui_enter_temperature)
            else if (vVal == null) SolveResult(null, R.string.ui_enter_volume)
            else SolveResult((nVal * GAS_R * tVal) / vVal)
        }
        GasSolve.VOLUME -> {
            if (nVal == null) SolveResult(null, R.string.ui_enter_moles)
            else if (tVal == null) SolveResult(null, R.string.ui_enter_temperature)
            else if (pVal == null) SolveResult(null, R.string.ui_enter_pressure)
            else SolveResult((nVal * GAS_R * tVal) / pVal)
        }
        GasSolve.MOLES -> {
            if (pVal == null) SolveResult(null, R.string.ui_enter_pressure)
            else if (vVal == null) SolveResult(null, R.string.ui_enter_volume)
            else if (tVal == null) SolveResult(null, R.string.ui_enter_temperature)
            else SolveResult((pVal * vVal) / (GAS_R * tVal))
        }
        GasSolve.TEMPERATURE -> {
            if (pVal == null) SolveResult(null, R.string.ui_enter_pressure)
            else if (vVal == null) SolveResult(null, R.string.ui_enter_volume)
            else if (nVal == null) SolveResult(null, R.string.ui_enter_moles)
            else SolveResult((pVal * vVal) / (GAS_R * nVal))
        }
    }
}

private fun renderLatex(latex: String): AnnotatedString {
    val source = latex.trim()
        .removePrefix("$")
        .removeSuffix("$")
        .replace("\\,", " ")

    return buildAnnotatedString {
        var i = 0
        while (i < source.length) {
            when {
                source[i] == '\\' -> {
                    var j = i + 1
                    while (j < source.length && source[j].isLetter()) j++
                    val command = source.substring(i + 1, j)
                    when (command) {
                        "cdot" -> append("·")
                        "times" -> append("×")
                        "left", "right" -> Unit
                        else -> append(command)
                    }
                    i = if (j == i + 1 && i + 1 < source.length) {
                        append(source[i + 1].toString())
                        i + 2
                    } else {
                        j
                    }
                }
                source[i] == '_' || source[i] == '^' -> {
                    val isSubscript = source[i] == '_'
                    i++
                    if (i >= source.length) break
                    val token = if (source[i] == '{') {
                        var depth = 1
                        val start = i + 1
                        i++
                        while (i < source.length && depth > 0) {
                            when (source[i]) {
                                '{' -> depth++
                                '}' -> depth--
                            }
                            i++
                        }
                        source.substring(start, (i - 1).coerceAtLeast(start))
                    } else {
                        source[i++].toString()
                    }
                    withStyle(
                        SpanStyle(
                            baselineShift = if (isSubscript) BaselineShift.Subscript else BaselineShift.Superscript,
                            fontSize = 0.82.em
                        )
                    ) {
                        append(token)
                    }
                }
                else -> {
                    append(source[i])
                    i++
                }
            }
        }
    }
}

@Composable
private fun FormulaExplanationCard(
    latexFormula: String,
    explanation: String
) {
    Card(
        shape = chemCardShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = chemCardColor(MaterialTheme.colorScheme.surfaceVariant.copy(0.4f)))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(stringResource(R.string.ui_explanation_for_formula),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface.copy(0.6f)
            )
            Text(
                text = remember(latexFormula) { renderLatex(latexFormula) },
                style = MaterialTheme.typography.titleMedium,
                fontFamily = FontFamily.Monospace
            )
            Text(
                explanation,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(0.7f)
            )
        }
    }
}

// TOOL 14 : pH / pOH CALCULATOR
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PhPohCalculatorTool() {
    var inputType by remember { mutableStateOf(PhPohInputType.PH) }
    var input by remember { mutableStateOf("7") }
    var showInfo by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val result = remember(input, inputType) {
        runCatching { calculatePhPoh(input, inputType) }
    }
    val hasInput = input.trim().isNotEmpty()

    if (showInfo) {
        InfoDialog(
            titleRes = R.string.ui_ph_poh_calculator,
            entries = listOf(
                R.string.ui_phpoh_info_what_it_solves_term to R.string.ui_phpoh_info_what_it_solves_body,
                R.string.ui_phpoh_info_concentration_units_term to R.string.ui_phpoh_info_concentration_units_body,
                R.string.ui_phpoh_info_assumption_term to R.string.ui_phpoh_info_assumption_body
            ),
            onDismiss = { showInfo = false }
        )
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(stringResource(R.string.ui_ph_poh_calculator), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            IconButton(onClick = { showInfo = true }, modifier = Modifier.size(24.dp)) {
                Icon(Icons.Default.Info, null, tint = MaterialTheme.colorScheme.onSurface.copy(0.35f), modifier = Modifier.size(16.dp))
            }
        }

        Text(stringResource(R.string.ui_choose_the_value_you_know_then_enter_it),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface.copy(0.58f)
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PhPohInputType.entries.forEach { type ->
                FilterChip(
                    selected = inputType == type,
                    onClick = {
                        inputType = type
                        focusManager.clearFocus()
                    },
                    label = { Text(type.label) },
                    colors = chemFilterChipColors(),
                    leadingIcon = if (inputType == type) {
                        {
                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    } else null
                )
            }
        }

        OutlinedTextField(
            value = input,
            onValueChange = { input = it },
            label = { Text(stringResource(R.string.ui_known_s, inputType.symbol)) },
            placeholder = {
                Text(
                    if (inputType == PhPohInputType.HYDROGEN || inputType == PhPohInputType.HYDROXIDE) stringResource(R.string.ui_e_g_1e_7) else stringResource(R.string.ui_e_g_7),
                    color = MaterialTheme.colorScheme.onSurface.copy(0.4f)
                )
            },
            leadingIcon = { Icon(Icons.Default.WaterDrop, contentDescription = null) },
            trailingIcon = {
                if (input.isNotBlank()) {
                    IconButton(onClick = { input = "" }) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.ui_clear))
                    }
                }
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
            shape = RoundedCornerShape(12.dp),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                Triple(stringResource(R.string.ui_neutral_water), PhPohInputType.PH, "7"),
                Triple(stringResource(R.string.ui_acidic_ph), PhPohInputType.PH, "3"),
                Triple(stringResource(R.string.ui_basic_poh), PhPohInputType.POH, "3"),
                Triple(stringResource(R.string.ui_h_plus_example), PhPohInputType.HYDROGEN, "1e-4")
            ).forEach { (label, type, value) ->
                AssistChip(
                    onClick = {
                        inputType = type
                        input = value
                        focusManager.clearFocus()
                    },
                    colors = chemAssistChipColors(),
                    border = chemAssistChipBorder(),
                    label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { Icon(Icons.Default.Bolt, null, modifier = Modifier.size(14.dp)) }
                )
            }
        }

        if (result.isFailure && hasInput) {
            val errorRes = (result.exceptionOrNull() as? PhPohInputException)?.messageRes ?: R.string.ui_enter_a_valid_value
            Text(
                stringResource(errorRes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }

        result.getOrNull()?.let { values ->
            PhPohResultCards(values)
        }

        FormulaExplanationCard(
            latexFormula = "pH = -log[H^+], pOH = -log[OH^-], pH + pOH = 14",
            explanation = stringResource(R.string.ui_ph_poh_explanation)
        )
    }
}

@Composable
private fun PhPohResultCards(result: com.furthersecrets.chemsearch.data.PhPohResult) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = when (result.classificationRes) {
                R.string.ui_classification_acidic -> Color(0xFFEF4444).copy(0.12f)
                R.string.ui_classification_basic -> MaterialTheme.colorScheme.primary.copy(0.12f)
                else -> Color(0xFF22C55E).copy(0.12f)
            },
            border = BorderStroke(
                1.dp,
                when (result.classificationRes) {
                    R.string.ui_classification_acidic -> Color(0xFFEF4444).copy(0.32f)
                    R.string.ui_classification_basic -> MaterialTheme.colorScheme.primary.copy(0.32f)
                    else -> Color(0xFF22C55E).copy(0.32f)
                }
            )
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(stringResource(R.string.ui_solution_type), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface.copy(0.62f))
                Text(stringResource(result.classificationRes), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            PhPohMetricCard("pH", formatPhPohNumber(result.ph), Modifier.weight(1f))
            PhPohMetricCard("pOH", formatPhPohNumber(result.poh), Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            PhPohMetricCard("[H+] mol/L", formatPhPohNumber(result.hydrogenConcentration), Modifier.weight(1f))
            PhPohMetricCard("[OH-] mol/L", formatPhPohNumber(result.hydroxideConcentration), Modifier.weight(1f))
        }
        Text(
            stringResource(result.assumptionRes),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface.copy(0.48f)
        )
    }
}

@Composable
private fun PhPohMetricCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(0.42f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(0.12f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface.copy(0.5f)
            )
            Text(
                value,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

// TOOL 7 : DILUTION CALCULATOR
@Composable
fun DilutionCalculatorTool() {
    var c1 by remember { mutableStateOf("") }
    var v1 by remember { mutableStateOf("") }
    var c2 by remember { mutableStateOf("") }
    var v2 by remember { mutableStateOf("") }
    var solveFor by remember { mutableStateOf(DilutionSolve.C2) }
    val focusManager = LocalFocusManager.current

    val result = remember(solveFor, c1, v1, c2, v2) { solveDilution(solveFor, c1, v1, c2, v2) }
    val solvedText = result.value?.let { formatNumber(it, 4) }.orEmpty()
    val hasAnyInput = c1.isNotBlank() || v1.isNotBlank() || c2.isNotBlank() || v2.isNotBlank()

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        var showInfo by remember { mutableStateOf(false) }
        if (showInfo) {
            InfoDialog(
                titleRes = R.string.ui_dilution_calculator,
                entries = listOf(
                    R.string.ui_info_equation to R.string.ui_dilution_info_equation_body,
                    R.string.ui_info_units to R.string.ui_dilution_info_units_body,
                    R.string.ui_dilution_info_tip_term to R.string.ui_dilution_info_tip_body
                ),
                onDismiss = { showInfo = false }
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(stringResource(R.string.ui_dilution_calculator), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            IconButton(onClick = { showInfo = true }, modifier = Modifier.size(24.dp)) {
                Icon(Icons.Default.Info, null, tint = MaterialTheme.colorScheme.onSurface.copy(0.35f), modifier = Modifier.size(16.dp))
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(stringResource(R.string.ui_solve_for), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface.copy(0.5f))
            var expanded by remember { mutableStateOf(false) }
            Box {
                Surface(
                    onClick = { expanded = true },
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(0.25f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(stringResource(solveFor.labelRes), style = MaterialTheme.typography.labelMedium)
                        Icon(Icons.Default.KeyboardArrowDown, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurface.copy(0.6f))
                    }
                }
                SettingsDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    DilutionSolve.values().forEach { option ->
                        DropdownMenuItem(
                            text = { Text(stringResource(option.labelRes)) },
                            onClick = {
                                solveFor = option
                                expanded = false
                                focusManager.clearFocus()
                            }
                        )
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = if (solveFor == DilutionSolve.C1) solvedText else c1,
                onValueChange = { c1 = it },
                label = { Text(stringResource(R.string.ui_c_m)) },
                placeholder = { Text(stringResource(R.string.ui_e_g_1_0), color = MaterialTheme.colorScheme.onSurface.copy(0.4f)) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                singleLine = true,
                enabled = solveFor != DilutionSolve.C1
            )
            OutlinedTextField(
                value = if (solveFor == DilutionSolve.V1) solvedText else v1,
                onValueChange = { v1 = it },
                label = { Text(stringResource(R.string.ui_v_ml)) },
                placeholder = { Text(stringResource(R.string.ui_e_g_25), color = MaterialTheme.colorScheme.onSurface.copy(0.4f)) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                singleLine = true,
                enabled = solveFor != DilutionSolve.V1
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = if (solveFor == DilutionSolve.C2) solvedText else c2,
                onValueChange = { c2 = it },
                label = { Text(stringResource(R.string.ui_c_m_2)) },
                placeholder = { Text(stringResource(R.string.ui_e_g_0_5), color = MaterialTheme.colorScheme.onSurface.copy(0.4f)) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                singleLine = true,
                enabled = solveFor != DilutionSolve.C2
            )
            OutlinedTextField(
                value = if (solveFor == DilutionSolve.V2) solvedText else v2,
                onValueChange = { v2 = it },
                label = { Text(stringResource(R.string.ui_v_ml_2)) },
                placeholder = { Text(stringResource(R.string.ui_e_g_50), color = MaterialTheme.colorScheme.onSurface.copy(0.4f)) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                singleLine = true,
                enabled = solveFor != DilutionSolve.V2
            )
        }

        if (result.error != null && hasAnyInput) {
            Text(stringResource(result.error!!), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        } else if (result.value != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primary.copy(0.1f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(0.3f))
            ) {
                Text(
                    "${stringResource(solveFor.labelRes)} = ${formatNumber(result.value, 4)} ${solveFor.unit}",
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        FormulaExplanationCard(
            latexFormula = "C_1V_1 = C_2V_2",
            explanation = stringResource(R.string.ui_dilution_explanation)
        )
    }
}

// TOOL 8 : IDEAL GAS LAW
@Composable
fun IdealGasLawTool() {
    var pressure by remember { mutableStateOf("") }
    var volume by remember { mutableStateOf("") }
    var moles by remember { mutableStateOf("") }
    var temperature by remember { mutableStateOf("") }
    var solveFor by remember { mutableStateOf(GasSolve.PRESSURE) }
    val focusManager = LocalFocusManager.current

    val result = remember(solveFor, pressure, volume, moles, temperature) {
        solveGasLaw(solveFor, pressure, volume, moles, temperature)
    }
    val solvedText = result.value?.let { formatNumber(it, 4) }.orEmpty()
    val hasAnyInput = pressure.isNotBlank() || volume.isNotBlank() || moles.isNotBlank() || temperature.isNotBlank()

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        var showInfo by remember { mutableStateOf(false) }
        if (showInfo) {
            InfoDialog(
                titleRes = R.string.ui_ideal_gas_law,
                entries = listOf(
                    R.string.ui_info_equation to R.string.ui_gas_info_equation_body,
                    R.string.ui_info_units to R.string.ui_gas_info_units_body,
                    R.string.ui_gas_info_gas_constant_term to R.string.ui_gas_info_gas_constant_body
                ),
                onDismiss = { showInfo = false }
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(stringResource(R.string.ui_ideal_gas_law), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            IconButton(onClick = { showInfo = true }, modifier = Modifier.size(24.dp)) {
                Icon(Icons.Default.Info, null, tint = MaterialTheme.colorScheme.onSurface.copy(0.35f), modifier = Modifier.size(16.dp))
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(stringResource(R.string.ui_solve_for), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface.copy(0.5f))
            var expanded by remember { mutableStateOf(false) }
            Box {
                Surface(
                    onClick = { expanded = true },
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(0.25f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(stringResource(solveFor.labelRes), style = MaterialTheme.typography.labelMedium)
                        Icon(Icons.Default.KeyboardArrowDown, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurface.copy(0.6f))
                    }
                }
                SettingsDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    GasSolve.values().forEach { option ->
                        DropdownMenuItem(
                            text = { Text(stringResource(option.labelRes)) },
                            onClick = {
                                solveFor = option
                                expanded = false
                                focusManager.clearFocus()
                            }
                        )
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = if (solveFor == GasSolve.PRESSURE) solvedText else pressure,
                onValueChange = { pressure = it },
                label = { Text(stringResource(R.string.ui_pressure_atm)) },
                placeholder = { Text(stringResource(R.string.ui_e_g_1_0), color = MaterialTheme.colorScheme.onSurface.copy(0.4f)) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                singleLine = true,
                enabled = solveFor != GasSolve.PRESSURE
            )
            OutlinedTextField(
                value = if (solveFor == GasSolve.VOLUME) solvedText else volume,
                onValueChange = { volume = it },
                label = { Text(stringResource(R.string.ui_volume_l)) },
                placeholder = { Text(stringResource(R.string.ui_e_g_2_5), color = MaterialTheme.colorScheme.onSurface.copy(0.4f)) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                singleLine = true,
                enabled = solveFor != GasSolve.VOLUME
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = if (solveFor == GasSolve.MOLES) solvedText else moles,
                onValueChange = { moles = it },
                label = { Text(stringResource(R.string.ui_moles_mol)) },
                placeholder = { Text(stringResource(R.string.ui_e_g_0_5), color = MaterialTheme.colorScheme.onSurface.copy(0.4f)) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                singleLine = true,
                enabled = solveFor != GasSolve.MOLES
            )
            OutlinedTextField(
                value = if (solveFor == GasSolve.TEMPERATURE) solvedText else temperature,
                onValueChange = { temperature = it },
                label = { Text(stringResource(R.string.ui_temperature_k)) },
                placeholder = { Text(stringResource(R.string.ui_e_g_298), color = MaterialTheme.colorScheme.onSurface.copy(0.4f)) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                singleLine = true,
                enabled = solveFor != GasSolve.TEMPERATURE
            )
        }

        Text(stringResource(R.string.ui_r_0_082057_l_atm_mol_k), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface.copy(0.5f))

        if (result.error != null && hasAnyInput) {
            Text(stringResource(result.error!!), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        } else if (result.value != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primary.copy(0.1f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(0.3f))
            ) {
                Text(
                    "${stringResource(solveFor.labelRes)} = ${formatNumber(result.value, 4)} ${solveFor.unit}",
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        FormulaExplanationCard(
            latexFormula = "PV = nRT",
            explanation = stringResource(R.string.ui_ideal_gas_explanation)
        )
    }
}

// TOOL 9 : STOICHIOMETRY TOOLS
private const val AVOGADRO = 6.02214076e23
private const val DEFAULT_MOLAR_VOLUME = 22.414

private enum class StoichiometryMode {
    LIMITING,
    YIELD,
    SCALING
}

private data class StoichReactantInput(
    val formula: String,
    val coeff: Int,
    val amount: String = "",
    val unit: StoichUnit = StoichUnit.GRAMS,
    val molarity: String = "",
    val volume: String = "",
    val purity: String = ""
)

private data class StoichMoleInfo(
    val moles: Double?,
    @StringRes val error: Int? = null,
    val purityApplied: Boolean = false
)

private fun parsePositiveNumber(raw: String): Double? {
    val cleaned = raw.trim().replace(",", "")
    val value = cleaned.toDoubleOrNull() ?: return null
    return if (value > 0) value else null
}

/** Converts an amount expressed in `unit` to moles (no purity applied). Returns null when the unit needs data that is missing. */
private fun stoichAmountToMoles(amount: Double, unit: StoichUnit, molarMass: Double?, molarVolume: Double): Double? =
    StoichiometryEngine.amountToMoles(amount, unit, molarMass, molarVolume)

/** Converts moles into an amount in `unit`. Returns null when the unit needs data that is missing. */
private fun stoichMolesToAmount(moles: Double, unit: StoichUnit, molarMass: Double?, molarVolume: Double): Double? =
    StoichiometryEngine.molesToAmount(moles, unit, molarMass, molarVolume)

/**
 * Re-picks the unit for one of the stoichiometry amount fields, converting the
 * existing quantity so the user does not have to retype it. Switching to or
 * from molarity keeps the value only when the other field allows computing
 * moles; otherwise the fields are left untouched for manual entry.
 */
private fun convertStoichFields(
    amount: String,
    molarity: String,
    volume: String,
    from: StoichUnit,
    to: StoichUnit,
    molarMass: Double?,
    molarVolume: Double
): Triple<String, String, String> {
    if (from == to) return Triple(amount, molarity, volume)
    if (from == StoichUnit.MOLARITY) {
        val m = parsePositiveNumber(molarity)
        val v = parsePositiveNumber(volume)
        if (m == null || v == null) return Triple(amount, molarity, volume)
        val moles = m * (v / 1000.0)
        val converted = stoichMolesToAmount(moles, to, molarMass, molarVolume)
            ?: return Triple(amount, molarity, volume)
        return Triple(StoichiometryEngine.formatConversion(converted), "", "")
    }
    if (to == StoichUnit.MOLARITY) return Triple(amount, molarity, volume)
    val value = parsePositiveNumber(amount) ?: return Triple(amount, molarity, volume)
    val moles = stoichAmountToMoles(value, from, molarMass, molarVolume)
        ?: return Triple(amount, molarity, volume)
    val converted = stoichMolesToAmount(moles, to, molarMass, molarVolume)
        ?: return Triple(amount, molarity, volume)
    return Triple(StoichiometryEngine.formatConversion(converted), molarity, volume)
}

private fun ratioToString(numerator: Int, denominator: Int): String {
    fun gcdInt(a: Int, b: Int): Int = if (b == 0) kotlin.math.abs(a) else gcdInt(b, a % b)
    val g = gcdInt(numerator, denominator).coerceAtLeast(1)
    val n = numerator / g
    val d = denominator / g
    return if (d == 1) "$n" else "$n/$d"
}

private fun formatNumber(value: Double, decimals: Int = 4): String = "%.${decimals}f".format(value)

private fun computeMolesForInput(
    input: StoichReactantInput,
    molarMass: Double?,
    molarVolume: Double
): StoichMoleInfo {
    val purityRaw = input.purity.trim()
    val purity = if (purityRaw.isBlank()) null else parsePositiveNumber(purityRaw)
    if (purityRaw.isNotBlank() && purity == null) {
        return StoichMoleInfo(null, R.string.ui_invalid_purity)
    }
    if (purity != null && purity > 100.0) {
        return StoichMoleInfo(null, R.string.ui_purity_must_be_100)
    }

    val molesBase = when (input.unit) {
        StoichUnit.MOLARITY -> {
            if (input.molarity.isBlank() && input.volume.isBlank()) return StoichMoleInfo(null)
            val molarity = parsePositiveNumber(input.molarity) ?: return StoichMoleInfo(null, R.string.ui_enter_molarity)
            val volume = parsePositiveNumber(input.volume) ?: return StoichMoleInfo(null, R.string.ui_enter_volume)
            molarity * (volume / 1000.0)
        }
        else -> {
            if (input.amount.isBlank()) return StoichMoleInfo(null)
            val amount = parsePositiveNumber(input.amount) ?: return StoichMoleInfo(null, R.string.ui_enter_valid_amount)
            when (input.unit) {
                StoichUnit.GRAMS -> {
                    if (molarMass == null) return StoichMoleInfo(null, R.string.ui_molar_mass_unavailable)
                    amount / molarMass
                }
                StoichUnit.KILOGRAMS -> {
                    if (molarMass == null) return StoichMoleInfo(null, R.string.ui_molar_mass_unavailable)
                    (amount * 1000.0) / molarMass
                }
                StoichUnit.MOLES -> amount
                StoichUnit.MILLIMOLES -> amount / 1000.0
                StoichUnit.LITERS_GAS -> {
                    if (molarVolume <= 0.0) return StoichMoleInfo(null, R.string.ui_invalid_molar_volume)
                    amount / molarVolume
                }
                StoichUnit.MILLILITERS_GAS -> {
                    if (molarVolume <= 0.0) return StoichMoleInfo(null, R.string.ui_invalid_molar_volume)
                    (amount / 1000.0) / molarVolume
                }
                StoichUnit.PARTICLES -> (amount * 1e23) / AVOGADRO
                StoichUnit.MOLARITY -> return StoichMoleInfo(null)
            }
        }
    }

    val moles = if (purity != null) molesBase * (purity / 100.0) else molesBase
    return StoichMoleInfo(moles, null, purityApplied = purity != null)
}

/** Builds a plain-text summary of the limiting-reagent analysis for sharing/copying. */
private fun buildStoichSummaryText(
    equation: String,
    result: BalancerResult,
    analysis: StoichiometryEngine.Analysis,
    molarMasses: Map<String, Double?>
): String = buildString {
    if (equation.isNotBlank()) {
        appendLine("Equation: $equation")
    }
    appendLine("Limiting reagent: ${analysis.limitingFormula} (${formatNumber(analysis.limitingMoles)} mol")
    analysis.limitingGrams?.let { append(" = ${formatNumber(it, 3)} g") }
    appendLine(")")
    appendLine("Reaction extent: ${formatNumber(analysis.extent)} mol")
    analysis.atomEconomyPercent?.let { appendLine("Atom economy: ${formatNumber(it, 1)}%") }
    appendLine()
    appendLine("Reactants:")
    analysis.reactants.forEach { r ->
        appendLine(
            "  ${r.formula}: ${formatNumber(r.availableMoles, 3)} mol available, " +
                "${formatNumber(r.consumedMoles, 3)} consumed (${formatNumber(r.consumedFraction * 100.0, 1)}%), " +
                "${formatNumber(r.leftoverMoles, 3)} left"
        )
    }
    appendLine()
    appendLine("Theoretical products:")
    analysis.products.forEach { p ->
        val grams = p.grams?.let { " = ${formatNumber(it, 3)} g" } ?: ""
        appendLine("  ${p.formula}: ${formatNumber(p.moles, 3)} mol$grams")
    }
}

@Composable
private fun StoichUnitDropdown(
    unit: StoichUnit,
    onUnitChange: (StoichUnit) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        Surface(
            onClick = { expanded = true },
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(0.25f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(unit.label, style = MaterialTheme.typography.labelMedium, fontFamily = FontFamily.Monospace)
                Icon(Icons.Default.KeyboardArrowDown, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurface.copy(0.6f))
            }
        }
        SettingsDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            StoichUnit.values().forEach { option ->
                DropdownMenuItem(
                    text = { Text(option.label, fontFamily = FontFamily.Monospace) },
                    onClick = {
                        onUnitChange(option)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun StoichiometryCalculator(
    mode: StoichiometryMode = StoichiometryMode.LIMITING,
    titleRes: Int = R.string.ui_stoichiometry_calculator
) {
    var equation by remember { mutableStateOf(TextFieldValue("")) }
    var result by remember { mutableStateOf<BalancerResult?>(null) }
    val reactantInputs = remember { mutableStateListOf<StoichReactantInput>() }
    var molarVolumeInput by remember { mutableStateOf(DEFAULT_MOLAR_VOLUME.toString()) }
    var selectedProductIndex by remember { mutableStateOf(0) }
    var desiredAmount by remember { mutableStateOf("") }
    var desiredUnit by remember { mutableStateOf(StoichUnit.GRAMS) }
    var desiredMolarity by remember { mutableStateOf("") }
    var desiredVolume by remember { mutableStateOf("") }
    var actualAmount by remember { mutableStateOf("") }
    var actualUnit by remember { mutableStateOf(StoichUnit.GRAMS) }
    var actualMolarity by remember { mutableStateOf("") }
    var actualVolume by remember { mutableStateOf("") }
    var examplePrefill by remember { mutableStateOf<Map<String, String>?>(null) }
    val focusManager = LocalFocusManager.current
    val context = LocalContext.current
    val haptics = rememberChemHaptics()
    val clipboard = remember { context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager }
    val summaryLabel = stringResource(R.string.ui_stoichiometry_summary)
    val showReactantInputs = mode != StoichiometryMode.SCALING
    val showSummary = mode == StoichiometryMode.LIMITING || mode == StoichiometryMode.YIELD
    val showYield = mode == StoichiometryMode.YIELD
    val showScaling = mode == StoichiometryMode.SCALING

    val examples = listOf(
        "H2 + O2 ⟶ H2O",
        "C3H8 + O2 ⟶ CO2 + H2O",
        "N2 + H2 ⟶ NH3",
        "CaCO3 ⟶ CaO + CO2",
        "Fe2O3 + CO ⟶ Fe + CO2"
    )

    // Ready-to-tap example amounts so students can see a full analysis instantly.
    val exampleAmounts: Map<String, Map<String, String>> = mapOf(
        "H2 + O2 ⟶ H2O" to mapOf("H2" to "4.0", "O2" to "1.0"),
        "C3H8 + O2 ⟶ CO2 + H2O" to mapOf("C3H8" to "11.0", "O2" to "40.0"),
        "N2 + H2 ⟶ NH3" to mapOf("N2" to "2.8", "H2" to "9.0"),
        "CaCO3 ⟶ CaO + CO2" to mapOf("CaCO3" to "25.0"),
        "Fe2O3 + CO ⟶ Fe + CO2" to mapOf("Fe2O3" to "16.0", "CO" to "8.4")
    )

    var showInfo by remember { mutableStateOf(false) }
    if (showInfo) {
        InfoDialog(
            titleRes = titleRes,
            entries = listOf(
                R.string.ui_stoich_info_what_this_does_term to R.string.ui_stoich_info_what_this_does_body,
                R.string.ui_stoich_info_limiting_reagent_term to R.string.ui_stoich_info_limiting_reagent_body,
                R.string.ui_stoich_info_units_supported_term to R.string.ui_stoich_info_units_supported_body,
                R.string.ui_stoich_info_gas_volumes_term to R.string.ui_stoich_info_gas_volumes_body,
                R.string.ui_stoich_info_purity_term to R.string.ui_stoich_info_purity_body,
                R.string.ui_stoich_info_percent_yield_term to R.string.ui_stoich_info_percent_yield_body,
                R.string.ui_stoich_info_scaling_term to R.string.ui_stoich_info_scaling_body
            ),
            onDismiss = { showInfo = false }
        )
    }

    LaunchedEffect(result) {
        if (result == null || result?.errorRes != null) {
            reactantInputs.clear()
        } else {
            val existing = reactantInputs.associateBy { it.formula }
            val prefill = examplePrefill
            reactantInputs.clear()
            result?.reactants?.forEach { (formula, coeff) ->
                val prev = existing[formula]
                val prefilledAmount = prefill?.get(formula)
                reactantInputs.add(
                    when {
                        prev != null -> prev.copy(coeff = coeff)
                        prefilledAmount != null -> StoichReactantInput(formula = formula, coeff = coeff, amount = prefilledAmount)
                        else -> StoichReactantInput(formula = formula, coeff = coeff)
                    }
                )
            }
            val productCount = result?.products?.size ?: 0
            if (selectedProductIndex >= productCount) selectedProductIndex = 0
        }
    }

    val molarVolume = parsePositiveNumber(molarVolumeInput) ?: DEFAULT_MOLAR_VOLUME
    val molarVolumeError = molarVolumeInput.isNotBlank() && parsePositiveNumber(molarVolumeInput) == null
    val molarMassMap = remember(result) {
        val map = mutableMapOf<String, Double?>()
        val formulas = (result?.reactants ?: emptyList()) + (result?.products ?: emptyList())
        formulas.forEach { (formula, _) ->
            val res = calculateMolarMass(formula)
            map[formula] = if (res.errorRes == null) res.molarMass else null
        }
        map
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(stringResource(titleRes), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            IconButton(onClick = { showInfo = true }, modifier = Modifier.size(24.dp)) {
                Icon(Icons.Default.Info, null, tint = MaterialTheme.colorScheme.onSurface.copy(0.35f), modifier = Modifier.size(16.dp))
            }
        }

        OutlinedTextField(
            value = equation,
            onValueChange = { new ->
                val normalized = normalizeEquationField(new)
                val textChanged = normalized.text != equation.text
                equation = normalized
                if (textChanged) result = null
            },
            label = { Text(stringResource(R.string.ui_chemical_equation)) },
            placeholder = { Text(stringResource(R.string.ui_h2_o2_h2o), color = MaterialTheme.colorScheme.onSurface.copy(0.4f)) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            singleLine = true,
            visualTransformation = FormulaSubscriptTransformation,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = {
                focusManager.clearFocus()
                result = balanceReaction(equation.text.replace("⟶", "->").replace("→", "->"))
            }),
            trailingIcon = {
                if (equation.text.isNotBlank()) {
                    IconButton(onClick = { equation = TextFieldValue(""); result = null }) {
                        Icon(Icons.Default.Close, null, modifier = Modifier.size(18.dp))
                    }
                }
            }
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(stringResource(R.string.ui_insert_2),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(0.45f)
            )
            Row(
                modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf("+" to " + ", "⟶" to " ⟶ ", "(" to "(", ")" to ")").forEach { (label, insert) ->
                    Surface(
                        onClick = { equation = insertIntoField(equation, insert); result = null },
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(0.3f))
                    ) {
                        Text(
                            label,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = { equation = fieldValueAtEnd(swapEquationSides(equation.text)); result = null },
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(0.3f))
                ) {
                    Icon(
                        Icons.Default.SwapHoriz,
                        contentDescription = stringResource(R.string.ui_swap_sides),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp).size(14.dp)
                    )
                }
            }
        }

        Button(
            onClick = { focusManager.clearFocus(); result = balanceReaction(equation.text.replace("⟶", "->").replace("→", "->")) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            enabled = equation.text.isNotBlank()
        ) {
            Icon(Icons.Default.Calculate, null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.ui_balance_calculate))
        }

        OutlinedTextField(
            value = molarVolumeInput,
            onValueChange = { molarVolumeInput = it },
            label = { Text(stringResource(R.string.ui_gas_molar_volume_l_mol)) },
            placeholder = { Text(DEFAULT_MOLAR_VOLUME.toString(), color = MaterialTheme.colorScheme.onSurface.copy(0.4f)) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            singleLine = true,
            isError = molarVolumeError,
            supportingText = if (molarVolumeError) {{ Text(stringResource(R.string.ui_enter_a_valid_molar_volume_e_g_22)) }} else null
        )

        result?.let { res ->
            if (res.errorRes != null) {
                Card(shape = chemCardShape(12.dp), colors = CardDefaults.cardColors(containerColor = chemCardColor(MaterialTheme.colorScheme.errorContainer.copy(0.4f)))) {
                    Text(stringResource(res.errorRes, *res.errorArgs.toTypedArray()), modifier = Modifier.padding(14.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            } else {
                Card(
                    shape = chemCardShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = chemCardColor(MaterialTheme.colorScheme.surface))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(stringResource(R.string.ui_balanced_equation), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp, color = MaterialTheme.colorScheme.onSurface.copy(0.45f))

                        @OptIn(ExperimentalLayoutApi::class)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            res.reactants.forEachIndexed { i, (formula, coeff) ->
                                if (i > 0) {
                                    Text("+", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface.copy(0.5f), modifier = Modifier.align(Alignment.CenterVertically))
                                }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.primary.copy(0.08f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(0.25f))
                                ) {
                                    Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        if (coeff > 1) {
                                            Text("$coeff", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                                        }
                                        Text(toSubscriptFormula(formula), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace)
                                    }
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.outline.copy(0.1f),
                                modifier = Modifier.align(Alignment.CenterVertically)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = MaterialTheme.colorScheme.onSurface.copy(0.6f), modifier = Modifier.padding(6.dp).size(16.dp))
                            }

                            res.products.forEachIndexed { i, (formula, coeff) ->
                                if (i > 0) {
                                    Text("+", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface.copy(0.5f), modifier = Modifier.align(Alignment.CenterVertically))
                                }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.secondary.copy(0.08f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(0.25f))
                                ) {
                                    Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        if (coeff > 1) {
                                            Text("$coeff", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.secondary)
                                        }
                                        Text(toSubscriptFormula(formula), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace)
                                    }
                                }
                            }
                        }
                    }
                }

                if (showReactantInputs && reactantInputs.isNotEmpty()) {
                    Text(stringResource(R.string.ui_reactant_amounts), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp, color = MaterialTheme.colorScheme.onSurface.copy(0.45f))
                }

                val reactantMoles = reactantInputs.map { input ->
                    val molarMass = molarMassMap[input.formula]
                    input to computeMolesForInput(input, molarMass, molarVolume)
                }

                if (showReactantInputs) {
                    reactantInputs.forEachIndexed { index, input ->
                        val molarMass = molarMassMap[input.formula]
                        val info = reactantMoles.getOrNull(index)?.second
                        Card(
                            shape = chemCardShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = chemCardColor(MaterialTheme.colorScheme.surface))
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.primary.copy(0.1f),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(0.25f))
                                        ) {
                                            Text(
                                                if (input.coeff > 1) "${input.coeff} ${toSubscriptFormula(input.formula)}" else toSubscriptFormula(input.formula),
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                fontFamily = FontFamily.Monospace,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                    Text(
                                        molarMass?.let { "${formatNumber(it, 4)} g/mol" } ?: stringResource(R.string.ui_molar_mass_na),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface.copy(0.5f)
                                    )
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedTextField(
                                        value = if (input.unit == StoichUnit.MOLARITY) input.molarity else input.amount,
                                        onValueChange = { value ->
                                            val updated = if (input.unit == StoichUnit.MOLARITY) input.copy(molarity = value) else input.copy(amount = value)
                                            reactantInputs[index] = updated
                                        },
                                        label = { Text(if (input.unit == StoichUnit.MOLARITY) stringResource(R.string.ui_molarity_label) else stringResource(R.string.ui_amount_label)) },
                                        placeholder = { Text(stringResource(R.string.ui_e_g_2_5), color = MaterialTheme.colorScheme.onSurface.copy(0.4f)) },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp),
                                        singleLine = true
                                    )
                                    StoichUnitDropdown(
                                        unit = input.unit,
                                        onUnitChange = { newUnit ->
                                            val (newAmount, newMolarity, newVolume) = convertStoichFields(
                                                input.amount, input.molarity, input.volume,
                                                input.unit, newUnit, molarMass, molarVolume
                                            )
                                            reactantInputs[index] = input.copy(
                                                unit = newUnit,
                                                amount = newAmount,
                                                molarity = newMolarity,
                                                volume = newVolume
                                            )
                                        }
                                    )
                                }

                                if (input.unit == StoichUnit.MOLARITY) {
                                    OutlinedTextField(
                                        value = input.volume,
                                        onValueChange = { reactantInputs[index] = input.copy(volume = it) },
                                        label = { Text(stringResource(R.string.ui_volume_ml)) },
                                        placeholder = { Text(stringResource(R.string.ui_e_g_250), color = MaterialTheme.colorScheme.onSurface.copy(0.4f)) },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp),
                                        singleLine = true
                                    )
                                }

                                OutlinedTextField(
                                    value = input.purity,
                                    onValueChange = { reactantInputs[index] = input.copy(purity = it) },
                                    label = { Text(stringResource(R.string.ui_purity_optional)) },
                                    placeholder = { Text("100", color = MaterialTheme.colorScheme.onSurface.copy(0.4f)) },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    singleLine = true
                                )

                                when {
                                    info?.error != null -> {
                                        Text(stringResource(info.error!!), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                    }
                                    info?.moles != null -> {
                                        val note = if (info.purityApplied) " " + stringResource(R.string.ui_purity_applied) else ""
                                        Text(
                                            stringResource(R.string.ui_moles_available, formatNumber(info.moles)) + note,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface.copy(0.7f)
                                        )
                                    }
                                    else -> {
                                        Text(stringResource(R.string.ui_enter_an_amount_to_compute_moles), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface.copy(0.45f))
                                    }
                                }
                            }
                        }
                    }

                    if (reactantInputs.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                for (i in reactantInputs.indices) {
                                    reactantInputs[i] = reactantInputs[i].copy(amount = "", molarity = "", volume = "", purity = "")
                                }
                                actualAmount = ""
                                actualMolarity = ""
                                actualVolume = ""
                                desiredAmount = ""
                                desiredMolarity = ""
                                desiredVolume = ""
                            },
                            contentPadding = PaddingValues(horizontal = 0.dp)
                        ) {
                            Text(stringResource(R.string.ui_clear_all_amounts), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                val allReactantsReady = reactantMoles.isNotEmpty() && reactantMoles.all { it.second.moles != null && it.second.error == null }
                val limitingAnalysis = if (allReactantsReady) {
                    StoichiometryEngine.analyze(
                        reactants = res.reactants,
                        products = res.products,
                        reactantAmounts = reactantMoles.associate { (input, info) ->
                            input.formula to StoichiometryEngine.SpeciesAmount(
                                moles = info.moles!!,
                                grams = molarMassMap[input.formula]?.let { it * info.moles }
                            )
                        },
                        molarMasses = molarMassMap
                    )
                } else {
                    null
                }
                // Backwards-compatible view over the engine result for the yield/scaling sections.
                val limitingData = limitingAnalysis?.let { analysis ->
                    val limitingInput = reactantInputs.first { it.formula == analysis.limitingFormula }
                    val limitingInfo = reactantMoles.first { (input, _) -> input.formula == analysis.limitingFormula }.second
                    Triple(limitingInput to limitingInfo, analysis.extent, reactantInputs.first { it.formula == analysis.limitingFormula }.coeff)
                }

                if (showSummary) {
                    Card(
                        shape = chemCardShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = chemCardColor(MaterialTheme.colorScheme.surface))
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(stringResource(R.string.ui_stoichiometry_summary), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp, color = MaterialTheme.colorScheme.onSurface.copy(0.45f))

                            if (limitingAnalysis == null) {
                                Text(stringResource(R.string.ui_enter_valid_amounts_for_all_reactants_to_determine),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(0.6f)
                                )
                            } else {
                                val analysis = limitingAnalysis
                                val limitingFormula = analysis.limitingFormula

                                Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(stringResource(R.string.ui_limiting_reagent_label), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface.copy(0.5f))
                                        Text(toSubscriptFormula(limitingFormula), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace)
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text("${formatNumber(analysis.limitingMoles)} mol", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                                        if (analysis.limitingGrams != null) {
                                            Text("${formatNumber(analysis.limitingGrams, 3)} g", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface.copy(0.6f))
                                        }
                                    }
                                }

                                Text(stringResource(R.string.ui_reaction_extent, formatNumber(analysis.extent)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface.copy(0.65f))

                                if (analysis.atomEconomyPercent != null) {
                                    Text(
                                        stringResource(R.string.ui_atom_economy_label, formatNumber(analysis.atomEconomyPercent, 1)),
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }

                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(0.15f))
                                Text(stringResource(R.string.ui_reactant_amounts), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp, color = MaterialTheme.colorScheme.onSurface.copy(0.45f))

                                analysis.reactants.forEach { consumed ->
                                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                if (consumed.isLimiting) {
                                                    Surface(shape = RoundedCornerShape(5.dp), color = MaterialTheme.colorScheme.primary.copy(0.15f)) {
                                                        Text(
                                                            stringResource(R.string.ui_limiting_reagent_label),
                                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.primary
                                                        )
                                                    }
                                                }
                                                Text(toSubscriptFormula(consumed.formula), style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                                            }
                                            Text(
                                                stringResource(R.string.ui_consumption_label, formatNumber(consumed.consumedFraction * 100.0, 1)),
                                                style = MaterialTheme.typography.bodySmall,
                                                fontFamily = FontFamily.Monospace,
                                                color = if (consumed.isLimiting) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(0.6f)
                                            )
                                        }
                                        LinearProgressIndicator(
                                            progress = { consumed.consumedFraction.toFloat() },
                                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                            color = if (consumed.isLimiting) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                                        )
                                        Text(
                                            "${formatNumber(consumed.consumedMoles, 3)} → ${formatNumber(consumed.leftoverMoles, 3)} mol" +
                                                (consumed.leftoverGrams?.let { "  (${formatNumber(it, 2)} g left)" } ?: ""),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = FontFamily.Monospace,
                                            color = MaterialTheme.colorScheme.onSurface.copy(0.5f)
                                        )
                                    }
                                }

                                val limitingCoeff = res.reactants.first { it.first == analysis.limitingFormula }.second

                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(0.15f))
                                Text(stringResource(R.string.ui_mole_ratios_relative_to_limiting_reagent), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp, color = MaterialTheme.colorScheme.onSurface.copy(0.45f))

                                (res.reactants + res.products).forEach { (formula, coeff) ->
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(toSubscriptFormula(formula), style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                                        Text(ratioToString(coeff, limitingCoeff), style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.primary)
                                    }
                                }

                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(0.15f))
                                Text(stringResource(R.string.ui_theoretical_yield), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp, color = MaterialTheme.colorScheme.onSurface.copy(0.45f))

                                res.products.forEach { (formula, coeff) ->
                                    val moles = analysis.extent * coeff
                                    val mass = molarMassMap[formula]?.let { it * moles }
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(toSubscriptFormula(formula), style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text("${formatNumber(moles)} mol", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                                            Text(
                                                mass?.let { "${formatNumber(it, 3)} g" } ?: "g N/A",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurface.copy(0.6f)
                                            )
                                        }
                                    }
                                }

                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(0.15f))
                                TextButton(
                                    onClick = {
                                        haptics.action()
                                        clipboard.setPrimaryClip(
                                            android.content.ClipData.newPlainText(
                                                summaryLabel,
                                                buildStoichSummaryText(equation.text, res, analysis, molarMassMap)
                                            )
                                        )
                                        android.widget.Toast.makeText(
                                            context,
                                            context.getString(R.string.ui_copied_summary),
                                            android.widget.Toast.LENGTH_SHORT
                                        ).show()
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    contentPadding = PaddingValues(horizontal = 8.dp)
                                ) {
                                    Icon(Icons.Default.ContentCopy, null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.ui_copy_summary), style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }

                val products = res.products
                if (products.isNotEmpty() && (showYield || showScaling)) {
                    val sectionTitleRes = when {
                        showYield && showScaling -> R.string.ui_yield_scaling_section
                        showYield -> R.string.ui_percent_yield_section
                        else -> R.string.ui_scaling_section
                    }
                    Card(
                        shape = chemCardShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = chemCardColor(MaterialTheme.colorScheme.surface))
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(stringResource(sectionTitleRes), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp, color = MaterialTheme.colorScheme.onSurface.copy(0.45f))

                            var productMenuExpanded by remember { mutableStateOf(false) }
                            val selectedProduct = products.getOrNull(selectedProductIndex) ?: products.first()
                            Box {
                                Surface(
                                    onClick = { productMenuExpanded = true },
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(0.25f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(stringResource(R.string.ui_target_product), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface.copy(0.6f))
                                        Text(toSubscriptFormula(selectedProduct.first), style = MaterialTheme.typography.labelMedium, fontFamily = FontFamily.Monospace)
                                        Icon(Icons.Default.KeyboardArrowDown, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurface.copy(0.6f))
                                    }
                                }
                                SettingsDropdownMenu(expanded = productMenuExpanded, onDismissRequest = { productMenuExpanded = false }) {
                                    products.forEachIndexed { idx, (formula, _) ->
                                        DropdownMenuItem(
                                            text = { Text(toSubscriptFormula(formula), fontFamily = FontFamily.Monospace) },
                                            onClick = {
                                                selectedProductIndex = idx
                                                productMenuExpanded = false
                                            }
                                        )
                                    }
                                }
                            }

                            if (showYield) {
                                Text(stringResource(R.string.ui_actual_yield_optional), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface.copy(0.6f))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedTextField(
                                        value = if (actualUnit == StoichUnit.MOLARITY) actualMolarity else actualAmount,
                                        onValueChange = { value ->
                                            if (actualUnit == StoichUnit.MOLARITY) actualMolarity = value else actualAmount = value
                                        },
                                        label = { Text(if (actualUnit == StoichUnit.MOLARITY) stringResource(R.string.ui_molarity_label) else stringResource(R.string.ui_amount_label)) },
                                        placeholder = { Text(stringResource(R.string.ui_e_g_1_25), color = MaterialTheme.colorScheme.onSurface.copy(0.4f)) },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp),
                                        singleLine = true
                                    )
                                    StoichUnitDropdown(
                                        unit = actualUnit,
                                        onUnitChange = { newUnit ->
                                            val (newAmount, newMolarity, newVolume) = convertStoichFields(
                                                actualAmount, actualMolarity, actualVolume,
                                                actualUnit, newUnit,
                                                molarMassMap[selectedProduct.first], molarVolume
                                            )
                                            actualAmount = newAmount
                                            actualMolarity = newMolarity
                                            actualVolume = newVolume
                                            actualUnit = newUnit
                                        }
                                    )
                                }

                                if (actualUnit == StoichUnit.MOLARITY) {
                                    OutlinedTextField(
                                        value = actualVolume,
                                        onValueChange = { actualVolume = it },
                                        label = { Text(stringResource(R.string.ui_volume_ml)) },
                                        placeholder = { Text(stringResource(R.string.ui_e_g_100), color = MaterialTheme.colorScheme.onSurface.copy(0.4f)) },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp),
                                        singleLine = true
                                    )
                                }

                                val theoreticalMoles = if (limitingData != null) {
                                    val extent = limitingData.second
                                    extent * selectedProduct.second
                                } else null
                                val actualInfo = computeMolesForInput(
                                    StoichReactantInput(
                                        formula = selectedProduct.first,
                                        coeff = 1,
                                        amount = actualAmount,
                                        unit = actualUnit,
                                        molarity = actualMolarity,
                                        volume = actualVolume
                                    ),
                                    molarMassMap[selectedProduct.first],
                                    molarVolume
                                )
                                val actualProvided = if (actualUnit == StoichUnit.MOLARITY) {
                                    actualMolarity.isNotBlank() || actualVolume.isNotBlank()
                                } else {
                                    actualAmount.isNotBlank()
                                }

                                if (theoreticalMoles != null && actualInfo.moles != null && actualInfo.error == null) {
                                    val percentYield = (actualInfo.moles / theoreticalMoles) * 100.0
                                    Text(
                                        stringResource(R.string.ui_percent_yield_value, formatNumber(percentYield, 2)),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (percentYield >= 100.0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(0.75f)
                                    )
                                } else if (actualInfo.error != null) {
                                    Text(stringResource(actualInfo.error!!), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                } else if (actualProvided && limitingData == null) {
                                    Text(stringResource(R.string.ui_need_limiting_reagent_to_compute_percent_yield), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface.copy(0.55f))
                                }
                            }

                            if (showYield && showScaling) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(0.15f))
                            }

                            if (showScaling) {
                                Text(stringResource(R.string.ui_desired_product_amount), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface.copy(0.6f))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedTextField(
                                        value = if (desiredUnit == StoichUnit.MOLARITY) desiredMolarity else desiredAmount,
                                        onValueChange = { value ->
                                            if (desiredUnit == StoichUnit.MOLARITY) desiredMolarity = value else desiredAmount = value
                                        },
                                        label = { Text(if (desiredUnit == StoichUnit.MOLARITY) stringResource(R.string.ui_molarity_label) else stringResource(R.string.ui_amount_label)) },
                                        placeholder = { Text(stringResource(R.string.ui_e_g_5_0), color = MaterialTheme.colorScheme.onSurface.copy(0.4f)) },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp),
                                        singleLine = true
                                    )
                                    StoichUnitDropdown(
                                        unit = desiredUnit,
                                        onUnitChange = { newUnit ->
                                            val (newAmount, newMolarity, newVolume) = convertStoichFields(
                                                desiredAmount, desiredMolarity, desiredVolume,
                                                desiredUnit, newUnit,
                                                molarMassMap[selectedProduct.first], molarVolume
                                            )
                                            desiredAmount = newAmount
                                            desiredMolarity = newMolarity
                                            desiredVolume = newVolume
                                            desiredUnit = newUnit
                                        }
                                    )
                                }

                                if (desiredUnit == StoichUnit.MOLARITY) {
                                    OutlinedTextField(
                                        value = desiredVolume,
                                        onValueChange = { desiredVolume = it },
                                        label = { Text(stringResource(R.string.ui_volume_ml)) },
                                        placeholder = { Text(stringResource(R.string.ui_e_g_500), color = MaterialTheme.colorScheme.onSurface.copy(0.4f)) },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp),
                                        singleLine = true
                                    )
                                }

                                val desiredInfo = computeMolesForInput(
                                    StoichReactantInput(
                                        formula = selectedProduct.first,
                                        coeff = 1,
                                        amount = desiredAmount,
                                        unit = desiredUnit,
                                        molarity = desiredMolarity,
                                        volume = desiredVolume
                                    ),
                                    molarMassMap[selectedProduct.first],
                                    molarVolume
                                )

                                if (desiredInfo.moles != null && desiredInfo.error == null) {
                                    val extent = desiredInfo.moles / selectedProduct.second
                                    Text(stringResource(R.string.ui_required_reactants_theoretical), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface.copy(0.6f))
                                    res.reactants.forEach { (formula, coeff) ->
                                        val reqMoles = extent * coeff
                                        val reqMass = molarMassMap[formula]?.let { it * reqMoles }
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(toSubscriptFormula(formula), style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                                            Column(horizontalAlignment = Alignment.End) {
                                                Text("${formatNumber(reqMoles)} mol", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                                                Text(
                                                    reqMass?.let { "${formatNumber(it, 3)} g" } ?: "g N/A",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurface.copy(0.6f)
                                                )
                                            }
                                        }
                                    }
                                } else if (desiredInfo.error != null) {
                                    Text(stringResource(desiredInfo.error!!), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }

        Text(stringResource(R.string.ui_examples), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp, color = MaterialTheme.colorScheme.onSurface.copy(0.4f))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            examples.forEach { ex ->
                Surface(
                    onClick = {
                        equation = fieldValueAtEnd(ex)
                        result = null
                        // Prefill balanced reactant amounts from the example so the
                        // summary fills in as soon as the user taps Balance.
                        examplePrefill = exampleAmounts[ex]
                    },
                    shape = RoundedCornerShape(10.dp),
                    color = if (equation.text == ex) MaterialTheme.colorScheme.primary.copy(0.1f) else MaterialTheme.colorScheme.surfaceVariant.copy(0.5f),
                    border = if (equation.text == ex) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(0.4f)) else null
                ) {
                    Text(
                        reactionToDisplay(ex),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = if (equation.text == ex) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(0.7f)
                    )
                }
            }
        }
    }
}
