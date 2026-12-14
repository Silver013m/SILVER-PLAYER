package com.silver.player

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Composable
fun DynamicVisualizer(
    playing: Boolean,
    modifier: Modifier = Modifier,
    accent: Color = Color(0xFF36CFFF),
    liveLevels: List<Float> = emptyList()
) {
    Row(
        modifier = modifier.fillMaxWidth().height(110.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.Bottom
    ) {
        repeat(24) { index ->
            val low = 0.10f + (index % 4) * 0.02f
            val measured = liveLevels.getOrNull(index)?.coerceIn(0f, 1f)

            when {
                playing && measured == null -> {
                    AnimatedVisualizerBar(index = index, low = low, accent = accent)
                }
                else -> {
                    val height = if (playing) 0.08f + (measured ?: 0f) * 0.92f else low
                    VisualizerBar(height = height, accent = accent)
                }
            }
        }
    }
}

@Composable
private fun AnimatedVisualizerBar(
    index: Int,
    low: Float,
    accent: Color
) {
    val transition = rememberInfiniteTransition(label = "silverVisualizerBar$index")
    val animatedHeight by transition.animateFloat(
        initialValue = low,
        targetValue = 0.32f + ((index * 7) % 10) * 0.055f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = 380 + (index % 7) * 90,
                delayMillis = index * 19
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "visualizerBar$index"
    )
    VisualizerBar(height = animatedHeight, accent = accent)
}

@Composable
private fun VisualizerBar(
    height: Float,
    accent: Color
) {
    Box(
        Modifier
            .padding(horizontal = 2.dp)
            .width(5.dp)
            .height((height.coerceIn(0f, 1f) * 100f).dp)
            .background(
                Brush.verticalGradient(listOf(accent.copy(alpha = 0.55f), accent)),
                RoundedCornerShape(5.dp)
            )
    )
}
