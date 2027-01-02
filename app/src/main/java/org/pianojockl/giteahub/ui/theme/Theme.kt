package org.pianojockl.giteahub.ui.theme

import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import org.pianojockl.giteahub.data.settings.AppAccent
import org.pianojockl.giteahub.data.settings.AppThemeMode

/** The 26 official Catppuccin palette colours. */
data class CatppuccinPalette(
    val base: Color,
    val mantle: Color,
    val crust: Color,
    val surface0: Color,
    val surface1: Color,
    val surface2: Color,
    val overlay0: Color,
    val overlay1: Color,
    val overlay2: Color,
    val text: Color,
    val subtext0: Color,
    val subtext1: Color,
    val rosewater: Color,
    val flamingo: Color,
    val pink: Color,
    val mauve: Color,
    val red: Color,
    val maroon: Color,
    val peach: Color,
    val yellow: Color,
    val green: Color,
    val teal: Color,
    val sky: Color,
    val sapphire: Color,
    val blue: Color,
    val lavender: Color,
) {
    fun accent(accent: AppAccent): Color = when (accent) {
        AppAccent.MAUVE -> mauve
        AppAccent.TEAL -> teal
        AppAccent.SKY -> sky
        AppAccent.GREEN -> green
        AppAccent.PEACH -> peach
        AppAccent.PINK -> pink
        AppAccent.LAVENDER -> lavender
        AppAccent.ROSEWATER -> rosewater
        AppAccent.FLAMINGO -> flamingo
    }
}

private fun c(hex: Long): Color = Color(0xFF000000L or hex)

object Catppuccin {
    val mocha = CatppuccinPalette(
        base = c(0x1E1E2E), mantle = c(0x181825), crust = c(0x11111B),
        surface0 = c(0x313244), surface1 = c(0x45475A), surface2 = c(0x585B70),
        overlay0 = c(0x6C7086), overlay1 = c(0x7F849C), overlay2 = c(0x9399B2),
        text = c(0xCDD6F4), subtext0 = c(0xA6ADC8), subtext1 = c(0xBAC2DE),
        rosewater = c(0xF5E0DC), flamingo = c(0xF2CDCD), pink = c(0xF5C2E7),
        mauve = c(0xCBA6F7), red = c(0xF38BA8), maroon = c(0xEBA0AC),
        peach = c(0xFAB387), yellow = c(0xF9E2AF), green = c(0xA6E3A1),
        teal = c(0x94E2D5), sky = c(0x89DCEB), sapphire = c(0x74C7EC),
        blue = c(0x89B4FA), lavender = c(0xB4BEFE),
    )

    val macchiato = CatppuccinPalette(
        base = c(0x24273A), mantle = c(0x1E2030), crust = c(0x181926),
        surface0 = c(0x363A4F), surface1 = c(0x494D64), surface2 = c(0x5B6078),
        overlay0 = c(0x6E738D), overlay1 = c(0x8087A2), overlay2 = c(0x939AB7),
        text = c(0xCAD3F5), subtext0 = c(0xA5ADCB), subtext1 = c(0xB8C0E0),
        rosewater = c(0xF4DBD6), flamingo = c(0xF0C6C6), pink = c(0xF5BDE6),
        mauve = c(0xC6A0F6), red = c(0xED8796), maroon = c(0xEE99A0),
        peach = c(0xF5A97F), yellow = c(0xEED49F), green = c(0xA6DA95),
        teal = c(0x8BD5CA), sky = c(0x91D7E3), sapphire = c(0x7DC4E4),
        blue = c(0x8AADF4), lavender = c(0xB7BDF8),
    )

    val amoled = mocha.copy(
        base = c(0x000000), mantle = c(0x0B0B0B), crust = c(0x000000),
        surface0 = c(0x181818), surface1 = c(0x262626), surface2 = c(0x353535),
        overlay0 = c(0x5A5A5A), overlay1 = c(0x707070), overlay2 = c(0x858585),
    )

    val frappe = CatppuccinPalette(
        base = c(0x303446), mantle = c(0x292C3C), crust = c(0x232634),
        surface0 = c(0x414559), surface1 = c(0x51576D), surface2 = c(0x626880),
        overlay0 = c(0x737994), overlay1 = c(0x838BA7), overlay2 = c(0x949CBB),
        text = c(0xC6D0F5), subtext0 = c(0xA5ADCE), subtext1 = c(0xB5BFE2),
        rosewater = c(0xF2D5CF), flamingo = c(0xEEBEBE), pink = c(0xF4B8E4),
        mauve = c(0xCA9EE6), red = c(0xE78284), maroon = c(0xEA999C),
        peach = c(0xEF9F76), yellow = c(0xE5C890), green = c(0xA6D189),
        teal = c(0x81C8BE), sky = c(0x99D1DB), sapphire = c(0x85C1DC),
        blue = c(0x8CAAEE), lavender = c(0xBABBF1),
    )

    val latte = CatppuccinPalette(
        base = c(0xEFF1F5), mantle = c(0xE6E9EF), crust = c(0xDCE0E8),
        surface0 = c(0xCCD0DA), surface1 = c(0xBCC0CC), surface2 = c(0xACB0BE),
        overlay0 = c(0x9CA0B0), overlay1 = c(0x8C8FA1), overlay2 = c(0x7C7F93),
        text = c(0x4C4F69), subtext0 = c(0x6C6F85), subtext1 = c(0x5C5F77),
        rosewater = c(0xDC8A78), flamingo = c(0xDD7878), pink = c(0xEA76CB),
        mauve = c(0x8839EF), red = c(0xD20F39), maroon = c(0xE64553),
        peach = c(0xFE640B), yellow = c(0xDF8E1D), green = c(0x40A02B),
        teal = c(0x179299), sky = c(0x04A5E5), sapphire = c(0x209FB5),
        blue = c(0x1E66F5), lavender = c(0x7287FD),
    )
}

private val GiteaHubShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun GiteaHubTheme(
    mode: AppThemeMode = AppThemeMode.SYSTEM,
    accent: AppAccent = AppAccent.MAUVE,
    dynamicColor: Boolean = false,
    systemDark: Boolean = androidx.compose.foundation.isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val useDynamic = dynamicColor
    val palette = when (mode) {
        AppThemeMode.SYSTEM -> if (systemDark) Catppuccin.mocha else Catppuccin.latte
        AppThemeMode.LATTE -> Catppuccin.latte
        AppThemeMode.MOCHA -> Catppuccin.mocha
        AppThemeMode.MACCHIATO -> Catppuccin.macchiato
        AppThemeMode.FRAPPE -> Catppuccin.frappe
        AppThemeMode.AMOLED -> Catppuccin.amoled
    }
    val dark = palette != Catppuccin.latte
    val accentColor = palette.accent(accent)
    val onAccent = if (dark) palette.crust else palette.base
    val scheme = if (useDynamic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else if (dark) {
        darkColorScheme(
            primary = accentColor,
            onPrimary = onAccent,
            primaryContainer = palette.surface1,
            onPrimaryContainer = palette.text,
            secondary = palette.blue,
            onSecondary = onAccent,
            secondaryContainer = palette.surface1,
            onSecondaryContainer = palette.text,
            tertiary = palette.pink,
            onTertiary = onAccent,
            tertiaryContainer = palette.surface1,
            onTertiaryContainer = palette.text,
            background = palette.base,
            onBackground = palette.text,
            surface = palette.base,
            onSurface = palette.text,
            surfaceVariant = palette.surface0,
            onSurfaceVariant = palette.subtext0,
            surfaceTint = Color.Transparent,
            inverseSurface = palette.text,
            inverseOnSurface = palette.base,
            error = palette.red,
            onError = palette.crust,
            errorContainer = palette.surface1,
            onErrorContainer = palette.red,
            outline = palette.overlay0,
            outlineVariant = palette.surface1,
            surfaceBright = palette.surface1,
            surfaceDim = palette.mantle,
            surfaceContainerLowest = palette.crust,
            surfaceContainerLow = palette.mantle,
            surfaceContainer = palette.mantle,
            surfaceContainerHigh = palette.surface0,
            surfaceContainerHighest = palette.surface1,
        )
    } else {
        lightColorScheme(
            primary = accentColor,
            onPrimary = onAccent,
            primaryContainer = palette.surface0,
            onPrimaryContainer = palette.text,
            secondary = palette.blue,
            onSecondary = onAccent,
            secondaryContainer = palette.surface0,
            onSecondaryContainer = palette.text,
            tertiary = palette.pink,
            onTertiary = onAccent,
            tertiaryContainer = palette.surface0,
            onTertiaryContainer = palette.text,
            background = palette.base,
            onBackground = palette.text,
            surface = palette.base,
            onSurface = palette.text,
            surfaceVariant = palette.mantle,
            onSurfaceVariant = palette.subtext0,
            surfaceTint = Color.Transparent,
            inverseSurface = palette.text,
            inverseOnSurface = palette.base,
            error = palette.red,
            onError = palette.base,
            errorContainer = palette.surface0,
            onErrorContainer = palette.red,
            outline = palette.overlay0,
            outlineVariant = palette.surface1,
            surfaceBright = palette.base,
            surfaceDim = palette.mantle,
            surfaceContainerLowest = palette.base,
            surfaceContainerLow = palette.mantle,
            surfaceContainer = palette.mantle,
            surfaceContainerHigh = palette.surface0,
            surfaceContainerHighest = palette.surface1,
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        val activity = LocalActivity.current
        SideEffect {
            activity?.window?.let { window ->
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
        }
    }

    MaterialTheme(
        colorScheme = scheme,
        shapes = GiteaHubShapes,
        content = content,
    )
}
