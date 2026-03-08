/Users/wwkoon/.openclaw/workspace/geolocation_wifi_android/, create apps
--
free Android app that records **location + WiFi scans** in 2026 requires careful architectural choices to avoid API costs (like Google Maps) and comply with strict Android privacy/battery restrictions.

---

### 🛠 Recommended Tech Stack (100% Free & Open Source)

| Component | Recommendation | Why? |
|-----------|----------------|------|
| **Language** | **Kotlin** | Standard for Android, concise, safe. |
| **Maps** | **OSMDroid** (OpenStreetMap) | Completely free, no API keys, no usage quotas. Avoids Google Maps billing. |
| **Location** | **Fused Location Provider** | Best battery/accuracy balance (via Google Play Services). |
| **Database** | **Room** | Local SQLite abstraction for time-series storage. |
| **Async** | **Kotlin Coroutines + Flow** | Efficient background handling. |
| **UI** | **Jetpack Compose** | Modern, declarative UI. |

---

### ⚠️ Critical Android Restrictions (2026 Context)
Before coding, you must understand these limitations or your app will be rejected/broken:
1.  **WiFi Scanning Throttling:** Apps **cannot** trigger WiFi scans on demand anymore. You can only read `getScanResults()` (the system's last scan). The OS throttles this to ~4 times per hour for background apps.
    *   *Workaround:* Run the logger as a **Foreground Service** while the screen is on for more frequent reads.
2.  **Location Permissions:** To read WiFi BSSID (MAC address), you **must** have `ACCESS_FINE_LOCATION`.
3.  **Background Location:** Google Play requires a strong justification to approve background location access. You must declare this clearly in your privacy policy.
4.  **Battery:** Continuous GPS + WiFi drains battery. You must implement **distance-based filtering** (e.g., only log if moved >10 meters).

---

### 🚀 Step-by-Step Development Plan

#### 1. Manifest Permissions
Add these to `AndroidManifest.xml`. Note the `foregroundServiceType="location"`.

```xml
<uses-permission android:name="android.permission.ACCESS_FINE_LOCATION" />
<uses-permission android:name="android.permission.ACCESS_COARSE_LOCATION" />
<uses-permission android:name="android.permission.ACCESS_WIFI_STATE" />
<uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
<uses-permission android:name="android.permission.FOREGROUND_SERVICE_LOCATION" />
<uses-permission android:name="android.permission.POST_NOTIFICATIONS" /> <!-- Android 13+ -->
```

#### 2. Database Schema (Room)
Store data locally to keep it free (no server costs).

```kotlin
@Entity(tableName = "location_logs")
data class LocationLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long,
    val latitude: Double,
    val longitude: Double,
    val accuracy: Float,
    val wifiSsid: String,      // Connected Network
    val wifiBssid: String,     // MAC Address
    val wifiSignalLevel: Int,  // dBm
    val nearbyNetworks: String // JSON list of other visible SSIDs
)
```

#### 3. Location & WiFi Logger Service
Create a `ForegroundService` to keep tracking alive.

```kotlin
class TrackingService : Service() {
    private lateinit var fusedClient: FusedLocationProviderClient
    private lateinit var wifiManager: WifiManager

    override fun onCreate() {
        fusedClient = LocationServices.getFusedLocationProviderClient(this)
        wifiManager = applicationContext.getSystemService(WIFI_SERVICE) as WifiManager
        
        startLocationUpdates()
    }

    private fun startLocationUpdates() {
        val request = LocationRequest.Builder(
            Priority.PRIORITY_HIGH_ACCURACY, 
            5000L // 5 seconds
        ).setMinUpdateDistanceMeters(10f) // Save battery: only update every 10m
         .build()

        fusedClient.requestLocationUpdates(request, locationCallback, Looper.getMainLooper())
    }

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            result.lastLocation?.let { location ->
                val wifiData = scanWifi() // Read cached system scan
                saveToDatabase(location, wifiData)
            }
        }
    }

    private fun scanWifi(): WifiData {
        // Note: This returns the LAST system scan, not a new one
        val scanResults = wifiManager.scanResults 
        val connectionInfo = wifiManager.connectionInfo
        
        return WifiData(
            ssid = connectionInfo.ssid,
            bssid = connectionInfo.bssid,
            signal = connectionInfo.rssi,
            nearby = scanResults.map { it.SSID }.joinToString()
        )
    }
}
```

#### 4. Map Visualization (OSMDroid)
Do **not** use Google Maps. Use OSMDroid for zero cost.

```kotlin
// In your Activity/Fragment
val map = findViewById<MapView>(R.id.map)
map.setTileSource(TileSourceFactory.MAPNIK) // OpenStreetMap tiles
map.controller.setZoom(15.0)

// Add marker for current location
val marker = Marker(map)
marker.position = GeoPoint(currentLat, currentLng)
marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
map.overlays.add(marker)
map.invalidate()
```

#### 5. Privacy & Data Export (Crucial for Trust)
Since you are logging sensitive data:
*   **Local First:** Store everything on the device.
*   **Export Feature:** Allow users to export their time-series data to **CSV or KML** (for Google Earth) so they own their data.
*   **No Ads:** To keep it truly "free" without selling data, consider a "Donate" button (GitHub Sponsors or Buy Me a Coffee) instead of ads.

---

### 💡 Optimization Tips for 2026

1.  **Adaptive Sampling:**
    *   If the user is stationary (accelerometer detects no motion), stop GPS and WiFi logging.
    *   If moving fast (car), log every 30 seconds.
    *   If walking, log every 10 seconds.
2.  **WiFi Scan Workaround:**
    *   Because `startScan()` is blocked, add a UI tip: *"For best WiFi data, keep WiFi Settings open or toggle WiFi occasionally."* Some Android versions refresh scans when the WiFi settings page is open.
3.  **Play Store Compliance:**
    *   When submitting, you must fill out the **Location Permission Declaration**. Select "Core functionality" and explain that the app is a "Personal Location & Network Logger."
    *   You must provide a **Privacy Policy URL** (you can host a simple one on GitHub Pages for free).

### 📉 Cost Breakdown (Monthly)
| Item | Cost | Provider |
|------|------|----------|
| **Map Tiles** | $0 | OpenStreetMap |
| **Database** | $0 | Local SQLite (Room) |
| **Backend** | $0 | None (Local-only app) |
| **Play Store Fee** | $25 (One-time) | Google |
| **Total** | **$0** | |

### 📂 Project Structure Idea
```text
app/
├── data/          # Room DAO, Entities
├── domain/        # LocationRepository, WifiManager Wrapper
├── ui/            # Compose Screens (Map, History List, Settings)
├── service/       # TrackingForegroundService
└── utils/         # CSV Exporter, Permission Helper
```

1.  **Initialize a Kotlin Android Project** in Android Studio.
2.  **Add Dependencies:** `osmdroid-android`, `androidx.room`, `play-services-location`.
3.  **Build the MVP:** Get a dot on the OSM map and log one row to the database.
4.  **Handle Permissions:** Implement the runtime permission request flow for Location.
5.  **Test on Device:** WiFi scanning behaves differently on emulators vs. real hardware. Test on a physical Pixel or Samsung device.


