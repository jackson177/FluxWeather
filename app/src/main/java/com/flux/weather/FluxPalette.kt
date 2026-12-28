package com.flux.weather

import android.os.Build
import androidx.compose.material3.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

internal val ink = Color(0xff1c1c1e)

internal fun fluxPalette(context: android.content.Context, dark: Boolean, oled: Boolean, dynamic: Boolean): ColorScheme {
    val base = if (dynamic && Build.VERSION.SDK_INT >= 31) {
        wallpaperPalette(context, dark, oled)
    } else if (dark) {
        darkColorScheme(
            primary = Color(0xffc0c7cf), onPrimary = Color(0xff292e34),
            primaryContainer = Color(0xff253147), onPrimaryContainer = Color(0xffdbe7ff),
            secondary = Color(0xffc0c7cf), tertiary = Color(0xffafc9ed),
            tertiaryContainer = Color(0xff344251), onTertiaryContainer = Color(0xffe5edfc),
            background = if (oled) Color.Black else ink,
            surfaceContainerLow = Color(0xff252629),
            surfaceContainer = Color(0xff2e3032),
            surfaceContainerHigh = Color(0xff404144),
            onSurface = Color(0xfff4f5f7), onSurfaceVariant = Color(0xffc4c8cc)
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF3B4A63),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFD5E4FF),
            onPrimaryContainer = Color(0xFF162C48),
            secondaryContainer = Color(0xFFDCE3EE),
            onSecondaryContainer = Color(0xFF1A2538),
            surface = Color(0xFFF6F7FA),
            background = Color(0xFFF6F7FA),
            surfaceContainerLow = Color(0xFFECEFF4),
            surfaceContainer = Color(0xFFE7EAF0),
            surfaceContainerHigh = Color(0xFFDDE2EB),
            surfaceContainerHighest = Color(0xFFD2D8E3),
            onSurface = Color(0xFF14181F),
            onSurfaceVariant = Color(0xFF4B5563),
            outline = Color(0xFF94A3B8),
        )
    }
    if (!dark) return base
    // Keep action, navigation and forecast tones separate even on vivid wallpapers.
    val raised = if (oled) Color(0xff292b2e) else base.surfaceContainerHigh
    return base.copy(
        surface = base.background,
        surfaceContainerLow = if (oled) Color(0xff0e0f10) else base.surfaceContainerLow,
        surfaceContainerHigh = raised,
        surfaceContainerHighest = raised,
        secondaryContainer = raised,
        onSecondaryContainer = base.primary,
        surfaceTint = base.primary
    )
}

@androidx.annotation.RequiresApi(31)
private fun wallpaperPalette(
    ctx: android.content.Context,
    dark: Boolean,
    amoled: Boolean,
): ColorScheme {
    fun tone(d: Int, l: Int) = Color(ctx.getColor(if (dark) d else l))
    val base = if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
    val bg = when {
        amoled -> Color.Black
        dark -> Color(ctx.getColor(android.R.color.system_neutral1_900))
        else -> Color(ctx.getColor(android.R.color.system_neutral1_10))
    }
    val card = when {
        amoled -> Color(0xFF161718)
        dark -> lerp(bg, Color(ctx.getColor(android.R.color.system_neutral2_800)), .65f)
        else -> Color(ctx.getColor(android.R.color.system_neutral2_100))
    }
    val nav = lerp(bg, card, .5f)
    val action = tone(android.R.color.system_neutral2_200, android.R.color.system_neutral2_700)
    val raised = if (dark) lerp(Color(ctx.getColor(android.R.color.system_neutral2_800)), action, .08f)
        else Color(ctx.getColor(android.R.color.system_neutral2_200))
    val forecast = tone(android.R.color.system_accent1_800, android.R.color.system_accent1_100)
    return base.copy(
        primary = action,
        onPrimary = tone(android.R.color.system_neutral2_800, android.R.color.system_neutral2_0),
        primaryContainer = if (dark) lerp(forecast, ink, .22f) else forecast,
        onPrimaryContainer = tone(android.R.color.system_accent1_100, android.R.color.system_accent1_900),
        secondaryContainer = card,
        onSecondaryContainer = action,
        tertiaryContainer = tone(android.R.color.system_accent2_800, android.R.color.system_accent2_100),
        onTertiaryContainer = tone(android.R.color.system_accent2_100, android.R.color.system_accent2_900),
        background = bg,
        surface = bg,
        surfaceContainerLow = nav,
        surfaceContainer = card,
        surfaceContainerHigh = raised,
        surfaceContainerHighest = raised,
        onSurface = if (dark) Color(0xFFF2F3F6) else Color(0xFF16191D),
        onSurfaceVariant = if (dark) Color(0xFFC1C7CE) else Color(0xFF464B54),
    )
}

