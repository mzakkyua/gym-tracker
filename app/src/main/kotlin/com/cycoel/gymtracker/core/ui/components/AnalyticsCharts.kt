package com.cycoel.gymtracker.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cycoel.gymtracker.core.i18n.tr
import com.cycoel.gymtracker.core.ui.theme.tabularNumerals
import kotlin.math.abs

data class LineChartPoint(
    val id: String,
    val numericValue: Float,
    val valueLabel: String,
    val dateLabel: String,
    val subtitle: String = "",
)

data class BarChartItem(
    val id: String,
    val numericValue: Float,
    val valueLabel: String,
    val axisLabel: String,
    val clickable: Boolean = false,
)

/**
 * Custom Jetpack Compose Canvas line chart matching Figma `3 · History, Calendar & Analytics.png`
 * Screen 5 (PRD §5.12, §10.7; DECISIONS ENG-25).
 *
 * - Plots one point per session without fabricating fake zeros.
 * - Tapping any point selects it and updates the dark callout pill; tapping the selected point
 *   again or tapping the callout pill opens that session's Workout Detail.
 */
@Composable
fun SessionLineChartCard(
    title: String,
    rangeLabel: String,
    points: List<LineChartPoint>,
    emptyMessage: String,
    onOpenPointDetail: (String) -> Unit,
    modifier: Modifier = Modifier,
    yAxisMaxLabel: String? = null,
    yAxisMinLabel: String? = null,
    trendSummary: String? = null,
) {
    var selectedIndex by remember(points) { mutableIntStateOf((points.size - 1).coerceAtLeast(0)) }
    val haptic = LocalHapticFeedback.current

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium, // 16dp
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = rangeLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (points.isEmpty()) {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = emptyMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                )
            } else {
                val safeIndex = selectedIndex.coerceIn(0, points.lastIndex)
                val selectedPoint = points[safeIndex]

                Spacer(modifier = Modifier.height(10.dp))

                // Trend summary (left) + Interactive dark callout pill (right)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!trendSummary.isNullOrBlank()) {
                        Text(
                            text = trendSummary,
                            style = MaterialTheme.typography.labelMedium.tabularNumerals(),
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp),
                        )
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                    Surface(
                        modifier = Modifier.clickable { onOpenPointDetail(selectedPoint.id) },
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.inverseSurface,
                        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${selectedPoint.valueLabel} · ${selectedPoint.dateLabel}",
                                style = MaterialTheme.typography.labelMedium.tabularNumerals(),
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.inverseOnSurface,
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = tr(
                                    "Buka detail latihan untuk ${selectedPoint.dateLabel}",
                                    "Open workout detail for ${selectedPoint.dateLabel}",
                                ),
                                tint = MaterialTheme.colorScheme.inverseOnSurface,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                val lineColor = MaterialTheme.colorScheme.primary
                val surfaceColor = MaterialTheme.colorScheme.surface
                val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                val chartContentDesc = tr(
                    "Grafik $title dengan ${points.size} sesi. Dipilih: ${selectedPoint.valueLabel} pada ${selectedPoint.dateLabel}.",
                    "$title chart with ${points.size} sessions. Selected: ${selectedPoint.valueLabel} on ${selectedPoint.dateLabel}.",
                )
                val showYAxis = points.size >= 2 &&
                    !yAxisMaxLabel.isNullOrBlank() &&
                    !yAxisMinLabel.isNullOrBlank() &&
                    yAxisMaxLabel != yAxisMinLabel

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(152.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (showYAxis) {
                        Column(
                            modifier = Modifier
                                .fillMaxHeight()
                                .widthIn(max = 64.dp)
                                .padding(end = 8.dp, top = 8.dp, bottom = 10.dp),
                            verticalArrangement = Arrangement.SpaceBetween,
                            horizontalAlignment = Alignment.End,
                        ) {
                            Text(
                                text = yAxisMaxLabel!!,
                                style = MaterialTheme.typography.labelSmall.tabularNumerals(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = yAxisMinLabel!!,
                                style = MaterialTheme.typography.labelSmall.tabularNumerals(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Spacer(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .semantics {
                                contentDescription = chartContentDesc
                            }
                            .pointerInput(points, haptic) {
                                detectTapGestures { tapOffset ->
                                    if (points.isEmpty()) return@detectTapGestures
                                    val hPad = 14.dp.toPx()
                                    val usableW = (size.width - hPad * 2f).coerceAtLeast(1f)
                                    val nearestIdx = if (points.size == 1) {
                                        0
                                    } else {
                                        points.indices.minByOrNull { idx ->
                                            val px = hPad + (idx.toFloat() / (points.size - 1)) * usableW
                                            abs(tapOffset.x - px)
                                        } ?: 0
                                    }
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (nearestIdx == selectedIndex) {
                                        onOpenPointDetail(points[nearestIdx].id)
                                    } else {
                                        selectedIndex = nearestIdx
                                    }
                                }
                            }
                            .drawWithCache {
                                val hPad = 14.dp.toPx()
                                val vPadTop = 14.dp.toPx()
                                val vPadBottom = 18.dp.toPx()
                                val usableW = (size.width - hPad * 2f).coerceAtLeast(1f)
                                val usableH = (size.height - vPadTop - vPadBottom).coerceAtLeast(1f)

                                val rawMin = points.minOf { it.numericValue }
                                val rawMax = points.maxOf { it.numericValue }
                                val rawSpan = rawMax - rawMin
                                // Pad Y range subtly so the lowest point does not falsely look like 0
                                val padVal = if (rawSpan > 0.0001f) rawSpan * 0.14f else 0f
                                val minVal = rawMin - padVal
                                val maxVal = rawMax + padVal
                                val span = (maxVal - minVal).takeIf { it > 0.0001f } ?: 1f

                                val coords = List(points.size) { idx ->
                                    val x = if (points.size == 1) {
                                        size.width / 2f
                                    } else {
                                        hPad + (idx.toFloat() / (points.size - 1)) * usableW
                                    }
                                    val normalizedY = if (rawSpan <= 0.0001f) {
                                        0.5f
                                    } else {
                                        (points[idx].numericValue - minVal) / span
                                    }
                                    Offset(x, vPadTop + (1f - normalizedY) * usableH)
                                }

                                val areaPath = if (coords.size >= 2) {
                                    Path().apply {
                                        moveTo(coords.first().x, size.height - vPadBottom)
                                        for (i in coords.indices) {
                                            lineTo(coords[i].x, coords[i].y)
                                        }
                                        lineTo(coords.last().x, size.height - vPadBottom)
                                        close()
                                    }
                                } else null

                                val linePath = if (coords.size >= 2) {
                                    Path().apply {
                                        moveTo(coords.first().x, coords.first().y)
                                        for (i in 1 until coords.size) {
                                            lineTo(coords[i].x, coords[i].y)
                                        }
                                    }
                                } else null

                                val areaBrush = Brush.verticalGradient(
                                    colors = listOf(
                                        lineColor.copy(alpha = 0.16f),
                                        lineColor.copy(alpha = 0.0f),
                                    ),
                                    startY = vPadTop,
                                    endY = size.height - vPadBottom,
                                )
                                val lineStroke = Stroke(
                                    width = 2.5.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round,
                                )
                                val gridStrokePx = 1.dp.toPx()
                                val selectedOuterRadius = 9.dp.toPx()
                                val selectedMidRadius = 5.5.dp.toPx()
                                val selectedInnerRadius = 4.dp.toPx()
                                val pointRadius = 3.5.dp.toPx()

                                onDrawBehind {
                                    for (step in 0..3) {
                                        val y = vPadTop + (step.toFloat() / 3f) * usableH
                                        drawLine(
                                            color = gridColor,
                                            start = Offset(0f, y),
                                            end = Offset(size.width, y),
                                            strokeWidth = gridStrokePx,
                                        )
                                    }

                                    if (areaPath != null && linePath != null) {
                                        drawPath(path = areaPath, brush = areaBrush)
                                        drawPath(path = linePath, color = lineColor, style = lineStroke)
                                    }

                                    val currentIdx = selectedIndex.coerceIn(0, coords.lastIndex)
                                    for (idx in coords.indices) {
                                        val center = coords[idx]
                                        if (idx == currentIdx) {
                                            drawCircle(
                                                color = lineColor.copy(alpha = 0.22f),
                                                radius = selectedOuterRadius,
                                                center = center,
                                            )
                                            drawCircle(
                                                color = surfaceColor,
                                                radius = selectedMidRadius,
                                                center = center,
                                            )
                                            drawCircle(
                                                color = lineColor,
                                                radius = selectedInnerRadius,
                                                center = center,
                                            )
                                        } else {
                                            drawCircle(
                                                color = lineColor,
                                                radius = pointRadius,
                                                center = center,
                                            )
                                        }
                                    }
                                }
                            },
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                // X-axis date labels (start, middle, end) matching Figma Screen 5
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = if (showYAxis) 64.dp else 0.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    when (points.size) {
                        1 -> {
                            Spacer(modifier = Modifier.weight(1f))
                            Text(
                                text = points.first().dateLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(modifier = Modifier.weight(1f))
                        }
                        2 -> {
                            Text(
                                text = points.first().dateLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = points.last().dateLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        else -> {
                            Text(
                                text = points.first().dateLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = points[points.size / 2].dateLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = points.last().dateLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (points.size == 1) {
                        tr(
                            "1 sesi tercatat — tambah sesi berikutnya untuk melihat grafik tren.",
                            "1 session logged — complete another session to see the trend line.",
                        )
                    } else {
                        tr(
                            "Ketuk titik grafik atau label di atas untuk membuka detail sesi.",
                            "Tap a chart point or badge above to open workout details.",
                        )
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Custom Jetpack Compose Canvas bar chart for Weekly Frequency & Session Volume trends.
 */
@Composable
fun AnalyticsBarChartCard(
    title: String,
    subtitle: String,
    items: List<BarChartItem>,
    emptyMessage: String,
    onItemClick: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
    footerHint: String? = null,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium, // 16dp
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (items.isEmpty() || items.all { it.numericValue <= 0f }) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = emptyMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 22.dp),
                )
            } else {
                Spacer(modifier = Modifier.height(14.dp))
                val maxVal = items.maxOf { it.numericValue }.coerceAtLeast(1f)
                val barColor = MaterialTheme.colorScheme.primary
                val emptyBarColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    items.forEach { item ->
                        val fraction = (item.numericValue / maxVal).coerceIn(0f, 1f)
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .then(
                                    if (item.clickable && onItemClick != null) {
                                        Modifier.clickable { onItemClick(item.id) }
                                    } else {
                                        Modifier
                                    },
                                ),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = item.valueLabel,
                                style = MaterialTheme.typography.labelSmall.tabularNumerals(),
                                color = if (item.numericValue > 0f) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Spacer(
                                modifier = Modifier
                                    .fillMaxWidth(0.62f)
                                    .height(92.dp)
                                    .drawBehind {
                                        val barHeight = if (item.numericValue > 0f) {
                                            (size.height * fraction).coerceAtLeast(6.dp.toPx())
                                        } else {
                                            4.dp.toPx()
                                        }
                                        val radius = 6.dp.toPx()
                                        drawRoundRect(
                                            color = if (item.numericValue > 0f) barColor else emptyBarColor,
                                            topLeft = Offset(0f, size.height - barHeight),
                                            size = Size(size.width, barHeight),
                                            cornerRadius = CornerRadius(radius, radius),
                                        )
                                    },
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = item.axisLabel,
                                style = MaterialTheme.typography.labelSmall.copy(lineHeight = 13.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                if (!footerHint.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = footerHint,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
