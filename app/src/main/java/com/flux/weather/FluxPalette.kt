package com.flux.weather

import android.os.Build
import androidx.compose.material3.*
import androidx.compose.ui.graphics.Color

// Notes uses the wallpaper accent on both containers, with ink for text.
internal val ink=Color(0xff1c1c1e)
private val panel=Color(0xff292b2e)
internal fun fluxPalette(context:android.content.Context,dark:Boolean,oled:Boolean,dynamic:Boolean):ColorScheme {
    val system=dynamic && Build.VERSION.SDK_INT>=31
    val base=when{
        system->filesPalette(context,dark,oled)
        dark->darkColorScheme(
            primary=if(dynamic)Color(0xffbbd1ff) else Color(0xffc1cad6),
            tertiaryContainer=Color(0xff444647),onTertiaryContainer=Color(0xfff1f1f0))
        else->lightColorScheme(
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
    if(!dark)return base
    val accent=if(system && Build.VERSION.SDK_INT>=31)dynamicDarkColorScheme(context).primary else base.primary
    return base.copy(
        primary=accent,onPrimary=ink,
        primaryContainer=accent,onPrimaryContainer=ink,
        secondaryContainer=accent,onSecondaryContainer=ink,
        background=if(oled)Color.Black else ink,
        surface=if(oled)Color.Black else panel,
        surfaceContainerLow=if(oled)Color(0xff0e0f10) else ink,
        surfaceContainer=if(oled)Color(0xff161718) else panel,
        surfaceContainerHigh=if(oled)Color(0xff202224) else Color(0xff3c3e41),
        onSurface=Color.White,onSurfaceVariant=Color(0xffc0c4ca))
}

// Flux Files provides the light, OLED and other wallpaper-derived roles.
@androidx.annotation.RequiresApi(31)
private fun filesPalette(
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
        dark -> Color(ctx.getColor(android.R.color.system_neutral2_800))
        else -> Color(ctx.getColor(android.R.color.system_neutral2_100))
    }
    val nav = if (amoled) Color(0xFF0E0F10) else Color(
        android.graphics.Color.rgb(
            (android.graphics.Color.red(ctx.getColor(if (dark) android.R.color.system_neutral1_900 else android.R.color.system_neutral1_10)) +
                android.graphics.Color.red(ctx.getColor(if (dark) android.R.color.system_neutral2_800 else android.R.color.system_neutral2_100))) / 2,
            (android.graphics.Color.green(ctx.getColor(if (dark) android.R.color.system_neutral1_900 else android.R.color.system_neutral1_10)) +
                android.graphics.Color.green(ctx.getColor(if (dark) android.R.color.system_neutral2_800 else android.R.color.system_neutral2_100))) / 2,
            (android.graphics.Color.blue(ctx.getColor(if (dark) android.R.color.system_neutral1_900 else android.R.color.system_neutral1_10)) +
                android.graphics.Color.blue(ctx.getColor(if (dark) android.R.color.system_neutral2_800 else android.R.color.system_neutral2_100))) / 2,
        )
    )
    return base.copy(
        primary = tone(android.R.color.system_accent1_200, android.R.color.system_accent1_600),
        onPrimary = tone(android.R.color.system_accent1_800, android.R.color.system_accent1_0),
        primaryContainer = tone(android.R.color.system_accent3_800, android.R.color.system_accent3_100),
        onPrimaryContainer = tone(android.R.color.system_accent3_100, android.R.color.system_accent3_900),
        secondaryContainer = if (Build.VERSION.SDK_INT >= 34) {
            tone(android.R.color.system_secondary_container_dark, android.R.color.system_secondary_container_light)
        } else {
            tone(android.R.color.system_accent2_700, android.R.color.system_accent2_100)
        },
        onSecondaryContainer = if (Build.VERSION.SDK_INT >= 34) {
            tone(android.R.color.system_on_secondary_container_dark, android.R.color.system_on_secondary_container_light)
        } else {
            tone(android.R.color.system_accent2_100, android.R.color.system_accent2_900)
        },
        background = bg,
        surface = bg,
        surfaceContainerLow = nav,
        surfaceContainer = card,
        surfaceContainerHigh = tone(android.R.color.system_neutral2_700, android.R.color.system_neutral2_200),
        surfaceContainerHighest = tone(android.R.color.system_neutral2_700, android.R.color.system_neutral2_200),
        onSurface = if (dark) Color(0xFFF2F3F6) else Color(0xFF16191D),
        onSurfaceVariant = if (dark) Color(0xFFC1C7CE) else Color(0xFF464B54),
    )
}

