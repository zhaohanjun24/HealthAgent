package com.example.healthagent.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.healthagent.service.GyroscopeService

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            GyroscopeService.start(context)
        }
    }
}
