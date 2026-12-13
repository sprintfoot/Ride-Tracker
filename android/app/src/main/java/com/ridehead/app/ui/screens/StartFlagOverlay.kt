package com.ridehead.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import com.ridehead.app.ui.theme.Lime
import kotlinx.coroutines.delay
import kotlin.math.sin

private const val DURATION_MS = 3000L
private const val SWING_PERIOD_S = 1.7f
private const val RIPPLE_PERIOD_S = 0.45f
private const val STRIP_COUNT = 15

/** The checkered-flag wave shown for a few seconds right when a ride starts. */
@Composable
fun StartFlagOverlay(onFinished: () -> Unit) {
    var elapsedMs by remember { mutableStateOf(0L) }
    val goScale = remember { Animatable(0.6f) }

    LaunchedEffect(Unit) {
        goScale.animateTo(1.15f, animationSpec = tween(240, easing = FastOutSlowInEasing))
        goScale.animateTo(1f, animationSpec = tween(140))
    }

    LaunchedEffect(Unit) {
        val start = System.currentTimeMillis()
        while (true) {
            val now = System.currentTimeMillis() - start
            elapsedMs = now
            if (now >= DURATION_MS) break
            delay(16) // ~60fps
        }
        onFinished()
    }

    Box(
        modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.82f)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            "GO!",
            color = Lime,
            fontWeight = FontWeight.Black,
            fontSize = 34.sp,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 48.dp)
                .scale(goScale.value)
        )

        Canvas(modifier = Modifier.fillMaxSize()) {
            val t = elapsedMs / 1000f
            val pivot = Offset(size.width / 2f, size.height / 2f + 160f)

            // Whole pole+flag assembly swings back and forth from the base, like someone waving it.
            val swingDeg = -2f + 20f * sin((2 * Math.PI * (t / SWING_PERIOD_S)).toFloat())

            rotate(degrees = swingDeg, pivot = pivot) {
                // Pole — drawn first so the flag renders in front of it.
                val poleWidth = 14f
                val poleHeight = 260f
                val poleLeft = pivot.x - poleWidth / 2f
                val poleTop = pivot.y - poleHeight
                drawRoundRect(
                    color = Color(0xFF9A7A48),
                    topLeft = Offset(poleLeft, poleTop),
                    size = Size(poleWidth, poleHeight),
                    cornerRadius = CornerRadius(6f, 6f)
                )

                // Flag — vertical checkered strips, each rippling independently for a cloth-like wave.
                val stripWidth = 26f
                val flagHeight = 220f
                val flagBottom = poleTop + 60f
                val squareSize = 26f

                for (i in 0 until STRIP_COUNT) {
                    val stripLeft = pivot.x + (i * stripWidth)
                    val phase = i * 0.09f
                    val rippleT = ((t - phase).coerceAtLeast(0f)) / RIPPLE_PERIOD_S
                    val rippleOffset = -46f * sin((2 * Math.PI * rippleT).toFloat()).let { if (it > 0f) it else 0f }

                    var y = flagBottom - flagHeight
                    var row = 0
                    while (y < flagBottom) {
                        val isDark = (i + row) % 2 == 0
                        drawRect(
                            color = if (isDark) Color(0xFF111111) else Color(0xFFF5F5F5),
                            topLeft = Offset(stripLeft, y + rippleOffset),
                            size = Size(stripWidth, squareSize)
                        )
                        y += squareSize
                        row++
                    }
                }
            }
        }
    }
}
