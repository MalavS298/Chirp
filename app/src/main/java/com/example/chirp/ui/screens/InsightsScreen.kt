package com.example.chirp.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chirp.data.BadgeItem
import com.example.chirp.data.ChirpHelpers
import com.example.chirp.data.ChirpState
import com.example.chirp.data.WeeklySuggestion
import com.example.chirp.ui.components.ActivityByHourChart
import com.example.chirp.ui.components.ChirpCard
import com.example.chirp.ui.components.ChirpLimitProgressRow
import com.example.chirp.ui.components.ChirpPrimaryButton
import com.example.chirp.ui.components.ChirpSectionHeader
import com.example.chirp.ui.components.DailyBarPoint
import com.example.chirp.ui.components.DailyScreenTimeChart
import com.example.chirp.ui.components.TopSiteBar
import com.example.chirp.ui.components.TopSitesHorizontalChart
import com.example.chirp.ui.theme.ChirpTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InsightsScreen(
    state: ChirpState,
    onApplySuggestedLimit: (site: String, limitMin: Int, groupId: String) -> Unit,
    onRefreshUsage: () -> Unit
) {
    val p = ChirpTheme.palette
    var rangeDays by remember { mutableIntStateOf(7) }
    var showRecapModal by remember { mutableStateOf(false) }
    var pendingSuggestion by remember { mutableStateOf<WeeklySuggestion?>(null) }

    val keys = ChirpHelpers.dayKeys(rangeDays)
    val prevKeys = ChirpHelpers.dayKeys(rangeDays * 2).take(rangeDays)

    val focusMin = keys.sumOf { ChirpHelpers.focusMinForDay(state, it) }.toDouble()
    val prevFocusMin = prevKeys.sumOf { ChirpHelpers.focusMinForDay(state, it) }.toDouble()

    val screenMin = keys.sumOf { ChirpHelpers.dayTotals(state, it).first } / 60.0
    val prevScreenMin = prevKeys.sumOf { ChirpHelpers.dayTotals(state, it).first } / 60.0

    val distMin = keys.sumOf { ChirpHelpers.dayTotals(state, it).second } / 60.0
    val prevDistMin = prevKeys.sumOf { ChirpHelpers.dayTotals(state, it).second } / 60.0

    val streak = ChirpHelpers.computeStreak(state)
    val rewards = ChirpHelpers.computeRewards(state)
    val savedHours = ChirpHelpers.getWeeklyHoursSaved(state)
    val savedLabel = if (savedHours == 1.0) "1 HOUR" else "$savedHours HOURS"
    val weeklySuggestions = ChirpHelpers.buildPersonalizedWeeklySuggestions(state)

    val chartKeys = ChirpHelpers.dayKeys(if (rangeDays == 1) 7 else rangeDays)
    val dayFmt = remember { SimpleDateFormat("EEE", Locale.US) }
    val parseDay = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
    val dailyPoints = chartKeys.map { k ->
        val (totSec, dstSec) = ChirpHelpers.dayTotals(state, k)
        val lbl = try {
            val d = parseDay.parse(k)
            if (d != null) dayFmt.format(d) else k.takeLast(2)
        } catch (_: Exception) {
            k.takeLast(2)
        }
        DailyBarPoint(
            label = lbl,
            distMin = (dstSec / 60.0).toFloat(),
            otherMin = ((totSec - dstSec) / 60.0).coerceAtLeast(0.0).toFloat(),
            focusMin = ChirpHelpers.focusMinForDay(state, k).toFloat()
        )
    }

    // Aggregate top apps/sites
    val agg = mutableMapOf<String, Double>()
    keys.forEach { k ->
        state.usage[k]?.forEach { (h, sec) -> agg[h] = (agg[h] ?: 0.0) + sec }
    }
    val topBars = agg.entries
        .sortedByDescending { it.value }
        .take(6)
        .map { (host, sec) ->
            TopSiteBar(
                label = host.substringAfterLast('.').let { if (host.contains('.') && host.length < 22) host else it },
                minutes = sec / 60.0,
                isDistracting = state.groups.any { ChirpHelpers.inGroup(host, it) }
            )
        }

    // Aggregate hourly buckets
    val hourlyAgg = MutableList(24) { 0.0 }
    keys.forEach { k ->
        state.hourly[k]?.forEachIndexed { hr, sec ->
            if (hr in 0..23) hourlyAgg[hr] += sec
        }
    }

    val dayKey = ChirpHelpers.todayKey()
    val todayUsage = state.usage[dayKey].orEmpty()

    // Insights bullets matching options.js
    val insightsList = buildList {
        val distTop = topBars.firstOrNull { it.isDistracting }
        if (distTop != null) {
            add("Your biggest distraction is ${distTop.label} at ${ChirpHelpers.fmtHM(distTop.minutes)} over the last ${if (rangeDays == 1) "day" else "$rangeDays days"}.")
        }
        val peakHr = hourlyAgg.indices.maxByOrNull { hourlyAgg[it] } ?: 0
        if (hourlyAgg[peakHr] > 0.0) {
            val h12 = if (peakHr % 12 == 0) 12 else peakHr % 12
            val amPm = if (peakHr < 12) "AM" else "PM"
            add("You're most active around $h12 $amPm. Schedule your focus sessions there.")
        }
        if (rangeDays > 1 && prevFocusMin > 0) {
            val pct = (((focusMin - prevFocusMin) / prevFocusMin) * 100).roundToInt()
            add("Focus time is ${if (pct >= 0) "up" else "down"} ${abs(pct)}% vs the previous $rangeDays days.")
        }
        state.groups.forEach { g ->
            if (g.limitMin != null && ChirpHelpers.groupUsageSec(g, todayUsage) >= g.limitMin * 60.0) {
                add("${g.name} hit its daily limit today. Those apps are blocked until midnight.")
            }
        }
        if (state.log.isEmpty()) add("Start a focus session to begin building your streak and earning XP.")
        if (topBars.isEmpty()) add("Grant Usage Access to unlock personalized app insights.")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header + Range selector
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Insights",
                style = MaterialTheme.typography.headlineMedium,
                color = p.text
            )
            TextButton(onClick = onRefreshUsage) {
                Text("Refresh", color = p.accent, fontWeight = FontWeight.ExtraBold)
            }
        }

        // Segmented range picker
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(p.card)
                .border(1.5.dp, p.line, RoundedCornerShape(12.dp))
        ) {
            listOf(1 to "Today", 7 to "7 days", 30 to "30 days").forEach { (days, lbl) ->
                val active = rangeDays == days
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .background(
                            if (active) Brush.linearGradient(listOf(p.accent, p.coral))
                            else Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))
                        )
                        .clickable { rangeDays = days }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = lbl,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp,
                        color = if (active) Color.White else p.muted
                    )
                }
            }
        }

        // Weekly Recap banner
        ChirpCard(
            modifier = Modifier.fillMaxWidth(),
            borderColor = p.accent
        ) {
            Column(
                modifier = Modifier
                    .background(
                        Brush.linearGradient(
                            listOf(p.card, p.accent.copy(alpha = 0.14f))
                        )
                    )
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = if (ChirpHelpers.isMonday()) "MONDAY WEEKLY RECAP" else "WEEKLY MOMENTUM",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    color = p.coral,
                    letterSpacing = 0.8.sp
                )
                Text(
                    text = "You saved $savedLabel this week with Chirp",
                    style = MaterialTheme.typography.titleMedium,
                    color = p.text
                )
                ChirpPrimaryButton(
                    text = "View weekly recap",
                    onClick = { showRecapModal = true },
                    height = 44.dp,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // 2x2 KPI Grid
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            KpiCard(
                label = "Focus time",
                value = ChirpHelpers.fmtHM(focusMin),
                deltaText = deltaString(focusMin, prevFocusMin, rangeDays, invert = false),
                deltaGood = focusMin >= prevFocusMin,
                modifier = Modifier.weight(1f)
            )
            KpiCard(
                label = "Screen time",
                value = ChirpHelpers.fmtHM(screenMin),
                deltaText = deltaString(screenMin, prevScreenMin, rangeDays, invert = true),
                deltaGood = screenMin <= prevScreenMin,
                modifier = Modifier.weight(1f)
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            KpiCard(
                label = "Distractions",
                value = ChirpHelpers.fmtHM(distMin),
                deltaText = deltaString(distMin, prevDistMin, rangeDays, invert = true),
                deltaGood = distMin <= prevDistMin,
                modifier = Modifier.weight(1f)
            )
            KpiCard(
                label = "Focus streak",
                value = "$streak ${if (streak == 1) "day" else "days"}",
                deltaText = "days with a session",
                deltaGood = null,
                modifier = Modifier.weight(1f)
            )
        }

        // Rewards & Level Card
        ChirpCard(
            modifier = Modifier.fillMaxWidth(),
            borderColor = p.accent.copy(alpha = 0.6f)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        ChirpSectionHeader("Rewards & Level")
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Lv.${rewards.level} · ${rewards.levelTitle}",
                            style = MaterialTheme.typography.headlineSmall,
                            color = p.text
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(99.dp),
                        color = p.accent.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, p.accent)
                    ) {
                        Text(
                            text = "${rewards.totalXp} XP",
                            color = p.coral,
                            fontWeight = FontWeight.Black,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }

                // XP Progress bar
                val xpRatio = (rewards.xpInLevel.toFloat() / rewards.xpForNextLevel.toFloat()).coerceIn(0f, 1f)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(p.alt)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(xpRatio)
                                .height(10.dp)
                                .clip(RoundedCornerShape(99.dp))
                                .background(Brush.horizontalGradient(listOf(p.accent, p.coral)))
                        )
                    }
                    Text(
                        text = "${rewards.xpInLevel} / ${rewards.xpForNextLevel} XP to Level ${rewards.level + 1}",
                        style = MaterialTheme.typography.bodySmall,
                        color = p.muted
                    )
                }

                // Badges grid
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    maxItemsInEachRow = 2,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    rewards.badges.forEach { badge ->
                        BadgeTile(
                            badge = badge,
                            modifier = Modifier.fillMaxWidth(0.48f)
                        )
                    }
                }
            }
        }

        // Daily Screen Time chart
        ChirpCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ChirpSectionHeader("Daily screen time")
                DailyScreenTimeChart(points = dailyPoints)
            }
        }

        // Today's Limits
        ChirpCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ChirpSectionHeader("Today's limits")
                state.groups.forEach { g ->
                    ChirpLimitProgressRow(
                        name = g.name,
                        usedSec = ChirpHelpers.groupUsageSec(g, todayUsage),
                        limitMin = g.limitMin
                    )
                }
            }
        }

        // Top sites/apps
        ChirpCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ChirpSectionHeader("Top apps & sites")
                TopSitesHorizontalChart(items = topBars)
            }
        }

        // Activity by hour
        ChirpCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ChirpSectionHeader("Activity by hour")
                ActivityByHourChart(hourlySeconds = hourlyAgg)
            }
        }

        // Insights card
        ChirpCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ChirpSectionHeader("Focus insights")
                insightsList.forEach { line ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("•", color = p.accent, fontWeight = FontWeight.Black)
                        Text(line, style = MaterialTheme.typography.bodySmall, color = p.text)
                    }
                }
            }
        }

        // Recent Focus Sessions (phone + Chrome combined!)
        ChirpCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ChirpSectionHeader("Recent focus sessions")
                val recent = state.log.asReversed().take(8)
                if (recent.isEmpty()) {
                    Text("No sessions yet.", style = MaterialTheme.typography.bodySmall, color = p.muted)
                } else {
                    val df = SimpleDateFormat("MMM d", Locale.US)
                    val tf = SimpleDateFormat("h:mm a", Locale.US)
                    recent.forEach { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "${df.format(Date(entry.start))} · ${tf.format(Date(entry.start))}",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = p.text
                                )
                                Text(
                                    text = when (entry.source) {
                                        "chrome" -> "Synced from Chrome"
                                        "ios" -> "Synced from iOS"
                                        else -> "Android phone"
                                    },
                                    fontSize = 11.sp,
                                    color = p.muted
                                )
                            }
                            Text(
                                text = ChirpHelpers.fmtHM(entry.minutes),
                                fontWeight = FontWeight.Black,
                                color = p.accent,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
    }

    // Weekly Recap Modal
    if (showRecapModal) {
        val keys7 = ChirpHelpers.dayKeys(7)
        val focus7 = keys7.sumOf { ChirpHelpers.focusMinForDay(state, it) }
        val dist7 = (keys7.sumOf { ChirpHelpers.dayTotals(state, it).second } / 60.0).roundToInt()

        AlertDialog(
            onDismissRequest = { showRecapModal = false },
            containerColor = p.card,
            title = { Text("Your week with Chirp", fontWeight = FontWeight.Black, color = p.text) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Brush.linearGradient(listOf(p.accent.copy(alpha = 0.2f), p.coral.copy(alpha = 0.22f))))
                            .border(1.5.dp, p.coral, RoundedCornerShape(16.dp))
                            .padding(14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "$savedLabel SAVED",
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Black,
                                color = p.coral
                            )
                            Text(
                                text = "By keeping limits active & finishing focus sessions.",
                                style = MaterialTheme.typography.bodySmall,
                                color = p.text,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MiniMetric(ChirpHelpers.fmtHM(focus7), "Focused (7d)", Modifier.weight(1f))
                        MiniMetric(ChirpHelpers.fmtHM(dist7), "Distract (7d)", Modifier.weight(1f))
                        MiniMetric("${streak}d", "Streak", Modifier.weight(1f))
                    }

                    ChirpSectionHeader("Personalized AI/ML recommendations")
                    if (weeklySuggestions.isEmpty()) {
                        Text(
                            text = "No high-usage apps passed the weekly threshold yet. Suggestions appear once weekly usage builds up.",
                            style = MaterialTheme.typography.bodySmall,
                            color = p.muted
                        )
                    } else {
                        weeklySuggestions.forEach { sug ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = p.alt,
                                border = BorderStroke(1.dp, p.line),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(sug.title, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, color = p.text)
                                    Text(sug.detail, fontSize = 11.sp, color = p.muted)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = {
                                                showRecapModal = false
                                                pendingSuggestion = sug
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, p.accent)
                                        ) {
                                            Text("Set limit", fontSize = 12.sp, color = p.accent, fontWeight = FontWeight.Bold)
                                        }
                                        if (sug.suggestBlock) {
                                            Button(
                                                onClick = {
                                                    onApplySuggestedLimit(sug.site, 0, sug.groupId)
                                                    showRecapModal = false
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = p.bad),
                                                shape = RoundedCornerShape(10.dp)
                                            ) {
                                                Text("Block now", fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showRecapModal = false }) {
                    Text("Okay", color = p.accent, fontWeight = FontWeight.Black)
                }
            }
        )
    }

    // Confirm Limit Suggestion Modal
    pendingSuggestion?.let { sug ->
        AlertDialog(
            onDismissRequest = { pendingSuggestion = null },
            containerColor = p.card,
            title = { Text("Limit ${sug.site} to ${sug.limitMin} min/day?", fontWeight = FontWeight.Black, color = p.text) },
            text = {
                Text(
                    "Chirp will add ${sug.site} to \"${sug.groupName}\" and set a ${sug.limitMin} min/day limit across Android and Chrome.",
                    color = p.muted
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onApplySuggestedLimit(sug.site, sug.limitMin, sug.groupId)
                        pendingSuggestion = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = p.accent)
                ) {
                    Text("Okay", color = Color.White, fontWeight = FontWeight.Black)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingSuggestion = null }) {
                    Text("Not now", color = p.muted)
                }
            }
        )
    }
}

@Composable
private fun KpiCard(
    label: String,
    value: String,
    deltaText: String,
    deltaGood: Boolean?,
    modifier: Modifier = Modifier
) {
    val p = ChirpTheme.palette
    ChirpCard(modifier = modifier) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = p.muted)
            Spacer(Modifier.height(4.dp))
            Text(value, fontSize = 24.sp, fontWeight = FontWeight.Black, color = p.text)
            if (deltaText.isNotBlank()) {
                Text(
                    text = deltaText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = when (deltaGood) {
                        true -> p.good
                        false -> p.bad
                        null -> p.muted
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun BadgeTile(
    badge: BadgeItem,
    modifier: Modifier = Modifier
) {
    val p = ChirpTheme.palette
    Surface(
        modifier = modifier.alpha(if (badge.unlocked) 1f else 0.6f),
        shape = RoundedCornerShape(14.dp),
        color = if (badge.unlocked) p.accent.copy(alpha = 0.14f) else p.alt,
        border = BorderStroke(
            width = 1.dp,
            color = if (badge.unlocked) p.accent else p.line
        )
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(if (badge.unlocked) p.good else p.muted.copy(alpha = 0.45f))
                )
                Text(
                    text = badge.title,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 12.sp,
                    color = p.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = badge.subtitle,
                fontSize = 10.sp,
                color = p.muted,
                maxLines = 2
            )
            Spacer(Modifier.height(2.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(p.card)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(badge.progress)
                        .height(5.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(if (badge.unlocked) p.good else p.accent)
                )
            }
            Text(
                text = badge.progressLabel,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = if (badge.unlocked) p.good else p.muted
            )
        }
    }
}

@Composable
private fun MiniMetric(value: String, label: String, modifier: Modifier = Modifier) {
    val p = ChirpTheme.palette
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = p.bg,
        border = BorderStroke(1.dp, p.line)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, fontWeight = FontWeight.Black, fontSize = 15.sp, color = p.text)
            Text(label, fontSize = 10.sp, color = p.muted, fontWeight = FontWeight.Bold)
        }
    }
}

private fun deltaString(cur: Double, prev: Double, rangeDays: Int, invert: Boolean): String {
    if (rangeDays <= 1 || prev <= 0.0) return ""
    val pct = (((cur - prev) / prev) * 100.0).roundToInt()
    val arrow = if (pct >= 0) "▲" else "▼"
    return "$arrow ${abs(pct)}% vs prev ${rangeDays}d"
}
