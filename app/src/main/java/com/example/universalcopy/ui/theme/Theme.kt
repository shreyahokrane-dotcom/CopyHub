package com.example.universalcopy.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val CopyBloomColors = lightColorScheme(primary = Rose, secondary = RoseDark, background = Cream, surface = Cream, onPrimary = Color.White, onBackground = Ink, onSurface = Ink)

@Composable
fun UniversalCopyTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = CopyBloomColors, typography = Typography, content = content)
}
