package com.timermulti

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface

/** Pengaturan dan penggambar ikon sisa waktu di status bar. */
object IconStyle {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("timer_multi", Context.MODE_PRIVATE)

    /** Tampilkan huruf satuan (j, m, d) di samping angka. */
    fun showUnit(ctx: Context): Boolean = prefs(ctx).getBoolean("icon_unit", true)
    fun setShowUnit(ctx: Context, v: Boolean) = prefs(ctx).edit().putBoolean("icon_unit", v).apply()

    /** Ukuran teks dalam persen dari kotak ikon (50..100). */
    fun scale(ctx: Context): Int = prefs(ctx).getInt("icon_scale", 100).coerceIn(50, 100)
    fun setScale(ctx: Context, v: Int) = prefs(ctx).edit().putInt("icon_scale", v.coerceIn(50, 100)).apply()

    /**
     * Menggambar teks putih di bitmap persegi 96 px. Teks diregangkan sampai memenuhi kotak
     * (dikali persen ukuran), karena ukuran ikon status bar ditentukan sistem.
     */
    fun render(text: String, scalePercent: Int): Bitmap {
        val size = 96
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
            textSize = 100f
        }
        val r = Rect()
        p.getTextBounds(text, 0, text.length, r)
        if (r.width() > 0 && r.height() > 0) {
            val k = scalePercent.coerceIn(50, 100) / 100f
            val box = (size - 1f) * k
            val sx = box / r.width()
            val sy = minOf(box / r.height(), sx * 1.7f)
            c.save()
            c.translate(size / 2f, size / 2f)
            c.scale(sx, sy)
            c.drawText(text, -(r.left + r.width() / 2f), -(r.top + r.height() / 2f), p)
            c.restore()
        }
        return bmp
    }
}
