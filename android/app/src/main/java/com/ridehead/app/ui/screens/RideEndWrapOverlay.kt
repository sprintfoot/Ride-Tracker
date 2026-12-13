package com.ridehead.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import com.ridehead.app.ui.theme.ElectricBlue
import com.ridehead.app.ui.theme.Lime
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Quick clapperboard-snap animation shown right when a ride finishes.
 *  Deliberately short (~1.6s) since the person is already done riding at
 *  this point and shouldn't be kept waiting to see their results. */
@Composable
fun RideEndWrapOverlay(onFinished: () -> Unit) {
    val clapperDeg = remember { Animatable(-32f) }
    val shakeX = remember { Animatable(0f) }
    val impactAlpha = remember { Animatable(0f) }
    val textScale = remember { Animatable(0.6f) }
    val textRotation = remember { Animatable(-8f) }
    val subAlpha = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        // Clapper swings down and settles with a little overshoot bounce.
        launch {
            clapperDeg.animateTo(
                0f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 260f)
            )
        }
        delay(260)

        // Impact: quick lime flash + a small shake.
        launch {
            impactAlpha.snapTo(0.9f)
            impactAlpha.animateTo(0f, animationSpec = tween(350))
        }
        launch {
            shakeX.animateTo(-6f, tween(40)); shakeX.animateTo(6f, tween(60))
            shakeX.animateTo(-4f, tween(60)); shakeX.animateTo(4f, tween(60))
            shakeX.animateTo(0f, tween(50))
        }

        delay(80)

        // Text bounces in.
        launch {
            textScale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 220f))
        }
        launch {
            textRotation.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 220f))
        }
        delay(180)
        subAlpha.animateTo(1f, tween(300))

        delay(1100) // hold so it's actually readable before dropping into history
        onFinished()
    }

    Box(
        modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.85f)),
        contentAlignment = Alignment.Center
    ) {
        Box(modifier = Modifier.size(220.dp, 170.dp)) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val boardWidth = 220.dp.toPx()
                val boardHeight = 100.dp.toPx()
                val boardTop = size.height - boardHeight
                val shakePx = shakeX.value.dp.toPx()

                translate(left = shakePx) {
                    // base board
                    drawRoundRect(
                        color = Color(0xFF111417),
                        topLeft = Offset(0f, boardTop),
                        size = Size(boardWidth, boardHeight),
                        cornerRadius = CornerRadius(10f, 10f)
                    )
                    drawRoundRect(
                        color = Color(0xFF2A3238),
                        topLeft = Offset(0f, boardTop),
                        size = Size(boardWidth, boardHeight),
                        cornerRadius = CornerRadius(10f, 10f),
                        style = Stroke(width = 5f)
                    )

                    // clapper bar, hinged near the bottom-left of its own bounds
                    val clapperHeight = 38.dp.toPx()
                    val clapperTop = boardTop - clapperHeight + 6f
                    rotate(degrees = clapperDeg.value, pivot = Offset(0f, clapperTop + clapperHeight)) {
                        clipRect(left = 0f, top = clapperTop, right = boardWidth, bottom = clapperTop + clapperHeight) {
                            drawRect(color = Color(0xFF111111), topLeft = Offset(0f, clapperTop), size = Size(boardWidth, clapperHeight))
                            val stripeWidth = 26f
                            var x = -clapperHeight
                            var i = 0
                            while (x < boardWidth + clapperHeight) {
                                if (i % 2 == 0) {
                                    val path = Path().apply {
                                        moveTo(x, clapperTop + clapperHeight)
                                        lineTo(x + clapperHeight, clapperTop)
                                        lineTo(x + clapperHeight + stripeWidth, clapperTop)
                                        lineTo(x + stripeWidth, clapperTop + clapperHeight)
                                        close()
                                    }
                                    drawPath(path, color = Color(0xFFF5F5F5))
                                }
                                x += stripeWidth
                                i++
                            }
                        }
                        drawRoundRect(
                            color = Color(0xFF2A3238),
                            topLeft = Offset(0f, clapperTop),
                            size = Size(boardWidth, clapperHeight),
                            cornerRadius = CornerRadius(6f, 6f),
                            style = Stroke(width = 5f)
                        )
                    }

                    // impact flash bar
                    if (impactAlpha.value > 0f) {
                        drawRoundRect(
                            color = Lime.copy(alpha = impactAlpha.value),
                            topLeft = Offset(0f, boardTop - 6f),
                            size = Size(boardWidth, 8f),
                            cornerRadius = CornerRadius(4f, 4f)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.align(Alignment.BottomCenter),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "THAT'S A\nWRAP! 🎬",
                    color = Lime,
                    fontWeight = FontWeight.Black,
                    fontSize = 20.sp,
                    textAlign = TextAlign.Center,
                    lineHeight = 22.sp,
                    modifier = Modifier
                        .scale(textScale.value)
                        .rotate(textRotation.value)
                )
                Text(
                    "🔥 Nice ride!",
                    color = ElectricBlue,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .padding(top = 6.dp, bottom = 22.dp)
                        .scale(0.9f + 0.1f * subAlpha.value)
                        .alpha(subAlpha.value)
                )
            }
        }
    }
}
