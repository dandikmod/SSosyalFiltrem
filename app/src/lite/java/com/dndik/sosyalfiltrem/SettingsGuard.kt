package com.dndik.sosyalfiltrem

import android.accessibilityservice.AccessibilityService

/** "lite" sürüm: ayar ekranı koruması yok */
@Suppress("UNUSED_PARAMETER")
class SettingsGuard(service: AccessibilityService, prefs: PrefsManager) {
    fun isGuardPackage(pkg: String): Boolean = false
    fun check() {}
}
