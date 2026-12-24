package com.thangsola.band9bridge

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.BatteryManager

class BatteryReceiver : BroadcastReceiver() {
    companion object {
        private var lastFullNotified = false
        private var lastLowNotified = false
        fun handleBatteryIntent(context: Context, intent: Intent) {
            val prefs = Prefs(context)
            if (!prefs.batteryAlertEnabled) return
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            if (level < 0 || scale <= 0) return
            val pct = (level * 100) / scale
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
            if (isCharging && pct >= 85 && !lastFullNotified) {
                lastFullNotified = true
                lastLowNotified = false
                BridgeNotifier.notifyBattery(context, "Điện thoại đã sạc đạt $pct%. Bạn có thể rút sạc để bảo vệ pin!")
            } else if (!isCharging && pct <= 15 && !lastLowNotified) {
                lastLowNotified = true
                lastFullNotified = false
                BridgeNotifier.notifyBattery(context, "Pin điện thoại sắp cạn (còn $pct%). Hãy cắm sạc sớm!")
            } else if (pct in 25..78) {
                lastFullNotified = false
                lastLowNotified = false
            }
        }
    }
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_POWER_DISCONNECTED -> lastFullNotified = false
            Intent.ACTION_BATTERY_CHANGED -> handleBatteryIntent(context, intent)
        }
    }
}