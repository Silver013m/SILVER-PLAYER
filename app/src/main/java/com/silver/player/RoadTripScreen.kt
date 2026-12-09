package com.silver.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URLEncoder
import java.net.URL
import java.util.Locale


private data class RoadRoute(val distanceKm: Double, val durationMinutes: Int)

private fun requestRoadRoute(origin: String, destination: String): RoadRoute {
    fun getJson(url: String): String {
        val connection = (URL(url).openConnection() as HttpURLConnection)
        connection.requestMethod = "GET"
        connection.connectTimeout = 15000
        connection.readTimeout = 20000
        connection.setRequestProperty("User-Agent", "SILVER-PLAYER Android app")
        connection.setRequestProperty("Accept", "application/json")
        try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                throw IllegalStateException("Server returned HTTP $code")
            }
            if (body.isBlank()) throw IllegalStateException("Empty response from route service")
            return body
        } finally {
            connection.disconnect()
        }
    }

    fun geocode(place: String): Pair<Double, Double> {
        val encoded = URLEncoder.encode(place, "UTF-8")
        val body = getJson("https://photon.komoot.io/api/?q=$encoded&limit=1")
        val features = JSONObject(body).optJSONArray("features")
            ?: throw IllegalStateException("Location search returned no results")
        if (features.length() == 0) throw IllegalStateException("Place not found: $place")
        val coordinates = features.getJSONObject(0)
            .getJSONObject("geometry")
            .getJSONArray("coordinates")
        return coordinates.getDouble(0) to coordinates.getDouble(1)
    }

    val start = geocode(origin)
    val end = geocode(destination)
    val routeUrl = "https://router.project-osrm.org/route/v1/driving/${start.first},${start.second};${end.first},${end.second}?overview=false"
    val root = JSONObject(getJson(routeUrl))
    if (root.optString("code") != "Ok") {
        throw IllegalStateException(root.optString("message").ifBlank { "No driving route found between these places" })
    }
    val routes = root.optJSONArray("routes") ?: throw IllegalStateException("No driving route found")
    if (routes.length() == 0) throw IllegalStateException("No driving route found")
    val route = routes.getJSONObject(0)
    return RoadRoute(
        distanceKm = route.getDouble("distance") / 1000.0,
        durationMinutes = (route.getDouble("duration") / 60.0).toInt().coerceAtLeast(1)
    )
}

@Composable
fun RoadTripScreen(
    audioCount: Int,
    onCreatePlaylist: (Long) -> Unit,
    accent: Color = Color(0xFF36CFFF),
    themeBackground: Color = Color(0xFF171522),
    primaryText: Color = Color.White,
    secondaryText: Color = Color(0xFF9995AA),
    isLightTheme: Boolean = false
) {
    var inputMode by remember { mutableStateOf("manual") }
    var distanceText by remember { mutableStateOf("") }
    var speedText by remember { mutableStateOf("90") }
    var origin by remember { mutableStateOf("") }
    var destination by remember { mutableStateOf("") }
    var route by remember { mutableStateOf<RoadRoute?>(null) }
    var estimatedMinutes by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    fun calculateManual() {
        val distance = distanceText.toDoubleOrNull()
        val speed = speedText.toDoubleOrNull()
        if (distance == null || distance <= 0.0 || speed == null || speed <= 0.0) {
            error = "Enter a valid distance and average speed."
            estimatedMinutes = 0
            return
        }
        route = null
        estimatedMinutes = (distance / speed * 60.0).toInt().coerceAtLeast(1)
        error = ""
    }

    Column(
        modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = themeBackground),
            shape = RoundedCornerShape(20.dp)
        ) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.DirectionsCar, contentDescription = null, tint = accent, modifier = Modifier.size(28.dp))
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("SILVER ROAD TRIP", color = primaryText, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text("Build a soundtrack that matches your drive", color = secondaryText, fontSize = 11.sp)
                    }
                }
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = inputMode == "manual",
                        onClick = { inputMode = "manual"; error = ""; estimatedMinutes = 0 },
                        shape = SegmentedButtonDefaults.itemShape(0, 2)
                    ) { Text("Distance + speed", fontSize = 11.sp) }
                    SegmentedButton(
                        selected = inputMode == "route",
                        onClick = { inputMode = "route"; error = ""; estimatedMinutes = 0 },
                        shape = SegmentedButtonDefaults.itemShape(1, 2)
                    ) { Text("Start + destination", fontSize = 11.sp) }
                }

                if (inputMode == "manual") {
                    OutlinedTextField(
                        value = distanceText,
                        onValueChange = { distanceText = it; estimatedMinutes = 0 },
                        label = { Text("Distance (km)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = roadFieldColors(accent, secondaryText, primaryText, isLightTheme)
                    )
                    OutlinedTextField(
                        value = speedText,
                        onValueChange = { speedText = it; estimatedMinutes = 0 },
                        label = { Text("Average speed (km/h)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = roadFieldColors(accent, secondaryText, primaryText, isLightTheme)
                    )
                    Button(
                        onClick = { calculateManual() },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = accent)
                    ) { Text("CALCULATE DRIVE TIME") }
                } else {
                    OutlinedTextField(
                        value = origin,
                        onValueChange = { origin = it; route = null; estimatedMinutes = 0 },
                        label = { Text("Starting point") },
                        leadingIcon = { Icon(Icons.Default.LocationOn, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = roadFieldColors(accent, secondaryText, primaryText, isLightTheme)
                    )
                    OutlinedTextField(
                        value = destination,
                        onValueChange = { destination = it; route = null; estimatedMinutes = 0 },
                        label = { Text("Destination") },
                        leadingIcon = { Icon(Icons.Default.LocationOn, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = roadFieldColors(accent, secondaryText, primaryText, isLightTheme)
                    )
                    Button(
                        onClick = {
                            if (origin.isBlank() || destination.isBlank()) {
                                error = "Enter both the starting point and destination."
                            } else {
                                loading = true
                                error = ""
                                scope.launch {
                                    try {
                                        val result = withContext(Dispatchers.IO) { requestRoadRoute(origin.trim(), destination.trim()) }
                                        route = result
                                        estimatedMinutes = result.durationMinutes
                                    } catch (e: Exception) {
                                        error = "Route error: ${e.message ?: "Check the place names and internet connection."}"
                                        estimatedMinutes = 0
                                    } finally {
                                        loading = false
                                    }
                                }
                            }
                        },
                        enabled = !loading,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = accent)
                    ) {
                        if (loading) CircularProgressIndicator(Modifier.size(18.dp), color = primaryText, strokeWidth = 2.dp)
                        else Text("FIND ROUTE & TIME")
                    }
                    Text("Route estimates need an internet connection.", color = secondaryText, fontSize = 10.sp)
                }
            }
        }

        if (error.isNotBlank()) {
            Text(error, color = Color(0xFFFF7188), fontSize = 12.sp)
        }

        if (estimatedMinutes > 0) {
            val hours = estimatedMinutes / 60
            val minutes = estimatedMinutes % 60
            Card(
                colors = CardDefaults.cardColors(containerColor = themeBackground.copy(alpha = 0.92f)),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("ESTIMATED DRIVE", color = accent, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    Text(
                        if (hours > 0) "${hours}h ${minutes}m" else "${minutes} min",
                        color = primaryText,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold
                    )
                    route?.let {
                        Text(String.format(Locale.getDefault(), "Route distance: %.1f km", it.distanceKm), color = secondaryText, fontSize = 12.sp)
                    }
                    Text("Your playlist will be assembled from your local music library.", color = secondaryText, fontSize = 11.sp)
                    Button(
                        onClick = { onCreatePlaylist(estimatedMinutes * 60_000L) },
                        enabled = audioCount > 0,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = if (isLightTheme) Color.White else Color(0xFF080812))
                    ) {
                        Icon(Icons.Default.MusicNote, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("CREATE ROAD TRIP PLAYLIST")
                    }
                    if (audioCount == 0) Text("Scan your music library first.", color = Color(0xFFFFC857), fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun roadFieldColors(accent: Color, secondaryText: Color, primaryText: Color, isLightTheme: Boolean) = OutlinedTextFieldDefaults.colors(
    focusedTextColor = primaryText,
    unfocusedTextColor = primaryText,
    focusedContainerColor = if (isLightTheme) Color(0xFFF7F8FA) else Color(0xFF10101A),
    unfocusedContainerColor = if (isLightTheme) Color(0xFFF7F8FA) else Color(0xFF10101A),
    focusedBorderColor = accent,
    unfocusedBorderColor = secondaryText,
    focusedLabelColor = accent,
    unfocusedLabelColor = secondaryText,
    cursorColor = accent
)
