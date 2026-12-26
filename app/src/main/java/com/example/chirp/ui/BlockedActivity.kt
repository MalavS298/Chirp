package com.example.chirp.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chirp.CardActionResult
import com.example.chirp.ChirpApplication
import com.example.chirp.R
import com.example.chirp.data.ChirpHelpers
import com.example.chirp.nfc.NfcHelper
import com.example.chirp.ui.components.AmbientOrbsBackground
import com.example.chirp.ui.components.ChirpCard
import com.example.chirp.ui.components.ChirpPrimaryButton
import com.example.chirp.ui.theme.ChirpTheme
import kotlinx.coroutines.delay

/**
 * Fullscreen Chirp focus shield shown over blocked apps (matching blocked.html / blocked.js).
 * Listens directly for the user's paired NFC/RFID card to unlock and end the session across
 * both Android and Chrome!
 */
class BlockedActivity : ComponentActivity() {

    private var feedbackMessage by mutableStateOf<String?>(null)
    private var feedbackIsError by mutableStateOf(false)
    private var unlockedByEmergency by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                goHome()
            }
        })

        val appLabel = intent.getStringExtra(EXTRA_APP_LABEL) ?: "This app"
        val groupName = intent.getStringExtra(EXTRA_GROUP_NAME) ?: "Distractions"

        setContent {
            val app = application as ChirpApplication
            val state by app.storage.state.collectAsState()
            val darkTheme = state.theme == "dark"

            var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
            var showEmergencyDialog by remember { mutableStateOf(false) }

            LaunchedEffect(Unit) {
                while (true) {
                    nowMs = System.currentTimeMillis()
                    app.checkExpiredSession()
                    delay(1000L)
                }
            }

            // Periodic Supabase sync every 5s while signed in
            LaunchedEffect(state.auth?.user?.id) {
                if (state.auth != null) {
                    app.syncManager.run(force = true)
                    while (true) {
                        delay(5000L)
                        app.syncManager.run(force = false)
                    }
                }
            }

            ChirpTheme(darkTheme = darkTheme) {
                val p = ChirpTheme.palette
                val session = state.session
                val nuked = ChirpHelpers.isNuked(state, nowMs)
                val lockedNow = session != null || nuked
                val left = ChirpHelpers.emergencyLeft(state)

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(p.bg)
                ) {
                    AmbientOrbsBackground()

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .padding(horizontal = 24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        val inf = rememberInfiniteTransition(label = "blockedBob")
                        val bobY by inf.animateFloat(
                            initialValue = 0f,
                            targetValue = -8f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(2200, easing = FastOutSlowInEasing),
                                repeatMode = RepeatMode.Reverse
                            ),
                            label = "bobY"
                        )

                        ChirpCard(
                            modifier = Modifier.fillMaxWidth(),
                            borderColor = p.coral.copy(alpha = 0.7f),
                            borderWidth = 2.dp
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.chirp_logo),
                                    contentDescription = "Chirp",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(92.dp)
                                        .offset(y = bobY.dp)
                                        .clip(RoundedCornerShape(24.dp))
                                        .border(2.dp, p.line, RoundedCornerShape(24.dp))
                                )

                                Spacer(Modifier.height(16.dp))

                                Text(
                                    text = if (unlockedByEmergency) "Unlocked!" else "Stay focused!",
                                    style = MaterialTheme.typography.displaySmall,
                                    color = p.text,
                                    textAlign = TextAlign.Center
                                )

                                Spacer(Modifier.height(8.dp))

                                Text(
                                    text = when {
                                        unlockedByEmergency -> "Emergency unlock used. You can reopen $appLabel now."
                                        session != null -> "$appLabel is blocked during your focus session."
                                        else -> "You've reached your daily limit for $groupName."
                                    },
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = p.muted,
                                    textAlign = TextAlign.Center
                                )

                                Spacer(Modifier.height(6.dp))

                                Text(
                                    text = when {
                                        unlockedByEmergency -> "This also ended your session on Chrome."
                                        session != null -> "Tap your paired RFID/NFC card on the back of your phone to unlock."
                                        else -> "It unlocks again at midnight."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = p.muted,
                                    textAlign = TextAlign.Center
                                )

                                if (!unlockedByEmergency && session?.endsAt != null) {
                                    Spacer(Modifier.height(18.dp))
                                    val secLeft = ((session.endsAt - nowMs) / 1000.0).coerceAtLeast(0.0)
                                    Text(
                                        text = "${ChirpHelpers.fmtClock(secLeft)} left",
                                        fontSize = 32.sp,
                                        fontWeight = FontWeight.Black,
                                        color = p.accent
                                    )
                                }

                                if (!unlockedByEmergency && session != null) {
                                    Spacer(Modifier.height(16.dp))
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = p.alt,
                                        border = BorderStroke(1.5.dp, p.accent)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_nfc_card),
                                                contentDescription = null,
                                                tint = p.accent,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Text(
                                                text = if (state.settings.pairedCardUid.isBlank()) {
                                                    "Tap any NFC card to end"
                                                } else {
                                                    "Listening for ${state.settings.pairedCardLabel}…"
                                                },
                                                style = MaterialTheme.typography.labelLarge,
                                                color = p.text
                                            )
                                        }
                                    }
                                }

                                feedbackMessage?.let { msg ->
                                    Spacer(Modifier.height(12.dp))
                                    Text(
                                        text = msg,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (feedbackIsError) p.bad else p.good,
                                        textAlign = TextAlign.Center
                                    )
                                }

                                Spacer(Modifier.height(22.dp))

                                ChirpPrimaryButton(
                                    text = if (unlockedByEmergency) "Close" else "Back to Home",
                                    onClick = { if (unlockedByEmergency) finish() else goHome() },
                                    modifier = Modifier.fillMaxWidth()
                                )

                                if (!unlockedByEmergency && lockedNow) {
                                    Spacer(Modifier.height(12.dp))
                                    OutlinedButton(
                                        onClick = { showEmergencyDialog = true },
                                        enabled = left > 0,
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(
                                            1.5.dp,
                                            if (left > 0) p.coral else p.line
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "Emergency unlock",
                                            color = if (left > 0) p.coral else p.muted,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                        Spacer(Modifier.size(8.dp))
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(99.dp))
                                                .background(if (left > 0) p.coral else p.muted)
                                                .padding(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = "$left left",
                                                color = Color.White,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Black
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = if (left <= 0) {
                                            "No emergency unlocks left. They reset every Monday."
                                        } else {
                                            "Lost your card? Ends your session and Nuke Mode."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = p.muted,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }

                    if (showEmergencyDialog) {
                        AlertDialog(
                            onDismissRequest = { showEmergencyDialog = false },
                            containerColor = p.card,
                            title = { Text("Use emergency unlock?", fontWeight = FontWeight.Black, color = p.text) },
                            text = {
                                Text(
                                    "Use 1 of your $left emergency unlocks this week?\n\nThis ends your focus session and turns off Nuke Mode on both your phone and Chrome right now.",
                                    color = p.muted
                                )
                            },
                            confirmButton = {
                                Button(
                                    onClick = {
                                        showEmergencyDialog = false
                                        val res = app.emergencyUnlock()
                                        if (res.ok) {
                                            unlockedByEmergency = true
                                            feedbackIsError = false
                                            feedbackMessage = "${res.left} emergency unlocks left this week."
                                        } else {
                                            feedbackIsError = true
                                            feedbackMessage = "No emergency unlocks left."
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = p.coral)
                                ) {
                                    Text("Unlock now", color = Color.White, fontWeight = FontWeight.Bold)
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { showEmergencyDialog = false }) {
                                    Text("Cancel", color = p.muted)
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        NfcHelper.enableReaderMode(this) { uid -> handleUid(uid) }
    }

    override fun onPause() {
        NfcHelper.disableReaderMode(this)
        super.onPause()
    }

    private fun handleUid(uid: String) {
        val app = application as ChirpApplication
        when (val result = app.handleCardTap(uid, pairingMode = false, selectedStartMinutes = 0)) {
            is CardActionResult.SessionEnded -> {
                feedbackIsError = false
                feedbackMessage = "Card accepted! Session ended (${result.minutes}m)."
                finish()
            }
            is CardActionResult.WrongCard -> {
                feedbackIsError = true
                feedbackMessage = "That's not your paired Chirp card."
            }
            else -> Unit
        }
    }

    private fun goHome() {
        val home = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivity(home)
        finish()
    }

    companion object {
        const val EXTRA_PACKAGE = "extra_package"
        const val EXTRA_APP_LABEL = "extra_app_label"
        const val EXTRA_GROUP_NAME = "extra_group_name"
        const val EXTRA_IS_SESSION = "extra_is_session"
    }
}
