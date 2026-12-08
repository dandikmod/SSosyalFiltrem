package com.dndik.sosyalfiltrem

import android.app.Activity
import android.content.Context

/** "lite" sürüm: silme koruması yok, cihaz yöneticisi kodu hiç içermez */
object Protection {
    const val available = false

    @Suppress("UNUSED_PARAMETER")
    fun isAdminActive(c: Context): Boolean = false

    @Suppress("UNUSED_PARAMETER")
    fun requestAdmin(activity: Activity): Boolean = false

    @Suppress("UNUSED_PARAMETER")
    fun removeAdmin(c: Context) {}
}
