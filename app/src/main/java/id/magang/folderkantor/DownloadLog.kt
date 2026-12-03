package id.magang.folderkantor

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Log diagnosis unduhan + penyimpan file unduhan blob: (v6.1).
 *
 * MASALAH YANG DIPECAHKAN: di v6, tap file di chat yang tidak
 * menghasilkan apa-apa tidak meninggalkan bukti apa pun — tidak ada
 * toast, tidak ada file, tidak ada jejak. Tidak bisa dibedakan apakah
 * DownloadListener tidak terpanggil (tap membuka preview in-page)
 * atau terpanggil dengan URL blob: yang ditolak DownloadManager.
 * Mulai v6.1, SETIAP percobaan unduh dicatat satu baris ke
 * `folder-kantor-download-log.txt` di folder Download publik, supaya
 * tes berikutnya menghasilkan bukti tertulis walau toast terlewat —
 * Guru tinggal mengirim file log itu.
 *
 * ISI LOG (hanya ini, tidak lebih): waktu, nomor tab, skema URL
 * (http/https/blob/data), host (bila http/https), nama file, mime,
 * ada/tidak contentDisposition, dan hasil (ENQUEUE OK + id,
 * ENQUEUE GAGAL + nama exception, BLOB/DATA OK + ukuran byte +
 * jalur, BLOB/DATA GAGAL + alasan singkat). TIDAK PERNAH URL
 * lengkap (bisa mengandung token sesi), TIDAK PERNAH cookie,
 * TIDAK PERNAH isi file.
 *
 * PENULISAN (pola sama seperti CrashCatcher — tanpa izin baru):
 * (a) folder Download publik via MediaStore (API 29+): file log
 * dicari berdasarkan DISPLAY_NAME; bila sudah ada, baris DITAMBAHKAN
 * (mode "wa"); bila belum ada, dibuat baru. (b) Cadangan di
 * getExternalFilesDir aplikasi (selalu bisa ditulis, appendText).
 * Semua dibungkus try/catch — log tidak boleh crash aplikasi.
 *
 * saveFile: menyimpan byte ke Download publik via MediaStore
 * (API 29+, tanpa izin baru). API 26-28: fallback ke penyimpanan
 * privat aplikasi dan mengembalikan jalur absolutnya supaya toast /
 * log tetap jujur tentang di mana file itu berada.
 *
 * v6.4 — SANITASI NAMA FILE (insiden 18:21 WIB: tap APK hasil unduhan
 * di chat -> dialog "Cari di Play Store?" — sama seperti insiden
 * 17:53 WIB, tapi kali ini file yang dikirim bernama bersih
 * folder-kantor-v63.apk, jadi penyebabnya BUKAN tabrakan nama).
 * Temuan jalur (dari kode): guessFileName pada URL blob: hanya
 * menghasilkan UUID tanpa ekstensi; mime generik memberi .bin / tanpa
 * ekstensi; saveFile lama tidak menyentuh nama sama sekali. Karena
 * itu SEMUA jalur unduhan kini lewat resolveFileName (SATU tempat):
 * (a) utamakan nama dari atribut download anchor (khusus blob:),
 * lalu Content-Disposition, (b) segmen terakhir path URL, lalu
 * tebakan guessFileName; (c) bila tanpa ekstensi (atau ekstensi
 * generik/mismatch) tambahkan/ganti ekstensi dari mime (apk/pdf/zip/
 * jpg/png/txt/dll); (d) perbaiki "nama.apk (1)" -> "nama.apk",
 * duplikat bernomor SEBELUM ekstensi ("nama (1).apk") lewat
 * uniqueDisplayName; (e) hapus karakter tak aman. Nama AKHIR dicatat
 * "SAVE AS <nama>" di log — nama saja, JANGAN isi file.
 */
object DownloadLog {

    const val LOG_NAME = "folder-kantor-download-log.txt"

    private fun stamp(): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())

    /** Tambah SATU baris ke log (Download publik + cadangan privat). */
    @Synchronized
    fun append(context: Context, line: String) {
        val full = stamp() + " " + line + "\n"
        // (a) Download publik via MediaStore (API 29+; tanpa izin baru).
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val existing = findLogUri(context)
                if (existing != null) {
                    resolver.openOutputStream(existing, "wa")?.use { out ->
                        out.write(full.toByteArray(Charsets.UTF_8))
                        out.flush()
                    }
                } else {
                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, LOG_NAME)
                        put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
                        put(
                            MediaStore.MediaColumns.RELATIVE_PATH,
                            Environment.DIRECTORY_DOWNLOADS
                        )
                    }
                    val newUri = resolver.insert(
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI, values
                    )
                    newUri?.let {
                        resolver.openOutputStream(it)?.use { out ->
                            out.write(full.toByteArray(Charsets.UTF_8))
                            out.flush()
                        }
                    }
                }
            }
        } catch (_: Throwable) {
            // MediaStore gagal (mis. API 26-28 tanpa izin): cadangan di (b).
        }
        // (b) Cadangan di penyimpanan privat aplikasi (selalu bisa ditulis).
        try {
            val dir = context.getExternalFilesDir(null) ?: context.filesDir
            File(dir, LOG_NAME).appendText(full, Charsets.UTF_8)
        } catch (_: Throwable) {
        }
    }

    /** Cari URI file log di Download publik berdasarkan DISPLAY_NAME. */
    private fun findLogUri(context: Context): Uri? {
        return try {
            val projection = arrayOf(MediaStore.MediaColumns._ID)
            val selection = MediaStore.MediaColumns.DISPLAY_NAME + " = ?"
            val cursor = context.contentResolver.query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                projection, selection, arrayOf(LOG_NAME), null
            ) ?: return null
            cursor.use {
                if (it.moveToFirst()) {
                    val id = it.getLong(
                        it.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                    )
                    ContentUris.withAppendedId(
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI, id
                    )
                } else {
                    null
                }
            }
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * v6.4 — PETA mime -> ekstensi. Hanya mime SPESIFIK yang dipetakan;
     * mime generik (application/octet-stream, kosong, null) TIDAK
     * dipetakan — tidak ada informasi jenis file di dalamnya, jadi
     * ekstensi dari nama file (bila ada) dipertahankan.
     */
    private val MIME_EXTENSIONS = mapOf(
        "application/vnd.android.package-archive" to "apk",
        "application/pdf" to "pdf",
        "application/zip" to "zip",
        "application/x-zip-compressed" to "zip",
        "image/jpeg" to "jpg",
        "image/png" to "png",
        "image/gif" to "gif",
        "image/webp" to "webp",
        "text/plain" to "txt",
        "text/csv" to "csv",
        "text/html" to "html",
        "application/json" to "json",
        "video/mp4" to "mp4",
        "audio/mpeg" to "mp3",
        "application/msword" to "doc",
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document" to "docx",
        "application/vnd.ms-excel" to "xls",
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" to "xlsx"
    )

    /** Ekstensi yang "punya arti" (bukan .bin/.dat/.tmp generik). */
    private val KNOWN_EXTENSIONS = setOf(
        "apk", "pdf", "zip", "jpg", "jpeg", "png", "gif", "webp",
        "txt", "csv", "html", "htm", "json", "mp4", "mp3", "doc",
        "docx", "xls", "xlsx", "ppt", "pptx", "epub", "md", "log", "gz", "tar"
    )

    /** Normalisasi mime: kecil + buang parameter ("; charset=..."). */
    private fun extensionForMime(mimeType: String?): String? {
        val m = mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.US) ?: return null
        if (m.isEmpty()) return null
        return MIME_EXTENSIONS[m]
    }

    /** Ambil filename= dari Content-Disposition (quoted, unquoted, RFC 5987). */
    private fun parseCdFilename(contentDisposition: String?): String? {
        if (contentDisposition.isNullOrBlank()) return null
        // RFC 5987: filename*=UTF-8''nama%20file.apk
        val star = Regex("filename\\*\\s*=\\s*[^']*'[^']*'([^;\\s]+)", RegexOption.IGNORE_CASE)
            .find(contentDisposition)?.groupValues?.getOrNull(1)
        if (!star.isNullOrBlank()) {
            try {
                return java.net.URLDecoder.decode(star, "UTF-8")
            } catch (_: Throwable) {
            }
        }
        // Biasa: filename="nama file.apk" atau filename=nama.apk
        val plain = Regex("filename\\s*=\\s*\"([^\"]+)\"", RegexOption.IGNORE_CASE)
            .find(contentDisposition)?.groupValues?.getOrNull(1)
            ?: Regex("filename\\s*=\\s*([^;\\s]+)", RegexOption.IGNORE_CASE)
                .find(contentDisposition)?.groupValues?.getOrNull(1)
        return plain?.trim()?.takeIf { it.isNotEmpty() }
    }

    /** Segmen terakhir path URL (tanpa query/fragment, URL-decode). */
    private fun lastUrlSegment(url: String?): String? {
        if (url.isNullOrBlank()) return null
        return try {
            val noFrag = url.substringBefore('#').substringBefore('?')
            val decoded = try {
                java.net.URLDecoder.decode(noFrag, "UTF-8")
            } catch (_: Throwable) {
                noFrag
            }
            val seg = decoded.substringAfterLast('/').trim()
            seg.takeIf { it.isNotEmpty() }
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * v6.4 — SATU TEMPAT sanitasi nama file, dipakai SEMUA jalur unduhan
     * (http/https DownloadManager, blob: via JS bridge, data: decode).
     * Urutan sumber nama: (a) preferredName (atribut download anchor —
     * satu-satunya sumber nama asli di jalur blob:, ditangkap listener
     * klik di installBlobHook), lalu Content-Disposition, (b) segmen
     * terakhir path URL, lalu fallbackName (tebakan URLUtil
     * .guessFileName dari pemanggil). Kemudian: (d) buang akhiran
     * duplikat SETELAH ekstensi ("nama.apk (1)" -> "nama.apk"; akhiran
     * " (N)" SEBELUM ekstensi adalah penomoran SAH — jangan dihapus);
     * (e) hapus karakter tak aman; (c) ekstensi dicocokkan dengan mime:
     * tanpa ekstensi -> tambahkan dari mime bila diketahui; ekstensi
     * generik (.bin/.dat/.tmp) + mime spesifik -> ganti; ekstensi
     * dikenal tapi beda dengan mime spesifik -> mime menang (nama dari
     * URL/CD bisa usang). Mime generik tidak pernah mengubah ekstensi
     * yang sudah ada. Bila mime tidak dikenal DAN tidak ada ekstensi,
     * nama dibiarkan apa adanya (pemanggil mencatat peringatan ke log
     * bila perlu) — JANGAN menebak ekstensi.
     */
    fun resolveFileName(
        url: String?,
        contentDisposition: String?,
        mimeType: String?,
        fallbackName: String?,
        preferredName: String? = null
    ): String {
        var candidate = preferredName?.trim()
            ?.takeIf { it.isNotEmpty() && !it.contains('/') && !it.contains('\\') }
            ?: parseCdFilename(contentDisposition)
            ?: lastUrlSegment(url)
            ?: fallbackName?.trim()?.takeIf { it.isNotEmpty() }
            ?: "download"
        // (d) Perbaiki akhiran duplikat SETELAH ekstensi: "nama.apk (1)"
        // / "nama.apk (1) (2)" -> "nama.apk".
        candidate = candidate.replace(Regex("(\\.[A-Za-z0-9]+)((?:\\s*\\(\\d+\\))+)$"), "$1")
        // Bila tidak ada ekstensi sama sekali, akhiran " (N)" juga
        // penanda duplikat: "Laporan (1)" -> "Laporan".
        if (!candidate.contains('.')) {
            candidate = candidate.replace(Regex("\\s*\\(\\d+\\)$"), "").trim()
        }
        // (e) Hapus karakter yang tidak aman untuk nama file.
        candidate = candidate
            .map { ch ->
                if (ch == '/' || ch == '\\' || ch == ':' || ch == '*' || ch == '?' ||
                    ch == '"' || ch == '<' || ch == '>' || ch == '|' || ch.code < 32
                ) ' ' else ch
            }
            .joinToString("")
            .replace(Regex(" {2,}"), " ")
            .trim()
            .trim('.')
        if (candidate.isEmpty()) candidate = "download"
        // (c) Ekstensi vs mime.
        val expected = extensionForMime(mimeType)
        val dot = candidate.lastIndexOf('.')
        val currentExt = if (dot > 0 && dot < candidate.length - 1) {
            candidate.substring(dot + 1).lowercase(Locale.US)
        } else {
            null
        }
        // Alias yang setara — jangan ditulis ulang: jpeg==jpg, htm==html.
        val sameFamily = (currentExt == "jpeg" && expected == "jpg") ||
            (currentExt == "htm" && expected == "html")
        return when {
            // Tidak ada ekstensi: tambahkan dari mime bila diketahui.
            currentExt == null -> if (expected != null) "$candidate.$expected" else candidate
            // Ekstensi generik + mime spesifik: ganti dengan mime.
            (currentExt == "bin" || currentExt == "dat" || currentExt == "tmp" ||
                currentExt == "download") && expected != null ->
                candidate.substring(0, dot + 1) + expected
            // Ekstensi dikenal tapi beda dengan mime spesifik: mime menang.
            expected != null && !sameFamily && currentExt != expected &&
                currentExt in KNOWN_EXTENSIONS ->
                candidate.substring(0, dot + 1) + expected
            else -> candidate
        }
    }

    /**
     * v6.4 — ANTI-DUPLIKAT: bila nama sudah ada di folder Download, beri
     * nomor SEBELUM ekstensi ("nama (1).apk", "nama (2).apk") — JANGAN
     * PERNAH sesudah ekstensi ("nama.apk (1)" = ekstensi rusak, insiden
     * 17:53 WIB). Pengecekan lewat MediaStore (API 29+): tanpa izin
     * penyimpanan, query hanya melihat file yang dibuat aplikasi ini
     * sendiri — itu justru set yang bisa bertabrakan dengan unduhan
     * aplikasi ini. API 26-28: File.exists di penyimpanan privat.
     * Bila pengecekan gagal (apa pun alasannya), kembalikan nama apa
     * adanya — jangan gagalkan unduhan karena pemeriksaannya.
     */
    fun uniqueDisplayName(context: Context, name: String): String {
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        fun exists(candidate: String): Boolean {
            return try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val projection = arrayOf(MediaStore.MediaColumns._ID)
                    val selection = MediaStore.MediaColumns.DISPLAY_NAME + " = ?"
                    val cursor = context.contentResolver.query(
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                        projection, selection, arrayOf(candidate), null
                    ) ?: return false
                    cursor.use { it.moveToFirst() }
                } else {
                    val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                        ?: context.getExternalFilesDir(null)
                    dir != null && File(dir, candidate).exists()
                }
            } catch (_: Throwable) {
                false
            }
        }
        if (!exists(name)) return name
        for (i in 1..99) {
            val numbered = "$base ($i)$ext"
            if (!exists(numbered)) return numbered
        }
        return "$base (${System.currentTimeMillis()})$ext"
    }

    /**
     * Simpan byte ke folder Download publik (MediaStore, API 29+).
     * Mengembalikan jalur tampil ("Download/<nama>") bila berhasil,
     * null bila gagal. API 26-28: fallback ke penyimpanan privat
     * aplikasi (jalur absolut dikembalikan supaya toast/log jujur).
     */
    fun saveFile(
        context: Context,
        fileName: String,
        mimeType: String?,
        bytes: ByteArray
    ): String? {
        // v6.4 — NAMA AKHIR (choke point semua jalur tulis file):
        // sanitasi (ekstensi cocok mime, perbaiki "nama.apk (1)") +
        // anti-duplikat ("nama (1).apk"). Baris "SAVE AS" di log
        // membuktikan nama yang benar-benar tersimpan.
        val safeName = uniqueDisplayName(context, resolveFileName(null, null, mimeType, fileName))
        append(context, "SAVE AS $safeName")
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, safeName)
                    put(
                        MediaStore.MediaColumns.MIME_TYPE,
                        mimeType ?: "application/octet-stream"
                    )
                    put(
                        MediaStore.MediaColumns.RELATIVE_PATH,
                        Environment.DIRECTORY_DOWNLOADS
                    )
                }
                val uri = context.contentResolver.insert(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI, values
                ) ?: return null
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(bytes)
                    out.flush()
                }
                return Environment.DIRECTORY_DOWNLOADS + "/" + safeName
            }
        } catch (_: Throwable) {
            // Jatuh ke fallback di bawah.
        }
        return try {
            val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                ?: context.getExternalFilesDir(null)
                ?: context.filesDir
            val f = File(dir, safeName)
            f.writeBytes(bytes)
            f.absolutePath
        } catch (_: Throwable) {
            null
        }
    }
}
