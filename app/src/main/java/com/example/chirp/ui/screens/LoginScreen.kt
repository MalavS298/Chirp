package com.example.chirp.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chirp.R
import com.example.chirp.data.AuthResult
import com.example.chirp.data.ChirpHelpers
import com.example.chirp.ui.components.AmbientOrbsBackground
import com.example.chirp.ui.components.ChirpCard
import com.example.chirp.ui.components.ChirpGreetingBanner
import com.example.chirp.ui.components.ChirpPrimaryButton
import com.example.chirp.ui.components.ChirpThemeTogglePill
import com.example.chirp.ui.theme.ChirpTheme
import kotlinx.coroutines.launch

private enum class AuthMode { SIGN_IN, SIGN_UP, FORGOT }

@Composable
fun LoginScreen(
    isDark: Boolean,
    onToggleTheme: () -> Unit,
    onSignIn: suspend (String, String) -> AuthResult,
    onSignUp: suspend (String, String, String) -> AuthResult,
    onRecover: suspend (String) -> AuthResult,
    onSuccessConfetti: () -> Unit
) {
    val p = ChirpTheme.palette
    val scope = rememberCoroutineScope()

    var mode by remember { mutableStateOf(AuthMode.SIGN_IN) }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var isSuccessMsg by remember { mutableStateOf(false) }

    val inf = rememberInfiniteTransition(label = "loginLogo")
    val bobY by inf.animateFloat(
        initialValue = 0f,
        targetValue = -6f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bobY"
    )

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = p.accent,
        unfocusedBorderColor = p.line,
        focusedContainerColor = p.card,
        unfocusedContainerColor = p.bg,
        focusedTextColor = p.text,
        unfocusedTextColor = p.text,
        cursorColor = p.accent
    )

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
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top brand & theme toggle row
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
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.5.dp, p.line, RoundedCornerShape(10.dp))
                    )
                    Text(
                        text = "Chirp",
                        fontWeight = FontWeight.Black,
                        fontSize = 22.sp,
                        color = p.text
                    )
                }
                ChirpThemeTogglePill(isDark = isDark, onToggle = onToggleTheme)
            }

            Spacer(Modifier.height(16.dp))

            // Hero gradient card echoing login.html's left panel
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Brush.linearGradient(listOf(p.heroA, p.heroB)))
                    .padding(horizontal = 20.dp, vertical = 20.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.chirp_logo),
                        contentDescription = "Chirp mascot",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(72.dp)
                            .offset(y = bobY.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .border(3.dp, Color.White.copy(alpha = 0.9f), RoundedCornerShape(20.dp))
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Focus that\nfollows you.",
                            color = Color.White,
                            fontWeight = FontWeight.Black,
                            fontSize = 22.sp,
                            lineHeight = 25.sp
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Syncs with Chrome • Locks with your RFID card",
                            color = Color.White.copy(alpha = 0.9f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            // Auth form card
            ChirpCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(20.dp)) {
                    ChirpGreetingBanner(greeting = ChirpHelpers.getCustomGreeting("") + " — welcome!")
                    Spacer(Modifier.height(10.dp))

                    Text(
                        text = when (mode) {
                            AuthMode.SIGN_IN -> "Welcome back"
                            AuthMode.SIGN_UP -> "Join the flock"
                            AuthMode.FORGOT -> "Reset your password"
                        },
                        style = MaterialTheme.typography.headlineMedium,
                        color = p.text
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = when (mode) {
                            AuthMode.SIGN_IN -> "Sign in with the same account as your Chrome extension."
                            AuthMode.SIGN_UP -> "Create your account so limits, sessions, and streaks stay synced."
                            AuthMode.FORGOT -> "Enter your email and we'll send a reset link."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = p.muted
                    )

                    Spacer(Modifier.height(16.dp))

                    // Sliding pill tabs
                    if (mode != AuthMode.FORGOT) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(99.dp))
                                .background(p.alt)
                                .border(1.5.dp, p.line, RoundedCornerShape(99.dp))
                                .padding(4.dp)
                        ) {
                            AuthTabButton(
                                text = "Sign in",
                                selected = mode == AuthMode.SIGN_IN,
                                onClick = {
                                    mode = AuthMode.SIGN_IN
                                    message = null
                                },
                                modifier = Modifier.weight(1f)
                            )
                            AuthTabButton(
                                text = "Create account",
                                selected = mode == AuthMode.SIGN_UP,
                                onClick = {
                                    mode = AuthMode.SIGN_UP
                                    message = null
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                    }

                    // Name field (signup only)
                    AnimatedVisibility(visible = mode == AuthMode.SIGN_UP) {
                        Column {
                            Text("YOUR NAME", style = MaterialTheme.typography.labelSmall, color = p.muted)
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(
                                value = name,
                                onValueChange = { name = it },
                                placeholder = { Text("What should we call you?") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = fieldColors,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(12.dp))
                        }
                    }

                    // Email
                    Text("EMAIL", style = MaterialTheme.typography.labelSmall, color = p.muted)
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        placeholder = { Text("you@example.com") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        shape = RoundedCornerShape(14.dp),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Password
                    if (mode != AuthMode.FORGOT) {
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("PASSWORD", style = MaterialTheme.typography.labelSmall, color = p.muted)
                            if (mode == AuthMode.SIGN_IN) {
                                Text(
                                    text = "Forgot password?",
                                    color = p.accent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.clickable {
                                        mode = AuthMode.FORGOT
                                        message = null
                                    }
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            placeholder = { Text("Your password") },
                            singleLine = true,
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            trailingIcon = {
                                Text(
                                    text = if (showPassword) "Hide" else "Show",
                                    color = p.muted,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(99.dp))
                                        .background(p.alt)
                                        .clickable { showPassword = !showPassword }
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )

                        // Strength meter on signup
                        if (mode == AuthMode.SIGN_UP && password.isNotEmpty()) {
                            val strength = ChirpHelpers.passwordStrength(password)
                            val barColor = when (strength) {
                                1 -> p.bad
                                2 -> Color(0xFFF2A33C)
                                3 -> Color(0xFFC9C23C)
                                else -> p.good
                            }
                            val label = listOf("", "Too weak", "Okay", "Good", "Strong")[strength]
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                for (i in 1..4) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(5.dp)
                                            .clip(RoundedCornerShape(99.dp))
                                            .background(if (i <= strength) barColor else p.alt)
                                    )
                                }
                                Spacer(Modifier.width(4.dp))
                                Text(text = label, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = p.muted)
                            }
                        }
                    }

                    // Error / Success feedback banner
                    message?.let { msg ->
                        Spacer(Modifier.height(14.dp))
                        val c = if (isSuccessMsg) p.good else p.bad
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = c.copy(alpha = 0.1f),
                            border = BorderStroke(1.5.dp, c),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = msg,
                                color = c,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(18.dp))

                    ChirpPrimaryButton(
                        text = when (mode) {
                            AuthMode.SIGN_IN -> "Sign in"
                            AuthMode.SIGN_UP -> "Create my account"
                            AuthMode.FORGOT -> "Send reset link"
                        },
                        busy = busy,
                        enabled = !busy,
                        onClick = {
                            val cleanEmail = email.trim()
                            val cleanName = name.trim()
                            if (mode == AuthMode.SIGN_UP && cleanName.isEmpty()) {
                                isSuccessMsg = false
                                message = "Tell us what to call you."
                                return@ChirpPrimaryButton
                            }
                            if (!Regex("^\\S+@\\S+\\.\\S+$").matches(cleanEmail)) {
                                isSuccessMsg = false
                                message = "That email doesn't look right."
                                return@ChirpPrimaryButton
                            }
                            if (mode == AuthMode.SIGN_UP && password.length < 8) {
                                isSuccessMsg = false
                                message = "Use at least 8 characters for your password."
                                return@ChirpPrimaryButton
                            }
                            if (mode == AuthMode.SIGN_IN && password.isEmpty()) {
                                isSuccessMsg = false
                                message = "Enter your password."
                                return@ChirpPrimaryButton
                            }

                            busy = true
                            message = null
                            scope.launch {
                                val res = when (mode) {
                                    AuthMode.SIGN_IN -> onSignIn(cleanEmail, password)
                                    AuthMode.SIGN_UP -> onSignUp(cleanName, cleanEmail, password)
                                    AuthMode.FORGOT -> onRecover(cleanEmail)
                                }
                                busy = false
                                when (res) {
                                    is AuthResult.Success -> onSuccessConfetti()
                                    is AuthResult.NeedsEmailConfirmation -> {
                                        isSuccessMsg = true
                                        message = if (mode == AuthMode.FORGOT) {
                                            "If that email has an account, a reset link is on its way."
                                        } else {
                                            "Almost there! Confirm the link we sent to your email, then sign in."
                                        }
                                        if (mode == AuthMode.SIGN_UP) mode = AuthMode.SIGN_IN
                                    }
                                    is AuthResult.Error -> {
                                        isSuccessMsg = false
                                        message = res.message
                                    }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (mode == AuthMode.FORGOT) {
                        Spacer(Modifier.height(6.dp))
                        TextButton(
                            onClick = {
                                mode = AuthMode.SIGN_IN
                                message = null
                            },
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        ) {
                            Text("← Back to sign in", color = p.accent, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            Text(
                text = "Connected to your Chirp Supabase project",
                style = MaterialTheme.typography.bodySmall,
                color = p.muted,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun AuthTabButton(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = ChirpTheme.palette
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(99.dp))
            .background(
                if (selected) Brush.linearGradient(listOf(p.accent, p.coral))
                else Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))
            )
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (selected) Color.White else p.muted,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 13.sp
        )
    }
}
