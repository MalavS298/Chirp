package com.example.chirp.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chirp.R
import com.example.chirp.data.ChirpHelpers
import com.example.chirp.data.ChirpState
import com.example.chirp.nfc.NfcHardwareStatus
import com.example.chirp.ui.components.ChirpCard
import com.example.chirp.ui.components.ChirpPrimaryButton
import com.example.chirp.ui.components.ChirpSectionHeader
import com.example.chirp.ui.components.ChirpStatusPill
import com.example.chirp.ui.theme.ChirpTheme

@Composable
fun SettingsScreen(
    state: ChirpState,
    nfcStatus: NfcHardwareStatus,
    pairingCard: Boolean,
    hasUsageAccess: Boolean,
    hasBlockerService: Boolean,
    cardFeedback: String?,
    cardFeedbackIsError: Boolean,
    onTogglePairingMode: (Boolean) -> Unit,
    onUpdateCardSettings: (tapToStart: Boolean?, requireForSettings: Boolean?, label: String?) -> Unit,
    onUnpairCard: () -> Unit,
    onSaveUserName: (String) -> Unit,
    onToggleTheme: () -> Unit,
    onOpenNfcSettings: () -> Unit,
    onOpenUsageSettings: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onExportJson: () -> Unit,
    onResetData: () -> Unit,
    onSignOut: () -> Unit
) {
    val p = ChirpTheme.palette
    val nuked = ChirpHelpers.isNuked(state)
    val locked = ChirpHelpers.isLocked(state)

    var nameInput by remember(state.settings.userName) { mutableStateOf(state.settings.userName) }
    var cardLabelInput by remember(state.settings.pairedCardLabel) { mutableStateOf(state.settings.pairedCardLabel) }
    var showSignOutConfirm by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }

    val auth = state.auth
    val syncStatus = state.syncStatus
    val badgeText = when {
        auth == null -> "Signed out"
        auth.mode == "supabase" && syncStatus != null && !syncStatus.ok -> "Sync error"
        auth.mode == "supabase" -> "Synced"
        else -> "Local only"
    }
    val syncOk = auth?.mode == "supabase" && (syncStatus == null || syncStatus.ok)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Settings",
            style = MaterialTheme.typography.headlineMedium,
            color = p.text
        )

        // Account Card
        ChirpCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ChirpSectionHeader("Account & Sync")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.chirp_logo),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(50.dp)
                            .clip(RoundedCornerShape(15.dp))
                            .border(2.dp, p.line, RoundedCornerShape(15.dp))
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = auth?.user?.name?.ifBlank { "Chirp friend" } ?: "Chirp friend",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Black,
                            color = p.text
                        )
                        Text(
                            text = auth?.user?.email.orEmpty(),
                            fontSize = 12.sp,
                            color = p.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    ChirpStatusPill(text = badgeText, active = syncOk)
                }

                Text(
                    text = when {
                        syncStatus == null -> "Syncs automatically with Chrome. Waiting for first sync…"
                        syncStatus.ok -> "Auto-synced ${ChirpHelpers.formatAgo(syncStatus.at)}. Your Chrome extension uses this same account."
                        else -> "Last sync failed: ${syncStatus.error}. Retrying automatically…"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = p.muted
                )

                OutlinedButton(
                    onClick = { showSignOutConfirm = true },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.5.dp, p.bad.copy(alpha = 0.5f))
                ) {
                    Text("Sign out", color = p.bad, fontWeight = FontWeight.ExtraBold)
                }
            }
        }

        // Chirp RFID/NFC Card (Bloom-style hardware lock)
        ChirpCard(
            modifier = Modifier.fillMaxWidth(),
            borderColor = if (pairingCard) p.accent else p.line,
            borderWidth = if (pairingCard) 2.dp else 1.5.dp
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_nfc_card),
                            contentDescription = null,
                            tint = p.accent,
                            modifier = Modifier.size(20.dp)
                        )
                        ChirpSectionHeader("RFID / NFC Card Lock")
                    }
                    ChirpStatusPill(
                        text = when (nfcStatus) {
                            NfcHardwareStatus.READY -> if (state.settings.pairedCardUid.isNotBlank()) "Paired" else "NFC Ready"
                            NfcHardwareStatus.DISABLED -> "NFC Off"
                            NfcHardwareStatus.UNAVAILABLE -> "No NFC"
                        },
                        active = nfcStatus == NfcHardwareStatus.READY && state.settings.pairedCardUid.isNotBlank()
                    )
                }

                Text(
                    text = if (state.settings.pairedCardUid.isBlank()) {
                        "Pair any physical RFID/NFC card, key fob, or tag. Once paired, tapping it unlocks focus sessions on both Android and Chrome."
                    } else {
                        "Paired Card UID: ${ChirpHelpers.maskUid(state.settings.pairedCardUid)}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = p.muted
                )

                if (nfcStatus == NfcHardwareStatus.DISABLED) {
                    OutlinedButton(
                        onClick = onOpenNfcSettings,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.5.dp, p.coral)
                    ) {
                        Text("Turn on NFC in Settings", color = p.coral, fontWeight = FontWeight.ExtraBold)
                    }
                } else if (nfcStatus == NfcHardwareStatus.UNAVAILABLE) {
                    Text(
                        text = "This device or emulator doesn't expose NFC hardware. Emergency unlocks remain available.",
                        style = MaterialTheme.typography.bodySmall,
                        color = p.coral
                    )
                }

                if (pairingCard) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = p.accent.copy(alpha = 0.14f),
                        border = BorderStroke(1.5.dp, p.accent),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Hold your RFID/NFC card against the back of your phone now…",
                            color = p.text,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                cardFeedback?.let { msg ->
                    Text(
                        text = msg,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (cardFeedbackIsError) p.bad else p.good
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ChirpPrimaryButton(
                        text = if (pairingCard) "Cancel pairing" else if (state.settings.pairedCardUid.isBlank()) "Pair card" else "Re-pair card",
                        enabled = nfcStatus == NfcHardwareStatus.READY && !locked,
                        height = 44.dp,
                        onClick = { onTogglePairingMode(!pairingCard) },
                        modifier = Modifier.weight(1f)
                    )
                    if (state.settings.pairedCardUid.isNotBlank() && !locked) {
                        OutlinedButton(
                            onClick = onUnpairCard,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.5.dp, p.line)
                        ) {
                            Text("Remove", color = p.muted, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }

                OutlinedTextField(
                    value = cardLabelInput,
                    onValueChange = {
                        cardLabelInput = it
                        onUpdateCardSettings(null, null, it)
                    },
                    label = { Text("Card nickname") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = p.accent,
                        unfocusedBorderColor = p.line
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                ToggleRow(
                    title = "Tap card to start session",
                    subtitle = "When idle, tap your card to begin a focus session immediately.",
                    checked = state.settings.tapCardToStart,
                    onCheckedChange = { onUpdateCardSettings(it, null, null) }
                )

                ToggleRow(
                    title = "Always require card to edit limits",
                    subtitle = "Like Bloom — lock the Limits tab even outside focus sessions.",
                    checked = state.settings.requireCardForSettings,
                    enabled = !locked,
                    onCheckedChange = { onUpdateCardSettings(null, it, null) }
                )
            }
        }

        // Android Permissions Card
        ChirpCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ChirpSectionHeader("App Blocking Permissions")
                PermissionRow(
                    title = "Accessibility App Blocker",
                    granted = hasBlockerService,
                    onClick = onOpenAccessibilitySettings
                )
                PermissionRow(
                    title = "Usage Access (Screen Time)",
                    granted = hasUsageAccess,
                    onClick = onOpenUsageSettings
                )
            }
        }

        // Profile & Appearance
        ChirpCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ChirpSectionHeader("Profile & Theme")
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text("Your name (custom greeting)") },
                    placeholder = { Text("e.g. Alex") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = p.accent,
                        unfocusedBorderColor = p.line
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                ChirpPrimaryButton(
                    text = "Save settings",
                    height = 44.dp,
                    onClick = { onSaveUserName(nameInput) },
                    modifier = Modifier.fillMaxWidth()
                )

                ToggleRow(
                    title = "Dark theme",
                    subtitle = "Switch between warm cream and espresso dark mode.",
                    checked = state.theme == "dark",
                    onCheckedChange = { onToggleTheme() }
                )
            }
        }

        // Data Card
        ChirpCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ChirpSectionHeader("Your Data")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = onExportJson,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.5.dp, p.line)
                    ) {
                        Text("Export JSON", color = p.text, fontWeight = FontWeight.ExtraBold)
                    }
                    OutlinedButton(
                        onClick = { showResetConfirm = true },
                        enabled = !nuked,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.5.dp, if (nuked) p.line else p.bad.copy(alpha = 0.5f))
                    ) {
                        Text("Reset history", color = if (nuked) p.muted else p.bad, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
    }

    if (showSignOutConfirm) {
        AlertDialog(
            onDismissRequest = { showSignOutConfirm = false },
            containerColor = p.card,
            title = { Text("Sign out of Chirp?", fontWeight = FontWeight.Black, color = p.text) },
            text = { Text("Your local settings stay safe, and you can sign back in anytime.", color = p.muted) },
            confirmButton = {
                TextButton(onClick = {
                    showSignOutConfirm = false
                    onSignOut()
                }) {
                    Text("Sign out", color = p.bad, fontWeight = FontWeight.Black)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutConfirm = false }) {
                    Text("Cancel", color = p.muted)
                }
            }
        )
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            containerColor = p.card,
            title = { Text("Reset all usage data?", fontWeight = FontWeight.Black, color = p.text) },
            text = { Text("Delete all local usage history and session logs?", color = p.muted) },
            confirmButton = {
                TextButton(onClick = {
                    showResetConfirm = false
                    onResetData()
                }) {
                    Text("Reset", color = p.bad, fontWeight = FontWeight.Black)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text("Cancel", color = p.muted)
                }
            }
        )
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    val p = ChirpTheme.palette
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = p.text)
            Text(subtitle, fontSize = 11.sp, color = p.muted)
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedTrackColor = p.accent, checkedThumbColor = Color.White)
        )
    }
}

@Composable
private fun PermissionRow(
    title: String,
    granted: Boolean,
    onClick: () -> Unit
) {
    val p = ChirpTheme.palette
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = p.text)
            Text(
                text = if (granted) "Enabled" else "Required for full protection",
                fontSize = 11.sp,
                color = if (granted) p.good else p.muted
            )
        }
        OutlinedButton(
            onClick = onClick,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.5.dp, if (granted) p.good else p.accent)
        ) {
            Text(
                text = if (granted) "Active" else "Enable",
                color = if (granted) p.good else p.accent,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 12.sp
            )
        }
    }
}
