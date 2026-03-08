package com.example.geowifi.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "location_logs")
data class LocationLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val latitude: Double,
    val longitude: Double,
    val accuracy: Float
)

@Entity(
    tableName = "wifi_scans",
    foreignKeys = [
        ForeignKey(
            entity = LocationLog::class,
            parentColumns = ["id"],
            childColumns = ["locationLogId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("locationLogId")]
)
data class WifiScan(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val locationLogId: Long,
    val ssid: String,
    val bssid: String,
    val signalLevel: Int
)

@Entity(tableName = "trips")
data class Trip(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdTime: Long = System.currentTimeMillis(),
    val endedTime: Long? = null,
    val isPaused: Boolean = false,
    val isPinned: Boolean = false
)

@Entity(
    tableName = "trip_locations",
    foreignKeys = [
        ForeignKey(
            entity = Trip::class,
            parentColumns = ["id"],
            childColumns = ["tripId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("tripId")]
)
data class TripLocation(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tripId: Long,
    val latitude: Double,
    val longitude: Double,
    val timestamp: Long = System.currentTimeMillis(),
    val weatherStatus: String? = null
)

@Entity(
    tableName = "weather_geolocations",
    foreignKeys = [
        ForeignKey(
            entity = Trip::class,
            parentColumns = ["id"],
            childColumns = ["tripId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("tripId")]
)
data class WeatherGeolocation(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tripId: Long,
    val latitude: Double,
    val longitude: Double,
    val timestamp: Long = System.currentTimeMillis(),
    val temperature: Double? = null,
    val condition: String? = null,
    val icon: String? = null
)

data class LocationWithWifi(
    @Embedded val location: LocationLog,
    @Relation(
        parentColumn = "id",
        entityColumn = "locationLogId"
    )
    val wifiScans: List<WifiScan>
)

data class TripWithLocations(
    @Embedded val trip: Trip,
    @Relation(
        parentColumn = "id",
        entityColumn = "tripId"
    )
    val locations: List<TripLocation>,
    @Relation(
        parentColumn = "id",
        entityColumn = "tripId"
    )
    val weatherData: List<WeatherGeolocation>
)

@Dao
interface GeoWifiDao {
    @Insert
    suspend fun insertLocation(location: LocationLog): Long

    @Insert
    suspend fun insertWifiScans(scans: List<WifiScan>)

    @Transaction
    @Query("SELECT * FROM location_logs ORDER BY timestamp DESC")
    fun getAllLogs(): Flow<List<LocationWithWifi>>

    @Transaction
    @Query("SELECT * FROM location_logs ORDER BY timestamp DESC")
    suspend fun getAllLogsSync(): List<LocationWithWifi>

    @Query("DELETE FROM location_logs")
    suspend fun clearAll()

    @Delete
    suspend fun deleteLocation(location: LocationLog)

    // Trip operations
    @Insert
    suspend fun insertTrip(trip: Trip): Long

    @Update
    suspend fun updateTrip(trip: Trip)

    @Delete
    suspend fun deleteTrip(trip: Trip)

    @Query("SELECT * FROM trips ORDER BY isPinned DESC, createdTime DESC")
    fun getAllTrips(): Flow<List<Trip>>

    @Query("SELECT * FROM trips ORDER BY isPinned DESC, createdTime DESC")
    suspend fun getAllTripsSync(): List<Trip>

    @Query("SELECT * FROM trips WHERE id = :tripId")
    suspend fun getTripById(tripId: Long): Trip?

    @Transaction
    @Query("SELECT * FROM trips WHERE id = :tripId")
    fun getTripWithLocations(tripId: Long): Flow<TripWithLocations?>

    @Insert
    suspend fun insertTripLocation(location: TripLocation): Long

    @Insert
    suspend fun insertWeatherGeolocation(weather: WeatherGeolocation): Long

    @Query("SELECT * FROM trip_locations WHERE tripId = :tripId ORDER BY timestamp ASC")
    fun getTripLocations(tripId: Long): Flow<List<TripLocation>>
}

@Database(entities = [LocationLog::class, WifiScan::class, Trip::class, TripLocation::class, WeatherGeolocation::class], version = 2, exportSchema = false)
abstract class GeoWifiDatabase : RoomDatabase() {
    abstract fun dao(): GeoWifiDao
}
