package com.silver.player

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.webkit.URLUtil
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private data class SilverDownload(
    val id: Long,
    val title: String,
    val status: Int,
    val downloaded: Long,
    val total: Long,
    val source: String,
    val reason: Int
) {
    val progress: Float get() = if (total > 0L) (downloaded.toFloat() / total).coerceIn(0f, 1f) else 0f
}

@Composable
fun MusicDownloaderScreen(accent: Color, isLightTheme: Boolean) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val manager = remember { context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager }
    var downloadUrl by rememberSaveable { mutableStateOf("") }
    var customName by rememberSaveable { mutableStateOf("") }
    var statusMessage by rememberSaveable { mutableStateOf("") }
    var downloads by remember { mutableStateOf(emptyList<SilverDownload>()) }
    val surface = if (isLightTheme) Color.White else Color(0xFF151A1F)
    val primary = if (isLightTheme) Color(0xFF202431) else Color.White
    val secondary = if (isLightTheme) Color(0xFF687080) else Color(0xFF9AA3AC)

    fun refreshDownloads() {
        val rows = mutableListOf<SilverDownload>()
        val cursor = manager.query(DownloadManager.Query().setFilterByStatus(
            DownloadManager.STATUS_PENDING or DownloadManager.STATUS_RUNNING or
                DownloadManager.STATUS_PAUSED or DownloadManager.STATUS_SUCCESSFUL or
                DownloadManager.STATUS_FAILED
        ))
        cursor?.use {
            val idCol = it.getColumnIndex(DownloadManager.COLUMN_ID)
            val titleCol = it.getColumnIndex(DownloadManager.COLUMN_TITLE)
            val statusCol = it.getColumnIndex(DownloadManager.COLUMN_STATUS)
            val bytesCol = it.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
            val totalCol = it.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
            val uriCol = it.getColumnIndex(DownloadManager.COLUMN_URI)
            val reasonCol = it.getColumnIndex(DownloadManager.COLUMN_REASON)
            while (it.moveToNext()) {
                rows += SilverDownload(
                    id = it.getLong(idCol),
                    title = it.getString(titleCol) ?: "Music download",
                    status = it.getInt(statusCol),
                    downloaded = it.getLong(bytesCol),
                    total = it.getLong(totalCol),
                    source = it.getString(uriCol) ?: "",
                    reason = it.getInt(reasonCol)
                )
            }
        }
        downloads = rows.sortedByDescending { it.id }
    }

    LaunchedEffect(manager) {
        while (true) {
            refreshDownloads()
            delay(1_000)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = surface),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
        ) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Default.Download, contentDescription = null, tint = accent)
                Text("SILVER MUSIC DOWNLOADER", color = primary, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text("Add a direct HTTPS audio-file link. Downloads are saved to Music/SILVER PLAYER.", color = secondary, fontSize = 12.sp)
                OutlinedTextField(
                    value = downloadUrl, onValueChange = { downloadUrl = it },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("Direct audio URL") },
                    leadingIcon = { Icon(Icons.Default.Link, contentDescription = null) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
                )
                OutlinedTextField(
                    value = customName, onValueChange = { customName = it },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("File name (optional)") }, placeholder = { Text("My song.mp3") }
                )
                Button(
                    onClick = {
                        val uri = runCatching { Uri.parse(downloadUrl.trim()) }.getOrNull()
                        if (uri == null || uri.scheme != "https" || uri.host.isNullOrBlank()) {
                            statusMessage = "Enter a valid HTTPS direct-download URL."
                        } else {
                            runCatching {
                                val guessed = URLUtil.guessFileName(downloadUrl.trim(), null, "audio/mpeg")
                                val name = sanitizeName(customName.trim().ifBlank { guessed })
                                val request = DownloadManager.Request(uri)
                                    .setTitle(name)
                                    .setDescription("SILVER PLAYER • authorized music download")
                                    .setMimeType("audio/*")
                                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                                    .setAllowedOverMetered(true)
                                    .setAllowedOverRoaming(false)
                                    .setDestinationInExternalPublicDir(Environment.DIRECTORY_MUSIC, "SILVER PLAYER/$name")
                                manager.enqueue(request)
                                downloadUrl = ""
                                customName = ""
                                statusMessage = "Added to download queue."
                                refreshDownloads()
                                Toast.makeText(context, "Download added", Toast.LENGTH_SHORT).show()
                            }.onFailure { statusMessage = "Download could not start: ${it.localizedMessage ?: "unknown error"}" }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                    enabled = downloadUrl.isNotBlank()
                ) {
                    Icon(Icons.Default.Download, contentDescription = null)
                    Spacer(Modifier.height(0.dp))
                    Text("  ADD TO DOWNLOAD QUEUE", fontWeight = FontWeight.Bold)
                }
                if (statusMessage.isNotBlank()) Text(statusMessage, color = accent, fontSize = 12.sp)
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("DOWNLOAD QUEUE", color = accent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            Text("${downloads.size} items", color = secondary, fontSize = 11.sp)
        }
        if (downloads.isEmpty()) {
            Card(colors = CardDefaults.cardColors(containerColor = surface), shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Folder, contentDescription = null, tint = accent)
                    Text("No downloads yet", color = primary, fontWeight = FontWeight.Bold)
                    Text("Your active, completed and failed downloads will appear here.", color = secondary, fontSize = 12.sp)
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.height(360.dp)) {
                items(downloads, key = { it.id }) { item ->
                    val state = when (item.status) {
                        DownloadManager.STATUS_PENDING -> "Waiting"
                        DownloadManager.STATUS_RUNNING -> "Downloading"
                        DownloadManager.STATUS_PAUSED -> "Paused by system"
                        DownloadManager.STATUS_SUCCESSFUL -> "Completed"
                        DownloadManager.STATUS_FAILED -> "Failed • code ${item.reason}"
                        else -> "Unknown"
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = surface),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.22f)),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Column(Modifier.fillMaxWidth().padding(13.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                Icon(Icons.Default.MusicNote, contentDescription = null, tint = accent)
                                Column(Modifier.weight(1f).padding(horizontal = 9.dp)) {
                                    Text(item.title, color = primary, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                    Text(state, color = secondary, fontSize = 11.sp)
                                }
                                Text(if (item.total > 0) "${(item.progress * 100).toInt()}%" else "—", color = accent, fontSize = 12.sp)
                            }
                            if (item.status == DownloadManager.STATUS_RUNNING || item.status == DownloadManager.STATUS_PENDING || item.status == DownloadManager.STATUS_PAUSED) {
                                LinearProgressIndicator(progress = { item.progress }, modifier = Modifier.fillMaxWidth(), color = accent)
                            }
                            Text("${formatBytes(item.downloaded)} / ${if (item.total > 0) formatBytes(item.total) else "unknown"}", color = secondary, fontSize = 10.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (item.status == DownloadManager.STATUS_FAILED) {
                                    OutlinedButton(onClick = {
                                        runCatching {
                                            val uri = Uri.parse(item.source)
                                            val request = DownloadManager.Request(uri)
                                                .setTitle(item.title)
                                                .setDescription("SILVER PLAYER • retry")
                                                .setMimeType("audio/*")
                                                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                                                .setAllowedOverMetered(true)
                                                .setDestinationInExternalPublicDir(Environment.DIRECTORY_MUSIC, "SILVER PLAYER/${sanitizeName(item.title)}")
                                            manager.enqueue(request)
                                            manager.remove(item.id)
                                            refreshDownloads()
                                        }.onFailure { statusMessage = "Retry failed: ${it.localizedMessage}" }
                                    }) { Icon(Icons.Default.Refresh, contentDescription = "Retry"); Text(" Retry") }
                                }
                                if (item.status == DownloadManager.STATUS_SUCCESSFUL) {
                                    OutlinedButton(onClick = {
                                        val file = manager.getUriForDownloadedFile(item.id)
                                        if (file != null) {
                                            val view = Intent(Intent.ACTION_VIEW).setDataAndType(file, "audio/*")
                                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            runCatching { context.startActivity(view) }
                                                .onFailure { statusMessage = "No audio app found to open this file." }
                                        }
                                    }) { Icon(Icons.Default.PlayArrow, contentDescription = "Open"); Text(" Open") }
                                }
                                OutlinedButton(onClick = { manager.remove(item.id); refreshDownloads() }) {
                                    Icon(if (item.status == DownloadManager.STATUS_RUNNING || item.status == DownloadManager.STATUS_PENDING) Icons.Default.Cancel else Icons.Default.Delete, contentDescription = "Remove")
                                    Text(if (item.status == DownloadManager.STATUS_RUNNING || item.status == DownloadManager.STATUS_PENDING) " Cancel" else " Remove")
                                }
                            }
                        }
                    }
                }
            }
        }
        Text("Only download audio you own or are authorized to save. Android DownloadManager controls transfer progress; pause/resume is not exposed consistently by Android, so this screen supports cancel and retry.", color = secondary, fontSize = 11.sp)
    }
}

private fun sanitizeName(value: String): String {
    var name = value.substringAfterLast('/').substringAfterLast('\\')
        .replace(Regex("[^A-Za-z0-9._ -]"), "_").trim().take(100)
    if (name.isBlank()) name = "SilverSong.mp3"
    if (!name.contains('.')) name += ".mp3"
    return name
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "${bytes} B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(java.util.Locale.US, "%.1f KB", kb)
    return String.format(java.util.Locale.US, "%.1f MB", kb / 1024.0)
}
