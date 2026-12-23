package com.pixelcue.app.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

val AmazonCyan = Color(0xFF00A8E1)
val AmazonAqua = Color(0xFF25D1DA)
val AmazonDeepCyan = Color(0xFF0077A8)

val PixelCueStatusGreen = Color(0xFF2ECC71)
val PixelCueStatusAmber = Color(0xFFF5A623)

private val DarkColorScheme = darkColorScheme(
    primary = AmazonAqua,
    onPrimary = Color(0xFF00262E),
    primaryContainer = Color(0xFF004D63),
    onPrimaryContainer = Color(0xFFB8ECFF),
    secondary = AmazonCyan,
    onSecondary = Color(0xFF00202D),
    secondaryContainer = Color(0xFF153242),
    onSecondaryContainer = Color(0xFFC5E8F7),
    tertiary = Color(0xFF7FD4FF),
    onTertiary = Color(0xFF002333),
    tertiaryContainer = Color(0xFF13384C),
    onTertiaryContainer = Color(0xFFCDEEFF),
    background = Color(0xFF0B1117),
    onBackground = Color(0xFFE6EEF4),
    surface = Color(0xFF0F1720),
    onSurface = Color(0xFFE6EEF4),
    surfaceVariant = Color(0xFF1C2834),
    onSurfaceVariant = Color(0xFF9FB2C3),
    surfaceContainerLowest = Color(0xFF080D12),
    surfaceContainerLow = Color(0xFF121C26),
    surfaceContainer = Color(0xFF17222D),
    surfaceContainerHigh = Color(0xFF1D2A37),
    surfaceContainerHighest = Color(0xFF243342),
    outline = Color(0xFF3A4B5C),
    outlineVariant = Color(0xFF263442),
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF3B080A),
    errorContainer = Color(0xFF5E1619),
    onErrorContainer = Color(0xFFFFDAD9)
)

private val LightColorScheme = lightColorScheme(
    primary = AmazonDeepCyan,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFC8EFFF),
    onPrimaryContainer = Color(0xFF00202C),
    secondary = AmazonCyan,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDDF3FC),
    onSecondaryContainer = Color(0xFF082D3D),
    tertiary = Color(0xFF0E6C8E),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFD2F1FF),
    onTertiaryContainer = Color(0xFF002130),
    background = Color(0xFFF6FAFD),
    onBackground = Color(0xFF101B24),
    surface = Color(0xFFFBFDFF),
    onSurface = Color(0xFF101B24),
    surfaceVariant = Color(0xFFE1ECF3),
    onSurfaceVariant = Color(0xFF475A6A),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF0F6FA),
    surfaceContainer = Color(0xFFE9F1F7),
    surfaceContainerHigh = Color(0xFFE1EBF2),
    surfaceContainerHighest = Color(0xFFD9E5EE),
    outline = Color(0xFF708495),
    outlineVariant = Color(0xFFC4D3DE),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002)
)

@Composable
fun PixelCueTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.setDecorFitsSystemWindows(window, false)
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
