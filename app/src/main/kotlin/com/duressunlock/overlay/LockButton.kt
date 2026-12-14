package com.duressunlock.overlay

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

/**
 * The lock-screen trigger: a flat white padlock glyph in the style of the One UI lock
 * screen shortcuts (phone / camera in the bottom corners), with the same soft circle
 * highlight while pressed.
 */
@Composable
fun LockButton(
    widthDp: Float,
    heightDp: Float,
    opacity: Float,
    longPress: Boolean,
    onActivate: () -> Unit,
) {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (pressed) 1.12f else 1f, label = "scale")

    Box(
        Modifier
            .size(widthDp.dp, heightDp.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale; alpha = opacity }
            .pointerInput(longPress) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        tryAwaitRelease()
                        pressed = false
                    },
                    onTap = { if (!longPress) onActivate() },
                    onLongPress = { if (longPress) onActivate() },
                )
            },
    ) {
        Canvas(Modifier.size(widthDp.dp, heightDp.dp)) {
            // Nav-bar-icon sized (22dp at the default 48dp width), but never taller than
            // the bar it sits in.
            val glyph = minOf(size.width * 0.46f, size.height * 0.8f)
            drawLockGlyph(Color.White, glyph)
        }
    }
}

/** Rounded padlock outline centred in the draw area. */
fun DrawScope.drawLockGlyph(color: Color, glyphPx: Float) {
    val g = glyphPx
    val stroke = g * 0.095f
    val cx = size.width / 2f
    val cy = size.height / 2f

    val bodyW = g * 0.82f
    val bodyH = g * 0.60f
    val bodyTop = cy - g * 0.5f + g * 0.40f
    val bodyLeft = cx - bodyW / 2f
    drawRoundRect(
        color = color,
        topLeft = Offset(bodyLeft, bodyTop),
        size = Size(bodyW, bodyH),
        cornerRadius = CornerRadius(g * 0.16f),
        style = Stroke(width = stroke),
    )
    // Shackle: an arch sitting on top of the body.
    val shackleW = g * 0.50f
    val shackleTop = cy - g * 0.5f
    drawArc(
        color = color,
        startAngle = 180f,
        sweepAngle = 180f,
        useCenter = false,
        topLeft = Offset(cx - shackleW / 2f, shackleTop),
        size = Size(shackleW, shackleW),
        style = Stroke(width = stroke, cap = StrokeCap.Round),
    )
    val legTop = shackleTop + shackleW / 2f
    drawLine(color, Offset(cx - shackleW / 2f, legTop), Offset(cx - shackleW / 2f, bodyTop), stroke, StrokeCap.Round)
    drawLine(color, Offset(cx + shackleW / 2f, legTop), Offset(cx + shackleW / 2f, bodyTop), stroke, StrokeCap.Round)
    // Keyhole.
    drawCircle(color, radius = g * 0.075f, center = Offset(cx, bodyTop + bodyH * 0.46f))
}
