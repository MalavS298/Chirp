package com.example.chirp

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chirp.data.UsageStatsTracker
import com.example.chirp.nfc.NfcHardwareStatus
import com.example.chirp.nfc.NfcHelper
import com.example.chirp.ui.components.AmbientOrbsBackground
import com.example.chirp.ui.components.ConfettiOverlay
import com.example.chirp.ui.screens.FocusScreen
import com.example.chirp.ui.screens.InsightsScreen
import com.example.chirp.ui.screens.LimitsScreen
import com.example.chirp.ui.screens.LoginScreen
import com.example.chirp.ui.screens.SettingsScreen
import com.example.chirp.ui.theme.ChirpTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class ChirpTab(val label: String, val iconRes: Int) {
    FOCUS("Focus", R.drawable.ic_nav_focus),
    INSIGHTS("Insights", R.drawable.ic_nav_insights),
    LIMITS("Limits", R.drawable.ic_nav_limits),
    SETTINGS("Settings", R.drawable.ic_nav_settings)
}

class MainActivity : ComponentActivity() {

    private var selectedMinutes by mutableIntStateOf(60)
    private var pairingCardMode by mutableStateOf(false)
    private var waitingForSettingsCardUnlock by mutableStateOf(false)
    private var settingsCardUnlocked by mutableStateOf(false)
    private var cardFeedback by mutableStateOf<String?>(null)
    private var cardFeedbackIsError by mutableStateOf(false)
    private var confettiTrigger by mutableIntStateOf(0)

    private var hasUsageAccess by mutableStateOf(false)
    private var hasBlockerService by mutableStateOf(false)
    private var nfcStatus by mutableStateOf(NfcHardwareStatus.UNAVAILABLE)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        handleNfcIntent(intent)

        setContent {
            val app = application as ChirpApplication
            val state by app.storage.state.collectAsState()
            val scope = rememberCoroutineScope()
            var activeTab by remember { mutableStateOf(ChirpTab.FOCUS) }
            var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

            // Live 1s clock tick + expiry check
            LaunchedEffect(Unit) {
                while (true) {
                    nowMs = System.currentTimeMillis()
                    app.checkExpiredSession()
                    delay(1000L)
                }
            }

            // Periodic Supabase sync every 5s while signed in (mirrors Chrome extension's 4s pull)
            LaunchedEffect(state.auth?.user?.id) {
                if (state.auth != null) {
                    app.refreshUsageStats()
                    app.syncManager.run(force = true)
                    while (true) {
                        delay(5000L)
                        app.syncManager.run(force = false)
                    }
                }
            }

            // Auto-clear card feedback after 4 seconds
            LaunchedEffect(cardFeedback) {
                if (cardFeedback != null) {
                    delay(4000L)
                    cardFeedback = null
                }
            }

            // Lock settings card-unlock again whenever a focus session starts
            LaunchedEffect(state.session != null) {
                if (state.session != null) settingsCardUnlocked = false
            }

            ChirpTheme(darkTheme = state.theme == "dark") {
                val p = ChirpTheme.palette
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(p.bg)
                ) {
                    AmbientOrbsBackground()

                    if (state.auth == null) {
                        LoginScreen(
                            isDark = state.theme == "dark",
                            onToggleTheme = { app.toggleTheme() },
                            onSignIn = { email, pw -> app.signIn(email, pw) },
                            onSignUp = { name, email, pw -> app.signUp(name, email, pw) },
                            onRecover = { email -> app.authClient.recover(email) },
                            onSuccessConfetti = { confettiTrigger++ }
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .statusBarsPadding()
                                .navigationBarsPadding()
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                when (activeTab) {
                                    ChirpTab.FOCUS -> FocusScreen(
                                        state = state,
                                        nowMs = nowMs,
                                        selectedMinutes = selectedMinutes,
                                        onSelectMinutes = { selectedMinutes = it },
                                        hasUsageAccess = hasUsageAccess,
                                        hasBlockerService = hasBlockerService,
                                        nfcStatus = nfcStatus,
                                        cardFeedback = cardFeedback,
                                        cardFeedbackIsError = cardFeedbackIsError,
                                        onStartSession = { mins ->
                                            app.startSession(mins)
                                            confettiTrigger++
                                        },
                                        onDevEndSession = { app.endSession() },
                                        onActivateNuke = { app.activateNuke() },
                                        onEmergencyUnlock = {
                                            val res = app.emergencyUnlock()
                                            cardFeedbackIsError = !res.ok
                                            cardFeedback = if (res.ok) {
                                                "Emergency unlock used (${res.left} left this week)."
                                            } else {
                                                "No emergency unlocks left this week."
                                            }
                                        },
                                        onToggleTheme = { app.toggleTheme() },
                                        onOpenUsageSettings = { openUsageSettings() },
                                        onOpenAccessibilitySettings = { openAccessibilitySettings() },
                                        onOpenSettingsTab = { activeTab = ChirpTab.SETTINGS }
                                    )

                                    ChirpTab.INSIGHTS -> InsightsScreen(
                                        state = state,
                                        onApplySuggestedLimit = { site, limitMin, groupId ->
                                            app.applySuggestedLimit(site, limitMin, groupId)
                                        },
                                        onRefreshUsage = {
                                            scope.launch {
                                                app.refreshUsageStats()
                                                app.syncManager.run(force = true)
                                            }
                                        }
                                    )

                                    ChirpTab.LIMITS -> LimitsScreen(
                                        state = state,
                                        settingsCardUnlocked = settingsCardUnlocked,
                                        onRequestCardUnlockForSettings = {
                                            waitingForSettingsCardUnlock = true
                                            cardFeedbackIsError = false
                                            cardFeedback = "Hold your Chirp RFID card to the back of your phone to unlock settings."
                                        },
                                        onSaveGroups = { groups ->
                                            app.saveGroups(groups)
                                            confettiTrigger++
                                        }
                                    )

                                    ChirpTab.SETTINGS -> SettingsScreen(
                                        state = state,
                                        nfcStatus = nfcStatus,
                                        pairingCard = pairingCardMode,
                                        hasUsageAccess = hasUsageAccess,
                                        hasBlockerService = hasBlockerService,
                                        cardFeedback = cardFeedback,
                                        cardFeedbackIsError = cardFeedbackIsError,
                                        onTogglePairingMode = { enable ->
                                            pairingCardMode = enable
                                            if (enable) cardFeedback = null
                                        },
                                        onUpdateCardSettings = { tapToStart, requireForSettings, label ->
                                            app.updateCardSettings(tapToStart, requireForSettings, label)
                                        },
                                        onUnpairCard = {
                                            app.unpairCard()
                                            cardFeedbackIsError = false
                                            cardFeedback = "Card removed."
                                        },
                                        onSaveUserName = { name ->
                                            app.updateUserName(name)
                                            confettiTrigger++
                                        },
                                        onToggleTheme = { app.toggleTheme() },
                                        onOpenNfcSettings = { openNfcSettings() },
                                        onOpenUsageSettings = { openUsageSettings() },
                                        onOpenAccessibilitySettings = { openAccessibilitySettings() },
                                        onExportJson = { exportJsonShare(app.storage.exportJson()) },
                                        onResetData = { app.resetData() },
                                        onSignOut = {
                                            scope.launch { app.authClient.signOut() }
                                        }
                                    )
                                }
                            }

                            // Playful Chirp Bottom Navigation Bar
                            Surface(
                                color = p.card,
                                border = BorderStroke(1.dp, p.line),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                shape = RoundedCornerShape(22.dp),
                                shadowElevation = if (p.isDark) 8.dp else 4.dp
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 6.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceAround,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ChirpTab.entries.forEach { tab ->
                                        val selected = activeTab == tab
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(16.dp))
                                                .background(
                                                    if (selected) p.accent.copy(alpha = 0.16f)
                                                    else Color.Transparent
                                                )
                                                .clickable {
                                                    activeTab = tab
                                                    scope.launch {
                                                        app.refreshUsageStats()
                                                        app.syncManager.run(force = true)
                                                    }
                                                }
                                                .padding(vertical = 8.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Icon(
                                                    painter = painterResource(id = tab.iconRes),
                                                    contentDescription = tab.label,
                                                    tint = if (selected) p.coral else p.muted,
                                                    modifier = Modifier.size(21.dp)
                                                )
                                                Text(
                                                    text = tab.label,
                                                    fontSize = 11.sp,
                                                    fontWeight = if (selected) FontWeight.Black else FontWeight.Bold,
                                                    color = if (selected) p.coral else p.muted
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Celebratory confetti layer on top
                    ConfettiOverlay(triggerKey = confettiTrigger)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val app = application as ChirpApplication
        hasUsageAccess = UsageStatsTracker.hasUsageAccess(this)
        hasBlockerService = app.isBlockerServiceEnabled(this)
        nfcStatus = NfcHelper.status(this)
        NfcHelper.enableReaderMode(this) { uid -> onCardUidScanned(uid) }
        if (app.storage.current.auth != null) {
            app.appScope.launch {
                app.refreshUsageStats()
                app.syncManager.run(force = true)
            }
        }
    }

    override fun onPause() {
        NfcHelper.disableReaderMode(this)
        super.onPause()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleNfcIntent(intent)
    }

    private fun handleNfcIntent(intent: Intent?) {
        val uid = NfcHelper.extractUidFromIntent(intent) ?: return
        onCardUidScanned(uid)
    }

    private fun onCardUidScanned(uid: String) {
        val app = application as ChirpApplication
        val res = app.handleCardTap(
            uid = uid,
            pairingMode = pairingCardMode,
            selectedStartMinutes = selectedMinutes,
            unlockingSettings = waitingForSettingsCardUnlock
        )
        when (res) {
            is CardActionResult.Paired -> {
                pairingCardMode = false
                cardFeedbackIsError = false
                cardFeedback = "Chirp card paired! Tap it anytime to lock or unlock."
                confettiTrigger++
            }
            is CardActionResult.SessionStarted -> {
                cardFeedbackIsError = false
                cardFeedback = if (res.minutes > 0) "Focus session started (${res.minutes}m)!" else "Focus session started until card tap!"
                confettiTrigger++
            }
            is CardActionResult.SessionEnded -> {
                cardFeedbackIsError = false
                cardFeedback = "Card accepted! Session ended (${res.minutes}m) & synced to Chrome."
                confettiTrigger++
            }
            is CardActionResult.SettingsUnlocked -> {
                waitingForSettingsCardUnlock = false
                settingsCardUnlocked = true
                cardFeedbackIsError = false
                cardFeedback = "Settings unlocked for editing!"
            }
            is CardActionResult.WrongCard -> {
                cardFeedbackIsError = true
                cardFeedback = "That's not your paired Chirp card."
            }
            is CardActionResult.NoActionNeeded -> Unit
        }
    }

    private fun openUsageSettings() {
        try {
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        } catch (_: Exception) {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    private fun openAccessibilitySettings() {
        try {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        } catch (_: Exception) {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    private fun openNfcSettings() {
        try {
            startActivity(Intent(Settings.ACTION_NFC_SETTINGS))
        } catch (_: Exception) {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    private fun exportJsonShare(json: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_SUBJECT, "chirp-data.json")
            putExtra(Intent.EXTRA_TEXT, json)
        }
        startActivity(Intent.createChooser(intent, "Export Chirp data"))
    }
}
