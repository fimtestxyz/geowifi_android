package com.example.geowifi.service

import android.annotation.SuppressLint
import android.app.*
import android.content.Context
import android.content.Intent
import android.location.Location
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.room.Room
import com.example.geowifi.data.*
import com.google.android.gms.location.*
import kotlinx.coroutines.*

class TrackingService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private lateinit var wifiManager: WifiManager
    private lateinit var database: GeoWifiDatabase
    
    private var lastLoggedLocation: Location? = null
    private var minDistanceMeters = 10f
    private var trackingInterval = 10000L // Default 10 seconds

    companion object {
        const val CHANNEL_ID = "tracking_channel"
        const val NOTIFICATION_ID = 101
        const val EXTRA_INTERVAL = "extra_interval"
        const val EXTRA_MIN_DISTANCE = "extra_min_distance"
        const val EXTRA_HIGH_ACCURACY = "extra_high_accuracy"
        const val EXTRA_TRIP_ID = "extra_trip_id"
    }

    private var activeTripId: Long = -1L

    override fun onCreate() {
        super.onCreate()
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        wifiManager = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        database = Room.databaseBuilder(
            applicationContext,
            GeoWifiDatabase::class.java, "geo-wifi-db"
        ).build()

        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val interval = intent?.getLongExtra(EXTRA_INTERVAL, 10000L) ?: 10000L
        val minDistance = intent?.getFloatExtra(EXTRA_MIN_DISTANCE, 10f) ?: 10f
        val highAccuracy = intent?.getBooleanExtra(EXTRA_HIGH_ACCURACY, true) ?: true
        activeTripId = intent?.getLongExtra(EXTRA_TRIP_ID, -1L) ?: -1L

        trackingInterval = interval
        minDistanceMeters = minDistance

        startForeground(NOTIFICATION_ID, createNotification())
        startTracking(highAccuracy)
        
        return START_STICKY
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "GeoWiFi Tracking",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun createNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Logging Location & WiFi")
            .setContentText("Tracking every ${trackingInterval / 1000}s.")
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setOngoing(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    @SuppressLint("MissingPermission")
    private fun startTracking(highAccuracy: Boolean) {
        // Remove existing updates before starting new ones
        fusedLocationClient.removeLocationUpdates(locationCallback)

        val priority = if (highAccuracy) {
            Priority.PRIORITY_HIGH_ACCURACY
        } else {
            Priority.PRIORITY_BALANCED_POWER_ACCURACY
        }

        val locationRequest = LocationRequest.Builder(
            priority, 
            trackingInterval
        ).setMinUpdateDistanceMeters(minDistanceMeters)
         .build()

        fusedLocationClient.requestLocationUpdates(
            locationRequest,
            locationCallback,
            Looper.getMainLooper()
        )
    }

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            result.lastLocation?.let { location ->
                if (shouldLog(location)) {
                    logData(location)
                    lastLoggedLocation = location
                }
            }
        }
    }

    private fun shouldLog(newLocation: Location): Boolean {
        val last = lastLoggedLocation ?: return true
        // Log if distance >= minDistanceMeters
        return newLocation.distanceTo(last) >= minDistanceMeters
    }

    private fun logData(location: Location) {
        serviceScope.launch {
            val locationId = database.dao().insertLocation(
                LocationLog(
                    latitude = location.latitude,
                    longitude = location.longitude,
                    accuracy = location.accuracy
                )
            )

            if (activeTripId == -1L) {
                val trips = database.dao().getAllTripsSync()
                activeTripId = trips.firstOrNull { it.endedTime == null }?.id ?: -1L
            }

            if (activeTripId != -1L) {
                val trip = database.dao().getTripById(activeTripId)
                if (trip != null && !trip.isPaused) {
                    // Fetch dummy weather (In real app, fetch from API)
                    val weatherStatus = "Sunny, 25°C"
                    
                    database.dao().insertTripLocation(
                        TripLocation(
                            tripId = activeTripId,
                            latitude = location.latitude,
                            longitude = location.longitude,
                            weatherStatus = weatherStatus
                        )
                    )

                    database.dao().insertWeatherGeolocation(
                        WeatherGeolocation(
                            tripId = activeTripId,
                            latitude = location.latitude,
                            longitude = location.longitude,
                            temperature = 25.0,
                            condition = "Sunny",
                            icon = "sunny"
                        )
                    )
                }
            }

            @SuppressLint("MissingPermission")
            val scans = try {
                wifiManager.scanResults.map { result ->
                    WifiScan(
                        locationLogId = locationId,
                        ssid = result.SSID,
                        bssid = result.BSSID,
                        signalLevel = result.level
                    )
                }
            } catch (e: Exception) {
                emptyList<WifiScan>()
            }
            
            if (scans.isNotEmpty()) {
                database.dao().insertWifiScans(scans)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        serviceScope.cancel()
        fusedLocationClient.removeLocationUpdates(locationCallback)
        super.onDestroy()
    }
}
