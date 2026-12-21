package com.example.chirp.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chirp.data.ChirpHelpers
import com.example.chirp.ui.theme.ChirpTheme
import com.example.chirp.ui.theme.ConfettiColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun AmbientOrbsBackground(modifier: Modifier = Modifier) {
    val p = ChirpTheme.palette
    val inf = rememberInfiniteTransition(label = "orbs")
    val drift by inf.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(9000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orbDrift"
    )
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val orb1Center = Offset(w * 0.92f - drift * 26f, h * 0.06f + drift * 22f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(p.accent.copy(alpha = if (p.isDark) 0.22f else 0.24f), Color.Transparent),
                center = orb1Center,
                radius = w * 0.58f
            ),
            radius = w * 0.58f,
            center = orb1Center
        )
        val orb2Center = Offset(w * 0.08f + drift * 30f, h * 0.88f - drift * 24f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(p.coral.copy(alpha = if (p.isDark) 0.18f else 0.16f), Color.Transparent),
                center = orb2Center,
                radius = w * 0.52f
            ),
            radius = w * 0.52f,
            center = orb2Center
        )
    }
}

@Composable
fun ChirpCard(
    modifier: Modifier = Modifier,
    borderColor: Color? = null,
    borderWidth: Dp = 1.5.dp,
    containerColor: Color? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val p = ChirpTheme.palette
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = containerColor ?: p.card,
        border = BorderStroke(borderWidth, borderColor ?: p.line),
        shadowElevation = if (p.isDark) 6.dp else 2.dp
    ) {
        Column(content = content)
    }
}

@Composable
fun ChirpPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    busy: Boolean = false,
    height: Dp = 50.dp
) {
    val p = ChirpTheme.palette
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val lipOffset = if (pressed && enabled) 3.dp else 0.dp
    val shape = RoundedCornerShape(15.dp)

    Box(
        modifier = modifier
            .height(height + 4.dp)
            .alpha(if (enabled) 1f else 0.55f)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled && !busy,
                onClick = onClick
            )
    ) {
        // 3D bottom lip shadow matching box-shadow: 0 4px 0 var(--coral-dark)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .align(Alignment.BottomCenter)
                .clip(shape)
                .background(p.coralDark)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .offset(y = lipOffset)
                .clip(shape)
                .background(Brush.linearGradient(listOf(p.accent, p.coral))),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (busy) "Working…" else text,
                color = Color.White,
                fontWeight = FontWeight.Black,
                fontSize = 15.sp,
                maxLines = 1
            )
        }
    }
}

@Composable
fun ChirpNukeButton(
    locked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = ChirpTheme.palette
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val shape = RoundedCornerShape(15.dp)

    Box(
        modifier = modifier
            .height(54.dp)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = !locked,
                onClick = onClick
            )
    ) {
        if (!locked) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .align(Alignment.BottomCenter)
                    .clip(shape)
                    .background(p.nukeShadow)
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .offset(y = if (pressed && !locked) 3.dp else 0.dp)
                .clip(shape)
                .background(
                    if (locked) Brush.linearGradient(listOf(p.alt, p.alt))
                    else Brush.linearGradient(listOf(p.nukeTop, p.nukeBottom))
                )
                .border(
                    width = 2.dp,
                    color = if (locked) p.coral else p.nukeBorder,
                    shape = shape
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (locked) "SETTINGS NUKED" else "NUKE THEM",
                color = if (locked) p.coral else Color(0xFFFFFDF7),
                fontWeight = FontWeight.Black,
                fontSize = 14.sp,
                letterSpacing = 1.sp
            )
        }
    }
}

@Composable
fun ChirpEmergencyButton(
    left: Int,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = ChirpTheme.palette
    val dashColor = if (enabled) p.coral else p.line
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .drawWithContent {
                drawContent()
                drawRoundRect(
                    color = dashColor,
                    style = Stroke(
                        width = 1.6.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)
                    ),
                    cornerRadius = CornerRadius(14.dp.toPx())
                )
            }
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Emergency unlock",
                color = if (enabled) p.coral else p.muted,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 13.sp
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(99.dp))
                    .background(if (enabled) p.coral else p.muted)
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
    }
}

@Composable
fun ChirpStatusPill(
    text: String,
    active: Boolean,
    modifier: Modifier = Modifier
) {
    val p = ChirpTheme.palette
    val inf = rememberInfiniteTransition(label = "pillPulse")
    val pulse by inf.animateFloat(
        initialValue = 1f,
        targetValue = if (active) 0.72f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(99.dp),
        color = if (active) p.good.copy(alpha = 0.16f) else p.alt,
        border = BorderStroke(1.dp, if (active) p.good else p.line)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (active) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .alpha(pulse)
                        .clip(CircleShape)
                        .background(p.good)
                )
            }
            Text(
                text = text,
                color = if (active) p.good else p.muted,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1
            )
        }
    }
}

@Composable
fun ChirpThemeTogglePill(
    isDark: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = ChirpTheme.palette
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(99.dp))
            .clickable(onClick = onToggle),
        shape = RoundedCornerShape(99.dp),
        color = p.card,
        border = BorderStroke(1.5.dp, p.line)
    ) {
        Text(
            text = if (isDark) "Light" else "Dark",
            color = p.text,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
        )
    }
}

@Composable
fun ChirpGreetingBanner(
    greeting: String,
    modifier: Modifier = Modifier
) {
    val p = ChirpTheme.palette
    val inf = rememberInfiniteTransition(label = "greet")
    val waveAngle by inf.animateFloat(
        initialValue = -10f,
        targetValue = 16f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "wave"
    )
    val shift by inf.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(3500, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "shimmer"
    )
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = p.accent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, p.accent.copy(alpha = 0.28f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "👋",
                fontSize = 15.sp,
                modifier = Modifier.rotate(waveAngle)
            )
            Text(
                text = greeting,
                style = TextStyle(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.sp,
                    brush = Brush.linearGradient(
                        colors = if (shift < 0.5f) listOf(p.accent, p.coral, p.accent)
                        else listOf(p.coral, p.accent, p.coral)
                    )
                ),
                maxLines = 1
            )
        }
    }
}

data class DurationOption(val minutes: Int, val label: String)

val ChirpDurationOptions = listOf(
    DurationOption(15, "15 min"),
    DurationOption(25, "25 min"),
    DurationOption(30, "30 min"),
    DurationOption(45, "45 min"),
    DurationOption(60, "60 min"),
    DurationOption(90, "90 min"),
    DurationOption(120, "120 min"),
    DurationOption(0, "Until I tap my card")
)

/**
 * Smooth snapping scroll-wheel duration picker matching Chirp extension's `.wheel-wrap`.
 */
@Composable
fun ChirpDurationWheel(
    selectedMinutes: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val p = ChirpTheme.palette
    val itemHeight = 40.dp
    val initialIndex = remember {
        ChirpDurationOptions.indexOfFirst { it.minutes == selectedMinutes }.coerceAtLeast(0)
    }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)
    val fling = rememberSnapFlingBehavior(lazyListState = listState)
    val scope = rememberCoroutineScope()

    val centerIndex by remember {
        derivedStateOf {
            val offset = listState.firstVisibleItemScrollOffset
            val idx = listState.firstVisibleItemIndex + if (offset > 55) 1 else 0
            idx.coerceIn(0, ChirpDurationOptions.lastIndex)
        }
    }

    LaunchedEffect(centerIndex) {
        onSelect(ChirpDurationOptions[centerIndex].minutes)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(itemHeight * 3)
            .clip(RoundedCornerShape(16.dp))
            .background(p.alt)
            .border(1.5.dp, p.line, RoundedCornerShape(16.dp))
    ) {
        // Highlighted center slot
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp)
                .height(itemHeight)
                .align(Alignment.Center)
                .clip(RoundedCornerShape(12.dp))
                .background(p.card)
                .border(2.dp, p.accent, RoundedCornerShape(12.dp))
        )

        LazyColumn(
            state = listState,
            flingBehavior = fling,
            contentPadding = PaddingValues(vertical = itemHeight),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize()
        ) {
            itemsIndexed(ChirpDurationOptions) { idx, opt ->
                val active = idx == centerIndex
                val dist = abs(idx - centerIndex)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(itemHeight)
                        .clickable {
                            scope.launch { listState.animateScrollToItem(idx) }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = opt.label,
                        color = if (active) p.text else p.muted,
                        fontWeight = if (active) FontWeight.Black else FontWeight.Bold,
                        fontSize = if (active) 15.sp else 14.sp,
                        modifier = Modifier
                            .alpha(if (active) 1f else if (dist == 1) 0.5f else 0.25f)
                            .scale(if (active) 1.05f else 0.92f),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
fun ChirpLimitProgressRow(
    name: String,
    usedSec: Double,
    limitMin: Int?,
    modifier: Modifier = Modifier
) {
    val p = ChirpTheme.palette
    val over = limitMin != null && usedSec >= limitMin * 60.0
    val pct = if (limitMin == null) 0f else if (limitMin == 0) 1f else {
        (usedSec / (limitMin * 60.0)).toFloat().coerceIn(0f, 1f)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = p.text
            )
            Text(
                text = if (limitMin == null) {
                    "${ChirpHelpers.fmtHM(usedSec / 60.0)} · no limit"
                } else {
                    "${ChirpHelpers.fmtHM(usedSec / 60.0)} / ${ChirpHelpers.fmtHM(limitMin)}"
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (over) p.bad else p.muted
            )
        }
        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(9.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(p.alt)
        ) {
            if (pct > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(pct)
                        .height(9.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(
                            if (over) Brush.horizontalGradient(listOf(p.bad, p.bad))
                            else Brush.horizontalGradient(listOf(p.accent, p.coral))
                        )
                )
            }
        }
    }
}

private data class ConfettiPiece(
    val startX: Float,
    val dx: Float,
    val peakY: Float,
    val speed: Float,
    val rot: Float,
    val color: Color,
    val size: Float
)

@Composable
fun ConfettiOverlay(
    triggerKey: Int,
    modifier: Modifier = Modifier
) {
    if (triggerKey <= 0) return
    val pieces = remember(triggerKey) {
        val rng = Random(triggerKey * 9973)
        List(32) { i ->
            ConfettiPiece(
                startX = 0.1f + rng.nextFloat() * 0.8f,
                dx = (rng.nextFloat() - 0.5f) * 320f,
                peakY = 180f + rng.nextFloat() * 240f,
                speed = 0.7f + rng.nextFloat() * 0.5f,
                rot = (rng.nextFloat() - 0.5f) * 720f,
                color = ConfettiColors[i % ConfettiColors.size],
                size = 10f + rng.nextFloat() * 10f
            )
        }
    }
    val progress = remember(triggerKey) { androidx.compose.runtime.mutableFloatStateOf(0f) }

    LaunchedEffect(triggerKey) {
        val start = System.nanoTime()
        val durationNs = 1_200_000_000L
        while (true) {
            val elapsed = System.nanoTime() - start
            val t = (elapsed.toFloat() / durationNs.toFloat()).coerceIn(0f, 1f)
            progress.floatValue = t
            if (t >= 1f) break
            delay(16L)
        }
    }

    if (progress.floatValue < 1f) {
        Canvas(modifier = modifier.fillMaxSize()) {
            val t = progress.floatValue
            pieces.forEach { cp ->
                val localT = (t * cp.speed).coerceIn(0f, 1f)
                val x = size.width * cp.startX + cp.dx * localT
                val y = size.height * 0.45f - sin(localT * PI).toFloat() * cp.peakY
                val alpha = (1f - localT).coerceIn(0f, 1f)
                drawRect(
                    color = cp.color.copy(alpha = alpha),
                    topLeft = Offset(x, y),
                    size = androidx.compose.ui.geometry.Size(cp.size, cp.size * 0.65f)
                )
            }
        }
    }
}

@Composable
fun ChirpSectionHeader(
    title: String,
    modifier: Modifier = Modifier
) {
    val p = ChirpTheme.palette
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = p.muted,
        modifier = modifier
    )
}
