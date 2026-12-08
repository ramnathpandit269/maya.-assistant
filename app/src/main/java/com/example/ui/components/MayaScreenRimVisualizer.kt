package com.example.ui.components

import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.SweepGradient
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.model.MayaOrbState
import com.example.ui.theme.CyberBlue
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.CyberGold
import com.example.ui.theme.CyberPink
import com.example.ui.theme.CyberPurple
import com.example.ui.theme.CyberTurquoise

@Composable
fun MayaScreenRimVisualizer(
    orbState: MayaOrbState,
    isLiveMode: Boolean,
    audioLevel: Float,
    modifier: Modifier = Modifier
) {
    val isActive = orbState != MayaOrbState.IDLE || isLiveMode

    val visibilityAlpha by animateFloatAsState(
        targetValue = if (isActive) 1f else 0f,
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "rim_visibility_alpha"
    )

    if (visibilityAlpha <= 0.01f) return

    val smoothAudio by animateFloatAsState(
        targetValue = audioLevel.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 320f),
        label = "rim_audio_level"
    )

    val infinite = rememberInfiniteTransition(label = "rim_infinite_transition")

    val primaryRotation by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rim_primary_rotation"
    )

    val counterRotation by infinite.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rim_counter_rotation"
    )

    val pulseBreath by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "rim_pulse_breath"
    )

    val stateBoost = when (orbState) {
        MayaOrbState.SPEAKING -> 1.22f
        MayaOrbState.LISTENING -> 1.12f
        MayaOrbState.PROCESSING -> 1.0f
        MayaOrbState.IDLE -> if (isLiveMode) 0.78f else 0f
    }

    val primaryColors = remember {
        intArrayOf(
            CyberBlue.toArgb(),
            CyberCyan.toArgb(),
            CyberPurple.toArgb(),
            CyberPink.toArgb(),
            CyberGold.toArgb(),
            CyberTurquoise.toArgb(),
            CyberBlue.toArgb()
        )
    }

    val secondaryColors = remember {
        intArrayOf(
            CyberCyan.toArgb(),
            CyberGold.toArgb(),
            CyberPink.toArgb(),
            CyberPurple.toArgb(),
            CyberBlue.toArgb(),
            CyberCyan.toArgb()
        )
    }

    val primaryPositions = remember {
        floatArrayOf(0f, 0.17f, 0.34f, 0.52f, 0.70f, 0.85f, 1f)
    }

    // Native Skia Paint & Matrix reused across frames for zero-allocation 60fps real-device rendering
    val outerPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE } }
    val midPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE } }
    val corePaint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE } }
    val innerPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE } }
    val primaryMatrix = remember { Matrix() }
    val secondaryMatrix = remember { Matrix() }
    val drawRect = remember { RectF() }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .zIndex(999f)
            .testTag("maya_screen_rim_visualizer")
    ) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        val cx = w / 2f
        val cy = h / 2f
        val cornerPx = 24.dp.toPx()

        val primaryShader = SweepGradient(cx, cy, primaryColors, primaryPositions).apply {
            primaryMatrix.setRotate(primaryRotation, cx, cy)
            setLocalMatrix(primaryMatrix)
        }
        val secondaryShader = SweepGradient(cx, cy, secondaryColors, null).apply {
            secondaryMatrix.setRotate(counterRotation, cx, cy)
            setLocalMatrix(secondaryMatrix)
        }

        val dynamicFactor = (0.42f + smoothAudio * 0.68f + pulseBreath * 0.24f) * stateBoost

        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas

            // 1. Wide outer ambient glow along full physical screen edges
            val outerStrokePx = (24.dp.toPx() + smoothAudio * 16.dp.toPx()) * stateBoost.coerceAtLeast(0.75f)
            outerPaint.shader = primaryShader
            outerPaint.strokeWidth = outerStrokePx
            outerPaint.alpha = (62f * visibilityAlpha * dynamicFactor).toInt().coerceIn(0, 120)
            drawRect.set(0f, 0f, w, h)
            native.drawRoundRect(drawRect, cornerPx, cornerPx, outerPaint)

            // 2. Mid neon rim aura
            val midStrokePx = (12.dp.toPx() + smoothAudio * 9.dp.toPx()) * stateBoost.coerceAtLeast(0.8f)
            midPaint.shader = secondaryShader
            midPaint.strokeWidth = midStrokePx
            midPaint.alpha = (115f * visibilityAlpha * dynamicFactor).toInt().coerceIn(0, 180)
            val midInset = 2.dp.toPx()
            drawRect.set(midInset, midInset, w - midInset, h - midInset)
            native.drawRoundRect(drawRect, cornerPx, cornerPx, midPaint)

            // 3. Crisp primary rotating multi-color edge bar
            val coreStrokePx = 4.5.dp.toPx() + smoothAudio * 3.dp.toPx()
            corePaint.shader = primaryShader
            corePaint.strokeWidth = coreStrokePx
            corePaint.alpha = (245f * visibilityAlpha).toInt().coerceIn(0, 255)
            val halfCore = coreStrokePx / 2f
            drawRect.set(halfCore, halfCore, w - halfCore, h - halfCore)
            native.drawRoundRect(drawRect, cornerPx, cornerPx, corePaint)

            // 4. Fine inner counter-rotating highlight shimmer
            val innerStrokePx = 1.8.dp.toPx() + smoothAudio * 1.4.dp.toPx()
            val inset = coreStrokePx + innerStrokePx
            innerPaint.shader = secondaryShader
            innerPaint.strokeWidth = innerStrokePx
            innerPaint.alpha = (160f * visibilityAlpha * (0.65f + pulseBreath * 0.35f)).toInt().coerceIn(0, 225)
            drawRect.set(inset, inset, w - inset, h - inset)
            native.drawRoundRect(drawRect, cornerPx, cornerPx, innerPaint)
        }
    }
}
