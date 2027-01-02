package com.makefunstuff.herdr.ui.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * A box with a dashed rounded-rect border drawn as a Canvas overlay.
 * Use for call-to-action buttons like "Dispatch new agent task" and "Add machine over SSH".
 */
@Composable
fun DashedBorderBox(
    color: Color,
    shapeRadius: Dp,
    dash: Dp = 6.dp,
    gap: Dp = 4.dp,
    strokeWidth: Dp = 1.dp,
    modifier: Modifier = Modifier,
    content: @androidx.compose.runtime.Composable androidx.compose.foundation.layout.BoxScope.() -> Unit,
) {
    Box(modifier) {
        content()
        Canvas(Modifier.fillMaxSize()) {
            val radius = with(density) { shapeRadius.toPx() }
            drawRoundRect(
                color = color,
                style = Stroke(
                    width = with(density) { strokeWidth.toPx() },
                    pathEffect = PathEffect.dashPathEffect(
                        floatArrayOf(with(density) { dash.toPx() }, with(density) { gap.toPx() })
                    ),
                ),
                size = size,
                cornerRadius = CornerRadius(radius, radius),
            )
        }
    }
}
