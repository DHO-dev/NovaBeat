package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

val LocalStudioThemeId = staticCompositionLocalOf { StudioThemeId.NEON_CYBER }
val LocalStudioAccents = staticCompositionLocalOf { studioAccentTokens(StudioThemeId.NEON_CYBER) }

val NovaBeatShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun NovaBeatTheme(
    themeId: StudioThemeId = StudioThemeId.NEON_CYBER,
    content: @Composable () -> Unit
) {
    val colorScheme = studioColorScheme(themeId)
    val accents = studioAccentTokens(themeId)
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !themeId.isDark
                WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !themeId.isDark
            }
        }
    }

    CompositionLocalProvider(
        LocalStudioThemeId provides themeId,
        LocalStudioAccents provides accents
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = NovaBeatTypography,
            shapes = NovaBeatShapes,
            content = content
        )
    }
}
