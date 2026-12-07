package com.example.danbooru.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val PinRed = Color(0xFFE60023)
val PinGray = Color(0xFFEFEFEF)

@Composable
fun PinTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = PinRed,
            background = Color.White,
            surface = Color.White,
            onSurface = Color(0xFF111111),
        ),
        content = content,
    )
}
