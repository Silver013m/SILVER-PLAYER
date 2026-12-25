package com.silver.player

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.webkit.URLUtil
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Link
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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

@Composable
fun MusicDownloaderScreen(
    accent: Color,
    isLightTheme: Boolean
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var downloadUrl by rememberSaveable { mutableStateOf("") }
    var customName by rememberSaveable { mutableStateOf("") }
    var status by rememberSaveable { mutableStateOf("") }
    val surface = if (isLightTheme) Color.White else Color(0xFF151A1F)
    val primary = if (isLightTheme) Color(0xFF202431) else Color.White
    val secondary = if (isLightTheme) Color(0xFF687080) else Color(0xFF9AA3AC)

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = surface),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(Icons.Default.Download, contentDescription = null, tint = accent)
                Text("SILVER MUSIC DOWNLOADER", color = primary, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text(
                    "Paste a direct audio-file link. The download will be saved to Music/SILVER PLAYER.",
                    color = secondary,
                    fontSize = 12.sp
                )
                OutlinedTextField(
                    value = downloadUrl,
                    onValueChange = { downloadUrl = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Direct audio URL") },
                    leadingIcon = { Icon(Icons.Default.Link, contentDescription = null) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
                )
                OutlinedTextField(
                    value = customName,
                    onValueChange = { customName = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("File name (optional)") },
                    placeholder = { Text("My song.mp3") }
                )
                Button(
                    onClick = { enqueueAudioDownload(context, downloadUrl, customName, { status = it }) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                    enabled = downloadUrl.isNotBlank()
                ) {
                    Icon(Icons.Default.Download, contentDescription = null)
                    Spacer(Modifier.height(0.dp))
                    Text("  DOWNLOAD MUSIC", fontWeight = FontWeight.Bold)
                }
                if (status.isNotBlank()) {
                    Text(status, color = accent, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = surface)
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Folder, contentDescription = null, tint = accent)
                Text("SAVE LOCATION", color = primary, fontWeight = FontWeight.Bold)
                Text("Internal storage / Music / SILVER PLAYER", color = secondary, fontSize = 12.sp)
                Text(
                    "Downloads continue in the background. Android shows progress and completion in notifications.",
                    color = secondary,
                    fontSize = 11.sp
                )
            }
        }
        Text(
            "Only download music you own or are authorized to save. Some streaming links are previews or protected streams and cannot be downloaded as files.",
            color = secondary,
            fontSize = 11.sp
        )
    }
}

private fun enqueueAudioDownload(
    context: Context,
    rawUrl: String,
    requestedName: String,
    onStatus: (String) -> Unit
) {
    val url = rawUrl.trim()
    val uri = runCatching { Uri.parse(url) }.getOrNull()
    if (uri == null || uri.scheme != "https" || uri.host.isNullOrBlank()) {
        onStatus("Please enter a valid HTTPS direct-download link.")
        return
    }

    try {
        val guessed = URLUtil.guessFileName(url, null, "audio/mpeg")
        val sourceName = requestedName.trim().ifBlank { guessed }
        var safeName = sourceName
            .substringAfterLast('/')
            .substringAfterLast('\\\\')
            .replace(Regex("[^A-Za-z0-9._ -]"), "_")
            .trim()
            .take(100)
        if (safeName.isBlank()) safeName = "SilverSong.mp3"
        if (!safeName.contains('.')) safeName += ".mp3"

        val request = DownloadManager.Request(uri)
            .setTitle(safeName)
            .setDescription("SILVER PLAYER music download")
            .setMimeType("audio/*")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(false)
            .setDestinationInExternalPublicDir(
                Environment.DIRECTORY_MUSIC,
                "SILVER PLAYER/$safeName"
            )

        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        manager.enqueue(request)
        onStatus("Download added. Check the notification shade for progress.")
        Toast.makeText(context, "Download started", Toast.LENGTH_SHORT).show()
    } catch (error: Exception) {
        onStatus("Could not start download: ${error.localizedMessage ?: "unknown error"}")
    }
}
