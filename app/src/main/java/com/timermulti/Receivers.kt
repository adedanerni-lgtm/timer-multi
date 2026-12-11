package com.timermulti

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(EXTRA_ID, -1L)
        val i = Intent(context, TimerService::class.java)
            .setAction(ACTION_FIRE)
            .putExtra(EXTRA_ID, id)
        ContextCompat.startForegroundService(context, i)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        TimerStore.init(context)
        TimerStore.rescheduleAll()
        TimerStore.poke()
    }
}
