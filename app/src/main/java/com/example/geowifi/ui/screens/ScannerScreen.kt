package com.example.geowifi.ui.screens

import android.net.wifi.ScanResult
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SignalWifi4Bar
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.geowifi.GeoWifiViewModel
import com.example.geowifi.ui.components.AppleCard
import com.example.geowifi.ui.components.DetailRow
import com.example.geowifi.utils.getSignalStrength
import com.example.geowifi.utils.getChannelWidth
import com.example.geowifi.utils.getWifiStandard

@Composable
fun ScannerScreen(viewModel: GeoWifiViewModel) {
    val results by viewModel.wifiScanResults
    val isScanningEnabled = viewModel.isWifiScanningEnabled
    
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
                text = "WiFi Scanner",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(
                    checked = isScanningEnabled,
                    onCheckedChange = { viewModel.toggleWifiScanning(it) },
                    modifier = Modifier.padding(end = 8.dp)
                )
                IconButton(
                    onClick = { viewModel.startScan() },
                    enabled = isScanningEnabled,
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                }
            }
        }
        
        Text(
            text = if (isScanningEnabled) "Found ${results.size} networks." else "WiFi Scanning is disabled.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 16.dp)
        )

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
            modifier = Modifier.alpha(if (isScanningEnabled) 1f else 0.5f)
        ) {
            items(if (isScanningEnabled) results else emptyList(), key = { it.BSSID }) { result ->
                WifiListItem(result)
            }
        }
    }
}

@Composable
fun WifiListItem(result: ScanResult) {
    var expanded by remember { mutableStateOf(false) }
    
    AppleCard(
        modifier = Modifier
            .animateContentSize()
            .clickable { expanded = !expanded }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Wifi,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp)
            )
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = result.SSID.ifEmpty { "Hidden Network" },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = getSignalStrength(result.level),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = "${result.level} dBm",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        
        if (expanded) {
            Spacer(Modifier.height(16.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
            Spacer(Modifier.height(16.dp))
            
            DetailRow(label = "BSSID", value = result.BSSID)
            DetailRow(label = "Frequency", value = "${result.frequency} MHz")
            DetailRow(label = "Capabilities", value = result.capabilities)
            DetailRow(label = "Channel Width", value = "${getChannelWidth(result)} MHz")
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                DetailRow(label = "Standard", value = getWifiStandard(result))
            }
        }
    }
}




