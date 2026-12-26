package com.silver.player

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Download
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
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder

private const val AUDIUS_BASE = "https://api.audius.co/v1"
private const val AUDIUS_APP_NAME = "SILVER_PLAYER"
private val CatalogPurple = Color(0xFFC7A45A)
private val CatalogBlue = Color(0xFFB8C0C8)
private val CatalogMuted = Color(0xFF8D969F)

internal fun isSecureStreamUrl(streamUrl: String): Boolean = runCatching {
    val uri = URI(streamUrl.trim())
    uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()
}.getOrDefault(false)

data class OnlineTrack(
    val id: String,
    val title: String,
    val artist: String,
    val streamUrl: String,
    val durationSeconds: Long = 0L,
    val artworkUrl: String? = null,
    val source: String = "Audius",
    val isPreview: Boolean = false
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
        connectTimeout = 10000
        readTimeout = 15000
        instanceFollowRedirects = true
        setRequestProperty("User-Agent", "SILVER-PLAYER/1.1 (Android)")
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

private fun parseAudiusTracks(response: String): List<OnlineTrack> {
    val results = JSONObject(response).optJSONArray("data") ?: return emptyList()
    val tracks = mutableListOf<OnlineTrack>()
    for (index in 0 until results.length()) {
        val item = results.optJSONObject(index) ?: continue
        val id = item.optString("id").trim()
        val title = item.optString("title").trim()
        val artist = item.optJSONObject("user")?.optString("name")?.trim().orEmpty()
        if (id.isBlank() || title.isBlank()) continue
        val artwork = item.optJSONObject("artwork")?.let { art ->
            art.optString("150x150").takeIf { it.startsWith("https://") }
                ?: art.optString("480x480").takeIf { it.startsWith("https://") }
        }
        tracks += OnlineTrack(
            id = id,
            title = title,
            artist = artist.ifBlank { "Audius creator" },
            streamUrl = "$AUDIUS_BASE/tracks/$id/stream?app_name=$AUDIUS_APP_NAME",
            durationSeconds = item.optLong("duration", 0L).coerceAtLeast(0L),
            artworkUrl = artwork
        )
    }
    return tracks
}

/** Full-length public tracks from the Audius open music catalogue. */
fun searchOnlineTracks(query: String): List<OnlineTrack> {
    val encoded = URLEncoder.encode(query.trim(), "UTF-8")
    require(encoded.isNotBlank()) { "Search query is empty." }
    val audiusResult = runCatching {
        parseAudiusTracks(
            getJsonResponse("$AUDIUS_BASE/tracks/search?query=$encoded&limit=30&sort_method=relevant&app_name=$AUDIUS_APP_NAME")
        )
    }.getOrElse { emptyList() }

    // Apple previews are retained as a clearly-labelled fallback/additional catalogue.
    val appleResult = runCatching {
        val response = getJsonResponse(
            "https://itunes.apple.com/search?term=$encoded&entity=song&limit=25"
        )
        val results = JSONObject(response).optJSONArray("results") ?: JSONArray()
        buildList {
            for (index in 0 until results.length()) {
                val item = results.optJSONObject(index) ?: continue
                val preview = item.optString("previewUrl").trim()
                if (!isSecureStreamUrl(preview)) continue
                add(
                    OnlineTrack(
                        id = "apple-${item.optString("trackId", index.toString())}",
                        title = item.optString("trackName", "Unknown track"),
                        artist = item.optString("artistName", "Unknown artist"),
                        streamUrl = preview,
                        durationSeconds = 30L,
                        artworkUrl = item.optString("artworkUrl100").takeIf { it.startsWith("https://") },
                        source = "Apple Music",
                        isPreview = true
                    )
                )
            }
        }
    }.getOrElse { emptyList() }

    val combined = audiusResult + appleResult
    if (combined.isEmpty()) error("No online tracks are available right now.")
    return combined.distinctBy { it.id }
}

/**
 * Queue a full-length Audius track in Android's native download manager.
 * Preview clips and untrusted/non-HTTPS URLs are deliberately rejected.
 */
fun enqueueOnlineTrackDownload(context: Context, track: OnlineTrack): Long {
    require(!track.isPreview) { "Preview clips cannot be downloaded." }
    require(track.source == "Audius") { "This source does not expose a full-track download." }
    require(isSecureStreamUrl(track.streamUrl)) { "Only secure HTTPS downloads are supported." }

    val safeName = "${track.artist} - ${track.title}"
        .filter { it.isLetterOrDigit() || it in " ._-()" }
        .trim()
        .take(120)
        .ifBlank { "SILVER_PLAYER_${track.id}" }

    val request = DownloadManager.Request(Uri.parse(track.streamUrl))
        .setTitle(track.title)
        .setDescription("SILVER PLAYER • ${track.artist}")
        .setMimeType("audio/mpeg")
        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        .setAllowedOverMetered(true)
        .setAllowedOverRoaming(false)
        .setDestinationInExternalPublicDir(
            Environment.DIRECTORY_MUSIC,
            "SILVER PLAYER/$safeName.mp3"
        )

    val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
    return manager.enqueue(request)
}

/** Fresh popular tracks for the online discovery landing page. */
fun loadTrendingOnlineTracks(): List<OnlineTrack> {
    val response = getJsonResponse(
        "$AUDIUS_BASE/tracks/trending?time=week&limit=30&app_name=$AUDIUS_APP_NAME"
    )
    return parseAudiusTracks(response)
}

fun loadPopularRadioStations(query: String = "", tag: String = ""): List<RadioStation> {
    val params = buildList {
        add("limit=100")
        add("order=clickcount")
        add("reverse=true")
        add("hidebroken=true")
        if (query.isNotBlank()) add("name=${URLEncoder.encode(query.trim(), "UTF-8")}")
        if (tag.isNotBlank()) add("tag=${URLEncoder.encode(tag.trim(), "UTF-8")}")
    }.joinToString("&")
    val response = getJsonResponse(
        "https://de1.api.radio-browser.info/json/stations/search?$params"
    )
    val results = JSONArray(response)
    val stations = mutableListOf<RadioStation>()
    for (index in 0 until results.length()) {
        val item = results.optJSONObject(index) ?: continue
        val stream = item.optString("url_resolved").ifBlank { item.optString("url") }.trim()
        val name = item.optString("name").trim()
        // Respect Android's cleartext policy and only expose secure HTTPS streams.
        if (name.isBlank() || !isSecureStreamUrl(stream)) continue
        stations += RadioStation(
            id = item.optString("stationuuid", index.toString()),
            name = name,
            country = item.optString("country").ifBlank { "Worldwide" },
            streamUrl = stream
        )
    }
    return stations.distinctBy { it.id }
}

@Composable
fun OnlineTrackRow(
    track: OnlineTrack,
    onClick: () -> Unit,
    onDownload: (() -> Unit)? = null
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp).clickable(onClick = onClick),
        shape = RoundedCornerShape(15.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF171B20)),
        border = BorderStroke(1.dp, CatalogPurple.copy(alpha = 0.22f))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(44.dp).clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF292D32)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.MusicNote, contentDescription = null, tint = CatalogBlue)
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(track.title, color = Color.White, fontWeight = FontWeight.Bold,
                    fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(track.artist, color = CatalogMuted, fontSize = 11.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                val duration = if (track.durationSeconds > 0L) {
                    val minutes = track.durationSeconds / 60L
                    val seconds = track.durationSeconds % 60L
                    " • %d:%02d".format(minutes, seconds)
                } else ""
                Text(
                    if (track.isPreview) "30-SECOND PREVIEW$duration • ${track.source.uppercase()}"
                    else "FULL TRACK$duration • ${track.source.uppercase()}",
                    color = if (track.isPreview) CatalogMuted else CatalogBlue,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Icon(Icons.Default.PlayArrow, contentDescription = "Play track", tint = CatalogPurple)
            if (onDownload != null && !track.isPreview && track.source == "Audius") {
                IconButton(onClick = onDownload) {
                    Icon(Icons.Default.Download, contentDescription = "Download track", tint = CatalogBlue)
                }
            }
        }
    }
}

@Composable
fun RadioStationRow(
    station: RadioStation,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp).clickable(onClick = onClick),
        shape = RoundedCornerShape(15.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF171B20)),
        border = BorderStroke(1.dp, Color(0xFF00C9A7).copy(alpha = 0.2f))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(44.dp).clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF12352F)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Radio, contentDescription = null, tint = Color(0xFF00C9A7))
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(station.name, color = Color.White, fontWeight = FontWeight.Bold,
                    fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(station.country, color = CatalogMuted, fontSize = 11.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("LIVE RADIO • HTTPS", color = Color(0xFF00C9A7),
                    fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
            }
            Icon(Icons.Default.PlayArrow, contentDescription = "Play radio", tint = Color(0xFF00C9A7))
        }
    }
}
