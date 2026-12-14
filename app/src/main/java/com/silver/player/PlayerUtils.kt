package com.silver.player

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

fun formatDuration(milliseconds: Long): String {
    if (milliseconds < 0L) return "00:00"

    val totalSeconds = milliseconds / 1_000L
    val hours = totalSeconds / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L

    return if (hours > 0L) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%02d:%02d".format(minutes, seconds)
    }
}

fun advanceCrossfadeElapsed(
    elapsedMediaMs: Long,
    wallClockDeltaMs: Long,
    playbackSpeed: Float
): Long {
    val safeElapsed = elapsedMediaMs.coerceAtLeast(0L)
    val safeDelta = wallClockDeltaMs.coerceAtLeast(0L)
    val safeSpeed = if (playbackSpeed.isFinite()) playbackSpeed.coerceAtLeast(0f) else 1f
    return safeElapsed + (safeDelta.toDouble() * safeSpeed).toLong()
}

data class CrossfadeGains(val outgoing: Float, val incoming: Float)

fun calculateCrossfadeGains(progress: Float): CrossfadeGains {
    val normalized = progress.coerceIn(0f, 1f)
    val angle = normalized * (PI / 2.0)
    return CrossfadeGains(
        outgoing = cos(angle).toFloat().coerceIn(0f, 1f),
        incoming = sin(angle).toFloat().coerceIn(0f, 1f)
    )
}

fun calculateFftLevels(fft: ByteArray, barCount: Int = 24): List<Float> {
    if (fft.size < 4 || barCount <= 0) return emptyList()
    val binCount = fft.size / 2
    if (binCount < 2) return List(barCount) { 0f }
    return List(barCount) { bar ->
        val start = 1 + ((bar.toDouble() / barCount) * (bar.toDouble() / barCount) * (binCount - 2)).toInt()
        val end = 1 + (((bar + 1.0) / barCount) * ((bar + 1.0) / barCount) * (binCount - 2)).toInt()
        var peak = 0.0
        for (bin in start..maxOf(start, end).coerceAtMost(binCount - 1)) {
            val real = fft[bin * 2].toInt()
            val imaginary = fft[bin * 2 + 1].toInt()
            peak = maxOf(peak, hypot(real.toDouble(), imaginary.toDouble()))
        }
        sqrt((peak / 180.0).coerceIn(0.0, 1.0)).toFloat()
    }
}
