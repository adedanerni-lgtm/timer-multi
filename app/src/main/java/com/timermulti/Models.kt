package com.timermulti

import java.util.Calendar

const val ACTION_SYNC = "com.timermulti.SYNC"
const val ACTION_FIRE = "com.timermulti.FIRE"
const val ACTION_PAUSE = "com.timermulti.PAUSE"
const val ACTION_RESUME = "com.timermulti.RESUME"
const val ACTION_CANCEL = "com.timermulti.CANCEL"
const val ACTION_STOP_RING = "com.timermulti.STOP_RING"
const val EXTRA_ID = "timer_id"

enum class TState { RUNNING, PAUSED, RINGING }

data class TimerItem(
    val id: Long,
    val label: String,
    val totalMs: Long,
    val state: TState,
    val endAt: Long,
    val remainingMs: Long,
    val untilClock: Boolean
) {
    fun remaining(now: Long): Long = when (state) {
        TState.RUNNING -> maxOf(0L, endAt - now)
        TState.PAUSED -> remainingMs
        TState.RINGING -> 0L
    }
}

data class AppSettings(val ringSeconds: Int = 300, val vibrate: Boolean = true)

/** 22.07.55 */
fun fmtClock(ms: Long): String {
    val t = (ms + 999) / 1000
    return "%02d.%02d.%02d".format(t / 3600, (t % 3600) / 60, t % 60)
}

/** Teks pendek untuk chip status bar: 22 j / 5 m / 40 d */
fun fmtShort(ms: Long): String {
    val t = (ms + 999) / 1000
    return when {
        t >= 3600 -> "${t / 3600} j"
        t >= 60 -> "${t / 60} m"
        else -> "$t d"
    }
}

fun fmtHuman(ms: Long): String {
    val t = (ms + 999) / 1000
    val h = t / 3600
    val m = (t % 3600) / 60
    val s = t % 60
    return if (h > 0) "$h j $m m" else if (m > 0) "$m m $s d" else "$s d"
}

/** Kejadian berikutnya dari jam:menit (hari ini, atau besok kalau sudah lewat). */
fun nextOccurrence(hour: Int, minute: Int, now: Long = System.currentTimeMillis()): Long {
    val c = Calendar.getInstance().apply {
        timeInMillis = now
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    if (c.timeInMillis <= now) c.add(Calendar.DAY_OF_YEAR, 1)
    return c.timeInMillis
}
