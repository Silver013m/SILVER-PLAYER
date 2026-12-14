package com.silver.player

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun DrivingModeScreen(
    title: String,
    artist: String,
    playing: Boolean,
    accent: Color = Color(0xFF00E6B8),
    accentContent: Color = Color(0xFF090B0D),
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onExit: () -> Unit,
    themeBackground: Color = Color(0xFF171522),
    primaryText: Color = Color.White,
    secondaryText: Color = Color(0xFF9995AA)
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onExit) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Exit driving mode", tint = primaryText)
            }
            Text(
                "DRIVING MODE",
                color = accent,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp
            )
        }

        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val wideLayout = maxWidth >= 520.dp
            if (wideLayout) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TrackInfoCard(
                        title = title,
                        artist = artist,
                        modifier = Modifier.weight(1f),
                        themeBackground = themeBackground,
                        primaryText = primaryText,
                        secondaryText = secondaryText
                    )
                    PlaybackControls(
                        playing = playing,
                        accent = accent,
                        modifier = Modifier.weight(1.15f),
                        compact = true,
                        controlSurface = themeBackground,
                        controlContent = primaryText,
                        accentContent = accentContent,
                        onPlayPause = onPlayPause,
                        onNext = onNext,
                        onPrevious = onPrevious
                    )
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TrackInfoCard(
                        title = title,
                        artist = artist,
                        modifier = Modifier.fillMaxWidth(),
                        themeBackground = themeBackground,
                        primaryText = primaryText,
                        secondaryText = secondaryText
                    )
                    PlaybackControls(
                        playing = playing,
                        accent = accent,
                        modifier = Modifier.fillMaxWidth(),
                        compact = false,
                        controlSurface = themeBackground,
                        controlContent = primaryText,
                        accentContent = accentContent,
                        onPlayPause = onPlayPause,
                        onNext = onNext,
                        onPrevious = onPrevious
                    )
                }
            }
        }

        Text(
            "Use voice control or stop safely before interacting with your phone.",
            modifier = Modifier.align(Alignment.CenterHorizontally),
            color = Color(0xFF9995AA),
            fontSize = 10.sp
        )
    }
}

@Composable
private fun TrackInfoCard(
    title: String,
    artist: String,
    modifier: Modifier = Modifier,
    themeBackground: Color,
    primaryText: Color,
    secondaryText: Color
) {
    Surface(
        modifier = modifier,
        color = themeBackground.copy(alpha = 0.94f),
        shape = RoundedCornerShape(24.dp)
    ) {
        Column(
            Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                title,
                color = primaryText,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(8.dp))
            Text(
                artist,
                color = secondaryText,
                fontSize = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PlaybackControls(
    playing: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    compact: Boolean,
    controlSurface: Color,
    controlContent: Color,
    accentContent: Color,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FilledTonalButton(
            onClick = onPrevious,
            modifier = Modifier.weight(1f).height(if (compact) 68.dp else 76.dp),
            shape = RoundedCornerShape(20.dp),
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = controlSurface.copy(alpha = 0.96f),
                contentColor = controlContent
            )
        ) {
            Icon(Icons.Default.SkipPrevious, contentDescription = "Previous", modifier = Modifier.size(34.dp))
        }
        Button(
            onClick = onPlayPause,
            modifier = Modifier.weight(1.25f).height(if (compact) 78.dp else 88.dp),
            shape = RoundedCornerShape(24.dp),
            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = accentContent)
        ) {
            Icon(
                if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = if (playing) "Pause" else "Play",
                modifier = Modifier.size(42.dp)
            )
        }
        FilledTonalButton(
            onClick = onNext,
            modifier = Modifier.weight(1f).height(if (compact) 76.dp else 84.dp),
            shape = RoundedCornerShape(20.dp),
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = controlSurface.copy(alpha = 0.96f),
                contentColor = controlContent
            )
        ) {
            Icon(Icons.Default.SkipNext, contentDescription = "Next", modifier = Modifier.size(38.dp))
        }
    }
}
