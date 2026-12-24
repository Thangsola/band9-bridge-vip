package com.thangsola.band9bridge

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

object BridgeNotifier {
    private const val CHANNEL_CALLS = "band9_calls_vip"
    private const val CHANNEL_MAPS = "band9_maps_vip"
    private const val CHANNEL_ALERTS = "band9_alerts_vip"
    private const val ID_CALL = 9001
    private const val ID_MAPS = 9002
    private const val ID_BATTERY = 9003
    private var rollingId = 9100
    private val handler = Handler(Looper.getMainLooper())
    private var activeCallRunnable: Runnable? = null
    private var ringCount = 0

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val calls = NotificationChannel(CHANNEL_CALLS, "Cuộc gọi đến (Band 9)", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Đẩy tên người gọi SIM / Zalo / Messenger lên Huawei Band 9"
                enableVibration(false)
                setSound(null, null)
            }
            val maps = NotificationChannel(CHANNEL_MAPS, "Chỉ đường Google Maps (Band 9)", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Đẩy chỉ dẫn rẽ tiếng Việt từ Google Maps lên Huawei Band 9"
                enableVibration(false)
                setSound(null, null)
            }
            val alerts = NotificationChannel(CHANNEL_ALERTS, "OTP, Ngân hàng & Tin nhắn (Band 9)", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Đẩy mã OTP, biến động số dư, tin nhắn VIP và cảnh báo pin"
                enableVibration(false)
                setSound(null, null)
            }
            nm.createNotificationChannel(calls)
            nm.createNotificationChannel(maps)
            nm.createNotificationChannel(alerts)
        }
    }

    fun notifyIncomingCall(context: Context, appLabel: String, callerDisplay: String, sourcePackage: String? = null, extraDetail: String? = null) {
        val prefs = Prefs(context)
        val prefix = if (prefs.showEmojiEnabled) "📞 " else ""
        val title = TextUtils.normalizeVietnamese("$prefix[Cuộc gọi $appLabel]")
        val body = TextUtils.normalizeVietnamese(if (!extraDetail.isNullOrBlank()) "$callerDisplay ($extraDetail) đang gọi..." else "$callerDisplay đang gọi...")
        stopCallRinging(context, cancelNotification = false)
        postInternal(context, CHANNEL_CALLS, ID_CALL, title, body, sourcePackage, log = true)
        if (prefs.ringModeEnabled) {
            ringCount = 1
            val runnable = object : Runnable {
                override fun run() {
                    if (ringCount >= 8) { activeCallRunnable = null; return }
                    ringCount++
                    val retryBody = TextUtils.normalizeVietnamese("$callerDisplay vẫn đang gọi... (Nhịp $ringCount)")
                    postInternal(context, CHANNEL_CALLS, ID_CALL, title, retryBody, sourcePackage, log = false)
                    handler.postDelayed(this, 4200L)
                }
            }
            activeCallRunnable = runnable
            handler.postDelayed(runnable, 4200L)
        }
    }

    fun stopCallRinging(context: Context, cancelNotification: Boolean = true) {
        activeCallRunnable?.let { handler.removeCallbacks(it) }
        activeCallRunnable = null
        ringCount = 0
        if (cancelNotification) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(ID_CALL)
        }
    }

    fun notifyGoogleMaps(context: Context, instruction: String, subInfo: String?) {
        val prefs = Prefs(context)
        val prefix = if (prefs.showEmojiEnabled) "🗺️ " else ""
        val title = TextUtils.normalizeVietnamese("$prefix[Google Maps]")
        val body = TextUtils.normalizeVietnamese(if (!subInfo.isNullOrBlank()) "$instruction\n$subInfo" else instruction)
        postInternal(context, CHANNEL_MAPS, ID_MAPS, title, body, "com.google.android.apps.maps", log = true)
    }

    fun clearGoogleMaps(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(ID_MAPS)
    }

    fun notifyAlert(context: Context, categoryTag: String, emoji: String, bodyText: String, sourcePackage: String? = null, fixedId: Int? = null) {
        val prefs = Prefs(context)
        val prefix = if (prefs.showEmojiEnabled && emoji.isNotBlank()) "$emoji " else ""
        val title = TextUtils.normalizeVietnamese("$prefix[$categoryTag]")
        val body = TextUtils.normalizeVietnamese(bodyText)
        val id = fixedId ?: nextRollingId()
        postInternal(context, CHANNEL_ALERTS, id, title, body, sourcePackage, log = true)
    }

    fun notifyBattery(context: Context, message: String) {
        notifyAlert(context, "Pin điện thoại", "🔋", message, null, fixedId = ID_BATTERY)
    }

    private fun nextRollingId(): Int {
        rollingId++
        if (rollingId > 9900) rollingId = 9100
        return rollingId
    }

    private fun postInternal(context: Context, channelId: String, notificationId: Int, title: String, body: String, sourcePackage: String?, log: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        ensureChannels(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setOngoing(false)
            .setOnlyAlertOnce(false)
            .setSilent(true)
        loadAppIconBitmap(context, sourcePackage)?.let { builder.setLargeIcon(it) }
        nm.notify(notificationId, builder.build())
        if (log) Prefs(context).appendLog(title, body.replace("\n", " | "))
    }

    private fun loadAppIconBitmap(context: Context, packageName: String?): Bitmap? {
        if (packageName.isNullOrBlank()) return null
        return try {
            val drawable: Drawable = context.packageManager.getApplicationIcon(packageName)
            if (drawable is BitmapDrawable && drawable.bitmap != null) drawable.bitmap else {
                val width = drawable.intrinsicWidth.coerceAtLeast(96).coerceAtMost(192)
                val height = drawable.intrinsicHeight.coerceAtLeast(96).coerceAtMost(192)
                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap)
                drawable.setBounds(0, 0, canvas.width, canvas.height)
                drawable.draw(canvas)
                bitmap
            }
        } catch (_: Exception) { null }
    }
}