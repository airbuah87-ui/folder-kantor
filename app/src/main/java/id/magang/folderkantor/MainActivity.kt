package id.magang.folderkantor

import android.annotation.SuppressLint
import android.app.Activity
import android.app.DownloadManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature

/**
 * Folder Kantor — PoC v6 HANDLER UPLOAD + DOWNLOAD, 0.6.0-poc.
 *
 * LAPORAN DARI HP GURU (3 Des 2026 16:01 WIB, dari dalam aplikasi):
 * "Tidak bisa mengunduh dan tidak bisa tap kirim gambar." Ini BUKAN
 * bug di v5.1 — handler upload/download memang SENGAJA ditahan untuk
 * v6. Use case awal proyek ini: "cari solusi, screenshot, antar file
 * antar kompartemen" — v6 adalah fitur itu.
 *
 * v6 (satu fitur besar, sepasang — pola v1, disesuaikan arsitektur v5):
 * - FILE CHOOSER (upload / kirim gambar): WebChromeClient
 *   .onShowFileChooser di KEDUA tab -> pemilih file sistem via
 *   ACTION_GET_CONTENT + EXTRA_ALLOW_MULTIPLE (multi-file seperti v1)
 *   -> URI terpilih dikembalikan ke ValueCallback TAB PEMINTA (satu
 *   callback aktif yang disimpan + dijawab di onActivityResult).
 *   BATAL = array kosong (BUKAN null) supaya halaman tidak menggantung
 *   (pelajaran v1). API klasik startActivityForResult — BUKAN
 *   registerForActivityResult (tidak tersedia di Activity polos;
 *   lihat catatan arsitektur di pendingFileCallback).
 * - DOWNLOAD HANDLER: WebView.setDownloadListener di KEDUA tab ->
 *   DownloadManager.Request ke URL itu, teruskan cookie DARI PROFIL
 *   TAB ITU (profile.cookieManager.getCookie) + User-Agent WebView,
 *   simpan ke folder Download publik, notifikasi selesai standar +
 *   toast. Cookie tidak pernah dicampur antar profil. Tanpa izin
 *   baru: DownloadManager menulis ke Download publik tanpa
 *   WRITE_EXTERNAL_STORAGE di API 29+.
 *
 * Folder Kantor — PoC v5.1 PATCH SESI (flush cookie), 0.5.1-poc.
 *
 * v5 LOLOS di A35 (3 Des 2026): tab bar + isolasi profil + login
 * bersamaan jalan. TAPI: kalau aplikasi ditutup, harus login lagi —
 * melanggar spesifikasi ("tetap login setelah aplikasi ditutup paksa").
 *
 * DIAGNOSIS (bug sesi v5.1): v1/v2 PUNYA cookie flush on pause /
 * page-finish. Penulisan ulang telanjang v3 MENGHAPUS seluruh kode
 * CookieManager — dan v4/v5 tidak pernah mengembalikannya. v5 hanya
 * memakai profile.cookieManager untuk setAcceptThirdPartyCookies,
 * TANPA flush di mana pun. Akibatnya cookie sesi hanya hidup di
 * memori WebView; saat proses mati, cookie yang belum tertulis ke
 * disk hilang — buka lagi = halaman login. CookieManager.flush()
 * menulis semua cookie ke penyimpanan persisten; tanpa itu tidak ada
 * jaminan cookie selamat dari kematian proses.
 *
 * PERBAIKAN v5.1 (kecil, tanpa fitur baru): CookieManager tiap profil
 * DISIMPAN per tab (bukan lagi variabel lokal setupTab), lalu di-flush
 * di DUA titik — (a) onPause() activity untuk kedua profil, (b)
 * onPageFinished() tiap tab untuk profil tab itu. Titik (b) menutup
 * celah tutup-paksa dari Settings, yang tidak memanggil onPause.
 * Flush SELALU dari profile.cookieManager — JANGAN PERNAH
 * CookieManager.getInstance() global (cacat v1). Tiap flush dalam
 * try/catch: flush tidak boleh crash aplikasi.
 *
 * CATATAN: bila sesi muse.ai ternyata disimpan di localStorage /
 * IndexedDB bukan cookie, flush tidak menolong. Pengaturan
 * persistensi sudah diverifikasi: domStorageEnabled = true di kedua
 * WebView (utama + jendela sementara), setDatabaseEnabled tidak pernah
 * dimatikan (default true), dan TIDAK ADA pemanggilan clear-data di
 * mana pun (no clearCache / clearFormData / removeAllCookies /
 * removeSessionCookies / deleteDatabase / clearHistory).
 *
 * Yang TETAP dari v5: tab bar + isolasi profil + containment v4 +
 * penangkap crash (FolderKantorApp -> CrashCatcher) + Activity polos
 * + izin INTERNET saja. v6: upload/download file ADA (lihat atas).
 *
 * v4 LOLOS di A35 (3 Des 2026): crash tidak ada, containment beres
 * (muse.ai tinggal di dalam aplikasi, tidak bocor ke Chrome). Tapi
 * TIDAK ADA TAB sama sekali — aplikasi tampil satu WebView full-screen.
 * v5 menambahkan tab bar + isolasi profil (satu paket, sepasang).
 *
 * CATATAN JUJUR TENTANG BISEKSI v3 (jangan diklaim lain): v3 menghilangkan
 * crash dengan mencabut BEBERAPA hal sekaligus — mekanisme profil +
 * AppCompatActivity + inflate layout XML. Jadi biseksi v3 sebenarnya
 * TERCAMPUR: belum terbukti profilnya yang bersalah. v5 ini justru
 * eksperimen terkontrolnya: v5 menambahkan KEMBALI hanya profilnya saja
 * (tetap Activity polos + WebView dibuat di kode, tanpa inflate layout
 * di jalur utama). Bila v5 bisa dibuka dengan kedua profil, profil
 * terbukti tidak bersalah; bila v5 crash saat dibuka, penangkap crash
 * (masih terpasang di Application.onCreate) akan menangkap buktinya.
 *
 * DESAIN v5:
 * - Tab bar SELALU terlihat di atas: dua tab "Anak Magang" dan
 *   "Bang Buzz". Dibangun SECARA PROGRAMATIK (LinearLayout vertikal:
 *   bar tab di atas + FrameLayout container di bawah, weight 1) —
 *   tanpa inflate layout XML di jalur utama.
 * - Kedua WebView ditambahkan ke container SEKALI di awal dan tetap
 *   hidup di memori; pindah tab HANYA toggle visibility (VISIBLE/GONE)
 *   — tanpa remove/add, tanpa recreate, tanpa reload.
 * - Isolasi per tab: SATU profil bernama AndroidX WebKit per tab
 *   ("anak-magang", "bang-buzz"), dipasang SEBELUM pemuatan pertama:
 *   WebView dulu (try/catch) -> cek MULTI_PROFILE ->
 *   getOrCreateProfile -> WebViewCompat.setProfile -> cookieManager
 *   DARI PROFIL itu -> addView -> configure -> loadUrl.
 *   TANPA setDataDirectorySuffix di mana pun (mesin yang membunuh
 *   v1/v2 — jangan dihidupkan lagi).
 * - CookieManager KONSISTEN dari profil masing-masing — TIDAK PERNAH
 *   CookieManager.getInstance() global (cacat v1).
 * - GAGAL pasang profil BUKAN crash dan BUKAN fallback diam-diam:
 *   tab itu menampilkan layar error di tempatnya + tombol Coba lagi;
 *   tab satunya tetap jalan normal. Fallback ke WebView standar
 *   DILARANG — itu akan mencampur cookie antar tab.
 * - Containment v4 dipertahankan di KEDUA tab: ContainmentClient
 *   (shouldOverrideUrlLoading false untuk http/https, kedua overload)
 *   + WebChromeClient.onCreateWindow (jendela baru diteruskan ke
 *   WebView tab-nya sendiri). Tidak ada Intent.ACTION_VIEW / Custom Tab.
 * - Yang TETAP ADA dari v3/v4: penangkap crash di Application.onCreate
 *   (FolderKantorApp -> CrashCatcher, jejak ke Download + layar error),
 *   pembuatan WebView dalam try/catch, izin INTERNET saja, tanpa
 *   FLAG_SECURE, tanpa clear-data di mana pun (sesi login persisten).
 * - Yang SENGAJA BELUM ADA di v5: upload/download file (v6).
 */
class MainActivity : Activity() {

    companion object {
        const val HOME_URL = "https://muse.ai"
        const val EXTRA_RETRY = "retry_after_crash"
        const val FILE_PICKER_REQUEST = 1001
    }

    private data class TabDef(val label: String, val profileName: String)

    private val tabs = arrayOf(
        TabDef("Anak Magang", "anak-magang"),
        TabDef("Bang Buzz", "bang-buzz")
    )

    private lateinit var tabBar: LinearLayout
    private lateinit var container: FrameLayout
    private val tabButtons = arrayOfNulls<Button>(2)
    // Satu slot per tab: WebView yang hidup, ATAU error view bila setup
    // tab itu gagal. Keduanya selalu ada setelah setupTab — tidak ada slot
    // kosong, jadi tab bar tidak pernah kehilangan pasangannya.
    private val tabViews = arrayOfNulls<View>(2)
    private val tabWebViews = arrayOfNulls<WebView>(2)
    // v5.1 — CookieManager DARI PROFIL tiap tab, DISIMPAN (bukan variabel
    // lokal setupTab) supaya bisa di-flush di onPause + onPageFinished.
    // Tanpa ini cookie sesi hanya hidup di memori dan hilang saat proses
    // mati. JANGAN PERNAH diganti CookieManager.getInstance() global.
    private val tabCookieManagers = arrayOfNulls<CookieManager>(2)
    private var activeTab = 0

    // v6 — FILE CHOOSER: callback AKTIF yang menunggu hasil pemilih file.
    // onShowFileChooser dipanggil di WebChromeClient TAB PEMINTA; callback
    // yang disimpan itulah yang dijawab di onActivityResult — jadi hasil
    // selalu pulang ke tab yang benar, bukan ke tab yang sedang tampil.
    // Callback WebView WAJIB dijawab tepat sekali: BATAL = array kosong
    // (BUKAN null) supaya halaman tidak menggantung (pelajaran v1).
    // Permintaan baru membatalkan permintaan lama yang belum terjawab
    // (jawab kosong dulu) — dua callback terbuka = halaman menggantung.
    //
    // CATATAN ARSITEKTUR: MainActivity adalah android.app.Activity POLOS
    // (disiplin v3 — tanpa AppCompat/ComponentActivity), jadi
    // registerForActivityResult TIDAK TERSEDIA. Pemilih file memakai API
    // klasik startActivityForResult + onActivityResult (deprecated tapi
    // tetap berfungsi di semua API, termasuk 34). Ini disengaja, bukan
    // kelalaian — mengganti base activity hanya demi launcher modern
    // akan memasukkan variabel baru ke eksperimen crash.
    private var pendingFileCallback: ValueCallback<Array<Uri>>? = null
    private var pendingFileTab = -1

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Cadangan: bila android:name di manifest pernah terlepas, penangkap
        // tetap terpasang di sini (CrashCatcher.install idempotent).
        CrashCatcher.install(this)

        // Bila peluncuran sebelumnya crash, tampilkan jejak crash-nya
        // (bukan WebView) supaya penyebab asli bisa dilaporkan.
        val retry = intent?.getBooleanExtra(EXTRA_RETRY, false) == true
        if (!retry) {
            CrashCatcher.readTrace(this)?.let { trace ->
                showCrashScreen(trace)
                return
            }
        }
        CrashCatcher.deleteTrace(this)

        // --- UI dibangun SECARA PROGRAMATIK (tanpa inflate layout XML). ---
        val density = resources.displayMetrics.density
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        // Bar tab: SELALU terlihat di atas, dua nama persis spesifikasi.
        tabBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.rgb(0x21, 0x21, 0x21))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (56 * density).toInt()
            )
        }
        for (i in tabs.indices) {
            val btn = Button(this).apply {
                text = tabs[i].label
                textSize = 16f
                // Latar tombol diatur ulang oleh updateTabBar(); ini nilai awal.
                setBackgroundColor(Color.rgb(0x42, 0x42, 0x42))
                setTextColor(Color.rgb(0xE0, 0xE0, 0xE0))
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    1f
                )
                setOnClickListener { switchTab(i) }
            }
            tabButtons[i] = btn
            tabBar.addView(btn)
        }
        root.addView(tabBar)

        // Container: kedua WebView tinggal di sini, hidup bersamaan.
        container = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }
        root.addView(container)
        setContentView(root)

        // Setup kedua tab SEKALI di awal — keduanya hidup di memori.
        setupTab(0)
        setupTab(1)
        switchTab(0)
    }

    /**
     * Tombol kembali: mundur di riwayat WebView tab AKTIF bila bisa,
     * kalau tidak = tutup aplikasi. Override langsung (bukan
     * OnBackPressedDispatcher — Activity polos minSdk 26 bukan
     * LifecycleOwner, dan getOnBackPressedDispatcher baru ada di API 33).
     */
    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        val wv = tabWebViews[activeTab]
        if (wv != null && wv.canGoBack()) wv.goBack() else super.onBackPressed()
    }

    /**
     * v6 — JAWABAN PEMILIH FILE (API klasik, lihat catatan arsitektur di
     * pendingFileCallback). Dipanggil saat pemilih file ditutup:
     * - OK + ClipData = beberapa file terpilih; OK + data.data = satu
     *   file; BATAL / data null = array KOSONG (BUKAN null) supaya
     *   halaman tidak menggantung.
     * - Jawaban dikirim ke callback yang disimpan onShowFileChooser —
     *   yaitu callback TAB PEMINTA, bukan tab yang sedang tampil.
     * - Callback dijawab tepat sekali lalu dibersihkan; menjawab dua
     *   kali atau tidak menjawab = halaman menggantung.
     */
    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != FILE_PICKER_REQUEST) return
        val cb = pendingFileCallback
        pendingFileCallback = null
        pendingFileTab = -1
        if (cb == null) return
        try {
            if (resultCode == RESULT_OK && data != null) {
                val uris = mutableListOf<Uri>()
                data.clipData?.let { clip ->
                    for (i in 0 until clip.itemCount) {
                        clip.getItemAt(i).uri?.let { uris.add(it) }
                    }
                }
                if (uris.isEmpty()) {
                    data.data?.let { uris.add(it) }
                }
                cb.onReceiveValue(uris.toTypedArray())
            } else {
                // Batal = array kosong. BUKAN null.
                cb.onReceiveValue(emptyArray())
            }
        } catch (_: Throwable) {
            try {
                cb.onReceiveValue(emptyArray())
            } catch (_: Throwable) {
                // Jangan pernah crash karena menjawab pemilih file.
            }
        }
    }

    /**
     * Setup SATU tab dari nol: buat WebView -> pasang profil -> addView ->
     * configure -> loadUrl. Gagal di titik mana pun = layar error di slot
     * tab itu (bukan crash, bukan fallback tanpa isolasi). Bisa dipanggil
     * ulang oleh tombol "Coba lagi" di layar error.
     */
    @SuppressLint("SetJavaScriptEnabled")
    private fun setupTab(index: Int) {
        // Bersihkan isi slot lama (WebView lama dihancurkan; error view lama
        // dilepas) sebelum membangun yang baru.
        tabViews[index]?.let { old ->
            container.removeView(old)
            tabViews[index] = null
        }
        tabWebViews[index]?.let { oldWv ->
            try {
                oldWv.destroy()
            } catch (_: Throwable) {
                // Jangan pernah crash karena membersihkan WebView lama.
            }
            tabWebViews[index] = null
        }
        // v5.1 — CookieManager tab lama ikut dibersihkan; setupTab di bawah
        // mengisinya kembali bila profil berhasil dipasang.
        tabCookieManagers[index] = null

        val def = tabs[index]
        val wv: WebView
        try {
            wv = WebView(this)
        } catch (t: Throwable) {
            showTabError(index, "WebView tidak bisa dibuat: " + t.javaClass.simpleName)
            return
        }

        // Profil dipasang SEBELUM WebView dipakai apa pun (belum addView,
        // belum load). Gagal = tab tidak dibuka sama sekali.
        val cookieManager = attachProfile(wv, def.profileName)
        if (cookieManager == null) {
            try {
                wv.destroy()
            } catch (_: Throwable) {
            }
            showTabError(
                index,
                "Isolasi profil \"" + def.profileName + "\" gagal dipasang " +
                    "(perangkat tidak mendukung multi-profile atau WebView " +
                    "menolak profil). Tab tidak dibuka — memakai WebView " +
                    "tanpa isolasi akan mencampur cookie dengan tab lain."
            )
            return
        }

        val s: WebSettings = wv.settings
        s.javaScriptEnabled = true
        s.domStorageEnabled = true
        // v4 containment: tanpa dua baris ini, window.open / target=_blank
        // tidak pernah memanggil onCreateWindow (diabaikan begitu saja).
        s.setSupportMultipleWindows(true)
        s.javaScriptCanOpenWindowsAutomatically = true

        // Cookie DARI PROFIL tab ini — jangan pernah yang global.
        cookieManager.setAcceptCookie(true)
        cookieManager.setAcceptThirdPartyCookies(wv, true)

        // v5.1 — SIMPAN CookieManager profil tab ini supaya bisa di-flush
        // di onPause + onPageFinished (sesi login harus selamat dari
        // kematian proses).
        tabCookieManagers[index] = cookieManager

        // v4 — PENAHANAN: client dipasang SEBELUM loadUrl.
        // v5.1 — ContainmentClient menerima CookieManager profil tab ini
        // untuk di-flush di onPageFinished.
        wv.webViewClient = ContainmentClient(cookieManager)
        wv.webChromeClient = tabChromeClient(wv, index)

        // v6 — DOWNLOAD HANDLER: pasang di tab ini. Closure menangkap
        // index tab -> cookie yang diteruskan SELALU dari profil tab ini,
        // tidak pernah dari profil lain / global.
        wv.setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            startDownload(index, url, userAgent, contentDisposition, mimeType)
        }

        tabWebViews[index] = wv
        tabViews[index] = wv
        container.addView(
            wv,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        wv.visibility = if (index == activeTab) View.VISIBLE else View.GONE
        wv.loadUrl(HOME_URL)
    }

    /**
     * Pasang profil bernama ke WebView. Mengembalikan CookieManager DARI
     * PROFIL itu bila berhasil, null bila gagal (fitur tidak didukung /
     * pengecualian apa pun). Urutan WAJIB: WebView dulu, lalu
     * getOrCreateProfile + setProfile, SEBELUM WebView dipakai apa pun.
     */
    private fun attachProfile(wv: WebView, profileName: String): CookieManager? {
        return try {
            if (!WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) return null
            val profile: androidx.webkit.Profile =
                ProfileStore.getInstance().getOrCreateProfile(profileName)
            // setProfile DULU (wajib sebelum WebView dipakai apa pun), baru
            // ambil cookie manager dari profil yang sama.
            WebViewCompat.setProfile(wv, profileName)
            profile.cookieManager
        } catch (_: Throwable) {
            null
        }
    }

    /** Pindah tab: HANYA toggle visibility — tanpa remove/add, tanpa reload. */
    private fun switchTab(index: Int) {
        if (index == activeTab && tabViews[index] != null) {
            updateTabBar()
            return
        }
        activeTab = index
        for (i in tabViews.indices) {
            tabViews[i]?.visibility = if (i == index) View.VISIBLE else View.GONE
        }
        updateTabBar()
    }

    /** State tab bar: tab aktif tebal + latar teal, yang lain abu-abu. */
    private fun updateTabBar() {
        for (i in tabButtons.indices) {
            val btn = tabButtons[i] ?: continue
            if (i == activeTab) {
                btn.setBackgroundColor(Color.rgb(0x00, 0x69, 0x5C))
                btn.setTextColor(Color.WHITE)
                btn.setTypeface(null, Typeface.BOLD)
            } else {
                btn.setBackgroundColor(Color.rgb(0x42, 0x42, 0x42))
                btn.setTextColor(Color.rgb(0xE0, 0xE0, 0xE0))
                btn.setTypeface(null, Typeface.NORMAL)
            }
        }
    }

    /**
     * Layar error DI DALAM slot tab (programatik — bukan inflate XML):
     * isolasi gagal, tab tidak dibuka. Tombol Coba lagi menjalankan
     * setupTab ulang untuk tab ini saja; tab satunya tidak tersentuh.
     */
    private fun showTabError(index: Int, reason: String) {
        val density = resources.displayMetrics.density
        val pad = (24 * density).toInt()
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(pad, pad, pad, pad)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        val title = TextView(this).apply {
            text = "Isolasi gagal — tab \"" + tabs[index].label + "\" tidak dibuka"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
        }
        val msg = TextView(this).apply {
            text = reason + "\n\nTab satunya tetap jalan normal."
            setTextColor(Color.rgb(0xE0, 0xE0, 0xE0))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            gravity = Gravity.CENTER
            setPadding(0, (16 * density).toInt(), 0, (24 * density).toInt())
        }
        val retry = Button(this).apply {
            text = "Coba lagi"
            setOnClickListener { setupTab(index) }
        }
        box.addView(title)
        box.addView(msg)
        box.addView(retry)
        tabViews[index] = box
        container.addView(box)
        box.visibility = if (index == activeTab) View.VISIBLE else View.GONE
    }

    /**
     * WebViewClient penahanan (v4 — perbaikan bug #3).
     *
     * false = biarkan WebView memuat sendiri (http/https) — SEMUA navigasi
     * muse.ai, termasuk rantai redirect login/auth Google, tinggal di sini.
     * true  = telan diam-diam (skema non-http/https): TIDAK PERNAH dilempar
     * ke browser sistem / aplikasi lain / Custom Tab. Containment di atas
     * segalanya.
     *
     * Kedua overload WAJIB ada: overload WebResourceRequest dipakai API 24+,
     * overload String dipakai jalur lama — satu saja yang hilang berarti
     * satu jalur navigasi bisa lolos.
     *
     * v5.1 — client ini juga memegang CookieManager DARI PROFIL tabnya
     * dan mem-flush-nya di onPageFinished: halaman selesai dimuat =
     * cookie sesi (termasuk yang baru ditulis saat login) segera
     * dipersist ke disk. Ini menutup celah tutup-paksa dari Settings,
     * yang tidak memanggil onPause. Flush dalam try/catch: tidak boleh
     * crash aplikasi.
     */
    private inner class ContainmentClient(
        private val tabCookieManager: CookieManager?
    ) : WebViewClient() {
        override fun shouldOverrideUrlLoading(
            view: WebView,
            request: WebResourceRequest
        ): Boolean = shouldOverride(request.url.toString())

        @Suppress("DEPRECATION")
        override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean =
            shouldOverride(url)

        private fun shouldOverride(url: String): Boolean {
            return !(url.startsWith("http://") || url.startsWith("https://"))
        }

        override fun onPageFinished(view: WebView, url: String?) {
            super.onPageFinished(view, url)
            // v5.1 — persist cookie sesi tab ini segera setelah halaman
            // selesai dimuat (login baru selesai = cookie baru tertulis).
            try {
                tabCookieManager?.flush()
            } catch (_: Throwable) {
                // Flush gagal = cookie tetap di memori; onPause akan
                // mencoba lagi. Jangan pernah crash karena flush.
            }
        }
    }

    /**
     * WebChromeClient per tab (v4): jendela baru (target=_blank /
     * window.open) diteruskan ke WebView TAB-NYA SENDIRI (owner), bukan
     * ke tab lain dan bukan ke Chrome. WebView sementara tidak pernah
     * ditampilkan dan dihancurkan setelah 5 detik.
     *
     * v6 — FILE CHOOSER (upload / kirim gambar): onShowFileChooser di
     * client tab ini. Saat halaman meminta file (tap + / kirim gambar
     * di chat), buka pemilih file sistem; hasilnya dikembalikan ke
     * callback tab ini (lihat pendingFileCallback). BATAL = array kosong
     * (BUKAN null). Launcher gagal = jawab kosong + toast, jangan crash.
     */
    private fun tabChromeClient(owner: WebView, tabIndex: Int): WebChromeClient {
        return object : WebChromeClient() {
            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>,
                fileChooserParams: FileChooserParams
            ): Boolean {
                try {
                    // Permintaan lama yang belum terjawab (bila ada) batal
                    // dulu — callback WebView wajib dijawab tepat sekali.
                    pendingFileCallback?.let { old ->
                        pendingFileCallback = null
                        pendingFileTab = -1
                        try {
                            old.onReceiveValue(emptyArray())
                        } catch (_: Throwable) {
                        }
                    }
                    pendingFileCallback = filePathCallback
                    pendingFileTab = tabIndex
                    // Tipe yang diminta halaman (mis. "image/*"); kosong
                    // = semua file. ACTION_GET_CONTENT + EXTRA_ALLOW_
                    // MULTIPLE = multi-file seperti pola v1.
                    val mime = fileChooserParams.acceptTypes
                        ?.firstOrNull()?.takeIf { it.isNotBlank() } ?: "*/*"
                    val pick = Intent(Intent.ACTION_GET_CONTENT).apply {
                        type = mime
                        putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                    }
                    startActivityForResult(
                        Intent.createChooser(pick, "Pilih file"),
                        FILE_PICKER_REQUEST
                    )
                    return true
                } catch (t: Throwable) {
                    // Launcher gagal: jawab kosong supaya halaman tidak
                    // menggantung, beri tahu pengguna, jangan crash.
                    pendingFileCallback = null
                    pendingFileTab = -1
                    try {
                        filePathCallback.onReceiveValue(emptyArray())
                    } catch (_: Throwable) {
                    }
                    try {
                        Toast.makeText(
                            this@MainActivity,
                            "Tidak bisa membuka pemilih file",
                            Toast.LENGTH_SHORT
                        ).show()
                    } catch (_: Throwable) {
                    }
                    return true
                }
            }

            override fun onCreateWindow(
                view: WebView,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message
            ): Boolean {
                val popup = WebView(view.context)
                popup.settings.javaScriptEnabled = true
                popup.settings.domStorageEnabled = true
                var forwarded = false
                popup.webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        v: WebView,
                        request: WebResourceRequest
                    ): Boolean = forwardPopupUrl(request.url.toString())

                    @Suppress("DEPRECATION")
                    override fun shouldOverrideUrlLoading(v: WebView, url: String): Boolean =
                        forwardPopupUrl(url)

                    override fun onPageStarted(
                        v: WebView,
                        url: String?,
                        favicon: Bitmap?
                    ) {
                        super.onPageStarted(v, url, favicon)
                        url?.let { forwardPopupUrl(it) }
                    }

                    private fun forwardPopupUrl(url: String): Boolean {
                        if (forwarded) return true
                        if (url.startsWith("http://") || url.startsWith("https://")) {
                            forwarded = true
                            owner.loadUrl(url)
                        }
                        // Skema lain pun ditelan: JANGAN PERNAH lempar ke luar.
                        return true
                    }
                }
                val transport = resultMsg.obj as WebView.WebViewTransport
                transport.webView = popup
                resultMsg.sendToTarget()
                // Hancurkan jendela sementara setelah 5 detik — cukup lama
                // untuk penerusan URL, tidak pernah terlihat di layar.
                Handler(Looper.getMainLooper()).postDelayed({
                    try {
                        popup.destroy()
                    } catch (_: Throwable) {
                        // Jangan pernah crash karena membersihkan jendela.
                    }
                }, 5000)
                return true
            }
        }
    }

    /** Layar diagnostik: tampilkan jejak crash sebelumnya + tombol coba lagi. */
    private fun showCrashScreen(trace: String) {
        setContentView(R.layout.activity_error)
        findViewById<TextView>(R.id.error_title).text =
            getString(R.string.error_crash_title)
        findViewById<TextView>(R.id.error_message).text =
            getString(R.string.error_crash_hint) + "\n\n" + trace
        findViewById<Button>(R.id.button_retry).apply {
            text = getString(R.string.error_retry)
            setOnClickListener {
                CrashCatcher.deleteTrace(this@MainActivity)
                val i = Intent(this@MainActivity, MainActivity::class.java)
                i.putExtra(EXTRA_RETRY, true)
                i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(i)
                finish()
            }
        }
        findViewById<Button>(R.id.button_close).apply {
            text = getString(R.string.error_close)
            setOnClickListener { finish() }
        }
    }

    /** Layar error fatal (WebView tidak tersedia): tampilkan pesan, jangan crash. */
    private fun showFatalScreen(t: Throwable) {
        setContentView(R.layout.activity_error)
        findViewById<TextView>(R.id.error_title).text = getString(R.string.error_title)
        findViewById<TextView>(R.id.error_message).text =
            getString(R.string.error_webview_unavailable) +
                "\n\n" + t.javaClass.name + ": " + (t.message ?: "")
        findViewById<Button>(R.id.button_retry).apply {
            text = getString(R.string.error_retry)
            setOnClickListener { recreate() }
        }
        findViewById<Button>(R.id.button_close).apply {
            text = getString(R.string.error_close)
            setOnClickListener { finish() }
        }
    }

    /**
     * v6 — DOWNLOAD HANDLER: unduh via DownloadManager ke folder
     * Download publik. Cookie DITERUSKAN DARI PROFIL TAB ITU
     * (tabCookieManagers[index]) — unduhan dari tab Anak Magang memakai
     * cookie anak-magang, dari tab Bang Buzz memakai cookie bang-buzz,
     * TIDAK PERNAH dicampur. User-Agent WebView diteruskan apa adanya
     * (JANGAN diubah — itu identitas WebView). Tanpa izin baru:
     * DownloadManager menulis ke Download publik tanpa
     * WRITE_EXTERNAL_STORAGE di API 29+. Nama file ditebak dari URL /
     * header (URLUtil.guessFileName). Notifikasi selesai standar
     * DownloadManager + toast "Download dimulai". Semua dalam try/catch
     * — download gagal = toast, bukan crash.
     */
    @Suppress("DEPRECATION")
    private fun startDownload(
        index: Int,
        url: String,
        userAgent: String,
        contentDisposition: String?,
        mimeType: String?
    ) {
        try {
            val fileName = URLUtil.guessFileName(url, contentDisposition, mimeType)
            val request = DownloadManager.Request(Uri.parse(url))
                .setMimeType(mimeType)
                .addRequestHeader("User-Agent", userAgent)
                .setNotificationVisibility(
                    DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
                )
                .setDestinationInExternalPublicDir(
                    Environment.DIRECTORY_DOWNLOADS,
                    fileName
                )
            // Cookie DARI PROFIL tab ini — jangan pernah dari profil lain
            // atau dari CookieManager global (cacat v1).
            val cookie = try {
                tabCookieManagers[index]?.getCookie(url)
            } catch (_: Throwable) {
                null
            }
            if (!cookie.isNullOrBlank()) {
                request.addRequestHeader("Cookie", cookie)
            }
            val dm = getSystemService(DOWNLOAD_SERVICE) as DownloadManager
            dm.enqueue(request)
            Toast.makeText(this, "Download dimulai: $fileName", Toast.LENGTH_SHORT).show()
        } catch (t: Throwable) {
            try {
                Toast.makeText(
                    this,
                    "Download gagal: " + t.javaClass.simpleName,
                    Toast.LENGTH_SHORT
                ).show()
            } catch (_: Throwable) {
                // Toast pun tidak boleh crash aplikasi.
            }
        }
    }

    /**
     * v5.1 — Flush cookie DARI PROFIL kedua tab ke penyimpanan persisten.
     * Dipanggil di onPause(): aplikasi masuk latar / ditutup normal =
     * cookie sesi segera dipersist sebelum proses bisa mati. Tiap flush
     * dalam try/catch sendiri supaya satu profil yang gagal tidak
     * menghalangi profil lainnya, dan flush tidak pernah crash aplikasi.
     */
    private fun flushCookies() {
        for (cm in tabCookieManagers) {
            try {
                cm?.flush()
            } catch (_: Throwable) {
                // Flush gagal = cookie tetap di memori; percobaan berikut
                // (onPageFinished / onPause berikutnya) mencoba lagi.
            }
        }
    }

    override fun onPause() {
        super.onPause()
        // Kedua WebView dijeda — keduanya tetap hidup di memori.
        tabWebViews[0]?.onPause()
        tabWebViews[1]?.onPause()
        // v5.1 — persist cookie sesi kedua profil SEBELUM proses bisa
        // mati (tutup aplikasi / swipe dari recents memanggil onPause).
        flushCookies()
    }

    override fun onResume() {
        super.onResume()
        tabWebViews[0]?.onResume()
        tabWebViews[1]?.onResume()
    }

    override fun onDestroy() {
        // Sengaja TIDAK ada clear-data: sesi login harus persisten.
        for (wv in tabWebViews) {
            try {
                wv?.destroy()
            } catch (_: Throwable) {
            }
        }
        super.onDestroy()
    }
}
