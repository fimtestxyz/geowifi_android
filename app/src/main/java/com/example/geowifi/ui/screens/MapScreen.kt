package com.example.geowifi.ui.screens

import android.content.Context
import android.content.Intent
import androidx.compose.animation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.items
import com.example.geowifi.GeoWifiViewModel
import com.example.geowifi.data.*
import com.example.geowifi.service.TrackingService
import com.example.geowifi.ui.components.AppleCard
import com.example.geowifi.utils.ExportUtility
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import java.text.SimpleDateFormat
import java.util.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapScreen(viewModel: GeoWifiViewModel) {
    val logs by viewModel.logs.collectAsState()
    val trips by viewModel.trips.collectAsState()
    val activeTripId = viewModel.activeTripId
    val isWeatherEnabled = viewModel.isWeatherEnabled
    val isScanningEnabled = viewModel.isWifiScanningEnabled
    
    val context = LocalContext.current
    var showCurrentLocationInfo by remember { mutableStateOf(true) }
    var trackingEnabled by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showTripNameDialog by remember { mutableStateOf(false) }
    var tripName by remember { mutableStateOf("New Trip") }

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    
    // Tracking Settings
    var interval by remember { mutableLongStateOf(10000L) }
    var highAccuracy by remember { mutableStateOf(true) }

    var isWeatherMinimized by remember { mutableStateOf(false) }
    var isLocationMinimized by remember { mutableStateOf(false) }

    // Speed Analysis state
    var isSpeedAnalysisMode by remember { mutableStateOf(false) }
    var speedStats by remember { mutableStateOf<TripSpeedStats?>(null) }

    // Playback state
    var isPlaybackMode by remember { mutableStateOf(false) }
    var playbackTripId by remember { mutableLongStateOf(-1L) }
    var playbackIndex by remember { mutableIntStateOf(0) }
    var isPlaying by remember { mutableStateOf(false) }

    // Fetch locations for playback if needed
    val playbackLocations = if (playbackTripId != -1L) {
        viewModel.getTripWithLocations(playbackTripId).collectAsState(initial = null).value?.locations ?: emptyList()
    } else emptyList()

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                modifier = Modifier.fillMaxWidth(0.8f)
            ) {
                TripHistoryPanel(
                    trips = trips,
                    onTripSelected = { trip ->
                        playbackTripId = trip.id
                        isPlaybackMode = true
                        playbackIndex = 0
                        scope.launch { drawerState.close() }
                    },
                    onDeleteTrip = { viewModel.deleteTrip(it) },
                    onTogglePin = { viewModel.togglePinTrip(it) },
                    onExportTrip = { trip ->
                        scope.launch {
                            val tripData = viewModel.getTripWithLocations(trip.id).first()
                            if (tripData != null) {
                                ExportUtility.exportTripToJson(context, tripData)
                            }
                        }
                    },
                    onCreateTrip = { 
                        scope.launch { drawerState.close() }
                        showTripNameDialog = true 
                    }
                )
            }
        }
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AndroidView(
                factory = { ctx ->
                    MapView(ctx).apply {
                        setTileSource(TileSourceFactory.MAPNIK)
                        setMultiTouchControls(true)
                        controller.setZoom(18.0)
                        
                        logs.firstOrNull()?.let { firstLog ->
                            controller.setCenter(GeoPoint(firstLog.location.latitude, firstLog.location.longitude))
                        }
                    }
                },
                update = { mapView ->
                    if (isPlaybackMode && playbackLocations.isNotEmpty()) {
                        updatePlaybackMap(mapView, playbackLocations, playbackIndex, isSpeedAnalysisMode, speedStats)
                    } else {
                        updateMap(mapView, logs, isSpeedAnalysisMode, speedStats)
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            if (isSpeedAnalysisMode && speedStats != null) {
                SpeedStatsOverlay(
                    stats = speedStats!!,
                    onClose = { isSpeedAnalysisMode = false },
                    modifier = Modifier.align(Alignment.Center).padding(16.dp)
                )
            }

            // Side Panel Toggle
            FloatingActionButton(
                onClick = { scope.launch { drawerState.open() } },
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(16.dp)
                    .size(48.dp)
            ) {
                Icon(Icons.Default.Menu, contentDescription = "History")
            }

            // Overlay Controls (Top Right)
            Column(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FloatingActionButton(
                    onClick = { showCurrentLocationInfo = !showCurrentLocationInfo },
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(if (showCurrentLocationInfo) Icons.Default.VisibilityOff else Icons.Default.Visibility, contentDescription = null)
                }
                
                FloatingActionButton(
                    onClick = { showSettings = true },
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Default.Settings, contentDescription = null)
                }

                FloatingActionButton(
                    onClick = { 
                        if (isPlaybackMode && playbackLocations.isNotEmpty()) {
                            speedStats = viewModel.analyzeTripSpeed(playbackLocations)
                            isSpeedAnalysisMode = !isSpeedAnalysisMode
                        } else if (logs.isNotEmpty()) {
                            // Analyze current session logs
                            val currentLocations = logs.reversed().map { 
                                TripLocation(
                                    tripId = -1, 
                                    latitude = it.location.latitude, 
                                    longitude = it.location.longitude, 
                                    timestamp = it.location.timestamp
                                )
                            }
                            speedStats = viewModel.analyzeTripSpeed(currentLocations)
                            isSpeedAnalysisMode = !isSpeedAnalysisMode
                        }
                    },
                    containerColor = if (isSpeedAnalysisMode) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                    contentColor = if (isSpeedAnalysisMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Default.Speed, contentDescription = "Analyze Speed")
                }

                if (activeTripId == null) {
                    FloatingActionButton(
                        onClick = { showTripNameDialog = true },
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = "Start Trip")
                    }
                } else {
                    FloatingActionButton(
                        onClick = { viewModel.stopTrip(); trackingEnabled = false; context.stopService(Intent(context, TrackingService::class.java)) },
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = "Stop Trip")
                    }
                    
                    FloatingActionButton(
                        onClick = { viewModel.cancelTrip(); trackingEnabled = false; context.stopService(Intent(context, TrackingService::class.java)) },
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Default.Cancel, contentDescription = "Cancel Trip")
                    }
                }
            }

            // Bottom Left - Weather Status Symbol
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isWeatherEnabled) {
                        WeatherStatusOverlay(
                            isMinimized = isWeatherMinimized,
                            onToggleMinimize = { isWeatherMinimized = !isWeatherMinimized }
                        )
                    }
                    
                    FloatingActionButton(
                        onClick = { viewModel.toggleWeather(!isWeatherEnabled) },
                        containerColor = if (isWeatherEnabled) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                        contentColor = if (isWeatherEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(48.dp)
                    ) {
                        val icon = if (viewModel.isWeatherServiceDown) Icons.Default.CloudOff else Icons.Default.Cloud
                        Icon(icon, contentDescription = "Toggle Weather")
                    }
                }
            }

            // Current Location Info Card / Icon
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // WiFi Toggle above location
                FloatingActionButton(
                    onClick = { viewModel.toggleWifiScanning(!isScanningEnabled) },
                    containerColor = if (isScanningEnabled) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                    contentColor = if (isScanningEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(if (isScanningEnabled) Icons.Default.Wifi else Icons.Default.WifiOff, contentDescription = "Toggle WiFi")
                }

                if (isLocationMinimized) {
                    FloatingActionButton(
                        onClick = { isLocationMinimized = false },
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.primary,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Default.MyLocation, contentDescription = "Show Location")
                    }
                } else {
                    AnimatedVisibility(
                        visible = showCurrentLocationInfo && logs.isNotEmpty() && !isPlaybackMode,
                        enter = slideInVertically { it } + fadeIn(),
                        exit = slideOutVertically { it } + fadeOut()
                    ) {
                        val latest = logs.firstOrNull()
                        if (latest != null) {
                            LocationInfoCard(
                                log = latest,
                                onMinimize = { isLocationMinimized = true }
                            )
                        }
                    }
                }
            }

            // Playback Controls
            if (isPlaybackMode) {
                PlaybackControls(
                    modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
                    playbackLocations = playbackLocations,
                    playbackIndex = playbackIndex,
                    isPlaying = isPlaying,
                    onIndexChange = { playbackIndex = it },
                    onTogglePlay = { isPlaying = !isPlaying },
                    onResume = {
                        viewModel.resumeTrip(playbackTripId)
                        trackingEnabled = true
                        val intent = Intent(context, TrackingService::class.java).apply {
                            putExtra(TrackingService.EXTRA_INTERVAL, interval)
                            putExtra(TrackingService.EXTRA_HIGH_ACCURACY, highAccuracy)
                            putExtra(TrackingService.EXTRA_TRIP_ID, playbackTripId)
                        }
                        context.startService(intent)
                        isPlaybackMode = false
                    },
                    onClose = { isPlaybackMode = false; playbackTripId = -1L }
                )
                
                LaunchedEffect(isPlaying, playbackIndex) {
                    if (isPlaying && playbackIndex < playbackLocations.size - 1) {
                        kotlinx.coroutines.delay(500)
                        playbackIndex++
                    } else if (playbackIndex >= playbackLocations.size - 1) {
                        isPlaying = false
                    }
                }
            }
        }

        // Trip Name Dialog
        if (showTripNameDialog) {
            AlertDialog(
                onDismissRequest = { showTripNameDialog = false },
                title = { Text("Start New Trip") },
                text = {
                    TextField(
                        value = tripName,
                        onValueChange = { tripName = it },
                        label = { Text("Trip Name") },
                        singleLine = true
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        showTripNameDialog = false
                        scope.launch {
                            val tripId = viewModel.startTrip(tripName).await()
                            trackingEnabled = true
                            val intent = Intent(context, TrackingService::class.java).apply {
                                putExtra(TrackingService.EXTRA_INTERVAL, interval)
                                putExtra(TrackingService.EXTRA_HIGH_ACCURACY, highAccuracy)
                                putExtra(TrackingService.EXTRA_TRIP_ID, tripId)
                            }
                            context.startService(intent)
                        }
                    }) {
                        Text("Start")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showTripNameDialog = false }) {
                        Text("Cancel")
                    }
                }
            )
        }

        // Settings Modal
        if (showSettings) {
            AlertDialog(
                onDismissRequest = { showSettings = false },
                title = { Text("Tracking Settings") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Column {
                            Text("Interval: ${interval / 1000}s", style = MaterialTheme.typography.bodyMedium)
                            Slider(
                                value = interval.toFloat(),
                                onValueChange = { interval = it.toLong() },
                                valueRange = 1000f..60000f,
                                steps = 11
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = highAccuracy, onCheckedChange = { highAccuracy = it })
                            Text("High Accuracy (GPS)")
                        }
                        Text(
                            "High accuracy uses more battery. Balanced mode uses WiFi and Cell towers.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = { 
                        showSettings = false
                        if (trackingEnabled) {
                            val intent = Intent(context, TrackingService::class.java).apply {
                                putExtra(TrackingService.EXTRA_INTERVAL, interval)
                                putExtra(TrackingService.EXTRA_HIGH_ACCURACY, highAccuracy)
                            }
                            context.startService(intent)
                        }
                    }) {
                        Text("Apply")
                    }
                }
            )
        }
    }
}

@Composable
fun LocationInfoCard(log: LocationWithWifi, onMinimize: () -> Unit) {
    val sdf = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
    
    AppleCard(
        modifier = Modifier.fillMaxWidth(0.9f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Current Location",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = sdf.format(Date(log.location.timestamp)),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Badge(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                ) {
                    Text("${log.wifiScans.size} WiFi Found", modifier = Modifier.padding(4.dp))
                }
                Spacer(Modifier.width(8.dp))
                IconButton(onClick = onMinimize, modifier = Modifier.size(24.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Minimize", modifier = Modifier.size(16.dp))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = "${String.format("%.6f", log.location.latitude)}, ${String.format("%.6f", log.location.longitude)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = "Accuracy: ${String.format("%.1f", log.location.accuracy)}m",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

fun updateMap(mapView: MapView, logs: List<LocationWithWifi>, isSpeedAnalysis: Boolean = false, speedStats: TripSpeedStats? = null) {
    mapView.overlays.clear()
    
    if (logs.isEmpty()) return

    val rawPoints = logs.reversed().map { GeoPoint(it.location.latitude, it.location.longitude) }
    val smoothedPoints = smoothPoints(rawPoints, windowSize = 3)
    
    val path = Polyline(mapView)
    path.setPoints(smoothedPoints)
    path.outlinePaint.color = android.graphics.Color.parseColor("#007AFF")
    path.outlinePaint.strokeWidth = 12f
    path.outlinePaint.isAntiAlias = true
    path.outlinePaint.strokeCap = android.graphics.Paint.Cap.ROUND
    mapView.overlays.add(path)

    if (isSpeedAnalysis && speedStats != null) {
        addSpeedMarkers(mapView, speedStats.speedPoints)
    }
    
    val latest = logs.first()
    val marker = Marker(mapView)
    marker.position = GeoPoint(latest.location.latitude, latest.location.longitude)
    marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
    marker.title = "Current Position"
    marker.icon = mapView.context.getDrawable(android.R.drawable.ic_menu_mylocation)
    mapView.overlays.add(marker)
    
    mapView.invalidate()
}

fun smoothPoints(points: List<GeoPoint>, windowSize: Int): List<GeoPoint> {
    if (points.size < windowSize) return points
    
    return points.indices.map { i ->
        val start = (i - windowSize / 2).coerceAtLeast(0)
        val end = (i + windowSize / 2).coerceAtMost(points.size - 1)
        val window = points.subList(start, end + 1)
        
        val avgLat = window.map { it.latitude }.average()
        val avgLon = window.map { it.longitude }.average()
        
        GeoPoint(avgLat, avgLon)
    }
}

@Composable
fun WeatherStatusOverlay(isMinimized: Boolean, onToggleMinimize: () -> Unit) {
    if (isMinimized) {
        FloatingActionButton(
            onClick = onToggleMinimize,
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
            contentColor = Color(0xFFFFD60A),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.size(48.dp)
        ) {
            Icon(Icons.Default.WbSunny, contentDescription = "Show Weather")
        }
    } else {
        AppleCard(
            modifier = Modifier.width(180.dp).clickable { onToggleMinimize() },
            backgroundColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.WbSunny,
                    contentDescription = null,
                    tint = Color(0xFFFFD60A),
                    modifier = Modifier.size(24.dp)
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Sunny", style = MaterialTheme.typography.labelSmall)
                    Text("25°C", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                Icon(
                    Icons.Default.Close,
                    contentDescription = "Minimize",
                    modifier = Modifier.size(16.dp).clickable { onToggleMinimize() },
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun TripHistoryPanel(
    trips: List<Trip>,
    onTripSelected: (Trip) -> Unit,
    onDeleteTrip: (Trip) -> Unit,
    onTogglePin: (Trip) -> Unit,
    onExportTrip: (Trip) -> Unit,
    onCreateTrip: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    val filteredTrips = trips.filter { it.name.contains(searchQuery, ignoreCase = true) }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Trip History", style = MaterialTheme.typography.headlineSmall)
            IconButton(onClick = onCreateTrip) {
                Icon(Icons.Default.Add, "New Trip", tint = MaterialTheme.colorScheme.primary)
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search trips...") },
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
            leadingIcon = { Icon(Icons.Default.Search, null) },
            shape = RoundedCornerShape(12.dp)
        )

        androidx.compose.foundation.lazy.LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filteredTrips) { trip ->
                TripItem(trip, onTripSelected, onDeleteTrip, onTogglePin, onExportTrip)
            }
        }
    }
}

@Composable
fun TripItem(
    trip: Trip,
    onTripSelected: (Trip) -> Unit,
    onDeleteTrip: (Trip) -> Unit,
    onTogglePin: (Trip) -> Unit,
    onExportTrip: (Trip) -> Unit
) {
    val sdf = SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault())
    
    AppleCard(
        modifier = Modifier.clickable { onTripSelected(trip) }
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(trip.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(sdf.format(Date(trip.createdTime)), style = MaterialTheme.typography.bodySmall)
            }
            IconButton(onClick = { onTogglePin(trip) }) {
                Icon(
                    imageVector = if (trip.isPinned) Icons.Default.PushPin else Icons.Default.Flag,
                    contentDescription = "Pin",
                    tint = if (trip.isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = { onExportTrip(trip) }) {
                Icon(Icons.Default.Share, "Export JSON", tint = MaterialTheme.colorScheme.primary)
            }
            IconButton(onClick = { onDeleteTrip(trip) }) {
                Icon(Icons.Default.Delete, "Delete", tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
fun PlaybackControls(
    modifier: Modifier = Modifier,
    playbackLocations: List<TripLocation>,
    playbackIndex: Int,
    isPlaying: Boolean,
    onIndexChange: (Int) -> Unit,
    onTogglePlay: () -> Unit,
    onResume: () -> Unit,
    onClose: () -> Unit
) {
    AppleCard(modifier = modifier.fillMaxWidth()) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onTogglePlay) {
                    Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, null)
                }
                Slider(
                    value = playbackIndex.toFloat(),
                    onValueChange = { onIndexChange(it.toInt()) },
                    valueRange = 0f..((playbackLocations.size - 1).coerceAtLeast(0)).toFloat(),
                    modifier = Modifier.weight(1f)
                )
                Button(onClick = onResume, modifier = Modifier.padding(horizontal = 4.dp)) {
                    Text("Resume")
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.Close, null)
                }
            }
            if (playbackLocations.isNotEmpty()) {
                val current = playbackLocations[playbackIndex.coerceIn(playbackLocations.indices)]
                Text(
                    "Weather: ${current.weatherStatus ?: "N/A"}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

fun updatePlaybackMap(
    mapView: MapView, 
    locations: List<TripLocation>, 
    index: Int, 
    isSpeedAnalysis: Boolean = false, 
    speedStats: TripSpeedStats? = null
) {
    mapView.overlays.clear()
    if (locations.isEmpty()) return

    val points = locations.map { GeoPoint(it.latitude, it.longitude) }
    
    val path = Polyline(mapView)
    path.setPoints(points)
    path.outlinePaint.color = android.graphics.Color.LTGRAY
    path.outlinePaint.strokeWidth = 8f
    mapView.overlays.add(path)
    
    val traveledPath = Polyline(mapView)
    traveledPath.setPoints(points.subList(0, index + 1))
    traveledPath.outlinePaint.color = android.graphics.Color.parseColor("#007AFF")
    traveledPath.outlinePaint.strokeWidth = 12f
    mapView.overlays.add(traveledPath)

    if (isSpeedAnalysis && speedStats != null) {
        addSpeedMarkers(mapView, speedStats.speedPoints)
    }

    val current = locations[index]
    val next = if (index < locations.size - 1) locations[index + 1] else null
    
    val marker = Marker(mapView)
    marker.position = GeoPoint(current.latitude, current.longitude)
    marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
    
    if (next != null) {
        val bearing = calculateBearing(current.latitude, current.longitude, next.latitude, next.longitude)
        marker.rotation = bearing.toFloat()
    }
    
    marker.icon = mapView.context.getDrawable(android.R.drawable.ic_menu_compass)
    mapView.overlays.add(marker)
    
    mapView.controller.animateTo(marker.position)
    mapView.invalidate()
}

fun addSpeedMarkers(mapView: MapView, speedPoints: List<SpeedPoint>) {
    speedPoints.forEach { point ->
        val marker = Marker(mapView)
        marker.position = GeoPoint(point.latitude, point.longitude)
        marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
        marker.title = "${point.category.label}: ${String.format("%.1f", point.speedKmh)} km/h"
        
        // Use android built-in icons that roughly match the categories
        val iconRes = when (point.category) {
            SpeedCategory.WALKING -> android.R.drawable.ic_menu_directions
            SpeedCategory.VEHICLE -> android.R.drawable.ic_menu_mylocation
            SpeedCategory.FLIGHT -> android.R.drawable.ic_menu_send
            SpeedCategory.TELEPORTING -> android.R.drawable.ic_delete
        }
        
        marker.icon = mapView.context.getDrawable(iconRes)
        mapView.overlays.add(marker)
    }
}

fun calculateBearing(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val phi1 = Math.toRadians(lat1)
    val phi2 = Math.toRadians(lat2)
    val deltaLambda = Math.toRadians(lon2 - lon1)
    val y = Math.sin(deltaLambda) * Math.cos(phi2)
    val x = Math.cos(phi1) * Math.sin(phi2) - Math.sin(phi1) * Math.cos(phi2) * Math.cos(deltaLambda)
    return (Math.toDegrees(Math.atan2(y, x)) + 360) % 360
}

@Composable
fun SpeedStatsOverlay(stats: TripSpeedStats, onClose: () -> Unit, modifier: Modifier = Modifier) {
    AppleCard(
        modifier = modifier.fillMaxWidth(0.85f),
        backgroundColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Speed Analysis", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.Close, contentDescription = "Close")
                }
            }
            
            Spacer(modifier = Modifier.height(12.dp))
            
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                StatItem("Avg Speed", "${String.format("%.1f", stats.avgSpeedKmh)} km/h")
                StatItem("Max Speed", "${String.format("%.1f", stats.maxSpeedKmh)} km/h")
                StatItem("Distance", "${String.format("%.2f", stats.totalDistanceKm)} km")
            }
            
            Spacer(modifier = Modifier.height(16.dp))
            
            Text("Activity Distribution", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            
            Column(modifier = Modifier.padding(top = 8.dp)) {
                stats.categoryCounts.forEach { (category, count) ->
                    if (count > 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(vertical = 4.dp)
                        ) {
                            Icon(category.icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text(category.label, modifier = Modifier.weight(1f))
                            Text("$count points", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StatItem(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
    }
}
