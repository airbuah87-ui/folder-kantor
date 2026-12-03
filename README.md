# Folder Kantor

Wadah Android berisi 2 kompartemen WebView muse.ai — **Anak Magang** &
**Bang Buzz** — dengan tab nama di atas untuk pindah. Tiap kompartemen
punya profil bernama AndroidX WebKit sendiri (cookie & storage terpisah
total), keduanya tetap hidup di memori sehingga pindah tab tidak reload
dan tidak menghilangkan posisi chat.

Status: **v7 "Kantor Cuan" — 0.7.0-poc (build jadi, tes live di HP menunggu, 3 Des 2026)**. PoC v6–v6.4 SELESAI (semua gerbang lolos di A35, 3 Des 19:27 WIB, didorong ke repo); v7 adalah polish tampilan: nama + ikon baru "Kantor Cuan", header gelap-emas + badge v7, tab pil + titik status sesi, toast "Disalin ✓", splash screen roket.
v6 lolos tab + isolasi + login bersamaan + sesi + upload di HP, TAPI
unduhan file dari chat GAGAL di tes live 3 Des 17:37 WIB (tap file .zip
-> tidak ada reaksi sama sekali). v6.1 menambahkan dukungan unduhan
blob: via jembatan JS + log diagnosis unduhan
(`folder-kantor-download-log.txt` di Download) — tes live v6.1
3 Des 18:00 WIB: jalur blob: BERJALAN tapi fetch gagal
("fetch blob gagal: TypeError: Failed to fetch" — halaman hampir
pasti mencabut blob: URL sebelum fetch kami jalan). v6.2 menambahkan
hook URL.createObjectURL/revokeObjectURL (registry
`window.__fkBlobs` + tunda revoke 60 detik) supaya blob tertahan
sampai sempat diunduh. v6.3 memperbaiki salin teks: laporan Guru
3 Des 18:07 WIB ("teks tidak bisa di copi") diperjelas 18:10 WIB
("Menu muncul, tapi Salin tidak jalan" — seleksi BERJALAN, yang macet
langkah SALIN) — v6.3 menambah jembatan clipboard native
(`FolderKantorCopy` -> ClipboardManager) + capture-phase copy handler
+ polyfill `navigator.clipboard.writeText`, plus injeksi CSS
`user-select:text` (audit kode: aplikasi tidak mematikan seleksi di
mana pun). v6.4 memperbaiki nama file unduhan: insiden 3 Des 18:21 WIB
(tap APK hasil unduhan di chat -> dialog "Cari di Play Store?" —
file yang dikirim bernama bersih `folder-kantor-v63.apk`, jadi bukan
tabrakan nama) — penyebabnya nama hasil unduhan di dalam aplikasi
kehilangan ekstensi .apk (unduhan blob: tanpa Content-Disposition:
tebakan nama hanya UUID tanpa ekstensi, mime generik memberi .bin).
v6.4 menambah satu helper sanitasi nama (`DownloadLog.resolveFileName`
+ `uniqueDisplayName`) untuk semua jalur unduhan: nama dari atribut
`download` anchor (khusus blob:) -> Content-Disposition -> segmen URL
-> ekstensi dari mime (apk/pdf/zip/jpg/png/txt) -> perbaiki
"nama.apk (1)" -> "nama.apk", duplikat bernomor sebelum ekstensi
("nama (1).apk") -> nama akhir dicatat "SAVE AS <nama>" di log.
Riwayat lengkap v1–v6.4 di `POC-REPORT.md`.

## Build

```bash
source ~/workspace/android-sdk/env.sh   # JDK 17 + Android SDK + proxy
bash build-manual.sh                    # build manual (workaround VM ini)
# APK: app/build/outputs/apk/debug/app-debug.apk
```

Build Gradle standar (`./gradlew assembleDebug`) belum bisa jalan di VM ini —
daemon Gradle diblokir TCP loopback oleh sandbox (lihat `POC-REPORT.md` §5).
Aktifkan `other_tcp` di Muse settings → Permissions → Direct network protocols
(Deny → Ask) agar `./gradlew` bisa dipakai. `build-manual.sh` meniru langkah
AGP dengan tool mentah (aapt2 + kotlinc + d8 35.0.1 + zipalign + apksigner);
dependensi diselesaikan `resolve_deps.py` (daftar: `manual-deps.txt`).

Catatan: `debug.keystore` sengaja TIDAK masuk repo (berisi private key).
Checkout baru akan membuat debug keystore sendiri — APK dari checkout baru
tidak bisa menimpa APK lama tanpa uninstall dulu bila keystore-nya berbeda.

## Prinsip

- Tanpa analitik, tanpa SDK pihak ketiga, tanpa logging kredensial.
- Isolasi SATU mekanisme saja: profil bernama AndroidX WebKit
  (tanpa `setDataDirectorySuffix` — mesin itu yang membunuh v1/v2).
- Screenshot dibolehkan (tanpa `FLAG_SECURE`); clipboard bebas.
- Penangkap crash dipasang di Application (titik paling awal) — jejak crash
  ditulis ke folder Download + cadangan internal, dan ditampilkan di layar
  diagnostik pada peluncuran berikut.
- Cookie sesi di-flush per profil (tiap halaman selesai + tiap aplikasi
  dijeda) supaya login bertahan setelah aplikasi ditutup.
- Navigasi tinggal di dalam WebView (containment): `shouldOverrideUrlLoading`
  false untuk http/https, tanpa `Intent.ACTION_VIEW` / Custom Tab.
- Upload via `onShowFileChooser`, download via `DownloadManager` dengan
  cookie profil tab peminta (tidak dicampur antar tab).
