package com.dndik.sosyalfiltrem

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.widget.Toast
import java.util.Locale
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Instagram Reels, YouTube Shorts ve TikTok algılanınca kullanıcıyı geri atar.
 *
 * Önce uygulamanın ana sayfa sekmesine tıklamayı dener, olmazsa GERİ tuşu,
 * hâlâ içerikteyse (art arda başarısızlık) telefonun ana ekranına gider.
 */
class BlockerService : AccessibilityService() {

    private lateinit var prefs: PrefsManager
    private val handler = Handler(Looper.getMainLooper())

    private var lastCheckMs = 0L
    private var lastBlockMs = 0L
    private var consecutiveBlocks = 0

    companion object {
        const val IG_PKG = "com.instagram.android"
        const val YT_PKG = "com.google.android.youtube"
        val TT_PKGS = setOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill")

        private const val CHECK_THROTTLE_MS = 250L   // aşırı sık ağaç taramasını önler
        private const val BLOCK_COOLDOWN_MS = 900L   // art arda aksiyonları önler
        private const val RESET_STREAK_MS = 4000L    // bu süre sonra sayaç sıfırlanır

        // Instagram — alt menü sekmeleri ve Reels izleyicisi
        val IG_VIEWER_IDS = listOf(
            "com.instagram.android:id/clips_viewer_view_pager",
            "com.instagram.android:id/clips_viewer_pager"
        )
        const val IG_REELS_TAB_ID = "com.instagram.android:id/clips_tab"
        const val IG_HOME_TAB_ID = "com.instagram.android:id/feed_tab"
        val IG_OTHER_TAB_IDS = listOf(
            "com.instagram.android:id/feed_tab",
            "com.instagram.android:id/search_tab",
            "com.instagram.android:id/direct_tab",
            "com.instagram.android:id/profile_tab"
        )

        // YouTube — Shorts oynatıcı alanları
        val YT_VIEWER_IDS = listOf(
            "com.google.android.youtube:id/reel_player_page_container",
            "com.google.android.youtube:id/reel_watch_fragment_root",
            "com.google.android.youtube:id/shorts_player_view"
        )
        val YT_HOME_LABELS = listOf("Home", "Ana Sayfa", "Ana sayfa")
    }

    /** Son engellemenin nedeni (uygulamada gösterilir, hata ayıklamak için) */
    private var reason = ""

    // Silme koruması (yalnızca "full" sürümde işlev görür)
    private val settingsGuard by lazy { SettingsGuard(this, prefs) }

    // ─── Süre takibi ─────────────────────────────────────────────────────────
    private var sessionRunning = false
    private var lastTickMs = 0L
    private var misses = 0

    private val tick = object : Runnable {
        override fun run() {
            if (!sessionRunning) return
            val now = SystemClock.elapsedRealtime()
            val elapsed = (now - lastTickMs).coerceIn(0L, 3000L)
            lastTickMs = now

            if (!prefs.isEnabled || !prefs.limitEnabled || !isScreenOn()) { endSession(); return }

            val root = rootInActiveWindow
            val pkg = root?.packageName?.toString()
            val stillIn = root != null && pkg != null && isTracked(pkg) && detect(pkg, root)

            if (!stillIn) {
                // Kısa kesintilere (ekran geçişi vb.) 2 sn tolerans
                misses++
                if (misses >= 2) endSession() else handler.postDelayed(this, 1000)
                return
            }
            misses = 0

            prefs.addUsedMillis(elapsed)
            if (prefs.limitReached()) {
                prefs.lock()
                endSession()
                block(pkg!!, root!!)
                return
            }
            handler.postDelayed(this, 1000)
        }
    }

    private fun startSession() {
        if (sessionRunning) return
        sessionRunning = true
        misses = 0
        lastTickMs = SystemClock.elapsedRealtime()
        handler.postDelayed(tick, 1000)
    }

    private fun endSession() {
        sessionRunning = false
        handler.removeCallbacks(tick)
    }

    private fun isScreenOn(): Boolean =
        (getSystemService(Context.POWER_SERVICE) as PowerManager).isInteractive

    private fun isTracked(pkg: String) = pkg == IG_PKG || pkg == YT_PKG || pkg in TT_PKGS

    private fun detect(pkg: String, root: AccessibilityNodeInfo): Boolean = when {
        pkg == IG_PKG -> isInstagramReels(root)
        pkg == YT_PKG -> isYouTubeShorts(root)
        else -> isTikTokFeed(root)
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        prefs = PrefsManager(applicationContext)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (!::prefs.isInitialized) prefs = PrefsManager(applicationContext)

        val pkg = event.packageName?.toString() ?: return

        // Hardcore koruması: uygulamayı silme / devre dışı bırakma ekranlarını engelle
        if (settingsGuard.isGuardPackage(pkg)) {
            if (prefs.protectionActive) settingsGuard.check()
            return
        }

        if (!prefs.isEnabled) return
        if (!isTracked(pkg)) return

        val now = SystemClock.uptimeMillis()
        if (now - lastCheckMs < CHECK_THROTTLE_MS) return
        lastCheckMs = now

        val root = rootInActiveWindow ?: return
        if (root.packageName?.toString() != pkg) return

        // Reels/Shorts/TikTok değilse bir şey yapma (süre sayacını tick sonlandırır)
        if (!detect(pkg, root)) return

        if (!prefs.limitEnabled || prefs.isLocked) {
            // Tam engel modu ya da günlük süre bitti: her girişte geri at
            endSession()
            block(pkg, root)
        } else {
            // Süre hakkı var: izlemeye izin ver ve süreyi say
            startSession()
        }
    }

    // ─── Tespit ──────────────────────────────────────────────────────────────
    //
    // Yanlış alarmı önlemek için sıkı kurallar:
    //  • Instagram'da başka bir alt sekme (ana sayfa, arama, mesajlar, profil) seçiliyse ASLA engelleme.
    //  • Buton sütunu yöntemi: sağ kenarda, uzun bir dikey sütunda en az 4 farklı aksiyon butonu.

    private val igGroups = listOf(
        listOf("Like", "Beğen"),
        listOf("Comment", "Yorum"),
        listOf("Repost", "Yeniden paylaş"),
        listOf("Share", "Send", "Paylaş"),
        listOf("Save", "Kaydet")
    )
    private val ytGroups = listOf(
        listOf("Like", "Beğen"),
        listOf("Dislike", "Beğenme"),
        listOf("Comment", "Yorum"),
        listOf("Share", "Paylaş"),
        listOf("Remix", "Remiks")
    )
    private val ttGroups = listOf(
        listOf("Like", "Beğen"),
        listOf("Comment", "Yorum"),
        listOf("Share", "Paylaş"),
        listOf("Favorite", "Favori", "Save", "Kaydet", "Bookmark")
    )

    private fun isInstagramReels(root: AccessibilityNodeInfo): Boolean {
        // Başka bir sekme seçiliyse kesinlikle Reels değil
        for (id in IG_OTHER_TAB_IDS) {
            if (root.findAccessibilityNodeInfosByViewId(id).any { it.isSelected }) return false
        }
        // Hikaye izleyici veya mesaj yazma alanı varsa Reels değildir
        if (isInstagramStory(root)) return false
        if (root.findAccessibilityNodeInfosByViewId(IG_REELS_TAB_ID).any { it.isSelected }) {
            reason = "IG: Reels sekmesi seçili"; return true
        }
        if (IG_VIEWER_IDS.any { hasViewId(root, it) }) { reason = "IG: Reels oynatıcı ID"; return true }
        if (hasVerticalActionRail(root, igGroups, minGroups = 4)) { reason = "IG: buton sütunu"; return true }
        return false
    }

    private val storyWords = listOf("Send message", "Mesaj gönder", "Mesaj yaz", "Reply to", "Yanıtla")

    /** Hikaye görüntüleyici (reel_viewer*) ya da mesaj/yanıt kutusu var mı? */
    private fun isInstagramStory(root: AccessibilityNodeInfo): Boolean {
        var found = false
        fun walk(n: AccessibilityNodeInfo, d: Int) {
            if (found || d > 30) return
            val id = n.viewIdResourceName
            if (id != null && (id.contains("reel_viewer") || id.contains("story_viewer"))) { found = true; return }
            if (n.isEditable) { found = true; return }
            val label = (n.contentDescription ?: n.text)?.toString()
            if (!label.isNullOrEmpty() && label.length < 40 && storyWords.any { label.contains(it, ignoreCase = true) }) {
                found = true; return
            }
            for (i in 0 until n.childCount) { val c = n.getChild(i) ?: continue; walk(c, d + 1) }
        }
        walk(root, 0)
        return found
    }

    private fun isYouTubeShorts(root: AccessibilityNodeInfo): Boolean {
        if (YT_VIEWER_IDS.any { hasViewId(root, it) }) { reason = "YT: Shorts oynatıcı ID"; return true }
        if (hasVerticalActionRail(root, ytGroups, minGroups = 4)) { reason = "YT: buton sütunu"; return true }
        return false
    }

    private val ttTabLabels = listOf(
        "For You", "Sana Özel", "Following", "Takip Ediliyor", "Home", "Ana Sayfa", "Friends", "Arkadaşlar"
    )

    private fun isTikTokFeed(root: AccessibilityNodeInfo): Boolean {
        // Kural 1: akış sekmesi (Ana Sayfa / Sana Özel / Takip Ediliyor) seçili
        if (findNode(root) { n ->
                n.isSelected && (n.text ?: n.contentDescription)?.toString()?.trim()?.let { t ->
                    t.length < 25 && ttTabLabels.any { it.equals(t, ignoreCase = true) }
                } == true
            }) { reason = "TT: akış sekmesi seçili"; return true }
        // Kural 2: sağda dikey buton sütunu (TikTok etiketleri uzun olabilir)
        if (hasVerticalActionRail(root, ttGroups, minGroups = 3, maxLabelLen = 90)) {
            reason = "TT: buton sütunu"; return true
        }
        // Engellemedi: ne gördüğünü kaydet (hata ayıklama)
        recordSeen(root)
        return false
    }

    private fun findNode(node: AccessibilityNodeInfo, depth: Int = 0, pred: (AccessibilityNodeInfo) -> Boolean): Boolean {
        if (depth > 30) return false
        if (pred(node)) return true
        for (i in 0 until node.childCount) {
            val c = node.getChild(i) ?: continue
            if (findNode(c, depth + 1, pred)) return true
        }
        return false
    }

    /** Seçili düğümlerin ve sağ kenardaki etiketlerin kısa özetini kaydeder */
    private fun recordSeen(root: AccessibilityNodeInfo) {
        val w = resources.displayMetrics.widthPixels
        val sel = linkedSetOf<String>()
        val right = linkedSetOf<String>()
        fun walk(n: AccessibilityNodeInfo, d: Int) {
            if (d > 30 || (sel.size > 6 && right.size > 8)) return
            val label = (n.text ?: n.contentDescription)?.toString()?.trim()
            if (!label.isNullOrEmpty()) {
                val short = label.take(24)
                if (n.isSelected && sel.size <= 6) sel.add(short)
                val r = Rect(); n.getBoundsInScreen(r)
                if (!r.isEmpty && r.centerX() > w * 0.75f && right.size <= 8) right.add(short)
            }
            for (i in 0 until n.childCount) { val c = n.getChild(i) ?: continue; walk(c, d + 1) }
        }
        walk(root, 0)
        prefs.lastSeen = "Seçili: ${sel.joinToString(" | ")}\nSağda: ${right.joinToString(" | ")}"
    }

    /** Sağda, uzun bir dikey sütunda, en az [minGroups] farklı aksiyon butonu var mı? */
    private fun hasVerticalActionRail(
        root: AccessibilityNodeInfo,
        groups: List<List<String>>,
        minGroups: Int,
        maxLabelLen: Int = 30
    ): Boolean {
        val dm = resources.displayMetrics
        val w = dm.widthPixels
        val h = dm.heightPixels
        val firstRect = arrayOfNulls<Rect>(groups.size)

        fun walk(node: AccessibilityNodeInfo, depth: Int) {
            if (depth > 30) return
            val label = (node.contentDescription ?: node.text)?.toString()
            if (!label.isNullOrEmpty() && label.length < maxLabelLen) {
                for (i in groups.indices) {
                    if (firstRect[i] == null && groups[i].any { label.contains(it, ignoreCase = true) }) {
                        val r = Rect()
                        node.getBoundsInScreen(r)
                        if (!r.isEmpty && r.centerX() > w * 0.75f) firstRect[i] = r
                    }
                }
            }
            for (i in 0 until node.childCount) {
                val c = node.getChild(i) ?: continue
                walk(c, depth + 1)
            }
        }
        walk(root, 0)

        val rects = firstRect.filterNotNull()
        if (rects.size < minGroups) return false

        // Aynı dikey sütunda mı?
        val xs = rects.map { it.centerX() }
        if (xs.max() - xs.min() > w * 0.12f) return false

        // Üst üste ve sütun uzun mu?
        val ys = rects.map { it.centerY() }.sorted()
        for (i in 1 until ys.size) if (ys[i] - ys[i - 1] < h * 0.04f) return false
        if (ys.last() - ys.first() < h * 0.25f) return false

        return true
    }

    private fun hasViewId(root: AccessibilityNodeInfo, id: String): Boolean =
        root.findAccessibilityNodeInfosByViewId(id).isNotEmpty()

    // ─── Engelleme ───────────────────────────────────────────────────────────

    private fun block(pkg: String, root: AccessibilityNodeInfo) {
        val now = SystemClock.uptimeMillis()
        if (now - lastBlockMs < BLOCK_COOLDOWN_MS) return
        consecutiveBlocks = if (now - lastBlockMs > RESET_STREAK_MS) 1 else consecutiveBlocks + 1
        lastBlockMs = now
        prefs.incrementCount()
        prefs.lastReason = if (pkg == IG_PKG) "$reason [${idSample(root)}]" else reason

        when {
            consecutiveBlocks >= 4 -> {
                // Geri tuşu işe yaramıyor: telefonun ana ekranına çık
                performGlobalAction(GLOBAL_ACTION_HOME)
                consecutiveBlocks = 0
            }
            tryClickHomeTab(pkg, root) -> Unit
            else -> performGlobalAction(GLOBAL_ACTION_BACK)
        }
    }

    /** Hata ayıklama: ekrandaki "viewer/clips/reel" içeren görünüm ID'lerinin kısa örneği */
    private fun idSample(root: AccessibilityNodeInfo): String {
        val ids = linkedSetOf<String>()
        fun walk(n: AccessibilityNodeInfo, d: Int) {
            if (d > 30 || ids.size >= 6) return
            n.viewIdResourceName?.substringAfter(":id/")?.let {
                if (it.contains("viewer") || it.contains("clips") || it.contains("reel")) ids.add(it)
            }
            for (i in 0 until n.childCount) { val c = n.getChild(i) ?: continue; walk(c, d + 1) }
        }
        walk(root, 0)
        return ids.joinToString(",")
    }

    private fun tryClickHomeTab(pkg: String, root: AccessibilityNodeInfo): Boolean {
        // Sadece ilk denemede ana sayfa sekmesine tıkla; sonrasında GERİ'ye düş
        if (consecutiveBlocks > 1) return false
        val target: AccessibilityNodeInfo? = when (pkg) {
            IG_PKG -> root.findAccessibilityNodeInfosByViewId(IG_HOME_TAB_ID).firstOrNull()
            YT_PKG -> YT_HOME_LABELS.firstNotNullOfOrNull { label ->
                root.findAccessibilityNodeInfosByText(label).firstOrNull { it.isClickable || it.parent?.isClickable == true }
            }
            else -> null
        }
        val clickable = generateSequence(target) { it.parent }.take(4).firstOrNull { it.isClickable }
        return clickable?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        endSession()
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}
