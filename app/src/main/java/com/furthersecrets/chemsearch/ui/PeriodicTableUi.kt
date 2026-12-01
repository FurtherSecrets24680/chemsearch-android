package com.furthersecrets.chemsearch.ui

import androidx.annotation.StringRes
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.furthersecrets.chemsearch.R
import com.furthersecrets.chemsearch.data.ApiClient
import com.furthersecrets.chemsearch.data.CHEMSEARCH_USER_AGENT
import com.furthersecrets.chemsearch.data.ElementCategory
import com.furthersecrets.chemsearch.data.PeriodicElement
import com.furthersecrets.chemsearch.data.PeriodicTableElements
import com.furthersecrets.chemsearch.data.PeriodicTrendMetric
import com.furthersecrets.chemsearch.data.TemperatureUnit
import com.furthersecrets.chemsearch.data.formatTemperatureFromKelvin
import com.furthersecrets.chemsearch.data.PeriodicTrendPoint
import com.furthersecrets.chemsearch.data.periodicTrendPoints
import com.furthersecrets.chemsearch.data.periodicTrendSummary
import com.furthersecrets.chemsearch.data.unitLabel
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URLEncoder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import java.util.Locale

@Composable
fun PeriodicTableLibraryScreen(
    modifier: Modifier = Modifier,
    /** Lets the host hide its own section header while an element page is open. */
    onDetailPageChange: (Boolean) -> Unit = {}
) {
    var query by remember { mutableStateOf("") }
    var selectedElement by remember { mutableStateOf<PeriodicElement?>(null) }
    var fullDetailElement by remember { mutableStateOf<PeriodicElement?>(null) }
    var showTrends by remember { mutableStateOf(false) }
    var categoryFilter by remember { mutableStateOf<ElementCategory?>(null) }
    val normalizedQuery = query.trim().lowercase(Locale.US)
    val matchingElements = remember(normalizedQuery) {
        if (normalizedQuery.isBlank()) {
            PeriodicTableElements
        } else {
            PeriodicTableElements.filter {
                it.symbol.lowercase(Locale.US).contains(normalizedQuery) ||
                    it.pubChemName.lowercase(Locale.US).contains(normalizedQuery) ||
                    it.groupBlock.lowercase(Locale.US).contains(normalizedQuery) ||
                    it.atomicNumber.toString() == normalizedQuery
            }
        }
    }

    // The element page carries its own back row and title, so the host's
    // section header would otherwise stack a second back affordance above it.
    LaunchedEffect(fullDetailElement != null) {
        onDetailPageChange(fullDetailElement != null)
    }

    fullDetailElement?.let { element ->
        ElementFullDetailPage(
            element = element,
            onBack = { fullDetailElement = null },
            modifier = modifier
        )
        return
    }

    selectedElement?.let { element ->
        ElementDetailDialog(
            element = element,
            temperatureUnit = LocalTemperatureUnit.current,
            onDismiss = { selectedElement = null },
            onOpenDetails = {
                selectedElement = null
                fullDetailElement = element
            }
        )
    }

    Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            leadingIcon = {
                Icon(Icons.Default.Search, contentDescription = null)
            },
            placeholder = {
                Text(stringResource(R.string.ui_search_elements), color = MaterialTheme.colorScheme.onSurface.copy(0.34f))
            },
            singleLine = true,
            shape = RoundedCornerShape(18.dp)
        )

        if (normalizedQuery.isBlank()) {
            PeriodicModeToggle(
                showTrends = showTrends,
                onShowTrendsChange = { showTrends = it }
            )
            if (showTrends) {
                PeriodicTrendsPanel(onElementClick = { selectedElement = it })
            } else {
                PeriodicTableGrid(
                    filterCategory = categoryFilter,
                    onElementClick = { selectedElement = it }
                )
                PeriodicLegend(
                    selectedCategory = categoryFilter,
                    onSelectCategory = { selected ->
                        categoryFilter = if (categoryFilter == selected) null else selected
                    }
                )
            }
        } else {
            Text(
                pluralStringResource(R.plurals.ui_element_count, matchingElements.size),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(0.5f)
            )
            matchingElements.forEach { element ->
                PeriodicElementListCard(
                    element = element,
                    onClick = { selectedElement = element }
                )
            }
        }
    }
}

@Composable
private fun PeriodicTableGrid(
    filterCategory: ElementCategory?,
    onElementClick: (PeriodicElement) -> Unit
) {
    val horizontalScroll = rememberScrollState()
    val tileSize = 56.dp
    val rowLabelWidth = 82.dp
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(horizontalScroll),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.width(rowLabelWidth))
            (1..18).forEach { group ->
                Box(Modifier.size(tileSize, 22.dp), contentAlignment = Alignment.Center) {
                    Text(
                        group.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(0.44f),
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
        (1..9).forEach { row ->
            if (row == 8) {
                Spacer(Modifier.height(10.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                PeriodicRowLabel(row = row, modifier = Modifier.width(rowLabelWidth).height(tileSize))
                (1..18).forEach { column ->
                    val element = PeriodicTableElements.firstOrNull {
                        it.tableRow == row && it.tableColumn == column
                    }
                    if (element == null) {
                        Spacer(Modifier.size(tileSize))
                    } else {
                        PeriodicElementTile(
                            element = element,
                            dimmed = filterCategory != null && element.category != filterCategory,
                            modifier = Modifier.size(tileSize),
                            onClick = { onElementClick(element) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PeriodicModeToggle(
    showTrends: Boolean,
    onShowTrendsChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PeriodicModeButton(
            label = stringResource(R.string.ui_table),
            icon = ChemAppIcons.Atom,
            selected = !showTrends,
            onClick = { onShowTrendsChange(false) }
        )
        PeriodicModeButton(
            label = stringResource(R.string.ui_trends),
            icon = ChemAppIcons.Trend,
            selected = showTrends,
            onClick = { onShowTrendsChange(true) }
        )
    }
}

@Composable
private fun PeriodicModeButton(
    label: String,
    icon: ChemIconSpec,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = if (selected) MaterialTheme.colorScheme.primary.copy(0.16f) else Color.Transparent
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ChemIcon(
                icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(0.58f),
                modifier = Modifier.size(16.dp)
            )
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(0.62f),
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun PeriodicTrendsPanel(
    onElementClick: (PeriodicElement) -> Unit
) {
    var selectedMetric by remember { mutableStateOf(PeriodicTrendMetric.ELECTRONEGATIVITY) }
    val unit = LocalTemperatureUnit.current
    val points = remember(selectedMetric) { periodicTrendPoints(PeriodicTableElements, selectedMetric) }
    val pointsBySymbol = remember(points) { points.associateBy { it.element.symbol } }
    val summary = remember(selectedMetric, unit) { periodicTrendSummary(PeriodicTableElements, selectedMetric, unit) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.ui_compare_listed_element_properties_across_the_whole_table),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface.copy(0.55f)
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PeriodicTrendMetric.entries.forEach { metric ->
                PeriodicTrendMetricChip(
                    metric = metric,
                    selected = metric == selectedMetric,
                    onClick = { selectedMetric = metric }
                )
            }
        }
        PeriodicTrendSummaryCard(summary = summary)
        PeriodicTrendScaleLegend(metric = selectedMetric, points = points)
        PeriodicTopElementsStrip(metric = selectedMetric, points = points, onElementClick = onElementClick)
        PeriodicTrendHeatmap(
            metric = selectedMetric,
            pointsBySymbol = pointsBySymbol,
            onElementClick = onElementClick
        )
    }
}

/** Cool-to-warm scale used by the trends heatmap and its legend. */
private val TrendScaleLow = Color(0xFF5C7CFA)
private val TrendScaleHigh = Color(0xFFF76707)

/** Gradient color-scale bar with the actual min/max holders labelled underneath. */
@Composable
private fun PeriodicTrendScaleLegend(
    metric: PeriodicTrendMetric,
    points: List<PeriodicTrendPoint>
) {
    if (points.isEmpty()) return
    val unit = LocalTemperatureUnit.current
    val minPoint = points.minBy { it.value }
    val maxPoint = points.maxBy { it.value }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .background(
                    androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(TrendScaleLow, TrendScaleHigh)),
                    RoundedCornerShape(6.dp)
                )
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                "\u25B2 ${minPoint.element.symbol} ${minPoint.valueLabel.formatTrendValue(metric, unit)}",
                style = MaterialTheme.typography.labelSmall,
                color = TrendScaleLow,
                fontWeight = FontWeight.Bold
            )
            Text(
                "${maxPoint.element.symbol} ${maxPoint.valueLabel.formatTrendValue(metric, unit)} \u25BC",
                style = MaterialTheme.typography.labelSmall,
                color = TrendScaleHigh,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

/** Appends the unit suffix, converting kelvin values when the metric is a temperature. */
private fun String.formatTrendValue(metric: PeriodicTrendMetric, unit: TemperatureUnit): String =
    if (metric == PeriodicTrendMetric.MELTING_POINT || metric == PeriodicTrendMetric.BOILING_POINT) {
        toDoubleOrNull()?.let { unit.formatTemperatureFromKelvin(it) } ?: this
    } else {
        "$this${metric.unitLabel()}"
    }

/** The five highest-scoring elements for the active metric, tap to open. */
@Composable
private fun PeriodicTopElementsStrip(
    metric: PeriodicTrendMetric,
    points: List<PeriodicTrendPoint>,
    onElementClick: (PeriodicElement) -> Unit
) {
    if (points.isEmpty()) return
    val unit = LocalTemperatureUnit.current
    val top = points.sortedByDescending { it.value }.take(5)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        Text(
            stringResource(R.string.ui_trend_top_elements),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface.copy(0.5f),
            fontWeight = FontWeight.SemiBold
        )
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            top.forEachIndexed { index, point ->
                Surface(
                    onClick = { onElementClick(point.element) },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(0.18f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            "${index + 1}.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            point.element.symbol,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Black
                        )
                        Text(
                            point.valueLabel.formatTrendValue(metric, unit),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(0.6f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PeriodicTrendMetricChip(
    metric: PeriodicTrendMetric,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = if (selected) MaterialTheme.colorScheme.primary.copy(0.14f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary.copy(0.42f) else MaterialTheme.colorScheme.outline.copy(0.18f)
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                stringResource(metric.shortLabelRes),
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(0.68f),
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun PeriodicTrendSummaryCard(
    summary: com.furthersecrets.chemsearch.data.PeriodicTrendSummary
) {
    ChemCardSurfaceStatic(accent = MaterialTheme.colorScheme.primary) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ChemIcon(
                    ChemAppIcons.Trend,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(stringResource(summary.metric.labelRes), fontWeight = FontWeight.Bold)
                    Text(
                        stringResource(summary.metric.descriptionRes),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(0.55f)
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                PeriodicTrendFact(stringResource(R.string.ui_lowest), summary.lowest ?: stringResource(R.string.ui_not_listed), Modifier.weight(1f))
                PeriodicTrendFact(stringResource(R.string.ui_highest), summary.highest ?: stringResource(R.string.ui_not_listed), Modifier.weight(1f))
            }
            Text(
                if (summary.totalElements == 0) stringResource(R.string.ui_no_listed_values)
                else stringResource(R.string.ui_trend_summary_footer, summary.totalElements, summary.rangeLabel.orEmpty()),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(0.46f)
            )
        }
    }
}

@Composable
private fun PeriodicTrendFact(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.primary.copy(0.08f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(0.13f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
            Text(
                value,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PeriodicTrendHeatmap(
    metric: PeriodicTrendMetric,
    pointsBySymbol: Map<String, PeriodicTrendPoint>,
    onElementClick: (PeriodicElement) -> Unit
) {
    val horizontalScroll = rememberScrollState()
    val tileSize = 58.dp
    val rowLabelWidth = 82.dp
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(horizontalScroll),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.width(rowLabelWidth))
            (1..18).forEach { group ->
                Box(Modifier.size(tileSize, 22.dp), contentAlignment = Alignment.Center) {
                    Text(
                        group.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(0.42f),
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
        (1..9).forEach { row ->
            if (row == 8) Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                PeriodicRowLabel(row = row, modifier = Modifier.width(rowLabelWidth).height(tileSize))
                (1..18).forEach { column ->
                    val element = PeriodicTableElements.firstOrNull {
                        it.tableRow == row && it.tableColumn == column
                    }
                    if (element == null) {
                        Spacer(Modifier.size(tileSize))
                    } else {
                        PeriodicTrendTile(
                            element = element,
                            point = pointsBySymbol[element.symbol],
                            metric = metric,
                            modifier = Modifier.size(tileSize),
                            onClick = { onElementClick(element) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PeriodicTrendTile(
    element: PeriodicElement,
    point: PeriodicTrendPoint?,
    metric: PeriodicTrendMetric,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val unit = LocalTemperatureUnit.current
    val baseColor = point?.let { androidx.compose.ui.graphics.lerp(TrendScaleLow, TrendScaleHigh, it.normalized) }
        ?: MaterialTheme.colorScheme.primary
    val fillAlpha = point?.let { 0.14f + (it.normalized * 0.36f) } ?: 0.04f
    val borderAlpha = point?.let { 0.24f + (it.normalized * 0.46f) } ?: 0.12f
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = baseColor.copy(alpha = fillAlpha),
        border = BorderStroke(1.dp, baseColor.copy(alpha = borderAlpha))
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(4.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    element.atomicNumber.toString(),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                    color = MaterialTheme.colorScheme.onSurface.copy(0.46f),
                    maxLines = 1
                )
                Text(
                    stringResource(metric.shortLabelRes),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 7.sp),
                    color = baseColor.copy(alpha = if (point == null) 0.38f else 0.76f),
                    maxLines = 1
                )
            }
            Text(
                element.symbol,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Black,
                color = if (point == null) MaterialTheme.colorScheme.onSurface.copy(0.42f) else baseColor,
                maxLines = 1
            )
            Text(
                point?.let { it.valueLabel.formatTrendValue(metric, unit) } ?: stringResource(R.string.ui_na),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 7.sp),
                color = MaterialTheme.colorScheme.onSurface.copy(if (point == null) 0.34f else 0.58f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PeriodicRowLabel(row: Int, modifier: Modifier = Modifier) {
    val label = when (row) {
        in 1..7 -> stringResource(R.string.ui_period_s, row)
        8 -> stringResource(R.string.ui_lanthanides)
        9 -> stringResource(R.string.ui_actinides)
        else -> ""
    }
    Box(modifier = modifier, contentAlignment = Alignment.CenterEnd) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface.copy(0.48f),
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            textAlign = TextAlign.End,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PeriodicElementTile(
    element: PeriodicElement,
    modifier: Modifier = Modifier,
    dimmed: Boolean = false,
    onClick: () -> Unit
) {
    val color = periodicCategoryColor(element.category)
    val isLightTheme = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val contentColor = if (isLightTheme) color.darkenForLightMode() else color
    val dimFactor = if (dimmed) 0.28f else 1f
    Surface(
        onClick = onClick,
        modifier = modifier.alpha(dimFactor),
        shape = RoundedCornerShape(10.dp),
        color = color.copy(alpha = (if (isLightTheme) 0.3f else 0.18f) * dimFactor),
        border = BorderStroke(1.25.dp, contentColor.copy(alpha = (if (isLightTheme) 0.95f else 0.85f) * dimFactor))
    ) {
        Column(
            modifier = Modifier.padding(4.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    element.atomicNumber.toString(),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = MaterialTheme.colorScheme.onSurface.copy(0.46f),
                    maxLines = 1
                )
                Text(
                    element.group.toString(),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                    color = contentColor.copy(alpha = if (isLightTheme) 0.9f else 0.78f),
                    maxLines = 1
                )
            }
            Text(
                element.symbol,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Black,
                color = contentColor,
                maxLines = 1
            )
            Text(
                element.atomicWeightLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                color = MaterialTheme.colorScheme.onSurface.copy(0.45f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PeriodicElementListCard(
    element: PeriodicElement,
    onClick: () -> Unit
) {
    val color = periodicCategoryColor(element.category)
    val isLightTheme = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val contentColor = if (isLightTheme) color.darkenForLightMode() else color
    ChemCardSurface(
        onClick = onClick,
        accent = contentColor
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(color.copy(alpha = if (isLightTheme) 0.18f else 0.12f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(element.symbol, fontWeight = FontWeight.Black, color = contentColor)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(element.pubChemName, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${element.groupBlock} | Atomic mass ${element.atomicWeightLabel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(0.52f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                element.atomicNumber.toString(),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun ElementDetailDialog(
    element: PeriodicElement,
    temperatureUnit: TemperatureUnit = TemperatureUnit.KELVIN,
    onDismiss: () -> Unit,
    onOpenDetails: () -> Unit
) {
    val color = chemAdaptiveAccent(periodicCategoryColor(element.category))
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = color.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, color.copy(alpha = 0.5f)),
                        modifier = Modifier.size(58.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                element.symbol,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Black,
                                color = color
                            )
                        }
                    }
                    Column {
                        Text(element.pubChemName, fontWeight = FontWeight.Bold)
                        Text(
                            "Atomic number ${element.atomicNumber}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(0.55f)
                        )
                    }
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.ui_close))
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 260.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ElementFactList(
                    facts = listOf(
                        ElementFactItem(R.string.ui_element_type, element.groupBlock),
                        ElementFactItem(R.string.ui_atomic_mass, withUnit(element.atomicWeightLabel, "u")),
                        ElementFactItem(R.string.ui_group_period, stringResource(R.string.ui_group_period_s, element.group, element.period)),
                        ElementFactItem(R.string.ui_standard_state, element.standardState),
                        ElementFactItem(R.string.ui_melting_point, formatTemperatureValue(element.meltingPoint, temperatureUnit)),
                        ElementFactItem(R.string.ui_boiling_point, formatTemperatureValue(element.boilingPoint, temperatureUnit)),
                        ElementFactItem(R.string.ui_electron_configuration, toElectronConfigurationDisplay(element.electronConfiguration, stringResource(R.string.ui_not_listed))),
                        ElementFactItem(R.string.ui_oxidation_states_label, element.commonOxidationStates),
                        ElementFactItem(R.string.ui_melting_point, formatTemperatureValue(element.meltingPoint, temperatureUnit)),
                        ElementFactItem(R.string.ui_boiling_point, formatTemperatureValue(element.boilingPoint, temperatureUnit))
                    )
                )
            }
        },
        confirmButton = {
            Button(onClick = onOpenDetails, shape = RoundedCornerShape(12.dp)) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.ui_full_details))
            }
        },
        containerColor = MaterialTheme.colorScheme.surface
    )
}

@Composable
private fun ElementFullDetailPage(
    element: PeriodicElement,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val color = chemAdaptiveAccent(periodicCategoryColor(element.category))
    val fallbackDescription = remember(element.atomicNumber) { element.referenceDescriptionState() }
    var descriptionState by remember(element.atomicNumber) {
        mutableStateOf(fallbackDescription)
    }

    LaunchedEffect(element.atomicNumber) {
        val loadedDescription = loadElementDescription(element)
        descriptionState = if (loadedDescription is ElementDescriptionState.Ready) {
            loadedDescription
        } else if (fallbackDescription is ElementDescriptionState.Ready) {
            fallbackDescription
        } else {
            loadedDescription
        }
    }

    Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(42.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.ui_back))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(element.pubChemName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)
                Text(
                    "${element.symbol} · Atomic number ${element.atomicNumber}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(0.55f)
                )
            }
        }

        ElementHeroCard(element = element, color = color, descriptionState = descriptionState)
        ElementMediaCard(element = element, color = color)
        ElectronShellCard(element = element, color = color)
        ElementPhysicalPropertiesCard(element = element, color = color)
        ElementAllFactsCard(element = element, color = color)
        ElementSpectralLinesCard(element = element, color = color)
        ElementSourceCard(element = element, descriptionState = descriptionState)
    }
}

@Composable
private fun ElementHeroCard(
    element: PeriodicElement,
    color: Color,
    descriptionState: ElementDescriptionState
) {
    val uriHandler = LocalUriHandler.current
    ChemCardSurfaceStatic(accent = color) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = color.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, color.copy(alpha = 0.5f)),
                    modifier = Modifier.size(78.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            element.symbol,
                            style = MaterialTheme.typography.headlineMedium,
                            color = color,
                            fontWeight = FontWeight.Black
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(element.pubChemName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)
                    Text(
                        element.groupBlock,
                        style = MaterialTheme.typography.bodyMedium,
                        color = color,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        stringResource(R.string.ui_group_period_state_s, element.group, element.period, element.standardState),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(0.56f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    CardInfoIcon(info = periodicDetailCardInfo(R.string.ui_element_overview))
                    if (descriptionState is ElementDescriptionState.Ready) {
                        Surface(
                            onClick = { uriHandler.openUri(descriptionState.url) },
                            modifier = Modifier.size(38.dp),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.34f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f))
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Image(
                                    painter = painterResource(R.drawable.icons8_wikipedia_logo),
                                    contentDescription = stringResource(R.string.ui_open_wikipedia_page),
                                    modifier = Modifier.size(22.dp),
                                    colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.82f))
                                )
                            }
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                ElementStatChip(stringResource(R.string.ui_mass), withUnit(element.atomicWeightLabel, "u"), modifier = Modifier.weight(1f))
                ElementStatChip(stringResource(R.string.ui_state), element.standardState, modifier = Modifier.weight(1f))
                ElementStatChip(stringResource(R.string.ui_found), element.yearDiscovered, modifier = Modifier.weight(1f))
            }

            Text(
                when (descriptionState) {
                    ElementDescriptionState.Loading -> stringResource(R.string.ui_loading_wikipedia_description)
                    ElementDescriptionState.Missing -> stringResource(R.string.ui_no_wikipedia_summary_available)
                    is ElementDescriptionState.Error -> stringResource(R.string.ui_wikipedia_description_could_not_be_loaded)
                    is ElementDescriptionState.Ready -> descriptionState.extract
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(0.76f)
            )
        }
    }
}

@Composable
private fun ElementStatChip(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.18f))
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            Text(
                value.ifMissing(stringResource(R.string.ui_unknown)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(0.74f),
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ElementMediaCard(element: PeriodicElement, color: Color) {
    val extra = element.extraProperties ?: return
    val imageUrl = extra.imageUrl.takeIf { it.isNotBlank() }?.let(::directWikipediaFileImageUrl)
    if (imageUrl == null) return

    DetailCard(titleRes = R.string.ui_element_images, accent = color) {
        ElementRemoteImage(
            url = imageUrl,
            contentDescription = extra.imageTitle.ifBlank { stringResource(R.string.ui_element_image_desc, element.pubChemName) },
            heightDp = 190,
            contentScale = ContentScale.Fit
        )
        if (extra.imageTitle.isNotBlank() && !extra.imageTitle.equals("No Image Found", ignoreCase = true)) {
            Text(
                extra.imageTitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(0.7f),
                fontWeight = FontWeight.SemiBold
            )
        }
        if (extra.imageAttribution.isNotBlank()) {
            Text(
                extra.imageAttribution,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(0.48f)
            )
        }
    }
}

@Composable
private fun ElementSpectralLinesCard(element: PeriodicElement, color: Color) {
    val spectralImage = element.spectralImagePageUrl()?.let(::directWikipediaFileImageUrl) ?: return

    DetailCard(titleRes = R.string.ui_spectral_lines, accent = color) {
        ElementRemoteImage(
            url = spectralImage,
            contentDescription = stringResource(R.string.ui_spectral_lines_of_s, element.pubChemName),
            heightDp = 118,
            contentScale = ContentScale.Fit
        )
    }
}

@Composable
private fun ElementRemoteImage(
    url: String,
    contentDescription: String,
    heightDp: Int,
    contentScale: ContentScale
) {
    val context = LocalContext.current
    var failed by remember(url) { mutableStateOf(false) }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.18f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(heightDp.dp)
                .padding(8.dp),
            contentAlignment = Alignment.Center
        ) {
            if (failed) {
                Text(stringResource(R.string.ui_image_unavailable),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(0.52f),
                    fontWeight = FontWeight.SemiBold
                )
            }
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(url)
                    .setHeader("User-Agent", CHEMSEARCH_USER_AGENT)
                    .crossfade(true)
                    .build(),
                contentDescription = contentDescription,
                modifier = Modifier.fillMaxWidth().height(heightDp.dp),
                contentScale = contentScale,
                onSuccess = { failed = false },
                onError = { failed = true }
            )
        }
    }
}

@Composable
private fun ElectronShellCard(element: PeriodicElement, color: Color) {
    val shells = remember(element.atomicNumber, element.electronConfiguration) {
        electronShellCounts(element)
    }
    var showFullConfiguration by remember(element.atomicNumber) { mutableStateOf(false) }
    DetailCard(titleRes = R.string.ui_electron_shells, accent = color) {
        ElectronShellDiagram(shells = shells, color = color)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            shells.forEachIndexed { index, count ->
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = color.copy(alpha = 0.1f),
                    border = BorderStroke(1.dp, color.copy(alpha = 0.26f))
                ) {
                    Text(
                        "${shellLabels.getOrElse(index) { stringResource(R.string.ui_shell_n, index + 1) }} $count",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(0.76f),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
        ElementFactList(
            facts = listOf(
                ElementFactItem(R.string.ui_electronic_configuration, electronConfigurationText(element, showFull = showFullConfiguration, notListedLabel = stringResource(R.string.ui_not_listed)))
            )
        )
        Text(
            text = if (showFullConfiguration) stringResource(R.string.ui_show_short_configuration) else stringResource(R.string.ui_show_full_configuration),
            modifier = Modifier
                .padding(top = 2.dp)
                .clickable { showFullConfiguration = !showFullConfiguration },
            style = MaterialTheme.typography.labelSmall.copy(fontSize = periodicFullConfigurationToggleTextSizeSp.sp),
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = periodicFullConfigurationToggleContentAlpha),
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun ElectronShellDiagram(shells: List<Int>, color: Color) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    val surface = MaterialTheme.colorScheme.surface
    val reduceMotion = LocalReduceMotion.current
    val shellPhaseState: State<Float> = if (reduceMotion) {
        remember { mutableStateOf(0f) }
    } else {
        rememberInfiniteTransition(label = "electron-shell-rotation").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 48000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "electron-shell-phase"
        )
    }
    val shellPhase by shellPhaseState
    Canvas(
        modifier = Modifier.fillMaxWidth().height(250.dp)
    ) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val maxRadius = min(size.width, size.height) / 2f - 18.dp.toPx()
        val nucleusRadius = 18.dp.toPx()
        val orbitRadii = electronShellOrbitRadii(
            shellCount = shells.size,
            maxRadius = maxRadius,
            nucleusRadius = nucleusRadius,
            minimumNucleusGap = 12.dp.toPx()
        )

        drawCircle(color = color.copy(alpha = 0.16f), radius = nucleusRadius, center = center)
        drawCircle(color = color.copy(alpha = 0.6f), radius = nucleusRadius, center = center, style = Stroke(1.5.dp.toPx()))

        shells.forEachIndexed { shellIndex, electrons ->
            val radius = orbitRadii.getOrElse(shellIndex) { maxRadius }
            drawCircle(
                color = onSurface.copy(alpha = 0.14f),
                radius = radius,
                center = center,
                style = Stroke(width = 1.4.dp.toPx())
            )
            val electronRadius = 3.4.dp.toPx()
            val shellRevolutions = (shells.size - shellIndex).coerceAtLeast(1).toDouble()
            val shellDirection = if (shellIndex % 2 == 0) 1.0 else -1.0
            val rotationRadians = (shellIndex * 23.0 + shellPhase * 360.0 * shellRevolutions * shellDirection) * PI / 180.0
            repeat(electrons.coerceAtLeast(0)) { electronIndex ->
                val angle = (2.0 * PI * electronIndex / electrons.coerceAtLeast(1)) - (PI / 2.0) + rotationRadians
                val electronCenter = Offset(
                    x = center.x + cos(angle).toFloat() * radius,
                    y = center.y + sin(angle).toFloat() * radius
                )
                drawCircle(color = surface, radius = electronRadius + 1.6.dp.toPx(), center = electronCenter)
                drawCircle(color = color, radius = electronRadius, center = electronCenter)
            }
        }
    }
}

@Composable
private fun ElementPhysicalPropertiesCard(element: PeriodicElement, color: Color) {
    val unit = LocalTemperatureUnit.current
    val facts = remember(element, unit) { elementPhysicalPropertyFacts(element, unit) }
    if (facts.isEmpty()) return

    DetailCard(titleRes = R.string.ui_physical_properties, accent = color) {
        ElementFactList(facts = facts)
    }
}

@Composable
private fun ElementAllFactsCard(element: PeriodicElement, color: Color) {
    val extra = element.extraProperties
    DetailCard(titleRes = R.string.ui_more_details, accent = color) {
        DetailSubhead(stringResource(R.string.ui_identity))
        ElementFactList(
            facts = buildList {
                add(ElementFactItem(R.string.ui_name, element.pubChemName))
                add(ElementFactItem(R.string.ui_symbol, element.symbol))
                add(ElementFactItem(R.string.ui_atomic_number, element.atomicNumber.toString()))
                add(ElementFactItem(R.string.ui_category, stringResource(element.category.labelRes)))
                add(ElementFactItem(R.string.ui_group_period, stringResource(R.string.ui_group_period_s, element.group, element.period)))
                add(ElementFactItem(R.string.ui_standard_state, element.standardState))
                add(ElementFactItem(R.string.ui_year_discovered, element.yearDiscovered))
                extra?.let {
                    add(ElementFactItem(R.string.ui_appearance_label, it.appearance.ifMissing(stringResource(R.string.ui_not_listed))))
                    add(ElementFactItem(R.string.ui_discovered_by, it.discoveredBy.ifMissing(stringResource(R.string.ui_not_listed))))
                    add(ElementFactItem(R.string.ui_named_by, it.namedBy.ifMissing(stringResource(R.string.ui_not_listed))))
                    add(ElementFactItem(R.string.ui_orbital_block, it.block.ifMissing(stringResource(R.string.ui_not_listed))))
                }
            }
        )

        DetailSubhead(stringResource(R.string.ui_atomic_data))
        ElementFactList(
            facts = listOf(
                ElementFactItem(R.string.ui_atomic_mass, withUnit(element.atomicWeightLabel, "u")),
                ElementFactItem(R.string.ui_model_color, element.cpkHexColor.takeIf { !it.isMissingValue() }?.let { "#$it" } ?: element.cpkHexColor)
            )
        )

        DetailSubhead(stringResource(R.string.ui_electrons))
        val electronConfiguration = toElectronConfigurationDisplay(element.electronConfiguration, stringResource(R.string.ui_not_listed))
        ElementFactList(
            facts = buildList {
                add(ElementFactItem(R.string.ui_electron_configuration, electronConfiguration))
                add(ElementFactItem(R.string.ui_shell_distribution, electronShellCounts(element).joinToString(" · ")))
                add(ElementFactItem(R.string.ui_oxidation_states_label, element.commonOxidationStates))
                extra?.let {
                    val expandedConfiguration = toElectronConfigurationDisplay(it.electronConfigurationSemantic.removePrefix("*"), stringResource(R.string.ui_not_listed))
                    if (!expandedConfiguration.isMissingValue() && expandedConfiguration != electronConfiguration) {
                        add(ElementFactItem(R.string.ui_expanded_configuration, expandedConfiguration))
                    }
                    add(ElementFactItem(R.string.ui_ionization_energies, formatJsonArrayList(it.ionizationEnergiesKjMol, "kJ/mol", stringResource(R.string.ui_not_listed))))
                }
            }
        )

    }
}

@Composable
private fun ElementSourceCard(element: PeriodicElement, descriptionState: ElementDescriptionState) {
    val extra = element.extraProperties
    val uriHandler = LocalUriHandler.current
    val wikipediaUrl = when (descriptionState) {
        is ElementDescriptionState.Ready -> descriptionState.url
        else -> extra?.source
    }
    val links = buildList {
        add(
            ElementSourceLink(
                title = stringResource(R.string.ui_pt_pubchem),
                detail = stringResource(R.string.ui_element_properties),
                url = "https://pubchem.ncbi.nlm.nih.gov/periodic-table/"
            )
        )
        if (extra != null) {
            add(
                ElementSourceLink(
                    title = stringResource(R.string.ui_pt_bowserinator),
                    detail = stringResource(R.string.ui_extra_element_data),
                    url = "https://github.com/Bowserinator/Periodic-Table-JSON/"
                )
            )
        }
        wikipediaUrl?.takeIf { it.isNotBlank() }?.let { url ->
            add(
                ElementSourceLink(
                    title = stringResource(R.string.ui_pt_wikipedia),
                    detail = stringResource(R.string.ui_x_summary, element.pubChemName),
                    url = url
                )
            )
        }
        extra?.imageUrl?.takeIf { it.isNotBlank() }?.let { url ->
            add(
                ElementSourceLink(
                    title = stringResource(R.string.ui_element_image),
                    detail = stringResource(R.string.ui_image_file),
                    url = url
                )
            )
        }
        element.spectralImagePageUrl()?.let { url ->
            add(
                ElementSourceLink(
                    title = stringResource(R.string.ui_spectral_lines_small),
                    detail = stringResource(R.string.ui_image_file),
                    url = url
                )
            )
        }
    }
    ChemCardSurfaceStatic {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.ui_sources), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                CardInfoIcon(info = periodicDetailCardInfo(R.string.ui_sources))
            }
            links.forEach { link ->
                ElementSourceLinkRow(
                    link = link,
                    onClick = { uriHandler.openUri(link.url) }
                )
            }
        }
    }
}

private data class ElementSourceLink(
    val title: String,
    val detail: String,
    val url: String
)

@Composable
private fun ElementSourceLinkRow(
    link: ElementSourceLink,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.06f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    link.title,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    link.detail,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(0.55f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun DetailCard(
    titleRes: Int,
    accent: Color,
    content: @Composable ColumnScope.() -> Unit
) {
    ChemCardSurfaceStatic(accent = accent) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(titleRes),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Black
                )
                CardInfoIcon(info = periodicDetailCardInfo(titleRes))
            }
            content()
        }
    }
}

@Composable
private fun CardInfoIcon(info: PeriodicDetailCardInfo?) {
    if (info == null) return
    var showInfo by remember { mutableStateOf(false) }

    if (showInfo) {
        ChemDialog(
            title = stringResource(info.titleRes),
            onDismiss = { showInfo = false },
            tone = ChemDialogTone.NEUTRAL,
            icon = Icons.Default.Info,
            actions = {
                TextButton(onClick = { showInfo = false }) {
                    Text(stringResource(R.string.ui_ok))
                }
            }
        ) {
            Text(
                stringResource(info.descriptionRes),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(0.74f)
            )
        }
    }

    IconButton(
        onClick = { showInfo = true },
        modifier = Modifier.size(periodicInfoButtonSizeDp.dp)
    ) {
        Icon(
            imageVector = Icons.Default.Info,
            contentDescription = stringResource(R.string.ui_about_s, stringResource(info.titleRes)),
            modifier = Modifier.size(periodicInfoIconSizeDp.dp),
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.58f)
        )
    }
}

@Composable
private fun DetailSubhead(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
        fontWeight = FontWeight.Black
    )
}

private fun withUnit(value: String, unit: String): String =
    if (value.isMissingValue()) value else "$value $unit"

internal data class ElementFactItem(
    @StringRes val labelRes: Int,
    val value: String
)

internal data class PeriodicDetailCardInfo(
    @StringRes val titleRes: Int,
    @StringRes val descriptionRes: Int
)


internal const val periodicInfoButtonSizeDp = 28
internal const val periodicInfoIconSizeDp = 17

internal const val periodicFullConfigurationToggleTextSizeSp = 12
internal const val periodicFullConfigurationToggleContentAlpha = 0.62f

private val periodicDetailCardInfos = listOf(
    PeriodicDetailCardInfo(
        R.string.ui_element_overview,
        R.string.ui_periodic_detail_element_overview_desc
    ),
    PeriodicDetailCardInfo(
        R.string.ui_element_images,
        R.string.ui_periodic_detail_element_images_desc
    ),
    PeriodicDetailCardInfo(
        R.string.ui_electron_shells,
        R.string.ui_periodic_detail_electron_shells_desc
    ),
    PeriodicDetailCardInfo(
        R.string.ui_physical_properties,
        R.string.ui_periodic_detail_physical_properties_desc
    ),
    PeriodicDetailCardInfo(
        R.string.ui_more_details,
        R.string.ui_periodic_detail_more_details_desc
    ),
    PeriodicDetailCardInfo(
        R.string.ui_spectral_lines,
        R.string.ui_periodic_detail_spectral_lines_desc
    ),
    PeriodicDetailCardInfo(
        R.string.ui_sources,
        R.string.ui_periodic_detail_sources_desc
    )
).associateBy { it.titleRes }

internal fun periodicDetailCardInfo(titleRes: Int): PeriodicDetailCardInfo? =
    periodicDetailCardInfos[titleRes]

internal fun elementPhysicalPropertyFacts(
    element: PeriodicElement,
    temperatureUnit: TemperatureUnit = TemperatureUnit.KELVIN
): List<ElementFactItem> = buildList {
    add(ElementFactItem(R.string.ui_electronegativity, element.electronegativity))
    add(ElementFactItem(R.string.ui_atomic_radius, withUnit(element.atomicRadius, "pm")))
    add(ElementFactItem(R.string.ui_ionization_energy, withUnit(element.ionizationEnergy, "eV")))
    add(ElementFactItem(R.string.ui_electron_affinity, withUnit(element.electronAffinity, "eV")))
    add(ElementFactItem(R.string.ui_melting_point, formatTemperatureValue(element.meltingPoint, temperatureUnit)))
    add(ElementFactItem(R.string.ui_boiling_point, formatTemperatureValue(element.boilingPoint, temperatureUnit)))
    add(ElementFactItem(R.string.ui_density, withUnit(element.density, "g/cm3")))
    element.extraProperties?.let { extra ->
        add(ElementFactItem(R.string.ui_molar_heat, withUnit(extra.molarHeat, "J/(mol·K)")))
    }
}.filterNot { it.value.isMissingValue() }

/** Formats a raw kelvin temperature string in the preferred unit; passes non-numeric text through. */
private fun formatTemperatureValue(raw: String, unit: TemperatureUnit): String {
    if (raw.isMissingValue()) return raw
    val kelvin = raw.trim().toDoubleOrNull() ?: return raw
    return unit.formatTemperatureFromKelvin(kelvin)
}

private sealed interface ElementDescriptionState {
    data object Loading : ElementDescriptionState
    data object Missing : ElementDescriptionState
    data class Ready(val title: String, val extract: String, val url: String) : ElementDescriptionState
    data class Error(val message: String) : ElementDescriptionState
}

private suspend fun loadElementDescription(element: PeriodicElement): ElementDescriptionState =
    withContext(Dispatchers.IO) {
        val titles = listOf("${element.pubChemName} (element)", element.pubChemName).distinct()
        for (title in titles) {
            val response = runCatching { ApiClient.wiki.getSummary(title) }.getOrNull()
            val extract = response?.extract?.trim().orEmpty()
            if (
                extract.isNotBlank() &&
                !extract.contains("may refer to", ignoreCase = true) &&
                !extract.contains("commonly refers to", ignoreCase = true)
            ) {
                return@withContext ElementDescriptionState.Ready(
                    title = response?.title?.takeIf { it.isNotBlank() } ?: title,
                    extract = extract,
                    url = wikipediaPageUrl(response?.title?.takeIf { it.isNotBlank() } ?: title)
                )
            }
        }
        ElementDescriptionState.Missing
    }

private fun PeriodicElement.referenceDescriptionState(): ElementDescriptionState =
    extraProperties?.let { extra ->
        val summary = extra.summary.trim()
        val source = extra.source.trim()
        if (summary.isNotBlank() && source.isNotBlank()) {
            ElementDescriptionState.Ready(
                title = extra.name.ifBlank { pubChemName },
                extract = summary,
                url = source
            )
        } else {
            ElementDescriptionState.Loading
        }
    } ?: ElementDescriptionState.Loading

private fun wikipediaPageUrl(title: String): String {
    val encodedTitle = URLEncoder.encode(title.trim().replace(' ', '_'), "UTF-8")
        .replace("+", "_")
    return "https://en.wikipedia.org/wiki/$encodedTitle"
}

private fun electronShellCounts(element: PeriodicElement): List<Int> {
    parseCsvShells(element.extraProperties?.shells.orEmpty())?.let { return it }
    val expanded = expandElectronConfiguration(element.electronConfiguration)
    val counts = linkedMapOf<Int, Int>()
    Regex("""(\d+)[spdfgh](\d+)""").findAll(expanded).forEach { match ->
        val shell = match.groupValues[1].toIntOrNull() ?: return@forEach
        val electrons = match.groupValues[2].toIntOrNull() ?: return@forEach
        counts[shell] = (counts[shell] ?: 0) + electrons
    }
    val parsed = counts.toSortedMap().values.toList().filter { it > 0 }
    if (parsed.sum() == element.atomicNumber) return parsed
    return fallbackShellCounts(element.atomicNumber)
}

private fun parseCsvShells(shells: String): List<Int>? {
    val parsed = Regex("""\d+""").findAll(shells).mapNotNull { it.value.toIntOrNull() }.toList()
    return parsed.takeIf { it.isNotEmpty() }
}

internal fun electronShellOrbitRadii(
    shellCount: Int,
    maxRadius: Float,
    nucleusRadius: Float,
    minimumNucleusGap: Float
): List<Float> {
    if (shellCount <= 0) return emptyList()
    val outerRadius = maxRadius.coerceAtLeast(0f)
    val firstRadius = (nucleusRadius + minimumNucleusGap).coerceAtMost(outerRadius)
    if (shellCount == 1) return listOf(firstRadius)
    val spacing = (outerRadius - firstRadius) / (shellCount - 1)
    return List(shellCount) { index -> firstRadius + spacing * index }
}

internal fun electronConfigurationText(element: PeriodicElement, showFull: Boolean, notListedLabel: String): String {
    val configuration = if (showFull) {
        fullElectronConfiguration(element, notListedLabel)
    } else {
        element.electronConfiguration
    }
    return toElectronConfigurationDisplay(configuration, notListedLabel)
}

private fun fullElectronConfiguration(element: PeriodicElement, notListedLabel: String): String {
    val extraConfiguration = element.extraProperties?.electronConfiguration.orEmpty().trim()
    if (!extraConfiguration.isMissingValue() && !extraConfiguration.contains("[")) {
        return extraConfiguration
    }
    return expandElectronConfiguration(element.electronConfiguration)
}

private fun formatJsonArrayList(value: String, unit: String, missingLabel: String): String {
    val values = Regex("""-?\d+(?:\.\d+)?""").findAll(value).map { it.value }.toList()
    if (values.isEmpty()) return missingLabel
    return values.joinToString(", ") { "$it $unit" }
}

private fun expandElectronConfiguration(configuration: String): String {
    if (configuration.isMissingValue()) return ""
    val cleaned = configuration
        .replace("(calculated)", "")
        .replace("(predicted)", "")
        .trim()
    return Regex("""\[([A-Z][a-z]?)\]""").replace(cleaned) { match ->
        nobleGasConfigurations[match.groupValues[1]]?.let { "$it " }.orEmpty()
    }
}

private fun fallbackShellCounts(atomicNumber: Int): List<Int> {
    val capacities = listOf(2, 8, 18, 32, 32, 18, 8)
    var remaining = atomicNumber
    val shells = mutableListOf<Int>()
    for (capacity in capacities) {
        if (remaining <= 0) break
        val count = min(remaining, capacity)
        shells.add(count)
        remaining -= count
    }
    return shells
}

private fun String.isMissingValue(): Boolean {
    val clean = trim()
    return clean.isBlank() || clean.equals("Not listed", ignoreCase = true) || clean.equals("Unknown", ignoreCase = true)
}

private fun String.ifMissing(fallback: String): String =
    if (isMissingValue()) fallback else this

private val shellLabels = listOf("K", "L", "M", "N", "O", "P", "Q")

private val nobleGasConfigurations = mapOf(
    "He" to "1s2",
    "Ne" to "1s2 2s2 2p6",
    "Ar" to "1s2 2s2 2p6 3s2 3p6",
    "Kr" to "1s2 2s2 2p6 3s2 3p6 4s2 3d10 4p6",
    "Xe" to "1s2 2s2 2p6 3s2 3p6 4s2 3d10 4p6 5s2 4d10 5p6",
    "Rn" to "1s2 2s2 2p6 3s2 3p6 4s2 3d10 4p6 5s2 4d10 5p6 6s2 4f14 5d10 6p6",
    "Og" to "1s2 2s2 2p6 3s2 3p6 4s2 3d10 4p6 5s2 4d10 5p6 6s2 4f14 5d10 6p6 7s2 5f14 6d10 7p6"
)

private fun toElectronConfigurationDisplay(configuration: String, notListedLabel: String): String {
    if (configuration == "Not listed") return notListedLabel
    return Regex("""([spdfgh])(\d+)""").replace(configuration) { match ->
        match.groupValues[1] + match.groupValues[2].map { electronSuperscriptMap[it] ?: it }.joinToString("")
    }
}

private val electronSuperscriptMap = mapOf(
    '0' to '⁰',
    '1' to '¹',
    '2' to '²',
    '3' to '³',
    '4' to '⁴',
    '5' to '⁵',
    '6' to '⁶',
    '7' to '⁷',
    '8' to '⁸',
    '9' to '⁹'
)

internal fun PeriodicElement.spectralImagePageUrl(): String? {
    extraProperties?.spectralImage?.trim()?.takeIf { it.isNotBlank() }?.let { return it }

    return when (atomicNumber) {
        80 -> "https://commons.wikimedia.org/wiki/File:80_(Hg_I)_NIST_ASD_emission_spectrum.png"
        85 -> null
        87 -> "https://commons.wikimedia.org/wiki/File:Atomic_spectrum_of_francium.svg"
        in 1..99 -> {
            val fileName = "${name.replace(" ", "_")}_spectrum_visible.png"
            "https://commons.wikimedia.org/wiki/File:$fileName"
        }
        else -> null
    }
}

private fun directWikipediaFileImageUrl(url: String): String {
    val marker = "/wiki/File:"
    val markerIndex = url.indexOf(marker)
    if (markerIndex == -1) return url
    val fileName = url
        .substring(markerIndex + marker.length)
        .substringBefore("#")
        .substringBefore("?")
        .trim()
        .replace(" ", "_")
    return if (fileName.isBlank()) {
        url
    } else if (fileName.endsWith(".svg", ignoreCase = true)) {
        "https://commons.wikimedia.org/wiki/Special:FilePath/$fileName?width=1280"
    } else {
        "https://commons.wikimedia.org/wiki/Special:FilePath/$fileName"
    }
}

@Composable
private fun ElementFactRow(@StringRes labelRes: Int, value: String) {
    if (value.isMissingValue()) return
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            stringResource(labelRes),
            modifier = Modifier.weight(0.9f),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            value,
            modifier = Modifier.weight(1.1f),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface.copy(0.82f),
            textAlign = TextAlign.End
        )
    }
}

@Composable
private fun ElementFactList(facts: List<ElementFactItem>) {
    val visibleFacts = facts.filterNot { it.value.isMissingValue() }
    if (visibleFacts.isEmpty()) return

    Column(modifier = Modifier.fillMaxWidth()) {
        visibleFacts.forEachIndexed { index, fact ->
            ElementFactRow(fact.labelRes, fact.value)
            if (index < visibleFacts.lastIndex) {
                PeriodicDetailDivider()
            }
        }
    }
}

@Composable
private fun PeriodicDetailDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(vertical = 7.dp),
        color = MaterialTheme.colorScheme.outline.copy(alpha = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) 0.18f else 0.24f),
        thickness = 1.dp
    )
}

@Composable
private fun PeriodicLegend(
    selectedCategory: ElementCategory?,
    onSelectCategory: (ElementCategory) -> Unit
) {
    val categories = ElementCategory.entries.filterNot { it == ElementCategory.UNKNOWN }
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        categories.forEach { category ->
            val color = chemAdaptiveAccent(periodicCategoryColor(category))
            val selected = selectedCategory == category
            val anySelected = selectedCategory != null
            Surface(
                onClick = { onSelectCategory(category) },
                shape = RoundedCornerShape(999.dp),
                color = if (selected) color.copy(alpha = 0.24f) else color.copy(alpha = 0.1f),
                border = BorderStroke(
                    if (selected) 1.5.dp else 1.dp,
                    color.copy(alpha = if (selected) 0.75f else 0.35f)
                ),
                modifier = Modifier.alpha(if (anySelected && !selected) 0.55f else 1f)
            ) {
                Text(
                    stringResource(category.labelRes),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = color,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun periodicCategoryColor(category: ElementCategory): Color = when (category) {
    ElementCategory.ALKALI_METAL -> Color(0xFFE06C75)
    ElementCategory.ALKALINE_EARTH_METAL -> Color(0xFFD19A66)
    ElementCategory.TRANSITION_METAL -> Color(0xFFE5C07B)
    ElementCategory.POST_TRANSITION_METAL -> Color(0xFF98C379)
    ElementCategory.METALLOID -> Color(0xFF56B6C2)
    ElementCategory.REACTIVE_NONMETAL -> Color(0xFF61AFEF)
    ElementCategory.HALOGEN -> Color(0xFFC678DD)
    ElementCategory.NOBLE_GAS -> Color(0xFFABB2BF)
    ElementCategory.LANTHANIDE -> Color(0xFF4DB6AC)
    ElementCategory.ACTINIDE -> Color(0xFFF06292)
    ElementCategory.UNKNOWN -> MaterialTheme.colorScheme.primary
}

private fun Color.darkenForLightMode(): Color = deepenedForLightBackground()
