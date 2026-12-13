package com.timermulti

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

// Ukuran gambar logo (area jam pasir saja) dan geometri dua ruang kaca, dalam piksel gambar asli.
private const val HG_W = 494f
private const val HG_H = 706f
private const val HG_CX = 246.5f
private const val HG_STREAM_TOP = 395f

// Baris (y, kiri, kanan) tiap 6 px.
private val HG_TOP = intArrayOf(
    106, 132, 361, 112, 132, 361, 118, 132, 361, 124, 132, 361, 130, 132, 361, 136, 133, 360,
    142, 133, 360, 148, 134, 359, 154, 135, 357, 160, 137, 356, 166, 139, 354, 172, 141, 352,
    178, 143, 349, 184, 147, 346, 190, 150, 343, 196, 154, 339, 202, 159, 334, 208, 164, 329,
    214, 169, 324, 220, 175, 318, 226, 180, 313, 232, 186, 307, 238, 191, 302, 244, 197, 296,
    250, 202, 291, 256, 207, 285, 262, 213, 280, 268, 218, 274, 274, 224, 269, 280, 229, 264,
    286, 233, 260, 292, 237, 256, 298, 241, 252, 304, 244, 249, 310, 246, 247
)
private val HG_BOT = intArrayOf(
    395, 246, 247, 401, 243, 249, 407, 240, 252, 413, 237, 256, 419, 233, 260, 425, 229, 264,
    431, 224, 269, 437, 218, 275, 443, 213, 280, 449, 207, 286, 455, 202, 291, 461, 196, 296,
    467, 191, 302, 473, 185, 307, 479, 180, 313, 485, 174, 318, 491, 169, 324, 497, 164, 329,
    503, 158, 334, 509, 154, 339, 515, 150, 343, 521, 147, 346, 527, 144, 349, 533, 141, 352,
    539, 139, 354, 545, 137, 356, 551, 135, 357, 557, 134, 359, 563, 133, 359, 569, 133, 360,
    575, 132, 361, 581, 132, 361, 587, 132, 361, 593, 132, 361, 598, 132, 361
)

// Tinggi permukaan pasir untuk fraksi pasir 0%, 5%, ..., 100% di tiap ruang.
private val TOP_LEVEL = floatArrayOf(
    310f, 261f, 244f, 231f, 220f, 210f, 202f, 194f, 186f, 179f, 172f,
    165f, 158f, 151f, 145f, 138f, 132f, 126f, 119f, 113f, 106f
)
private val BOT_LEVEL = floatArrayOf(
    598f, 592f, 586f, 579f, 573f, 566f, 560f, 553f, 547f, 540f, 533f,
    526f, 519f, 511f, 503f, 494f, 485f, 474f, 461f, 443f, 395f
)

private fun levelAt(tab: FloatArray, f: Float): Float {
    val p = f.coerceIn(0f, 1f) * (tab.size - 1)
    val i = p.toInt().coerceAtMost(tab.size - 2)
    return tab[i] + (tab[i + 1] - tab[i]) * (p - i)
}

/** Poligon satu ruang kaca; pad sedikit melebihi tepi supaya pasir bawaan gambar tertutup. */
private fun chamberPath(rows: IntArray, sx: Float, sy: Float, pad: Float): Path {
    val n = rows.size / 3
    val p = Path()
    fun y(i: Int): Float {
        val base = rows[i * 3] * sy
        return when (i) {
            0 -> base - pad
            n - 1 -> base + pad
            else -> base
        }
    }
    p.moveTo(rows[1] * sx - pad, y(0))
    for (i in 1 until n) p.lineTo(rows[i * 3 + 1] * sx - pad, y(i))
    for (i in n - 1 downTo 0) p.lineTo((rows[i * 3 + 2] + 1) * sx + pad, y(i))
    p.close()
    return p
}

private fun DrawScope.drawSand(
    topFrac: Float,
    flowing: Boolean,
    phase: Float,
    topPath: Path,
    botPath: Path,
    sx: Float,
    sy: Float
) {
    val w = size.width
    val h = size.height
    val brush = Brush.verticalGradient(
        listOf(Color(0xFFD9A3F0), Color(0xFF9F45E3)), startY = 0f, endY = h
    )
    val ty = levelAt(TOP_LEVEL, topFrac) * sy
    val by = levelAt(BOT_LEVEL, 1f - topFrac) * sy
    if (topFrac > 0.002f) {
        clipPath(topPath) { drawRect(brush, topLeft = Offset(0f, ty), size = Size(w, h - ty)) }
    }
    if (topFrac < 0.998f) {
        clipPath(botPath) { drawRect(brush, topLeft = Offset(0f, by), size = Size(w, h - by)) }
    }
    val y0 = HG_STREAM_TOP * sy
    if (flowing && topFrac > 0.002f && topFrac < 0.998f && by > y0 + 2f) {
        val u = w / 44f
        drawLine(
            color = Color(0xFFE2BFF5),
            start = Offset(HG_CX * sx, y0),
            end = Offset(HG_CX * sx, by),
            strokeWidth = (w * 0.025f).coerceAtLeast(2f),
            cap = StrokeCap.Butt,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f * u, 3f * u), phase * u)
        )
    }
}

/**
 * Jam pasir bergaya logo. Tinggi pasir = sisa waktu (fraction 1 = penuh di atas).
 * Saat timer baru dimulai, jam pasir berputar 180 derajat sekali lalu pasir mengalir.
 * Saat timer selesai, jam pasir terus berputar membalik sebagai tanda.
 *
 * Animasi hanya berjalan saat dibutuhkan (mengalir / selesai), supaya tidak membebani layar.
 */
@Composable
fun Hourglass(
    fraction: Float,
    state: TState,
    startedAt: Long,
    cardColor: Color,
    modifier: Modifier = Modifier
) {
    val image: ImageBitmap = ImageBitmap.imageResource(R.drawable.logo_hourglass)
    val fresh = remember { state == TState.RUNNING && System.currentTimeMillis() - startedAt < 4000L }
    val flip = remember { Animatable(if (fresh) 0f else 180f) }
    val ringAngle = remember { Animatable(0f) }
    val phase = remember { mutableFloatStateOf(0f) }
    var flipping by remember { mutableStateOf(fresh) }
    val ringing = state == TState.RINGING
    val flowing = state == TState.RUNNING && !flipping

    LaunchedEffect(Unit) {
        if (fresh) {
            flip.animateTo(180f, tween(950, easing = FastOutSlowInEasing))
            flipping = false
        }
    }
    LaunchedEffect(ringing) {
        if (ringing) {
            while (true) {
                ringAngle.snapTo(0f)
                ringAngle.animateTo(180f, tween(800, easing = FastOutSlowInEasing))
                delay(700)
                ringAngle.animateTo(360f, tween(800, easing = FastOutSlowInEasing))
                delay(300)
            }
        }
    }
    LaunchedEffect(flowing) {
        if (flowing) {
            while (true) {
                delay(40)
                phase.floatValue = (phase.floatValue + 0.6f) % 6f
            }
        }
    }

    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val sx = w / HG_W
        val sy = h / HG_H
        val pad = 1.5f * sx
        val topPath = chamberPath(HG_TOP, sx, sy, pad)
        val botPath = chamberPath(HG_BOT, sx, sy, pad)
        val pivot = Offset(w / 2f, h / 2f)
        val rotation = if (ringing) ringAngle.value else flip.value

        rotate(rotation, pivot) {
            drawImage(
                image,
                dstSize = IntSize(w.roundToInt(), h.roundToInt()),
                filterQuality = FilterQuality.High
            )
            // tutup pasir bawaan gambar dengan warna kartu, lalu gambar pasir yang bergerak
            drawPath(topPath, cardColor)
            drawPath(botPath, cardColor)
            if (flipping || ringing) drawSand(0f, false, 0f, topPath, botPath, sx, sy)
        }
        if (!flipping && !ringing) {
            drawSand(
                fraction.coerceIn(0f, 1f),
                flowing,
                if (flowing) phase.floatValue else 0f,
                topPath, botPath, sx, sy
            )
        }
    }
}
