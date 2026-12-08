
package com.silver.player

fun formatDuration(milliseconds: Long): String {
    if (milliseconds < 0) return "00:00"

    val totalSeconds = milliseconds / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60

    return "%02d:%02d".format(minutes, seconds)
}
