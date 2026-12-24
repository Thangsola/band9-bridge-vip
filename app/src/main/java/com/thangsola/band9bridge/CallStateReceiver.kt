package com.thangsola.band9bridge

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager

object CallStateTracker {
    @Volatile
    private var lastSimNotifyTime: Long = 0L
    fun markSimCallNotified(number: String?) { lastSimNotifyTime = System.currentTimeMillis() }
    fun wasRecentlyNotified(): Boolean = System.currentTimeMillis() - lastSimNotifyTime < 4000L
}

class CallStateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
        val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
        when (state) {
            TelephonyManager.EXTRA_STATE_RINGING -> {
                val prefs = Prefs(context)
                if (!prefs.simCallsEnabled) return
                @Suppress("DEPRECATION")
                val incomingNumber = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)
                if (CallStateTracker.wasRecentlyNotified()) return
                if (incomingNumber.isNullOrBlank()) return
                val contactName = ContactLookup.findNameByNumber(context, incomingNumber)
                val display = contactName ?: incomingNumber
                val detail = if (contactName != null) incomingNumber else null
                CallStateTracker.markSimCallNotified(incomingNumber)
                BridgeNotifier.notifyIncomingCall(context, "SIM", display, "com.samsung.android.dialer", detail)
            }
            TelephonyManager.EXTRA_STATE_OFFHOOK,
            TelephonyManager.EXTRA_STATE_IDLE -> {
                BridgeNotifier.stopCallRinging(context, cancelNotification = true)
            }
        }
    }
}