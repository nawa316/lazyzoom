# LazyZoom

[![build](https://github.com/nawa316/lazyzoom/actions/workflows/build.yml/badge.svg)](https://github.com/nawa316/lazyzoom/actions/workflows/build.yml)
[![release](https://img.shields.io/github/v/release/nawa316/lazyzoom)](https://github.com/nawa316/lazyzoom/releases/latest)

Auto join & auto leave Zoom — plus rekam layar — di Android, **tanpa root**.
Dibuat supaya tablet tua (diuji di Samsung SM-P355, Android 7.1.1) bisa masuk
kajian jam 03:30 sendiri, merekam, lalu keluar sendiri.

- **Multi jadwal**: nama, link Zoom, jam join, jam leave, hari, aktif/nonaktif.
- **Join otomatis**: nyalakan layar → kunci landscape → buka `zoomus://…` → tekan
  Join bila perlu → verifikasi sudah di dalam rapat.
- **Rekam layar** (MediaProjection) ke `Movies/LazyZoom/LazyZoom_YYYYMMDD_HHMMSS.mp4`,
  audio dari mikrofon (opsional), izin rekam diklik otomatis lewat aksesibilitas.
- **Keluar otomatis**: buka toolbar Zoom (ketuk layar) → tekan Keluar → konfirmasi.
- **AlarmManager exact**: jadwal tetap jalan walau aplikasi ditutup, tidak butuh
  PC, Termux, atau server apa pun.
- **Tanpa izin INTERNET** — aplikasi ini secara teknis tidak bisa mengirim data
  ke mana pun. (Lihat `AndroidManifest.xml`.)

## Kenapa ada proyek ini

Aplikasi otomasi Android biasanya butuh root. LazyZoom tidak: ia memakai jalur
resmi Android — `AccessibilityService` untuk menekan tombol, `AlarmManager`
untuk jadwal, dan `MediaProjection` untuk rekam layar.

## Unduh

APK siap pakai: halaman [Releases](https://github.com/nawa316/lazyzoom/releases/latest)
(dibangun otomatis oleh GitHub Actions saat tag `v*` di-push).

## Build tanpa Android Studio

Butuh Termux (atau Linux dengan paket setara):

```bash
pkg install aapt dx zip openjdk-17

# android.jar API 25 (dari SDK resmi Google)
curl -LO https://dl.google.com/android/repository/platform-25_r03.zip
mkdir -p ~/android
unzip -p platform-25_r03.zip android-7.1.1/android.jar > ~/android/android-25.jar

./build.sh          # menghasilkan LazyZoom.apk (±36 KB)
```

`build.sh` memakai 5 alat: `aapt`, `javac`, `dx`, `aapt add`, `jarsigner`.
Tidak ada Gradle, AndroidX, atau dependency apa pun — `classes.dex` hanya ±56 KB.

Lokasi `android.jar` bisa dioverride: `ANDROID_JAR=/path/android.jar ./build.sh`.
Keystore juga: `KS_FILE`, `KS_PASS`, `KS_ALIAS`.

## CI (GitHub Actions)

`.github/workflows/build.yml` menjalankan hal yang sama di `ubuntu-latest`:
mengunduh build-tools 30.0.3 (berisi `aapt` + `dx`) dan `android.jar` API 25,
lalu `./build.sh`. Setiap push menghasilkan artifact **LazyZoom-apk**; setiap
tag `v*` otomatis membuat GitHub Release dengan APK terlampir.

Keystore rilis disimpan di repository secrets (`LAZY_KS_B64`, `LAZY_KS_PASS`,
`LAZY_KS_ALIAS`) supaya tanda tangan tetap sama antar rilis — sehingga update
bisa dipasang di atas versi lama.

> Catatan: `aapt` (libutils) butuh `ANDROID_DATA=/data` dan `ANDROID_ROOT=/system`;
> `build.sh` sudah mengeset keduanya.

## Instal & izin (sekali)

1. Pasang `LazyZoom.apk` (izinkan *install unknown apps*).
2. Buka app, izinkan **Penyimpanan** dan **Mikrofon**.
3. **Settings → Accessibility → LazyZoom → On** (wajib).
4. Untuk kunci landscape saat merekam: tombol
   **"Izin ubah pengaturan (kunci landscape)"** → aktifkan (WRITE_SETTINGS).

## Struktur

| File | Isi |
|---|---|
| `src/.../MainActivity.java` | daftar + form jadwal |
| `src/.../Schedule*.java` | model & penyimpanan jadwal (JSON di SharedPreferences) |
| `src/.../Scheduler.java` | hitung jadwal berikutnya, pasang `setExactAndAllowWhileIdle` |
| `src/.../AlarmReceiver.java` | pintu masuk alarm join/leave |
| `src/.../LazyZoomService.java` | aksesibilitas: wake, unlock, buka Zoom, klik Join/Keluar |
| `src/.../ProjectionActivity.java` | minta izin MediaProjection (diklik otomatis) |
| `src/.../RecordService.java` | MediaRecorder + VirtualDisplay, simpan MP4 |
| `src/.../BootReceiver.java` | pasang ulang jadwal setelah reboot |

## Batasan yang diketahui

- **Audio internal tidak mungkin** di Android < 10 tanpa root (`REMOTE_SUBMIX`
  butuh `CAPTURE_AUDIO_OUTPUT`). Audio rekaman berasal dari mikrofon.
- Skema URL Zoom berbeda antar versi: `zoommtg://` (baru) vs `zoomus://` (lama).
  App mencoba `zoomus://` → https → buka app Zoom.
- Saat merekam, layar ditahan menyala redup (*wake lock*).
- Perkiraan ukuran: ±2 Mbps ⇒ ±900 MB per jam (bisa diubah di `RecordService`).

## Lisensi

MIT — lihat [LICENSE](LICENSE).

---

### English

LazyZoom auto-joins and auto-leaves Zoom meetings on Android without root, using
`AccessibilityService` + `AlarmManager` + `MediaProjection`. It can record the
screen to `Movies/LazyZoom` and has **no INTERNET permission**. Built with a
36 KB toolchain-free APK (`aapt` + `javac` + `dx` + `jarsigner`). See the build
section above. MIT licensed.
