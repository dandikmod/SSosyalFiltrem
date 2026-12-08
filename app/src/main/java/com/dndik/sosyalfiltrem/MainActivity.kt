package com.dndik.sosyalfiltrem

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.CompoundButton
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.dndik.sosyalfiltrem.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var prefs: PrefsManager
    private val challenge by lazy { HardcoreChallenge(this) }

    /** Anahtarları kodla değiştirirken dinleyicilerin tetiklenmesini engeller */
    private var updating = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        prefs = PrefsManager(this)
        prefs.resetIfNewDay()
        binding.tvSubtitle.text =
            "Instagram Reels, YouTube Shorts ve TikTok engelleyici  •  " + getString(R.string.version_label)
        setupButtons()
    }

    override fun onResume() {
        super.onResume()
        updateUi()
        challenge.onAppReturned()
    }

    override fun onPause() {
        super.onPause()
        challenge.onAppLeft()
    }

    /** Çoklu pencerede başka uygulamaya geçildiğinde de (Android 10+) soru değişsin */
    override fun onTopResumedActivityChanged(isTopResumedActivity: Boolean) {
        super.onTopResumedActivityChanged(isTopResumedActivity)
        if (isTopResumedActivity) challenge.onAppReturned() else challenge.onAppLeft()
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    private fun setChecked(sw: CompoundButton, value: Boolean) {
        updating = true
        sw.isChecked = value
        updating = false
    }

    private fun setupButtons() {
        binding.btnOpenAccessibility.setOnClickListener {
            Toast.makeText(this, "Listede 'SosyalFiltrem'i bulup aktifleştirin", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        binding.switchEnable.setOnCheckedChangeListener { _, checked ->
            if (!updating) onEnableToggled(checked)
        }
        binding.switchHardcore.setOnCheckedChangeListener { _, checked ->
            if (!updating) onHardcoreToggled(checked)
        }
        binding.switchLimit.setOnCheckedChangeListener { _, checked ->
            if (!updating) onLimitToggled(checked)
        }
        binding.switchUninstall.setOnCheckedChangeListener { _, checked ->
            if (!updating) onProtectionToggled(checked)
        }
        binding.btnSave.setOnClickListener { onSaveLimit() }
        binding.tvHardcoreStatus.setOnClickListener { if (prefs.protectionActive) requestAdmin() }
    }

    // ── Cihaz yöneticisi (silme koruması; "lite" sürümde yok) ──

    private fun isAdminActive(): Boolean = Protection.isAdminActive(this)

    private fun requestAdmin() {
        if (!Protection.available || Protection.isAdminActive(this)) return
        if (!Protection.requestAdmin(this)) toast("Bu telefonda cihaz yöneticisi ekranı açılamadı")
    }

    private fun removeAdmin() = Protection.removeAdmin(this)

    // ── Engelleyici aç / kapat ───────────────────────────────

    private fun onEnableToggled(checked: Boolean) {
        if (checked) {
            if (!accessibilityGranted()) {
                setChecked(binding.switchEnable, false)
                toast("Önce Erişilebilirlik izni verin")
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                return
            }
            prefs.isEnabled = true
            toast("Engelleyici aktif ✅")
            return
        }

        // Kapatmak istiyor
        if (prefs.isLocked) {
            setChecked(binding.switchEnable, true)
            toast("Bugünkü süren doldu, 03:00'e kadar kapatılamaz 🔒")
            return
        }
        if (prefs.hardcore) {
            // Önce açık tut, doğrulama geçilirse kapat
            setChecked(binding.switchEnable, true)
            challenge.start("engelleyiciyi kapatmak") {
                prefs.isEnabled = false
                setChecked(binding.switchEnable, false)
                toast("Engelleyici kapalı")
            }
            return
        }
        prefs.isEnabled = false
        toast("Engelleyici kapalı")
    }

    // ── Hardcore mod ─────────────────────────────────────────

    private fun onHardcoreToggled(checked: Boolean) {
        if (checked) {
            prefs.hardcore = true
            if (prefs.protectionActive) {
                // Yönetici izni ekranı açılırken koruma 60 sn bekler
                prefs.guardGraceUntil = System.currentTimeMillis() + 60_000L
                requestAdmin()
            }
            updateUi()
            toast("Hardcore mod açık 💀")
            return
        }
        // Hardcore'u kapatmak da zorlu
        setChecked(binding.switchHardcore, true)
        challenge.start("hardcore modu kapatmak") {
            prefs.hardcore = false
            removeAdmin()
            setChecked(binding.switchHardcore, false)
            updateUi()
            toast("Hardcore mod kapalı")
        }
    }

    // ── Silme koruması aç / kapat ────────────────────────────

    private fun onProtectionToggled(checked: Boolean) {
        if (checked) {
            prefs.uninstallProtection = true
            if (prefs.hardcore) {
                prefs.guardGraceUntil = System.currentTimeMillis() + 60_000L
                requestAdmin()
            }
            updateUi()
            toast(if (prefs.hardcore) "Silme koruması açık 🔐" else "Silme koruması açık (hardcore açılınca geçerli olur)")
            return
        }
        // Kapatmak gevşetmedir: hardcore açıksa zorlu doğrulama
        if (prefs.hardcore) {
            setChecked(binding.switchUninstall, true)
            challenge.start("silme korumasını kapatmak") {
                prefs.uninstallProtection = false
                removeAdmin()
                updateUi()
                toast("Silme koruması kapalı")
            }
            return
        }
        prefs.uninstallProtection = false
        removeAdmin()
        updateUi()
        toast("Silme koruması kapalı")
    }

    // ── Günlük süre sınırı aç / kapat ────────────────────────

    private fun onLimitToggled(checked: Boolean) {
        if (!checked) {
            // Sınırı kapatmak daha sıkı: tam engel
            prefs.limitEnabled = false
            updateUi()
            toast("Tam engel modu: Reels/Shorts/TikTok tamamen kapalı 🚫")
            return
        }
        // Sınırı açmak (süre hakkı vermek) gevşetmedir
        if (prefs.hardcore) {
            setChecked(binding.switchLimit, false)
            challenge.start("günlük süre hakkını açmak") {
                prefs.limitEnabled = true
                updateUi()
                toast("Günlük süre sınırı açık ⏱️")
            }
            return
        }
        prefs.limitEnabled = true
        updateUi()
        toast("Günlük süre sınırı açık ⏱️")
    }

    private fun onSaveLimit() {
        if (!prefs.limitEnabled) {
            toast("Önce günlük süre sınırını aç")
            return
        }
        if (prefs.isLocked) {
            toast("Süren doldu, ayar 03:00'ten sonra değişir 🔒")
            binding.etLimit.setText(prefs.limitMinutes.toString())
            return
        }
        val v = binding.etLimit.text.toString().trim().toIntOrNull()
        if (v == null || v < PrefsManager.MIN_LIMIT || v > PrefsManager.MAX_LIMIT) {
            toast("1 ile 60 arasında bir değer gir")
            binding.etLimit.setText(prefs.limitMinutes.toString())
            return
        }
        if (v > prefs.limitMinutes && prefs.hardcore) {
            // Süreyi artırmak gevşetmedir
            challenge.start("sınırı $v dakikaya çıkarmak", onCancel = {
                binding.etLimit.setText(prefs.limitMinutes.toString())
            }) {
                prefs.limitMinutes = v
                updateUi()
                toast("Günlük sınır $v dakika olarak kaydedildi ✅")
            }
            return
        }
        prefs.limitMinutes = v
        updateUi()
        toast("Günlük sınır $v dakika olarak kaydedildi ✅")
    }

    // ── Ekranı güncelle ──────────────────────────────────────

    private fun updateUi() {
        val granted = accessibilityGranted()
        binding.tvAccessStatus.text = if (granted)
            "✅ Erişilebilirlik izni verildi"
        else
            "⚠️ Erişilebilirlik izni gerekli — butona bas"

        setChecked(binding.switchEnable, prefs.isEnabled && granted)
        setChecked(binding.switchHardcore, prefs.hardcore)
        setChecked(binding.switchLimit, prefs.limitEnabled)
        setChecked(binding.switchUninstall, prefs.uninstallProtection)
        val protVisible = if (Protection.available) View.VISIBLE else View.GONE
        binding.rowUninstall.visibility = protVisible
        binding.tvUninstallDesc.visibility = protVisible

        binding.tvStats.text = prefs.statsSummary()

        if (!Protection.available || !prefs.hardcore) {
            binding.tvHardcoreStatus.visibility = View.GONE
        } else {
            binding.tvHardcoreStatus.visibility = View.VISIBLE
            binding.tvHardcoreStatus.text = when {
                !prefs.uninstallProtection -> "🔓 Silme koruması kapalı (ayardan kapatıldı)"
                isAdminActive() -> "🔐 Silme koruması aktif"
                else -> "🔓 Silme koruması için cihaz yöneticisi izni gerekli — buraya dokun"
            }
        }

        val editable = prefs.limitEnabled && !prefs.isLocked
        binding.etLimit.isEnabled = editable
        binding.btnSave.isEnabled = editable
        if (!binding.etLimit.hasFocus()) binding.etLimit.setText(prefs.limitMinutes.toString())
    }

    private fun accessibilityGranted(): Boolean {
        val me = ComponentName(this, BlockerService::class.java)
        val enabled = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == me }
    }
}
