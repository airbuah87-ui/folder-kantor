package id.magang.folderkantor

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Penangkap crash PoC v3 — berburu bukti, bukan dugaan.
 *
 * Dipasang di Application.onCreate (titik paling awal sebelum activity apa
 * pun) dan sekali lagi di awal MainActivity.onCreate sebagai cadangan.
 * Bila aplikasi crash oleh exception Java apa pun, handler menulis STACK
 * TRACE LENGKAP (nama exception + baris penyebab + penyebab berantai) ke:
 *  (a) folder Download publik via MediaStore
 *      (file `folder-kantor-crash-YYYYMMDD-HHmmss.txt`; tanpa izin tambahan
 *      di API 29+; di API 26-28 penulisan ini bisa gagal — ditangkap, lanjut),
 *  (b) cadangan di getExternalFilesDir aplikasi
 *      (`folder-kantor-crash.txt`, selalu ditulis ulang dengan jejak terbaru).
 * Isi jejak HANYA data teknis (waktu, versi aplikasi, thread, stack trace) —
 * bukan data pribadi, bukan URL, bukan cookie, bukan isi halaman.
 * Handler TIDAK PERNAH crash sendiri (semua dibungkus try/catch), lalu
 * meneruskan ke handler sebelumnya supaya proses tetap mati normal.
 */
object CrashCatcher {

    private const val BACKUP_FILE = "folder-kantor-crash.txt"
    private const val DOWNLOAD_PREFIX = "folder-kantor-crash-"

    @Volatile
    private var installed = false

    fun install(context: Context) {
        synchronized(this) {
            if (installed) return
            installed = true
        }
        val appContext = context.applicationContext
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            try {
                val trace = buildTrace(appContext, thread, e)
                writeToDownloads(appContext, trace)
                writeBackup(appContext, trace)
            } catch (_: Throwable) {
                // Jangan pernah crash di dalam penangkap crash.
            }
            // Teruskan ke handler sebelumnya (biasanya mematikan proses).
            try {
                prev?.uncaughtException(thread, e)
            } catch (_: Throwable) {
            }
            if (prev == null) {
                try {
                    android.os.Process.killProcess(android.os.Process.myPid())
                } catch (_: Throwable) {
                }
            }
        }
    }

    private fun buildTrace(context: Context, thread: Thread, e: Throwable): String {
        val sw = StringWriter()
        e.printStackTrace(PrintWriter(sw))
        val version = try {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        } catch (_: Exception) {
            "?"
        }
        val now = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        return "Folder Kantor — jejak crash\n" +
            "waktu=$now\n" +
            "versi=$version\n" +
            "thread=${thread.name}\n" +
            "--- stack trace ---\n$sw"
    }

    /** (a) Folder Download publik via MediaStore. Gagal = diam, ada cadangan. */
    private fun writeToDownloads(context: Context, trace: String) {
        try {
            val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, DOWNLOAD_PREFIX + stamp + ".txt")
                put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                }
            }
            val uri = context.contentResolver.insert(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI, values
            ) ?: return
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(trace.toByteArray(Charsets.UTF_8))
                out.flush()
            }
        } catch (_: Throwable) {
            // API 26-28 tanpa izin storage, atau MediaStore tidak tersedia:
            // abaikan — file cadangan di (b) tetap ditulis.
        }
    }

    /** (b) Cadangan di penyimpanan privat aplikasi (selalu bisa ditulis). */
    private fun writeBackup(context: Context, trace: String) {
        try {
            val dir = context.getExternalFilesDir(null) ?: context.filesDir
            File(dir, BACKUP_FILE).writeText(trace)
        } catch (_: Throwable) {
        }
    }

    /** Baca jejak crash terakhir (dari file cadangan), null bila tidak ada. */
    fun readTrace(context: Context): String? {
        return try {
            val dir = context.getExternalFilesDir(null) ?: context.filesDir
            val f = File(dir, BACKUP_FILE)
            if (f.exists()) f.readText().takeIf { it.isNotBlank() } else null
        } catch (_: Exception) {
            null
        }
    }

    fun deleteTrace(context: Context) {
        try {
            val dir = context.getExternalFilesDir(null) ?: context.filesDir
            File(dir, BACKUP_FILE).delete()
        } catch (_: Exception) {
        }
    }
}
