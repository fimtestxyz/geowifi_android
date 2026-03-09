package com.example.geowifi.data

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.ui.graphics.vector.ImageVector

enum class SpeedCategory(val label: String, val icon: ImageVector) {
    WALKING("Walking", Icons.AutoMirrored.Filled.DirectionsWalk),
    VEHICLE("Vehicle", Icons.Default.DirectionsCar),
    FLIGHT("Flight", Icons.Default.Flight),
    TELEPORTING("Teleporting", Icons.Default.FlashOn)
}

data class SpeedPoint(
    val category: SpeedCategory,
    val speedKmh: Double,
    val timestamp: Long,
    val latitude: Double,
    val longitude: Double
)

data class TripSpeedStats(
    val avgSpeedKmh: Double,
    val maxSpeedKmh: Double,
    val totalDistanceKm: Double,
    val categoryCounts: Map<SpeedCategory, Int>,
    val speedPoints: List<SpeedPoint>
)
