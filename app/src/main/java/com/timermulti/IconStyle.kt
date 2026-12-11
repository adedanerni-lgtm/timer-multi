package com.timermulti

import android.content.Context

/** Gaya ikon sisa waktu di status bar: A = kotak putih, B = kapsul berbingkai. */
object IconStyle {
    const val BOX = 0
    const val CAPSULE = 1

    fun get(ctx: Context): Int =
        ctx.getSharedPreferences("timer_multi", Context.MODE_PRIVATE).getInt("icon_style", BOX)

    fun set(ctx: Context, value: Int) {
        ctx.getSharedPreferences("timer_multi", Context.MODE_PRIVATE)
            .edit().putInt("icon_style", value).apply()
    }
}
