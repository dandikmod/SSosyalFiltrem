package com.dndik.sosyalfiltrem

import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent

/** Silme koruması (cihaz yöneticisi) — "full" sürümde gerçek, "lite" sürümde boş */
object Protection {
    const val available = true

    private fun component(c: Context) = ComponentName(c, AdminReceiver::class.java)
    private fun dpm(c: Context) = c.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager

    fun isAdminActive(c: Context): Boolean = dpm(c).isAdminActive(component(c))

    /** Yönetici izni ekranını açar; açılamazsa false döner */
    fun requestAdmin(activity: Activity): Boolean {
        val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
            .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, component(activity))
            .putExtra(
                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                "Hardcore modda uygulamanın silinmesini engellemek için gerekli."
            )
        return try {
            activity.startActivity(intent)
            true
        } catch (e: Exception) {
            false
        }
    }

    fun removeAdmin(c: Context) {
        if (isAdminActive(c)) dpm(c).removeActiveAdmin(component(c))
    }
}
