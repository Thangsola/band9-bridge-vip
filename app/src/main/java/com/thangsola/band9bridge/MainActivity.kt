package com.thangsola.band9bridge

import android.Manifest
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.textfield.TextInputEditText

class MainActivity : AppCompatActivity() {
    private lateinit var prefs: Prefs
    private lateinit var tvStatusSummary: TextView
    private lateinit var tvHistoryLog: TextView

    private val runtimePermLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        updateStatusDashboard()
        Toast.makeText(this, "Đã cập nhật quyền hệ thống!", Toast.LENGTH_SHORT).show()
    }

    private val roleLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        updateStatusDashboard()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        prefs = Prefs(this)
        BridgeNotifier.ensureChannels(this)
        tvStatusSummary = findViewById(R.id.tvStatusSummary)
        tvHistoryLog = findViewById(R.id.tvHistoryLog)
        setupPermissionButtons()
        setupFeatureSwitches()
        setupFilterInputs()
        setupTestButtons()
        updateStatusDashboard()
    }

    override fun onResume() {
        super.onResume()
        updateStatusDashboard()
        refreshLog()
    }

    private fun setupPermissionButtons() {
        findViewById<MaterialButton>(R.id.btnPermRuntime).setOnClickListener {
            val perms = mutableListOf(Manifest.permission.READ_CONTACTS, Manifest.permission.READ_PHONE_STATE, Manifest.permission.READ_CALL_LOG)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) perms.add(Manifest.permission.POST_NOTIFICATIONS)
            runtimePermLauncher.launch(perms.toTypedArray())
        }
        findViewById<MaterialButton>(R.id.btnPermNotifListener).setOnClickListener {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        findViewById<MaterialButton>(R.id.btnPermCallScreening).setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val rm = getSystemService(Context.ROLE_SERVICE) as RoleManager
                if (rm.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) && !rm.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)) {
                    roleLauncher.launch(rm.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING))
                } else {
                    Toast.makeText(this, "Đã bật Sàng lọc cuộc gọi SIM!", Toast.LENGTH_SHORT).show()
                }
            } else {
                Toast.makeText(this, "Android dưới 10 tự động dùng trình nghe cuộc gọi mặc định.", Toast.LENGTH_SHORT).show()
            }
        }
        findViewById<MaterialButton>(R.id.btnPermBattery).setOnClickListener {
            try {
                startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply { data = Uri.parse("package:$packageName") })
            } catch (_: Exception) {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
        }
    }

    private fun setupFeatureSwitches() {
        bindSwitch(R.id.swSimCalls, prefs.simCallsEnabled) { prefs.simCallsEnabled = it }
        bindSwitch(R.id.swOttCalls, prefs.ottCallsEnabled) { prefs.ottCallsEnabled = it }
        bindSwitch(R.id.swRingMode, prefs.ringModeEnabled) { prefs.ringModeEnabled = it }
        bindSwitch(R.id.swGoogleMaps, prefs.googleMapsEnabled) { prefs.googleMapsEnabled = it }
        bindSwitch(R.id.swDrivingMode, prefs.drivingModeEnabled) { prefs.drivingModeEnabled = it }
        bindSwitch(R.id.swSmartOtp, prefs.smartOtpEnabled) { prefs.smartOtpEnabled = it }
        bindSwitch(R.id.swBankAlert, prefs.bankAlertEnabled) { prefs.bankAlertEnabled = it }
        bindSwitch(R.id.swSmartChat, prefs.smartChatEnabled) { prefs.smartChatEnabled = it }
        bindSwitch(R.id.swBatteryAlert, prefs.batteryAlertEnabled) { prefs.batteryAlertEnabled = it }
        bindSwitch(R.id.swShowEmoji, prefs.showEmojiEnabled) { prefs.showEmojiEnabled = it }
    }

    private fun bindSwitch(id: Int, initial: Boolean, onChange: (Boolean) -> Unit) {
        val sw = findViewById<MaterialSwitch>(id)
        sw.isChecked = initial
        sw.setOnCheckedChangeListener { _, checked -> onChange(checked) }
    }

    private fun setupFilterInputs() {
        val etVip = findViewById<TextInputEditText>(R.id.etVipKeywords)
        val etBlocked = findViewById<TextInputEditText>(R.id.etBlockedKeywords)
        etVip.setText(prefs.vipKeywords)
        etBlocked.setText(prefs.blockedKeywords)
        findViewById<MaterialButton>(R.id.btnSaveFilters).setOnClickListener {
            prefs.vipKeywords = etVip.text?.toString().orEmpty().trim()
            prefs.blockedKeywords = etBlocked.text?.toString().orEmpty().trim()
            Toast.makeText(this, "Đã lưu danh sách VIP & từ khóa chặn!", Toast.LENGTH_SHORT).show()
        }
    }

    private fun setupTestButtons() {
        findViewById<MaterialButton>(R.id.btnTestCall).setOnClickListener {
            BridgeNotifier.notifyIncomingCall(this, "Zalo", "Nguyễn Văn Thắng", "com.zing.zalo")
            refreshLog()
            Toast.makeText(this, "Đã gửi thử Cuộc gọi Zalo lên Band 9!", Toast.LENGTH_SHORT).show()
        }
        findViewById<MaterialButton>(R.id.btnTestMaps).setOnClickListener {
            BridgeNotifier.notifyGoogleMaps(this, "Rẽ phải sau 150 m vào đường Nguyễn Trãi", "Còn 12 phút • 4,5 km")
            refreshLog()
            Toast.makeText(this, "Đã gửi thử Chỉ đường Google Maps lên Band 9!", Toast.LENGTH_SHORT).show()
        }
        findViewById<MaterialButton>(R.id.btnTestOtp).setOnClickListener {
            BridgeNotifier.notifyAlert(this, "OTP • Vietcombank", "🔐", "Mã xác thực: 482 910", "com.VCB")
            refreshLog()
            Toast.makeText(this, "Đã gửi thử Mã OTP lên Band 9!", Toast.LENGTH_SHORT).show()
        }
        findViewById<MaterialButton>(R.id.btnTestBank).setOnClickListener {
            BridgeNotifier.notifyAlert(this, "Biến động • MB Bank", "💰", "+500.000đ | NGUYỄN VĂN A chuyển khoản", "com.mbmobile")
            refreshLog()
            Toast.makeText(this, "Đã gửi thử Biến động số dư lên Band 9!", Toast.LENGTH_SHORT).show()
        }
        findViewById<MaterialButton>(R.id.btnClearLog).setOnClickListener {
            prefs.clearLog()
            refreshLog()
        }
    }

    private fun refreshLog() { tvHistoryLog.text = prefs.getLog() }

    private fun updateStatusDashboard() {
        val hasContacts = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        val hasPhone = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
        val hasPostNotif = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        val hasListener = isNotificationListenerEnabled()
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        val ignoringBattery = pm.isIgnoringBatteryOptimizations(packageName)
        val statusLines = listOf(
            "${if (hasContacts && hasPhone && hasPostNotif) "✅" else "❌"} Quyền Danh bạ / Điện thoại / Thông báo",
            "${if (hasListener) "✅" else "❌"} Quyền Đọc thông báo (Zalo, FB, Maps, OTP)",
            "${if (ignoringBattery) "✅" else "⚠️"} Pin không hạn chế (khuyên bật trên Samsung)"
        )
        tvStatusSummary.text = statusLines.joinToString("\n")
    }

    private fun isNotificationListenerEnabled(): Boolean {
        val enabled = Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: return false
        val me = ComponentName(this, BandNotificationListener::class.java).flattenToString()
        return enabled.contains(me) || enabled.contains(packageName)
    }
}