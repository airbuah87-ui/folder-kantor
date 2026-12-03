package id.magang.folderkantor

import android.app.Application

/**
 * Folder Kantor — PoC v3 (bare / telanjang).
 *
 * Satu-satunya tugas kelas ini: memasang penangkap crash (CrashCatcher)
 * di titik PALING AWAL — Application.onCreate, sebelum activity apa pun
 * dibuat. Kenapa di sini, bukan di MainActivity seperti v2: v2 memasang
 * penangkap di MainActivity.onCreate SESUDAH super.onCreate()
 * (AppCompatActivity + delegate + tema); crash di dalam super.onCreate
 * tidak pernah tertangkap dan tidak meninggalkan jejak — persis gejala
 * v2 (crash identik, tanpa jejak diagnostik).
 *
 * CrashCatcher menulis stack trace lengkap ke folder Download (file
 * `folder-kantor-crash-YYYYMMDD-HHmmss.txt`, via MediaStore) + cadangan
 * di getExternalFilesDir (`folder-kantor-crash.txt`). Peluncuran berikut
 * menampilkan jejak itu di layar error (bisa disalin/screenshot).
 * Jangan pasang handler kedua di mana pun — CrashCatcher.install
 * idempotent dan handler terakhir menang.
 *
 * BATAS JUJUR: crash NATIVE (library WebView/Chromium, bukan exception
 * Java) tidak bisa ditangkap handler ini. Kalau v3 telanjang masih crash
 * tanpa jejak, itu bukti penyebabnya di luar kode aplikasi, dan langkah
 * berikut adalah `adb logcat`.
 */
class FolderKantorApp : Application() {

    override fun onCreate() {
        super.onCreate()
        // SATU penangkap crash saja, di titik paling awal (sebelum activity
        // apa pun). CrashCatcher menulis stack trace lengkap ke folder
        // Download (timestamped) + cadangan di getExternalFilesDir, dan
        // MainActivity membacanya kembali via CrashCatcher.readTrace().
        // Jangan pasang handler kedua di sini — handler terakhir yang
        // dipasang akan menimpa yang pertama.
        CrashCatcher.install(this)
    }
}
