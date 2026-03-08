package com.example.geowifi.utils

import android.net.wifi.ScanResult

fun getSignalStrength(level: Int): String {
    return when {
        level >= -50 -> "Excellent"
        level >= -60 -> "Good"
        level >= -70 -> "Fair"
        else -> "Weak"
    }
}

fun getChannelWidth(result: ScanResult): Int {
    return when (result.channelWidth) {
        ScanResult.CHANNEL_WIDTH_20MHZ -> 20
        ScanResult.CHANNEL_WIDTH_40MHZ -> 40
        ScanResult.CHANNEL_WIDTH_80MHZ -> 80
        ScanResult.CHANNEL_WIDTH_160MHZ -> 160
        ScanResult.CHANNEL_WIDTH_80MHZ_PLUS_MHZ -> 80
        else -> 20
    }
}

fun getWifiStandard(result: ScanResult): String {
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
        return when (result.wifiStandard) {
            ScanResult.WIFI_STANDARD_11N -> "WiFi 4 (n)"
            ScanResult.WIFI_STANDARD_11AC -> "WiFi 5 (ac)"
            ScanResult.WIFI_STANDARD_11AX -> "WiFi 6 (ax)"
            ScanResult.WIFI_STANDARD_LEGACY -> "Legacy"
            else -> "Unknown"
        }
    }
    return "N/A"
}
