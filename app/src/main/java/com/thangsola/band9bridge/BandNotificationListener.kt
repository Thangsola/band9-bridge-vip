package com.thangsola.band9bridge

import android.app.Notification
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class BandNotificationListener : NotificationListenerService() {
    private val handler = Handler(Looper.getMainLooper())
    private var batteryDynamicReceiver: BroadcastReceiver? = null
    private var isMapsNavigating = false
    private var lastMapsRoadKey = ""
    private var lastMapsMilestoneBucket = -1
    private var lastMapsPostTime = 0L
    private var activeOttCallKey: String? = null
    private val pendingChats = linkedMapOf<String, MutableList<String>>()
    private val pendingChatRunnables = hashMapOf<String, Runnable>()
    private var lastAlertSignature = ""
    private var lastAlertTime = 0L

    private val ottCallPackages = setOf(
        "com.zing.zalo", "com.facebook.orca", "com.facebook.katana",
        "com.facebook.lite", "org.telegram.messenger", "org.telegram.messenger.web",
        "com.viber.voip", "com.whatsapp"
    )

    override fun onListenerConnected() {
        super.onListenerConnected()
        BridgeNotifier.ensureChannels(this)
        registerBatteryMonitor()
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        unregisterBatteryMonitor()
    }

    override fun onDestroy() {
        unregisterBatteryMonitor()
        super.onDestroy()
    }

    private fun registerBatteryMonitor() {
        if (batteryDynamicReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                BatteryReceiver.handleBatteryIntent(context, intent)
            }
        }
        batteryDynamicReceiver = receiver
        registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    }

    private fun unregisterBatteryMonitor() {
        batteryDynamicReceiver?.let { try { unregisterReceiver(it) } catch (_: Exception) {} }
        batteryDynamicReceiver = null
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return

        val prefs = Prefs(this)
        val extras = sbn.notification.extras
        val title = TextUtils.normalizeVietnamese(extras.getCharSequence(Notification.EXTRA_TITLE)?.toString())
        val text = TextUtils.normalizeVietnamese(extras.getCharSequence(Notification.EXTRA_TEXT)?.toString())
        val bigText = TextUtils.normalizeVietnamese(extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString())
        val subText = TextUtils.normalizeVietnamese(extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString())
        val fullBody = if (bigText.length > text.length) bigText else text
        val combined = "$title $fullBody $subText".trim()
        if (combined.isBlank()) return

        if (pkg == "com.google.android.apps.maps") {
            if (prefs.googleMapsEnabled) handleGoogleMaps(sbn, title, fullBody, subText)
            return
        }

        if (prefs.ottCallsEnabled && isIncomingOttCall(sbn, pkg, combined)) {
            val appName = TextUtils.friendlyAppName(pkg)
            val callerName = cleanCallerName(title, fullBody, appName)
            activeOttCallKey = sbn.key
            BridgeNotifier.notifyIncomingCall(this, appName, callerName, pkg)
            return
        }

        if (isMapsNavigating && prefs.drivingModeEnabled) {
            val vipList = prefs.getVipList()
            if (vipList.none { combined.contains(it, ignoreCase = true) }) return
        }

        if (prefs.smartOtpEnabled) {
            val otp = TextUtils.extractOtp(combined)
            if (otp != null) {
                val appLabel = getInstalledAppLabel(pkg)
                if (!isDuplicateAlert("OTP|$pkg|$otp")) {
                    BridgeNotifier.notifyAlert(this, "OTP • $appLabel", "🔐", "Mã xác thực: $otp", pkg)
                }
                return
            }
        }

        if (prefs.bankAlertEnabled && TextUtils.isBankOrWalletPackage(pkg)) {
            val summary = TextUtils.extractBankSummary(fullBody.ifBlank { combined })
            if (summary != null) {
                val appLabel = getInstalledAppLabel(pkg)
                if (!isDuplicateAlert("BANK|$pkg|$summary")) {
                    BridgeNotifier.notifyAlert(this, "Biến động • $appLabel", "💰", summary, pkg)
                }
                return
            }
        }

        if (prefs.smartChatEnabled && pkg in ottCallPackages) {
            handleSmartChat(prefs, pkg, title, fullBody)
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName ?: return
        if (pkg == "com.google.android.apps.maps") {
            isMapsNavigating = false
            lastMapsRoadKey = ""
            lastMapsMilestoneBucket = -1
            BridgeNotifier.clearGoogleMaps(this)
        }
        if (activeOttCallKey != null && sbn.key == activeOttCallKey) {
            activeOttCallKey = null
            BridgeNotifier.stopCallRinging(this, cancelNotification = true)
        }
    }

    private fun isIncomingOttCall(sbn: StatusBarNotification, pkg: String, combined: String): Boolean {
        if (pkg !in ottCallPackages) return false
        val lower = combined.lowercase()
        val ignoreWords = listOf("cuộc gọi nhỡ", "missed call", "đã kết thúc", "call ended", "đang diễn ra", "ongoing call")
        if (ignoreWords.any { lower.contains(it) }) return false
        if (sbn.notification.category == Notification.CATEGORY_CALL) return true
        val callWords = listOf("đang gọi", "cuộc gọi đến", "cuộc gọi video", "cuộc gọi thoại", "incoming call", "video call", "voice call", "is calling", "ringing")
        return callWords.any { lower.contains(it) }
    }

    private fun cleanCallerName(title: String, body: String, appName: String): String {
        val candidate = if (title.isNotBlank() && !title.equals(appName, ignoreCase = true)) title else body
        return candidate.replace(Regex("(?i)(đang gọi video|đang gọi thoại|đang gọi cho bạn|đang gọi|incoming video call|incoming voice call|incoming call|is calling)"), "").trim().ifBlank { "Người dùng $appName" }
    }

    private fun handleGoogleMaps(sbn: StatusBarNotification, title: String, body: String, subText: String) {
        val isOngoing = (sbn.notification.flags and Notification.FLAG_ONGOING_EVENT) != 0
        if (!isOngoing) return
        val mainInstruction = listOf(title, body).filter { it.isNotBlank() }.joinToString(" • ")
        if (mainInstruction.isBlank()) return
        isMapsNavigating = true
        val roadKey = mainInstruction.replace(Regex("\\d+(?:[.,]\\d+)?\\s?(?:km|m)\\b", RegexOption.IGNORE_CASE), "").trim()
        val distMeters = TextUtils.parseDistanceMeters(mainInstruction)
        val bucket = when {
            distMeters == null -> 0
            distMeters <= 40 -> 1
            distMeters <= 120 -> 2
            distMeters <= 320 -> 3
            else -> 4
        }
        val now = System.currentTimeMillis()
        val roadChanged = roadKey != lastMapsRoadKey && roadKey.isNotBlank()
        val milestoneReached = bucket != lastMapsMilestoneBucket && bucket in 1..3
        if (roadChanged || (milestoneReached && now - lastMapsPostTime > 2500L)) {
            lastMapsRoadKey = roadKey
            lastMapsMilestoneBucket = bucket
            lastMapsPostTime = now
            BridgeNotifier.notifyGoogleMaps(this, mainInstruction, subText.takeIf { it.isNotBlank() })
        }
    }

    private fun handleSmartChat(prefs: Prefs, pkg: String, title: String, body: String) {
        val combined = "$title $body"
        val isVip = prefs.getVipList().any { combined.contains(it, ignoreCase = true) }
        if (!isVip && prefs.getBlockedList().any { combined.contains(it, ignoreCase = true) }) return
        val appName = TextUtils.friendlyAppName(pkg)
        val sender = title.ifBlank { appName }
        val key = "$pkg|$sender"
        val list = pendingChats.getOrPut(key) { mutableListOf() }
        if (body.isNotBlank() && (list.isEmpty() || list.last() != body)) list.add(body)
        pendingChatRunnables[key]?.let { handler.removeCallbacks(it) }
        val flushRunnable = Runnable {
            val msgs = pendingChats.remove(key).orEmpty()
            pendingChatRunnables.remove(key)
            if (msgs.isEmpty()) return@Runnable
            val merged = msgs.takeLast(4).joinToString(" / ")
            val tag = if (isVip) "VIP • $appName" else appName
            val emoji = if (isVip) "⭐" else "💬"
            BridgeNotifier.notifyAlert(this, tag, emoji, "$sender: $merged", pkg)
        }
        pendingChatRunnables[key] = flushRunnable
        handler.postDelayed(flushRunnable, 2500L)
    }

    private fun isDuplicateAlert(signature: String): Boolean {
        val now = System.currentTimeMillis()
        if (signature == lastAlertSignature && now - lastAlertTime < 5000L) return true
        lastAlertSignature = signature
        lastAlertTime = now
        return false
    }

    private fun getInstalledAppLabel(pkg: String): String {
        val fallback = try {
            val info = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(info)?.toString()
        } catch (_: Exception) { null }
        return TextUtils.friendlyAppName(pkg, fallback)
    }
}