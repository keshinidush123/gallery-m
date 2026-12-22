package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.domain.model.AccentPalette

private val GalleryLightColors = lightColorScheme(
    primary = VioletPrimary,
    onPrimary = Color.White,
    primaryContainer = LavenderContainer,
    onPrimaryContainer = OnLavenderContainer,
    secondary = CoralAccent,
    onSecondary = Color.White,
    secondaryContainer = CoralContainer,
    onSecondaryContainer = Color(0xFF4C0818),
    tertiary = Color(0xFF4A7CF6),
    background = LightBackground,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightTextSecondary,
    outline = LightOutline,
    outlineVariant = TileOutlineLight
)

private val GalleryDarkColors = darkColorScheme(
    primary = VioletPrimaryDark,
    onPrimary = Color(0xFF1A0F4E),
    primaryContainer = LavenderContainerDark,
    onPrimaryContainer = OnLavenderContainerDark,
    secondary = CoralAccentDark,
    onSecondary = Color(0xFF3E0012),
    secondaryContainer = CoralContainerDark,
    onSecondaryContainer = Color(0xFFFFD9DF),
    tertiary = Color(0xFF7CA3FF),
    background = DarkBackground,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkOutline,
    outlineVariant = Color(0xFF282632)
)

/**
 * Generates a cohesive One UI 7-inspired light or dark pastel ColorScheme from a hue (0..360°).
 */
fun buildPaletteColorScheme(
    darkTheme: Boolean,
    palette: AccentPalette,
    customHue: Float
): ColorScheme {
    if (palette == AccentPalette.LAVENDER) {
        return if (darkTheme) GalleryDarkColors else GalleryLightColors
    }
    return when (palette) {
        AccentPalette.CRIMSON -> if (darkTheme) {
            darkColorScheme(
                primary = Color(0xFFFF6E9B),
                onPrimary = Color(0xFF4B001D),
                primaryContainer = Color(0xFF5A1530),
                onPrimaryContainer = Color(0xFFFFD9E4),
                secondary = Color(0xFFFF8A65),
                onSecondary = Color(0xFF3E1200),
                background = Color(0xFF120D10),
                onBackground = Color(0xFFF6EDF1),
                surface = Color(0xFF1D1519),
                onSurface = Color(0xFFF6EDF1),
                surfaceVariant = Color(0xFF2C2026),
                onSurfaceVariant = Color(0xFFC2AEB6),
                outline = Color(0xFF44323B),
                outlineVariant = Color(0xFF2B2026)
            )
        } else {
            lightColorScheme(
                primary = Color(0xFFD10052),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFF5D0DE),
                onPrimaryContainer = Color(0xFF42001A),
                secondary = Color(0xFF8C4DF6),
                onSecondary = Color.White,
                background = Color(0xFFF6E6EC),
                onBackground = Color(0xFF23131A),
                surface = Color(0xFFFDF4F7),
                onSurface = Color(0xFF23131A),
                surfaceVariant = Color(0xFFECD5DF),
                onSurfaceVariant = Color(0xFF6B4F5A),
                outline = Color(0xFFDEC1CD),
                outlineVariant = Color(0x1F23131A)
            )
        }
        AccentPalette.OCEAN -> if (darkTheme) {
            darkColorScheme(
                primary = Color(0xFF7CB4FF),
                onPrimary = Color(0xFF002B5E),
                primaryContainer = Color(0xFF17365D),
                onPrimaryContainer = Color(0xFFD6E6FF),
                secondary = Color(0xFF4FD1C5),
                onSecondary = Color(0xFF003833),
                background = Color(0xFF0C1016),
                onBackground = Color(0xFFECF2FA),
                surface = Color(0xFF141B24),
                onSurface = Color(0xFFECF2FA),
                surfaceVariant = Color(0xFF202A38),
                onSurfaceVariant = Color(0xFFA2B2C7),
                outline = Color(0xFF324154),
                outlineVariant = Color(0xFF1F2A38)
            )
        } else {
            lightColorScheme(
                primary = Color(0xFF1E6EE8),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFD2E4FC),
                onPrimaryContainer = Color(0xFF092A5B),
                secondary = Color(0xFF0097A7),
                onSecondary = Color.White,
                background = Color(0xFFE3EEF9),
                onBackground = Color(0xFF111C29),
                surface = Color(0xFFF2F7FD),
                onSurface = Color(0xFF111C29),
                surfaceVariant = Color(0xFFD0E0F2),
                onSurfaceVariant = Color(0xFF495E76),
                outline = Color(0xFFBCCFE5),
                outlineVariant = Color(0x1F111C29)
            )
        }
        AccentPalette.EMERALD -> if (darkTheme) {
            darkColorScheme(
                primary = Color(0xFF63D9AC),
                onPrimary = Color(0xFF003824),
                primaryContainer = Color(0xFF124231),
                onPrimaryContainer = Color(0xFFCFF7E6),
                secondary = Color(0xFF7CB4FF),
                onSecondary = Color(0xFF002B5E),
                background = Color(0xFF0B1210),
                onBackground = Color(0xFFECF6F2),
                surface = Color(0xFF131D19),
                onSurface = Color(0xFFECF6F2),
                surfaceVariant = Color(0xFF1E2D27),
                onSurfaceVariant = Color(0xFFA0B9AE),
                outline = Color(0xFF2F453C),
                outlineVariant = Color(0xFF1E2D27)
            )
        } else {
            lightColorScheme(
                primary = Color(0xFF0F8A61),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFC9ECDE),
                onPrimaryContainer = Color(0xFF043826),
                secondary = Color(0xFF1E6EE8),
                onSecondary = Color.White,
                background = Color(0xFFE1F2EB),
                onBackground = Color(0xFF10221B),
                surface = Color(0xFFF2FAF6),
                onSurface = Color(0xFF10221B),
                surfaceVariant = Color(0xFFCFE6DC),
                onSurfaceVariant = Color(0xFF476358),
                outline = Color(0xFFBAD8CC),
                outlineVariant = Color(0x1F10221B)
            )
        }
        AccentPalette.SUNSET -> if (darkTheme) {
            darkColorScheme(
                primary = Color(0xFFFFA07A),
                onPrimary = Color(0xFF4A1800),
                primaryContainer = Color(0xFF562814),
                onPrimaryContainer = Color(0xFFFFDFD1),
                secondary = Color(0xFFFFD166),
                onSecondary = Color(0xFF3E2900),
                background = Color(0xFF130E0C),
                onBackground = Color(0xFFF8EFEA),
                surface = Color(0xFF1E1714),
                onSurface = Color(0xFFF8EFEA),
                surfaceVariant = Color(0xFF2E231E),
                onSurfaceVariant = Color(0xFFC5B1A7),
                outline = Color(0xFF48362E),
                outlineVariant = Color(0xFF2E231E)
            )
        } else {
            lightColorScheme(
                primary = Color(0xFFD95B2B),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFF8D9CC),
                onPrimaryContainer = Color(0xFF461905),
                secondary = Color(0xFFD10052),
                onSecondary = Color.White,
                background = Color(0xFFF8E9E1),
                onBackground = Color(0xFF261710),
                surface = Color(0xFFFCF5F1),
                onSurface = Color(0xFF261710),
                surfaceVariant = Color(0xFFEDD6CA),
                onSurfaceVariant = Color(0xFF6E5346),
                outline = Color(0xFFE0C3B4),
                outlineVariant = Color(0x1F261710)
            )
        }
        AccentPalette.GRAPHITE -> if (darkTheme) {
            darkColorScheme(
                primary = Color(0xFFB8C4D8),
                onPrimary = Color(0xFF1E2633),
                primaryContainer = Color(0xFF2D3542),
                onPrimaryContainer = Color(0xFFE2E8F2),
                secondary = Color(0xFF8FA4C7),
                onSecondary = Color(0xFF151E2C),
                background = Color(0xFF0E1013),
                onBackground = Color(0xFFF0F2F5),
                surface = Color(0xFF171A1F),
                onSurface = Color(0xFFF0F2F5),
                surfaceVariant = Color(0xFF242830),
                onSurfaceVariant = Color(0xFFA7B0BE),
                outline = Color(0xFF363C47),
                outlineVariant = Color(0xFF242830)
            )
        } else {
            lightColorScheme(
                primary = Color(0xFF455066),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFD8DEE8),
                onPrimaryContainer = Color(0xFF18202E),
                secondary = Color(0xFF62728F),
                onSecondary = Color.White,
                background = Color(0xFFECEEF2),
                onBackground = Color(0xFF181C24),
                surface = Color(0xFFF7F8FA),
                onSurface = Color(0xFF181C24),
                surfaceVariant = Color(0xFFDDE1E8),
                onSurfaceVariant = Color(0xFF555E6E),
                outline = Color(0xFFC9CFD9),
                outlineVariant = Color(0x1F181C24)
            )
        }
        AccentPalette.CUSTOM -> {
            val h = ((customHue % 360f) + 360f) % 360f
            if (darkTheme) {
                darkColorScheme(
                    primary = Color.hsl(h, 0.78f, 0.72f),
                    onPrimary = Color.hsl(h, 0.70f, 0.14f),
                    primaryContainer = Color.hsl(h, 0.42f, 0.24f),
                    onPrimaryContainer = Color.hsl(h, 0.80f, 0.92f),
                    secondary = Color.hsl((h + 32f) % 360f, 0.70f, 0.70f),
                    onSecondary = Color.hsl((h + 32f) % 360f, 0.65f, 0.14f),
                    background = Color.hsl(h, 0.18f, 0.06f),
                    onBackground = Color.hsl(h, 0.20f, 0.95f),
                    surface = Color.hsl(h, 0.18f, 0.10f),
                    onSurface = Color.hsl(h, 0.20f, 0.95f),
                    surfaceVariant = Color.hsl(h, 0.18f, 0.16f),
                    onSurfaceVariant = Color.hsl(h, 0.18f, 0.72f),
                    outline = Color.hsl(h, 0.16f, 0.26f),
                    outlineVariant = Color.hsl(h, 0.16f, 0.16f)
                )
            } else {
                lightColorScheme(
                    primary = Color.hsl(h, 0.76f, 0.44f),
                    onPrimary = Color.White,
                    primaryContainer = Color.hsl(h, 0.58f, 0.88f),
                    onPrimaryContainer = Color.hsl(h, 0.75f, 0.18f),
                    secondary = Color.hsl((h + 32f) % 360f, 0.72f, 0.48f),
                    onSecondary = Color.White,
                    background = Color.hsl(h, 0.42f, 0.92f),
                    onBackground = Color.hsl(h, 0.30f, 0.12f),
                    surface = Color.hsl(h, 0.46f, 0.97f),
                    onSurface = Color.hsl(h, 0.30f, 0.12f),
                    surfaceVariant = Color.hsl(h, 0.38f, 0.86f),
                    onSurfaceVariant = Color.hsl(h, 0.22f, 0.38f),
                    outline = Color.hsl(h, 0.32f, 0.80f),
                    outlineVariant = Color(0x1F181620)
                )
            }
        }
        AccentPalette.LAVENDER -> if (darkTheme) GalleryDarkColors else GalleryLightColors
    }
}

val GalleryShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun GalleryTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    accentPalette: AccentPalette = AccentPalette.LAVENDER,
    customAccentHue: Float = 335f,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val colorScheme = remember(darkTheme, dynamicColor, accentPalette, customAccentHue) {
        when {
            dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            }
            else -> buildPaletteColorScheme(darkTheme, accentPalette, customAccentHue)
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = GalleryTypography,
        shapes = GalleryShapes,
        content = content
    )
}
