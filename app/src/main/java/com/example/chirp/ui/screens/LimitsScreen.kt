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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chirp.data.ChirpHelpers
import com.example.chirp.data.ChirpState
import com.example.chirp.data.DomainAppMapper
import com.example.chirp.data.InstalledAppInfo
import com.example.chirp.data.LimitGroup
import com.example.chirp.ui.components.ChirpCard
import com.example.chirp.ui.components.ChirpPrimaryButton
import com.example.chirp.ui.components.ChirpSectionHeader
import com.example.chirp.ui.theme.ChirpTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LimitsScreen(
    state: ChirpState,
    settingsCardUnlocked: Boolean,
    onRequestCardUnlockForSettings: () -> Unit,
    onSaveGroups: (List<LimitGroup>) -> Unit
) {
    val p = ChirpTheme.palette
    val context = LocalContext.current

    val sessionOrNukeLocked = ChirpHelpers.isLocked(state)
    val needsCardUnlock = !sessionOrNukeLocked && state.settings.requireCardForSettings && state.settings.pairedCardUid.isNotBlank() && !settingsCardUnlocked
    val locked = sessionOrNukeLocked || needsCardUnlock

    var draft by remember(state.groups) { mutableStateOf(state.groups) }
    var savedBanner by remember { mutableStateOf(false) }
    var pickerGroupId by remember { mutableStateOf<String?>(null) }
    var installedApps by remember { mutableStateOf<List<InstalledAppInfo>>(emptyList()) }
    var deleteTarget by remember { mutableStateOf<LimitGroup?>(null) }

    LaunchedEffect(pickerGroupId) {
        if (pickerGroupId != null && installedApps.isEmpty()) {
            installedApps = withContext(Dispatchers.IO) {
                DomainAppMapper.getInstalledLaunchableApps(context)
            }
        }
    }

    val dayUsage = state.usage[ChirpHelpers.todayKey()].orEmpty()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Apps & Limits",
                style = MaterialTheme.typography.headlineMedium,
                color = p.text
            )
            OutlinedButton(
                onClick = {
                    val newG = LimitGroup(
                        id = "g${System.currentTimeMillis()}",
                        name = "New group",
                        limitMin = 60,
                        sites = emptyList()
                    )
                    draft = draft + newG
                },
                enabled = !locked,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.5.dp, if (locked) p.line else p.accent)
            ) {
                Text("+ Group", color = if (locked) p.muted else p.accent, fontWeight = FontWeight.ExtraBold)
            }
        }

        Text(
            text = "Give each group a daily time limit. Sites sync directly with Google Chrome and automatically map to matching Android apps.",
            style = MaterialTheme.typography.bodySmall,
            color = p.muted
        )

        if (sessionOrNukeLocked) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = p.coral.copy(alpha = 0.14f),
                border = BorderStroke(1.5.dp, p.coral),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Settings are locked during a focus session or Nuke Mode.",
                    color = p.coral,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(12.dp)
                )
            }
        } else if (needsCardUnlock) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = p.accent.copy(alpha = 0.14f),
                border = BorderStroke(1.5.dp, p.accent),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onRequestCardUnlockForSettings)
            ) {
                Text(
                    text = "Card Lock active — tap your Chirp RFID card on your phone to unlock limit editing.",
                    color = p.text,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        if (savedBanner) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = p.good.copy(alpha = 0.14f),
                border = BorderStroke(1.5.dp, p.good),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Saved & synced with Chrome ✓",
                    color = p.good,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        draft.forEach { group ->
            val usedSec = ChirpHelpers.groupUsageSec(group, dayUsage)
            var newSiteText by remember(group.id) { mutableStateOf("") }
            val limitOn = group.limitMin != null

            ChirpCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = group.name,
                            onValueChange = { updated ->
                                draft = draft.map { if (it.id == group.id) it.copy(name = updated) else it }
                            },
                            enabled = !locked,
                            singleLine = true,
                            label = { Text("Group name") },
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = p.accent,
                                unfocusedBorderColor = p.line,
                                focusedTextColor = p.text,
                                unfocusedTextColor = p.text
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        TextButton(
                            onClick = { deleteTarget = group },
                            enabled = !locked
                        ) {
                            Text("Delete", color = if (locked) p.muted else p.bad, fontWeight = FontWeight.ExtraBold)
                        }
                    }

                    // Daily limit toggle + hr/min inputs
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Daily limit",
                            fontWeight = FontWeight.ExtraBold,
                            color = p.text
                        )
                        Switch(
                            checked = limitOn,
                            enabled = !locked,
                            onCheckedChange = { on ->
                                draft = draft.map {
                                    if (it.id == group.id) it.copy(limitMin = if (on) 60 else null) else it
                                }
                            },
                            colors = SwitchDefaults.colors(checkedTrackColor = p.accent, checkedThumbColor = Color.White)
                        )
                    }

                    if (limitOn) {
                        val total = group.limitMin ?: 60
                        val hr = total / 60
                        val min = total % 60
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = hr.toString(),
                                onValueChange = { v ->
                                    val newHr = v.filter { it.isDigit() }.toIntOrNull() ?: 0
                                    draft = draft.map {
                                        if (it.id == group.id) it.copy(limitMin = newHr * 60 + min) else it
                                    }
                                },
                                enabled = !locked,
                                singleLine = true,
                                label = { Text("hr") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.width(74.dp)
                            )
                            OutlinedTextField(
                                value = min.toString(),
                                onValueChange = { v ->
                                    val newMin = (v.filter { it.isDigit() }.toIntOrNull() ?: 0).coerceIn(0, 59)
                                    draft = draft.map {
                                        if (it.id == group.id) it.copy(limitMin = hr * 60 + newMin) else it
                                    }
                                },
                                enabled = !locked,
                                singleLine = true,
                                label = { Text("min") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.width(74.dp)
                            )
                            val leftSec = (total * 60.0 - usedSec).coerceAtLeast(0.0)
                            Text(
                                text = "Left today:\n${ChirpHelpers.fmtClock(leftSec)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = p.muted
                            )
                        }
                    }

                    // Linked Chrome domains
                    ChirpSectionHeader("Linked web domains (synced with Chrome)")
                    if (group.sites.isEmpty()) {
                        Text("No domains yet.", style = MaterialTheme.typography.bodySmall, color = p.muted)
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            group.sites.forEach { domain ->
                                Surface(
                                    shape = RoundedCornerShape(99.dp),
                                    color = p.alt,
                                    border = BorderStroke(1.dp, p.line)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(domain, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = p.text)
                                        if (!locked) {
                                            Text(
                                                text = "×",
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Black,
                                                color = p.muted,
                                                modifier = Modifier
                                                    .clickable {
                                                        draft = draft.map {
                                                            if (it.id == group.id) it.copy(sites = it.sites - domain) else it
                                                        }
                                                    }
                                                    .padding(horizontal = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Add web domain input
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = newSiteText,
                            onValueChange = { newSiteText = it },
                            enabled = !locked,
                            placeholder = { Text("e.g. netflix.com") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = {
                                val d = ChirpHelpers.normalizeDomain(newSiteText)
                                if (d.isNotEmpty() && d !in group.sites) {
                                    draft = draft.map {
                                        if (it.id == group.id) it.copy(sites = it.sites + d) else it
                                    }
                                }
                                newSiteText = ""
                            },
                            enabled = !locked,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.5.dp, p.line)
                        ) {
                            Text("Add", color = p.text, fontWeight = FontWeight.ExtraBold)
                        }
                    }

                    // Extra Android apps section
                    val extraCount = group.androidPackages.size
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            ChirpSectionHeader("Android apps")
                            Text(
                                text = if (extraCount == 0) {
                                    "Auto-matched from domains above"
                                } else {
                                    "Auto-matched + $extraCount extra selected"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = p.muted
                            )
                        }
                        OutlinedButton(
                            onClick = { pickerGroupId = group.id },
                            enabled = !locked,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.5.dp, if (locked) p.line else p.accent)
                        ) {
                            Text("Pick apps", color = if (locked) p.muted else p.accent, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
            }
        }

        ChirpPrimaryButton(
            text = "Save changes",
            enabled = !locked,
            onClick = {
                onSaveGroups(draft)
                savedBanner = true
            },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(10.dp))
    }

    // Delete group confirmation
    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = p.card,
            title = { Text("Delete \"${target.name}\"?", fontWeight = FontWeight.Black, color = p.text) },
            text = { Text("This removes the group from both Android and Chrome when you save.", color = p.muted) },
            confirmButton = {
                TextButton(onClick = {
                    draft = draft.filterNot { it.id == target.id }
                    deleteTarget = null
                }) {
                    Text("Delete", color = p.bad, fontWeight = FontWeight.Black)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text("Cancel", color = p.muted)
                }
            }
        )
    }

    // Installed Android Apps Picker Dialog
    pickerGroupId?.let { gid ->
        val group = draft.firstOrNull { it.id == gid }
        if (group != null) {
            var search by remember { mutableStateOf("") }
            val filtered = installedApps.filter {
                search.isBlank() ||
                    it.label.contains(search, ignoreCase = true) ||
                    it.packageName.contains(search, ignoreCase = true)
            }
            AlertDialog(
                onDismissRequest = { pickerGroupId = null },
                containerColor = p.card,
                title = {
                    Text("Block apps in \"${group.name}\"", fontWeight = FontWeight.Black, color = p.text)
                },
                text = {
                    Column(modifier = Modifier.height(360.dp)) {
                        OutlinedTextField(
                            value = search,
                            onValueChange = { search = it },
                            placeholder = { Text("Search installed apps…") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(10.dp))
                        if (installedApps.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text("Loading apps…", color = p.muted)
                            }
                        } else {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                items(filtered, key = { it.packageName }) { appInfo ->
                                    val domain = appInfo.mappedDomain
                                    val matchedByDomain = domain != null && group.sites.any { ChirpHelpers.siteMatch(domain, it) }
                                    val checked = matchedByDomain || appInfo.packageName in group.androidPackages
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                draft = draft.map { g ->
                                                    if (g.id != gid) return@map g
                                                    if (checked) {
                                                        g.copy(
                                                            androidPackages = g.androidPackages - appInfo.packageName,
                                                            sites = if (domain != null) g.sites - domain else g.sites
                                                        )
                                                    } else {
                                                        if (domain != null && domain !in g.sites) {
                                                            g.copy(sites = g.sites + domain)
                                                        } else {
                                                            g.copy(androidPackages = g.androidPackages + appInfo.packageName)
                                                        }
                                                    }
                                                }
                                            }
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = checked,
                                            onCheckedChange = null,
                                            colors = CheckboxDefaults.colors(checkedColor = p.accent)
                                        )
                                        Spacer(Modifier.size(6.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = appInfo.label,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                color = p.text,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (domain != null) {
                                                Text(
                                                    text = "Links with $domain on Chrome",
                                                    fontSize = 11.sp,
                                                    color = p.accent,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            } else {
                                                Text(
                                                    text = appInfo.packageName,
                                                    fontSize = 10.sp,
                                                    color = p.muted,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { pickerGroupId = null }) {
                        Text("Done", color = p.accent, fontWeight = FontWeight.Black)
                    }
                }
            )
        }
    }
}
