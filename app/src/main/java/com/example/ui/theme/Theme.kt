package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

data class FlowSemanticColors(
    val liveRecording: Color,
    val verifiedBadge: Color,
)

val LocalFlowSemanticColors = staticCompositionLocalOf {
    FlowSemanticColors(
        liveRecording = LiveCoralLight,
        verifiedBadge = VerifiedEmeraldLight,
    )
}

private val FlowDarkColorScheme = darkColorScheme(
    primary = CobaltPrimaryDark,
    onPrimary = CobaltOnPrimaryDark,
    primaryContainer = CobaltPrimaryContainerDark,
    onPrimaryContainer = CobaltOnPrimaryContainerDark,
    secondary = SlateSecondaryDark,
    onSecondary = SlateOnSecondaryDark,
    secondaryContainer = SlateSecondaryContainerDark,
    onSecondaryContainer = SlateOnSecondaryContainerDark,
    tertiary = CyanTertiaryDark,
    onTertiary = CyanOnTertiaryDark,
    tertiaryContainer = CyanTertiaryContainerDark,
    onTertiaryContainer = CyanOnTertiaryContainerDark,
    background = SurfaceObsidianDark,
    onBackground = OnSurfaceSnowDark,
    surface = SurfaceObsidianDark,
    onSurface = OnSurfaceSnowDark,
    surfaceVariant = SurfaceContainerDark,
    onSurfaceVariant = OutlineSlateDark,
    outline = OutlineSlateDark,
    error = LiveCoralDark,
)

private val FlowLightColorScheme = lightColorScheme(
    primary = CobaltPrimaryLight,
    onPrimary = CobaltOnPrimaryLight,
    primaryContainer = CobaltPrimaryContainerLight,
    onPrimaryContainer = CobaltOnPrimaryContainerLight,
    secondary = SlateSecondaryLight,
    onSecondary = SlateOnSecondaryLight,
    secondaryContainer = SlateSecondaryContainerLight,
    onSecondaryContainer = SlateOnSecondaryContainerLight,
    tertiary = CyanTertiaryLight,
    onTertiary = CyanOnTertiaryLight,
    tertiaryContainer = CyanTertiaryContainerLight,
    onTertiaryContainer = CyanOnTertiaryContainerLight,
    background = SurfaceMistLight,
    onBackground = OnSurfaceInkLight,
    surface = SurfaceMistLight,
    onSurface = OnSurfaceInkLight,
    surfaceVariant = SurfaceContainerLight,
    onSurfaceVariant = OutlineMistLight,
    outline = OutlineMistLight,
    error = LiveCoralLight,
)

private val FlowMicShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp),
)

@Composable
fun FlowMicTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> FlowDarkColorScheme
        else -> FlowLightColorScheme
    }

    val semanticColors = FlowSemanticColors(
        liveRecording = if (darkTheme) LiveCoralDark else LiveCoralLight,
        verifiedBadge = if (darkTheme) VerifiedEmeraldDark else VerifiedEmeraldLight,
    )

    CompositionLocalProvider(LocalFlowSemanticColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = FlowMicTypography,
            shapes = FlowMicShapes,
            content = content,
        )
    }
}
