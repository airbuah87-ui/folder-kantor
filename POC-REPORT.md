# Laporan PoC — Folder Kantor (1 kompartemen WebView muse.ai)

**Tanggal:** 3 Desember 2026
**Status: APK DEBUG JADI & TERVERIFIKASI (di mesin ini) — belum diuji di HP**
**APK:** `app/build/outputs/apk/debug/app-debug.apk` (2.597.252 byte / 2,5 MB)
**SHA-256:** `d2826c51571e24559f796a0a9e830ced49f3bc1ac330f4a08ab4a7f979d3dae4`
**Paket:** `id.magang.folderkantor` · versi `0.1.0-poc` (versionCode 1)
**Ruang lingkup PoC ini:** SATU kompartemen WebView untuk muse.ai (profil "anak-magang").
Cangkang 2 tab (Anak Magang + Bang Buzz) TIDAK dikerjakan di sini — menunggu
persetujuan laporan ini. Repo GitHub BELUM dibuat (langkah 3, setelah PoC lolos).

---

## 1. Toolchain & versi yang dipakai

Semua di bawah `~/workspace/android-sdk/` (persisten di home, bukan /opt atau /usr/local):

| Komponen | Versi | Sumber |
|---|---|---|
| JDK | Temurin 17.0.21.1+2 | unduhan resmi Adoptium |
| Android SDK | platform android-34 (API 34, Android 14), build-tools 34.0.0 + 35.0.1 | dl.google.com via curl (sdkmanager tidak bisa dipakai — lihat §5) |
| platform-tools | r37.0.3 | dl.google.com via curl |
| Gradle | 8.7 (wrapper tersedia, tapi TIDAK bisa jalan di VM ini — lihat §5) | gradle.org |
| Kotlin compiler | kotlinc-jvm 2.0.20 (JRE 17) | kotlinlang.org |
| Android Gradle Plugin | 8.5.2 (di `build.gradle.kts`, untuk build Gradle standar nanti) | — |
| Dependensi | androidx.webkit 1.12.1, appcompat 1.7.0, core-ktx 1.13.1, activity-ktx 1.9.2 — 49 artefak total, diselesaikan Gradle-style (versi tertinggi menang) oleh `resolve_deps.py`, daftar di `manual-deps.txt` | repo.maven.apache.org via curl |

Perintah build: `bash build-manual.sh` (dari `~/workspace/folder-kantor/`).
Env: `source ~/workspace/android-sdk/env.sh` dulu (JAVA_HOME, ANDROID_HOME, PATH).

---

## 2. Implementasi per poin spek

Semua di `app/src/main/java/id/magang/folderkantor/MainActivity.kt`
(+ `AndroidManifest.xml`, `res/layout/activity_main.xml`, `res/values/*`).

| # | Poin spek | Status | Keterangan |
|---|---|---|---|
| 1 | Satu Activity + satu WebView memuat https://muse.ai | ✅ Jadi | `MainActivity` (AppCompatActivity), `WebView` full-screen di `FrameLayout`, `loadUrl("https://muse.ai")`. |
| 2 | Isolasi data: profil bernama via AndroidX WebKit ProfileStore (direktori data sendiri — cookie & storage terpisah; arsitektur siap 2 profil) | ✅ Jadi (dengan koreksi API) | Profil `"anak-magang"` dibuat lewat `ProfileStore.getInstance().getOrCreateProfile("anak-magang")`, lalu ditempel ke WebView dengan `WebViewCompat.setProfile(webView, "anak-magang")` **sebelum** konten apa pun dimuat. Cookie manager diambil dari profil (`profile.cookieManager`) — bukan yang global. Profil ke-2 nanti tinggal `getOrCreateProfile("bang-buzz")` + satu WebView lagi. **Koreksi penting:** API yang sebenarnya BUKAN konstruktor `WebView(context, attrs, defStyle, profile)` (tidak ada di platform API 34) dan BUKAN `ProfileStore.getInstance(context)` (tanpa argumen) — keduanya saya perbaiki setelah memeriksa isi `webkit-1.12.1.aar` dengan `javap`. Bila perangkat tidak mendukung `MULTI_PROFILE`, ada fallback WebView standar + toast peringatan (isolasi TIDAK berlaku di fallback — v2 wajib memeriksa ini sebelum membuat tab ke-2). |
| 3 | TANPA FLAG_SECURE (screenshot boleh); clipboard default bebas | ✅ Jadi | `FLAG_SECURE` tidak ada di kode mana pun (hanya disebut di komentar). Clipboard tidak disentuh — default Android (bebas keluar-masuk). |
| 4 | File chooser + download handler | ✅ Jadi | `WebChromeClient.onShowFileChooser` → `ActivityResultContracts.GetMultipleContents()` (mendukung pilih banyak file; batal = array kosong supaya halaman tidak menggantung). `DownloadListener` → `DownloadManager` (cookie profil + User-Agent diteruskan, folder Downloads publik, notifikasi terlihat). |
| 5 | Sesi login PERSISTEN (tanpa clear-data saat destroy) | ✅ Jadi (kode) | `onDestroy()` hanya memanggil `webView.destroy()` — tidak ada `clearCache`, `clearHistory`, `removeAllCookies`, atau `deleteDatabase` di mana pun. Cookie di-flush di `onPause`/`onResume` (`cookieManager.flush()`). **Persistensi nyata setelah restart HP tetap harus diuji di HP Guru (lihat §4).** |
| 6 | Tanpa analitik, tanpa logging kredensial, tanpa jaringan selain yang dibutuhkan muse.ai. Izin seminimal mungkin | ✅ Jadi | Tanpa analytics, tanpa SDK pihak ketiga, tanpa logging kredensial (tidak ada log yang mencetak URL/cookie/isi halaman). Izin di manifest: `INTERNET` + `WRITE_EXTERNAL_STORAGE` (maxSdkVersion 28, untuk file chooser/download di Android lama). `aapt2 dump badging` juga menampilkan `READ_EXTERNAL_STORAGE` (maxSdkVersion 28) — itu ditambahkan otomatis oleh aapt karena `WRITE_EXTERNAL_STORAGE` menyiratkannya di API ≤ 28, bukan izin tambahan yang saya minta. Tanpa `CAMERA`/`RECORD_AUDIO`: permintaan izin mic/kamera dari halaman WebView otomatis DITOLAK (tidak ada override `onPermissionRequest`) — fitur suara butuh penanganan izin eksplisit di v2. |
| 7 | Kotlin + Gradle, target SDK terbaru yang masuk akal, minSdk 26 | ✅ Jadi | Kotlin 2.0.20; `compileSdk 34`, `targetSdk 34`, `minSdk 26` (Samsung A35, Android 14+). Proyek Gradle standar lengkap (`settings.gradle.kts`, `build.gradle.kts` Kotlin DSL, `gradle.properties`) — build Gradle-nya sendiri belum bisa jalan di VM ini (lihat §5). |
| 8 | Jaringan: hanya muse.ai + host auth Google | ✅ Jadi | `WebViewClient.shouldOverrideUrlLoading` + `shouldInterceptRequest`: host yang diizinkan: `muse.ai` (+ semua subdomain via aturan subdomain), `accounts.google.com`, `myaccount.google.com`, `ssl.gstatic.com`, `www.gstatic.com`, `fonts.googleapis.com`, `fonts.gstatic.com`, `lh3.googleusercontent.com`. Navigasi ke luar daftar → diblokir + toast. Subresource di luar daftar → respons 403 kosong. Skema `data:`/`blob:` diloloskan (dipakai halaman web modern). |

### Host Google yang dibuka — eksplisit sesuai spek
| Host | Alasan dibuka |
|---|---|
| `accounts.google.com` | Alur login Google (OAuth) — tanpa ini login Google tidak bisa jalan. |
| `myaccount.google.com` | Halaman akun/keamanan Google yang dibuka alur login. |
| `ssl.gstatic.com`, `www.gstatic.com` | Aset statis (JS/CSS) yang dipakai halaman login Google. |
| `fonts.googleapis.com`, `fonts.gstatic.com` | Font yang dipakai halaman Google. |
| `lh3.googleusercontent.com` | Foto profil / avatar akun Google. |

**Catatan batas:** muse.ai TIDAK bisa dijangkau dari VM ini (proxy egress mengembalikan
403 pada CONNECT), jadi daftar host di atas TIDAK bisa diverifikasi terhadap halaman
muse.ai yang asli. `*.muse.ai` sudah diizinkan via aturan subdomain. **Uji di HP Guru
akan memperlihatkan bila ada host CDN muse.ai lain yang belum masuk daftar** — bila
halaman tampak rusak/blank sebagian, itu penyebab pertama yang harus dicek.

---

## 3. Yang terverifikasi di mesin ini

- ✅ `bash build-manual.sh` selesai dengan **exit 0** (build penuh ~75 detik).
- ✅ `aapt2 dump badging` terbaca: paket `id.magang.folderkantor`, versionName
  `0.1.0-poc`, minSdk 26, targetSdk 34, izin sesuai §2.
- ✅ `apksigner verify --verbose` lolos: **v2 + v3 scheme verified**, 1 signer
  (debug keystore yang dibuat skrip, `debug.keystore`).
- ✅ `aapt2 dump xmltree` pada APK: `.MainActivity` dengan `MAIN`/`LAUNCHER`
  terkonfirmasi.
- ✅ `dexdump`: `MainActivity` ada di `classes.dex` (5.755.092 byte);
  `ProfileStoreImpl` / boundary interface multi-profile ikut ter-dex.
- ✅ String host allowlist (`muse.ai`, `accounts.google.com`, dll.) ada di dex.
- ✅ `FLAG_SECURE` tidak ada di kode (hanya di komentar).
- ✅ `zipalign` (4-byte) lolos sebelum signing.
- ❌ **Launch/crash test TIDAK bisa dilakukan di sini:** tidak ada `/dev/kvm`,
  tidak ada emulator, tidak ada system image di VM ini. Mengunduh system image
  (~1 GB) + emulator dan menjalankannya tanpa KVM adalah perjuangan besar dan
  di luar batas tugas ini — sengaja tidak dilakukan.

---

## 4. Yang TIDAK BISA diverifikasi di sini (butuh uji di HP Guru)

Semua butuh Samsung A35 Guru, dengan akunnya sendiri. Saya TIDAK punya dan
TIDAK BOLEH meminta kredensial apa pun — Guru login sendiri di HP-nya.

1. **Login muse.ai + login Google di dalam WebView** — apakah halaman login
   muncul normal dan login berhasil (lihat penilaian risiko §6).
2. **Persistensi sesi setelah restart** — tutup aplikasi sepenuhnya / restart HP,
   buka lagi: apakah masih login (seharusnya ya; cookie disimpan profil).
3. **Upload file (file chooser)** — apakah pemilih file Android muncul dan file
   terkirim ke muse.ai.
4. **Download** — apakah unduhan masuk folder Downloads + notifikasi muncul.
5. **Isolasi profil** — (uji penuh di v2, saat tab ke-2 ada) login di tab Anak
   Magang tidak bocor ke tab Bang Buzz.
6. **Host CDN muse.ai** — apakah ada aset dari host di luar allowlist §2 yang
   membuat halaman rusak (lihat catatan di §2).

### Cara uji (untuk Guru)
1. Salin `app-debug.apk` ke HP (kabel/USB, atau kirim file lewat chat).
2. Di HP: izinkan "Install unknown apps" untuk aplikasi pengirim file, lalu
   ketuk APK → Install. (APK ini debug-signed — aman diinstal berdampingan;
   TIDAK menyentuh Secure Folder / ikon Buzz lama.)
3. Buka "Folder Kantor" → login muse.ai dengan akun Guru sendiri.
4. Coba: tutup aplikasi total → buka lagi (masih login?), upload file, download
   file, screenshot (harus bisa).
5. Laporkan hasilnya; bila login Google gagal, JANGAN coba-coba trik lain dulu —
   lihat §6.

---

## 5. Blocker & masalah yang ditemui (dan cara mengatasinya)

### Blocker 1 — Gradle daemon tidak bisa jalan di VM ini
Daemon Gradle start dan listen di `127.0.0.1:PORT`, tapi klien Gradle tidak
pernah bisa terhubung (sandbox memblokir TCP loopback untuk proses JVM —
pesan sandbox: *"Other TCP connections is turned off… switch other_tcp from
Deny to Ask"* di Muse settings → Permissions → Direct network protocols).
`gradle --version` jalan, `gradle wrapper`/`gradle help` (daemon) gagal.
**Perbaikan:** di pengaturan Muse, ubah `other_tcp` dari Deny ke Ask (lalu
izinkan), kemudian `./gradlew assembleDebug` seharusnya jalan dengan proyek
Gradle standar yang sudah disiapkan. (Catatan: `GRADLE_USER_HOME` di JVM ini
adalah `/root/.gradle`, bukan `/home/hatch/.gradle`.)

### Blocker 2 — Java HttpURLConnection tidak bisa menembus egress proxy
`sdkmanager` gagal total (`NoSuchElementException` di `doTunneling0` — parser
tunnel Java gagal meski proxy mengembalikan `200 Connection Established`
yang bersih; sudah dicoba dengan user/password proxy +
`-Djdk.http.auth.tunneling.disabledSchemes=`).
**Solusi:** unduh paket SDK manual dengan curl dari URL yang diparsing dari
`repository2-1.xml` (`~/workspace/android-sdk/repo2.xml`).

### Workaround yang dipakai: build MANUAL tanpa Gradle
`build-manual.sh` meniru langkah AGP dengan tool mentah: `aapt2 compile` →
`aapt2 link` → `kotlinc` → `d8` → pack `classes.dex` → `zipalign` →
`apksigner`. Proyek Gradle standar tetap disimpan untuk build normal nanti.
**Build manual ini adalah workaround, bukan cara build yang didukung.**

### Masalah lain yang diperbaiki selama build manual
1. **Dependency resolver v1** salah membaca `<dependencyManagement>` sebagai
   dependensi nyata (216 file, banyak versi ganda). Ditulis ulang (v2) dengan
   resolusi konflik gaya Gradle (versi tertinggi per modul menang) — hasil
   akhir 49 artefak, satu versi per modul.
2. **`aapt2 dump xmltree` tidak bisa membaca manifest AAR** (butuh format
   proto di dalam APK). Ternyata manifest AAR modern (AGP 8) adalah XML teks
   biasa — paket dibaca langsung dengan `grep package="..."`.
3. **Manifest aplikasi butuh atribut `package`** untuk `aapt2 link`, padahal
   proyek AGP 8 tidak memakainya (namespace ada di `build.gradle.kts`).
   Solusi: skrip menyuntikkan `package="id.magang.folderkantor"` ke SALINAN
   manifest khusus link-time; manifest sumber tetap bersih untuk Gradle.
4. **Tidak ada ikon launcher** (`@mipmap/ic_launcher` tidak ditemukan saat
   link). Dibuat ikon adaptif sederhana (folder putih di hijau gelap,
   `mipmap-anydpi-v26/ic_launcher.xml` + vektor foreground) dan PNG fallback
   96×96 (dibangkitkan dengan Python stdlib, tanpa PIL).
5. **API multi-profile yang benar** (lihat §2 baris 2): konstruktor WebView
   berprofil tidak ada di API 34; yang benar `WebViewCompat.setProfile(webView,
   nama)` setelah `ProfileStore.getInstance().getOrCreateProfile(nama)`.
   Diverifikasi dengan `javap` pada `webkit-1.12.1.aar`.
6. **d8 34.0.0 (R8 8.2.2-dev) NPE-crash** pada `appcompat 1.7.0`
   (`ActionBarDrawerToggle$1.class` — direproduksi terisolasi, hanya pada
   classes.jar appcompat). Solusi: unduh **build-tools 35.0.1** (d8/R8 8.6.x)
   via curl; d8 35.0.1 men-dex appcompat dengan bersih. `aapt2`/`zipalign`/
   `apksigner` tetap 34.0.0 (tidak bermasalah).
7. **d8 tidak menerima direktori .class** — kelas hasil kotlinc di-jar dulu
   (`app-classes.jar`) sebelum di-dex.
8. **`aapt2 dump badging | head -12` membunuh skrip** (SIGPIPE, exit 141) —
   diganti grep pada baris yang relevan saja.

---

## 6. Penilaian risiko: login Google di dalam WebView

**Risiko ini NYATA dan belum teruji — ini risiko utama PoC.**

- **Yang sudah dilakukan:** User-Agent WebView diubah dari UA WebView generik
  menjadi UA Chrome Android standar: string `"; wv"` dihapus dari UA default
  (mesin, versi, dan perangkat tetap jujur — hanya penanda "ini WebView" yang
  dilepas). `CookieManager.setAcceptThirdPartyCookies(webView, true)` diaktifkan
  (diperlukan alur sign-in Google). Host auth Google dibuka eksplisit (§2).
- **Sisa risiko:** Google dapat mendeteksi WebView dari sinyal lain (bukan
  hanya UA), dan dapat menolak login dengan `disallowed_useragent` (Error 403).
  Tidak ada cara memastikan dari VM ini.
- **Bila login Google ditolak di HP Guru:** BERHENTI dan laporkan. Jangan
  mengorbankan isolasi akun (misalnya meminjam cookie/browser luar) demi
  memaksa login — itu melanggar spek. Opsi yang tersisa saat itu: (a) login
  lewat Custom Tabs / browser sistem (kehilangan isolasi profil WebView),
  (b) terima bahwa login Google tidak didukung di kompartemen ini dan pakai
  login non-Google bila muse.ai menyediakannya, atau (c) tinjau ulang
  pendekatan. Keputusan itu milik Guru, bukan PoC ini.
- **Risiko sekunder:** bila muse.ai memakai login pihak ketiga lain selain
  Google (misalnya GitHub/Microsoft), host-nya belum ada di allowlist dan
  login akan diblokir — uji di HP akan memperlihatkannya.

---

## 7. File & struktur

```
~/workspace/folder-kantor/
├── POC-REPORT.md                 ← laporan ini
├── README.md                     ← ringkasan proyek + cara build
├── build-manual.sh               ← build manual (kotlinc+aapt2+d8+zipalign+apksigner)
├── resolve_deps.py               ← resolver dependensi Gradle-style (v2)
├── manual-deps.txt               ← 49 artefak terpilih (satu versi per modul)
├── manual-deps/                  ← artefak yang diunduh (AAR/JAR)
├── manual-build/                 ← hasil antara (aar/, classes/, dex/, app-*.apk)
├── debug.keystore                ← keystore debug (dibuat skrip; BUKAN keystore rilis)
├── settings.gradle.kts / build.gradle.kts / gradle.properties
└── app/
    ├── build.gradle.kts          ← namespace id.magang.folderkantor, SDK 34/26
    ├── build/outputs/apk/debug/app-debug.apk   ← APK (salinan hasil build)
    └── src/main/
        ├── AndroidManifest.xml
        ├── java/id/magang/folderkantor/MainActivity.kt
        └── res/ (layout, values, drawable, mipmap-*)
```

Toolchain: `~/workspace/android-sdk/` (JDK 17, cmdline-tools, Gradle 8.7,
kotlinc 2.0.20, SDK android-34, build-tools 34.0.0 + 35.0.1, truststore, env.sh).

**Yang TIDAK ada:** repo GitHub (belum dibuat — langkah 3), perubahan apa pun
di HP Guru atau setup lamanya, kredensial apa pun (tidak ada yang di-hardcode,
tidak ada yang diminta/disimpan), analitik/SDK pihak ketiga.

---

## 8. Langkah berikut (menunggu persetujuan)

1. **Guru uji APK di Samsung A35** sesuai §4 → laporkan hasil (login, persistensi
   sesi, upload, download, screenshot).
2. Bila PoC lolos → langkah 3: buat repo GitHub, lalu bangun cangkang 2 tab
   (Anak Magang + Bang Buzz, tab nama di atas, Bro tetap di aplikasi utama).
3. Bila login Google gagal → lihat §6, putuskan bersama sebelum lanjut.
4. Bila `other_tcp` diaktifkan di pengaturan Muse → build Gradle standar
   (`./gradlew assembleDebug`) bisa dipakai sebagai pengganti build manual.

---

# PoC v2 — Perbaikan crash saat dibuka (3 Desember 2026)

**Status: APK v2 JADI & TERVERIFIKASI (di mesin ini) — smoke test emulator: [lihat §9]**
**APK:** `app/build/outputs/apk/debug/app-debug.apk` (2.601.423 byte / 2,5 MB)
**SHA-256:** `f24982a4ef148e67444db87f68239a4cf0d46dfe40c467008293a72c5be05b98`
**Paket:** `id.magang.folderkantor` · versi `0.2.0-poc` (versionCode 2)
**Ruang lingkup v2:** TETAP 1 kompartemen WebView muse.ai (profil "anak-magang").
Cangkang 2 tab TIDAK dikerjakan — menunggu PoC lolos di HP. Repo GitHub BELUM dibuat.

**Kalimat mekanisme isolasi (untuk Guru/Bro):** Isolasi memakai profil bernama
AndroidX WebKit saja (ProfileStore + `WebViewCompat.setProfile`);
`setDataDirectorySuffix` tidak dipakai di mana pun.

## Gejala (QC Bro, Samsung A35)

APK terpasang normal (`id.magang.folderkantor`), tapi aplikasi CRASH SAAT
DIBUKA — Android menampilkan dialog pemulihan "aplikasi ini memiliki bug,
bersihkan simpanan". Belum sempat login apa pun. Tidak ada logcat / stack
trace yang disertakan QC.

## Dugaan Bro — HASIL PENGECEKAN: TIDAK COCOK DENGAN KODE

Bro menduga penyebabnya dua mekanisme isolasi sekaligus:
`setDataDirectorySuffix` + profil bernama ProfileStore. Pengecekan:

- `grep -rn setDataDirectorySuffix app/src/` → **0 hasil**: string itu TIDAK
  ADA di mana pun dalam source aplikasi.
- `dexdump` pada `classes.dex` v1 dan v2: SATU-SATUNYA kemunculan
  `setDataDirectorySuffix` adalah implementasi internal library
  androidx.webkit sendiri (`ProcessGlobalConfig.apply()` →
  `ApiHelperForP.setDataDirectorySuffix` → `WebView.setDataDirectorySuffix`),
  yang hanya berjalan bila aplikasi mengonfigurasi `ProcessGlobalConfig`
  dengan suffix — kode kita tidak pernah melakukannya. Tidak ada satu pun
  invoke dari kode aplikasi ke API itu.

**Kesimpulan: dugaan "dua mekanisme" gugur — kode v1 sudah memakai profil
bernama SAJA. Penyebab crash adalah hal lain (di bawah).**

## Penyebab yang ditemukan (bukti kode + dokumentasi resmi)

Tidak ada stack trace dari perangkat, jadi penyebab dipastikan dari
pembacaan kode baris per baris + dokumentasi/sumber AndroidX WebKit
(docs developer.android.com + sumber androidx-main `WebViewCompat.java`):

1. **Tersangka utama — `WebViewCompat.setProfile()` TANPA try/catch (v1).**
   Di v1, `setProfile(webView, "anak-magang")` dipanggil di luar try/catch
   (baris ~99), sementara `openProfile()` sendiri aman (catch → null →
   fallback). Dokumentasi resmi `WebViewCompat.setProfile` menyatakan ia
   melempar `IllegalStateException` bila WebView sudah dihancurkan, profil
   sebelumnya sudah diakses via `getProfile`, profil sudah pernah diset,
   `evaluateJavascript` sudah dipanggil, atau WebView sudah pernah
   bernavigasi; serta `UnsupportedOperationException` bila fitur
   MULTI_PROFILE tidak didukung WebView perangkat itu. Bila salah satu
   kondisi itu terjadi pada WebView di A35, aplikasi crash persis saat
   dibuka — cocok dengan gejala. Implementasi di `WebViewCompat.java`
   (androidx-main) mengonfirmasi: `setProfile` mendelegasikan ke
   `getProvider(webView).setProfileWithName(...)` → boundary Chromium
   `WebViewProviderBoundaryInterface.setProfile(...)`, dan pengecekan
   `isSupportedByWebView()` di dalamnya melempar bila tidak didukung.

2. **Tersangka kedua — `WebView(this)` TANPA try/catch (v1).**
   Pembuatan WebView pertama melempar bila provider WebView perangkat
   bermasalah (Chrome dimatikan / Android System WebView dimatikan /
   WebView sedang diperbarui) — skenario yang umum di perangkat Samsung,
   yang memakai Chrome sebagai provider WebView. Tanpa try/catch, ini juga
   crash persis saat dibuka.

3. **Temuan tambahan (bukan crash, tapi diperbaiki):**
   - v1 mencampur `CookieManager.getInstance()` (global) untuk
     `setAcceptThirdPartyCookies` dengan `profile.cookieManager` untuk yang
     lain. v2 memakai cookie manager PROFIL secara konsisten.
   - v1 memanggil `getOrCreateProfile()` SEBELUM WebView dibuat. Menurut
     dok. AndroidX, `ProfileStore.getInstance()`/`getOrCreateProfile`
     melempar `UnsupportedOperationException` bila MULTI_PROFILE tidak
     didukung (sudah ditangkap di v1), tapi urutan yang didokumentasikan
     adalah WebView dulu, lalu profil, lalu `setProfile` sebelum WebView
     dipakai apa pun. v2 memakai urutan itu.

## Perbaikan di v2

- **Satu mekanisme isolasi saja: profil bernama AndroidX WebKit**
  (`ProfileStore.getInstance().getOrCreateProfile("anak-magang")` +
  `WebViewCompat.setProfile(webView, "anak-magang")`). Tidak ada
  `setDataDirectorySuffix` (tetap tidak ada — seperti v1).
- **Jalur start dikeraskan** (`MainActivity.kt`, method baru `attachProfile`):
  WebView dibuat DULU di dalam try/catch; lalu seluruh setup profil
  (cek `MULTI_PROFILE` → `getOrCreateProfile` → `setProfile` → ambil
  `profile.cookieManager`) dibungkus try/catch. Kegagalan apa pun →
  fallback WebView standar + toast, aplikasi TETAP JALAN. Kegagalan profil
  tidak boleh pernah crash launch.
- **Pembuatan WebView dalam try/catch**: bila provider WebView tidak
  tersedia, tampil layar error (`activity_error.xml`) berisi pesan +
  tombol "Coba lagi" / "Tutup" — bukan crash.
- **Penangkap crash**: `UncaughtExceptionHandler` menulis jejak teknis
  (stack trace saja, bukan data pribadi) ke `folder-kantor-crash.txt` di
  external files app. Bila peluncuran sebelumnya crash, peluncuran
  berikutnya menampilkan jejak itu (teks bisa disalin/screenshot) + tombol
  "Coba lagi" — supaya laporan berikutnya membawa stack trace asli, bukan
  dugaan.
- **Lifecycle null-safe**: `webView`/`cookieManager` jadi nullable;
  `onPause`/`onResume`/`onDestroy` memakai `?.` (v1 memakai `lateinit`
  yang bisa crash bila `onCreate` gagal di tengah jalan).
- **Versi naik**: versionCode 2, versionName `0.2.0-poc` (di
  `app/build.gradle.kts` DAN `build-manual.sh`).

## Verifikasi build v2 (mesin ini)

- ✅ `bash build-manual.sh` exit 0.
- ✅ `aapt2 dump badging`: paket `id.magang.folderkantor`, versionCode **2**,
  versionName **0.2.0-poc**, minSdk 26, targetSdk 34.
- ✅ `apksigner verify --verbose`: v2 + v3 verified, 1 signer (debug keystore).
- ✅ Dex berisi method baru `attachProfile` + string `folder-kantor-crash.txt`;
  string layar error (`error_crash_title`, `error_retry`, dsb.) ada di resources.
- ✅ `setDataDirectorySuffix` di dex v2 tetap HANYA implementasi internal
  library (tidak ada invoke dari kode aplikasi) — dugaan Bro tetap gugur.
- ✅ Tidak ada kredensial di proyek (satu-satunya kemunculan kata "token"
  adalah komentar UA `"; wv"`).

## 9. Smoke test emulator (v2) — HASIL JUJUR: APK BELUM DITES JALAN

**APK v2 belum dites jalan di perangkat/emulator mana pun. Alasannya:**

- Yang disiapkan: Android Emulator 37.4.2 (zip terverifikasi sha1
  `68cef99a…`), system image `x86_64-34_r14` google_apis (1.563.721.130
  byte, sha1 `e0f6c9a0…` cocok), AVD `poc-test` (Pixel 7, API 34, RAM
  1024 MB, `swiftshader_indirect`, 2 core). Semua terverifikasi.
- Emulator MENOLAK boot. Log emulator:
  `ERROR | x86_64 emulation currently requires hardware acceleration!`
  dan `KVM requires a CPU that supports vmx or svm`.
- Penyebabnya di tingkat host: CPU VM ini (AMD EPYC 9D25) TIDAK punya
  flag `vmx`/`svm` di `/proc/cpuinfo` — virtualisasi bersarang tidak
  diekspos hypervisor, `/dev/kvm` tidak ada. KVM tidak mungkin di VM ini,
  dan emulator 37.x mewajibkan akselerasi perangkat keras untuk guest
  x86_64 (tidak ada lagi fallback `-no-accel`).
- Jalur ARM64 (image arm64-v8a di bawah TCG) dipertimbangkan dan DITOLAK:
  butuh unduhan ~1 GB lagi + boot TCG 30 menit lebih — jauh melampaui
  batas usaha 45 menit untuk emulator (sekitar 30 menit sudah habis untuk
  unduh + setup). `adb` tidak pernah melihat perangkat; siklus
  install → buka → tutup-paksa → buka lagi TIDAK PERNAH terjadi.
- **Konsekuensi:** perbaikan v2 terverifikasi secara statis saja (build,
  signing, isi dex/resources, tidak ada kredensial). Kepastian apakah
  crash v1 sudah hilang HANYA bisa dibuktikan lewat uji di HP (A35) —
  dan bila masih crash, penangkap crash di v2 akan menampilkan stack
  trace aslinya di layar diagnostik pada peluncuran berikutnya, sehingga
  laporan berikutnya membawa bukti, bukan dugaan.

## 10. Yang masih menunggu (setelah v2)

1. **Guru/Bro uji APK v2 di Samsung A35** sesuai §4 → laporkan hasil
   (buka aplikasi, login, persistensi sesi, upload, download, screenshot).
   Bila muncul layar diagnostik berisi jejak crash, screenshot/kirim
   teksnya — itu stack trace asli yang dicari.
2. Bila v2 lolos → langkah 3: buat repo GitHub, lalu bangun cangkang 2 tab.
3. Bila v2 masih crash → kirim jejak dari layar diagnostik; perbaikan
   berikutnya menargetkan baris yang tepat dari stack trace itu.

---

# PoC v3 — Build telanjang + penangkap crash di Application (3 Desember 2026)

**Status: APK v3 JADI & TERVERIFIKASI (di mesin ini) — BELUM DITES JALAN (lihat §11)**
**APK:** `app/build/outputs/apk/debug/app-debug.apk` (2.556.367 byte / 2,4 MB)
**SHA-256:** `7b9a337643e727684cd68be68a8faff3d1468c2e859bb12192c7d0f559266b59`
**Paket:** `id.magang.folderkantor` · versi `0.3.0-poc` (versionCode 3)
**Ruang lingkup v3: BUILD TELANJANG — SATU WebView polos memuat https://muse.ai.**
TANPA tab, TANPA profil bernama, TANPA setDataDirectorySuffix, TANPA allowlist
host, TANPA file chooser/download, TANPA CookieManager kustom. Isolasi profil,
upload/download, dan cangkang 2 tab BELUM ditambahkan — itu datang SETELAH
build telanjang ini terbukti bisa dibuka di HP A35. Repo GitHub BELUM dibuat.

## Jawaban jujur: apa yang berubah di v2 dibanding v1 (ditanyakan Guru/Bro)

Yang berubah di v2 HANYA pengamanan di sekitarnya (try/catch + fallback +
penangkap + layar error + null-safe). URUTAN DAN MEKANISME INTI TIDAK BERUBAH
(profil → WebView → setProfile → load). Itu sebabnya crash identik masih
mungkin: pengamanan hanya menolong bila crash-nya exception Java di titik yang
dijaga. Bila crash terjadi sebelum penjaga, di setContentView/resource hasil
build manual, atau crash native WebView, v2 crash persis seperti v1. TIDAK ADA
repo git — daftar perubahan ini hasil baca kedua versi file.

Konsekuensi yang terbukti di QC: v2 crash di A35 dengan gejala PERSIS sama
dengan v1, dan penangkap crash v2 TIDAK menghasilkan jejak yang terlihat —
artinya crash terjadi sebelum penangkap terpasang (penangkap v2 baru dipasang
di tengah `MainActivity.onCreate`, setelah `super.onCreate` + `setContentView`
berpotensi crash), atau bukan exception Java, atau build manualnya sendiri
yang rusak. v3 dibuat untuk membuktikan yang mana — bukan menebak lagi.

## Audit build manual v2 (dilakukan sebelum menulis v3 — bukti, bukan dugaan)

- ✅ **Resources UTUH di APK v2:** `layout/activity_main`, `layout/activity_error`,
  `string/app_name`, `string/error_crash_title`, `string/error_retry`,
  `style/Theme.FolderKantor` semuanya ada di `resources.arsc`; manifest
  menunjuk tema + MainActivity MAIN/LAUNCHER dengan benar.
- ✅ **Dex UTUH di APK v2:** semua kelas `id/magang/folderkantor/MainActivity*`
  ada di `classes.dex` (5.758.964 byte).
- ✅ **`setDataDirectorySuffix` di dex v2: tepat 2 kemunculan, keduanya di dalam
  kode library androidx.webkit** (`ProcessGlobalConfig`, `ApiHelperForP`) —
  tidak ada satu pun invoke dari kode aplikasi. Dugaan Bro tetap gugur,
  sekarang juga di tingkat dex.
- **Kesimpulan audit:** build manual TIDAK rusak di resources maupun dex.
  Crash v1/v2 bukan karena resource hilang atau kelas tidak masuk dex.
  Tersangka yang tersisa: (a) crash sebelum/saat `setContentView` atau
  pembuatan WebView (di luar jangkauan penangkap v2), (b) crash native di
  dalam provider WebView, (c) exception di titik yang tidak dijaga v2.
  v3 menghilangkan (a) dengan penangkap di Application + build telanjang,
  dan (b)/(c) akan terlihat jejaknya bila terjadi lagi.

## Daftar perubahan v3 (dibanding v2)

1. **Application class baru (`FolderKantorApp.kt`, terdaftar di manifest):**
   memasang `Thread.setDefaultUncaughtExceptionHandler` di
   `Application.onCreate` — titik PALING AWAL, sebelum activity apa pun.
   Handler menulis STACK TRACE LENGKAP (nama exception + baris penyebab +
   penyebab berantai) ke DUA tempat: (a) folder Download publik via MediaStore
   (`folder-kantor-crash-YYYYMMDD-HHmmss.txt`, tanpa izin tambahan di API 29+;
   bila gagal — mis. API 26-28 tanpa izin storage — ditangkap dan lanjut),
   dan (b) cadangan `folder-kantor-crash.txt` di `getExternalFilesDir`.
   Isi jejak hanya data teknis (waktu, versi aplikasi, thread, stack trace) —
   bukan data pribadi, URL, cookie, atau isi halaman. Handler tidak pernah
   crash sendiri (semua dibungkus try/catch), lalu meneruskan ke handler
   sebelumnya supaya proses tetap mati normal.
2. **MainActivity BARU yang telanjang** (`MainActivity.kt` ditulis ulang):
   SATU WebView polos memuat https://muse.ai. JavaScript + DOM storage aktif
   (kebutuhan halaman). `WebViewClient` polos tanpa override. WebView dibuat
   dalam try/catch → gagal = layar error, bukan crash. TANPA tab, profil
   bernama, `setDataDirectorySuffix`, allowlist host, file chooser/download,
   CookieManager kustom, dan TANPA perubahan User-Agent (UA default WebView).
   Penangkap crash juga dipasang di awal `onCreate` sebagai cadangan
   (idempotent — pemasangan kedua tidak menulis ganda).
3. **Layout disederhanakan** (`activity_main.xml`): hanya `FrameLayout`
   `web_container` — tanpa header TextView, tanpa dependensi string di jalur
   start. Layout error (`activity_error.xml`) dipertahankan untuk layar
   diagnostik.
4. **Manifest: hanya izin INTERNET.** `WRITE_EXTERNAL_STORAGE` (maxSdk 28)
   dihapus — v3 tidak memakai DownloadManager; penulisan MediaStore tidak
   butuh izin di API 29+ (A35 = API 34). `android:name=".FolderKantorApp"`
   terdaftar di `<application>`.
5. **Dependensi webkit DIHAPUS TOTAL:** dihapus dari `app/build.gradle.kts`,
   dari `resolve_deps.py` (DIRECT), dan dari `manual-deps.txt` — dex v3
   berisi 0 kelas `androidx/webkit` dan 0 referensi `setDataDirectorySuffix`
   (sebelumnya 131 kelas webkit + 2 referensi internal di dex v2).
6. **Versi naik:** versionCode 3, versionName `0.3.0-poc` (di
   `app/build.gradle.kts` DAN `build-manual.sh`); skrip build kini
   mengkompilasi semua `*.kt` di paket (sebelumnya hanya `MainActivity.kt`
   yang disebut eksplisit).
7. **README.md diperbarui** ke status v3 (telanjang; profil + tab + upload
   kembali setelah build ini terbukti bisa dibuka).

## Verifikasi build v3 (mesin ini)

- ✅ `bash build-manual.sh` exit 0 (kotlinc: CrashCatcher + FolderKantorApp
  + MainActivity terkompilasi; d8: `classes.dex` 5.644.688 byte).
- ✅ `aapt2 dump badging`: paket `id.magang.folderkantor`, versionCode **3**,
  versionName **0.3.0-poc**, minSdk 26, targetSdk 34, izin HANYA INTERNET.
- ✅ `aapt2 dump xmltree` manifest: `android:name=".FolderKantorApp"` pada
  `<application>`; MainActivity MAIN/LAUNCHER.
- ✅ `aapt2 dump resources`: `layout/activity_main`, `layout/activity_error`,
  semua string yang dipakai, dan `style/Theme.FolderKantor` ada; string
  v1/v2 yang dihapus (`compartment_label`, `download_started`,
  `blocked_host`, `profile_fallback`) sudah tidak ada.
- ✅ `dexdump`: `MainActivity`, `FolderKantorApp`, `CrashCatcher` (+ semua
  method-nya: install, writeToDownloads, writeBackup, buildTrace, readTrace,
  deleteTrace) ada; referensi `MediaStore`/`EXTERNAL_CONTENT_URI`/
  `RELATIVE_PATH`/`DIRECTORY_DOWNLOADS` ada di dex; kelas
  `androidx/webkit` = **0**; referensi `setDataDirectorySuffix` = **0**.
- ✅ `apksigner verify --verbose`: v2 + v3 verified, 1 signer (debug keystore).
- ✅ Tidak ada kredensial di proyek (grep password/api-key/secret/token/
  credential di source + skrip: 0 hasil).

## 11. Smoke test (v3) — HASIL JUJUR: APK BELUM DITES JALAN

**APK v3 belum dites jalan di perangkat/emulator mana pun.** Emulator SUDAH
TERBUKTI tidak bisa boot di VM ini (v2 §9: CPU tanpa `vmx`/`svm`, `/dev/kvm`
tidak ada, emulator 37.x mewajibkan akselerasi perangkat keras untuk guest
x86_64) — **tidak diulang di v3** sesuai batas tugas. `adb` tidak pernah
melihat perangkat; siklus install → buka → tutup-paksa → buka lagi TIDAK
PERNAH terjadi di mesin ini. Yang terverifikasi hanya statis (build, signing,
isi dex/resources, tidak ada kredensial, audit build manual di atas).

## 12. Cara baca jejak crash (bila v3 juga crash di HP)

1. Buka aplikasi sekali lagi setelah crash: bila penangkap sempat menulis
   jejak, layar diagnostik menampilkan teks lengkapnya (nama exception +
   baris penyebab) — **screenshot atau salin teks itu** dan kirim ke Anak
   Magang. Tombol "Coba lagi" membuka WebView seperti biasa.
2. Bila layar diagnostik TIDAK muncul (crash terjadi bahkan sebelum
   Application sempat menulis, atau crash native di luar JVM): buka aplikasi
   **File / Files → Download** di HP — cari file
   `folder-kantor-crash-YYYYMMDD-HHmmss.txt` dan kirim file itu.
3. Bila TIDAK ADA file di Download DAN tidak ada layar diagnostik: itu
   sendiri adalah bukti — crash terjadi di luar jangkauan handler Java
   (kemungkinan crash native di provider WebView / proses dibunuh sistem)
   — laporkan fakta itu apa adanya, jangan ditebak.
4. Bila v3 BISA DIBUKA (muse.ai tampil): uji login, tutup-buka aplikasi
   (sesi), screenshot — lalu laporkan; barulah isolasi profil + upload/
   download + tab ditambahkan satu per satu di build berikutnya.

## 13. Di mana v3 berhenti (pernyataan eksplisit)

**v3 berhenti di build telanjang + penangkap crash; isolasi profil dan
upload/download BELUM ditambahkan.** Tidak ada tab, tidak ada profil bernama,
tidak ada allowlist, tidak ada file chooser/download. Langkah berikut HANYA
setelah build telanjang ini terbukti bisa dibuka di A35 (dengan atau tanpa
jejak crash sebagai bukti).

## 14. Catatan rekonsiliasi build final (14:47 WIB — sesudah §11 ditulis)

APK di atas di-build ulang 14:47 WIB dari source yang sudah direkonsiliasi
(setelah build 14:46 yang mendasari angka awal di §11): satu penangkap crash
saja (`CrashCatcher`, dipasang di `FolderKantorApp.onCreate` + cadangan di
awal `MainActivity.onCreate`), dan `MainActivity` membaca jejak crash via
`CrashCatcher.readTrace()` — bukan dari `filesDir` terpisah. Perubahan
rekonsiliasi ini hanya merapikan jalur baca/tulis jejak; tidak ada fitur
baru. SHA-256 final `7b9a3376…66b59`, `classes.dex` 5.644.688 byte, ukuran
APK tetap 2.556.367 byte. Semua verifikasi §11 diulang pada APK final ini
(badging, xmltree manifest, resources, dexdump, apksigner v2+v3) — hasilnya
sama, kecuali angka SHA/dex di atas.

Tiga hal yang perlu diketahui Bro sebelum uji (jujur, bukan penghalang):

1. **Tema yang ter-link masih `Theme.FolderKantor` (AppCompat)**, bukan
   `Theme.FolderKantor.Bare` (sudah tersedia di resources). Ini BUKAN
   penyebab crash: delegate AppCompat hanya berjalan bila activity
   extends `AppCompatActivity`; `MainActivity` v3 extends
   `android.app.Activity` (terbukti di dex: superclass
   `Landroid/app/Activity;`). Bila mau 100% bersih, ganti tema di manifest
   ke `.Bare` di build berikut. Komentar di `MainActivity.kt` yang menyebut
   "tema platform" belum diperbarui — koreksinya adalah catatan ini.
2. **`activity_main.xml` sudah telanjang tapi saat ini tidak dipakai:**
   `MainActivity` v3 membuat WebView di kode (`setContentView` langsung),
   bukan inflate layout. Layout disimpan untuk langkah berikut.
3. **Bila layar diagnostik muncul di buka PERTAMA v3, screenshot dulu
   sebelum tap apa pun** — itu mungkin jejak crash v2 yang selama ini
   tidak terlihat (v2 menulis ke file cadangan yang sama
   `getExternalFilesDir/folder-kantor-crash.txt`, tapi crash-nya terjadi
   sebelum `MainActivity` v2 sempat menampilkan layar itu). Lalu tap
   "Coba lagi" untuk masuk ke WebView.

---

# PoC v4 — Containment: muse.ai lolos ke Chrome (bug #3, 3 Desember 2026)

## Kabar baik dulu: v3 crash HILANG di A35

Biseksi berhasil — penyebab crash memang mesin isolasi yang dicabut di
v3. v3 (0.3.0-poc, SHA `7b9a3376…66b59`) dibuka di HP Guru tanpa dialog
pemulihan. Putaran buta sudah berakhir; mulai v4 kita menambah fitur
satu per satu, dan tiap penambahan diuji di HP sebelum lanjut.

## Bug #3 — gejala (terkonfirmasi Guru)

Aplikasi MELEMPAR muse.ai ke Chrome, bukan memuatnya di WebView
internal. Yang terbuka adalah sesi lama Guru di Chrome (11 tab);
aplikasi sendiri kosong. Tambahan bukti dari Guru: TIDAK ADA tab/UI
aplikasi yang tampil sama sekali — lompatan ke Chrome terjadi LANGSUNG
saat aplikasi dibuka, pada muatan pertama.

## Diagnosis — baris penyebabnya

`MainActivity.kt` v3 (baris `wv.loadUrl(HOME_URL)`): WebView polos
dibuat, JS + DOM storage aktif, `setContentView(wv)`, lalu `loadUrl`
— **tanpa pernah memasang WebViewClient sama sekali**.

Perilaku Android yang terdokumentasi: tanpa WebViewClient, navigasi
SETELAH muatan awal (klik tautan, `window.location` JS, routing
client-side SPA) diserahkan ke browser sistem. muse.ai adalah SPA —
saat boot ia langsung navigasi client-side (cek auth → rute login/chat)
— dan navigasi itulah yang lolos ke Chrome, membuka sesi lama Guru,
sementara WebView aplikasi tinggal kosong. Persis bukti Guru: lompatan
terjadi LANGSUNG saat dibuka, pada muatan pertama, tanpa UI aplikasi
tampil.

Bukan `Intent.ACTION_VIEW` / Custom Tab: grep kode v3 tidak punya
keduanya (satu-satunya `startActivity` adalah retry internal
MainActivity → MainActivity). Ini KELALAIAN SATU BARIS (WebViewClient
tidak dipasang), bukan intent keluar. Perbaikan yang diminta Bro tepat
sasaran.

## Daftar perubahan v4 (dibanding v3) — SATU FITUR SAJA: containment

1. **WebViewClient dipasang SEBELUM `loadUrl`** (`MainActivity.kt`
   baris 111, `loadUrl` baris 178): kelas dalam `ContainmentClient`
   dengan KEDUA overload `shouldOverrideUrlLoading` (overload
   `WebResourceRequest` untuk API 24+ dan overload `String` lama).
   Keduanya mengembalikan **FALSE untuk http/https** — biarkan WebView
   memuat sendiri. Seluruh rantai redirect login/auth ikut di dalam
   WebView. Skema non-http/https DITELAN diam-diam (return true) —
   TIDAK PERNAH dilempar ke browser sistem / aplikasi lain.
2. **Celah jendela baru ditutup** (bagian dari containment, bukan fitur
   baru): `WebChromeClient.onCreateWindow` menangani `target=_blank` /
   `window.open`. WebView sementara dibuat hanya untuk meneruskan URL
   jendela baru ke WebView utama (`webView?.loadUrl(url)`), tidak pernah
   ditampilkan, dan dihancurkan setelah 5 detik via
   `Handler(Looper.getMainLooper())`. Tanpa ini, satu tautan `_blank`
   bisa lolos ke Chrome. `WebSettings.setSupportMultipleWindows(true)` +
   `javaScriptCanOpenWindowsAutomatically(true)` dipasang supaya
   `onCreateWindow` dipanggil (tanpa ini `window.open` diabaikan begitu
   saja — tautan `_blank` jadi mati, bukan diteruskan).
3. **TIDAK ADA `Intent.ACTION_VIEW` / Custom Tab di mana pun** — grep
   source v4: hanya 2 kemunculan, keduanya di KOMENTAR yang menjelaskan
   diagnosis (bukan kode).
4. **Kabel v3 yang sudah terbukti DIPERTAHANKAN tanpa sentuhan:**
   `FolderKantorApp` → `CrashCatcher` (penangkap di
   `Application.onCreate`, jejak ke Download + layar error),
   `MainActivity` tetap `android.app.Activity` polos, pembuatan WebView
   tetap dalam try/catch, izin tetap INTERNET saja.
5. **YANG SENGAJA BELUM ADA di v4:** isolasi profil bernama (v5),
   upload/download (v6), tab/cangkang 2 tab. Satu fitur per build.

## Verifikasi build v4 (mesin ini)

- `bash build-manual.sh` exit 0 (kotlinc: `MainActivity`,
  `MainActivity$ContainmentClient`, `MainActivity$onCreate$2$onCreateWindow$1`,
  `FolderKantorApp`, `CrashCatcher`; d8: `classes.dex` 5.648.592 byte).
- APK: `app/build/outputs/apk/debug/app-debug.apk`, 2.556.367 byte,
  SHA-256 `d46d5902907ddd1253f8dff3627c035f8df6062e6323c555188a0d7c3d7182fe`.
- `aapt2 dump badging`: paket `id.magang.folderkantor`, versionCode **4**,
  versionName **0.4.0-poc**, minSdk 26, targetSdk 34, izin HANYA INTERNET.
- `apksigner verify`: v2 scheme true, v3 scheme true, 1 signer.
- `dexdump`: `shouldOverrideUrlLoading` 8 kemunculan (2 overload ×
  `ContainmentClient` + 2 × client jendela sementara + referensi);
  kelas `ContainmentClient` dan `onCreateWindow` ada; `androidx/webkit` = **0**.
- Urutan kode terverifikasi: `wv.webViewClient = ContainmentClient()`
  (baris 111) dan `wv.webChromeClient` (baris 112) SEBELUM
  `wv.loadUrl(HOME_URL)` (baris 178).
- Grep source: `ProfileStore` / `setProfile` / `setDataDirectorySuffix` /
  `DownloadListener` / file chooser = **0** (v4 tidak membawa
  isolasi/upload). Kredensial di proyek = **0**.

## 15. Tes penerimaan — HASIL JUJUR: STATIS LOLOS, LIVE MENUNGGU A35

Tes penerimaan yang diminta Bro (buka aplikasi → muse.ai tampil DI
DALAM aplikasi dengan tab bar terlihat → tap tautan/login → tetap di
dalam aplikasi, jumlah tab Chrome TIDAK bertambah) **TIDAK BISA
dijalankan di mesin ini**: emulator SUDAH TERBUKTI tidak bisa boot di
VM ini (tanpa KVM/akselerasi perangkat keras), tidak ada perangkat adb,
dan muse.ai tidak bisa dijangkau dari VM (proxy 403). **JANGAN
dianggap tes live lolos** — yang lolos adalah verifikasi STATIS di
atas (client terpasang sebelum loadUrl, kedua overload mengembalikan
false untuk http/https, tidak ada jalur keluar ke Chrome di kode).

Tes live menjadi langkah uji A35 (lihat `v4-bug3-package.txt`):
instal menimpa v3 → buka → muse.ai harus tampil DI DALAM aplikasi →
login / tap tautan → tetap di dalam, tab Chrome Guru TIDAK bertambah
(tetap 11). Bila masih lolos ke Chrome, kirim: tab Chrome bertambah
berapa + tautan apa yang ditekan — itu bukti jalur mana yang masih
bocor.

## 16. Di mana v4 berhenti (pernyataan eksplisit)

**v4 berhenti di containment (WebViewClient + penanganan jendela baru);
isolasi profil dan upload/download BELUM ditambahkan.** Urutan Bro:
v4 containment → v5 isolasi SATU mekanisme (profil bernama AndroidX,
dipasang sebelum load, TANPA setDataDirectorySuffix) → v6 handler
upload. v5 baru dibangun setelah Guru menyatakan v4 lolos di A35.

## 17. v5 — TAB + ISOLASI (0.5.0-poc, versionCode 5)

**Kabar v4: LOLOS di A35** (3 Des 2026, via Guru/Bro) — crash tidak ada,
containment beres (muse.ai tinggal di dalam aplikasi, tidak bocor ke
Chrome). TAPI: tidak ada tab sama sekali — aplikasi tampil satu WebView
full-screen. v5 menambahkan tab bar + isolasi profil (satu paket,
sepasang, sesuai brief v5).

**CATATAN JUJUR TENTANG BISEKSI v3 — JANGAN DIKLAIM LAIN:** v3
menghilangkan crash dengan mencabut BEBERAPA hal sekaligus — mekanisme
profil + AppCompatActivity + inflate layout XML. Jadi biseksi v3
sebenarnya TERCAMPUR: belum terbukti profilnya yang bersalah. v5 ini
justru eksperimen terkontrolnya: v5 menambahkan KEMBALI hanya profilnya
saja (tetap Activity polos + WebView dibuat di kode, tanpa inflate
layout di jalur utama). Bila v5 bisa dibuka dengan kedua profil, profil
terbukti tidak bersalah; bila v5 crash saat dibuka, penangkap crash
(masih terpasang di Application.onCreate) akan menangkap buktinya.

**Perubahan v5 (dibanding v4):**
1. **Tab bar SELALU terlihat di atas** — dua tab bernama persis "Anak
   Magang" dan "Bang Buzz". Dibangun SECARA PROGRAMATIK di kode
   (LinearLayout vertikal: bar tab 56dp di atas + FrameLayout container
   di bawah, weight 1) — tanpa inflate layout XML di jalur utama. Tab
   aktif tebal + latar teal (#00695C), yang lain abu-abu. Tap tab =
   pindah WebView.
2. **Kedua WebView tetap hidup di memori** — ditambahkan ke container
   SEKALI di awal; pindah tab HANYA toggle visibility (VISIBLE/GONE),
   tanpa remove/add, tanpa recreate, tanpa reload. Posisi chat bertahan
   saat pindah tab.
3. **Isolasi per tab, profil bernama AndroidX WebKit 1.12.1** — satu
   profil per tab ("anak-magang", "bang-buzz"). Urutan per tab (dok.
   AndroidX, sama seperti v2 yang benar): WebView dulu (try/catch) ->
   cek MULTI_PROFILE -> getOrCreateProfile(nama) ->
   WebViewCompat.setProfile(wv, nama) -> cookieManager DARI PROFIL itu
   -> addView -> configure -> loadUrl. Profil dipasang SEBELUM pemuatan
   pertama, tanpa kecuali. **TANPA setDataDirectorySuffix di mana pun
   di kode aplikasi** (mesin yang membunuh v1/v2).
4. **CookieManager KONSISTEN dari profil masing-masing** — TIDAK PERNAH
   CookieManager.getInstance() global (cacat v1). Setiap tab memakai
   profile.cookieManager-nya sendiri (setAcceptCookie +
   setAcceptThirdPartyCookies).
5. **Gagal pasang profil ≠ crash dan ≠ fallback diam-diam:** tab itu
   menampilkan layar error programatik di slotnya ("Isolasi gagal —
   tab tidak dibuka") + tombol "Coba lagi" (setupTab ulang untuk tab
   itu saja); tab satunya tetap jalan normal. Fallback ke WebView
   standar DILARANG — itu akan mencampur cookie antar tab.
6. **Containment v4 DIPERTAHANKAN di kedua tab:** masing-masing WebView
   dipasang ContainmentClient (shouldOverrideUrlLoading false untuk
   http/https, kedua overload) + WebChromeClient.onCreateWindow
   (jendela baru diteruskan ke WebView TAB-NYA SENDIRI). Tidak ada
   Intent.ACTION_VIEW / Custom Tab di mana pun.
7. **Kabel v3/v4 DIPERTAHANKAN:** FolderKantorApp -> CrashCatcher
   (penangkap di Application.onCreate, jejak ke Download + layar
   error), pembuatan WebView dalam try/catch, izin INTERNET saja, tanpa
   FLAG_SECURE, tanpa clear-data di mana pun (sesi login persisten).
8. **Tombol kembali:** mundur di riwayat WebView tab AKTIF bila bisa,
   kalau tidak = tutup aplikasi. (Override onBackPressed langsung —
   Activity polos minSdk 26 bukan LifecycleOwner, dan
   getOnBackPressedDispatcher baru ada di API 33.)
9. **YANG SENGAJA BELUM ADA di v5:** upload/download file (v6). Tanpa
   ubah User-Agent. Tanpa hack login Google bila ditolak
   (disallowed_useragent) — risiko yang sudah dicatat di spesifikasi
   awal; laporkan saja bila terjadi.
10. Dependensi webkit 1.12.1 kembali (build.gradle.kts +
    resolve_deps.py + manual-deps.txt; AAR sudah ada di manual-deps/
    sejak v2, dependensi transitifnya sudah lengkap di closure).

## 18. Verifikasi build v5 (mesin ini)

- `bash build-manual.sh` exit 0 (kotlinc: MainActivity,
  MainActivity$ContainmentClient, MainActivity$tabChromeClient$1,
  FolderKantorApp, CrashCatcher; d8: `classes.dex` 5.762.340 byte).
  Hanya 2 warning deprecation (onBackPressed + overload String
  shouldOverrideUrlLoading) — tidak berbahaya, build tetap sukses.
- APK: `app/build/outputs/apk/debug/app-debug.apk`, 2.601.423 byte,
  SHA-256 `3d6111eca8ce6574cc8d4ba792111afc4064310e16a13980bda93613ca6579b9`
  (salinan manual-build/ identik).
- `aapt2 dump badging`: paket `id.magang.folderkantor`, versionCode **5**,
  versionName **0.5.0-poc**, minSdk 26, targetSdk 34, izin HANYA INTERNET.
- `apksigner verify`: v2 scheme true, v3 scheme true, 1 signer.
- `dexdump`: `ContainmentClient` 19, `ProfileStore` 77, `setProfile` 8,
  `getOrCreateProfile` 7, `onCreateWindow` 33, `shouldOverrideUrlLoading`
  12, `CrashCatcher` 70, `FolderKantorApp` 8; superclass MainActivity =
  `android.app.Activity`; `androidx/webkit` ADA (3.708 — memang
  diharapkan di v5, webkit kembali untuk profil).
- **`setDataDirectorySuffix` di dex — PENJELASAN JUJUR:** hitungan mentah
  6, BUKAN 0 — keenamnya ada di dalam kode library androidx.webkit
  sendiri (`ProcessGlobalConfig` dan `ApiHelperForP`), yaitu definisi
  method + invoke internal library ke `android.webkit.WebView`.
  **0 (nol) pemanggilan dari kode aplikasi** — tidak satu pun invoke
  berasal dari `id/magang/folderkantor`. Library membawa nama method itu
  karena `setDataDirectorySuffix` adalah API publik library webkit;
  kode aplikasi tidak pernah memanggil `ProcessGlobalConfig` /
  `ApiHelperForP` / `setDataDirectorySuffix`. Ini sama seperti v2 (dulu
  2 referensi internal library) — hanya jumlahnya bertambah karena dex
  webkit kini ikut penuh. Grep source: `setDataDirectorySuffix` = 0 di
  kode (1 kemunculan di KDoc sebagai larangan), `ACTION_VIEW` /
  `CustomTab` = 0 di kode, `CookieManager.getInstance` = 0 di kode
  (1 kemunculan di KDoc sebagai larangan).
- Urutan kode terverifikasi: `setupTab` membuat WebView -> attachProfile
  (MULTI_PROFILE -> getOrCreateProfile -> setProfile -> cookieManager
  profil) -> addView -> configure -> loadUrl; `webViewClient` +
  `webChromeClient` dipasang SEBELUM loadUrl di tiap tab.
- Tidak ada kredensial di proyek.

## 19. Tes penerimaan v5 — HASIL JUJUR: STATIS LOLOS, LIVE MENUNGGU A35

Tes penerimaan yang diminta (tab bar dua nama terlihat jelas di atas;
tab 1 login akun Anak Magang, tab 2 login akun Bang Buzz, keduanya
aktif bersamaan tanpa saling menendang keluar; tutup paksa -> buka lagi
-> keduanya masih login; pindah-pindah tab -> tidak ada reload) **TIDAK
BISA dijalankan di mesin ini**: emulator SUDAH TERBUKTI tidak bisa boot
di VM ini (tanpa KVM/akselerasi perangkat keras), tidak ada perangkat
adb, dan muse.ai tidak bisa dijangkau dari VM (proxy 403). **JANGAN
dianggap tes live lolos** — yang lolos adalah verifikasi STATIS di atas
(dua profil dipasang sebelum load, CookieManager per profil, pindah tab
hanya toggle visibility, containment di kedua tab, gagal profil =
layar error bukan fallback).

Tes live menjadi langkah uji A35 (lihat `v5-package.txt`): instal
menimpa v4 -> tab bar dua nama terlihat -> login tab 1 (Anak Magang)
-> pindah tab 2, login (Bang Buzz) -> keduanya aktif bersamaan ->
tutup paksa -> buka lagi -> keduanya masih login -> pindah-pindah tab
(tidak ada reload). Bila v5 crash saat dibuka, penangkap crash akan
menulis jejak ke folder Download + layar error — kirim jejak itu; itu
bukti yang dicari eksperimen ini.

## 20. Di mana v5 berhenti (pernyataan eksplisit)

**v5 berhenti di tab bar + isolasi profil; upload/download file BELUM
ditambahkan (itu v6, setelah Guru menyatakan v5 lolos).** Urutan Bro:
v4 containment -> v5 tab + isolasi -> v6 handler upload. Repo GitHub
tetap ditahan sampai ada build yang lolos penuh.

## 21. v5.1 PATCH SESI — login hilang saat aplikasi ditutup (bug dari HP Guru, 3 Des 2026 15:55 WIB)

v5 LOLOS di A35: tab bar + isolasi profil + login bersamaan jalan
(Guru sudah ngobrol dari tab Anak Magang di dalam aplikasi). TAPI:
kalau aplikasi ditutup, harus login lagi — melanggar spesifikasi
("tetap login setelah aplikasi ditutup paksa"). v5 belum lulus penuh
sampai ini beres.

### Diagnosis — flush cookie yang hilang sejak v3

- v1/v2 PUNYA cookie flush on pause / page-finish. Penulisan ulang
  telanjang v3 MENGHAPUS seluruh kode CookieManager — dan v4/v5 tidak
  pernah mengembalikannya. v5 hanya memakai profile.cookieManager
  untuk setAcceptThirdPartyCookies, TANPA flush di mana pun.
- Akibatnya cookie sesi hanya hidup di memori WebView. Saat proses
  aplikasi mati (tutup aplikasi / tutup paksa), cookie yang belum
  tertulis ke disk hilang — buka lagi = halaman login. Ini konsisten
  dengan gejala Guru.
- Perilaku Android yang terdokumentasi: CookieManager.flush()
  menulis semua cookie ke penyimpanan persisten. Tanpa flush, tidak
  ada jaminan cookie selamat dari kematian proses.
- Catatan: bila sesi muse.ai ternyata disimpan di localStorage /
  IndexedDB bukan cookie, flush tidak menolong. Pengaturan
  persistensi sudah diverifikasi (lihat §22): domStorageEnabled =
  true di kedua WebView, setDatabaseEnabled tidak pernah dimatikan
  (default true), dan TIDAK ADA pemanggilan clear-data di mana pun.

## 22. Daftar perubahan v5.1 (dibanding v5) — PATCH KECIL, TANPA FITUR BARU

1. CookieManager tiap profil DISIMPAN per tab
   (`tabCookieManagers[2]`, diisi di setupTab setelah attachProfile
   berhasil, dibersihkan saat tab di-setup ulang) — bukan lagi
   variabel lokal setupTab.
2. Flush di DUA titik (keduanya):
   (a) `onPause()` activity — `flushCookies()` mem-flush
   CookieManager DARI PROFIL kedua tab ("anak-magang" dan
   "bang-buzz"). Menutup celah tutup normal / swipe dari recents,
   yang memanggil onPause.
   (b) `onPageFinished()` tiap tab (ContainmentClient kini menerima
   CookieManager profil tabnya sebagai parameter konstruktor) —
   flush CookieManager profil tab itu setelah halaman selesai
   dimuat. Menutup celah tutup-paksa dari Settings, yang TIDAK
   memanggil onPause. Login baru selesai = cookie baru langsung
   dipersist, tidak menunggu aplikasi ditutup.
3. Flush SELALU dari profile.cookieManager — JANGAN PERNAH
   CookieManager.getInstance() global (cacat v1). Tiap flush dalam
   try/catch sendiri: satu profil yang gagal tidak menghalangi
   profil lainnya, dan flush tidak pernah crash aplikasi.
4. Verifikasi persistensi: domStorageEnabled = true di WebView utama
   (setupTab) dan di WebView jendela sementara (tabChromeClient);
   setDatabaseEnabled tidak pernah dipanggil di mana pun (default
   true — IndexedDB/localStorage bisa persist); TIDAK ADA
   pemanggilan clear-data: clearCache / clearFormData /
   removeAllCookies / removeSessionCookies / deleteDatabase /
   clearHistory = 0 di kode (hanya 2 baris KDoc yang menyebutnya
   sebagai larangan).
5. DIPERTAHANKAN tanpa sentuhan: tab bar + isolasi profil +
   containment v4 (kedua tab) + penangkap crash (FolderKantorApp ->
   CrashCatcher) + Activity polos + izin INTERNET saja + urutan
   setupTab (profil sebelum load). TIDAK ditambah: upload/download
   (itu v6). TIDAK diubah: User-Agent.
6. Versi: versionCode 6, versionName `0.5.1-poc`
   (app/build.gradle.kts + build-manual.sh).

## 23. Verifikasi statis v5.1 — semua lolos

- Build: `bash build-manual.sh` exit 0 (3 Des 2026 15:58 WIB).
  classes.dex 5.762.940 byte.
- APK: `app/build/outputs/apk/debug/app-debug.apk` — 2.601.423 byte,
  SHA-256 `92662b14c5444731b7e22d480cc3fda42af3db965a2c53603fb975e852476fd6`
  (kedua salinan — manual-build + app/build/outputs — identik).
- Badging: paket `id.magang.folderkantor`, versionCode 6, versionName
  `0.5.1-poc`, minSdk 26, targetSdk 34, izin HANYA INTERNET.
- apksigner verify: v2+v3 lolos, 1 signer.
- Dexdump: invoke `CookieManager;.flush` = 2 (satu di
  `onPageFinished`, satu di loop `flushCookies()`); kelas
  `MainActivity`, `ContainmentClient`, `CrashCatcher`,
  `FolderKantorApp` ada; `androidx/webkit` ADA (diharapkan — profil).
- `setDataDirectorySuffix` di dex: hitungan mentah 6, BUKAN 0 —
  keenamnya dilacak ke dalam kode library androidx.webkit sendiri
  (`ProcessGlobalConfig` 3x, `ApiHelperForP` 3x: definisi method +
  invoke internal library). 0 (nol) pemanggilan dari kode aplikasi
  (`id/magang/folderkantor`). Grep source: 0 di kode (1 kemunculan
  di KDoc sebagai larangan). Sama seperti v5.
- Grep source: `CookieManager.getInstance` = 0 di kode (1 kemunculan
  di KDoc sebagai larangan); clear-data = 0 di kode.
- Urutan kode terverifikasi (baca MainActivity.kt utuh setelah edit):
  setupTab menyimpan `tabCookieManagers[index]` setelah attachProfile
  berhasil; `ContainmentClient(cookieManager)` dipasang sebelum
  loadUrl; `flushCookies()` dipanggil di `onPause()`.
- Tidak ada kredensial di proyek.

## 24. Tes penerimaan v5.1 — HASIL JUJUR: STATIS LOLOS, LIVE MENUNGGU A35

Tes penerimaan yang diminta (login kedua tab -> tutup aplikasi
(swipe dari recents) -> buka lagi -> keduanya masih login; lalu
ulangi dengan tutup paksa dari Settings -> buka lagi -> keduanya
masih login) **TIDAK BISA dijalankan di mesin ini**: emulator SUDAH
TERBUKTI tidak bisa boot di VM ini (tanpa KVM/akselerasi perangkat
keras), tidak ada perangkat adb, dan muse.ai tidak bisa dijangkau
dari VM (proxy 403). **JANGAN dianggap tes live lolos** — yang lolos
adalah verifikasi STATIS di atas (flush terpasang di kedua titik,
CookieManager dari profil, tidak ada clear-data, persistensi
penyimpanan terverifikasi).

Tes live menjadi langkah uji A35 (lihat `v5-1-package.txt`): login
kedua tab -> tutup aplikasi (swipe dari recents) -> buka lagi ->
keduanya masih login -> tutup paksa dari Settings -> buka lagi ->
keduanya masih login. Bila setelah v5.1 sesi MASIH hilang, itu bukti
sesi muse.ai tidak disimpan di cookie (melainkan localStorage /
IndexedDB) — laporkan fakta itu apa adanya; langkah berikut adalah
menyelidiki jalur penyimpanan sesi, bukan menebak.

## 25. Di mana v5.1 berhenti (pernyataan eksplisit)

**v5.1 berhenti di patch flush cookie; upload/download file BELUM
ditambahkan (itu v6, setelah Guru menyatakan v5 lolos penuh).**
Urutan Bro: v4 containment -> v5 tab + isolasi -> v5.1 patch sesi
-> v6 handler upload. Repo GitHub tetap ditahan sampai ada build
yang lolos penuh.

## 26. v6 — Handler upload + download file (0.6.0-poc, versionCode 7)

Laporan dari HP Guru (3 Des 2026 16:01 WIB, dari dalam aplikasi):
"Tidak bisa mengunduh dan tidak bisa tap kirim gambar." Ini BUKAN
bug di v5.1 — handler upload/download memang SENGAJA ditahan untuk
v6. Use case awal proyek ini: "cari solusi, screenshot, antar file
antar kompartemen" — v6 adalah fitur itu. Tes sesi v5.1 (tutup ->
buka lagi -> masih login) BELUM dilaporkan Guru saat v6 dibangun —
v6 dibangun DI ATAS v5.1, jadi tes sesi itu ikut dites pada build v6
(satu build, dua tes).

### Perubahan v6 (satu fitur besar, sepasang — pola v1, disesuaikan v5)
1. FILE CHOOSER (upload / kirim gambar): `WebChromeClient
   .onShowFileChooser` di KEDUA tab. Saat halaman meminta file (tap +
   / kirim gambar di chat): buka pemilih file sistem ->
   `ACTION_GET_CONTENT` + `EXTRA_ALLOW_MULTIPLE` (multi-file seperti
   v1) -> URI terpilih dikembalikan ke `ValueCallback` TAB PEMINTA.
   BATAL = array kosong (BUKAN null) supaya halaman tidak menggantung
   (pelajaran v1). Callback wajib dijawab tepat sekali: permintaan
   baru membatalkan permintaan lama yang belum terjawab (jawab kosong).
2. DOWNLOAD HANDLER: `WebView.setDownloadListener` di KEDUA tab ->
   `DownloadManager.Request` ke URL itu, teruskan cookie DARI PROFIL
   TAB ITU (`profile.cookieManager.getCookie(url)`) + User-Agent
   WebView (diteruskan apa adanya — TIDAK diubah), simpan ke folder
   Download publik, notifikasi selesai standar DownloadManager + toast
   "Download dimulai". Cookie tidak pernah dicampur antar profil.
   Tanpa izin baru: DownloadManager menulis ke Download publik tanpa
   `WRITE_EXTERNAL_STORAGE` di API 29+.
3. CATATAN ARSITEKTUR (keputusan yang dicatat, bukan kelalaian):
   MainActivity adalah `android.app.Activity` POLOS (disiplin v3 —
   tanpa AppCompat/ComponentActivity), jadi `registerForActivityResult`
   TIDAK TERSEDIA. Pemilih file memakai API klasik
   `startActivityForResult` + `onActivityResult` (deprecated tapi tetap
   berfungsi di semua API, termasuk 34). Mengganti base activity hanya
   demi launcher modern akan memasukkan variabel baru ke eksperimen
   crash — ditolak. Dua kesalahan kompilasi saat build pertama v6
   membuktikan keputusan ini penting: (a) `registerForActivityResult`
   unresolved di Activity polos; (b) `DownloadManager.Request` TIDAK
   punya method `addHeader` — nama benarnya `addRequestHeader`
   (dua titik diperbaiki).
4. DIPERTAHANKAN tanpa sentuhan: tab bar + isolasi profil (profil
   sebelum load) + containment v4 (kedua tab) + penangkap crash
   (FolderKantorApp -> CrashCatcher) + flush cookie v5.1 (onPause +
   onPageFinished per profil) + Activity polos + izin INTERNET saja
   (TIDAK ADA izin baru) + tanpa FLAG_SECURE + tanpa clear-data +
   tanpa setDataDirectorySuffix + tanpa CookieManager.getInstance()
   global.

### Verifikasi statis v6 — semua lolos
- `build-manual.sh` exit 0; APK 2.605.519 byte, SHA-256
  `e357865bb68fc05ee8bfece558e9d068a4fd759be827d01b0abd379b16d89573`
  (kedua salinan — manual-build + app/build/outputs — identik).
- aapt2 badging: paket `id.magang.folderkantor`, versionCode 7,
  versionName `0.6.0-poc`, minSdk 26, targetSdk 34, izin HANYA
  INTERNET.
- apksigner verify: v2+v3 lolos, 1 signer.
- dexdump: `onShowFileChooser` 2, `setDownloadListener` 1,
  `DownloadManager` 11, `addRequestHeader` 2, `flush` 42,
  `CookieManager` 77; `setDataDirectorySuffix` hitungan mentah 6 —
  keenamnya dilacak ke dalam kode library `androidx.webkit` sendiri
  (`ProcessGlobalConfig` 3x, `ApiHelperForP` 3x). 0 (nol) pemanggilan
  dari kode aplikasi (`id/magang/folderkantor`). Sama seperti v5.
- Grep source: `ACTION_VIEW` / `CustomTab` = 0 di kode (1 kemunculan
  di KDoc); `CookieManager.getInstance` = 0 di kode (3 kemunculan di
  KDoc sebagai larangan); clear-data = 0 di kode; `setDataDirectory-
  Suffix` = 0 di kode (1 kemunculan di KDoc sebagai larangan);
  `registerForActivityResult` / `GetMultipleContents` / `filePicker`
  = 0 di kode (hanya 2 baris komentar yang menjelaskan kenapa API
  klasik dipakai). Manifest: INTERNET saja, tanpa izin baru.
- Urutan kode terverifikasi (baca MainActivity.kt utuh setelah edit):
  `onShowFileChooser` di `tabChromeClient(wv, index)`; `setDownload-
  Listener` di `setupTab` (sebelum loadUrl); `startDownload(index, …)`
  mengambil cookie dari `tabCookieManagers[index]`; `onActivityResult`
  menjawab `pendingFileCallback` (callback tab peminta) — batal =
  array kosong; `FILE_PICKER_REQUEST = 1001`.
- Tidak ada kredensial di proyek.

## 27. Tes penerimaan v6 — HASIL JUJUR: STATIS LOLOS, LIVE MENUNGGU A35

Tes penerimaan yang diminta (di tab Anak Magang: tap + / kirim
gambar -> pemilih file terbuka -> pilih gambar -> gambar terkirim;
tap tautan unduhan -> file ada di Download; ulangi di tab Bang Buzz;
tes sesi v5.1: login kedua tab -> tutup aplikasi -> buka lagi ->
keduanya masih login; pindah tab -> tidak reload) **TIDAK BISA
dijalankan di mesin ini**: emulator SUDAH TERBUKTI tidak bisa boot
di VM ini (tanpa KVM/akselerasi perangkat keras), tidak ada perangkat
adb, dan muse.ai tidak bisa dijangkau dari VM (proxy 403). **JANGAN
dianggap tes live lolos** — yang lolos adalah verifikasi STATIS di
atas (chooser terpasang di kedua tab, download listener terpasang di
kedua tab, cookie per profil, tidak ada izin baru, tidak ada
clear-data).

Tes live menjadi langkah uji A35 (lihat `v6-package.txt`). Bila
setelah v6 ada yang gagal (pemilih file tidak terbuka / gambar tidak
terkirim / unduhan tidak jalan / sesi hilang), laporkan FAKTA itu apa
adanya (tab mana, langkah mana, pesan apa) — itu bukti jalur mana
yang masih bocor, bukan bahan tebakan.

## 28. Di mana v6 berhenti (pernyataan eksplisit)

**v6 berhenti di handler upload + download file.** Setelah Guru
menyatakan v6 lolos (upload + download jalan di kedua tab + sesi
v5.1 bertahan), langkah berikut sesuai urutan awal: buat repo GitHub
baru untuk source (cangkang 2 tab sudah jadi di v5; repo menyusul
setelah PoC lolos penuh). Tidak ada fitur baru yang ditambahkan di
v6 di luar upload + download.

## 29. v6.1 — Dukungan unduhan blob: + log diagnosis (0.6.1-poc, versionCode 8)

Laporan dari HP Guru (3 Des 2026 17:37 WIB, dari dalam aplikasi):
tap file .zip tes (`tes-download-folder-kantor.zip`, dikirim Anak
Magang di chat tab Anak Magang) -> TIDAK ADA reaksi sama sekali
(tidak ada toast "Download dimulai", tidak ada notifikasi, tidak ada
file di Download). Koreksi terhadap klaim "v6 LOLOS PENUH" (17:36
WIB): yang lolos di A35 adalah tab, login bersamaan, sesi, upload,
dan pindah tab — unduhan file dari chat BELUM pernah lolos. Status
v6 yang benar: lolos sebagian, unduhan gagal.

### Diagnosis — dua kemungkinan yang tidak bisa dibedakan di v6
startDownload v6 memanggil `dm.enqueue(request)` DULU baru toast
"Download dimulai" — jadi bila DownloadListener terpanggil, toast
"Download dimulai" ATAU "Download gagal" PASTI muncul. Tidak ada
toast apa pun berarti salah satu dari:
1. Listener TIDAK terpanggil — tap membuka preview in-page (halaman
   chat menampilkan lampiran, bukan memicu unduhan), atau
2. Listener terpanggil dengan URL `blob:` (aplikasi chat modern
   menyajikan lampiran sebagai blob: URL) — DownloadManager hanya
   menerima http/https; `enqueue` dengan skema blob: melempar
   IllegalArgumentException... TAPI itu pun seharusnya menampilkan
   toast "Download gagal" dari catch v6, karena enqueue ada di dalam
   try. Tidak ada toast sama sekali membuat kemungkinan (1) lebih
   besar — namun (2) tetap mungkin bila exception terjadi di luar
   jalur itu (mis. listener tidak pernah dipanggil karena WebView
   menganggap tautan itu navigasi biasa, bukan unduhan).
v6 tidak menulis bukti apa pun, jadi ini tetap dugaan. v6.1 menutup
celah bukti itu, BUKAN dengan menebak: log diagnosis mencatat
SETIAP percobaan unduh, dan dukungan blob: ditambahkan karena tombol
unduh di dalam preview pun hampir pasti menghasilkan unduhan blob:.

### Perubahan v6.1 (dibanding v6) — SATU PASANG: blob: + log
1. LOG DIAGNOSIS UNDUHAN (file baru `DownloadLog.kt`): setiap
   percobaan unduh yang sampai ke DownloadListener dicatat SATU
   BARIS ke `folder-kantor-download-log.txt` di folder Download
   publik (MediaStore, pola sama seperti crash log — tanpa izin
   baru; cadangan append di getExternalFilesDir). Isi tiap baris:
   waktu, nomor tab, skema URL (http/https/blob/data), host (bila
   http/https), nama file, mime, ada/tidak contentDisposition, dan
   hasil (ENQUEUE OK + id DownloadManager, ENQUEUE GAGAL + nama
   exception, BLOB/DATA OK + ukuran byte + jalur, BLOB/DATA GAGAL +
   alasan singkat). TIDAK PERNAH URL lengkap (bisa mengandung token
   sesi), TIDAK PERNAH cookie, TIDAK PERNAH isi file. Log ditulis
   SEBELUM percobaan unduh dijalankan, supaya kegagalan apa pun tetap
   tercatat. Bila log KOSONG setelah tap file di chat = bukti
   listener tidak terpanggil (tap membuka preview, bukan unduhan).
2. DUKUNGAN BLOB: (file baru `DownloadLog.kt` + jembatan
   `BlobBridge` di MainActivity.kt): bila DownloadListener menerima
   URL `blob:`, JANGAN teruskan ke DownloadManager (pasti gagal).
   Ambil isinya lewat JavaScript di konteks halaman tab itu:
   `evaluateJavascript` menjalankan `fetch(blobUrl)` -> blob ->
   `FileReader.readAsDataURL` -> base64 dikirim ke
   `@JavascriptInterface FolderKantorBlob.saveBase64(base64,
   fileName, mimeType)` (satu instance per tab, dipasang di setupTab
   SEBELUM loadUrl) -> decode base64 -> tulis byte ke folder
   Download publik via MediaStore (`DownloadLog.saveFile`, tanpa
   izin baru; API 26-28 fallback ke penyimpanan privat aplikasi
   dengan jalur jujur di toast/log). Toast sukses: "File tersimpan
   di Download: <nama>"; gagal: "Download gagal: <alasan>".
   fetch gagal (blob sudah dicabut / beda origin / CSP memblokir)
   -> `FolderKantorBlob.saveError(alasan)` mencatat ke log + toast.
   Alasan gagal dipotong 120 karakter supaya log tetap bersih.
   Metode @JavascriptInterface berjalan di thread jembatan JS
   (BUKAN main): tulis file + log langsung di thread itu, Toast
   WAJIB lewat `toastOnMain` (post ke main looper).
3. DUKUNGAN DATA: (di-decode langsung di Kotlin, `saveDataUrl`):
   URL `data:<mime>;base64,...` isinya sudah lengkap di URL itu
   sendiri — tidak perlu JS dan tidak perlu jaringan. Bukan base64
   = URL-decode biasa. Disimpan via `DownloadLog.saveFile` yang
   sama, dengan log + toast yang sama.
4. JALUR HTTP/HTTPS TIDAK BERUBAH: DownloadManager + cookie profil
   tab itu + User-Agent WebView + toast "Download dimulai", hanya
   ditambah log ENQUEUE OK (dengan id) / ENQUEUE GAGAL (nama
   exception).
5. DIPERTAHANKAN tanpa sentuhan: tab bar + isolasi profil (profil
   sebelum load) + containment v4 (kedua tab) + penangkap crash
   (FolderKantorApp -> CrashCatcher) + flush cookie v5.1 (onPause +
   onPageFinished per profil) + Activity polos + izin INTERNET saja
   (TIDAK ADA izin baru) + tanpa FLAG_SECURE + tanpa clear-data +
   tanpa setDataDirectorySuffix + tanpa CookieManager.getInstance()
   global + file chooser v6 + DownloadListener http/https v6.

### Verifikasi statis v6.1 — semua lolos
- `build-manual.sh` exit 0; APK 2.609.615 byte, SHA-256
  `efe3d66576929973a00299fe381c1e58774157f72ce5d931e4278261c6f81157`
  (kedua salinan — manual-build + app/build/outputs — identik).
- aapt2 badging: paket `id.magang.folderkantor`, versionCode 8,
  versionName `0.6.1-poc`, minSdk 26, targetSdk 34, izin HANYA
  INTERNET.
- apksigner verify: v2+v3 lolos, 1 signer.
- dexdump: `addJavascriptInterface` 1, `evaluateJavascript` 2,
  `saveBase64` 3, `saveError` 4, `FolderKantorBlob` 3, kelas
  `DownloadLog` + `MainActivity$BlobBridge` ada (metode `saveFile`,
  `findLogUri` terverifikasi); `setDataDirectorySuffix` hitungan
  mentah 6 — keenamnya di dalam library androidx.webkit sendiri,
  0 (nol) pemanggilan dari kode aplikasi (`id/magang/folderkantor`).
  Sama seperti v5/v6.
- Grep source: clear-data = 0 di kode (1 kemunculan di KDoc v5.1
  sebagai daftar larangan); `CookieManager.getInstance` = 0 di kode
  (hanya KDoc sebagai larangan); `setDataDirectorySuffix` = 0 di
  kode (1 kemunculan di KDoc sebagai larangan). Manifest: INTERNET
  saja, tanpa izin baru.
- Urutan kode terverifikasi (baca MainActivity.kt utuh setelah edit):
  `addJavascriptInterface(BlobBridge(index), "FolderKantorBlob")`
  di `setupTab` SEBELUM loadUrl; `setDownloadListener` tetap di
  setupTab; `startDownload` mencatat log LISTENER dulu, lalu
  bercabang blob: -> `downloadBlobViaJs`, data: -> `saveDataUrl`,
  http/https -> DownloadManager + log ENQUEUE OK/GAGAL.
- Tidak ada kredensial di proyek (grep apiKey/claim/wallet/email
  Guru/DID Synmerco = 0).
- README.md diperbarui: status v6.1 (jujur — v6 lolos sebagian,
  unduhan gagal di tes live).

## 30. Tes penerimaan v6.1 — HASIL JUJUR: STATIS LOLOS, LIVE MENUNGGU A35

Tes penerimaan yang diminta **TIDAK BISA dijalankan di mesin ini**:
emulator SUDAH TERBUKTI tidak bisa boot di VM ini (tanpa
KVM/akselerasi perangkat keras), tidak ada perangkat adb, dan
muse.ai tidak bisa dijangkau dari VM (proxy 403). **JANGAN dianggap
tes live lolos** — yang lolos adalah verifikasi STATIS di atas
(jembatan JS terpasang di kedua tab, log tercatat di setiap jalur,
blob:/data: tidak lagi diteruskan ke DownloadManager, tidak ada izin
baru, tidak ada clear-data).

Tes live menjadi langkah uji A35 (lihat `v6-1-package.txt`). Yang
paling penting dari tes ini BUKAN hanya "file sampai atau tidak",
melainkan ISI LOG: bila file gagal, log menunjukkan skema/host/mime
dan titik gagalnya — itulah bukti untuk patch berikutnya. Bila log
KOSONG setelah tap file di chat, itu bukti listener tidak terpanggil
(tap membuka preview) — dan patch berikutnya harus menangani jalur
preview, bukan blob:.

## 31. Di mana v6.1 berhenti (pernyataan eksplisit)

**v6.1 berhenti di dukungan unduhan blob: + log diagnosis.**
Setelah v6.1 lolos penuh di A35 (file dari chat sampai ke Download
di kedua tab + log membuktikan jalurnya), langkah berikut sesuai
urutan awal: dorong perubahan v6.1 ke repo GitHub folder-kantor
(repo dibuat di v6, HEAD ac2b218 — v6.1 belum masuk repo) dan
nyatakan PoC selesai. Tidak ada fitur baru yang ditambahkan di
v6.1 di luar blob:/data: + log.

## 32. v6.2 — Hook blob: tahan revoke (0.6.2-poc, versionCode 9)

Bukti live dari HP Guru (3 Des 2026 18:00 WIB, v6.1 TERPASANG —
Guru konfirmasi "uda 6.1"): tap PDF tes ke-2
(`tes-download-v61b.pdf`, dikirim Anak Magang di chat tab Anak
Magang) -> toast "Download gagal: fetch blob gagal: TypeError:
Failed to fetch". Artinya jalur blob: v6.1 BERJALAN (listener
terpanggil, blob: dikenali, fetch dieksekusi) — tapi fetch GAGAL.
Ini kemajuan dibanding v6 (tidak ada reaksi sama sekali) dan v6
di 17:47 WIB (IllegalArgumentException dari DownloadManager):
untuk pertama kalinya unduhan mencapai jembatan JS dan gagal di
sana, dengan alasan yang tercatat.

### Diagnosis — revoke sinkron mencabut blob sebelum fetch jalan
Pola standar aplikasi chat saat mengunduh lampiran: buat Blob ->
`URL.createObjectURL(blob)` -> buat anchor `<a download>` ->
klik anchor (memicu DownloadListener dengan URL blob:) -> LANGSUNG
`URL.revokeObjectURL(url)` secara sinkron. `fetch(blobUrl)` kami
berjalan ASINKRON (evaluateJavascript setelah DownloadListener
terpanggil) — saat fetch dieksekusi, URL sudah dicabut halaman ->
`fetch` melempar `TypeError: Failed to fetch`. Persis toast yang
tampil di screenshot 18:00 WIB. Kemungkinan kedua (lebih kecil):
blob dibuat di iframe/origin berbeda — fetch dari konteks halaman
utama tetap bisa membacanya bila se-origin, tapi hook registry
(v6.2) hanya dipasang di window utama; bila blob dibuat di iframe,
registry MISS dan fetch fallback yang bekerja (bila blob belum
dicabut). v6.2 menutup penyebab pertama — yang paling mungkin —
tanpa menebak: hook menahan blob + log mencatat HIT/MISS tiap
percobaan, jadi tes berikutnya membuktikan sendiri jalurnya.

### Perubahan v6.2 (dibanding v6.1) — SATU PASANG: hook + probe registry
1. HOOK BLOB (fungsi baru `installBlobHook`, dipanggil dari
   `ContainmentClient.onPageFinished` per tab, tiap page finish):
   override `URL.createObjectURL` agar menyimpan Blob ke registry
   `window.__fkBlobs[url] = blob` (hanya Blob; MediaSource dan
   kawan-kawan tetap diteruskan ke aslinya tanpa disimpan), dan
   override `URL.revokeObjectURL` agar TIDAK langsung mencabut —
   pencabutan asli ditunda 60 detik (`setTimeout`), lalu URL dihapus
   dari registry. Selama 60 detik itu, unduhan masih bisa membaca
   Blob dari registry walau halaman sudah "mencabutnya". Pemasangan
   idempotent (`window.__fkHookInstalled` mencegah pembungkusan
   ganda bila onPageFinished terpanggil lagi pada dokumen yang sama
   — SPA); dokumen yang dimuat ulang (window baru) memasang hook
   baru. Pemasangan 'ok' (baru) dicatat SATU baris ke log (bukti
   hook hidup — berguna saat diagnosis REGISTRY MISS); 'sudah'
   tidak dicatat supaya log tidak berisik; gagal dicatat ke log —
   BUKAN crash, BUKAN toast (pemasangan gagal bukan kesalahan
   pengguna; fetch fallback v6.1 tetap ada). Semua dalam try/catch +
   IIFE; `evaluateJavascript` di thread UI (runOnUiThread).
   `ContainmentClient` kini menerima index tab (konstruktor
   `ContainmentClient(cookieManager, index)`) supaya hook + log
   tahu nomor tabnya — satu-satunya titik konstruksi ada di setupTab.
2. PROBE REGISTRY DULU (`downloadBlobViaJs` ditulis ulang):
   Langkah 1 menanyakan `window.__fkBlobs[url]` via
   `evaluateJavascript` dengan ValueCallback — hasil 1 (HIT) / 0
   (MISS) sebagai ANGKA supaya callback tidak perlu mengupas tanda
   kutip JSON. Hasil dicatat ke log ("BLOB REGISTRY HIT/MISS") —
   baris ini yang membuktikan apakah hook hidup dan blob-nya
   tertahan. Langkah 2a (HIT): `readBlobFromRegistry` —
   `FileReader.readAsDataURL` langsung dari Blob registry ->
   `FolderKantorBlob.saveBase64` (jalur simpan yang sama seperti
   v6.1). Langkah 2b (MISS): `fetchBlobViaJs` — jalur v6.1
   (fetch + FileReader -> saveBase64) beserta saveError-nya, tidak
   berubah satu baris pun. Probe gagal (exception apa pun) =
   perlakukan sebagai MISS dan jalankan fetch fallback — jangan
   gagalkan unduhan karena pemeriksaannya.
3. DIPERTAHANKAN tanpa sentuhan: tab bar + isolasi profil (profil
   sebelum load) + containment v4 (kedua tab) + penangkap crash
   (FolderKantorApp -> CrashCatcher) + flush cookie v5.1 (onPause +
   onPageFinished per profil) + Activity polos + izin INTERNET saja
   (TIDAK ADA izin baru) + tanpa FLAG_SECURE + tanpa clear-data +
   tanpa setDataDirectorySuffix + tanpa CookieManager.getInstance()
   global + file chooser v6 + DownloadListener + log unduhan v6.1 +
   jalur data: v6.1 + jalur http/https v6.

### Verifikasi statis v6.2 — semua lolos
- `build-manual.sh` exit 0; APK 2.609.615 byte, SHA-256
  `589e18ecb05e020d7c0c5c7bb42a9724f3dfa9a5001405f48ee305cdebf4fc0c`
  (ketiga salinan — manual-build + app/build/outputs +
  your_files/folder-kantor-v62.apk — identik; ukuran byte sama
  persis dengan v6.1 adalah kebetulan alignment zip — SHA berbeda,
  dex terbukti berisi kode baru).
- aapt2 badging: paket `id.magang.folderkantor`, versionCode 9,
  versionName `0.6.2-poc`, minSdk 26, targetSdk 34, izin HANYA
  INTERNET.
- apksigner verify: v2+v3 lolos, 1 signer.
- dexdump: `installBlobHook` 12, `__fkBlobs` 3,
  `readBlobFromRegistry` 6, `fetchBlobViaJs` 7,
  `revokeObjectURL` 1, `createObjectURL` 1, `__fkHookInstalled` 1,
  `__fkOrigCreate` 1, `__fkOrigRevoke` 1, `evaluateJavascript` 7
  (v6.1: 2 — bertambah: hook 1 + probe 1 + registry 1 + fetch 1),
  `saveBase64` 4, `saveError` 6, `FolderKantorBlob` 5, string
  "BLOB REGISTRY" 1, "HOOK OK" 1, "HOOK GAGAL" 3;
  `setDataDirectorySuffix` hitungan mentah 6 — keenamnya di dalam
  library androidx.webkit sendiri, 0 (nol) pemanggilan dari kode
  aplikasi (`id/magang/folderkantor`). Sama seperti v5/v6/v6.1.
- Grep source: clear-data = 0 di kode (1 kemunculan di KDoc sebagai
  daftar larangan); `CookieManager.getInstance` = 0 di kode (hanya
  KDoc/komentar sebagai larangan); `setDataDirectorySuffix` = 0 di
  kode (1 kemunculan di KDoc sebagai larangan). Manifest: INTERNET
  saja, tanpa izin baru.
- Urutan kode terverifikasi (baca MainActivity.kt utuh setelah edit):
  `ContainmentClient(cookieManager, index)` di setupTab (baris 445);
  `installBlobHook(view, tabIndex)` di `onPageFinished` (baris 625);
  `installBlobHook` terdefinisi (baris 945); `startDownload`
  bercabang blob: -> `downloadBlobViaJs` (probe registry ->
  HIT `readBlobFromRegistry` / MISS `fetchBlobViaJs`), data: ->
  `saveDataUrl`, http/https -> DownloadManager.
- Tidak ada kredensial di proyek (grep apiKey/claim/wallet/email
  Guru/DID Synmerco = 0).
- README.md diperbarui: status v6.2 (jujur — v6.1 belum lolos penuh,
  fetch blob gagal di tes live).
- Catatan perbaikan saat edit: satu fragmen KDoc sempat kehilangan
  pembuka `/**` saat penggantian fungsi `downloadBlobViaJs` —
  tertangkap saat pemeriksaan grep dan diperbaiki sebelum build
  (fragmen dipindah ke KDoc `startDownload` yang benar; KDoc
  `installBlobHook` dibuka dengan benar). Build yang dikirim sudah
  berisi perbaikan itu.

## 33. Tes penerimaan v6.2 — HASIL JUJUR: STATIS LOLOS, LIVE MENUNGGU A35

Tes penerimaan yang diminta **TIDAK BISA dijalankan di mesin ini**:
emulator SUDAH TERBUKTI tidak bisa boot di VM ini (tanpa
KVM/akselerasi perangkat keras), tidak ada perangkat adb, dan
muse.ai tidak bisa dijangkau dari VM (proxy 403). **JANGAN dianggap
tes live lolos** — yang lolos adalah verifikasi STATIS di atas
(hook terpasang di onPageFinished kedua tab, probe registry +
fallback fetch di jalur blob:, tidak ada izin baru, tidak ada
clear-data).

Tes live menjadi langkah uji A35 (lihat `v6-2-package.txt`). Yang
paling penting dari tes ini adalah ISI LOG: baris `HOOK OK` (hook
hidup di tab itu) + baris `BLOB REGISTRY HIT` (blob tertahan dan
dibaca dari registry) + `BLOB OK` (file tersimpan). Bila yang muncul
`BLOB REGISTRY MISS` lalu fetch gagal lagi, log itu bukti hook
tidak menangkap blob-nya (dibuat sebelum hook terpasang, atau di
iframe/origin lain) — dan patch berikutnya menangani jalur itu,
bukan menebak ulang.

## 34. Di mana v6.2 berhenti (pernyataan eksplisit)

**v6.2 berhenti di hook blob: tahan revoke + probe registry.**
Setelah v6.2 lolos penuh di A35 (file dari chat sampai ke Download
di kedua tab + log menunjukkan HOOK OK + BLOB REGISTRY HIT + BLOB
OK), langkah berikut sesuai urutan awal: dorong perubahan v6.1 +
v6.2 ke repo GitHub folder-kantor (repo dibuat di v6, HEAD ac2b218
— v6.1 dan v6.2 belum masuk repo; perubahan keduanya belum
di-commit) dan nyatakan PoC selesai. Tidak ada fitur baru yang
ditambahkan di v6.2 di luar hook + probe registry.

## 35. v6.3 — Paksa seleksi teks + perbaiki jalur salin (0.6.3-poc, versionCode 10)

Laporan Guru (3 Des 2026 18:07 WIB, dari dalam aplikasi): "teks
tidak bisa di copi, langsung harus lewat screen hp" — teks di dalam
aplikasi tidak bisa disalin, sehingga Guru harus lewat layar HP
langsung (screenshot) untuk mengambil teks. KRITIS untuk alur kerja
Guru: laporan buat Bro dikirim sebagai teks polos di chat justru
supaya bisa dicopas — bila salin tidak jalan di dalam aplikasi, alur
itu putus.

KOREKSI DIAGNOSIS (Guru, tap opsi 18:10 WIB): "Menu muncul, tapi
Salin tidak jalan." — SELEKSI teks BERJALAN (teks terseleksi, menu
aksi muncul); yang MACET adalah langkah SALIN-nya. Jadi fokus
perbaikan BERGESER: bukan (hanya) memaksa user-select, tapi
MEMPERBAIKI JALUR SALIN.

### Audit kode — TIDAK ADA pemati seleksi di aplikasi
Sebelum mengubah apa pun, MainActivity.kt dibaca UTUH (1.231 baris)
+ grep audit: TIDAK ADA `OnLongClickListener` / `onLongClick`,
TIDAK ADA `isLongClickable=false`, TIDAK ADA `setOnTouchListener` /
`onTouch`, TIDAK ADA `FLAG_SECURE`, TIDAK ADA pemblokir context
menu (`onCreateContextMenu` / `registerForContextMenu`), TIDAK ADA
`setTextIsSelectable` / `user-select` di kode. WebSettings di
setupTab hanya: `javaScriptEnabled = true`,
`domStorageEnabled = true`, `setSupportMultipleWindows(true)`,
`javaScriptCanOpenWindowsAutomatically = true`. Long-press WebView
tidak pernah disentuh (perilaku bawaan: long-press -> seleksi +
action mode Salin). Kesimpulan audit: kode aplikasi BERSIH — bukan
tersangka. Tersangka adalah HALAMAN: muse.ai web UI (a) bisa saja
mematikan seleksi lewat CSS `user-select:none` dan/atau (b) yang
lebih cocok dengan gejala "menu muncul, Salin tidak jalan":
handler 'copy' halaman memanggil `preventDefault` sehingga salinan
sistem dibatalkan, atau tombol Salin halaman memakai
`navigator.clipboard.writeText` yang gagal diam-diam di WebView.
v6.3 memperbaiki KETIGANYA (CSS + jalur salin + polyfill) tanpa
menebak mana yang tepat — log mencatat mana yang jalan.

### Perubahan v6.3 (dibanding v6.2) — SATU PAKET: salin
1. AUDIT (di atas): tidak ada yang diubah dari hasil audit — audit
   hanya membuktikan aplikasi bukan biang masalah, jadi perbaikan
   memang harus dari sisi injeksi + jembatan.
2. JEMBATAN CLIPBOARD NATIVE (kelas baru `CopyBridge`, satu instance
   per tab, dipasang di setupTab SEBELUM loadUrl sebagai
   `"FolderKantorCopy"` — persis pola `BlobBridge` v6.1):
   `copy(text)` menulis langsung ke
   `ClipboardManager.setPrimaryClip(ClipData.newPlainText(...))` —
   jalur salin yang tidak bergantung pada halaman. ISI TEKS TIDAK
   PERNAH dicatat ke log (hanya jumlah karakter: "COPY OK chars=N")
   — teks yang disalin bisa berisi apa saja, dan file log ada di
   Download publik yang bisa diteruskan. Salin gagal = log saja
   ("COPY GAGAL <Exception>") — bukan crash, bukan toast.
3. CAPTURE-PHASE COPY HANDLER (di `installSelectionFix`):
   `document.addEventListener('copy', ..., true)` — jalan SEBELUM
   handler halaman; membaca `window.getSelection().toString()` dan
   mengirimnya ke `FolderKantorCopy.copy`; lalu
   `stopImmediatePropagation` supaya handler halaman tidak sempat
   `preventDefault` (default action tetap jalan — salinan sistem +
   salinan jembatan menulis teks yang sama, tidak bentrok). Bila
   seleksi kosong, tidak lakukan apa-apa. 'cut' tetap
   `stopImmediatePropagation` saja (bukan gejala yang dilaporkan).
4. POLYFILL `navigator.clipboard.writeText` (upaya terbaik): alihkan
   `Clipboard.prototype.writeText` — lalu
   `navigator.clipboard.writeText` (assignment, lalu
   `Object.defineProperty` bila assignment gagal) — ke jembatan
   native dengan `Promise.resolve()`. Bila tidak satu pun bisa
   ditimpa, injeksi mengembalikan `'ok-nopolyfill'` (dicatat ke log
   sebagai "SEL POLYFILL clipboard tidak bisa ditimpa", bukan crash,
   bukan toast) dan lanjut — tombol Salin halaman yang memakai
   Clipboard API tetap pakai API bawaan.
5. TETAP — INJEKSI CSS + SELEKSI (rencana awal v6.3, dipertahankan):
   `installSelectionFix` (dipanggil dari
   `ContainmentClient.onPageFinished` per tab, tiap page finish —
   pola `installBlobHook` v6.2) menyisipkan
   `<style id="fk-select-style">` dengan
   `* { -webkit-user-select:text !important; user-select:text
   !important; -webkit-touch-callout:default !important; }`
   (`!important` mengalahkan inline style halaman), lalu
   `document.onselectstart = return true`,
   `document.oncontextmenu = null` (biarkan default — JANGAN
   memblokir context menu), plus listener capture-phase untuk
   'selectstart' yang `stopImmediatePropagation` (listener capture
   berjalan SEBELUM handler bubble-phase halaman, jadi pencegat
   halaman tidak sempat `preventDefault`; stop propagation TIDAK
   membatalkan default action). `oncontextmenu` sengaja TIDAK diberi
   capture-blocker: di WebView, action mode seleksi (Salin)
   digerakkan oleh seleksi itu sendiri, bukan oleh event contextmenu.
   Pemasangan idempotent (`window.__fkSelInstalled`); hasil 'ok' /
   'ok-nopolyfill' / 'sudah' / 'gagal:<alasan>' — 'ok' dicatat SATU
   baris ke log ("SEL OK"); 'sudah' tidak dicatat; gagal dicatat ke
   log — BUKAN crash, BUKAN toast. Semua dalam try/catch + IIFE;
   `evaluateJavascript` di thread UI (runOnUiThread).
6. DIPERTAHANKAN tanpa sentuhan: tab bar + isolasi profil (profil
   sebelum load) + containment v4 (kedua tab) + penangkap crash
   (FolderKantorApp -> CrashCatcher) + flush cookie v5.1 (onPause +
   onPageFinished per profil) + hook blob v6.2 + log unduhan v6.1 +
   file chooser v6 + Activity polos + izin INTERNET saja (TIDAK ADA
   izin baru) + tanpa FLAG_SECURE + tanpa clear-data + tanpa
   setDataDirectorySuffix + tanpa `CookieManager.getInstance()`
   global + jalur data: v6.1 + jalur http/https v6.

### Verifikasi statis v6.3 — semua lolos
- `build-manual.sh` exit 0; APK 2.609.615 byte, SHA-256
  `83fb9cf99d734069b3281390b316728d442f4bb14eb3894d1d6821a6747b28ad`
  (ketiga salinan — manual-build + app/build/outputs +
  your_files/folder-kantor-v63.apk — identik).
- aapt2 badging: paket `id.magang.folderkantor`, versionCode 10,
  versionName `0.6.3-poc`, minSdk 26, targetSdk 34, izin HANYA
  INTERNET.
- apksigner verify: v2+v3 lolos, 1 signer.
- Dex (dexdump hitungan referensi metode + `strings` untuk
  literal): `installSelectionFix` 4, `CopyBridge` 7,
  `installBlobHook` 4, `readBlobFromRegistry` 2, `fetchBlobViaJs` 2,
  `saveBase64` 1, `saveError` 1; literal `FolderKantorCopy` /
  `__fkSelInstalled` / `__fkBlobs` / `"SEL OK"` / `"COPY OK"` ada di
  dex (strings); `setDataDirectorySuffix` hanya di kelas library
  androidx.webkit (`ProcessGlobalConfig`, `ApiHelperForP`) — 0 (nol)
  dari kode aplikasi (`id/magang/folderkantor`). Sama seperti
  v5/v6/v6.1/v6.2.
- Sintaks JS injeksi diperiksa: JS `installSelectionFix` diekstrak
  dari source Kotlin dan lolos `node --check` (catatan: percobaan
  ekstraksi pertama kehilangan literal terakhir karena regex —
  diperbaiki, ekstraksi ulang lengkap 1.452 karakter dan lolos).
- Grep source: clear-data = 0 di kode (kemunculan hanya di KDoc
  v5.1 sebagai daftar larangan); `CookieManager.getInstance` = 0 di
  kode (hanya KDoc/komentar sebagai larangan); `setDataDirectorySuffix`
  = 0 di kode (1 kemunculan di KDoc sebagai larangan). Manifest:
  INTERNET saja, tanpa izin baru.
- Urutan kode terverifikasi (baca MainActivity.kt utuh setelah edit):
  `addJavascriptInterface(CopyBridge(index), "FolderKantorCopy")`
  di setupTab (baris 512, SEBELUM loadUrl);
  `installSelectionFix(view, tabIndex)` di `onPageFinished` (baris
  690, setelah `installBlobHook`); `installSelectionFix`
  terdefinisi (baris 1106); `CopyBridge` terdefinisi (setelah
  `BlobBridge`).
- Tidak ada kredensial di proyek (grep apiKey/claim/wallet/email
  Guru/DID Synmerco = 0).
- README.md diperbarui: status v6.3 (jujur — v6.2 belum lolos penuh,
  unduhan blob belum dites live; salin teks belum lolos).

## 36. Tes penerimaan v6.3 — HASIL JUJUR: STATIS LOLOS, LIVE MENUNGGU A35

Tes penerimaan yang diminta **TIDAK BISA dijalankan di mesin ini**:
emulator SUDAH TERBUKTI tidak bisa boot di VM ini (tanpa
KVM/akselerasi perangkat keras), tidak ada perangkat adb, dan
muse.ai tidak bisa dijangkau dari VM (proxy 403). **JANGAN dianggap
tes live lolos** — yang lolos adalah verifikasi STATIS di atas
(jembatan clipboard terpasang di setupTab kedua tab, injeksi
seleksi + salin terpasang di onPageFinished kedua tab, sintaks JS
lolos node --check, tidak ada izin baru, tidak ada clear-data).

Tes live menjadi langkah uji A35 (lihat `v6-3-package.txt`). Yang
paling penting dari tes ini adalah ISI LOG: baris `SEL OK` (injeksi
hidup di tab itu) + baris `COPY OK chars=N` (jembatan menyalin —
tanpa isi teks di log) membuktikan jalur salin jalan. Bila yang
muncul `SEL POLYFILL clipboard tidak bisa ditimpa`, tombol Salin
halaman tetap pakai API bawaan — dan tes tempel yang menentukan
apakah itu cukup. Tes unduhan blob v6.2 BELUM PERNAH dites live —
tes v6.3 sekalian mengulang tes unduhan itu (tap PDF tes -> toast
"File tersimpan di Download" + baris HOOK OK + BLOB REGISTRY HIT +
BLOB OK di log).

## 37. Di mana v6.3 berhenti (pernyataan eksplisit)

**v6.3 berhenti di paksa seleksi teks + perbaiki jalur salin.**
Setelah v6.3 lolos penuh di A35 (salin teks jalan di kedua tab:
tekan lama -> menu -> Salin -> tempel di aplikasi lain utuh — DAN
unduhan blob v6.2 jalan: file dari chat sampai ke Download di
kedua tab + log menunjukkan HOOK OK + BLOB REGISTRY HIT + BLOB
OK), langkah berikut sesuai urutan awal: dorong perubahan v6.1 +
v6.2 + v6.3 ke repo GitHub folder-kantor (repo dibuat di v6, HEAD
ac2b218 — v6.1, v6.2, dan v6.3 belum masuk repo; perubahan ketiganya
belum di-commit) dan nyatakan PoC selesai. Tidak ada fitur baru
yang ditambahkan di v6.3 di luar seleksi + salin.

## 38. v6.4 — SANITASI NAMA FILE (0.6.4-poc, versionCode 11)

### 38.1 Insiden 18:21 WIB (bukti live, bukan tebakan)

Guru (dari dalam aplikasi, 3 Des 2026 18:21 WIB): tap file APK hasil
unduhan di chat -> dialog "Cari di Play Store? Anda tidak memiliki
aplikasi yang dapat membuka jenis file ini" — SAMA seperti insiden
17:53 WIB (file `app-debug.apk (1)`). Bedanya: kali ini file yang
dikirim bernama bersih `folder-kantor-v63.apk`, jadi penyebabnya
BUKAN tabrakan nama — melainkan nama file hasil unduhan DI DALAM
aplikasi yang kemungkinan kehilangan ekstensi .apk (unduhan lewat
blob: URL tanpa Content-Disposition membuat tebakan nama file tidak
mengandung ekstensi yang benar).

### 38.2 Temuan jalur nama file (dari kode)

- (a) http/https (DownloadManager): `URLUtil.guessFileName(url,
  contentDisposition, mimeType)` — cukup baik bila Content-Disposition
  ada atau path URL berakhiran nama file; rawan bila path URL berupa
  hash/UUID tanpa ekstensi + mime generik.
- (b) blob: (JS bridge -> `BlobBridge.saveBase64` ->
  `DownloadLog.saveFile`): PALING RAWAN. `guessFileName(
  "blob:https://muse.ai/<uuid>", null, mime)` menghasilkan UUID
  telanjang tanpa ekstensi; mime
  `application/vnd.android.package-archive` -> "<uuid>.apk" (installer
  bisa dibuka, nama salah), mime null / `application/octet-stream` ->
  "<uuid>.bin" atau tanpa ekstensi (Android tidak mengenalinya sebagai
  APK -> dialog Play Store). `saveFile` lama TIDAK menyentuh nama sama
  sekali (hanya `ifBlank` -> "download.bin"). Satu-satunya sumber nama
  ASLI di jalur blob: atribut `download` pada anchor yang diklik
  halaman — DownloadListener tidak menerimanya (hanya URL blob: +
  mime + contentDisposition).
- (c) data: (`saveDataUrl`): `guessFileName` pada URL data: tidak bisa
  diandalkan (segmen terakhir bisa berupa potongan payload/header).

### 38.3 Perubahan v6.4 (di atas v6.3, tanpa sentuh yang lain)

1. HELPER SATU TEMPAT — `DownloadLog.resolveFileName(url,
   contentDisposition, mimeType, fallbackName, preferredName)`:
   (a) utamakan preferredName (atribut download anchor — khusus
   blob:), lalu Content-Disposition (`filename=` quoted/unquoted +
   RFC 5987 `filename*=UTF-8''...`), (b) segmen terakhir path URL
   (tanpa query/fragment, URL-decode), lalu tebakan guessFileName;
   (c) ekstensi dicocokkan dengan mime (peta: apk/pdf/zip/jpg/png/
   gif/webp/txt/csv/html/json/mp4/mp3/doc/docx/xls/xlsx): tanpa
   ekstensi -> tambahkan dari mime bila diketahui; ekstensi generik
   (.bin/.dat/.tmp) + mime spesifik -> ganti; ekstensi dikenal tapi
   beda dengan mime spesifik -> mime menang (alias jpeg==jpg,
   htm==html dikecualikan); mime generik (octet-stream/kosong/null)
   TIDAK PERNAH mengubah ekstensi yang sudah ada; mime tidak dikenal
   DAN tanpa ekstensi -> nama dibiarkan apa adanya (jangan menebak
   ekstensi); (d) perbaiki akhiran duplikat SETELAH ekstensi
   ("nama.apk (1)" / "nama.apk (1) (2)" -> "nama.apk"; " (N)" SEBELUM
   ekstensi adalah penomoran SAH — jangan dihapus; tanpa ekstensi,
   "Laporan (1)" -> "Laporan"); (e) hapus karakter tak aman untuk
   nama file (`/ \ : * ? " < > |` + kontrol).
2. ANTI-DUPLIKAT — `DownloadLog.uniqueDisplayName(context, name)`:
   bila nama sudah ada di folder Download, beri nomor SEBELUM
   ekstensi ("nama (1).apk", "nama (2).apk") — JANGAN PERNAH sesudah
   ekstensi. Pengecekan lewat MediaStore (API 29+; tanpa izin
   penyimpanan, query hanya melihat file yang dibuat aplikasi ini
   sendiri — itu justru set yang bisa bertabrakan dengan unduhan
   aplikasi ini); API 26-28 lewat File.exists di penyimpanan privat.
   Bila pengecekan gagal, kembalikan nama apa adanya — jangan
   gagalkan unduhan karena pemeriksaannya.
3. PENCATAT NAMA ANCHOR (khusus blob:) — `installBlobHook` kini juga
   memasang listener klik (capture phase, sekali per dokumen via
   `window.__fkDlHookInstalled`) yang mencatat atribut `download`
   dari anchor yang diklik (fallback: teks anchor, dipotong 200
   karakter) ke `window.__fkDlName` + `window.__fkDlTime`. Listener
   hanya MEMBACA atribut — tanpa preventDefault / stopPropagation.
   `downloadBlobViaJs` menanyakan nama itu DULU (segar < 60 detik,
   dikonsumsi sekali; basi/kosong = pakai tebakan guessFileName),
   lalu tetap lewat `resolveFileName` sebelum dipakai; bila berbeda
   dari tebakan awal, dicatat ke log ("BLOB NAME ..."). Probe
   registry dipindah ke fungsi sendiri `probeRegistryAndRead`
   (langkahnya tidak berubah: HIT -> readBlobFromRegistry, MISS ->
   fetchBlobViaJs). Parser hasil evaluateJavascript
   (`parseJsString`, via `org.json.JSONTokener`).
4. CHOKE POINT AKHIR — `DownloadLog.saveFile` kini menerapkan
   `resolveFileName` + `uniqueDisplayName` sebelum menulis, dan
   mencatat nama AKHIR sebagai baris "SAVE AS <nama>" di log (nama
   saja, JANGAN isi file). Jalur http/https di `startDownload` juga
   memakai helper yang sama + `uniqueDisplayName` sebelum enqueue
   (baris "SAVE AS" + toast memakai nama akhir).
5. DIPERTAHANKAN tanpa sentuhan: tab bar + isolasi profil +
   containment v4 + penangkap crash + flush cookie v5.1 + hook blob
   v6.2 + jembatan salin v6.3 (CopyBridge + installSelectionFix —
   TIDAK disentuh; tes salin di A35 masih menunggu) + file chooser
   v6 + Activity polos + izin INTERNET saja + tanpa FLAG_SECURE +
   tanpa clear-data + tanpa setDataDirectorySuffix + tanpa
   CookieManager.getInstance() global.
6. Versi: versionCode 11, versionName 0.6.4-poc — di
   `app/build.gradle.kts` DAN di `build-manual.sh` baris 75
   (aapt2 link meng-hardcode versi; build pertama v6.4 sempat
   menghasilkan APK berlabel 0.6.3-poc karena skrip belum diperbarui
   — tertangkap dari badging sebelum dikirim, diperbaiki, build
   ulang; APK 0.6.3-poc itu tidak pernah dikirim ke Guru).

### 38.4 Batas yang diketahui (jujur)

Bila nama anchor TIDAK tercatat (unduhan dipicu tanpa klik anchor —
mis. `location.href = blobUrl` atau klik di iframe) DAN mime
generik (octet-stream/null), ekstensi tidak bisa dipulihkan — file
tersimpan bernama UUID tanpa ekstensi dan baris "SAVE AS" di log
akan menunjukkannya apa adanya. Ini satu-satunya jalur yang tersisa
tanpa nama; semua jalur lain kini punya ekstensi yang benar. Sniffing
isi file (magic bytes) sengaja TIDAK dilakukan — APK adalah ZIP
secara magic, jadi sniffing tidak bisa membedakan .apk dari .zip.

## 39. Verifikasi statis v6.4 — semua lolos

- `build-manual.sh` exit 0; APK **2.613.711 byte**, SHA-256
  **`2af28fd66332cb4e07860ab82a8b1e9adc0dcc4c11cd099345552b6bf490bffc`**
  — ketiga salinan identik (manual-build + app/build/outputs +
  your_files/folder-kantor-v64.apk).
- aapt2 badging: `id.magang.folderkantor`, versionCode **11**,
  versionName **0.6.4-poc**, minSdk 26, targetSdk 34, izin **HANYA
  INTERNET**. apksigner verify v2+v3, 1 signer.
- Dex: `resolveFileName` 8, `uniqueDisplayName` 8, `__fkDlName` 4,
  `__fkDlHookInstalled` 2, `FolderKantorCopy` 5, `installBlobHook` 12,
  `installSelectionFix` 12, `"SAVE AS"` 2, `"BLOB NAME"` 1;
  `setDataDirectorySuffix` mentah 6 — keenamnya di library
  androidx.webkit, **0 dari kode aplikasi**.
- Sintaks JS injeksi lolos `node --check` (hook blob + pencatat nama
  1.050 karakter; probe nama 187 karakter). Catatan: percobaan
  ekstraksi pertama mengambil literal berlebih di luar assignment
  `val js` (string log sesudahnya ikut tercuplik) sehingga check
  gagal pada polusi ekstraksi, BUKAN pada JS-nya — ekstraksi ulang
  hanya pada rantai literal `val js` lolos.
- Logika `resolveFileName` diuji 13 kasus (cermin Python dari regex
  yang sama): nama apk utuh, UUID + mime apk -> "<uuid>.apk", UUID +
  octet-stream -> tetap tanpa ekstensi (batas di atas),
  "app-debug.apk (1)" -> "app-debug.apk", "file.bin" + pdf ->
  "file.pdf", "photo.jpg" + png -> "photo.png", "photo.jpeg" + jpeg
  -> tetap, "my file (1).apk" -> tetap, "Laporan (1)" + pdf ->
  "Laporan.pdf", "download" + pdf -> "download.pdf" — SEMUA LOLOS.
- Grep source: clear-data = 0 di kode; `CookieManager.getInstance`
  = 0 di kode (1 kemunculan di komentar `//` sebagai larangan);
  `setDataDirectorySuffix` = 0 di kode (1 kemunculan di KDoc sebagai
  larangan). Manifest: INTERNET saja, tanpa izin baru. Tanpa
  kredensial di proyek.
- Urutan kode terverifikasi: `resolveFileName` dipakai di
  `startDownload` (setelah guessFileName) + `downloadBlobViaJs`
  (nama anchor) + `saveFile` (choke point); `uniqueDisplayName`
  dipakai di `startDownload` (jalur http) + `saveFile`; pencatat
  nama dipasang di `installBlobHook`; `CopyBridge` +
  `installSelectionFix` tidak berubah satu baris pun.
- README.md diperbarui ke status v6.4 (jujur — tes salin v6.3 dan
  unduhan blob v6.2 belum lolos penuh; tes live A35 masih menunggu).

## 40. Tes penerimaan v6.4 — HASIL JUJUR: STATIS LOLOS, LIVE MENUNGGU A35

Tes penerimaan yang diminta **TIDAK BISA dijalankan di mesin ini**:
emulator SUDAH TERBUKTI tidak bisa boot di VM ini (tanpa
KVM/akselerasi perangkat keras), tidak ada perangkat adb, dan
muse.ai tidak bisa dijangkau dari VM (proxy 403). **JANGAN dianggap
tes live lolos** — yang lolos adalah verifikasi STATIS di atas
(helper sanitasi ada di dex, JS pencatat nama lolos node --check,
13 kasus logika lolos, tidak ada izin baru, tidak ada clear-data).

Tes live menjadi langkah uji A35 (lihat `v6-4-package.txt`). Yang
paling penting dari tes ini adalah ISI LOG: baris `SAVE AS
folder-kantor-v64.apk` (nama akhir yang benar-benar tersimpan) +
`BLOB NAME ...` (nama dari anchor) membuktikan jalur nama jalan.
Bila yang muncul `SAVE AS <uuid>.apk` (tanpa BLOB NAME) = hook nama
tidak menangkap anchor-nya — laporkan itu; bila `SAVE AS <uuid>`
tanpa ekstensi = anchor tidak ada DAN mime generik (batas §38.4).

## 41. Di mana v6.4 berhenti (pernyataan eksplisit)

**v6.4 berhenti di sanitasi nama file unduhan.** Setelah v6.4 lolos
penuh di A35 (unduh APK v6.4 dari DALAM aplikasi -> file bernama
folder-kantor-v64.apk -> tap -> masuk installer; unduh PDF tes ->
nama berakhiran .pdf dan bisa dibuka; regresi: salin teks v6.3,
upload, sesi, pindah tab), langkah berikut sesuai urutan awal:
dorong perubahan v6.1 + v6.2 + v6.3 + v6.4 ke repo GitHub
folder-kantor (repo dibuat di v6, HEAD ac2b218 — v6.1, v6.2, v6.3,
dan v6.4 belum masuk repo; perubahan keempatnya belum di-commit)
dan nyatakan PoC selesai. Tidak ada fitur baru yang ditambahkan di
v6.4 di luar sanitasi nama file.

## 42. VERDIK AKHIR — PoC SELESAI (3 Desember 2026, 19:27 WIB)

**PoC Folder Kantor dinyatakan SELESAI.** Semua gerbang penerimaan
lolos di Samsung A35 Guru (live, dari dalam aplikasi) — bukan lagi
verifikasi statis:

| Gerbang | Versi | Hasil live | Waktu (WIB) |
|---|---|---|---|
| Tab "Anak Magang" + "Bang Buzz", login bersamaan, sesi bertahan setelah tutup, upload/kirim gambar, pindah tab tanpa reload | v6 (0.6.0-poc) | LOLOS | 3 Des 17:34 |
| Unduhan APK (nama benar `folder-kantor-v64.apk` -> tap -> masuk installer, bukan dialog Play Store), ZIP, PDF | v6.4 (0.6.4-poc) | LOLOS | 3 Des 19:17–19:18 |
| Salin teks (tekan lama -> Salin -> tempel di aplikasi lain, teks sampai utuh) | v6.3 (0.6.3-poc) | LOLOS | 3 Des 19:27 |

Bukti salin: Guru menempel kembali pesan utuh (teks + emoji
lengkap) dari dalam aplikasi — CopyBridge jalan. v6.4 terinstal
19:14 WIB ("Apk done juga" — Guru).

Pelajaran yang tercatat (insiden nama file):
- 17:53 WIB: file `app-debug.apk (1)` — akhiran " (1)" SETELAH
  .apk merusak ekstensi -> Android tidak mengenalinya sebagai APK
  -> dialog "Cari di Play Store?". v6.4 memperbaikinya
  (`uniqueDisplayName` menomori SEBELUM ekstensi: "nama (1).apk").
- 18:21 WIB: dialog yang sama untuk file v6.3 yang dikirim bernama
  bersih — penyebabnya jalur blob: (`guessFileName` UUID telanjang,
  mime generik -> tanpa ekstensi). v6.4 menutupnya (`resolveFileName`
  + pencatat nama anchor `window.__fkDlName` + log "SAVE AS").
- Cara instal sementara selama bug itu hidup — unduh APK dari
  aplikasi Muse biasa (di luar Folder Kantor), di mana nama file
  tetap utuh — TIDAK LAGI DIPERLUKAN setelah v6.4: unduhan dari
  dalam aplikasi kini menyimpan nama yang benar.

Perubahan v6.1–v6.4 didorong ke repo GitHub folder-kantor dalam
SATU commit (working tree sudah gabungan keempat versi; state
per-versi tidak bisa direkonstruksi — dicatat jujur di pesan
commit). APK dan debug.keystore TIDAK masuk repo (gitignore) —
checkout baru membuat keystore debug sendiri dan tidak bisa
menimpa APK lama tanpa uninstall.

Tidak ada langkah berikut yang dijadwalkan — PoC selesai. Bila Guru
meminta fitur baru, itu pekerjaan baru, bukan bagian PoC ini.

## 43. v7 "KANTOR CUAN" — POLES TAMPILAN (3 Desember 2026, 20:02–20:09 WIB)

**v7 BUKAN bagian PoC** — PoC sudah selesai (§42). Ini pekerjaan baru
atas permintaan Guru: "Nanti kita poles kantor biar fresh ya"
(19:29 WIB). Nama DIPUTUSKAN "Kantor Cuan" (19:50 WIB — 4 saran
ditolak karena "kita pencari cuan"); desain acuan dikirim Guru
19:51 WIB (Mockup_Kantor_Cuan_v7.webp + Logo_Kantor_Cuan_USDC.webp);
tambahan dari pembangun (label versi, titik status = kondisi sesi,
toast "Disalin ✓", splash screen roket) diusulkan 19:53 WIB;
GAS 20:02 WIB ("Gas cuan bersama").

Insiden build: builder pertama terhenti di garis start oleh security
notice sistem (pada perintah daftar isi repo) SEBELUM menyentuh apa
pun; Guru Gas ke-2 20:03 WIB (lanjut termasuk bila ada pemberitahuan
serupa lagi untuk build v7) — build dikerjakan dari nol oleh builder
ke-2. Repo tidak berubah selama insiden itu (HEAD tetap e2d6e46).

Isi v7 (0.7.0-poc, versionCode 12): label + ikon launcher baru
"Kantor Cuan" (logo roket USDC, sudut putih logo diisi navy saat
konversi); header gelap-emas + badge v7 + ikon muat ulang/beranda
(tab aktif); tab pil ber-border (aktif emas, nonaktif abu) + titik
status sesi (hijau = ada cookie muse.ai di profil itu — indikator
KASAR, lihat v7-package.txt §b.5 — abu = belum ada cookie); toast
"Disalin ✓" (toast standar sistem, dibatasi 1/1,5 detik); splash
screen roket (hilang saat WebView pertama selesai load atau maks
2,5 detik); tema navy/emas. Logika WebView/DownloadLog/CopyBridge/
cookie flush/profil TIDAK disentuh; izin tetap INTERNET saja.

Verifikasi statis (3 Des 20:09 WIB): build-manual.sh exit 0;
badging versionCode 12, 0.7.0-poc, label "Kantor Cuan", INTERNET
saja; apksigner v2+v3, 1 signer; APK 2.810.628 byte, SHA-256
`e120f4916c84868b83555c3ab9260e244df9ebd3793933cdc63d3ed545507139`
(tiga salinan identik). Dex: buildHeader, buildTabPill,
buildSplashView, hideSplash, refreshSessionDot, "Disalin ✓" ada;
penjaga lama tetap ada. Grep: setDataDirectorySuffix 0 di kode,
CookieManager.getInstance 0 di kode, clear-data 0 di kode, tanpa
kredensial. Diff vs e2d6e46: hanya file poles (+499/−57 tracked).
Detail lengkap + langkah tes live A35: `v7-package.txt`.

Tes live A35 MENUNGGU (splash, header v7, titik hijau/abu, toast
salin, regresi unduhan/sesi/tab). Bila lolos penuh: dorong v7 ke repo
GitHub dan nyatakan v7 selesai.

## 44. VERDIK AKHIR — v7 SELESAI (3 Desember 2026, 20:19 WIB)

**v7 "Kantor Cuan" dinyatakan SELESAI.** Semua gerbang penerimaan
lolos di Samsung A35 Guru (live, dari dalam aplikasi) — bukan lagi
verifikasi statis:

| Gerbang | Hasil live | Waktu (WIB) |
|---|---|---|
| Header v7 (kartu gelap + roket + KANTOR/CUAN + badge v7 + ikon muat ulang/beranda), tab pil (ANAK MAGANG border emas aktif + BANG BUZZ), titik hijau KEDUA tab (kedua sesi login aktif) | LOLOS — screenshot 20:16 | 3 Des 20:16 |
| Splash roket (muncul dulu lalu menghilang sendiri) | LOLOS — "roket muncul dulu baru menghilang" | 3 Des 20:17 |
| Label launcher "Kantor Cuan" + ikon roket USDC di home screen | LOLOS — screenshot home screen 20:17 ("Ikon nya keren") | 3 Des 20:17 |
| Toast salin "Disalin ✓" (tekan lama -> Salin -> toast muncul, teks sampai utuh) | LOLOS — "Salin uda bisa" | 3 Des 20:18 |
| Unduhan PDF (regresi jalur blob v6.4) | LOLOS — "Jalan juga file pdf" | 3 Des 20:18 |
| Upload + sesi bertahan setelah tutup aplikasi + pindah tab tanpa reload | LOLOS — "aman semua" | 3 Des 20:19 |

Perubahan v7 didorong ke repo GitHub folder-kantor dalam SATU
commit di atas e2d6e46 (lihat pesan commit). APK dan debug.keystore
TIDAK masuk repo (gitignore) — checkout baru membuat keystore debug
sendiri dan tidak bisa menimpa APK lama tanpa uninstall.

Batas jujur v7 yang tetap berlaku (dari §43 + v7-package.txt §b.5):
- Titik status sesi adalah indikator KASAR: hijau = profil tab itu
  menyimpan cookie muse.ai apa pun — halaman bisa menyimpan cookie
  non-sesi sebelum login, jadi dot bisa hijau padahal belum login.
  Yang pasti benar: abu = profil itu belum menyimpan cookie muse.ai
  sama sekali. Di tes live 20:16 kedua dot hijau dan kedua tab
  memang sudah login — TIDAK ditemukan dot hijau palsu, jadi v7.1
  belum diperlukan. Bila Guru menemukan dot hijau padahal belum
  login, laporkan — v7.1 akan memakai penanda yang lebih tepat
  (mis. probe DOM / nama cookie yang diketahui).
- Toast salin adalah toast STANDAR sistem, bukan pil hijau mockup
  (custom toast view diblokir di API 30+).
- Gelembung sapaan + chip saran di mockup adalah tampilan WEB
  muse.ai di dalam WebView — bukan bagian aplikasi; isinya tetap
  chat muse.ai.

Tidak ada langkah berikut yang dijadwalkan — v7 selesai. Bila Guru
meminta fitur baru (mis. v7.1), itu pekerjaan baru, bukan bagian
v7 ini.
