# SosyalFiltrem 🛡️

Instagram Reels, YouTube Shorts ve TikTok akışına girdiğinde seni geri atan Android uygulaması.

## Özellikler
- Reels / Shorts / TikTok'a girince ana sayfaya geri atar
- İsteğe bağlı günlük süre sınırı (1-60 dk). Sadece bu içeriklerde geçen süre sayılır, her gece 03:00'te sıfırlanır
- Sınır kapalıysa tam engel: hiç kaydıramazsın
- Hardcore mod: engelleyiciyi kapatmak için cümle yaz + matematik sorusu çöz + 3 kez "eminim" de. Matematik sorusu zordur ve uygulamadan çıkarsan değişir. İsteğe bağlı "Silme koruması" ayarı açıkken uygulama silinemez (cihaz yöneticisi) ve ayarlardan kaldırma ekranları engellenir

## Kurulum
1. **Releases** sayfasından en son `SosyalFiltrem.apk` dosyasını indir.
2. İstenirse "Bilinmeyen kaynaklardan yüklemeye izin ver" seçeneğini aç.
3. Play Protect uyarı verirse "Yine de yükle" de.
4. Android 13+ : Ayarlar → Uygulamalar → SosyalFiltrem → ⋮ → **Kısıtlanmış ayarlara izin ver**.
5. Ayarlar → Erişilebilirlik → SosyalFiltrem'i aç.
6. Pil ayarlarında uygulamaya "sınırlama yok" ver (özellikle Vivo, Xiaomi, Oppo, Samsung).

## Sürümler
- **SosyalFiltrem.apk** (full): hardcore modda isteğe bağlı silme koruması (cihaz yöneticisi) içerir.
- **SosyalFiltrem-Lite.apk**: silme koruması hiç yok. Cihaz yöneticisi izni istemez, Play Protect'in engelleme ihtimali daha düşüktür. Ayrı paket adıyla kurulur, ikisini birlikte kurma.

## Gizlilik
Uygulama internet izni istemez ve hiçbir veri toplamaz. Erişilebilirlik servisi yalnızca Instagram, YouTube ve TikTok ekranlarında Reels/Shorts/TikTok akışının açık olup olmadığını anlamak için kullanılır.

## Derleme
`.github/workflows/release.yml` ile GitHub Actions üzerinde imzalı APK üretilir.
Gerekli gizli anahtarlar: `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.
