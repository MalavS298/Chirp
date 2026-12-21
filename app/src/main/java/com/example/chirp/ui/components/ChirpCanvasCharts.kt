package com.example.chirp.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chirp.data.ChirpHelpers
import com.example.chirp.ui.theme.ChirpTheme
import kotlin.math.max
import kotlin.math.roundToInt

data class DailyBarPoint(
    val label: String,
    val distMin: Float,
    val otherMin: Float,
    val focusMin: Float
)

/**
 * Stacked bar chart (Distracting coral + Other cream) overlaid with Focus session line (orange),
 * matching the Chrome extension's Chart.js `cDaily` chart.
 */
@Composable
fun DailyScreenTimeChart(
    points: List<DailyBarPoint>,
    modifier: Modifier = Modifier
) {
    val p = ChirpTheme.palette
    val maxVal = max(
        10f,
        points.maxOfOrNull { max(it.distMin + it.otherMin, it.focusMin) } ?: 10f
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(175.dp)
        ) {
            if (points.isEmpty()) return@Canvas
            val w = size.width
            val h = size.height - 10f
            val n = points.size
            val slotW = w / n
            val barW = (slotW * 0.56f).coerceIn(10f, 52f)

            // Subtle horizontal grid lines
            for (i in 1..3) {
                val y = h - (h * i / 3f)
                drawLine(
                    color = p.line.copy(alpha = 0.6f),
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1.5f
                )
            }

            // Stacked bars
            points.forEachIndexed { idx, pt ->
                val x = idx * slotW + (slotW - barW) / 2f
                val distH = (pt.distMin / maxVal) * h
                val otherH = (pt.otherMin / maxVal) * h
                val totalTop = h - distH - otherH

                if (distH > 1f) {
                    drawRoundRect(
                        color = p.coral,
                        topLeft = Offset(x, h - distH),
                        size = Size(barW, distH),
                        cornerRadius = CornerRadius(6f, 6f)
                    )
                }
                if (otherH > 1f) {
                    drawRoundRect(
                        color = p.otherBar,
                        topLeft = Offset(x, totalTop),
                        size = Size(barW, otherH),
                        cornerRadius = CornerRadius(6f, 6f)
                    )
                }
            }

            // Focus line overlay
            if (points.size > 1) {
                val path = Path()
                points.forEachIndexed { idx, pt ->
                    val cx = idx * slotW + slotW / 2f
                    val cy = h - (pt.focusMin / maxVal) * h
                    if (idx == 0) path.moveTo(cx, cy) else path.lineTo(cx, cy)
                }
                drawPath(
                    path = path,
                    color = p.accent,
                    style = Stroke(width = 5f, cap = StrokeCap.Round)
                )
            }
            points.forEachIndexed { idx, pt ->
                val cx = idx * slotW + slotW / 2f
                val cy = h - (pt.focusMin / maxVal) * h
                drawCircle(color = p.card, radius = 8f, center = Offset(cx, cy))
                drawCircle(color = p.accent, radius = 5.5f, center = Offset(cx, cy))
            }
        }

        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            val step = if (points.size > 10) 5 else 1
            points.forEachIndexed { idx, pt ->
                val show = idx % step == 0 || idx == points.lastIndex
                Text(
                    text = if (show) pt.label else "",
                    fontSize = 10.sp,
                    color = p.muted,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally)
        ) {
            LegendDot(color = p.coral, label = "Distractions")
            LegendDot(color = p.otherBar, label = "Other apps")
            LegendDot(color = p.accent, label = "Focus")
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    val p = ChirpTheme.palette
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(text = label, fontSize = 11.sp, color = p.muted, fontWeight = FontWeight.Bold)
    }
}

data class TopSiteBar(
    val label: String,
    val minutes: Double,
    val isDistracting: Boolean
)

@Composable
fun TopSitesHorizontalChart(
    items: List<TopSiteBar>,
    modifier: Modifier = Modifier
) {
    val p = ChirpTheme.palette
    if (items.isEmpty()) {
        Text(
            text = "Grant Usage Access and use your phone to see top apps & sites here.",
            style = MaterialTheme.typography.bodySmall,
            color = p.muted
        )
        return
    }
    val maxMin = max(1.0, items.maxOf { it.minutes })
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.forEach { item ->
            val ratio = (item.minutes / maxMin).toFloat().coerceIn(0.03f, 1f)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = item.label,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.width(105.dp)
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(14.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(p.alt)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(ratio)
                            .height(14.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (item.isDistracting) p.coral else p.otherBar)
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = ChirpHelpers.fmtHM(item.minutes),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = p.muted,
                    modifier = Modifier.width(48.dp)
                )
            }
        }
    }
}

@Composable
fun ActivityByHourChart(
    hourlySeconds: List<Double>,
    modifier: Modifier = Modifier
) {
    val p = ChirpTheme.palette
    val padded = List(24) { idx -> (hourlySeconds.getOrElse(idx) { 0.0 } / 60.0).toFloat() }
    val maxVal = max(1f, padded.maxOrNull() ?: 1f)

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp)
        ) {
            val w = size.width
            val h = size.height
            val slotW = w / 24f
            val barW = (slotW * 0.65f).coerceAtLeast(4f)
            padded.forEachIndexed { hr, minVal ->
                val barH = if (minVal <= 0f) 3f else ((minVal / maxVal) * h).coerceAtLeast(6f)
                val x = hr * slotW + (slotW - barW) / 2f
                drawRoundRect(
                    color = if (minVal <= 0f) p.alt else p.accent,
                    topLeft = Offset(x, h - barH),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(4f, 4f)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            listOf("12a", "4a", "8a", "12p", "4p", "8p", "11p").forEach {
                Text(text = it, fontSize = 10.sp, color = p.muted, fontWeight = FontWeight.Bold)
            }
        }
        val peakHr = padded.indices.maxByOrNull { padded[it] } ?: 0
        if (padded[peakHr] > 0f) {
            Spacer(Modifier.height(8.dp))
            val hr12 = if (peakHr % 12 == 0) 12 else peakHr % 12
            val amPm = if (peakHr < 12) "AM" else "PM"
            Text(
                text = "Peak activity around $hr12 $amPm (${padded[peakHr].roundToInt()}m total).",
                style = MaterialTheme.typography.bodySmall,
                color = p.muted
            )
        }
    }
}
