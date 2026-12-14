package com.timermulti

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Satu set gaya tampilan. Semua warna aplikasi diambil dari sini, jadi menambah gaya baru
 * cukup dengan membuat satu UiTheme lagi dan memasukkannya ke ALL_THEMES.
 */
@Immutable
data class UiTheme(
    val id: Int,
    val name: String,
    val desc: String,
    val dark: Boolean,
    /** true: roda di dalam lingkaran bercincin; false: roda dengan sorotan kapsul. */
    val ring: Boolean,
    val bgBase: Color,
    val bgGlow: Color?,
    val onBg: Color,
    val secondary: Color,
    val cardBg: Color,
    val cardBorder: Color,
    val shadow: Boolean,
    val accentA: Color,
    val accentB: Color,
    val segBg: Color,
    val segBorder: Color,
    val resetFg: Color,
    val resetBg: Color,
    val resetBorder: Color,
    val hiBg: Color,
    val hiBorder: Color,
    val bannerBg: Color,
    val bannerFg: Color,
    val chip: Color,
    val dialogText: Color
) {
    val accent: Color get() = lerp(accentA, accentB, 0.5f)
    val accentBrush: Brush get() = Brush.horizontalGradient(listOf(accentA, accentB))
}

/** Gaya 1: gelap kaca (gambar pertama). */
val ThemeDark = UiTheme(
    id = 0,
    name = "Gelap kaca",
    desc = "Latar ungu gelap, sorotan kapsul di roda",
    dark = true,
    ring = false,
    bgBase = Color(0xFF0D0A1B),
    bgGlow = Color(0xFF2E1B63),
    onBg = Color(0xFFFFFFFF),
    secondary = Color(0xFFA59CC0),
    cardBg = Color(0xFF1A1530),
    cardBorder = Color(0x24FFFFFF),
    shadow = false,
    accentA = Color(0xFF7B52F0),
    accentB = Color(0xFFA66CFF),
    segBg = Color(0xFF1A1530),
    segBorder = Color(0x1FFFFFFF),
    resetFg = Color(0xFFE8909F),
    resetBg = Color(0xFF2A1D2E),
    resetBorder = Color(0x59E8909F),
    hiBg = Color(0x14FFFFFF),
    hiBorder = Color(0x38FFFFFF),
    bannerBg = Color(0xFF2A1F5E),
    bannerFg = Color(0xFFCDB8FF),
    chip = Color(0xFF2A2342),
    dialogText = Color(0xFFD5CFE8)
)

/** Gaya 2: terang dengan cincin (gambar kedua). */
val ThemeLight = UiTheme(
    id = 1,
    name = "Terang lingkar",
    desc = "Latar putih, roda di dalam cincin",
    dark = false,
    ring = true,
    bgBase = Color(0xFFF5F6FB),
    bgGlow = null,
    onBg = Color(0xFF1C1B3D),
    secondary = Color(0xFF7C7B99),
    cardBg = Color(0xFFFFFFFF),
    cardBorder = Color(0xFFE4E1F5),
    shadow = true,
    accentA = Color(0xFF5B6BEE),
    accentB = Color(0xFF8A52E8),
    segBg = Color(0xFFECEEF7),
    segBorder = Color(0x00000000),
    resetFg = Color(0xFF5C5B7A),
    resetBg = Color(0xFFFFFFFF),
    resetBorder = Color(0xFFCFCDE3),
    hiBg = Color(0x00000000),
    hiBorder = Color(0x00000000),
    bannerBg = Color(0xFFE9E5FF),
    bannerFg = Color(0xFF5B3FD0),
    chip = Color(0xFFEEF0F8),
    dialogText = Color(0xFF4A4970)
)

val ALL_THEMES = listOf(ThemeDark, ThemeLight)

fun themeById(id: Int): UiTheme = ALL_THEMES.firstOrNull { it.id == id } ?: ThemeDark

val LocalUi = staticCompositionLocalOf { ThemeDark }

object UiPrefs {
    fun get(ctx: Context): Int =
        ctx.getSharedPreferences("timer_multi", Context.MODE_PRIVATE).getInt("ui_theme", 0)

    fun set(ctx: Context, id: Int) {
        ctx.getSharedPreferences("timer_multi", Context.MODE_PRIVATE).edit().putInt("ui_theme", id).apply()
    }
}

fun schemeFor(ui: UiTheme): ColorScheme =
    if (ui.dark) {
        darkColorScheme(
            primary = ui.accent,
            onPrimary = Color.White,
            background = ui.bgBase,
            surface = ui.cardBg,
            surfaceTint = Color.Transparent,
            onSurface = ui.onBg,
            onSurfaceVariant = ui.dialogText,
            surfaceVariant = ui.chip,
            outline = ui.secondary,
            outlineVariant = ui.cardBorder
        )
    } else {
        lightColorScheme(
            primary = ui.accent,
            onPrimary = Color.White,
            background = ui.bgBase,
            surface = ui.cardBg,
            surfaceTint = Color.Transparent,
            onSurface = ui.onBg,
            onSurfaceVariant = ui.dialogText,
            surfaceVariant = ui.chip,
            outline = Color(0xFF8C8AA8),
            outlineVariant = ui.cardBorder
        )
    }

/** Kartu: latar, garis tepi, dan bayangan lembut untuk gaya terang. */
fun Modifier.card(ui: UiTheme, radius: Dp = 18.dp): Modifier {
    val shape = RoundedCornerShape(radius)
    return this
        .then(
            if (ui.shadow) {
                Modifier.shadow(5.dp, shape, clip = false, ambientColor = Color(0x226B5CE7), spotColor = Color(0x226B5CE7))
            } else {
                Modifier
            }
        )
        .clip(shape)
        .background(ui.cardBg)
        .border(1.dp, ui.cardBorder, shape)
}

/** 02:24:51 */
fun fmtColon(ms: Long): String {
    val t = (ms + 999) / 1000
    return "%02d:%02d:%02d".format(t / 3600, (t % 3600) / 60, t % 60)
}
