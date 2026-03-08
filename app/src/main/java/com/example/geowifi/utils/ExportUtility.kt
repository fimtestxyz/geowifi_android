package com.example.geowifi.utils

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.example.geowifi.data.LocationWithWifi
import com.example.geowifi.data.TripWithLocations
import com.google.gson.GsonBuilder
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

object ExportUtility {

    fun exportToEmail(context: Context, logs: List<LocationWithWifi>) {
        val csvFile = createCsvFile(context, logs) ?: return
        val contentUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            csvFile
        )

        val emailIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_SUBJECT, "GeoWiFi Location Logs")
            putExtra(Intent.EXTRA_TEXT, "Attached are the location and WiFi logs.")
            putExtra(Intent.EXTRA_STREAM, contentUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        context.startActivity(Intent.createChooser(emailIntent, "Send logs via..."))
    }

    fun exportTripToJson(context: Context, tripWithLocations: TripWithLocations) {
        val gson = GsonBuilder().setPrettyPrinting().create()
        val jsonString = gson.toJson(tripWithLocations)
        val fileName = "trip_${tripWithLocations.trip.id}_${System.currentTimeMillis()}.json"
        val file = File(context.cacheDir, fileName)
        
        try {
            file.writeText(jsonString)
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/json"
                putExtra(Intent.EXTRA_SUBJECT, "GeoWiFi Trip Data - ${tripWithLocations.trip.name}")
                putExtra(Intent.EXTRA_STREAM, contentUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(shareIntent, "Export JSON via..."))
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun createCsvFile(context: Context, logs: List<LocationWithWifi>): File? {
        val fileName = "geowifi_logs_${System.currentTimeMillis()}.csv"
        val file = File(context.cacheDir, fileName)
        
        return try {
            file.bufferedWriter().use { out ->
                out.write("Timestamp,Latitude,Longitude,Accuracy,WiFi_SSID,WiFi_BSSID,Signal_Level\n")
                val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
                
                logs.forEach { entry ->
                    val timestamp = sdf.format(Date(entry.location.timestamp))
                    val base = "$timestamp,${entry.location.latitude},${entry.location.longitude},${entry.location.accuracy}"
                    
                    if (entry.wifiScans.isEmpty()) {
                        out.write("$base,,, \n")
                    } else {
                        entry.wifiScans.forEach { scan ->
                            out.write("$base,${scan.ssid},${scan.bssid},${scan.signalLevel}\n")
                        }
                    }
                }
            }
            file
        } catch (e: Exception) {
            null
        }
    }
}
