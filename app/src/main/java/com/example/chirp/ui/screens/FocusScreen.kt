package com.example.chirp.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chirp.R
import com.example.chirp.data.ChirpConfig
import com.example.chirp.data.ChirpHelpers
import com.example.chirp.data.ChirpState
import com.example.chirp.nfc.NfcHardwareStatus
import com.example.chirp.ui.components.ChirpCard
import com.example.chirp.ui.components.ChirpDurationWheel
import com.example.chirp.ui.components.ChirpEmergencyButton
import com.example.chirp.ui.components.ChirpGreetingBanner
import com.example.chirp.ui.components.ChirpLimitProgressRow
import com.example.chirp.ui.components.ChirpNukeButton
import com.example.chirp.ui.components.ChirpPrimaryButton
import com.example.chirp.ui.components.ChirpSectionHeader
import com.example.chirp.ui.components.ChirpStatusPill
import com.example.chirp.ui.components.ChirpThemeTogglePill
import com.example.chirp.ui.theme.ChirpTheme
import kotlin.math.ceil

@Composable
fun FocusScreen(
    state: ChirpState,
    nowMs: Long,
    selectedMinutes: Int,
    onSelectMinutes: (Int) -> Unit,
    hasUsageAccess: Boolean,
    hasBlockerService: Boolean,
    nfcStatus: NfcHardwareStatus,
    cardFeedback: String?,
    cardFeedbackIsError: Boolean,
    onStartSession: (Int) -> Unit,
    onDevEndSession: () -> Unit,
    onActivateNuke: () -> Unit,
    onEmergencyUnlock: () -> Unit,
    onToggleTheme: () -> Unit,
    onOpenUsageSettings: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenSettingsTab: () -> Unit
) {
    val p = ChirpTheme.palette
    val session = state.session
    val nuked = ChirpHelpers.isNuked(state, nowMs)
    val lockedNow = session != null || nuked
    val emergencyLeft = ChirpHelpers.emergencyLeft(state)
    val dayKey = ChirpHelpers.todayKey()
    val dayUsage = state.usage[dayKey].orEmpty()
    val trackedTodayMin = (dayUsage.values.sum() / 60.0).toInt()
    val focusedTodayMin = ChirpHelpers.focusMinForDay(state, dayKey)

    var showNukeConfirm by remember { mutableStateOf(false) }
    var showEmergencyConfirm by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header matching popup.html
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.chirp_logo),
                    contentDescription = "Chirp",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .border(1.5.dp, p.line, RoundedCornerShape(11.dp))
                )
                Text(
                    text = "Chirp",
                    fontWeight = FontWeight.Black,
                    fontSize = 23.sp,
                    color = p.text
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ChirpThemeTogglePill(isDark = state.theme == "dark", onToggle = onToggleTheme)
                ChirpStatusPill(
                    text = if (session != null) "Focusing" else "Idle",
                    active = session != null
                )
            }
        }

        // Greeting banner
        ChirpGreetingBanner(
            greeting = ChirpHelpers.getCustomGreeting(state.settings.userName),
            modifier = Modifier.fillMaxWidth()
        )

        // Setup permissions prompt (only shown until core permissions are granted)
        if (!hasBlockerService || !hasUsageAccess || state.settings.pairedCardUid.isBlank()) {
            ChirpCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = p.accent.copy(alpha = 0.65f)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ChirpSectionHeader("Finish setup")
                    if (!hasBlockerService) {
                        SetupRow(
                            title = "Enable App Blocker",
                            subtitle = "Blocks distracting apps automatically",
                            actionLabel = "Enable",
                            onClick = onOpenAccessibilitySettings
                        )
                    }
                    if (!hasUsageAccess) {
                        SetupRow(
                            title = "Allow Usage Access",
                            subtitle = "Tracks screen time & powers insights",
                            actionLabel = "Allow",
                            onClick = onOpenUsageSettings
                        )
                    }
                    if (state.settings.pairedCardUid.isBlank()) {
                        SetupRow(
                            title = "Pair your RFID/NFC card",
                            subtitle = if (nfcStatus == NfcHardwareStatus.READY) "Tap to lock & unlock like Bloom" else "Check NFC in Settings",
                            actionLabel = "Pair",
                            onClick = onOpenSettingsTab
                        )
                    }
                }
            }
        }

        // Card tap feedback banner
        cardFeedback?.let { msg ->
            val c = if (cardFeedbackIsError) p.bad else p.good
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = c.copy(alpha = 0.12f),
                border = BorderStroke(1.5.dp, c),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = msg,
                    color = c,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    textAlign = TextAlign.Center
                )
            }
        }

        // Main Focus Session card (Idle Wheel OR Active Timer + RFID tap prompt)
        ChirpCard(
            modifier = Modifier.fillMaxWidth(),
            borderColor = if (session != null) p.accent else p.line,
            borderWidth = if (session != null) 2.dp else 1.5.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (session == null) {
                    ChirpSectionHeader(
                        title = "Session length",
                        modifier = Modifier.align(Alignment.Start)
                    )
                    Spacer(Modifier.height(10.dp))
                    ChirpDurationWheel(
                        selectedMinutes = selectedMinutes,
                        onSelect = onSelectMinutes
                    )
                    Spacer(Modifier.height(14.dp))
                    ChirpPrimaryButton(
                        text = "Start focus session",
                        onClick = { onStartSession(selectedMinutes) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (state.settings.pairedCardUid.isNotBlank() && state.settings.tapCardToStart && nfcStatus == NfcHardwareStatus.READY) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Or tap ${state.settings.pairedCardLabel} on the back of your phone to start.",
                            style = MaterialTheme.typography.bodySmall,
                            color = p.muted,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    val clockText = if (session.endsAt != null) {
                        ChirpHelpers.fmtClock(((session.endsAt - nowMs) / 1000.0).coerceAtLeast(0.0))
                    } else {
                        ChirpHelpers.fmtClock(((nowMs - session.startedAt) / 1000.0).coerceAtLeast(0.0))
                    }
                    Text(
                        text = if (session.endsAt != null) "TIME REMAINING" else "FOCUSING",
                        style = MaterialTheme.typography.labelSmall,
                        color = p.muted
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = clockText,
                        fontSize = 48.sp,
                        fontWeight = FontWeight.Black,
                        color = p.coral,
                        letterSpacing = (-1).sp
                    )
                    Spacer(Modifier.height(10.dp))

                    val inf = rememberInfiniteTransition(label = "nfcGlow")
                    val pulseAlpha by inf.animateFloat(
                        initialValue = 0.6f,
                        targetValue = 1f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(1200, easing = FastOutSlowInEasing),
                            repeatMode = RepeatMode.Reverse
                        ),
                        label = "nfcPulse"
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = p.alt,
                        border = BorderStroke(1.5.dp, p.accent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(pulseAlpha)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_nfc_card),
                                contentDescription = null,
                                tint = p.accent,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = "Tap your Chirp card to end & sync Chrome",
                                style = MaterialTheme.typography.labelLarge,
                                color = p.text,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    if (ChirpConfig.DEV_OVERRIDE) {
                        Spacer(Modifier.height(10.dp))
                        TextButton(onClick = onDevEndSession) {
                            Text("Dev override: end now", color = p.muted)
                        }
                    }
                }
            }
        }

        // Daily limits summary
        ChirpCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ChirpSectionHeader("Daily limits")
                if (state.groups.isEmpty()) {
                    Text(
                        text = "No groups yet. Add some in the Limits tab.",
                        style = MaterialTheme.typography.bodySmall,
                        color = p.muted
                    )
                } else {
                    state.groups.forEach { g ->
                        ChirpLimitProgressRow(
                            name = g.name,
                            usedSec = ChirpHelpers.groupUsageSec(g, dayUsage),
                            limitMin = g.limitMin
                        )
                    }
                }
            }
        }

        // Quick stats row matching popup.html
        ChirpCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 14.dp, horizontal = 12.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = trackedTodayMin.toString(),
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Black,
                        color = p.accent
                    )
                    Text("min tracked today", style = MaterialTheme.typography.bodySmall, color = p.muted)
                }
                Box(
                    modifier = Modifier
                        .size(width = 1.dp, height = 38.dp)
                        .background(p.line)
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = focusedTodayMin.toString(),
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Black,
                        color = p.accent
                    )
                    Text("min focused today", style = MaterialTheme.typography.bodySmall, color = p.muted)
                }
            }
        }

        // Nuke Mode & Emergency unlock
        ChirpNukeButton(
            locked = nuked,
            onClick = { showNukeConfirm = true },
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            text = if (nuked) {
                val hrs = ceil((state.nukeUntil - nowMs) / 3600_000.0).toInt().coerceAtLeast(1)
                "Hard-locked for ~${hrs}h across phone & Chrome. No backing out!"
            } else {
                "Locks settings for 24h on both your phone and Chrome."
            },
            style = MaterialTheme.typography.bodySmall,
            color = p.muted,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )

        ChirpEmergencyButton(
            left = emergencyLeft,
            enabled = lockedNow && emergencyLeft > 0,
            onClick = { showEmergencyConfirm = true }
        )
        Text(
            text = when {
                emergencyLeft <= 0 -> "No emergency unlocks left. They reset every Monday."
                !lockedNow -> "Nothing to unlock right now."
                else -> "Lost your card? Ends your session and Nuke Mode right now."
            },
            style = MaterialTheme.typography.bodySmall,
            color = p.muted,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(10.dp))
    }

    if (showNukeConfirm) {
        AlertDialog(
            onDismissRequest = { showNukeConfirm = false },
            containerColor = p.card,
            title = { Text("NUKE THEM?", fontWeight = FontWeight.Black, color = p.text) },
            text = {
                Text(
                    "Hard-lock all limits & settings for 24 hours across your phone and Chrome? You won't be able to undo this (except via an emergency unlock).",
                    color = p.muted
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showNukeConfirm = false
                        onActivateNuke()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = p.nukeBottom)
                ) {
                    Text("Lock for 24h", color = Color.White, fontWeight = FontWeight.Black)
                }
            },
            dismissButton = {
                TextButton(onClick = { showNukeConfirm = false }) {
                    Text("Cancel", color = p.muted)
                }
            }
        )
    }

    if (showEmergencyConfirm) {
        AlertDialog(
            onDismissRequest = { showEmergencyConfirm = false },
            containerColor = p.card,
            title = { Text("Use emergency unlock?", fontWeight = FontWeight.Black, color = p.text) },
            text = {
                Text(
                    "Use 1 of your $emergencyLeft emergency unlocks this week?\n\nThis ends your focus session and turns off Nuke Mode on both your phone and Chrome right now.",
                    color = p.muted
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showEmergencyConfirm = false
                        onEmergencyUnlock()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = p.coral)
                ) {
                    Text("Unlock now", color = Color.White, fontWeight = FontWeight.Black)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEmergencyConfirm = false }) {
                    Text("Cancel", color = p.muted)
                }
            }
        )
    }
}

@Composable
private fun SetupRow(
    title: String,
    subtitle: String,
    actionLabel: String,
    onClick: () -> Unit
) {
    val p = ChirpTheme.palette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(p.alt)
            .border(1.dp, p.line, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, color = p.text)
            Text(subtitle, fontSize = 11.sp, color = p.muted)
        }
        Surface(
            shape = RoundedCornerShape(99.dp),
            color = p.accent
        ) {
            Text(
                text = actionLabel,
                color = Color.White,
                fontWeight = FontWeight.Black,
                fontSize = 11.sp,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
            )
        }
    }
}
