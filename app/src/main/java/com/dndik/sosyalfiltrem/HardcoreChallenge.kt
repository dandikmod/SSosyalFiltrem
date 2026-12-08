package com.dndik.sosyalfiltrem

import android.content.DialogInterface
import android.text.InputType
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import java.util.Locale
import kotlin.random.Random

/**
 * Hardcore mod doğrulaması:
 *  1) Aşağılayıcı cümleyi (noktalama ve harf büyüklüğü dahil) aynen yaz
 *  2) Zor bir matematik sorusunu çöz (uygulamadan çıkarsan soru değişir)
 *  3) Üç kez "Emin misin?" sorusuna "eminim" yaz
 * Herhangi bir adımda "Vazgeç" denirse işlem iptal olur.
 */
class HardcoreChallenge(private val activity: AppCompatActivity) {

    companion object {
        const val INSULT =
            "Sen kendini sınırlayamayan zayıf bir insansın. " +
            "Hayatta hiçbir başarın yok, bu yüzden küçücük bir ekrana sığınıyorsun. " +
            "Bunu yaparsan beş dakika sonra pişman olacaksın, ama yine de kendine söz geçiremeyeceksin."
    }

    // Açık olan matematik penceresi (uygulamadan çıkınca soruyu değiştirmek için)
    private var mathDialog: AlertDialog? = null
    private var mathRestart: (() -> Unit)? = null
    private var leftWhileMath = false

    /** Kullanıcı uygulamadan çıktı (başka uygulama, ana ekran, ekran kapanması...) */
    fun onAppLeft() {
        if (mathDialog?.isShowing == true) leftWhileMath = true
    }

    /** Kullanıcı geri döndü: matematik sorusu açıksa yeni soruyla değiştir */
    fun onAppReturned() {
        val dlg = mathDialog ?: return
        if (!leftWhileMath || !dlg.isShowing) return
        leftWhileMath = false
        val restart = mathRestart
        Toast.makeText(activity, "Uygulamadan çıktın, yeni soru geliyor", Toast.LENGTH_SHORT).show()
        dlg.dismiss()
        restart?.invoke()
    }

    fun start(what: String, onCancel: () -> Unit = {}, onSuccess: () -> Unit) {
        stepText(what, onCancel, onSuccess)
    }

    /** Büyük/küçük harf, noktalama ve Türkçe karakter farklarını yok sayar (sadece "eminim" için) */
    private fun norm(s: String): String =
        s.lowercase(Locale("tr"))
            .replace('ı', 'i').replace('ş', 's').replace('ğ', 'g')
            .replace('ü', 'u').replace('ö', 'o').replace('ç', 'c')
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()

    /** Baştaki/sondaki boşlukları ve art arda boşlukları temizler; başka hiçbir şeyi değiştirmez */
    private fun tidy(s: String): String = s.trim().replace(Regex("\\s+"), " ")

    private fun ask(
        title: String,
        message: String,
        inputType: Int,
        hint: String,
        onCancel: () -> Unit,
        check: (String) -> Boolean,
        failMsg: String,
        restartOnFail: (() -> Unit)? = null,
        onPass: () -> Unit
    ): AlertDialog {
        val et = EditText(activity).apply {
            this.inputType = inputType
            this.hint = hint
        }
        val pad = (20 * activity.resources.displayMetrics.density).toInt()
        val box = FrameLayout(activity).apply {
            setPadding(pad, 0, pad, 0)
            addView(
                et,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            )
        }
        val dlg = AlertDialog.Builder(activity)
            .setTitle(title)
            .setMessage(message)
            .setView(box)
            .setPositiveButton("Devam", null)
            .setNegativeButton("Vazgeç") { _, _ -> onCancel() }
            .setCancelable(false)
            .create()
        dlg.setOnShowListener {
            dlg.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                if (check(et.text.toString())) {
                    dlg.dismiss()
                    onPass()
                } else {
                    Toast.makeText(activity, failMsg, Toast.LENGTH_SHORT).show()
                    if (restartOnFail != null) {
                        dlg.dismiss()
                        restartOnFail.invoke()
                    }
                }
            }
        }
        dlg.setOnDismissListener {
            if (mathDialog === dlg) {
                mathDialog = null
                mathRestart = null
                leftWhileMath = false
            }
        }
        dlg.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        dlg.show()
        return dlg
    }

    // ── Adım 1: cümleyi yaz ──────────────────────────────────
    private fun stepText(what: String, onCancel: () -> Unit, onSuccess: () -> Unit) {
        ask(
            title = "Adım 1/3: Cümleyi yaz",
            message = "$what için önce şu metni noktalama işaretleri ve büyük/küçük harfler dahil AYNEN yazman gerekiyor:\n\n\"$INSULT\"",
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or
                    InputType.TYPE_TEXT_FLAG_MULTI_LINE,
            hint = "Metni buraya yaz",
            onCancel = onCancel,
            check = { tidy(it) == INSULT },
            failMsg = "Metin aynı değil. Noktalama ve harflere dikkat et"
        ) { stepMath(what, onCancel, onSuccess) }
    }

    // ── Adım 2: zor matematik sorusu ─────────────────────────

    /** Rastgele zor bir işlem üretir: (yazılışı, cevabı) */
    private fun newMath(): Pair<String, Int> = when (Random.nextInt(3)) {
        0 -> {
            val a = Random.nextInt(23, 69)
            val b = Random.nextInt(12, 40)
            val c = Random.nextInt(14, 50)
            val d = Random.nextInt(11, 30)
            "$a × $b + $c × $d" to (a * b + c * d)
        }
        1 -> {
            val a = Random.nextInt(120, 390)
            val b = Random.nextInt(140, 460)
            val c = Random.nextInt(12, 38)
            val d = Random.nextInt(300, 990)
            "($a + $b) × $c − $d" to ((a + b) * c - d)
        }
        else -> {
            // a × b en az 943, c × d en fazla 936: sonuç hep pozitif
            val a = Random.nextInt(41, 100)
            val b = Random.nextInt(23, 60)
            val c = Random.nextInt(12, 40)
            val d = Random.nextInt(11, 25)
            "$a × $b − $c × $d" to (a * b - c * d)
        }
    }

    private fun stepMath(what: String, onCancel: () -> Unit, onSuccess: () -> Unit) {
        val (expr, answer) = newMath()
        val dlg = ask(
            title = "Adım 2/3: Matematik",
            message = "Şunu zihinden hesapla:\n\n$expr = ?\n\nUygulamadan çıkarsan soru değişir.",
            inputType = InputType.TYPE_CLASS_NUMBER,
            hint = "Cevap",
            onCancel = onCancel,
            check = { it.trim().toIntOrNull() == answer },
            failMsg = "Yanlış! Yeni soru geliyor",
            restartOnFail = { stepMath(what, onCancel, onSuccess) }
        ) { stepConfirm(1, what, onCancel, onSuccess) }
        mathDialog = dlg
        mathRestart = { stepMath(what, onCancel, onSuccess) }
        leftWhileMath = false
    }

    // ── Adım 3: 3 kez "eminim" ───────────────────────────────
    private fun stepConfirm(i: Int, what: String, onCancel: () -> Unit, onSuccess: () -> Unit) {
        val titles = listOf(
            "Adım 3/3: Emin misin? (1/3)",
            "Gerçekten emin misin? (2/3)",
            "Son kez soruyorum, emin misin? (3/3)"
        )
        ask(
            title = titles[i - 1],
            message = "$what istediğine emin misin?\n\nOnaylamak için \"eminim\" yaz.",
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS,
            hint = "eminim",
            onCancel = onCancel,
            check = { norm(it) == "eminim" },
            failMsg = "\"eminim\" yazman gerekiyor"
        ) {
            if (i < 3) stepConfirm(i + 1, what, onCancel, onSuccess) else onSuccess()
        }
    }
}
