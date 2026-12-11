package com.timermulti

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.graphics.drawable.IconCompat

private const val CH_RUN = "timer_run_top"
private const val CH_RING = "timer_ring"
private const val NOTIF_ID = 1

class TimerService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var ringing = false
    private var flip = false
    private var lastIconKey = ""
    private var lastIcon: IconCompat? = null

    private val tick = Runnable { refresh() }
    private val autoStop = Runnable {
        TimerStore.quietly { TimerStore.dismissRinging() }
        refresh()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        TimerStore.init(this)
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.deleteNotificationChannel("timer_run")
        nm.createNotificationChannel(
            NotificationChannel(CH_RUN, "Timer berjalan", NotificationManager.IMPORTANCE_DEFAULT).apply {
                setSound(null, null)
                enableVibration(false)
                enableLights(false)
                setShowBadge(false)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_RING, "Timer selesai", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null)
                enableVibration(false)
            }
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        TimerStore.init(this)
        val id = intent?.getLongExtra(EXTRA_ID, -1L) ?: -1L
        TimerStore.quietly {
            when (intent?.action) {
                ACTION_FIRE -> TimerStore.markRinging(id)
                ACTION_PAUSE -> TimerStore.pause(id)
                ACTION_RESUME -> TimerStore.resume(id)
                ACTION_CANCEL -> TimerStore.cancel(id)
                ACTION_STOP_RING -> TimerStore.dismissRinging()
            }
        }
        refresh()
        return START_STICKY
    }

    private fun refresh() {
        handler.removeCallbacks(tick)
        val now = System.currentTimeMillis()
        TimerStore.quietly {
            TimerStore.timers.value
                .filter { it.state == TState.RUNNING && it.endAt <= now }
                .forEach { TimerStore.markRinging(it.id) }
        }
        val list = TimerStore.timers.value
        val ringingList = list.filter { it.state == TState.RINGING }
        val active = list.filter { it.state != TState.RINGING }

        setRinging(ringingList.isNotEmpty())

        val notif: Notification = when {
            ringingList.isNotEmpty() -> ringNotification(ringingList)
            active.isNotEmpty() -> runNotification(active, now)
            else -> placeholder()
        }
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notif)
        }

        if (ringingList.isEmpty() && active.isEmpty()) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
        handler.postDelayed(tick, 1000)
    }

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        this, 0,
        Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun svc(action: String, id: Long): PendingIntent = PendingIntent.getForegroundService(
        this, action.hashCode() + id.toInt(),
        Intent(this, TimerService::class.java).setAction(action).putExtra(EXTRA_ID, id),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun placeholder(): Notification =
        NotificationCompat.Builder(this, CH_RUN)
            .setSmallIcon(R.drawable.ic_hourglass_a)
            .setContentTitle("Timer")
            .build()

    /**
     * Ikon status bar berisi jumlah jam, mis. "22j".
     * Gaya A: kotak putih dengan angka berlubang. Gaya B: kapsul berbingkai dengan angka putih.
     * Huruf tidak diregangkan; ukurannya hanya diperkecil bila terlalu lebar.
     */
    private fun hourIcon(hours: Long, style: Int): IconCompat {
        val key = "$style:$hours"
        if (key == lastIconKey) lastIcon?.let { return it }

        val size = 96
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val face = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        val num = hours.toString()
        val unit = "j"
        val gap = 3f

        val pNum = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face; textSize = 56f }
        val pUnit = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face; textSize = 34f }
        val avail = 70f
        val total = pNum.measureText(num) + gap + pUnit.measureText(unit)
        if (total > avail) {
            val k = avail / total
            pNum.textSize *= k
            pUnit.textSize *= k
        }
        val tw = pNum.measureText(num) + gap + pUnit.measureText(unit)
        val x0 = (size - tw) / 2f
        val nb = Rect()
        pNum.getTextBounds(num, 0, num.length, nb)
        val baseline = size / 2f + nb.height() / 2f

        val shape = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        if (style == IconStyle.CAPSULE) {
            shape.style = Paint.Style.STROKE
            shape.strokeWidth = 6f
            c.drawRoundRect(RectF(7f, 17f, 89f, 79f), 20f, 20f, shape)
            pNum.color = Color.WHITE
            pUnit.color = Color.WHITE
        } else {
            shape.style = Paint.Style.FILL
            c.drawRoundRect(RectF(4f, 14f, 92f, 82f), 22f, 22f, shape)
            val clear = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
            pNum.xfermode = clear
            pUnit.xfermode = clear
        }
        c.drawText(num, x0, baseline, pNum)
        c.drawText(unit, x0 + pNum.measureText(num) + gap, baseline, pUnit)

        val icon = IconCompat.createWithBitmap(bmp)
        lastIconKey = key
        lastIcon = icon
        return icon
    }

    private fun customView(time: String, sub: String, running: Boolean, id: Long): RemoteViews {
        val rv = RemoteViews(packageName, R.layout.notif_timer)
        rv.setTextViewText(R.id.nt_time, time)
        rv.setTextViewText(R.id.nt_sub, sub)
        rv.setImageViewResource(R.id.nt_toggle, if (running) R.drawable.ic_pause else R.drawable.ic_play)
        rv.setOnClickPendingIntent(R.id.nt_cancel, svc(ACTION_CANCEL, id))
        rv.setOnClickPendingIntent(R.id.nt_toggle, svc(if (running) ACTION_PAUSE else ACTION_RESUME, id))
        return rv
    }

    private fun runNotification(active: List<TimerItem>, now: Long): Notification {
        val running = active.filter { it.state == TState.RUNNING }
        val primary = running.minByOrNull { it.endAt } ?: active.first()
        val rem = primary.remaining(now)
        val isRunning = primary.state == TState.RUNNING
        val promo = Build.VERSION.SDK_INT >= 36 && Promo.canPost(this) != false
        val sub = if (active.size > 1) "${active.size} timer aktif" else ""
        val statusText = if (isRunning) "Timer berjalan..." else "Timer dijeda"

        val b = NotificationCompat.Builder(this, CH_RUN)
            .setContentTitle(fmtClock(rem))
            .setContentText(statusText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openApp())
        if (sub.isNotEmpty()) b.setSubText(sub)

        if (promo) {
            if (isRunning) flip = !flip
            b.setSmallIcon(if (isRunning && flip) R.drawable.ic_hourglass_b else R.drawable.ic_hourglass_a)
                .setColor(0xFFB026FF.toInt())
                .addAction(0, "Batal", svc(ACTION_CANCEL, primary.id))
                .addAction(
                    0, if (isRunning) "Jeda" else "Lanjut",
                    svc(if (isRunning) ACTION_PAUSE else ACTION_RESUME, primary.id)
                )
            b.addExtras(android.os.Bundle().apply {
                putBoolean("android.requestPromotedOngoing", true)
                putString("android.shortCriticalText", fmtShort(rem))
            })
        } else {
            // Hanya jam yang ditampilkan (dibulatkan ke bawah, seperti "6 j" di Jam bawaan).
            // Di bawah 1 jam atau saat dijeda: ikon jam pasir.
            val hours = rem / 3_600_000L
            val icon: IconCompat = when {
                !isRunning -> IconCompat.createWithResource(this, R.drawable.ic_hourglass_a)
                hours >= 1 -> hourIcon(minOf(hours, 99L), IconStyle.get(this))
                else -> {
                    flip = !flip
                    IconCompat.createWithResource(this, if (flip) R.drawable.ic_hourglass_b else R.drawable.ic_hourglass_a)
                }
            }
            b.setSmallIcon(icon)
            b.setStyle(NotificationCompat.DecoratedCustomViewStyle())
                .setCustomContentView(customView(fmtClock(rem), statusText, isRunning, primary.id))
                .setCustomBigContentView(customView(fmtClock(rem), statusText, isRunning, primary.id))
        }
        return b.build()
    }

    private fun ringNotification(list: List<TimerItem>): Notification {
        val first = list.first()
        return NotificationCompat.Builder(this, CH_RING)
            .setSmallIcon(R.drawable.ic_hourglass_a)
            .setContentTitle("Timer selesai")
            .setContentText(if (list.size > 1) "${first.label} dan ${list.size - 1} lainnya" else first.label)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .setContentIntent(openApp())
            .setFullScreenIntent(openApp(), true)
            .addAction(0, "Hentikan", svc(ACTION_STOP_RING, first.id))
            .build()
    }

    // ---------- bunyi alarm ----------
    private fun setRinging(should: Boolean) {
        if (should && !ringing) {
            ringing = true
            startRing()
            handler.postDelayed(autoStop, TimerStore.settings.value.ringSeconds * 1000L)
        } else if (!should && ringing) {
            ringing = false
            stopRing()
            handler.removeCallbacks(autoStop)
        }
    }

    private fun startRing() {
        try {
            val uri = RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(this@TimerService, uri)
                isLooping = true
                setWakeMode(this@TimerService, PowerManager.PARTIAL_WAKE_LOCK)
                prepare()
                start()
            }
        } catch (e: Exception) {
        }
        if (TimerStore.settings.value.vibrate) {
            try {
                vibrator().vibrate(VibrationEffect.createWaveform(longArrayOf(0, 600, 400), 0))
            } catch (e: Exception) {
            }
        }
    }

    private fun stopRing() {
        try {
            player?.stop()
        } catch (e: Exception) {
        }
        player?.release()
        player = null
        try {
            vibrator().cancel()
        } catch (e: Exception) {
        }
    }

    @Suppress("DEPRECATION")
    private fun vibrator(): Vibrator =
        if (Build.VERSION.SDK_INT >= 31) {
            (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        if (ringing) {
            ringing = false
            stopRing()
        }
        super.onDestroy()
    }
}
