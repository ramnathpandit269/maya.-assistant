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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.MayaOrbState
import com.example.ui.theme.CyberAmber
import com.example.ui.theme.CyberBlue
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.CyberEmerald
import com.example.ui.theme.CyberSurface
import com.example.ui.theme.CyberTextPrimary
import com.example.ui.theme.CyberTextSecondary
import com.example.ui.theme.CyberTurquoise
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun MayaCyberOrb(
    orbState: MayaOrbState,
    audioLevel: Float,
    isLiveMode: Boolean,
    customAvatarPath: String,
    partialTranscript: String,
    onTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "maya_orb_transition")

    val spinDuration = when (orbState) {
        MayaOrbState.PROCESSING -> 2600
        MayaOrbState.SPEAKING -> 4500
        MayaOrbState.LISTENING -> 5200
        MayaOrbState.IDLE -> 16000
    }

    val outerRotation by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = spinDuration, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "outer_rotation"
    )

    val innerRotation by infinite.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = (spinDuration * 0.65f).toInt().coerceAtLeast(1500), easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "inner_rotation"
    )

    val idleBreath by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "idle_breath"
    )

    val wavePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )

    val smoothLevel by animateFloatAsState(
        targetValue = audioLevel.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 280f),
        label = "smooth_audio_level"
    )

    val activeAccent = when {
        orbState == MayaOrbState.LISTENING -> CyberAmber
        orbState == MayaOrbState.SPEAKING -> CyberCyan
        orbState == MayaOrbState.PROCESSING -> CyberTurquoise
        isLiveMode -> CyberEmerald
        else -> CyberCyan
    }

    val secondaryAccent = when (orbState) {
        MayaOrbState.LISTENING -> CyberCyan
        MayaOrbState.SPEAKING -> CyberEmerald
        MayaOrbState.PROCESSING -> CyberBlue
        MayaOrbState.IDLE -> CyberBlue
    }

    // Avatar dances up-and-down and pulses with voice/sound waves
    val isActiveAudio = orbState == MayaOrbState.SPEAKING || orbState == MayaOrbState.LISTENING
    val avatarScale = if (isActiveAudio) {
        1.0f + (smoothLevel * 0.12f) + (sin(wavePhase) * 0.03f * (0.4f + smoothLevel))
    } else {
        1.0f + idleBreath * 0.025f
    }
    val avatarBobDp = if (isActiveAudio) {
        (sin(wavePhase * 1.5f) * (4f + smoothLevel * 7f)).dp
    } else {
        ((idleBreath - 0.5f) * 3f).dp
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(168.dp)
                .testTag("maya_cyber_orb")
                .clickable(onClick = onTap),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val maxR = size.minDimension / 2f

                // Outer radial holographic glow
                val glowRadius = maxR * (0.86f + smoothLevel * 0.14f + idleBreath * 0.04f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            activeAccent.copy(alpha = 0.28f + smoothLevel * 0.22f),
                            secondaryAccent.copy(alpha = 0.12f + smoothLevel * 0.1f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = glowRadius
                    ),
                    radius = glowRadius,
                    center = center
                )

                // Audio-reactive radial equalizer spikes around ring when speaking or listening
                if (isActiveAudio || orbState == MayaOrbState.PROCESSING) {
                    val barsCount = 36
                    val baseR = maxR * 0.78f
                    for (i in 0 until barsCount) {
                        val angleRad = (i * (360f / barsCount)) * (PI / 180.0)
                        val wave = (sin(wavePhase + i * 0.55) * 0.5 + 0.5).toFloat()
                        val amp = (6f + (smoothLevel * 18f + 5f) * wave)
                        val start = Offset(
                            x = center.x + (baseR * cos(angleRad)).toFloat(),
                            y = center.y + (baseR * sin(angleRad)).toFloat()
                        )
                        val end = Offset(
                            x = center.x + ((baseR + amp) * cos(angleRad)).toFloat(),
                            y = center.y + ((baseR + amp) * sin(angleRad)).toFloat()
                        )
                        drawLine(
                            color = activeAccent.copy(alpha = 0.35f + wave * 0.55f),
                            start = start,
                            end = end,
                            strokeWidth = 2.4f,
                            cap = StrokeCap.Round
                        )
                    }
                }

                // Ring 1: Rotating dashed outer orbit ring
                rotate(degrees = outerRotation, pivot = center) {
                    val r1 = maxR * 0.84f
                    drawCircle(
                        color = activeAccent.copy(alpha = 0.52f),
                        radius = r1,
                        center = center,
                        style = Stroke(
                            width = 2.5f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 12f), 0f)
                        )
                    )
                }

                // Ring 2: Counter-rotating neon dual arcs
                rotate(degrees = innerRotation, pivot = center) {
                    val r2 = maxR * 0.72f
                    val arcSize = Size(r2 * 2f, r2 * 2f)
                    val topLeft = Offset(center.x - r2, center.y - r2)
                    drawArc(
                        color = activeAccent,
                        startAngle = 0f,
                        sweepAngle = 115f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = 4.2f, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = secondaryAccent,
                        startAngle = 180f,
                        sweepAngle = 115f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = 4.2f, cap = StrokeCap.Round)
                    )
                }

                // Ring 3: Subtle inner glowing tech ring
                val r3 = maxR * 0.62f
                drawCircle(
                    color = CyberTurquoise.copy(alpha = 0.38f + smoothLevel * 0.3f),
                    radius = r3,
                    center = center,
                    style = Stroke(width = 1.6f)
                )
            }

            // Center glowing circular Maya avatar
            Box(
                modifier = Modifier
                    .offset(y = avatarBobDp)
                    .scale(avatarScale)
                    .size(94.dp)
                    .clip(CircleShape)
                    .background(CyberSurface)
                    .border(
                        width = 2.dp,
                        brush = Brush.sweepGradient(
                            colors = listOf(activeAccent, secondaryAccent, CyberCyan, activeAccent)
                        ),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                val hasCustomFile = customAvatarPath.isNotBlank() && File(customAvatarPath).exists()
                if (hasCustomFile) {
                    AsyncImage(
                        model = File(customAvatarPath),
                        contentDescription = stringResource(R.string.cd_maya_orb),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Image(
                        painter = painterResource(id = R.drawable.img_maya_avatar_1796648135637),
                        contentDescription = stringResource(R.string.cd_maya_orb),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        // Dynamic wave bars + status text below orb
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(CyberSurface.copy(alpha = 0.85f))
                .border(1.dp, activeAccent.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
                .padding(horizontal = 12.dp, vertical = 4.dp)
        ) {
            if (isActiveAudio) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.height(14.dp)
                ) {
                    repeat(5) { idx ->
                        val hFrac = (sin(wavePhase + idx * 0.9f) * 0.5f + 0.5f)
                        val barH = (4f + (10f * hFrac * (0.4f + smoothLevel))).dp
                        Box(
                            modifier = Modifier
                                .width(2.5.dp)
                                .height(barH)
                                .clip(RoundedCornerShape(4.dp))
                                .background(activeAccent)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
            }

            val label = when {
                orbState == MayaOrbState.LISTENING && partialTranscript.isNotBlank() ->
                    "“$partialTranscript”"
                orbState == MayaOrbState.LISTENING && isLiveMode ->
                    "Live सुन रही हूँ • 'माया' बोलें"
                orbState == MayaOrbState.LISTENING ->
                    stringResource(R.string.maya_subtitle_listening)
                orbState == MayaOrbState.PROCESSING ->
                    stringResource(R.string.maya_subtitle_processing)
                orbState == MayaOrbState.SPEAKING ->
                    stringResource(R.string.maya_subtitle_speaking)
                isLiveMode ->
                    stringResource(R.string.maya_subtitle_live)
                else ->
                    "टैप करें • बोलें या लिखें"
            }

            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (partialTranscript.isNotBlank()) CyberTextPrimary else activeAccent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}
