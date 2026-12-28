package com.silver.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Language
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

data class IranianMusicSite(
    val id: String,
    val name: String,
    val description: String,
    val url: String
)

val IranianMusicSites = listOf(
    IranianMusicSite("radio-javan", "Radio Javan", "Persian songs, new releases, playlists and music videos", "https://play.radiojavan.com/"),
    IranianMusicSite("iran-seda", "Iran Seda", "Iranian radio, live audio and music archive", "https://www.iranseda.ir/"),
    IranianMusicSite("sedara", "Sedara", "Iranian and world music, audio and shared listening", "https://sedara.ir/")
)

@Composable
fun IranianMusicSiteRow(site: IranianMusicSite, onClick: () -> Unit) {
    val gold = Color(0xFFD4AF37)
    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF111111)),
        border = BorderStroke(1.dp, gold.copy(alpha = 0.28f))
    ) {
        Row(Modifier.fillMaxWidth().padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(46.dp).clip(RoundedCornerShape(13.dp)).background(Color(0xFF2A2110)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Language, contentDescription = null, tint = gold)
            }
            Spacer(Modifier.width(13.dp))
            Column(Modifier.weight(1f)) {
                Text(site.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(site.description, color = Color(0xFFA8A8A8), fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Text("OPEN", color = gold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
    }
}
