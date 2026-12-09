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
    accent: Color = Color(0xFF36CFFF)
) {
    val transition = rememberInfiniteTransition(label = "silverVisualizer")
    Row(
        modifier = modifier.fillMaxWidth().height(48.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.Bottom
    ) {
        repeat(24) { index ->
            val low = 0.12f + (index % 4) * 0.025f
            val height = if (playing) {
                val high = 0.35f + ((index * 7) % 10) * 0.055f
                val animatedHeight by transition.animateFloat(
                    initialValue = low,
                    targetValue = high,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 380 + (index % 7) * 90, delayMillis = index * 19),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "visualizerBar$index"
                )
                animatedHeight
            } else {
                low
            }
            Box(
                Modifier.padding(horizontal = 2.dp)
                    .width(5.dp)
                    .height((height * 46f).dp)
                    .background(
                        Brush.verticalGradient(listOf(accent.copy(alpha = 0.55f), accent)),
                        RoundedCornerShape(5.dp)
                    )
            )
        }
    }
}
