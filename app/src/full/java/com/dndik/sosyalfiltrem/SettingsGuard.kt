package com.dndik.sosyalfiltrem

import android.accessibilityservice.AccessibilityService
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import java.util.Locale

/**
 * Hardcore silme koruması: Ayarlar / paket yükleyici ekranında uygulamanın adı ile
 * "Kaldır" gibi bir ifade birlikte görünürse kullanıcıyı ana ekrana atar.
 */
class SettingsGuard(
    private val service: AccessibilityService,
    private val prefs: PrefsManager
) {
    companion object {
        val GUARD_PKGS = setOf(
            "com.android.settings", "com.android.packageinstaller",
            "com.google.android.packageinstaller", "com.samsung.android.packageinstaller",
            "com.miui.packageinstaller", "com.android.permissioncontroller",
            "com.google.android.permissioncontroller", "com.vivo.permissionmanager",
            "com.iqoo.secure", "com.coloros.safecenter"
        )
    }

    private var lastGuardMs = 0L
    private var lastGuardActionMs = 0L

    private val dangerExact = setOf(
        "kaldır", "uninstall", "zorla durdur", "force stop", "devre dışı bırak", "disable"
    )
    private val dangerContains = listOf("devre dışı bırak", "deactivate", "uninstall", "kaldırmak")

    fun isGuardPackage(pkg: String): Boolean = pkg in GUARD_PKGS

    fun check() {
        val now = SystemClock.uptimeMillis()
        if (now - lastGuardMs < 300L) return
        lastGuardMs = now
        if (System.currentTimeMillis() < prefs.guardGraceUntil) return

        val root = service.rootInActiveWindow ?: return
        val rootPkg = root.packageName?.toString() ?: return
        if (rootPkg !in GUARD_PKGS) return
        if (!screenIsAboutThisApp(root)) return
        if (now - lastGuardActionMs < 1500L) return
        lastGuardActionMs = now

        prefs.lastReason = "Koruma: silme/ayar ekranı engellendi"
        service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
        Toast.makeText(
            service.applicationContext,
            "Hardcore mod açık: önce uygulamadan kapat 💀",
            Toast.LENGTH_SHORT
        ).show()
    }

    /** Ekranda uygulamanın adı VE kaldır/devre dışı bırak gibi bir ifade varsa true */
    private fun screenIsAboutThisApp(root: AccessibilityNodeInfo): Boolean {
        var hasName = false
        var hasDanger = false
        var visited = 0
        fun walk(n: AccessibilityNodeInfo, d: Int) {
            if (d > 30 || visited > 400) return
            visited++
            val label = (n.text ?: n.contentDescription)?.toString()?.trim()?.lowercase(Locale("tr"))
            if (!label.isNullOrEmpty()) {
                if (label.contains("sosyalfiltrem")) hasName = true
                if (label in dangerExact || dangerContains.any { label.contains(it) }) hasDanger = true
                // Erişilebilirlik servis sayfasındaki "SosyalFiltrem kullan" / "Use SosyalFiltrem" anahtarı
                if (label.startsWith("use sosyalfiltrem") ||
                    (label.startsWith("sosyalfiltrem") && label.endsWith(" kullan") && label.length < 40)
                ) hasDanger = true
            }
            for (i in 0 until n.childCount) {
                val c = n.getChild(i) ?: continue
                walk(c, d + 1)
            }
        }
        walk(root, 0)
        return hasName && hasDanger
    }
}
