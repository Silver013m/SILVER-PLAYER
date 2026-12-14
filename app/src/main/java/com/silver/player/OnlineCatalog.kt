package com.silver.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder

private val CatalogPurple = Color(0xFFB44CFF)
private val CatalogBlue = Color(0xFF36CFFF)
private val CatalogMuted = Color(0xFF9995AA)

internal fun isSecureStreamUrl(streamUrl: String): Boolean = runCatching {
    val uri = URI(streamUrl.trim())
    uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()
}.getOrDefault(false)

data class OnlineTrack(
    val id: String,
    val title: String,
    val artist: String,
    val previewUrl: String
)

data class RadioStation(
    val id: String,
    val name: String,
    val country: String,
    val streamUrl: String
)

private fun getJsonResponse(urlString: String): String {
    val connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 12000
        readTimeout = 15000
        setRequestProperty("User-Agent", "SILVER-PLAYER/1.0")
        setRequestProperty("Accept", "application/json")
    }

    return try {
        val code = connection.responseCode
        if (code !in 200..299) error("HTTP $code")
        connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    } finally {
        connection.disconnect()
    }
}

fun searchOnlineTracks(query: String): List<OnlineTrack> {
    val encoded = URLEncoder.encode(query, "UTF-8")
    val response = getJsonResponse(
        "https://itunes.apple.com/search?term=$encoded&entity=song&limit=35"
    )
    val results = JSONObject(response).optJSONArray("results") ?: return emptyList()
    val tracks = mutableListOf<OnlineTrack>()

    for (index in 0 until results.length()) {
        val item = results.optJSONObject(index) ?: continue
        val preview = item.optString("previewUrl")
        if (preview.isBlank() || preview == "null") continue

        tracks.add(
            OnlineTrack(
                id = item.optString("trackId", index.toString()),
                title = item.optString("trackName", "Unknown track"),
                artist = item.optString("artistName", "Unknown artist"),
                previewUrl = preview
            )
        )
    }
    return tracks
}

fun loadPopularRadioStations(): List<RadioStation> {
    val response = getJsonResponse(
        "https://de1.api.radio-browser.info/json/stations/search?limit=50&order=clickcount&reverse=true&hidebroken=true"
    )
    val results = org.json.JSONArray(response)
    val stations = mutableListOf<RadioStation>()

    for (index in 0 until results.length()) {
        val item = results.optJSONObject(index) ?: continue
        val stream = item.optString("url_resolved").ifBlank {
            item.optString("url")
        }.trim()
        val name = item.optString("name").trim()
        // The app intentionally blocks cleartext traffic; never expose HTTP-only stations.
        if (name.isBlank() || !isSecureStreamUrl(stream)) continue

        stations.add(
            RadioStation(
                id = item.optString("stationuuid", index.toString()),
                name = name,
                country = item.optString("country").ifBlank { "Worldwide" },
                streamUrl = stream
            )
        )
    }
    return stations
}

@Composable
fun OnlineTrackRow(
    track: OnlineTrack,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(15.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF171522)),
        border = BorderStroke(1.dp, CatalogPurple.copy(alpha = 0.22f))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF29203D)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.MusicNote, contentDescription = null, tint = CatalogBlue)
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    track.title,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    track.artist,
                    color = CatalogMuted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text("Preview clip", color = CatalogBlue, fontSize = 10.sp)
            }
            Icon(Icons.Default.PlayArrow, contentDescription = "Play preview", tint = CatalogPurple)
        }
    }
}

@Composable
fun RadioStationRow(
    station: RadioStation,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(15.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF171522)),
        border = BorderStroke(1.dp, Color(0xFF00E6B8).copy(alpha = 0.2f))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF12352F)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Radio, contentDescription = null, tint = Color(0xFF00E6B8))
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    station.name,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    station.country,
                    color = CatalogMuted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text("LIVE RADIO", color = Color(0xFF00E6B8), fontSize = 10.sp)
            }
            Icon(Icons.Default.PlayArrow, contentDescription = "Play radio", tint = Color(0xFF00E6B8))
        }
    }
}
