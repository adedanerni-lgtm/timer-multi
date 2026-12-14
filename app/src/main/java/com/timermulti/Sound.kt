package com.timermulti

import android.content.Context
import android.media.RingtoneManager
import android.net.Uri
import android.provider.OpenableColumns

/** Pilihan suara alarm: bawaan, suara dari HP (pemilih sistem), atau file dari memori HP. */
object SoundPrefs {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("timer_multi", Context.MODE_PRIVATE)

    fun uri(ctx: Context): Uri? = prefs(ctx).getString("sound_uri", null)?.let { Uri.parse(it) }

    fun title(ctx: Context): String = prefs(ctx).getString("sound_title", null) ?: "Bawaan alarm HP"

    fun set(ctx: Context, uri: Uri, title: String) {
        prefs(ctx).edit().putString("sound_uri", uri.toString()).putString("sound_title", title).apply()
    }

    fun clear(ctx: Context) {
        prefs(ctx).edit().remove("sound_uri").remove("sound_title").apply()
    }

    /** Nama file untuk suara yang dipilih dari memori. */
    fun displayName(ctx: Context, uri: Uri): String = try {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        } ?: "File suara"
    } catch (e: Exception) {
        "File suara"
    }

    /** Judul suara dari daftar suara HP. */
    fun ringtoneTitle(ctx: Context, uri: Uri): String = try {
        RingtoneManager.getRingtone(ctx, uri)?.getTitle(ctx) ?: "Suara HP"
    } catch (e: Exception) {
        "Suara HP"
    }
}
