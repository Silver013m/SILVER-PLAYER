
package com.silver.player

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Background = Color(0xFF080812)
private val NeonPurple = Color(0xFFB44CFF)
private val NeonBlue = Color(0xFF36CFFF)
private val Muted = Color(0xFF9995AA)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            SilverPlayerApp()
        }
    }
}

@Composable
fun SilverPlayerApp() {
    var playing by remember { mutableStateOf(false) }
    var selectedTab by remember { mutableStateOf("Home") }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Background
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
            ) {

                Spacer(Modifier.height(24.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            "SILVER",
                            color = Color.White,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 3.sp
                        )

                        Text(
                            "PLAYER",
                            color = NeonBlue,
                            fontSize = 12.sp,
                            letterSpacing = 6.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    IconButton(onClick = {}) {
                        Icon(
                            Icons.Default.Settings,
                            contentDescription = "Settings",
                            tint = NeonPurple
                        )
                    }
                }

                Spacer(Modifier.height(28.dp))

                Text(
                    "Feel the music.",
                    color = Color.White,
                    fontSize = 27.sp,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    "Your world. Your sound.",
                    color = Muted,
                    fontSize = 14.sp
                )

                Spacer(Modifier.height(25.dp))

                OutlinedTextField(
                    value = "",
                    onValueChange = {},
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = {
                        Text(
                            "Search songs, artists...",
                            color = Muted
                        )
                    },
                    leadingIcon = {
                        Icon(
                            Icons.Default.Search,
                            contentDescription = null,
                            tint = NeonBlue
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = NeonPurple,
                        unfocusedBorderColor = Color(0xFF30283E),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        cursorColor = NeonBlue
                    )
                )

                Spacer(Modifier.height(30.dp))

                Text(
                    "EXPLORE",
                    color = NeonBlue,
                    fontSize = 12.sp,
                    letterSpacing = 3.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ExploreCard(
                        title = "My Music",
                        subtitle = "Offline library",
                        icon = Icons.Default.LibraryMusic,
                        color = NeonPurple,
                        modifier = Modifier.weight(1f)
                    )

                    ExploreCard(
                        title = "Online",
                        subtitle = "Discover music",
                        icon = Icons.Default.Cloud,
                        color = NeonBlue,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(Modifier.height(14.dp))

                ExploreCard(
                    title = "Internet Radio",
                    subtitle = "Listen to stations worldwide",
                    icon = Icons.Default.Radio,
                    color = Color(0xFF00E6B8),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(30.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "YOUR PLAYLISTS",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp
                    )

                    Text(
                        "VIEW ALL",
                        color = NeonPurple,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(Modifier.height(16.dp))

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(4) { index ->
                        PlaylistCard(index)
                    }
                }

                Spacer(Modifier.height(25.dp))
            }

            MiniPlayer(
                playing = playing,
                onPlay = { playing = !playing }
            )

            NavigationBar(
                containerColor = Color(0xFF10101D),
                contentColor = Color.White
            ) {
                val tabs = listOf(
                    Triple("Home", Icons.Default.Home, "Home"),
                    Triple("Search", Icons.Default.Search, "Search"),
                    Triple("Library", Icons.Default.LibraryMusic, "Library"),
                    Triple("Radio", Icons.Default.Radio, "Radio")
                )

                tabs.forEach { (label, icon, key) ->
                    NavigationBarItem(
                        selected = selectedTab == key,
                        onClick = { selectedTab = key },
                        icon = {
                            Icon(icon, contentDescription = label)
                        },
                        label = {
                            Text(label, fontSize = 10.sp)
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = NeonBlue,
                            selectedTextColor = NeonBlue,
                            indicatorColor = Color(0xFF29203D),
                            unselectedIconColor = Muted,
                            unselectedTextColor = Muted
                        )
                    )
                }
            }
        }
    }
}

@Composable
fun ExploreCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.height(112.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFF171522)
        ),
        border = BorderStroke(
            1.dp,
            color.copy(alpha = 0.35f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(15.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(25.dp)
            )

            Column {
                Text(
                    title,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )

                Text(
                    subtitle,
                    color = Muted,
                    fontSize = 10.sp
                )
            }
        }
    }
}

@Composable
fun PlaylistCard(index: Int) {
    val colors = listOf(
        NeonPurple,
        NeonBlue,
        Color(0xFFFF4E9B),
        Color(0xFF00D6A0)
    )

    val names = listOf(
        "Favorites",
        "Chill Mix",
        "Energy",
        "Night Vibes"
    )

    val color = colors[index]

    Column(
        modifier = Modifier.width(125.dp)
    ) {
        Box(
            modifier = Modifier
                .size(125.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(
                    Brush.linearGradient(
                        listOf(
                            color.copy(alpha = 0.8f),
                            Color(0xFF171522),
                            Background
                        )
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Default.MusicNote,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(45.dp)
            )
        }

        Spacer(Modifier.height(9.dp))

        Text(
            names[index],
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp
        )

        Text(
            "Your collection",
            color = Muted,
            fontSize = 10.sp
        )
    }
}

@Composable
fun MiniPlayer(
    playing: Boolean,
    onPlay: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.horizontalGradient(
                    listOf(
                        Color(0xFF251438),
                        Color(0xFF142033)
                    )
                )
            )
            .border(
                1.dp,
                NeonPurple.copy(alpha = 0.4f),
                RoundedCornerShape(18.dp)
            )
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(45.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(NeonPurple.copy(alpha = 0.2f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Default.MusicNote,
                contentDescription = null,
                tint = NeonPurple
            )
        }

        Spacer(Modifier.width(12.dp))

        Column(
            modifier = Modifier.weight(1f)
        ) {
            Text(
                "SILVER PLAYER",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp
            )

            Text(
                "Ready to play",
                color = Muted,
                fontSize = 10.sp
            )
        }

        IconButton(onClick = onPlay) {
            Icon(
                if (playing) Icons.Default.Pause
                else Icons.Default.PlayArrow,
                contentDescription = "Play",
                tint = NeonBlue,
                modifier = Modifier.size(30.dp)
            )
        }
    }
}

