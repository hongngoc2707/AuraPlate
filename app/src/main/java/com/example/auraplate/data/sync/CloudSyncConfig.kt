package com.example.auraplate.data.sync

import android.content.Context
import com.example.auraplate.data.local.room.AuraPlateDatabase
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Lưu trữ cấu hình kết nối Firebase Realtime Database để đồng bộ giữa nhiều máy.
 * Bạn có thể nhập URL trực tiếp trong ứng dụng (Đăng nhập / Cá nhân / Admin)
 * hoặc điền sẵn vào DEFAULT_FIREBASE_URL trước khi build APK để mọi máy tự kết nối.
 */
object CloudSyncConfig {
    /**
     * Tùy chọn: dán URL Firebase Realtime Database của bạn vào đây để đóng gói sẵn trong APK.
     * Ví dụ: "https://auraplate-app-default-rtdb.asia-southeast1.firebasedatabase.app"
     */
    const val DEFAULT_FIREBASE_URL: String = "https://auraplate-acc03-default-rtdb.asia-southeast1.firebasedatabase.app"

    /** Tùy chọn: mã Database Secret / Auth token nếu bật bảo mật cho Firebase Realtime Database. */
    const val DEFAULT_AUTH_TOKEN: String = ""

    private const val PREF_NAME = "auraplate_cloud_sync"
    private const val KEY_BASE_URL = "firebase_base_url"
    private const val KEY_AUTH_TOKEN = "firebase_auth_token"
    private const val KEY_AUTO_SYNC = "auto_sync_enabled"
    private const val KEY_LAST_SYNC_TIME = "last_sync_time"
    private const val KEY_LAST_SYNC_MESSAGE = "last_sync_message"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    fun getDatabaseUrl(context: Context): String {
        val saved = prefs(context).getString(KEY_BASE_URL, null)
        val raw = if (saved != null) saved else DEFAULT_FIREBASE_URL
        return normalizeDatabaseUrl(raw)
    }

    fun getAuthToken(context: Context): String {
        val saved = prefs(context).getString(KEY_AUTH_TOKEN, null)
        return (saved ?: DEFAULT_AUTH_TOKEN).trim()
    }

    fun isAutoSyncEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO_SYNC, true)

    fun isConfigured(context: Context): Boolean =
        isValidFirebaseUrl(getDatabaseUrl(context))

    fun saveConfig(
        context: Context,
        databaseUrl: String,
        authToken: String,
        autoSyncEnabled: Boolean
    ) {
        prefs(context).edit()
            .putString(KEY_BASE_URL, normalizeDatabaseUrl(databaseUrl))
            .putString(KEY_AUTH_TOKEN, authToken.trim())
            .putBoolean(KEY_AUTO_SYNC, autoSyncEnabled)
            .commit()
    }

    fun recordSyncResult(context: Context, success: Boolean, message: String) {
        val editor = prefs(context).edit()
            .putString(KEY_LAST_SYNC_MESSAGE, message)
        if (success) {
            editor.putLong(KEY_LAST_SYNC_TIME, System.currentTimeMillis())
        }
        editor.apply()
    }

    fun getLastSyncTime(context: Context): Long =
        prefs(context).getLong(KEY_LAST_SYNC_TIME, 0L)

    fun getLastSyncMessage(context: Context): String =
        prefs(context).getString(KEY_LAST_SYNC_MESSAGE, "").orEmpty()

    fun formatLastSyncTime(timestampMs: Long): String {
        if (timestampMs <= 0L) return "Chưa đồng bộ"
        return SimpleDateFormat("HH:mm dd/MM/yyyy", Locale("vi", "VN")).format(Date(timestampMs))
    }

    fun normalizeDatabaseUrl(raw: String): String {
        var cleaned = raw.trim()
        if (cleaned.isEmpty()) return ""
        if (!cleaned.startsWith("http://", ignoreCase = true) &&
            !cleaned.startsWith("https://", ignoreCase = true)
        ) {
            cleaned = "https://$cleaned"
        }
        cleaned = cleaned.substringBefore("?").substringBefore("#").trimEnd('/')
        if (cleaned.endsWith(".json", ignoreCase = true)) {
            cleaned = cleaned.removeSuffix(".json").trimEnd('/')
        }
        return cleaned
    }

    fun isValidFirebaseUrl(url: String): Boolean {
        val normalized = normalizeDatabaseUrl(url)
        if (normalized.isEmpty()) return false
        if (!normalized.startsWith("https://", ignoreCase = true)) return false
        val host = normalized.removePrefix("https://").substringBefore("/")
        return host.contains(".") && !host.contains(" ")
    }

    /**
     * Chuyển email thành khóa hợp lệ trên Firebase (không chứa ký tự cấm . # $ [ ] /),
     * vừa dễ đọc trong Firebase Console vừa chống đụng độ nhờ hậu tố SHA-256.
     */
    fun encodeEmailKey(email: String): String {
        val normalized = email.trim().lowercase(Locale.ROOT)
        if (normalized.isEmpty()) return "anonymous"
        val readable = normalized
            .replace("@", "_at_")
            .replace(Regex("[^a-z0-9_]+"), "_")
            .trim('_')
            .take(40)
            .ifBlank { "user" }
        val hash = AuraPlateDatabase.sha256(normalized).take(10)
        return "${readable}_$hash"
    }

    /** Làm sạch khóa node bất kỳ (food id, activity id, sync id) để luôn hợp lệ trên Firebase. */
    fun encodeNodeKey(raw: String): String {
        val clean = raw.trim()
            .replace(Regex("[.#$\\[\\]/\\s]+"), "_")
            .trim('_')
        return clean.ifBlank { "node_${System.currentTimeMillis()}" }
    }
}
