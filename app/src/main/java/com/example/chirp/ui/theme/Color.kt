package com.example.chirp.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

@Immutable
data class ChirpPalette(
    val isDark: Boolean,
    val bg: Color,
    val card: Color,
    val alt: Color,
    val line: Color,
    val text: Color,
    val muted: Color,
    val accent: Color,
    val coral: Color,
    val coralDark: Color,
    val bad: Color,
    val good: Color,
    val heroA: Color,
    val heroB: Color,
    val ring: Color,
    val nukeTop: Color,
    val nukeBottom: Color,
    val nukeShadow: Color,
    val nukeBorder: Color,
    val otherBar: Color
)

// Exact match to Chirp Chrome Extension CSS tokens (options.css, popup.css, login.css)
val LightChirpPalette = ChirpPalette(
    isDark = false,
    bg = Color(0xFFFFF6DC),
    card = Color(0xFFFFFDF7),
    alt = Color(0xFFF9EBC4),
    line = Color(0xFFECD6A4),
    text = Color(0xFF3A2A20),
    muted = Color(0xFF7C6352),
    accent = Color(0xFFF28B3C),
    coral = Color(0xFFF26449),
    coralDark = Color(0xFFC4422B),
    bad = Color(0xFFD92B2B),
    good = Color(0xFF2E9E62),
    heroA = Color(0xFFF59A4A),
    heroB = Color(0xFFF26449),
    ring = Color(0x33F28B3C),
    nukeTop = Color(0xFFFF5E4D),
    nukeBottom = Color(0xFFC92A2A),
    nukeShadow = Color(0xFF8A1515),
    nukeBorder = Color(0xFFFFE2DC),
    otherBar = Color(0xFFECD6A4)
)

val DarkChirpPalette = ChirpPalette(
    isDark = true,
    bg = Color(0xFF1F1814),
    card = Color(0xFF2B211C),
    alt = Color(0xFF382B24),
    line = Color(0xFF4A382E),
    text = Color(0xFFFDF2DC),
    muted = Color(0xFFC2A894),
    accent = Color(0xFFF59E4E),
    coral = Color(0xFFFF6E54),
    coralDark = Color(0xFFB53B25),
    bad = Color(0xFFFF6B5B),
    good = Color(0xFF43C27E),
    heroA = Color(0xFFC9701F),
    heroB = Color(0xFFA8341F),
    ring = Color(0x40F59E4E),
    nukeTop = Color(0xFFFF5E4D),
    nukeBottom = Color(0xFFC92A2A),
    nukeShadow = Color(0xFF8A1515),
    nukeBorder = Color(0xFFFFE2DC),
    otherBar = Color(0xFF5E4A3D)
)

val ConfettiColors = listOf(
    Color(0xFFF28B3C),
    Color(0xFFF26449),
    Color(0xFFFFD166),
    Color(0xFF06D6A0),
    Color(0xFF4EA8DE),
    Color(0xFFC77DFF)
)
