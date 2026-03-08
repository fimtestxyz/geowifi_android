package com.example.geowifi

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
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
            // Need to add deleteLocation to DAO if not exists, or use a query
            database.dao().deleteLocation(log.location)
        }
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
