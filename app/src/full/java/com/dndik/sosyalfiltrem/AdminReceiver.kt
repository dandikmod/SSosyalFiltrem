package com.dndik.sosyalfiltrem

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent

/**
 * Cihaz yöneticisi: bu izin etkinken Android uygulamanın silinmesine izin vermez.
 * Hardcore mod açıkken etkinleştirilir, kapatılınca kaldırılır.
 */
class AdminReceiver : DeviceAdminReceiver() {
    override fun onDisableRequested(context: Context, intent: Intent): CharSequence? =
        if (PrefsManager(context).protectionActive)
            "Hardcore mod açık! Önce SosyalFiltrem uygulamasından silme korumasını kapat."
        else null
}
