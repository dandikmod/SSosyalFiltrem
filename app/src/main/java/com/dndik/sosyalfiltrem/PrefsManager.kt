package com.dndik.sosyalfiltrem

import android.content.Context
import android.content.SharedPreferences
import java.util.Calendar

/**
 * Ayarlar ve günlük kullanım süresi.
 * "Gün" her gece 03:00'te başlar (03:00'ten önceki saatler önceki güne sayılır).
 */
class PrefsManager(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("sosyalfiltrem", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_ENABLED     = "enabled"
        private const val KEY_LIMIT_MIN   = "limit_minutes"
        private const val KEY_LIMIT_ON    = "limit_enabled"
        private const val KEY_HARDCORE    = "hardcore"
        private const val KEY_UNINSTALL   = "uninstall_protection"
        private const val KEY_USED_MS     = "used_ms"
        private const val KEY_LOCKED      = "locked"
        private const val KEY_COUNT       = "daily_count"
        private const val KEY_DAY         = "day_key"

        const val MIN_LIMIT = 1
        const val MAX_LIMIT = 60
        const val DEFAULT_LIMIT = 30
        const val RESET_HOUR = 3
    }

    /** 03:00'e göre gün anahtarı: yyyyMMdd */
    private fun dayKey(): Int {
        val c = Calendar.getInstance()
        c.add(Calendar.HOUR_OF_DAY, -RESET_HOUR)
        return c.get(Calendar.YEAR) * 10000 + (c.get(Calendar.MONTH) + 1) * 100 + c.get(Calendar.DAY_OF_MONTH)
    }

    /** Yeni gün (03:00 geçtiyse) başladıysa süreyi ve kilidi sıfırla */
    fun resetIfNewDay() {
        val today = dayKey()
        if (prefs.getInt(KEY_DAY, 0) != today) {
            prefs.edit()
                .putInt(KEY_DAY, today)
                .putLong(KEY_USED_MS, 0L)
                .putBoolean(KEY_LOCKED, false)
                .putInt(KEY_COUNT, 0)
                .apply()
        }
    }

    // ── Ayarlar ──────────────────────────────────────────────

    var isEnabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, true)
        set(v) = prefs.edit().putBoolean(KEY_ENABLED, v).apply()

    /** Günlük süre sınırı kullanılsın mı? Kapalıysa Reels/Shorts/TikTok tamamen engelli. */
    var limitEnabled: Boolean
        get() = prefs.getBoolean(KEY_LIMIT_ON, true)
        set(v) = prefs.edit().putBoolean(KEY_LIMIT_ON, v).apply()

    /** Hardcore mod: kapatma / gevşetme işlemleri zorlu bir doğrulama ister */
    var hardcore: Boolean
        get() = prefs.getBoolean(KEY_HARDCORE, false)
        set(v) = prefs.edit().putBoolean(KEY_HARDCORE, v).apply()

    /** Silme koruması ayarı (hardcore açıkken geçerlidir) */
    var uninstallProtection: Boolean
        get() = prefs.getBoolean(KEY_UNINSTALL, true)
        set(v) = prefs.edit().putBoolean(KEY_UNINSTALL, v).apply()

    /** Silme koruması şu an fiilen etkin mi? */
    val protectionActive: Boolean
        get() = Protection.available && hardcore && uninstallProtection

    /** Hardcore açıldıktan hemen sonra (yönetici izni ekranı için) korumayı kısa süre bekletir */
    var guardGraceUntil: Long
        get() = prefs.getLong("guard_grace_until", 0L)
        set(v) = prefs.edit().putLong("guard_grace_until", v).apply()

    var limitMinutes: Int
        get() = prefs.getInt(KEY_LIMIT_MIN, DEFAULT_LIMIT).coerceIn(MIN_LIMIT, MAX_LIMIT)
        set(v) = prefs.edit().putInt(KEY_LIMIT_MIN, v.coerceIn(MIN_LIMIT, MAX_LIMIT)).apply()

    var lastReason: String
        get() = prefs.getString("last_reason", "") ?: ""
        set(v) = prefs.edit().putString("last_reason", v).apply()

    var lastSeen: String
        get() = prefs.getString("last_seen", "") ?: ""
        set(v) = prefs.edit().putString("last_seen", v).apply()

    // ── Günlük süre ve kilit ─────────────────────────────────

    val usedMillis: Long
        get() { resetIfNewDay(); return prefs.getLong(KEY_USED_MS, 0L) }

    fun addUsedMillis(ms: Long) {
        resetIfNewDay()
        prefs.edit().putLong(KEY_USED_MS, prefs.getLong(KEY_USED_MS, 0L) + ms).apply()
    }

    fun limitReached(): Boolean = usedMillis >= limitMinutes * 60_000L

    /** Bugün için kalıcı kilit: 03:00'e kadar açılmaz */
    fun lock() = prefs.edit().putBoolean(KEY_LOCKED, true).apply()

    val isLocked: Boolean
        get() {
            resetIfNewDay()
            if (prefs.getBoolean(KEY_LOCKED, false)) return true
            if (limitEnabled && limitReached()) { lock(); return true }
            return false
        }

    val dailyCount: Int
        get() { resetIfNewDay(); return prefs.getInt(KEY_COUNT, 0) }

    fun incrementCount() {
        resetIfNewDay()
        prefs.edit().putInt(KEY_COUNT, prefs.getInt(KEY_COUNT, 0) + 1).apply()
    }

    private fun fmt(ms: Long): String {
        val s = ms / 1000
        return "${s / 60} dk ${s % 60} sn"
    }

    /** Kullanıcıya gösterilecek özet */
    fun statsSummary(): String = buildString {
        if (limitEnabled) {
            val limitMs = limitMinutes * 60_000L
            val used = usedMillis.coerceAtMost(limitMs)
            appendLine("⏱️  Bugün kullanılan: ${fmt(used)} / $limitMinutes dk")
            if (isLocked) {
                appendLine("🔒  Süre doldu — Reels/Shorts/TikTok yarın 03:00'e kadar kapalı")
            } else {
                appendLine("✅  Kalan: ${fmt(limitMs - used)}")
            }
            appendLine("(Sadece Reels/Shorts/TikTok'ta geçen süre sayılır)")
        } else {
            appendLine("🚫  Tam engel modu: Reels/Shorts/TikTok tamamen kapalı")
            if (isLocked) appendLine("🔒  Bugünkü süren dolmuştu, engelleyici 03:00'e kadar kapatılamaz")
        }
        appendLine()
        appendLine("🛡️  Bugün engellenen: $dailyCount")
        appendLine("💀  Hardcore mod: ${if (hardcore) "açık" else "kapalı"}")
        if (limitEnabled) appendLine("Sayaç her gece 03:00'te sıfırlanır.")
        if (lastReason.isNotEmpty()) { appendLine(); appendLine("Son neden: $lastReason") }
        if (lastSeen.isNotEmpty()) { appendLine(); appendLine("TikTok'ta görülen (engellenmedi):"); appendLine(lastSeen) }
    }
}
