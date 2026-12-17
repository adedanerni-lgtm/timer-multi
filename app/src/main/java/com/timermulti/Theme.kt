package com.timermulti

import android.content.Context
import android.content.res.Configuration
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
 * Satu set tampilan = bentuk (kapsul / lingkar) + warna (gelap / terang).
 * Semua warna aplikasi diambil dari sini, jadi menambah gaya baru cukup dengan membuat
 * palet atau bentuk baru.
 */
@Immutable
data class UiTheme(
    val id: Int,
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
    val ringInner: Color,
    val bannerBg: Color,
    val bannerFg: Color,
    val chip: Color,
    val dialogText: Color
) {
    val accent: Color get() = lerp(accentA, accentB, 0.5f)
    val accentBrush: Brush get() = Brush.horizontalGradient(listOf(accentA, accentB))
}

/** Palet gelap (dari gambar pertama). */
val PaletteDark = UiTheme(
    id = 0,
    dark = true,
    ring = false,
    bgBase = Color(0xFF0F0E1E),
    bgGlow = Color(0xFF2E1B63),
    onBg = Color(0xFFFFFFFF),
    secondary = Color(0xFFA59CC0),
    cardBg = Color(0xFF1F1D31),
    cardBorder = Color(0x26FFFFFF),
    shadow = false,
    accentA = Color(0xFF8250EF),
    accentB = Color(0xFF9B63F7),
    segBg = Color(0xFF25213A),
    segBorder = Color(0x1FFFFFFF),
    resetFg = Color(0xFFE58FA3),
    resetBg = Color(0xFF39294A),
    resetBorder = Color(0x59E58FA3),
    hiBg = Color(0xFF262535),
    hiBorder = Color(0x3DFFFFFF),
    ringInner = Color(0xFF1B1930),
    bannerBg = Color(0xFF2A1F5E),
    bannerFg = Color(0xFFCDB8FF),
    chip = Color(0xFF2E2C41),
    dialogText = Color(0xFFD5CFE8)
)

/** Palet terang (dari gambar kedua). */
val PaletteLight = UiTheme(
    id = 1,
    dark = false,
    ring = true,
    bgBase = Color(0xFFF8F9FD),
    bgGlow = null,
    onBg = Color(0xFF1C1B3D),
    secondary = Color(0xFF7C7B99),
    cardBg = Color(0xFFFFFFFF),
    cardBorder = Color(0xFFE4E1F5),
    shadow = true,
    accentA = Color(0xFF6065EF),
    accentB = Color(0xFF7E57EA),
    segBg = Color(0xFFECEFF6),
    segBorder = Color(0x00000000),
    resetFg = Color(0xFF5C5B7A),
    resetBg = Color(0xFFFFFFFF),
    resetBorder = Color(0xFFCFD0DD),
    hiBg = Color(0xFFECEFF6),
    hiBorder = Color(0xFFD8DAEE),
    ringInner = Color(0xFFF8F9FD),
    bannerBg = Color(0xFFE9E5FF),
    bannerFg = Color(0xFF5B3FD0),
    chip = Color(0xFFEEF0F8),
    dialogText = Color(0xFF4A4970)
)

const val LAYOUT_CAPSULE = 0
const val LAYOUT_RING = 1

const val MODE_DARK = 0
const val MODE_LIGHT = 1
const val MODE_SYSTEM = 2

/** Menyusun tampilan dari bentuk dan mode warna yang dipilih. */
fun buildTheme(layout: Int, dark: Boolean): UiTheme {
    val base = if (dark) PaletteDark else PaletteLight
    return base.copy(
        id = layout * 2 + (if (dark) 0 else 1),
        ring = layout == LAYOUT_RING
    )
}

val LocalUi = staticCompositionLocalOf { PaletteDark }

object UiPrefs {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("timer_multi", Context.MODE_PRIVATE)

    // Pengaturan lama "ui_theme": 0 = gelap kapsul, 1 = terang lingkar. Dipakai sebagai nilai awal.
    private fun legacy(ctx: Context): Int = prefs(ctx).getInt("ui_theme", 0)

    fun layout(ctx: Context): Int =
        prefs(ctx).getInt("ui_layout", if (legacy(ctx) == 1) LAYOUT_RING else LAYOUT_CAPSULE)

    fun mode(ctx: Context): Int =
        prefs(ctx).getInt("ui_mode", if (legacy(ctx) == 1) MODE_LIGHT else MODE_DARK)

    fun setLayout(ctx: Context, v: Int) {
        prefs(ctx).edit().putInt("ui_layout", v).apply()
    }

    fun setMode(ctx: Context, v: Int) {
        prefs(ctx).edit().putInt("ui_mode", v).apply()
    }
}

fun systemIsDark(ctx: Context): Boolean =
    (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

fun resolveDark(ctx: Context, mode: Int): Boolean = when (mode) {
    MODE_DARK -> true
    MODE_LIGHT -> false
    else -> systemIsDark(ctx)
}

fun currentTheme(ctx: Context): UiTheme =
    buildTheme(UiPrefs.layout(ctx), resolveDark(ctx, UiPrefs.mode(ctx)))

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

/** Kartu: latar, garis tepi, dan bayangan lembut untuk warna terang. */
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
