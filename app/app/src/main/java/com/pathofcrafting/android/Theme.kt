package com.pathofcrafting.android

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * Path of Exile-flavored dark/gold theme: near-black leather background,
 * aged-gold text and accents, dark bronze surfaces for cards. No imagery,
 * just the color language PoE/PoB players recognize at a glance.
 */
object PocColors {
    val Background = Color(0xFF14110D)   // near-black, warm (leather/parchment-dark)
    val Surface = Color(0xFF231D16)      // dark bronze card surface
    val SurfaceVariant = Color(0xFF2E2619)
    val Gold = Color(0xFFC8AA6E)         // signature PoE gold
    val GoldBright = Color(0xFFE5C687)
    val Bronze = Color(0xFF8A7142)
    val TextPrimary = Color(0xFFE8DCC4)  // warm off-white
    val TextMuted = Color(0xFFA89878)
    val Danger = Color(0xFFC75450)       // for error/failed states
    val Divider = Color(0xFF3A3122)
}

private val PocDarkColorScheme = darkColorScheme(
    primary = PocColors.Gold,
    onPrimary = Color(0xFF1C1508),
    secondary = PocColors.Bronze,
    onSecondary = PocColors.TextPrimary,
    background = PocColors.Background,
    onBackground = PocColors.TextPrimary,
    surface = PocColors.Surface,
    onSurface = PocColors.TextPrimary,
    surfaceVariant = PocColors.SurfaceVariant,
    onSurfaceVariant = PocColors.TextMuted,
    outline = PocColors.Bronze,
    error = PocColors.Danger,
    onError = PocColors.TextPrimary,
)

@Composable
fun PathOfCraftingTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = PocDarkColorScheme, content = content)
}
