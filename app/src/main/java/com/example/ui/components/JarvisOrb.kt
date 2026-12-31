package com.example.ui.components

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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PriorityHigh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.OrbMode
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.ArcBlue
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.CyanBright
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.IceBlue
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun JarvisOrb(
    mode: OrbMode,
    rmsLevel: Float,
    modifier: Modifier = Modifier,
    size: Dp = 176.dp,
    onClick: (() -> Unit)? = null
) {
    val infiniteTransition = rememberInfiniteTransition(label = "jarvis_orb_transition")

    val slowRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (mode == OrbMode.THINKING) 3200 else 12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "outer_rotation"
    )
    val counterRotation by infiniteTransition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (mode == OrbMode.THINKING) 2400 else 9000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "inner_rotation"
    )
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.90f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (mode) {
                    OrbMode.LISTENING -> 650
                    OrbMode.SPEAKING -> 480
                    OrbMode.THINKING -> 800
                    else -> 2200
                },
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "core_pulse"
    )

    val smoothedRms by animateFloatAsState(
        targetValue = if (mode == OrbMode.LISTENING) rmsLevel.coerceIn(0f, 1f) else 0f,
        animationSpec = spring(stiffness = 400f),
        label = "rms_smooth"
    )

    val primaryColor: Color = when (mode) {
        OrbMode.IDLE -> ElectricCyan
        OrbMode.LISTENING -> EmeraldVerified
        OrbMode.THINKING -> ArcBlue
        OrbMode.SPEAKING -> CyanBright
        OrbMode.ERROR -> CrimsonError
    }
    val secondaryColor: Color = when (mode) {
        OrbMode.IDLE -> ArcBlue
        OrbMode.LISTENING -> ElectricCyan
        OrbMode.THINKING -> IceBlue
        OrbMode.SPEAKING -> ElectricCyan
        OrbMode.ERROR -> AmberWarning
    }

    val cd = stringResource(R.string.cd_jarvis_orb)
    val clickableModifier = if (onClick != null) {
        Modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = false, radius = size / 2, color = primaryColor),
                role = Role.Button,
                onClick = onClick
            )
            .semantics { contentDescription = cd }
            .testTag("jarvis_orb_button")
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .size(size)
            .then(clickableModifier),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val minDim = this.size.minDimension
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val baseRadius = minDim * 0.44f
            val voiceBoost = smoothedRms * (minDim * 0.06f)

            // Ambient radial energy halo
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = 0.34f * pulse),
                        secondaryColor.copy(alpha = 0.14f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = baseRadius * 1.15f + voiceBoost
                ),
                radius = baseRadius * 1.15f + voiceBoost,
                center = center
            )

            // Outer tick ring (rotating)
            rotate(degrees = slowRotation, pivot = center) {
                val tickOuter = baseRadius * 0.96f + voiceBoost * 0.5f
                val tickInner = baseRadius * 0.89f + voiceBoost * 0.3f
                val count = 36
                for (i in 0 until count) {
                    val angleRad = Math.toRadians((i * (360f / count)).toDouble())
                    val isMajor = i % 3 == 0
                    val start = Offset(
                        center.x + (tickInner * cos(angleRad)).toFloat(),
                        center.y + (tickInner * sin(angleRad)).toFloat()
                    )
                    val end = Offset(
                        center.x + ((if (isMajor) tickOuter * 1.03f else tickOuter) * cos(angleRad)).toFloat(),
                        center.y + ((if (isMajor) tickOuter * 1.03f else tickOuter) * sin(angleRad)).toFloat()
                    )
                    drawLine(
                        color = primaryColor.copy(alpha = if (isMajor) 0.72f else 0.25f),
                        start = start,
                        end = end,
                        strokeWidth = if (isMajor) 2.5.dp.toPx() else 1.2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }

            // Segmented arc-reactor outer arcs
            rotate(degrees = slowRotation * 0.7f, pivot = center) {
                val r = baseRadius * 0.80f + voiceBoost * 0.4f
                val topLeft = Offset(center.x - r, center.y - r)
                val arcSize = Size(r * 2f, r * 2f)
                val stroke = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round)
                drawArc(
                    color = primaryColor.copy(alpha = 0.85f),
                    startAngle = 0f,
                    sweepAngle = 78f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = stroke
                )
                drawArc(
                    color = secondaryColor.copy(alpha = 0.65f),
                    startAngle = 120f,
                    sweepAngle = 92f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = stroke
                )
                drawArc(
                    color = primaryColor.copy(alpha = 0.75f),
                    startAngle = 250f,
                    sweepAngle = 70f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = stroke
                )
            }

            // Counter-rotating inner precision ring
            rotate(degrees = counterRotation, pivot = center) {
                val r = baseRadius * 0.63f + voiceBoost * 0.6f
                val topLeft = Offset(center.x - r, center.y - r)
                val arcSize = Size(r * 2f, r * 2f)
                val stroke = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
                for (a in listOf(18f, 108f, 198f, 288f)) {
                    drawArc(
                        color = IceBlue.copy(alpha = 0.7f),
                        startAngle = a,
                        sweepAngle = 54f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = stroke
                    )
                }
            }

            // Live sound pulse ring when listening or speaking
            if (mode == OrbMode.LISTENING || mode == OrbMode.SPEAKING) {
                val waveRadius = baseRadius * (0.48f + (pulse - 0.90f) * 1.4f) + voiceBoost
                drawCircle(
                    color = primaryColor.copy(alpha = 0.45f),
                    radius = waveRadius,
                    center = center,
                    style = Stroke(width = 2.dp.toPx())
                )
            }

            // Glowing core disc
            val coreRadius = baseRadius * 0.44f * pulse + voiceBoost * 0.45f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        IceBlue.copy(alpha = 0.95f),
                        primaryColor.copy(alpha = 0.78f),
                        secondaryColor.copy(alpha = 0.32f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = coreRadius * 1.25f
                ),
                radius = coreRadius * 1.25f,
                center = center
            )

            // Crisp core rim
            drawCircle(
                color = IceBlue.copy(alpha = 0.85f),
                radius = coreRadius * 0.78f,
                center = center,
                style = Stroke(width = 1.6.dp.toPx())
            )
        }

        val centerIcon = when (mode) {
            OrbMode.LISTENING -> Icons.Rounded.Mic
            OrbMode.SPEAKING -> Icons.Rounded.GraphicEq
            OrbMode.THINKING -> Icons.Rounded.AutoAwesome
            OrbMode.ERROR -> Icons.Rounded.PriorityHigh
            OrbMode.IDLE -> Icons.Rounded.Mic
        }
        Icon(
            imageVector = centerIcon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.background,
            modifier = Modifier.size((size.value * 0.19f).dp)
        )
    }
}
