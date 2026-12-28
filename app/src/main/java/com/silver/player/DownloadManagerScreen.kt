package com.silver.player

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private data class SilverDownload(val id: Long, val title: String, val status: Int, val done: Long, val total: Long)

@Composable
fun DownloadManagerScreen() {
    val context = LocalContext.current
    val manager = remember { context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager }
    var url by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var rows by remember { mutableStateOf<List<SilverDownload>>(emptyList()) }
    var message by remember { mutableStateOf("") }

    fun refresh() {
        val result = mutableListOf<SilverDownload>()
        manager.query(DownloadManager.Query())?.use { cursor ->
            while (cursor.moveToNext()) {
                result.add(SilverDownload(
                    cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_ID)),
                    cursor.getString(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TITLE)) ?: "Audio download",
                    cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)),
                    cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)),
                    cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                ))
            }
        }
        rows = result
    }

    LaunchedEffect(Unit) { while (true) { refresh(); delay(1200) } }

    Column(Modifier.fillMaxWidth().padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("SILVER DOWNLOADS", color = Color(0xFFF5D76E), style = MaterialTheme.typography.titleMedium)
        Text("Only download audio you own or are authorized to save. Direct HTTPS links are required.", color = Color(0xFFA8A8A8), fontSize = 11.sp)
        OutlinedTextField(value = url, onValueChange = { url = it.trim() }, modifier = Modifier.fillMaxWidth(), label = { Text("Direct HTTPS URL") }, singleLine = true)
        OutlinedTextField(value = name, onValueChange = { name = it }, modifier = Modifier.fillMaxWidth(), label = { Text("File name (optional)") }, singleLine = true)
        Button(
            onClick = {
                try {
                    val uri = Uri.parse(url)
                    require(uri.scheme == "https" && !uri.host.isNullOrBlank()) { "Enter a valid HTTPS URL." }
                    val safe = (name.ifBlank { uri.lastPathSegment ?: "audio" }).replace(Regex("[^A-Za-z0-9._-]"), "_").take(96)
                    val request = DownloadManager.Request(uri)
                        .setTitle(safe)
                        .setDescription("SILVER PLAYER")
                        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                        .setAllowedOverMetered(true)
                        .setAllowedOverRoaming(false)
                        .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "SILVER_PLAYER_" + safe)
                    manager.enqueue(request)
                    message = "Download added to Android queue."
                    url = ""; name = ""; refresh()
                } catch (e: Exception) { message = e.message ?: "Could not start download." }
            },
            enabled = url.startsWith("https://"),
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD4AF37), contentColor = Color.Black)
        ) {
            Icon(Icons.Default.Download, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("ADD DOWNLOAD")
        }
        if (message.isNotBlank()) Text(message, color = Color(0xFFF5D76E), fontSize = 11.sp)
        HorizontalDivider(color = Color(0xFF493F2B))
        Text("DOWNLOAD QUEUE", color = Color.White)
        if (rows.isEmpty()) Text("No downloads yet.", color = Color(0xFFA8A8A8))
        rows.forEach { row ->
            val progress = if (row.total > 0) (row.done.toFloat() / row.total).coerceIn(0f, 1f) else 0f
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF101010)), border = BorderStroke(1.dp, Color(0xFF493F2B)), shape = RoundedCornerShape(15.dp)) {
                Column(Modifier.fillMaxWidth().padding(13.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(row.title, color = Color.White, maxLines = 1)
                            Text(when (row.status) {
                                DownloadManager.STATUS_SUCCESSFUL -> "Completed"
                                DownloadManager.STATUS_FAILED -> "Failed"
                                DownloadManager.STATUS_PAUSED -> "Paused"
                                DownloadManager.STATUS_PENDING -> "Waiting"
                                DownloadManager.STATUS_RUNNING -> "Downloading"
                                else -> "Queued"
                            }, color = Color(0xFFF5D76E), fontSize = 11.sp)
                        }
                        IconButton(onClick = { manager.remove(row.id); refresh() }) {
                            Icon(Icons.Default.Cancel, contentDescription = "Remove", tint = Color(0xFFFF8A80))
                        }
                    }
                    if (row.status == DownloadManager.STATUS_RUNNING || row.status == DownloadManager.STATUS_PAUSED) {
                        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(), color = Color(0xFFD4AF37), trackColor = Color(0xFF493F2B))
                        Text(if (row.total > 0) String.format("%d%% • %d / %d KB", (progress * 100).toInt(), row.done / 1024, row.total / 1024) else String.format("%d KB downloaded", row.done / 1024), color = Color(0xFFA8A8A8), fontSize = 10.sp)
                    }
                }
            }
        }
    }
}
