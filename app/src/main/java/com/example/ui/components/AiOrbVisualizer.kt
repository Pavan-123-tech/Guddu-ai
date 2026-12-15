package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CoralError
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.LuminousPurple
import com.example.ui.theme.NeonCyan
import com.example.ui.viewmodel.OrbVisualState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun AiOrbVisualizer(
    orbState: OrbVisualState,
    rmsDb: Float,
    orbSize: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "orbInfinite")

    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (orbState) {
                    OrbVisualState.PROCESSING -> 1400
                    OrbVisualState.LISTENING -> 2600
                    OrbVisualState.SPEAKING -> 2200
                    else -> 7000
                },
                easing = LinearEasing
            )
        ),
        label = "orbRotation"
    )

    val breathing by infiniteTransition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (orbState) {
                    OrbVisualState.SPEAKING -> 550
                    OrbVisualState.LISTENING -> 700
                    OrbVisualState.PROCESSING -> 900
                    else -> 2400
                },
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orbBreathing"
    )

    val smoothRms by animateFloatAsState(
        targetValue = (rmsDb / 12f).coerceIn(0f, 1f),
        animationSpec = spring(),
        label = "smoothRms"
    )

    val primaryColor by animateColorAsState(
        targetValue = when (orbState) {
            OrbVisualState.IDLE -> ElectricBlue
            OrbVisualState.WAKE_STANDBY -> NeonCyan
            OrbVisualState.LISTENING -> NeonCyan
            OrbVisualState.PROCESSING -> LuminousPurple
            OrbVisualState.SPEAKING -> ElectricBlue
            OrbVisualState.PAUSED -> AmberWarning
            OrbVisualState.ERROR -> CoralError
        },
        label = "orbPrimaryColor"
    )

    val secondaryColor by animateColorAsState(
        targetValue = when (orbState) {
            OrbVisualState.ERROR -> Color(0xFF991B1B)
            OrbVisualState.PAUSED -> LuminousPurple
            else -> LuminousPurple
        },
        label = "orbSecondaryColor"
    )

    val statusText = when (orbState) {
        OrbVisualState.IDLE -> "Tap orb to speak"
        OrbVisualState.WAKE_STANDBY -> "Listening for \"Hey Guddu\"..."
        OrbVisualState.LISTENING -> "Listening..."
        OrbVisualState.PROCESSING -> "Thinking..."
        OrbVisualState.SPEAKING -> "Speaking (tap to interrupt)"
        OrbVisualState.PAUSED -> "Speech paused"
        OrbVisualState.ERROR -> "Attention needed"
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(orbSize)
                .clip(CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClick
                )
                .semantics { contentDescription = "Guddu AI Orb: $statusText" }
                .testTag("ai_orb_button")
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val maxRadius = size.minDimension / 2f
                val pulseFactor = if (orbState == OrbVisualState.LISTENING) {
                    0.82f + smoothRms * 0.18f
                } else {
                    0.86f * breathing
                }

                // Ambient glowing aura
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            primaryColor.copy(alpha = 0.42f),
                            secondaryColor.copy(alpha = 0.22f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = maxRadius * pulseFactor.coerceAtMost(1f)
                    ),
                    radius = maxRadius * pulseFactor.coerceAtMost(1f),
                    center = center
                )

                // Sound wave rings during LISTENING or SPEAKING
                if (orbState == OrbVisualState.LISTENING || orbState == OrbVisualState.SPEAKING) {
                    val bars = 28
                    val baseRing = maxRadius * 0.62f
                    for (i in 0 until bars) {
                        val angleRad = (i * (360f / bars) + rotation * 0.4f) * (PI / 180.0)
                        val wave = sin(angleRad * 3.0 + rotation * 0.08).toFloat()
                        val amp = if (orbState == OrbVisualState.LISTENING) {
                            (0.06f + smoothRms * 0.20f) * maxRadius * (0.5f + 0.5f * wave)
                        } else {
                            (0.06f + 0.10f * (breathing - 0.88f) / 0.24f) * maxRadius * (0.5f + 0.5f * wave)
                        }
                        val start = Offset(
                            x = center.x + (baseRing * cos(angleRad)).toFloat(),
                            y = center.y + (baseRing * sin(angleRad)).toFloat()
                        )
                        val end = Offset(
                            x = center.x + ((baseRing + amp) * cos(angleRad)).toFloat(),
                            y = center.y + ((baseRing + amp) * sin(angleRad)).toFloat()
                        )
                        drawLine(
                            color = if (i % 2 == 0) primaryColor.copy(alpha = 0.85f) else secondaryColor.copy(alpha = 0.85f),
                            start = start,
                            end = end,
                            strokeWidth = 3.5f,
                            cap = StrokeCap.Round
                        )
                    }
                }

                // Rotating futuristic orbital arcs
                rotate(degrees = rotation, pivot = center) {
                    val arcRadius = maxRadius * 0.68f
                    drawArc(
                        brush = Brush.sweepGradient(
                            listOf(primaryColor, Color.Transparent, secondaryColor, Color.Transparent)
                        ),
                        startAngle = 0f,
                        sweepAngle = if (orbState == OrbVisualState.PROCESSING) 260f else 180f,
                        useCenter = false,
                        topLeft = Offset(center.x - arcRadius, center.y - arcRadius),
                        size = Size(arcRadius * 2f, arcRadius * 2f),
                        style = Stroke(width = if (orbState == OrbVisualState.PROCESSING) 6f else 3.5f, cap = StrokeCap.Round)
                    )
                }

                rotate(degrees = -rotation * 1.4f, pivot = center) {
                    val innerArc = maxRadius * 0.54f
                    drawArc(
                        color = secondaryColor.copy(alpha = 0.7f),
                        startAngle = 45f,
                        sweepAngle = 120f,
                        useCenter = false,
                        topLeft = Offset(center.x - innerArc, center.y - innerArc),
                        size = Size(innerArc * 2f, innerArc * 2f),
                        style = Stroke(width = 3f, cap = StrokeCap.Round)
                    )
                }

                // Core sphere
                val coreRadius = maxRadius * 0.44f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.92f),
                            primaryColor,
                            secondaryColor.copy(alpha = 0.95f)
                        ),
                        center = Offset(center.x - coreRadius * 0.2f, center.y - coreRadius * 0.2f),
                        radius = coreRadius * 1.3f
                    ),
                    radius = coreRadius,
                    center = center
                )
            }

            Icon(
                imageVector = when (orbState) {
                    OrbVisualState.LISTENING -> Icons.Filled.GraphicEq
                    OrbVisualState.PROCESSING -> Icons.Filled.Psychology
                    OrbVisualState.SPEAKING -> Icons.Filled.VolumeUp
                    OrbVisualState.PAUSED -> Icons.Filled.Pause
                    OrbVisualState.ERROR -> Icons.Filled.ErrorOutline
                    else -> Icons.Filled.Mic
                },
                contentDescription = null,
                tint = Color(0xFF06070D),
                modifier = Modifier.size((orbSize * 0.24f).coerceIn(18.dp, 34.dp))
            )
        }

        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = statusText,
            style = MaterialTheme.typography.labelMedium,
            color = primaryColor
        )
    }
}
