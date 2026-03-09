package com.example.geowifi

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.Location
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.room.Room
import com.example.geowifi.data.*
import com.example.geowifi.service.TrackingService
import com.example.geowifi.utils.getSignalStrength
import com.example.geowifi.utils.ExportUtility
import com.example.geowifi.ui.theme.AppleTheme
import com.example.geowifi.ui.screens.*
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.osmdroid.config.Configuration
import kotlin.math.abs

class GeoWifiViewModel(context: Context) : ViewModel() {
    private val database = Room.databaseBuilder(
        context.applicationContext,
        GeoWifiDatabase::class.java, "geo-wifi-db"
    ).fallbackToDestructiveMigration().build()

    private val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager

    private val _wifiScanResults = mutableStateOf<List<ScanResult>>(emptyList())
    val wifiScanResults: State<List<ScanResult>> = _wifiScanResults

    val logs = database.dao().getAllLogs().stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val trips = database.dao().getAllTrips().stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    var isWifiScanningEnabled by mutableStateOf(true)
        private set

    fun toggleWifiScanning(enabled: Boolean) {
        isWifiScanningEnabled = enabled
    }

    var isWeatherEnabled by mutableStateOf(false)
        private set

    fun toggleWeather(enabled: Boolean) {
        isWeatherEnabled = enabled
    }

    var isWeatherServiceDown by mutableStateOf(false)
        private set

    fun updateWeatherServiceStatus(down: Boolean) {
        isWeatherServiceDown = down
    }

    var activeTripId by mutableStateOf<Long?>(null)
        private set

    // Settings
    private val prefs = context.getSharedPreferences("app_settings", Context.MODE_PRIVATE)
    
    var isMapCachingEnabled by mutableStateOf(prefs.getBoolean("map_caching", true))
        private set
    
    var mapCacheSizeMb by mutableIntStateOf(prefs.getInt("map_cache_size", 100))
        private set

    fun toggleMapCaching(enabled: Boolean) {
        isMapCachingEnabled = enabled
        prefs.edit().putBoolean("map_caching", enabled).apply()
        updateMapConfiguration()
    }

    fun setMapCacheSize(sizeMb: Int) {
        mapCacheSizeMb = sizeMb
        prefs.edit().putInt("map_cache_size", sizeMb).apply()
        updateMapConfiguration()
    }

    private fun updateMapConfiguration() {
        val config = Configuration.getInstance()
        if (isMapCachingEnabled) {
            config.cacheMapTileCount = (mapCacheSizeMb / 0.1).toInt().toShort() // Rough estimate
            config.tileFileSystemCacheMaxBytes = mapCacheSizeMb * 1024L * 1024L
        } else {
            config.tileFileSystemCacheMaxBytes = 0L
        }
    }

    fun clearMapCache() {
        val config = Configuration.getInstance()
        val cacheDir = config.osmdroidTileCache
        if (cacheDir.exists()) {
            cacheDir.deleteRecursively()
            cacheDir.mkdirs()
        }
    }

    fun startTrip(name: String): kotlinx.coroutines.Deferred<Long> {
        return viewModelScope.async {
            val tripId = database.dao().insertTrip(Trip(name = name))
            activeTripId = tripId
            tripId
        }
    }

    fun resumeTrip(tripId: Long) {
        viewModelScope.launch {
            val trip = database.dao().getTripById(tripId)
            if (trip != null) {
                database.dao().updateTrip(trip.copy(endedTime = null, isPaused = false))
                activeTripId = tripId
            }
        }
    }

    fun pauseTrip() {
        val id = activeTripId ?: return
        viewModelScope.launch {
            val trip = database.dao().getTripById(id)
            if (trip != null) {
                database.dao().updateTrip(trip.copy(isPaused = true))
            }
        }
    }

    fun resumeTrip() {
        val id = activeTripId ?: return
        viewModelScope.launch {
            val trip = database.dao().getTripById(id)
            if (trip != null) {
                database.dao().updateTrip(trip.copy(isPaused = false))
            }
        }
    }

    fun stopTrip() {
        val id = activeTripId ?: return
        viewModelScope.launch {
            val trip = database.dao().getTripById(id)
            if (trip != null) {
                database.dao().updateTrip(trip.copy(endedTime = System.currentTimeMillis()))
                activeTripId = null
            }
        }
    }

    fun cancelTrip() {
        val id = activeTripId ?: return
        viewModelScope.launch {
            val trip = database.dao().getTripById(id)
            if (trip != null) {
                database.dao().deleteTrip(trip)
                activeTripId = null
            }
        }
    }

    fun deleteTrip(trip: Trip) {
        viewModelScope.launch {
            database.dao().deleteTrip(trip)
        }
    }

    fun togglePinTrip(trip: Trip) {
        viewModelScope.launch {
            database.dao().updateTrip(trip.copy(isPinned = !trip.isPinned))
        }
    }

    fun getTripWithLocations(tripId: Long) = database.dao().getTripWithLocations(tripId)

    @SuppressLint("MissingPermission")
    fun startScan() {
        wifiManager.startScan()
    }

    fun updateWifiResults(results: List<ScanResult>) {
        _wifiScanResults.value = results.sortedByDescending { it.level }
    }

    fun clearLogs() {
        viewModelScope.launch {
            database.dao().clearAll()
        }
    }

    fun deleteLog(log: LocationWithWifi) {
        viewModelScope.launch {
            database.dao().deleteLocation(log.location)
        }
    }

    // Speed Analysis Logic
    fun analyzeTripSpeed(locations: List<TripLocation>): TripSpeedStats? {
        if (locations.size < 2) return null

        val speedPoints = mutableListOf<SpeedPoint>()
        var totalDistance = 0.0
        var maxSpeed = 0.0
        val categoryCounts = mutableMapOf<SpeedCategory, Int>()
        SpeedCategory.values().forEach { categoryCounts[it] = 0 }

        for (i in 0 until locations.size - 1) {
            val loc1 = locations[i]
            val loc2 = locations[i + 1]

            val timeDiffSeconds = abs(loc2.timestamp - loc1.timestamp) / 1000.0
            if (timeDiffSeconds == 0.0) continue

            val results = FloatArray(1)
            Location.distanceBetween(
                loc1.latitude, loc1.longitude,
                loc2.latitude, loc2.longitude,
                results
            )
            val distance = results[0].toDouble()
            totalDistance += distance

            val speedMs = distance / timeDiffSeconds
            val speedKmh = speedMs * 3.6

            val category = when {
                speedKmh > 1000.0 -> SpeedCategory.TELEPORTING
                speedKmh > 250.0 -> SpeedCategory.FLIGHT
                speedKmh > 7.0 -> SpeedCategory.VEHICLE
                else -> SpeedCategory.WALKING
            }

            maxSpeed = maxOf(maxSpeed, speedKmh)
            categoryCounts[category] = categoryCounts[category]!! + 1

            speedPoints.add(
                SpeedPoint(
                    category = category,
                    speedKmh = speedKmh,
                    timestamp = loc2.timestamp,
                    latitude = loc2.latitude,
                    longitude = loc2.longitude
                )
            )
        }

        val avgSpeed = if (speedPoints.isNotEmpty()) {
            speedPoints.map { it.speedKmh }.average()
        } else 0.0

        return TripSpeedStats(
            avgSpeedKmh = avgSpeed,
            maxSpeedKmh = maxSpeed,
            totalDistanceKm = totalDistance / 1000.0,
            categoryCounts = categoryCounts,
            speedPoints = speedPoints
        )
    }
}
class MainActivity : ComponentActivity() {
    private lateinit var viewModel: GeoWifiViewModel

    private val wifiScanReceiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(context: Context, intent: Intent) {
            val success = intent.getBooleanExtra(WifiManager.EXTRA_RESULTS_UPDATED, false)
            if (success) {
                val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
                viewModel.updateWifiResults(wifiManager.scanResults)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        viewModel = GeoWifiViewModel(this)
        
        // Initialize OSMDroid config
        Configuration.getInstance().load(this, getSharedPreferences("osmdroid", MODE_PRIVATE))
        Configuration.getInstance().userAgentValue = packageName
        
        // Apply saved map caching settings
        val config = Configuration.getInstance()
        if (viewModel.isMapCachingEnabled) {
            config.tileFileSystemCacheMaxBytes = viewModel.mapCacheSizeMb * 1024L * 1024L
        } else {
            config.tileFileSystemCacheMaxBytes = 0L
        }

        setContent {
            AppleTheme {
                GeoWifiApp(viewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        registerReceiver(wifiScanReceiver, IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION))
    }

    override fun onPause() {
        super.onPause()
        unregisterReceiver(wifiScanReceiver)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GeoWifiApp(viewModel: GeoWifiViewModel) {
    val context = LocalContext.current
    var currentTab by remember { mutableIntStateOf(0) }
    
    val permissionsGranted = remember { mutableStateOf(checkPermissions(context)) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        permissionsGranted.value = permissions.values.all { it }
    }

    Scaffold(
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp
            ) {
                NavigationBarItem(
                    selected = currentTab == 0,
                    onClick = { currentTab = 0 },
                    icon = { Icon(Icons.Default.Map, "Map") },
                    label = { Text("Explore") }
                )
                NavigationBarItem(
                    selected = currentTab == 1,
                    onClick = { currentTab = 1 },
                    icon = { Icon(Icons.AutoMirrored.Filled.List, "History") },
                    label = { Text("History") }
                )
                NavigationBarItem(
                    selected = currentTab == 2,
                    onClick = { currentTab = 2 },
                    icon = { Icon(Icons.Default.Wifi, "Scanner") },
                    label = { Text("WiFi") }
                )
                NavigationBarItem(
                    selected = currentTab == 3,
                    onClick = { currentTab = 3 },
                    icon = { Icon(Icons.Default.Settings, "Settings") },
                    label = { Text("Settings") }
                )
            }
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding)) {
            if (!permissionsGranted.value) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                    Button(onClick = {
                        launcher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION,
                                Manifest.permission.POST_NOTIFICATIONS
                            )
                        )
                    }) {
                        Text("Enable Location Tracking")
                    }
                }
            } else {
                when (currentTab) {
                    0 -> MapScreen(viewModel)
                    1 -> HistoryScreen(viewModel)
                    2 -> ScannerScreen(viewModel)
                    3 -> SettingsScreen(viewModel)
                }
            }
        }
    }
}

fun checkPermissions(context: Context): Boolean {
    val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
    val notifications = if (android.os.Build.VERSION.SDK_INT >= 33) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
    } else PackageManager.PERMISSION_GRANTED
    
    return fine == PackageManager.PERMISSION_GRANTED && notifications == PackageManager.PERMISSION_GRANTED
}
