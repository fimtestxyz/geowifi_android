package com.example.geowifi.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

val LightColors = lightColorScheme(
    primary = Color(0xFF007AFF), // Apple Blue
    onPrimary = Color.White,
    secondary = Color(0xFF5856D6), // Apple Purple
    onSecondary = Color.White,
    tertiary = Color(0xFFFF2D55), // Apple Pink
    onTertiary = Color.White,
    background = Color(0xFFF2F2F7), // Apple System Gray 6 (Light)
    surface = Color.White,
    onSurface = Color.Black,
    surfaceVariant = Color(0xFFE5E5EA), // Apple System Gray 5
    onSurfaceVariant = Color.Gray
)

val DarkColors = darkColorScheme(
    primary = Color(0xFF0A84FF), // Apple Blue (Dark)
    onPrimary = Color.White,
    secondary = Color(0xFF5E5CE6), // Apple Purple (Dark)
    onSecondary = Color.White,
    tertiary = Color(0xFFFF375F), // Apple Pink (Dark)
    onTertiary = Color.White,
    background = Color.Black,
    surface = Color(0xFF1C1C1E), // Apple System Gray 6 (Dark)
    onSurface = Color.White,
    surfaceVariant = Color(0xFF2C2C2E), // Apple System Gray 5 (Dark)
    onSurfaceVariant = Color.Gray
)

@Composable
fun AppleTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }
    
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = colorScheme.background.toArgb()
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography(), // Default M3 typography is decent, but could be customized
        content = content
    )
}
