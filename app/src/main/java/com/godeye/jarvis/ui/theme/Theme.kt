package com.godeye.jarvis.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val VoidBlack = Color(0xFF030712)
val DeepNavy = Color(0xFF071329)
val CardNavy = Color(0xFF0D1D3A)
val BorderCyan = Color(0xFF164E63)
val NeonCyan = Color(0xFF00E5FF)
val ElectricBlue = Color(0xFF2979FF)
val SubtleText = Color(0xFF94A3B8)
val BrightText = Color(0xFFE2E8F0)
val AlertRed = Color(0xFFEF4444)
val SafeGreen = Color(0xFF10B981)

private val JarvisColors = darkColorScheme(
    primary = NeonCyan,
    secondary = ElectricBlue,
    background = VoidBlack,
    surface = DeepNavy,
    onPrimary = VoidBlack,
    onSecondary = BrightText,
    onBackground = BrightText,
    onSurface = BrightText,
    error = AlertRed
)

@Composable
fun JarvisGodEyeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = JarvisColors,
        content = content
    )
}
