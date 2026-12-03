# Folder Kantor

Wadah Android berisi 2 kompartemen WebView muse.ai — **Anak Magang** &
**Bang Buzz** — dengan tab nama di atas untuk pindah. Tiap kompartemen
punya profil bernama AndroidX WebKit sendiri (cookie & storage terpisah
total), keduanya tetap hidup di memori sehingga pindah tab tidak reload
dan tidak menghilangkan posisi chat.

Status: **v6 — 0.6.0-poc (LOLOS PENUH di HP, 3 Des 2026)**. Tab bar +
isolasi profil + containment (muse.ai tinggal di dalam aplikasi, tidak
bocor ke Chrome) + upload/download file + sesi login persisten setelah
tutup / tutup paksa. Riwayat lengkap v1–v6 di `POC-REPORT.md`.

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
