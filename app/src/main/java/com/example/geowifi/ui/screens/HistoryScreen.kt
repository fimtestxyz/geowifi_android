package com.example.geowifi.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.geowifi.GeoWifiViewModel
import com.example.geowifi.data.LocationWithWifi
import com.example.geowifi.ui.components.AppleCard
import com.example.geowifi.ui.components.DetailRow
import com.example.geowifi.utils.ExportUtility
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun HistoryScreen(viewModel: GeoWifiViewModel) {
    val logs by viewModel.logs.collectAsState()
    val context = LocalContext.current
    
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "History",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Row {
                IconButton(onClick = { viewModel.clearLogs() }) {
                    Icon(Icons.Default.Delete, contentDescription = "Clear All", tint = MaterialTheme.colorScheme.error)
                }
                IconButton(onClick = { ExportUtility.exportToEmail(context, logs) }) {
                    Icon(Icons.Default.Share, contentDescription = "Export")
                }
            }
        }
        
        Text(
            text = "Total ${logs.size} logs captured.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 16.dp)
        )

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            items(
                items = logs,
                key = { logEntry -> logEntry.location.id }
            ) { log ->
                HistoryItem(log)
            }
        }
    }
}

@Composable
fun HistoryItem(log: LocationWithWifi) {
    var expanded by remember { mutableStateOf(false) }
    val sdf = SimpleDateFormat("MMM dd, HH:mm:ss", Locale.getDefault())
    
    AppleCard(
        modifier = Modifier
            .animateContentSize()
            .clickable { expanded = !expanded }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = sdf.format(Date(log.location.timestamp)),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${log.wifiScans.size} WiFi networks found",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = "Acc: ${log.location.accuracy.toInt()}m",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        
        if (expanded) {
            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
            Spacer(Modifier.height(12.dp))
            
            DetailRow(label = "Latitude", value = String.format("%.6f", log.location.latitude))
            DetailRow(label = "Longitude", value = String.format("%.6f", log.location.longitude))
            
            if (log.wifiScans.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Strongest WiFi:",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val strongest = log.wifiScans.maxByOrNull { it.signalLevel }
                if (strongest != null) {
                    Text(
                        text = "${strongest.ssid} (${strongest.signalLevel} dBm)",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}
