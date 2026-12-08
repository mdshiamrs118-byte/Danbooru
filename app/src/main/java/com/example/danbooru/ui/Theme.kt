package com.example.danbooru.ui

import android.app.Activity
import android.graphics.drawable.ColorDrawable
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.example.danbooru.Themes
import com.example.danbooru.isDarkColor
import com.example.danbooru.readableOn

// The colors of the chosen theme. Reading them in a screen makes it redraw when the theme changes.
val PinRed: Color get() = Color(Themes.current.accent)           // accent
val PinGray: Color get() = Color(Themes.current.surface)         // surface
val AppBackground: Color get() = Color(Themes.current.background)
val TextColor: Color get() = Color(Themes.current.text)
val Muted: Color get() = Color(Themes.current.muted)
val OnAccent: Color get() = Color(readableOn(Themes.current.accent))

/** Danbooru's tag colors, lightened on dark themes so they stay readable. */
fun tagColor(argb: Long): Color =
    if (isDarkColor(Themes.current.background)) lerp(Color(argb), Color.White, 0.4f) else Color(argb)

@Composable
fun PinTheme(content: @Composable () -> Unit) {
    val t = Themes.current
    val dark = isDarkColor(t.background)
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val scheme = base.copy(
        primary = PinRed, onPrimary = OnAccent,
        primaryContainer = PinGray, onPrimaryContainer = TextColor,
        secondary = PinRed, onSecondary = OnAccent,
        secondaryContainer = PinGray, onSecondaryContainer = TextColor,
        background = AppBackground, onBackground = TextColor,
        surface = AppBackground, onSurface = TextColor,
        surfaceVariant = PinGray, onSurfaceVariant = Muted,
        surfaceContainerLowest = AppBackground, surfaceContainerLow = AppBackground,
        surfaceContainer = PinGray, surfaceContainerHigh = PinGray, surfaceContainerHighest = PinGray,
        outline = Muted, outlineVariant = PinGray,
    )

    val view = LocalView.current
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        window.setBackgroundDrawable(ColorDrawable(Color(t.background).toArgb()))
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }

    MaterialTheme(colorScheme = scheme) {
        // plain Text and Icon outside a Surface would otherwise stay black
        CompositionLocalProvider(LocalContentColor provides TextColor, content = content)
    }
}
