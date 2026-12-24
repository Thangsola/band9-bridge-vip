package com.thangsola.band9bridge

import android.content.Context
import android.content.SharedPreferences
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class Prefs(context: Context) {
    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("band9_bridge_vip", Context.MODE_PRIVATE)

    var simCallsEnabled: Boolean
        get() = sp.getBoolean("sim_calls", true)
        set(value) = sp.edit().putBoolean("sim_calls", value).apply()

    var ottCallsEnabled: Boolean
        get() = sp.getBoolean("ott_calls", true)
        set(value) = sp.edit().putBoolean("ott_calls", value).apply()

    var ringModeEnabled: Boolean
        get() = sp.getBoolean("ring_mode", true)
        set(value) = sp.edit().putBoolean("ring_mode", value).apply()

    var googleMapsEnabled: Boolean
        get() = sp.getBoolean("google_maps", true)
        set(value) = sp.edit().putBoolean("google_maps", value).apply()

    var drivingModeEnabled: Boolean
        get() = sp.getBoolean("driving_mode", true)
        set(value) = sp.edit().putBoolean("driving_mode", value).apply()

    var smartOtpEnabled: Boolean
        get() = sp.getBoolean("smart_otp", true)
        set(value) = sp.edit().putBoolean("smart_otp", value).apply()

    var bankAlertEnabled: Boolean
        get() = sp.getBoolean("bank_alert", true)
        set(value) = sp.edit().putBoolean("bank_alert", value).apply()

    var smartChatEnabled: Boolean
        get() = sp.getBoolean("smart_chat", false)
        set(value) = sp.edit().putBoolean("smart_chat", value).apply()

    var batteryAlertEnabled: Boolean
        get() = sp.getBoolean("battery_alert", true)
        set(value) = sp.edit().putBoolean("battery_alert", value).apply()

    var showEmojiEnabled: Boolean
        get() = sp.getBoolean("show_emoji", true)
        set(value) = sp.edit().putBoolean("show_emoji", value).apply()

    var vipKeywords: String
        get() = sp.getString("vip_keywords", "") ?: ""
        set(value) = sp.edit().putString("vip_keywords", value).apply()

    var blockedKeywords: String
        get() = sp.getString("blocked_keywords", "Quảng cáo, Khuyến mãi") ?: ""
        set(value) = sp.edit().putString("blocked_keywords", value).apply()

    fun getVipList(): List<String> =
        vipKeywords.split(",").map { it.trim() }.filter { it.isNotEmpty() }

    fun getBlockedList(): List<String> =
        blockedKeywords.split(",").map { it.trim() }.filter { it.isNotEmpty() }

    fun appendLog(title: String, body: String) {
        val time = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        val entry = "[$time] $title — $body"
        val current = sp.getString("history_log", "") ?: ""
        val lines = (listOf(entry) + current.lines().filter { it.isNotBlank() }).take(30)
        sp.edit().putString("history_log", lines.joinToString("\n")).apply()
    }

    fun getLog(): String = sp.getString("history_log", "")?.ifBlank { "Chưa có thông báo nào." }
        ?: "Chưa có thông báo nào."

    fun clearLog() {
        sp.edit().remove("history_log").apply()
    }
}