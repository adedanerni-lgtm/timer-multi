package com.timermulti

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

object TimerStore {
    private var app: Context? = null
    private lateinit var prefs: SharedPreferences

    private val _timers = MutableStateFlow<List<TimerItem>>(emptyList())
    val timers: StateFlow<List<TimerItem>> get() = _timers

    private val _presets = MutableStateFlow<List<Preset>>(emptyList())
    val presets: StateFlow<List<Preset>> get() = _presets

    private val _settings = MutableStateFlow(AppSettings())
    val settings: StateFlow<AppSettings> get() = _settings

    @Volatile
    private var quiet = false

    @Synchronized
    fun init(ctx: Context) {
        if (app != null) return
        app = ctx.applicationContext
        prefs = app!!.getSharedPreferences("timer_multi", Context.MODE_PRIVATE)
        _timers.value = readTimers()
        _presets.value = readPresets()
        _settings.value = AppSettings(
            prefs.getInt("ring_seconds", 300),
            prefs.getBoolean("vibrate", true)
        )
    }

    private val ctx: Context get() = app!!

    // ---------- persistence ----------
    private fun readTimers(): List<TimerItem> = try {
        val arr = JSONArray(prefs.getString("timers", "[]"))
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            TimerItem(
                o.getLong("id"), o.getString("label"), o.getLong("total"),
                TState.valueOf(o.getString("state")), o.getLong("endAt"),
                o.getLong("rem"), o.getBoolean("clock")
            )
        }
    } catch (e: Exception) {
        emptyList()
    }

    /** Membaca daftar timer favorit; format lama (hanya angka durasi) otomatis diubah. */
    private fun readPresets(): List<Preset> = try {
        if (!prefs.contains("presets")) {
            listOf(
                Preset(1L, 3 * 3600_000L, DEFAULT_NAME),
                Preset(2L, 25 * 60_000L, DEFAULT_NAME),
                Preset(3L, 9 * 60_000L, DEFAULT_NAME)
            )
        } else {
            val arr = JSONArray(prefs.getString("presets", "[]"))
            (0 until arr.length()).map { i ->
                val o = arr.opt(i)
                if (o is JSONObject) {
                    Preset(o.getLong("id"), o.getLong("ms"), o.optString("name", DEFAULT_NAME).ifBlank { DEFAULT_NAME })
                } else {
                    Preset(System.currentTimeMillis() + i, arr.getLong(i), DEFAULT_NAME)
                }
            }
        }
    } catch (e: Exception) {
        emptyList()
    }

    @Synchronized
    private fun setTimers(list: List<TimerItem>) {
        _timers.value = list
        val arr = JSONArray()
        list.forEach {
            arr.put(
                JSONObject()
                    .put("id", it.id).put("label", it.label).put("total", it.totalMs)
                    .put("state", it.state.name).put("endAt", it.endAt)
                    .put("rem", it.remainingMs).put("clock", it.untilClock)
            )
        }
        prefs.edit().putString("timers", arr.toString()).apply()
    }

    private fun setPresets(list: List<Preset>) {
        _presets.value = list
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().put("id", it.id).put("ms", it.ms).put("name", it.name))
        }
        prefs.edit().putString("presets", arr.toString()).apply()
    }

    fun setSettings(s: AppSettings) {
        _settings.value = s
        prefs.edit().putInt("ring_seconds", s.ringSeconds).putBoolean("vibrate", s.vibrate).apply()
    }

    // ---------- presets ----------
    fun addPreset(ms: Long, name: String) {
        if (ms <= 0) return
        val n = name.trim().ifBlank { DEFAULT_NAME }
        if (_presets.value.any { it.ms == ms && it.name == n }) return
        setPresets(_presets.value + Preset(System.currentTimeMillis(), ms, n))
    }

    fun updatePreset(id: Long, ms: Long, name: String) {
        if (ms <= 0) return
        val n = name.trim().ifBlank { DEFAULT_NAME }
        setPresets(_presets.value.map { if (it.id == id) it.copy(ms = ms, name = n) else it })
    }

    fun removePresets(ids: Set<Long>) {
        setPresets(_presets.value.filterNot { it.id in ids })
    }

    // ---------- timers ----------
    private fun find(id: Long) = _timers.value.firstOrNull { it.id == id }

    private fun replace(t: TimerItem) {
        setTimers(_timers.value.map { if (it.id == t.id) t else it })
    }

    @Synchronized
    fun start(totalMs: Long, label: String, clock: Boolean) {
        if (totalMs <= 0) return
        val now = System.currentTimeMillis()
        val t = TimerItem(now, label, totalMs, TState.RUNNING, now + totalMs, 0L, clock)
        setTimers(_timers.value + t)
        schedule(t)
        poke()
    }

    @Synchronized
    fun rename(id: Long, name: String) {
        val t = find(id) ?: return
        replace(t.copy(label = name.trim().ifBlank { DEFAULT_NAME }))
        poke()
    }

    @Synchronized
    fun pause(id: Long) {
        val t = find(id) ?: return
        if (t.state != TState.RUNNING) return
        cancelAlarm(id)
        val rem = maxOf(0L, t.endAt - System.currentTimeMillis())
        replace(t.copy(state = TState.PAUSED, remainingMs = rem))
        poke()
    }

    @Synchronized
    fun resume(id: Long) {
        val t = find(id) ?: return
        if (t.state != TState.PAUSED) return
        val n = t.copy(state = TState.RUNNING, endAt = System.currentTimeMillis() + t.remainingMs)
        replace(n)
        schedule(n)
        poke()
    }

    @Synchronized
    fun cancel(id: Long) {
        cancelAlarm(id)
        setTimers(_timers.value.filterNot { it.id == id })
        poke()
    }

    @Synchronized
    fun markRinging(id: Long) {
        val t = find(id) ?: return
        if (t.state == TState.RINGING) return
        cancelAlarm(id)
        replace(t.copy(state = TState.RINGING, remainingMs = 0L))
    }

    @Synchronized
    fun dismissRinging() {
        setTimers(_timers.value.filter { it.state != TState.RINGING })
        poke()
    }

    @Synchronized
    fun rescheduleAll() {
        val now = System.currentTimeMillis()
        _timers.value.filter { it.state == TState.RUNNING }.forEach {
            if (it.endAt <= now) markRinging(it.id) else schedule(it)
        }
    }

    fun <T> quietly(block: () -> T): T {
        quiet = true
        try {
            return block()
        } finally {
            quiet = false
        }
    }

    /** Pastikan service hidup selama ada timer; matikan kalau kosong. */
    fun poke() {
        if (quiet) return
        val c = app ?: return
        val i = Intent(c, TimerService::class.java).setAction(ACTION_SYNC)
        if (_timers.value.isNotEmpty()) {
            try {
                ContextCompat.startForegroundService(c, i)
            } catch (e: Exception) {
            }
        } else {
            c.stopService(i)
        }
    }

    // ---------- alarm ----------
    private fun alarmPi(id: Long): PendingIntent {
        val i = Intent(ctx, AlarmReceiver::class.java).setAction(ACTION_FIRE).putExtra(EXTRA_ID, id)
        return PendingIntent.getBroadcast(
            ctx, (id % 1_000_000_007L).toInt(), i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun schedule(t: TimerItem) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val show = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        try {
            am.setAlarmClock(AlarmManager.AlarmClockInfo(t.endAt, show), alarmPi(t.id))
        } catch (e: Exception) {
        }
    }

    private fun cancelAlarm(id: Long) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(alarmPi(id))
    }
}
