package com.thangsola.band9bridge

import java.text.Normalizer

object TextUtils {

    fun normalizeVietnamese(input: String?): String {
        if (input.isNullOrBlank()) return ""
        val nfc = Normalizer.normalize(input, Normalizer.Form.NFC)
        return nfc.replace(Regex("\\s+"), " ").trim()
    }

    fun normalizePhoneVariants(raw: String): List<String> {
        val cleaned = raw.replace(Regex("[^0-9+]"), "")
        if (cleaned.isBlank()) return emptyList()
        val variants = linkedSetOf(cleaned)
        if (cleaned.startsWith("+84")) {
            val local = "0" + cleaned.removePrefix("+84")
            variants.add(local)
            variants.add("84" + cleaned.removePrefix("+84"))
        } else if (cleaned.startsWith("84") && cleaned.length >= 10) {
            val local = "0" + cleaned.removePrefix("84")
            variants.add(local)
            variants.add("+$cleaned")
        } else if (cleaned.startsWith("0") && cleaned.length >= 9) {
            val intl = "+84" + cleaned.removePrefix("0")
            variants.add(intl)
            variants.add("84" + cleaned.removePrefix("0"))
        }
        return variants.toList()
    }

    fun extractOtp(text: String): String? {
        val lower = text.lowercase()
        val hasOtpContext = listOf(
            "otp", "mã xác thực", "ma xac thuc", "mã xác nhận", "ma xac nhan",
            "verification code", "security code", "mã bảo mật", "ma bao mat",
            "mã đăng nhập", "ma dang nhap", "smart otp", "passcode", "xác minh"
        ).any { lower.contains(it) }
        if (!hasOtpContext) return null
        val patterns = listOf(
            Regex("(?i)(?:otp|code|mã|ma|xác thực|xac thuc|xác nhận|xac nhan|passcode)[^0-9]{0,16}(\\d{4,8})"),
            Regex("\\b(\\d{6})\\b"),
            Regex("\\b(\\d{4,8})\\b")
        )
        for (p in patterns) {
            val m = p.find(text)
            if (m != null) {
                val code = m.groupValues[1]
                if (code.length == 4 && code.startsWith("20")) continue
                return if (code.length == 6) "${code.substring(0, 3)} ${code.substring(3)}" else code
            }
        }
        return null
    }

    fun extractBankSummary(text: String): String? {
        val moneyRegex = Regex("([+\\-]\\s?\\d{1,3}(?:[.,]\\d{3})+(?:\\s?(?:VND|VNĐ|đ|d))?)", RegexOption.IGNORE_CASE)
        val amountMatch = moneyRegex.find(text) ?: return null
        val amount = amountMatch.groupValues[1].replace(" ", "")
        val contentRegex = Regex("(?i)(?:ND|Noi dung|Nội dung|Ref|Content)[:\\s]+([^.\\n]{3,55})")
        val contentMatch = contentRegex.find(text)
        val note = contentMatch?.groupValues?.get(1)?.trim()
        return if (!note.isNullOrBlank()) {
            "$amount | ${normalizeVietnamese(note)}"
        } else {
            "$amount | ${normalizeVietnamese(text).take(65)}"
        }
    }

    fun parseDistanceMeters(text: String): Int? {
        val mMatch = Regex("(\\d+)\\s?m\\b", RegexOption.IGNORE_CASE).find(text)
        if (mMatch != null) return mMatch.groupValues[1].toIntOrNull()
        val kmMatch = Regex("(\\d+(?:[.,]\\d+)?)\\s?km\\b", RegexOption.IGNORE_CASE).find(text)
        if (kmMatch != null) {
            val km = kmMatch.groupValues[1].replace(",", ".").toDoubleOrNull()
            if (km != null) return (km * 1000).toInt()
        }
        return null
    }

    fun friendlyAppName(packageName: String, fallbackLabel: String? = null): String {
        return when (packageName) {
            "com.zing.zalo" -> "Zalo"
            "com.facebook.orca" -> "Messenger"
            "com.facebook.katana", "com.facebook.lite" -> "Facebook"
            "org.telegram.messenger", "org.telegram.messenger.web" -> "Telegram"
            "com.viber.voip" -> "Viber"
            "com.whatsapp" -> "WhatsApp"
            "com.google.android.apps.maps" -> "Google Maps"
            "com.VCB" -> "Vietcombank"
            "com.mbmobile" -> "MB Bank"
            "vn.com.techcombank.bb.app" -> "Techcombank"
            "com.vnpay.bidv" -> "BIDV"
            "com.vietinbank.ipay" -> "VietinBank"
            "mobile.acb.com.vn" -> "ACB"
            "com.vnpay.vpbankonline" -> "VPBank"
            "com.tpb.mb.gprsandroid" -> "TPBank"
            "com.mservice.momotransfer" -> "MoMo"
            "vn.com.vng.zalopay" -> "ZaloPay"
            "com.samsung.android.messaging", "com.google.android.apps.messaging" -> "Tin nhắn SMS"
            else -> fallbackLabel?.takeIf { it.isNotBlank() } ?: packageName.substringAfterLast('.')
        }
    }

    fun isBankOrWalletPackage(packageName: String): Boolean {
        val bankKeywords = listOf(
            "vcb", "vietcombank", "mbmobile", "techcombank", "bidv", "vietinbank",
            "acb", "vpbank", "tpb", "tpbank", "sacombank", "vib", "hdbank",
            "ocb", "msb", "agribank", "momo", "zalopay", "shopeepay", "vnpay", "cake", "timo"
        )
        val lower = packageName.lowercase()
        return bankKeywords.any { lower.contains(it) }
    }
}