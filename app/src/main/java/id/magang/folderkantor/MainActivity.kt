package id.magang.folderkantor

import android.annotation.SuppressLint
import android.app.Activity
import android.app.DownloadManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.os.SystemClock
import android.util.Base64
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature

/**
 * Folder Kantor — PoC v7 "KANTOR CUAN" (polish), 0.7.0-poc.
 *
 * GURU (3 Des 2026 19:29–19:51 WIB): "Nanti kita poles kantor biar
 * fresh ya" — nama DIPUTUSKAN "Kantor Cuan" (19:50 WIB, dari 4 saran
 * yang ditolak karena "kita pencari cuan"), desain acuan dikirim
 * 19:51 WIB: Mockup_Kantor_Cuan_v7.webp (tema gelap + emas, logo
 * roket, header "KANTOR CUAN", tab pil ANAK MAGANG/BANG BUZZ dengan
 * titik status, tagline "AI Chat • Real-time • Siap membantu
 * analisis cuan") + Logo_Kantor_Cuan_USDC.webp (roket emas ke bulan
 * sabit, spiral koin USDC biru + koin emas, latar navy gelap).
 * GAS 20:02 WIB ("Gas cuan bersama").
 *
 * LINGKUP v7 — HANYA POLES (tidak ada perubahan perilaku WebView /
 * DownloadLog / CopyBridge / cookie flush / profil):
 * 1. Label aplikasi "Kantor Cuan" (package TETAP
 *    id.magang.folderkantor — update tinggal timpa tanpa uninstall).
 * 2. Header native baru (kartu gelap #12172b): logo roket + "KANTOR"
 *    putih / "CUAN" emas + badge "v7" emas kecil + ikon muat ulang /
 *    beranda (tab aktif saja).
 * 3. Tab PIL (ganti Button polos v5): pil ber-border — aktif border
 *    emas + latar keemasan, nonaktif abu. Titik status di tiap pil:
 *    HIJAU = ada cookie muse.ai di profil tab itu, ABU = belum ada
 *    cookie (indikator KASAR — lihat refreshSessionDot).
 * 4. Toast "Disalin ✓" (standar, SHORT) setiap CopyBridge berhasil
 *    menyalin — dibatasi 1 toast / 1,5 detik. Tanpa ini, salin yang
 *    gagal diam-diam (bug v6.3) tidak bisa dibedakan dari yang
 *    berhasil.
 * 5. Splash screen: overlay roket + "KANTOR CUAN" + "v7" saat
 *    aplikasi dibuka; hilang saat WebView pertama selesai load atau
 *    maks 2,5 detik (WebView tetap load di baliknya).
 * 6. Ikon launcher dari Logo_Kantor_Cuan_USDC.webp (adaptive icon:
 *    logo sebagai foreground di latar navy #0b0f1e; sudut putih logo
 *    asli diisi navy saat konversi) + mipmap legacy baru.
 * 7. Tema: latar #0b0f1e, kartu #12172b/#171c30, emas #e8b64c,
 *    teks #f2f4f8, redup #9aa3b2. Root diberi latar navy eksplisit
 *    supaya konsisten di semua HP, apapun mode sistemnya.
 *
 * YANG SENGAJA TIDAK DIBANGUN (batas mockup, dicatat jujur): gelembung
 * sapaan + chip saran di mockup adalah tampilan WEB muse.ai di dalam
 * WebView — bukan bagian aplikasi; isinya tetap chat muse.ai seperti
 * biasa. Toast salin adalah toast standar sistem (bukan pil hijau
 * kustom — custom toast view diblokir di API 30+). Glow pada pil
 * aktif diganti border emas + latar keemasan (glow asli butuh
 * elevation/shadow yang tidak stabil di semua perangkat).
 *
 * Folder Kantor — PoC v6.4 SANITASI NAMA FILE, 0.6.4-poc.
 *
 * INSIDEN (Guru, 3 Des 2026 18:21 WIB, dari dalam aplikasi): tap file
 * APK hasil unduhan di chat -> dialog "Cari di Play Store? Anda tidak
 * memiliki aplikasi yang dapat membuka jenis file ini" — SAMA seperti
 * insiden 17:53 WIB (file `app-debug.apk (1)`). Bedanya: kali ini file
 * yang dikirim bernama bersih `folder-kantor-v63.apk`, jadi penyebabnya
 * BUKAN tabrakan nama — melainkan nama file hasil unduhan DI DALAM
 * aplikasi yang kemungkinan kehilangan ekstensi .apk (unduhan lewat
 * blob: URL tanpa Content-Disposition: tebakan nama dari guessFileName
 * hanya UUID tanpa ekstensi, dan mime generik memberi .bin / tanpa
 * ekstensi — lihat temuan jalur di bawah).
 *
 * TEMUAN JALUR NAMA (dari kode, bukan tebakan):
 * (a) http/https (DownloadManager): guessFileName dari URL/CD/mime —
 * cukup baik bila CD ada atau path URL berakhiran nama file; rawan
 * bila path URL berupa hash/UUID tanpa ekstensi + mime generik.
 * (b) blob: (JS bridge -> saveBase64 -> DownloadLog.saveFile): PALING
 * RAWAN. guessFileName("blob:https://muse.ai/<uuid>", null, mime)
 * menghasilkan UUID telanjang; mime application/vnd.android.package-
 * archive -> "<uuid>.apk" (installer bisa dibuka, nama salah), mime
 * null / application/octet-stream -> "<uuid>.bin" atau tanpa ekstensi
 * (Android tidak mengenalinya sebagai APK -> dialog Play Store).
 * saveFile lama TIDAK menyentuh nama sama sekali (hanya ifBlank ->
 * "download.bin"). Satu-satunya sumber nama ASLI di jalur blob:
 * atribut `download` pada anchor yang diklik halaman.
 * (c) data: (saveDataUrl): guessFileName pada URL data: tidak bisa
 * diandalkan (segmen terakhir bisa berupa potongan payload).
 *
 * PERBAIKAN v6.4 (satu helper, semua jalur): DownloadLog
 * .resolveFileName — (a) utamakan nama dari atribut download anchor
 * (khusus blob:, ditangkap listener klik di installBlobHook),
 * lalu Content-Disposition, (b) segmen terakhir path URL, lalu
 * tebakan guessFileName; (c) bila tanpa ekstensi (atau ekstensi
 * generik/mismatch) tambahkan/ganti ekstensi dari mime (apk/pdf/zip/
 * jpg/png/txt/dll); (d) perbaiki "nama.apk (1)" -> "nama.apk",
 * duplikat bernomor SEBELUM ekstensi ("nama (1).apk") lewat
 * uniqueDisplayName (cek MediaStore); (e) hapus karakter tak aman.
 * Nama AKHIR dicatat "SAVE AS <nama>" di log. saveFile juga
 * menerapkan helper yang sama sebagai choke point akhir.
 *
 * Folder Kantor — PoC v6.3 PAKSA SELEKSI TEKS (copy), 0.6.3-poc.
 *
 * LAPORAN DARI HP GURU (3 Des 2026 18:07 WIB, dari dalam aplikasi):
 * "teks tidak bisa di copi, langsung harus lewat screen hp" — teks di
 * dalam aplikasi tidak bisa disalin, sehingga Guru harus lewat layar HP
 * langsung (screenshot) untuk mengambil teks. KRITIS untuk alur kerja
 * Guru: laporan buat Bro dikirim sebagai teks polos di chat justru
 * supaya bisa dicopas — bila salin tidak jalan di dalam aplikasi,
 * alur itu putus.
 *
 * HASIL AUDIT KODE (bukan tebakan): kode aplikasi TIDAK mengandung
 * satu pun pemati seleksi — tanpa OnLongClickListener / onLongClick,
 * tanpa isLongClickable=false, tanpa setOnTouchListener / onTouch,
 * tanpa FLAG_SECURE, tanpa pemblokir context menu, tanpa
 * setTextIsSelectable; WebSettings hanya javaScriptEnabled +
 * domStorageEnabled + setSupportMultipleWindows +
 * javaScriptCanOpenWindowsAutomatically. Long-press WebView tidak
 * pernah disentuh (perilaku bawaan: long-press -> seleksi + action
 * mode Salin). Tersangka pertama adalah HALAMAN: muse.ai web UI
 * hampir pasti mematikan seleksi lewat CSS (user-select:none) dan/atau
 * pencegat JS (onselectstart / oncopy preventDefault).
 *
 * KOREKSI DIAGNOSIS (Guru, tap opsi 18:10 WIB): "Menu muncul, tapi
 * Salin tidak jalan." — SELEKSI teks BERJALAN (teks terseleksi, menu
 * aksi muncul); yang MACET adalah langkah SALIN-nya. Jadi fokus
 * BERGESER: bukan (hanya) memaksa user-select, tapi MEMPERBAIKI
 * JALUR SALIN. Penyebab paling mungkin: (a) handler 'copy' halaman
 * memanggil preventDefault sehingga salinan sistem dibatalkan, atau
 * (b) tombol Salin halaman memakai navigator.clipboard.writeText
 * yang gagal diam-diam di WebView.
 *
 * PERBAIKAN v6.3 (injeksi + jembatan, pola installBlobHook v6.2):
 * (1) JEMBATAN CLIPBOARD NATIVE: @JavascriptInterface
 * "FolderKantorCopy" (CopyBridge per tab) — copy(text) menulis
 * langsung ke ClipboardManager.setPrimaryClip, tanpa bergantung
 * pada halaman. (2) CAPTURE-PHASE COPY HANDLER: document
 * addEventListener('copy', ..., true) — jalan SEBELUM handler
 * halaman; membaca window.getSelection().toString() dan mengirimnya
 * ke jembatan native; lalu stopImmediatePropagation supaya handler
 * halaman tidak sempat preventDefault (default action tetap jalan).
 * Bila seleksi kosong, tidak lakukan apa-apa. (3) POLYFILL
 * navigator.clipboard.writeText (upaya terbaik): alihkan
 * Clipboard.prototype.writeText (lalu navigator.clipboard.writeText
 * bila bisa ditimpa) ke jembatan native dengan Promise.resolve();
 * bila tidak bisa ditimpa, catat ke log dan lanjut — JANGAN crash,
 * JANGAN blokir halaman. (4) TETAP: injeksi CSS user-select:text +
 * onselectstart/contextmenu seperti rencana awal (seleksi tetap
 * dipaksa jalan bila halaman mematikannya).
 *
 * Folder Kantor — PoC v6.2 HOOK BLOB (tahan revoke), 0.6.2-poc.
 *
 * BUKTI LIVE DARI HP GURU (3 Des 2026 18:00 WIB, v6.1 TERPASANG):
 * tap PDF tes ke-2 di chat -> toast "Download gagal: fetch blob
 * gagal: TypeError: Failed to fetch". Jalur blob: v6.1 BERJALAN
 * (listener terpanggil, blob: dikenali, fetch dieksekusi) — tapi
 * fetch GAGAL. Penyebab paling mungkin (pola standar aplikasi chat):
 * halaman membuat blob: URL, memicu klik anchor unduhan, lalu
 * LANGSUNG memanggil URL.revokeObjectURL(url) secara sinkron — saat
 * evaluateJavascript kami berjalan (asinkron, sesudahnya), URL sudah
 * dicabut -> fetch "Failed to fetch". Kemungkinan kedua (lebih
 * kecil): blob dibuat di iframe/origin berbeda.
 *
 * PERBAIKAN v6.2 (hook, bukan tebak ulang): onPageFinished tiap tab
 * memasang hook URL.createObjectURL/revokeObjectURL — createObjectURL
 * menyimpan Blob ke registry window.__fkBlobs[url], revokeObjectURL
 * TIDAK langsung mencabut (tunda 60 detik + hapus dari registry).
 * downloadBlobViaJs PERTAMA membaca dari registry (probe 1/0 via
 * ValueCallback -> log "BLOB REGISTRY HIT/MISS"), bila tidak ada
 * baru fallback ke fetch seperti v6.1. Hook dipasang ulang tiap
 * page finish (SPA jarang reload penuh, tapi dokumen yang dimuat
 * ulang harus punya hook lagi); pemasangan gagal dicatat ke log
 * (bukan crash, bukan toast).
 *
 * Folder Kantor — PoC v6.1 UNDUHAN BLOB: + LOG DIAGNOSIS, 0.6.1-poc.
 *
 * LAPORAN DARI HP GURU (3 Des 2026 17:37 WIB, dari dalam aplikasi):
 * tap file .zip tes di chat (tab Anak Magang) -> TIDAK ADA reaksi sama
 * sekali (tidak ada toast "Download dimulai", tidak ada notifikasi).
 * startDownload v6 memanggil dm.enqueue DULU baru toast — jadi bila
 * listener terpanggil, toast "Download dimulai" ATAU "Download gagal"
 * PASTI muncul. Tidak ada toast apa pun = kemungkinan besar listener
 * tidak terpanggil (tap membuka preview in-page) ATAU terpanggil
 * dengan URL blob: yang ditolak DownloadManager — tidak bisa
 * dibedakan dari v6, karena v6 tidak menulis bukti apa pun. v6.1
 * menutup kedua celah itu: (1) dukungan blob: / data: via jembatan
 * JS (fetch + FileReader -> base64 -> simpan ke Download via
 * MediaStore), (2) log diagnosis unduhan
 * (folder-kantor-download-log.txt di Download) yang mencatat SETIAP
 * percobaan unduh — tes berikutnya menghasilkan bukti tertulis walau
 * toast terlewat.
 *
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
    // v7 — TAB PIL + TITIK SESI (ganti Button polos v5): tiap tab adalah
    // LinearLayout horizontal (dot + label) berlatar pil ber-border.
    private val tabPills = arrayOfNulls<LinearLayout>(2)
    private val tabLabels = arrayOfNulls<TextView>(2)
    private val tabDots = arrayOfNulls<View>(2)
    private val tabDotDrawables = arrayOfNulls<GradientDrawable>(2)
    // v7 — status sesi per tab (hijau = ada cookie muse.ai di profil
    // tab itu, abu = belum ada cookie). Indikator kasar — lihat
    // refreshSessionDot.
    private val tabSessionActive = booleanArrayOf(false, false)
    // v7 — SPLASH: overlay roket saat aplikasi dibuka; hilang saat
    // WebView pertama selesai load (atau maks 2,5 detik).
    private var splashView: View? = null
    private var splashHidden = false
    // v7 — pembatas toast salin: 1 toast per 1,5 detik.
    private var lastCopyToastAt = 0L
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
        // v7 — latar root navy gelap (bukan bawaan tema) supaya tema
        // gelap-emas konsisten di semua HP, apapun mode sistemnya.
        val density = resources.displayMetrics.density
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0b0f1e"))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        // v7 — HEADER KANTOR CUAN (kartu gelap + logo roket + badge v7 +
        // tombol muat ulang/beranda). Dibangun buildHeader() di bawah.
        root.addView(buildHeader())

        // Bar tab v7 — PIL: SELALU terlihat di bawah header, dua nama
        // persis spesifikasi (huruf kapital seperti mockup). Tiap pil
        // adalah LinearLayout (dot status + label), bukan Button polos.
        tabBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.parseColor("#0b0f1e"))
            setPadding(
                (8 * density).toInt(),
                (6 * density).toInt(),
                (8 * density).toInt(),
                (10 * density).toInt()
            )
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (64 * density).toInt()
            )
        }
        for (i in tabs.indices) {
            tabBar.addView(buildTabPill(i))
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

        // v7 — SPLASH di atas segalanya: shell FrameLayout membungkus
        // root + overlay splash (roket + KANTOR CUAN + v7). Overlay
        // hilang saat WebView pertama selesai load (hideSplash di
        // onPageFinished) atau maks 2,5 detik (fallback di bawah) —
        // WebView tetap load di baliknya, splash tidak menghentikan
        // apa pun. Params FrameLayout eksplisit di addView: root
        // membawa LinearLayout.LayoutParams, dan FrameLayout akan
        // ClassCastException bila diberi params jenis lain.
        val shell = FrameLayout(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        shell.addView(
            root,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        splashView = buildSplashView()
        shell.addView(
            splashView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        setContentView(shell)

        // Setup kedua tab SEKALI di awal — keduanya hidup di memori.
        setupTab(0)
        setupTab(1)
        switchTab(0)

        // v7 — fallback splash: hilang maks 2,5 detik walau WebView
        // belum selesai load (jaringan lambat tidak boleh mengunci
        // layar di splash selamanya).
        Handler(Looper.getMainLooper()).postDelayed({ hideSplash() }, 2500)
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
        // v6.2 — ContainmentClient juga menerima index tab: onPageFinished
        // memasang hook blob (installBlobHook) di dokumen tab ini.
        wv.webViewClient = ContainmentClient(cookieManager, index)
        wv.webChromeClient = tabChromeClient(wv, index)

        // v6.1 — JEMBATAN JS UNDUHAN BLOB: satu instance per tab
        // ("FolderKantorBlob"), dipasang SEBELUM loadUrl. Dipakai
        // downloadBlobViaJs untuk mengambil isi blob: URL lewat
        // fetch + FileReader di konteks halaman tab itu.
        wv.addJavascriptInterface(BlobBridge(index), "FolderKantorBlob")

        // v6.3 — JEMBATAN SALIN CLIPBOARD: satu instance per tab
        // ("FolderKantorCopy"), dipasang SEBELUM loadUrl. Dipakai
        // capture-phase copy handler + polyfill writeText di
        // installSelectionFix: copy(text) menulis langsung ke
        // ClipboardManager — jalur salin yang tidak bergantung pada
        // halaman (halaman bisa saja preventDefault event copy atau
        // memakai Clipboard API yang gagal diam-diam di WebView).
        wv.addJavascriptInterface(CopyBridge(index), "FolderKantorCopy")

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
            // v7 — baca ulang dot sesi tab ini (cookie bisa berubah
            // sejak terakhir dilihat, mis. login di tab ini).
            refreshSessionDot(index)
            return
        }
        activeTab = index
        for (i in tabViews.indices) {
            tabViews[i]?.visibility = if (i == index) View.VISIBLE else View.GONE
        }
        updateTabBar()
        refreshSessionDot(index)
    }

    /**
     * v7 — State tab bar PIL: pil aktif border emas + latar keemasan +
     * label putih tebal; pil nonaktif border abu + latar kartu gelap +
     * label redup. Dot status diatur updateTabDots() (hijau/abu sesuai
     * tabSessionActive) — dipanggil di akhir supaya dot selalu segar.
     */
    private fun updateTabBar() {
        val density = resources.displayMetrics.density
        for (i in tabPills.indices) {
            val pill = tabPills[i] ?: continue
            val label = tabLabels[i] ?: continue
            val active = i == activeTab
            pill.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 999f
                if (active) {
                    setColor(Color.parseColor("#1a1408"))
                    setStroke((2 * density).toInt(), Color.parseColor("#e8b64c"))
                } else {
                    setColor(Color.parseColor("#171c30"))
                    setStroke((2 * density).toInt(), Color.parseColor("#2a3148"))
                }
            }
            label.setTextColor(
                if (active) Color.WHITE else Color.parseColor("#8b93a7")
            )
            label.setTypeface(null, if (active) Typeface.BOLD else Typeface.NORMAL)
        }
        updateTabDots()
    }

    /** v7 — Warna dot mengikuti tabSessionActive (hijau/abu). */
    private fun updateTabDots() {
        for (i in tabDotDrawables.indices) {
            tabDotDrawables[i]?.setColor(
                Color.parseColor(if (tabSessionActive[i]) "#22c55e" else "#6b7280")
            )
        }
    }

    /**
     * v7 — TITIK STATUS SESI: hijau bila CookieManager profil tab ini
     * menyimpan cookie apa pun untuk muse.ai, abu bila kosong/belum
     * load. INDIKATOR KASAR (dicatat jujur di v7-package.txt): nama
     * cookie sesi muse.ai tidak diketahui dari luar — halaman bisa
     * saja menyimpan cookie non-sesi sebelum login, sehingga dot bisa
     * hijau padahal belum login. Yang PASTI benar: abu = profil itu
     * belum menyimpan cookie muse.ai sama sekali. Dipanggil di
     * onPageFinished (setelah flush) + switchTab. getCookie sinkron
     * dan murah (baca memori) — aman di thread UI.
     */
    private fun refreshSessionDot(index: Int) {
        val cm = tabCookieManagers.getOrNull(index)
        val cookies = try {
            cm?.getCookie(HOME_URL)
        } catch (_: Throwable) {
            null
        }
        tabSessionActive[index] = !cookies.isNullOrBlank()
        updateTabDots()
    }

    /**
     * v7 — HEADER KANTOR CUAN: kartu gelap (#12172b, sudut 18dp) berisi
     * logo roket (vektor emas) + judul dua baris "KANTOR" putih /
     * "CUAN" emas + badge "v7" emas kecil + tombol muat ulang dan
     * beranda (hanya tab AKTIF yang dimuat ulang / dibawa ke beranda).
     * Dibangun programatik seperti tab bar v5 — tanpa inflate XML.
     */
    private fun buildHeader(): LinearLayout {
        val density = resources.displayMetrics.density
        val pad = (14 * density).toInt()
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(Color.parseColor("#12172b"))
                cornerRadius = 18 * density
                setStroke((1 * density).toInt(), Color.parseColor("#232a45"))
            }
            setPadding(pad, pad, pad, pad)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(
                    (12 * density).toInt(),
                    (12 * density).toInt(),
                    (12 * density).toInt(),
                    (4 * density).toInt()
                )
            }
        }
        // Logo roket (vektor emas — versi sederhana logo USDC Guru).
        val logo = ImageView(this).apply {
            setImageResource(R.drawable.ic_rocket)
            layoutParams = LinearLayout.LayoutParams(
                (34 * density).toInt(),
                (34 * density).toInt()
            )
        }
        header.addView(logo)
        // Judul dua baris: KANTOR (putih) / CUAN (emas) + badge v7.
        val titleBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                leftMargin = (12 * density).toInt()
            }
        }
        val line1 = TextView(this).apply {
            text = "KANTOR"
            setTextColor(Color.WHITE)
            textSize = 22f
            setTypeface(null, Typeface.BOLD)
        }
        titleBox.addView(line1)
        val line2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val cuan = TextView(this).apply {
            text = "CUAN"
            setTextColor(Color.parseColor("#e8b64c"))
            textSize = 22f
            setTypeface(null, Typeface.BOLD)
        }
        line2.addView(cuan)
        val badge = TextView(this).apply {
            text = getString(R.string.app_version_label)
            setTextColor(Color.parseColor("#0b0f1e"))
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(Color.parseColor("#e8b64c"))
                cornerRadius = 999f
            }
            setPadding(
                (7 * density).toInt(),
                (2 * density).toInt(),
                (7 * density).toInt(),
                (2 * density).toInt()
            )
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                leftMargin = (8 * density).toInt()
            }
        }
        line2.addView(badge)
        titleBox.addView(line2)
        header.addView(titleBox)
        // Spacer: dorong ikon ke kanan.
        header.addView(
            View(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    1,
                    1f
                )
            }
        )
        // Muat ulang tab aktif.
        val refresh = ImageView(this).apply {
            setImageResource(R.drawable.ic_refresh)
            setColorFilter(Color.parseColor("#9aa3b2"), PorterDuff.Mode.SRC_IN)
            setPadding(
                (8 * density).toInt(),
                (8 * density).toInt(),
                (8 * density).toInt(),
                (8 * density).toInt()
            )
            layoutParams = LinearLayout.LayoutParams(
                (40 * density).toInt(),
                (40 * density).toInt()
            )
            contentDescription = "Muat ulang"
            setOnClickListener { tabWebViews[activeTab]?.reload() }
        }
        header.addView(refresh)
        // Beranda tab aktif.
        val home = ImageView(this).apply {
            setImageResource(R.drawable.ic_home)
            setColorFilter(Color.parseColor("#9aa3b2"), PorterDuff.Mode.SRC_IN)
            setPadding(
                (8 * density).toInt(),
                (8 * density).toInt(),
                (8 * density).toInt(),
                (8 * density).toInt()
            )
            layoutParams = LinearLayout.LayoutParams(
                (40 * density).toInt(),
                (40 * density).toInt()
            )
            contentDescription = "Beranda"
            setOnClickListener { tabWebViews[activeTab]?.loadUrl(HOME_URL) }
        }
        header.addView(home)
        return header
    }

    /**
     * v7 — SATU PIL TAB: LinearLayout horizontal (dot status + label
     * kapital) berlatar pil. Dot disimpan per tab (tabDotDrawables)
     * supaya warnanya bisa diubah tanpa membangun ulang pil.
     */
    private fun buildTabPill(index: Int): LinearLayout {
        val density = resources.displayMetrics.density
        val pill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.MATCH_PARENT,
                1f
            ).apply {
                setMargins((6 * density).toInt(), 0, (6 * density).toInt(), 0)
            }
            setOnClickListener { switchTab(index) }
        }
        val dotBg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#6b7280"))
        }
        val dot = View(this).apply {
            background = dotBg
            layoutParams = LinearLayout.LayoutParams(
                (10 * density).toInt(),
                (10 * density).toInt()
            ).apply {
                rightMargin = (8 * density).toInt()
            }
        }
        tabDotDrawables[index] = dotBg
        tabDots[index] = dot
        pill.addView(dot)
        val label = TextView(this).apply {
            text = tabs[index].label.uppercase()
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#8b93a7"))
        }
        tabLabels[index] = label
        pill.addView(label)
        tabPills[index] = pill
        return pill
    }

    /**
     * v7 — SPLASH SCREEN: overlay fullscreen navy berisi roket besar +
     * "KANTOR" putih / "CUAN" emas + "v7 • Markas pencari cuan" +
     * "Memuat ruang kerja…". Ditampilkan di atas root saat aplikasi
     * dibuka; disembunyikan hideSplash() (GONE — bukan dihancurkan,
     * supaya tidak ada rebuild bila activity di-recreate).
     */
    private fun buildSplashView(): FrameLayout {
        val density = resources.displayMetrics.density
        val box = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#0b0f1e"))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        }
        val rocket = ImageView(this).apply {
            setImageResource(R.drawable.ic_rocket)
            layoutParams = LinearLayout.LayoutParams(
                (110 * density).toInt(),
                (110 * density).toInt()
            ).apply {
                gravity = Gravity.CENTER
            }
        }
        col.addView(rocket)
        val t1 = TextView(this).apply {
            text = "KANTOR"
            setTextColor(Color.WHITE)
            textSize = 30f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, (18 * density).toInt(), 0, 0)
        }
        col.addView(t1)
        val t2 = TextView(this).apply {
            text = "CUAN"
            setTextColor(Color.parseColor("#e8b64c"))
            textSize = 30f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
        }
        col.addView(t2)
        val t3 = TextView(this).apply {
            text = getString(R.string.app_version_label) + "  •  Markas pencari cuan"
            setTextColor(Color.parseColor("#8b93a7"))
            textSize = 12f
            gravity = Gravity.CENTER
            setPadding(0, (10 * density).toInt(), 0, 0)
        }
        col.addView(t3)
        val t4 = TextView(this).apply {
            text = "Memuat ruang kerja…"
            setTextColor(Color.parseColor("#c7cede"))
            textSize = 13f
            gravity = Gravity.CENTER
            setPadding(0, (26 * density).toInt(), 0, 0)
        }
        col.addView(t4)
        box.addView(col)
        return box
    }

    /** v7 — Sembunyikan splash (idempotent; GONE, bukan destroy). */
    private fun hideSplash() {
        if (splashHidden) return
        splashHidden = true
        try {
            splashView?.visibility = View.GONE
        } catch (_: Throwable) {
            // Splash gagal disembunyikan = overlay menutupi WebView:
            // jangan pernah crash karena ini — percobaan berikut
            // (page finish tab lain / fallback 2,5 detik) mencoba lagi.
            splashHidden = false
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
     *
     * v6.2 — client ini juga memasang HOOK BLOB di onPageFinished
     * (installBlobHook): override URL.createObjectURL/revokeObjectURL
     * supaya blob: URL tidak dicabut halaman sebelum sempat diunduh.
     * Hook dipasang ulang tiap page finish (lihat installBlobHook).
     */
    private inner class ContainmentClient(
        private val tabCookieManager: CookieManager?,
        private val tabIndex: Int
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
            // v6.2 — HOOK BLOB: pasang (ulang) hook createObjectURL /
            // revokeObjectURL di dokumen tab ini. SPA muse.ai jarang
            // reload penuh, tapi dokumen yang dimuat ulang harus punya
            // hook lagi — dan pemasangan di page finish menjamin hook
            // hidup SEBELUM pengguna sempat menekan file apa pun.
            // installBlobHook menelan semua kegagalan sendiri (log
            // saja) — tidak boleh crash aplikasi.
            installBlobHook(view, tabIndex)
            // v6.3 — PAKSA SELEKSI TEKS (copy): pasang (ulang) injeksi
            // CSS/JS seleksi di dokumen tab ini (installSelectionFix).
            // Seperti hook blob: dipasang tiap page finish, idempotent,
            // gagal = log saja (bukan crash, bukan toast).
            installSelectionFix(view, tabIndex)
            // v7 — TITIK SESI + SPLASH: halaman selesai = cookie sesi
            // sudah di-flush, jadi dot bisa dibaca sekarang; dan
            // WebView pertama yang selesai menyembunyikan splash.
            refreshSessionDot(tabIndex)
            hideSplash()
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
     *
     * v6.1 — LOG + BLOB: setiap percobaan unduh dicatat ke
     * folder-kantor-download-log.txt (DownloadLog) — bukti tertulis
     * bila toast terlewat. URL blob: / data: TIDAK diteruskan ke
     * DownloadManager (pasti gagal — DownloadManager hanya menerima
     * http/https): blob: diambil isinya lewat jembatan JS
     * (downloadBlobViaJs -> FolderKantorBlob.saveBase64), data:
     * di-decode langsung di Kotlin (saveDataUrl).
     *
     * v6.2 — blob: dibaca PERTAMA dari registry hook
     * (window.__fkBlobs, dipasang installBlobHook di onPageFinished):
     * downloadBlobViaJs men-probe registry dulu (log "BLOB REGISTRY
     * HIT/MISS"); fetch hanya fallback bila registry MISS. Ini menahan
     * pola halaman yang mencabut blob: URL (revokeObjectURL) segera
     * setelah memicu klik unduhan.
     */
    @Suppress("DEPRECATION")
    private fun startDownload(
        index: Int,
        url: String,
        userAgent: String,
        contentDisposition: String?,
        mimeType: String?
    ) {
        // v6.4 — nama file: SATU helper untuk semua jalur (lihat
        // DownloadLog.resolveFileName). guessFileName hanya tebakan awal
        // (CD -> segmen URL -> mime); helper yang memutuskan nama akhir:
        // perbaiki ekstensi dari mime, buang " (N)" sesudah ekstensi,
        // hapus karakter tak aman. Tanpa ini, unduhan blob: berakhir
        // bernama UUID tanpa ekstensi / .bin (insiden 18:21 WIB).
        val guessed = try {
            URLUtil.guessFileName(url, contentDisposition, mimeType)
        } catch (_: Throwable) {
            "download"
        }
        val fileName = DownloadLog.resolveFileName(url, contentDisposition, mimeType, guessed)
        // v6.1 — LOG percobaan unduh: hanya skema + host + nama file +
        // mime + ada/tidak contentDisposition. TIDAK PERNAH URL lengkap /
        // cookie / isi file — URL bisa mengandung token sesi.
        val scheme = try {
            Uri.parse(url).scheme ?: "?"
        } catch (_: Throwable) {
            "?"
        }
        val host = try {
            Uri.parse(url).host ?: "-"
        } catch (_: Throwable) {
            "-"
        }
        DownloadLog.append(
            this,
            "TAB$index LISTENER scheme=$scheme host=$host file=$fileName " +
                "mime=${mimeType ?: "-"} cd=${if (contentDisposition.isNullOrBlank()) "tidak" else "ya"}"
        )
        // v6.1 — blob: / data: jangan ke DownloadManager (pasti gagal).
        if (url.startsWith("blob:")) {
            DownloadLog.append(this, "TAB$index BLOB -> JS bridge file=$fileName")
            downloadBlobViaJs(index, url, fileName, mimeType)
            return
        }
        if (url.startsWith("data:")) {
            DownloadLog.append(this, "TAB$index DATA -> decode langsung file=$fileName")
            saveDataUrl(index, url, fileName, mimeType)
            return
        }
        try {
            // v6.4 — nama AKHIR untuk DownloadManager: anti-duplikat
            // ("nama (1).apk", nomor SEBELUM ekstensi). Tanpa ini,
            // unduhan kedua menimpa / bertabrakan dengan yang pertama.
            val finalName = DownloadLog.uniqueDisplayName(this, fileName)
            DownloadLog.append(this, "TAB$index SAVE AS $finalName")
            val request = DownloadManager.Request(Uri.parse(url))
                .setMimeType(mimeType)
                .addRequestHeader("User-Agent", userAgent)
                .setNotificationVisibility(
                    DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
                )
                .setDestinationInExternalPublicDir(
                    Environment.DIRECTORY_DOWNLOADS,
                    finalName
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
            val downloadId = dm.enqueue(request)
            DownloadLog.append(this, "TAB$index ENQUEUE OK file=$finalName id=$downloadId")
            Toast.makeText(this, "Download dimulai: $finalName", Toast.LENGTH_SHORT).show()
        } catch (t: Throwable) {
            DownloadLog.append(this, "TAB$index ENQUEUE GAGAL file=$fileName ${t.javaClass.simpleName}")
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
     * v6.1 — TOAST DARI THREAD APA PUN: metode @JavascriptInterface
     * dipanggil dari thread jembatan JS WebView (BUKAN main) — Toast
     * harus dipost ke main looper. Gagal toast = diam, jangan crash.
     */
    private fun toastOnMain(text: String, duration: Int = Toast.LENGTH_LONG) {
        try {
            Handler(Looper.getMainLooper()).post {
                try {
                    Toast.makeText(this, text, duration).show()
                } catch (_: Throwable) {
                }
            }
        } catch (_: Throwable) {
        }
    }

    /**
     * v6.2 — HOOK BLOB: pasang override URL.createObjectURL /
     * revokeObjectURL di dokumen tab ini (dipanggil dari
     * ContainmentClient.onPageFinished, tiap page finish).
     *
     * - createObjectURL: Blob yang dibuat halaman disimpan ke registry
     *   window.__fkBlobs[url] = blob (hanya Blob; MediaSource dan
     *   kawan-kawan tetap diteruskan ke aslinya tanpa disimpan).
     * - revokeObjectURL: TIDAK langsung mencabut — pencabutan asli
     *   ditunda 60 detik (setTimeout), lalu URL dihapus dari registry.
     *   Selama 60 detik itu, downloadBlobViaJs masih bisa membaca
     *   Blob dari registry walau halaman sudah "mencabutnya".
     *
     * Pemasangan idempotent: window.__fkHookInstalled mencegah
     * pembungkusan ganda bila onPageFinished terpanggil lagi pada
     * dokumen yang sama (SPA). Dokumen yang dimuat ulang (window
     * baru) memasang hook baru. Hasil pemasangan: 'ok' (baru),
     * 'sudah' (sudah hidup), 'gagal:<alasan>'. 'ok' dicatat ke log
     * SATU baris (bukti hook hidup — berguna saat diagnosis REGISTRY
     * MISS); 'sudah' tidak dicatat supaya log tidak berisik; gagal
     * dicatat ke log — BUKAN crash, BUKAN toast (pemasangan gagal
     * bukan kesalahan pengguna; fetch fallback v6.1 tetap ada).
     * v6.4 — PENCATAT NAMA UNDUHAN: hook yang sama juga memasang
     * listener klik (capture phase, sekali per dokumen via
     * window.__fkDlHookInstalled) yang mencatat atribut `download`
     * dari anchor yang diklik (fallback: teks anchor, dipotong 200
     * karakter) ke window.__fkDlName + window.__fkDlTime. Ini
     * satu-satunya sumber nama ASLI di jalur blob: (DownloadListener
     * tidak menerima nama itu — hanya URL blob: + mime). Listener
     * hanya MEMBACA atribut — tanpa preventDefault /
     * stopPropagation, jadi tidak mengganggu halaman. Nama dikonsumsi
     * sekali oleh downloadBlobViaJs (basi > 60 detik = diabaikan).
     * evaluateJavascript WAJIB di thread UI — dibungkus runOnUiThread.
     */
    private fun installBlobHook(view: WebView, tabIndex: Int) {
        val js = "(function(){try{" +
            "if(window.__fkHookInstalled){return 'sudah';}" +
            "window.__fkHookInstalled=true;" +
            "window.__fkBlobs={};" +
            "if(!window.__fkDlHookInstalled){window.__fkDlHookInstalled=true;" +
            "window.__fkDlName='';window.__fkDlTime=0;" +
            "document.addEventListener('click',function(e){try{var t=e.target;var a=(t&&t.closest)?t.closest('a[download]'):null;if(!a&&t&&t.parentElement&&t.parentElement.closest){a=t.parentElement.closest('a[download]');}if(a){var n=a.getAttribute('download')||'';if(!n){n=(a.textContent||'').trim();}if(n){window.__fkDlName=n.slice(0,200);window.__fkDlTime=Date.now();}}}catch(err){}},true);}" +
            "var __fkOrigCreate=URL.createObjectURL.bind(URL);" +
            "var __fkOrigRevoke=URL.revokeObjectURL.bind(URL);" +
            "URL.createObjectURL=function(b){try{var u=__fkOrigCreate(b);if(b instanceof Blob){window.__fkBlobs[u]=b;}return u;}catch(e){return __fkOrigCreate(b);}};" +
            "URL.revokeObjectURL=function(u){try{setTimeout(function(){try{__fkOrigRevoke(u);}catch(e){} try{delete window.__fkBlobs[u];}catch(e){}},60000);}catch(e){}};" +
            "return 'ok';" +
            "}catch(e){return 'gagal:'+e;}})();"
        runOnUiThread {
            try {
                view.evaluateJavascript(js) { result ->
                    try {
                        val r = result
                        if (r == null) {
                            DownloadLog.append(this, "TAB$tabIndex HOOK GAGAL (tanpa hasil)")
                        } else if (r.contains("gagal")) {
                            DownloadLog.append(this, "TAB$tabIndex HOOK GAGAL ${r.take(120)}")
                        } else if (r.contains("ok")) {
                            DownloadLog.append(this, "TAB$tabIndex HOOK OK")
                        }
                        // 'sudah' = hook sudah hidup dari page finish
                        // sebelumnya: tidak perlu log lagi.
                    } catch (_: Throwable) {
                    }
                }
            } catch (t: Throwable) {
                DownloadLog.append(this, "TAB$tabIndex HOOK GAGAL ${t.javaClass.simpleName}")
            }
        }
    }

    /**
     * v6.3 — PAKSA SELEKSI TEKS (copy): injeksi CSS + JS di dokumen tab
     * ini (dipanggil dari ContainmentClient.onPageFinished, tiap page
     * finish — pola installBlobHook v6.2).
     *
     * Latar (hasil audit kode + koreksi diagnosis Guru 18:10 WIB):
     * aplikasi TIDAK mematikan seleksi di mana pun (tanpa
     * OnLongClickListener, tanpa isLongClickable=false, tanpa
     * setOnTouchListener, tanpa FLAG_SECURE, tanpa pemblokir context
     * menu) — long-press WebView masih perilaku bawaan. Gejala yang
     * dilaporkan BUKAN seleksi mati: "Menu muncul, tapi Salin tidak
     * jalan" — seleksi BERJALAN, menu aksi muncul, yang macet adalah
     * langkah SALIN. Jadi perbaikan menyasar JALUR SALIN.
     *
     * (a) CSS paksa: <style id="fk-select-style"> dengan
     * `* { -webkit-user-select:text !important; user-select:text
     * !important; -webkit-touch-callout:default !important; }` —
     * !important mengalahkan inline style halaman; disisipkan ke
     * <head> (fallback documentElement). Hanya memengaruhi seleksi
     * teks di dalam dokumen WebView — tab bar native tidak tersentuh.
     * (b) JS: document.onselectstart = return true,
     * document.oncontextmenu = null (biarkan default — JANGAN
     * memblokir context menu), plus listener capture-phase di
     * document untuk 'selectstart' yang stopImmediatePropagation —
     * listener capture berjalan SEBELUM handler bubble-phase halaman,
     * jadi pencegat halaman tidak sempat preventDefault; stop
     * propagation TIDAK membatalkan default action (seleksi tetap
     * jalan). oncontextmenu sengaja TIDAK diberi capture-blocker: di
     * WebView, action mode seleksi (Salin) digerakkan oleh seleksi
     * itu sendiri, bukan oleh event contextmenu — memblokirnya
     * berisiko mematikan menu bawaan.
     * (c) JALUR SALIN — CAPTURE-PHASE COPY HANDLER: document
     * addEventListener('copy', ..., true) — jalan SEBELUM handler
     * halaman; membaca window.getSelection().toString() dan
     * mengirimnya ke jembatan native FolderKantorCopy.copy (lihat
     * CopyBridge — tulis langsung ke ClipboardManager, tanpa
     * bergantung pada halaman); lalu stopImmediatePropagation supaya
     * handler halaman tidak sempat preventDefault (default action
     * tetap jalan — salinan sistem + salinan jembatan menulis teks
     * yang sama, tidak bentrok). Bila seleksi kosong, tidak lakukan
     * apa-apa. 'cut' tetap stopImmediatePropagation saja (bukan
     * gejala yang dilaporkan).
     * (d) POLYFILL navigator.clipboard.writeText (upaya terbaik):
     * alihkan Clipboard.prototype.writeText — lalu
     * navigator.clipboard.writeText (assignment, lalu
     * Object.defineProperty bila assignment gagal) — ke jembatan
     * native dengan Promise.resolve(). Bila tidak satu pun bisa
     * ditimpa, kembalikan 'ok-nopolyfill' (dicatat ke log, bukan
     * crash, bukan toast) dan lanjut — tombol Salin halaman yang
     * memakai Clipboard API tetap pakai API bawaan.
     *
     * Pemasangan idempotent: window.__fkSelInstalled mencegah
     * penyisipan ganda bila onPageFinished terpanggil lagi pada
     * dokumen yang sama (SPA); dokumen yang dimuat ulang (window
     * baru) memasang lagi. Hasil pemasangan: 'ok' (baru),
     * 'ok-nopolyfill' (baru, tapi polyfill tidak bisa ditimpa),
     * 'sudah' (sudah hidup), 'gagal:<alasan>'. 'ok'/'ok-nopolyfill'
     * dicatat SATU baris ke log (bukti injeksi hidup); 'sudah'
     * tidak dicatat supaya log tidak berisik; gagal dicatat ke log —
     * berisik; gagal dicatat ke log — BUKAN crash, BUKAN toast.
     * evaluateJavascript WAJIB di thread UI — dibungkus runOnUiThread.
     */
    private fun installSelectionFix(view: WebView, tabIndex: Int) {
        val js = "(function(){try{" +
            "if(window.__fkSelInstalled){return 'sudah';}" +
            "window.__fkSelInstalled=true;" +
            "var st=document.createElement('style');st.id='fk-select-style';" +
            "st.textContent='*{ -webkit-user-select:text !important; user-select:text !important; -webkit-touch-callout:default !important; }';" +
            "(document.head||document.documentElement).appendChild(st);" +
            "document.onselectstart=function(){return true;};" +
            "document.oncontextmenu=null;" +
            "document.addEventListener('selectstart',function(e){e.stopImmediatePropagation();},true);" +
            "document.addEventListener('copy',function(e){try{var t=window.getSelection?window.getSelection().toString():'';if(t){FolderKantorCopy.copy(t);}}catch(err){}e.stopImmediatePropagation();},true);" +
            "document.addEventListener('cut',function(e){e.stopImmediatePropagation();},true);" +
            "var _poly=false;" +
            "try{if(window.Clipboard&&Clipboard.prototype){Clipboard.prototype.writeText=function(t){try{FolderKantorCopy.copy(String(t));}catch(e){} return Promise.resolve();};_poly=true;}}catch(err){}" +
            "if(!_poly){try{var _c=navigator.clipboard;if(_c){try{_c.writeText=function(t){try{FolderKantorCopy.copy(String(t));}catch(e){} return Promise.resolve();};_poly=true;}catch(err){}if(!_poly){try{Object.defineProperty(_c,'writeText',{value:function(t){try{FolderKantorCopy.copy(String(t));}catch(e){} return Promise.resolve();},writable:true,configurable:true});_poly=true;}catch(err2){}}}}catch(err){}}" +
            "return _poly?'ok':'ok-nopolyfill';" +
            "}catch(e){return 'gagal:'+e;}})();"
        runOnUiThread {
            try {
                view.evaluateJavascript(js) { result ->
                    try {
                        val r = result
                        if (r == null) {
                            DownloadLog.append(this, "TAB$tabIndex SEL GAGAL (tanpa hasil)")
                        } else if (r.contains("gagal")) {
                            DownloadLog.append(this, "TAB$tabIndex SEL GAGAL ${r.take(120)}")
                        } else if (r.contains("ok")) {
                            DownloadLog.append(this, "TAB$tabIndex SEL OK")
                            if (r.contains("nopolyfill")) {
                                DownloadLog.append(this, "TAB$tabIndex SEL POLYFILL clipboard tidak bisa ditimpa (tombol Salin halaman tetap pakai API bawaan)")
                            }
                        }
                        // 'sudah' = injeksi sudah hidup dari page finish
                        // sebelumnya: tidak perlu log lagi.
                    } catch (_: Throwable) {
                    }
                }
            } catch (t: Throwable) {
                DownloadLog.append(this, "TAB$tabIndex SEL GAGAL ${t.javaClass.simpleName}")
            }
        }
    }

    /**
     * v6.2 — UNDUHAN BLOB: baca PERTAMA dari registry hook
     * (window.__fkBlobs), fallback ke fetch v6.1 bila MISS.
     *
     * Langkah 1 (probe): evaluateJavascript menanyakan apakah
     * window.__fkBlobs[url] ada — hasil 1 (HIT) / 0 (MISS) sebagai
     * ANGKA supaya callback tidak perlu mengupas tanda kutip JSON.
     * Hasil dicatat ke log ("BLOB REGISTRY HIT/MISS") — baris ini
     * yang membuktikan apakah hook hidup dan blob-nya tertahan.
     * Langkah 2a (HIT): readBlobFromRegistry — FileReader.readAsDataURL
     * langsung dari Blob registry -> FolderKantorBlob.saveBase64.
     * Langkah 2b (MISS): fetchBlobViaJs — jalur v6.1 (fetch + FileReader
     * -> saveBase64), beserta saveError-nya bila fetch gagal.
     * Probe gagal (exception apa pun) = perlakukan sebagai MISS dan
     * jalankan fetch fallback — jangan gagalkan unduhan karena
     * pemeriksaannya. evaluateJavascript WAJIB di thread UI.
     */
    /**
     * v6.4 — NAMA ASLI DARI ANCHOR: sebelum probe registry,
     * downloadBlobViaJs menanyakan window.__fkDlName (dicatat listener
     * klik di installBlobHook — atribut download anchor yang diklik).
     * Segar < 60 detik (klik pemicu unduhan terjadi tepat sebelum
     * listener ini terpanggil); basi/kosong = pakai fileName dari
     * startDownload. Nama hasil probe tetap lewat resolveFileName
     * (sanitasi + ekstensi dari mime) sebelum dipakai — dan dicatat
     * ke log ("BLOB NAME ...") bila berbeda dari tebakan awal.
     */
    private fun downloadBlobViaJs(index: Int, url: String, fileName: String, mimeType: String?) {
        val wv = tabWebViews[index]
        if (wv == null) {
            DownloadLog.append(this, "TAB$index BLOB GAGAL file=$fileName (WebView tab tidak ada)")
            toastOnMain("Download gagal: tab tidak tersedia")
            return
        }
        runOnUiThread {
            try {
                wv.evaluateJavascript(
                    "(function(){try{var n=window.__fkDlName||'';var t=window.__fkDlTime||0;if(!n||(Date.now()-t)>60000){return '';}window.__fkDlName='';window.__fkDlTime=0;return n;}catch(e){return '';}})();"
                ) { result ->
                    try {
                        val anchorName = parseJsString(result)
                        val resolved = if (!anchorName.isNullOrBlank()) {
                            DownloadLog.resolveFileName(url, null, mimeType, fileName, anchorName)
                        } else {
                            fileName
                        }
                        if (resolved != fileName) {
                            DownloadLog.append(this, "TAB$index BLOB NAME file=$resolved (dari anchor download)")
                        }
                        probeRegistryAndRead(index, url, resolved, mimeType)
                    } catch (t: Throwable) {
                        DownloadLog.append(this, "TAB$index BLOB GAGAL file=$fileName name-probe ${t.javaClass.simpleName}")
                        probeRegistryAndRead(index, url, fileName, mimeType)
                    }
                }
            } catch (t: Throwable) {
                DownloadLog.append(this, "TAB$index BLOB GAGAL file=$fileName evaluateJavascript ${t.javaClass.simpleName}")
                toastOnMain("Download gagal: " + t.javaClass.simpleName)
            }
        }
    }

    /**
     * v6.4 — KUPAS STRING HASIL evaluateJavascript: hasilnya berupa
     * literal JSON ("...") — kupas dengan JSONTokener; gagal = pakai
     * mentahnya tanpa tanda kutip luar. "null" / kosong = "".
     */
    private fun parseJsString(result: String?): String {
        val r = result?.trim() ?: return ""
        if (r.isEmpty() || r == "null") return ""
        return try {
            val v = org.json.JSONTokener(r).nextValue()
            if (v is String) v else ""
        } catch (_: Throwable) {
            r.removeSurrounding("\"")
        }
    }

    /**
     * v6.2 — (dipindah ke fungsi sendiri di v6.4) PROBE REGISTRY +
     * BACA/FETCH: langkah downloadBlobViaJs setelah nama diputuskan.
     * Probe registry dulu (log "BLOB REGISTRY HIT/MISS"); HIT ->
     * readBlobFromRegistry, MISS -> fetchBlobViaJs. Probe gagal =
     * perlakukan sebagai MISS dan jalankan fetch fallback — jangan
     * gagalkan unduhan karena pemeriksaannya. evaluateJavascript
     * WAJIB di thread UI.
     */
    private fun probeRegistryAndRead(index: Int, url: String, fileName: String, mimeType: String?) {
        val wv = tabWebViews[index]
        if (wv == null) {
            DownloadLog.append(this, "TAB$index BLOB GAGAL file=$fileName (WebView tab tidak ada)")
            toastOnMain("Download gagal: tab tidak tersedia")
            return
        }
        runOnUiThread {
            try {
                wv.evaluateJavascript(
                    "(function(){try{return (window.__fkBlobs && window.__fkBlobs[" + JSONObject.quote(url) + "]) ? 1 : 0;}catch(e){return 0;}})();"
                ) { result ->
                    try {
                        val hit = result?.trim() == "1"
                        DownloadLog.append(this, "TAB$index BLOB REGISTRY " + (if (hit) "HIT" else "MISS") + " file=$fileName")
                        if (hit) {
                            readBlobFromRegistry(index, url, fileName, mimeType)
                        } else {
                            fetchBlobViaJs(index, url, fileName, mimeType)
                        }
                    } catch (t: Throwable) {
                        DownloadLog.append(this, "TAB$index BLOB GAGAL file=$fileName registry-probe ${t.javaClass.simpleName}")
                        fetchBlobViaJs(index, url, fileName, mimeType)
                    }
                }
            } catch (t: Throwable) {
                DownloadLog.append(this, "TAB$index BLOB GAGAL file=$fileName evaluateJavascript ${t.javaClass.simpleName}")
                toastOnMain("Download gagal: " + t.javaClass.simpleName)
            }
        }
    }

    /**
     * v6.2 — BACA BLOB DARI REGISTRY HOOK: Blob diambil dari
     * window.__fkBlobs[url] (bukan fetch) — jadi blob yang sudah
     * dicabut halaman (revokeObjectURL) tetap bisa dibaca selama
     * masih dalam masa tunda 60 detik hook. FileReader.readAsDataURL
     * -> base64 -> FolderKantorBlob.saveBase64 (jalur simpan yang
     * sama seperti v6.1). Bila blob tidak ada di registry saat dibaca
     * (balapan dengan penghapus registry), saveError mencatatnya —
     * dan log REGISTRY HIT di atas tetap menjelaskan bahwa hook
     * sempat menahan blob itu.
     */
    private fun readBlobFromRegistry(index: Int, url: String, fileName: String, mimeType: String?) {
        val wv = tabWebViews[index]
        if (wv == null) {
            DownloadLog.append(this, "TAB$index BLOB GAGAL file=$fileName (WebView tab tidak ada)")
            toastOnMain("Download gagal: tab tidak tersedia")
            return
        }
        val js = "(function(){try{" +
            "var b=(window.__fkBlobs||{})[" + JSONObject.quote(url) + "];" +
            "if(!b){FolderKantorBlob.saveError('blob tidak ada di registry');return;}" +
            "var rd=new FileReader();" +
            "rd.onloadend=function(){FolderKantorBlob.saveBase64(rd.result," + JSONObject.quote(fileName) + "," + JSONObject.quote(mimeType ?: "application/octet-stream") + ");};" +
            "rd.onerror=function(){FolderKantorBlob.saveError('FileReader gagal membaca blob (registry)');};" +
            "rd.readAsDataURL(b);" +
            "}catch(e){FolderKantorBlob.saveError('baca registry gagal: '+e);}})();"
        runOnUiThread {
            try {
                wv.evaluateJavascript(js, null)
            } catch (t: Throwable) {
                DownloadLog.append(this, "TAB$index BLOB GAGAL file=$fileName evaluateJavascript ${t.javaClass.simpleName}")
                toastOnMain("Download gagal: " + t.javaClass.simpleName)
            }
        }
    }

    /**
     * v6.1 (dipertahankan v6.2 sebagai fallback) — UNDUHAN BLOB VIA
     * FETCH: fetch(blob:...) -> blob -> FileReader.readAsDataURL ->
     * base64 -> FolderKantorBlob.saveBase64. Hanya bisa membaca blob
     * yang masih ada dan se-origin dengan halaman; bila blob sudah
     * dicabut (revokeObjectURL) atau beda origin, fetch melempar ->
     * saveError mencatat alasannya ke log + toast. Dipakai bila
     * registry hook MISS (blob dibuat sebelum hook terpasang, di
     * iframe/origin lain, atau hook gagal dipasang).
     * evaluateJavascript WAJIB di thread UI — dibungkus runOnUiThread.
     */
    private fun fetchBlobViaJs(index: Int, url: String, fileName: String, mimeType: String?) {
        val wv = tabWebViews[index]
        if (wv == null) {
            DownloadLog.append(this, "TAB$index BLOB GAGAL file=$fileName (WebView tab tidak ada)")
            toastOnMain("Download gagal: tab tidak tersedia")
            return
        }
        val js = "(async function(){try{" +
            "var r=await fetch(" + JSONObject.quote(url) + ");" +
            "if(!r.ok){FolderKantorBlob.saveError('fetch blob HTTP '+r.status);return;}" +
            "var b=await r.blob();" +
            "var rd=new FileReader();" +
            "rd.onloadend=function(){FolderKantorBlob.saveBase64(rd.result," + JSONObject.quote(fileName) + "," + JSONObject.quote(mimeType ?: "application/octet-stream") + ");};" +
            "rd.onerror=function(){FolderKantorBlob.saveError('FileReader gagal membaca blob');};" +
            "rd.readAsDataURL(b);" +
            "}catch(e){FolderKantorBlob.saveError('fetch blob gagal: '+e);}})();"
        runOnUiThread {
            try {
                wv.evaluateJavascript(js, null)
            } catch (t: Throwable) {
                DownloadLog.append(this, "TAB$index BLOB GAGAL file=$fileName evaluateJavascript ${t.javaClass.simpleName}")
                toastOnMain("Download gagal: " + t.javaClass.simpleName)
            }
        }
    }

    /**
     * v6.1 — UNDUHAN DATA: URL (data:<mime>;base64,...) di-decode
     * langsung di Kotlin — isinya sudah lengkap di URL itu sendiri,
     * tidak perlu JS dan tidak perlu jaringan. Bukan base64 =
     * URL-decode biasa. Disimpan via DownloadLog.saveFile (MediaStore,
     * pola sama seperti log).
     */
    private fun saveDataUrl(index: Int, url: String, fileName: String, mimeType: String?) {
        try {
            val comma = url.indexOf(',')
            if (comma < 0) {
                DownloadLog.append(this, "TAB$index DATA GAGAL file=$fileName (URL data tidak valid)")
                toastOnMain("Download gagal: URL data tidak valid")
                return
            }
            val header = url.substring(0, comma)
            val payload = url.substring(comma + 1)
            val bytes = if (header.contains(";base64")) {
                Base64.decode(payload, Base64.DEFAULT)
            } else {
                java.net.URLDecoder.decode(payload, "UTF-8").toByteArray(Charsets.UTF_8)
            }
            val mime = mimeType
                ?: header.removePrefix("data:").substringBefore(';').takeIf { it.isNotBlank() }
            val path = DownloadLog.saveFile(this, fileName, mime, bytes)
            if (path != null) {
                DownloadLog.append(this, "TAB$index DATA OK file=$fileName bytes=${bytes.size} -> $path")
                toastOnMain("File tersimpan di $path")
            } else {
                DownloadLog.append(this, "TAB$index DATA GAGAL file=$fileName (tidak bisa menulis)")
                toastOnMain("Download gagal: tidak bisa menyimpan file")
            }
        } catch (t: Throwable) {
            DownloadLog.append(this, "TAB$index DATA GAGAL file=$fileName ${t.javaClass.simpleName}")
            toastOnMain("Download gagal: " + t.javaClass.simpleName)
        }
    }

    /**
     * v6.1 — JEMBATAN JS UNTUK UNDUHAN BLOB: (satu instance per tab,
     * dipasang di setupTab sebagai "FolderKantorBlob"). Metode
     * @JavascriptInterface dipanggil dari thread jembatan JS WebView
     * (BUKAN main): tulis file + log boleh langsung di thread itu,
     * Toast WAJIB lewat toastOnMain. Alasan gagal dipotong 120 karakter
     * supaya log tetap bersih (pesan error JS tidak mengandung cookie).
     */
    private inner class BlobBridge(private val tabIndex: Int) {
        @JavascriptInterface
        fun saveBase64(dataUrl: String?, fileName: String?, mimeType: String?) {
            try {
                val name = fileName?.ifBlank { null } ?: "download.bin"
                val data = dataUrl
                if (data == null) {
                    DownloadLog.append(this@MainActivity, "TAB$tabIndex BLOB GAGAL file=$name (data kosong)")
                    toastOnMain("Download gagal: data kosong")
                    return
                }
                val comma = data.indexOf(',')
                if (!data.startsWith("data:") || comma < 0) {
                    DownloadLog.append(this@MainActivity, "TAB$tabIndex BLOB GAGAL file=$name (data URL tidak valid)")
                    toastOnMain("Download gagal: data tidak valid")
                    return
                }
                val bytes = Base64.decode(data.substring(comma + 1), Base64.DEFAULT)
                val path = DownloadLog.saveFile(this@MainActivity, name, mimeType, bytes)
                if (path != null) {
                    DownloadLog.append(this@MainActivity, "TAB$tabIndex BLOB OK file=$name bytes=${bytes.size} -> $path")
                    toastOnMain("File tersimpan di $path")
                } else {
                    DownloadLog.append(this@MainActivity, "TAB$tabIndex BLOB GAGAL file=$name (tidak bisa menulis)")
                    toastOnMain("Download gagal: tidak bisa menyimpan file")
                }
            } catch (t: Throwable) {
                DownloadLog.append(this@MainActivity, "TAB$tabIndex BLOB GAGAL ${t.javaClass.simpleName}")
                toastOnMain("Download gagal: " + t.javaClass.simpleName)
            }
        }

        @JavascriptInterface
        fun saveError(reason: String?) {
            val r = (reason ?: "tidak diketahui").take(120)
            DownloadLog.append(this@MainActivity, "TAB$tabIndex BLOB GAGAL $r")
            toastOnMain("Download gagal: $r")
        }
    }

    /**
     * v6.3 — JEMBATAN SALIN CLIPBOARD: (satu instance per tab,
     * dipasang di setupTab sebagai "FolderKantorCopy"). Metode
     * @JavascriptInterface dipanggil dari thread jembatan JS WebView
     * (BUKAN main) — seperti BlobBridge: tulis clipboard + log boleh
     * langsung di thread itu. copy(text) menulis teks ke
     * ClipboardManager.setPrimaryClip — jalur salin yang tidak
     * bergantung pada halaman. ISI TEKS TIDAK PERNAH dicatat ke log
     * (hanya jumlah karakter) — teks yang disalin bisa berisi apa
     * saja, dan file log ada di Download publik yang bisa diteruskan.
     * Salin gagal = log saja (bukan crash, bukan toast): jalur salin
     * sistem (default action event copy) tetap mendapat gilirannya.
     */
    private inner class CopyBridge(private val tabIndex: Int) {
        @JavascriptInterface
        fun copy(text: String?) {
            try {
                val t = text ?: return
                if (t.isEmpty()) return
                val cm = getSystemService(CLIPBOARD_SERVICE) as? ClipboardManager ?: return
                cm.setPrimaryClip(ClipData.newPlainText("Folder Kantor", t))
                DownloadLog.append(this@MainActivity, "TAB$tabIndex COPY OK chars=${t.length}")
                // v7 — UMPAN BALIK SALIN: toast "Disalin ✓" (standar,
                // SHORT — custom toast view diblokir di API 30+, jadi
                // pil hijau mockup diganti toast sistem yang pasti
                // tampil). Tanpa ini, salin yang gagal diam-diam (bug
                // v6.3) tidak bisa dibedakan dari yang berhasil.
                // Dibatasi 1 toast / 1,5 detik: capture handler +
                // polyfill bisa memanggil copy dua kali untuk satu
                // aksi salin yang sama.
                val now = SystemClock.uptimeMillis()
                if (now - lastCopyToastAt >= 1500) {
                    lastCopyToastAt = now
                    toastOnMain("Disalin ✓", Toast.LENGTH_SHORT)
                }
            } catch (t: Throwable) {
                DownloadLog.append(this@MainActivity, "TAB$tabIndex COPY GAGAL ${t.javaClass.simpleName}")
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
