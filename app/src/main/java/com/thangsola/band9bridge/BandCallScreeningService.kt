package com.thangsola.band9bridge

import android.os.Build
import android.telecom.Call
import android.telecom.CallScreeningService
import androidx.annotation.RequiresApi

@RequiresApi(Build.VERSION_CODES.Q)
class BandCallScreeningService : CallScreeningService() {
    override fun onScreenCall(callDetails: Call.Details) {
        try {
            val prefs = Prefs(this)
            if (prefs.simCallsEnabled && callDetails.callDirection == Call.Details.DIRECTION_INCOMING) {
                val rawNumber = callDetails.handle?.schemeSpecificPart
                val contactName = ContactLookup.findNameByNumber(this, rawNumber)
                val display = contactName ?: rawNumber?.ifBlank { "Số ẩn danh" } ?: "Số ẩn danh"
                val detail = if (contactName != null && !rawNumber.isNullOrBlank()) rawNumber else null
                CallStateTracker.markSimCallNotified(rawNumber)
                BridgeNotifier.notifyIncomingCall(this, "SIM", display, "com.samsung.android.dialer", detail)
            }
        } catch (_: Exception) {
        } finally {
            respondToCall(callDetails, CallResponse.Builder().build())
        }
    }
}