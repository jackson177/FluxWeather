package com.flux.weather

import android.os.Build
import androidx.compose.material3.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import android.graphics.Color as Rgb
import kotlin.math.roundToInt

internal val ink = Color(0xff1c1c1e)

internal fun fluxPalette(context: android.content.Context, dark: Boolean, oled: Boolean, dynamic: Boolean): ColorScheme {
    val base = if (dynamic && Build.VERSION.SDK_INT >= 31) {
        return wallpaperPalette(context, dark, oled)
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

// Flux Phone Base.tone blends integer sRGB channels, rounding each result.
private fun tone(from: Int, to: Int, weight: Float): Int {
    fun channel(a: Int, b: Int) = (a * (1f - weight) + b * weight).roundToInt()
    return Rgb.rgb(channel(Rgb.red(from), Rgb.red(to)),
        channel(Rgb.green(from), Rgb.green(to)), channel(Rgb.blue(from), Rgb.blue(to)))
}

private fun midpoint(a: Int, b: Int) = Rgb.rgb(
    (Rgb.red(a) + Rgb.red(b)) / 2,
    (Rgb.green(a) + Rgb.green(b)) / 2,
    (Rgb.blue(a) + Rgb.blue(b)) / 2
)

@androidx.annotation.RequiresApi(31)
private fun wallpaperPalette(ctx: android.content.Context, dark: Boolean, oled: Boolean): ColorScheme {
    val accent = ctx.getColor(android.R.color.system_accent1_200)
    if (!dark) {
        fun tinted(base: Long, amount: Float) = Color(tone(base.toInt(), accent, amount))
        val action = tinted(0xff101826, .32f)
        val bg = tinted(0xfffafaff, .08f)
        val raised = tinted(0xffdfe2ea, .16f)
        return dynamicLightColorScheme(ctx).copy(
            primary = action, onPrimary = Color.White, surfaceTint = action,
            secondaryContainer = tinted(0xffe0e4ef, .40f), onSecondaryContainer = action,
            background = bg, surface = bg,
            surfaceContainerLow = tinted(0xfff2f3f8, .12f),
            surfaceContainer = tinted(0xffeceef4, .12f),
            surfaceContainerHigh = raised, surfaceContainerHighest = raised,
            onSurface = Color(0xff191c21), onBackground = Color(0xff191c21),
            onSurfaceVariant = Color(0xff474c55)
        )
    }
    val fg = Color(0xfff2f3f6)
    val bg = if (oled) Rgb.BLACK else ctx.getColor(android.R.color.system_neutral1_900)
    val card = if (oled) 0xff17181a.toInt() else ctx.getColor(android.R.color.system_neutral2_800)
    val secondary = ctx.getColor(android.R.color.system_accent2_700)
    val bar = if (oled) 0xff101113.toInt() else tone(midpoint(bg, card), secondary, .10f)
    val raised = if (oled) Color(0xff27292d) else Color(tone(card, fg.toArgb(), .085f))
    val navFill = if (Build.VERSION.SDK_INT >= 34)
        ctx.getColor(android.R.color.system_secondary_container_dark) else secondary
    val navInk = if (Build.VERSION.SDK_INT >= 34)
        ctx.getColor(android.R.color.system_on_secondary_container_dark)
        else ctx.getColor(android.R.color.system_accent2_100)
    val forecast = ctx.getColor(android.R.color.system_accent1_800)
    return dynamicDarkColorScheme(ctx).copy(
        primary = Color(accent), onPrimary = Color(forecast), surfaceTint = Color(accent),
        primaryContainer = Color(tone(forecast, ink.toArgb(), .22f)),
        onPrimaryContainer = Color(ctx.getColor(android.R.color.system_accent1_100)),
        secondaryContainer = Color(navFill), onSecondaryContainer = Color(navInk),
        tertiaryContainer = Color(ctx.getColor(android.R.color.system_accent2_800)),
        onTertiaryContainer = Color(ctx.getColor(android.R.color.system_accent2_100)),
        background = Color(bg), surface = Color(bg),
        surfaceContainerLow = Color(bar), surfaceContainer = Color(card),
        surfaceContainerHigh = raised, surfaceContainerHighest = raised,
        onSurface = fg, onBackground = fg, onSurfaceVariant = Color(0xffc1c7ce)
    )
}
