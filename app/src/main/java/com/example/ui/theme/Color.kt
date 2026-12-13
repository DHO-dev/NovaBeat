package com.example.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

enum class StudioThemeId(
    val displayName: String,
    val subtitle: String,
    val isDark: Boolean
) {
    NEON_CYBER("Néon Cyber", "Obsidienne & Cyan Électrique", true),
    AURORA_EMERALD("Aurore Émeraude", "Forêt Sombre & Or Solaire", true),
    TOKYO_MIDNIGHT("Minuit Tokyo", "Indigo Velours & Ambre Chaud", true),
    ROYAL_CRIMSON("Pourpre Royal", "Prune Profonde & Rose Néon", true),
    CRYSTAL_STUDIO("Studio Cristal", "Clarté Pure & Cobalt", false);

    companion object {
        fun fromId(raw: String?): StudioThemeId =
            entries.firstOrNull { it.name == raw } ?: NEON_CYBER
    }
}

enum class VisualizerStyle(val label: String) {
    WAVEFORM("Onde Spectrale"),
    EQUALIZER("Barres EQ"),
    VINYL_PULSE("Anneau Vinyl");

    companion object {
        fun fromId(raw: String?): VisualizerStyle =
            entries.firstOrNull { it.name == raw } ?: WAVEFORM
    }
}

data class StudioAccentTokens(
    val glowPrimary: Color,
    val glowSecondary: Color,
    val cardBorder: Color,
    val badgeOffline: Color,
    val badgeAi: Color
)

fun studioColorScheme(themeId: StudioThemeId): ColorScheme = when (themeId) {
    StudioThemeId.NEON_CYBER -> darkColorScheme(
        primary = Color(0xFF00F0FF),
        onPrimary = Color(0xFF00242A),
        primaryContainer = Color(0xFF004E5C),
        onPrimaryContainer = Color(0xFFB5F9FF),
        secondary = Color(0xFFFF2E93),
        onSecondary = Color(0xFF3A001E),
        secondaryContainer = Color(0xFF5D0D39),
        onSecondaryContainer = Color(0xFFFFD8E8),
        tertiary = Color(0xFF9D6CFF),
        onTertiary = Color(0xFF1F0052),
        background = Color(0xFF080912),
        onBackground = Color(0xFFF2F4FF),
        surface = Color(0xFF101322),
        onSurface = Color(0xFFF2F4FF),
        surfaceVariant = Color(0xFF191E33),
        onSurfaceVariant = Color(0xFFA9B2D0),
        outline = Color(0xFF2D3554),
        error = Color(0xFFFF5C7C)
    )
    StudioThemeId.AURORA_EMERALD -> darkColorScheme(
        primary = Color(0xFF00E5A3),
        onPrimary = Color(0xFF00261A),
        primaryContainer = Color(0xFF064D38),
        onPrimaryContainer = Color(0xFFA7FFE0),
        secondary = Color(0xFFFFD166),
        onSecondary = Color(0xFF2D2000),
        secondaryContainer = Color(0xFF4C3A06),
        onSecondaryContainer = Color(0xFFFFEEBD),
        tertiary = Color(0xFF4CC9F0),
        onTertiary = Color(0xFF002533),
        background = Color(0xFF061110),
        onBackground = Color(0xFFEAF7F3),
        surface = Color(0xFF0C1C1A),
        onSurface = Color(0xFFEAF7F3),
        surfaceVariant = Color(0xFF142A27),
        onSurfaceVariant = Color(0xFF9EC0B6),
        outline = Color(0xFF25453F),
        error = Color(0xFFFF6B6B)
    )
    StudioThemeId.TOKYO_MIDNIGHT -> darkColorScheme(
        primary = Color(0xFFFF9F43),
        onPrimary = Color(0xFF2D1600),
        primaryContainer = Color(0xFF593106),
        onPrimaryContainer = Color(0xFFFFDFC2),
        secondary = Color(0xFFA78BFA),
        onSecondary = Color(0xFF1D0D4D),
        secondaryContainer = Color(0xFF36226E),
        onSecondaryContainer = Color(0xFFEAE2FF),
        tertiary = Color(0xFFFF6B9D),
        onTertiary = Color(0xFF380018),
        background = Color(0xFF0C0A18),
        onBackground = Color(0xFFF7F2FF),
        surface = Color(0xFF151226),
        onSurface = Color(0xFFF7F2FF),
        surfaceVariant = Color(0xFF211C38),
        onSurfaceVariant = Color(0xFFB9B0D6),
        outline = Color(0xFF352E57),
        error = Color(0xFFFF5E7E)
    )
    StudioThemeId.ROYAL_CRIMSON -> darkColorScheme(
        primary = Color(0xFFFF3366),
        onPrimary = Color(0xFF330011),
        primaryContainer = Color(0xFF610C28),
        onPrimaryContainer = Color(0xFFFFD9E2),
        secondary = Color(0xFFC084FC),
        onSecondary = Color(0xFF28004D),
        secondaryContainer = Color(0xFF461975),
        onSecondaryContainer = Color(0xFFF2E2FF),
        tertiary = Color(0xFF38BDF8),
        onTertiary = Color(0xFF002438),
        background = Color(0xFF110715),
        onBackground = Color(0xFFFAF0FF),
        surface = Color(0xFF1A0D21),
        onSurface = Color(0xFFFAF0FF),
        surfaceVariant = Color(0xFF271532),
        onSurfaceVariant = Color(0xFFC7AECF),
        outline = Color(0xFF432654),
        error = Color(0xFFFF6E6E)
    )
    StudioThemeId.CRYSTAL_STUDIO -> lightColorScheme(
        primary = Color(0xFF3B5BDB),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFDCE3FF),
        onPrimaryContainer = Color(0xFF0D1D66),
        secondary = Color(0xFFFF3D6E),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFFFDCE4),
        onSecondaryContainer = Color(0xFF5A001D),
        tertiary = Color(0xFF0CA678),
        onTertiary = Color(0xFFFFFFFF),
        background = Color(0xFFF5F7FC),
        onBackground = Color(0xFF111424),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF111424),
        surfaceVariant = Color(0xFFE9EDF8),
        onSurfaceVariant = Color(0xFF4E5673),
        outline = Color(0xFFD0D7EA),
        error = Color(0xFFE03131)
    )
}

fun studioAccentTokens(themeId: StudioThemeId): StudioAccentTokens = when (themeId) {
    StudioThemeId.NEON_CYBER -> StudioAccentTokens(
        glowPrimary = Color(0xFF00F0FF),
        glowSecondary = Color(0xFFFF2E93),
        cardBorder = Color(0x3300F0FF),
        badgeOffline = Color(0xFF00E5A3),
        badgeAi = Color(0xFF9D6CFF)
    )
    StudioThemeId.AURORA_EMERALD -> StudioAccentTokens(
        glowPrimary = Color(0xFF00E5A3),
        glowSecondary = Color(0xFFFFD166),
        cardBorder = Color(0x3300E5A3),
        badgeOffline = Color(0xFF00E5A3),
        badgeAi = Color(0xFF4CC9F0)
    )
    StudioThemeId.TOKYO_MIDNIGHT -> StudioAccentTokens(
        glowPrimary = Color(0xFFFF9F43),
        glowSecondary = Color(0xFFA78BFA),
        cardBorder = Color(0x33FF9F43),
        badgeOffline = Color(0xFF34D399),
        badgeAi = Color(0xFFA78BFA)
    )
    StudioThemeId.ROYAL_CRIMSON -> StudioAccentTokens(
        glowPrimary = Color(0xFFFF3366),
        glowSecondary = Color(0xFFC084FC),
        cardBorder = Color(0x33FF3366),
        badgeOffline = Color(0xFF38BDF8),
        badgeAi = Color(0xFFC084FC)
    )
    StudioThemeId.CRYSTAL_STUDIO -> StudioAccentTokens(
        glowPrimary = Color(0xFF3B5BDB),
        glowSecondary = Color(0xFFFF3D6E),
        cardBorder = Color(0x223B5BDB),
        badgeOffline = Color(0xFF0CA678),
        badgeAi = Color(0xFF5F3DC4)
    )
}
