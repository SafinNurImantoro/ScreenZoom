# ScreenZoom Overlay

**ScreenZoom Overlay** (`com.safin.screenzoom`) adalah aplikasi utilitas Android ringan untuk memperbesar tampilan layar secara *real-time* (60fps) di atas game *fullscreen*.

Aplikasi ini dibangun menggunakan `AccessibilityService` + `MagnificationController` serta jendela `TYPE_ACCESSIBILITY_OVERLAY`. Pendekatan ini membuat tombol kontrol melayang tetap tampil **tajam di skala 1x** (tidak ikut membesar atau buram) di atas game *landscape fullscreen* tanpa memerlukan izin *Display over other apps* (`SYSTEM_ALERT_WINDOW`).

---

## Fitur Utama

- **Fullscreen Zoom `1.5x`–`5.0x`**: Masuk langsung ke skala default `2.0x`, dengan kenaikan/penurunan bertahap `0.5x` melalui tombol kontrol.
- **Floating Bubble 1x Tajam**:
  - Menampilkan ikon kaca pembesar saat normal (`1.0x`) dan berubah menampilkan angka skala (mis. `2.0x`) saat zoom aktif.
  - Dapat digeser bebas (*drag*) dan otomatis menempel mulus (*auto-snap*) ke tepi kiri atau kanan terdekat.
  - **Auto-fade 3 detik**: memudar ke transparansi `35%` saat diam (ketika Control Bar tertutup dan Pan Lock nonaktif) agar tidak mengganggu pandangan saat bermain.
- **Control Bar Ringkas**: Terdiri dari tombol `-`, badge level zoom, tombol `+`, tombol **Pan Lock**, dan tombol **Reset `1.0x`**.
- **Mode Pan Lock**:
  - **Geser 1 jari (*1-finger pan*)**: menggeser posisi layar yang diperbesar secara langsung 1:1 dan mulus (60fps) tanpa jeda animasi.
  - **Cubit 2 jari (*pinch-to-zoom*)**: mengatur zoom secara kontinu di rentang `1.5x`–`5.0x` tepat pada titik fokus kedua jari.
  - **Ketuk dua kali (*double-tap*)**: reset cepat kembali ke `1.0x`.
  - Dilengkapi indikator bingkai tipis di tepi layar sebagai penanda mode Pan Lock sedang aktif.
- **Kontrol Cepat Panel Notifikasi**: Tombol **Sembunyikan** / **Tampilkan** bubble dan **Stop** langsung dari panel notifikasi tanpa perlu keluar dari game.
- **Pengaman Otomatis & Adaptif Layar**:
  - Otomatis reset ke `1.0x` saat layar dimatikan (`ACTION_SCREEN_OFF`) atau saat layanan dimatikan.
  - Adaptif saat rotasi layar (*Portrait* ↔ *Landscape* 90° ↔ *Reverse-Landscape* 270°) serta memperhitungkan *display cutout* (poni/lubang kamera) agar bubble tidak terpotong.

---

## Persyaratan Perangkat

| Komponen | Persyaratan |
| :--- | :--- |
| **Sistem Operasi** | Android 8.0 Oreo (API 26) atau lebih baru |
| **Target SDK** | Android 15 (API 35) |
| **Izin Wajib** | Izin Aksesibilitas (*Accessibility Service*) |
| **Izin Tambahan** | Notifikasi (Android 13+) & Optimasi Baterai *Unrestricted* (disarankan) |
| **Koneksi Internet** | Tidak diperlukan (100% lokal / *offline*) |

---

## Panduan Instalasi Sideload APK (Untuk Pengguna / Teman)

Karena aplikasi ini dibagikan langsung dalam bentuk file `.apk` (bukan lewat Play Store), ikuti 5 langkah berikut secara berurutan agar semua fitur berjalan lancar.

### Langkah 1 — Instal File APK
1. Kirim atau salin file APK (`app-release.apk` atau `app-debug.apk`) ke HP Android.
2. Ketuk file APK dari **File Manager**, **WhatsApp**, atau **Chrome**.
3. Jika muncul peringatan keamanan, pilih **Setelan** (*Settings*) lalu aktifkan **Izinkan dari sumber ini** (*Install unknown apps* / *Instal aplikasi tidak dikenal*) untuk aplikasi yang digunakan membuka APK tersebut.
4. Kembali dan ketuk **Instal** (*Install*), lalu buka **ScreenZoom Overlay**.

### Langkah 2 — Khusus Android 13+: Izinkan *Restricted Settings* (Setelan Terbatas)
Pada Android 13 ke atas, sistem otomatis memblokir izin Aksesibilitas untuk APK yang diinstal secara *sideload* (tombol sakelar Aksesibilitas akan tampak abu-abu atau muncul pesan *"Setelan terbatas / Restricted setting"*).

Buka aplikasi **ScreenZoom Overlay**, lalu ikuti kartu panduan **Android 13+ (APK Sideload): Cara Izinkan Restricted Settings**:
1. Ketuk tombol **Buka Info Aplikasi** di dalam aplikasi.
2. Ketuk ikon titik tiga (`⋮`) di pojok kanan atas layar **Info Aplikasi**.
3. Pilih **Izinkan setelan terbatas** (*Allow restricted settings*), lalu konfirmasi dengan PIN / sidik jari bila diminta.
4. Kembali ke aplikasi ScreenZoom Overlay untuk mengaktifkan Aksesibilitas.

> **Catatan Lokasi Menu di Beberapa Merek HP (ROM Populer):**
> - **Samsung (One UI):** *Info Aplikasi* → ikon `⋮` di pojok kanan atas → **Izinkan pengaturan terbatas** (*Allow restricted settings*). Jika menu `⋮` belum muncul, coba buka halaman Aksesibilitas dan ketuk *ScreenZoom Overlay* sekali dulu sampai peringatan *Restricted setting* muncul, lalu kembali ke *Info Aplikasi*.
> - **Xiaomi / Redmi / POCO (HyperOS / MIUI):** *Info Aplikasi* → gulir ke bagian bawah → aktifkan sakelar **Izinkan setelan terbatas** (*Allow restricted settings*).
> - **Oppo / Realme (ColorOS / Realme UI):** *Info Aplikasi* → ikon `⋮` di pojok kanan atas → **Izinkan pengaturan terbatas**.
> - **Vivo / iQOO (FuntouchOS):** *Info Aplikasi* → ikon `⋮` di pojok kanan atas (atau gulir ke bawah di menu *Info Aplikasi*) → **Izinkan setelan terbatas**.

### Langkah 3 — Aktifkan Izin Aksesibilitas (Wajib)
1. Di layar utama ScreenZoom Overlay, pada kartu **Izin Aksesibilitas (Wajib)**, ketuk **Buka Aksesibilitas**.
2. Masuk ke menu **Aplikasi yang diinstal** (*Installed apps* / *Downloaded apps*).
3. Pilih **ScreenZoom Overlay**.
4. Aktifkan sakelar utama (*Gunakan ScreenZoom Overlay*), lalu ketuk **Izinkan** (*Allow*).
5. Kembali ke aplikasi — chip status akan berubah menjadi **Aktif**.

### Langkah 4 — Aktifkan Notifikasi Kontrol Cepat (Android 13+)
1. Pada kartu **Notifikasi Kontrol Cepat**, ketuk **Izinkan Notifikasi**, lalu pilih **Izinkan** (*Allow*).
2. Chip status akan berubah menjadi **Diizinkan**.
*(Pada Android 12 ke bawah, kartu ini otomatis tidak ditampilkan karena izin notifikasi sudah aktif secara default.)*

### Langkah 5 — Atur Optimasi Baterai ke *Unrestricted* (Disarankan)
1. Pada kartu **Optimasi Baterai (Disarankan)**, ketuk **Atur Baterai**.
2. Pilih **Izinkan** (*Allow*) atau atur penggunaan baterai untuk **ScreenZoom Overlay** ke **Tidak dibatasi** (*Unrestricted*).
3. Langkah ini sangat disarankan agar sistem tidak mematikan overlay secara tiba-tiba saat bermain game berat dalam waktu lama.

---

## Cara Menggunakan ScreenZoom Overlay

### Menyalakan & Menghentikan Overlay
1. Pastikan status di bagian atas aplikasi menunjukkan **Siap Digunakan**.
2. Ketuk tombol **Mulai ScreenZoom** di bagian bawah layar.
3. Status berubah menjadi **Overlay Aktif**, *floating bubble* muncul di tepi layar, dan notifikasi **ScreenZoom Overlay aktif** tampil di panel notifikasi.
4. Sekarang kamu bisa langsung membuka game. Untuk mematikan layanan kapan saja, ketuk **Stop** di panel notifikasi atau tekan **Hentikan ScreenZoom** di dalam aplikasi.

### Ringkasan Gestur & Tombol Kontrol

| Aksi / Tombol | Lokasi | Fungsi |
| :--- | :--- | :--- |
| **Ketuk Bubble (saat `1.0x`)** | Floating Bubble | Langsung zoom masuk ke `2.0x` di tengah layar dan membuka Control Bar |
| **Ketuk Bubble (saat zoom aktif)** | Floating Bubble | Membuka atau menutup (*toggle*) Control Bar tanpa mereset zoom |
| **Tahan & Geser (*Drag*) Bubble** | Floating Bubble | Memindahkan posisi bubble; saat dilepas otomatis *snap* ke tepi kiri/kanan |
| **Tombol `-`** | Control Bar | Memperkecil zoom sebesar `0.5x` (batas minimum `1.5x`) |
| **Badge Skala (mis. `2.0x`)** | Control Bar | Menampilkan tingkat perbesaran layar saat ini |
| **Tombol `+`** | Control Bar | Memperbesar zoom sebesar `0.5x` (batas maksimum `5.0x`) |
| **Tombol Pan Lock** | Control Bar | Mengaktifkan / mematikan mode **Pan Lock** (bingkai tipis muncul di tepi layar saat aktif) |
| **Geser 1 Jari** | Layar (Mode Pan Lock) | Menggeser tampilan zoom 1:1 secara mulus (60fps) tanpa menyentuh kontrol game |
| **Cubit 2 Jari (*Pinch*)** | Layar (Mode Pan Lock) | Memperbesar / memperkecil zoom secara kontinu (`1.5x`–`5.0x`) pada titik fokus jari |
| **Ketuk Dua Kali (*Double-Tap*)** | Layar (Mode Pan Lock) | Reset cepat kembali ke `1.0x`, menutup Control Bar, dan mematikan Pan Lock |
| **Tombol Reset** | Control Bar | Reset zoom ke `1.0x`, menutup Control Bar, dan mematikan Pan Lock |
| **Sembunyikan / Tampilkan** | Panel Notifikasi | Menyembunyikan sementara atau memunculkan kembali bubble tanpa mematikan layanan |
| **Stop** | Panel Notifikasi | Mereset zoom ke `1.0x`, menghapus semua overlay, dan menghentikan layanan |

> **Tips Bermain:** Saat **Pan Lock** aktif, seluruh sentuhan di layar (kecuali pada bubble dan Control Bar) ditahan untuk menggeser/mencubit zoom agar kamu tidak salah menekan tombol di dalam game. Setelah posisi zoom pas, ketuk tombol **Pan Lock** lagi untuk mematikan kunci sehingga sentuhan kembali normal ke game sementara layar tetap dalam kondisi zoom.

---

## Privasi & Keamanan

ScreenZoom Overlay dirancang khusus sebagai utilitas zoom lokal dengan hak akses seminimal mungkin:

- **Hanya Mengontrol Magnifikasi & Overlay**: Konfigurasi `accessibility_service_config.xml` hanya mengaktifkan `android:canControlMagnification="true"` untuk memperbesar layar dan menampilkan kontrol `TYPE_ACCESSIBILITY_OVERLAY`.
- **Tidak Membaca Isi Layar atau Teks**: Aplikasi tidak mendeklarasikan `canRetrieveWindowContent` dan fungsi `onAccessibilityEvent()` sengaja dibiarkan kosong (*no-op*), sehingga tidak membaca teks, kata sandi, chat, maupun konten aplikasi lain.
- **Tanpa Akses Internet**: Aplikasi tidak meminta izin `android.permission.INTERNET`, sehingga mustahil mengirim data apa pun keluar dari perangkat.
- **Tanpa Izin Overlay Umum**: Tidak memerlukan `SYSTEM_ALERT_WINDOW`.
- **Tanpa Backup Cloud**: `android:allowBackup="false"` diterapkan pada `AndroidManifest.xml`.

---

## Checklist QA Perangkat (Android Fisik / Emulator di Atas Game Landscape Fullscreen)

Gunakan daftar berikut untuk memverifikasi seluruh skenario nyata pada perangkat uji (Android fisik atau Emulator) saat menjalankan game *landscape fullscreen*:

| No | Kategori Uji | Skenario & Hasil yang Diharapkan | Status |
| :---: | :--- | :--- | :---: |
| 1 | **Instalasi Sideload & Restricted Settings** | Install APK via File Manager/ADB; di Android 13+, tombol **Buka Info Aplikasi** mengarah ke halaman Info Aplikasi dan izin *Restricted Settings* dapat dibuka hingga Aksesibilitas bisa diaktifkan. | [ ] |
| 2 | **Aktivasi Izin & Status UI** | Setelah mengaktifkan Aksesibilitas, Notifikasi (API 33+), dan Baterai *Unrestricted*, seluruh chip status di `MainActivity` langsung ter-update (`Aktif`, `Diizinkan`, `Unrestricted`) dan tombol **Mulai ScreenZoom** aktif. | [ ] |
| 3 | **Bubble di Atas Game Fullscreen** | Buka game *landscape fullscreen*; floating bubble tampil tajam 1x di atas game, dapat di-drag bebas tanpa *stuck*, *auto-snap* mulus ke tepi kiri/kanan, dan memudar ke `35%` setelah 3 detik diam. | [ ] |
| 4 | **Kontrol Zoom `1.5x`–`5.0x`** | Ketuk bubble saat `1.0x` langsung masuk `2.0x` + Control Bar terbuka; tombol `+` naik bertahap `0.5x` hingga batas `5.0x` (disabled di `5.0x`), tombol `-` turun bertahap `0.5x` hingga batas `1.5x` (disabled di `1.5x`), tombol Reset kembali mulus ke `1.0x`. | [ ] |
| 5 | **Pan Lock: 1-Finger Pan, 2-Finger Pinch & Double-Tap** | Aktifkan Pan Lock: bingkai tipis muncul di tepi layar; geser 1 jari menggeser area zoom 1:1 mulus 60fps tanpa memicu kontrol game; cubit 2 jari mengubah skala kontinu `1.5x`–`5.0x` pada titik fokus jari; ketuk 2x cepat mereset ke `1.0x` & melepas Pan Lock. | [ ] |
| 6 | **Rotasi Layar & Display Cutout** | Uji rotasi **Portrait ↔ Landscape (90°) ↔ Reverse-Landscape (270°)** saat normal maupun sedang zoom: bubble tidak terpotong poni/kamera (*display cutout*), Control Bar tetap berada dalam layar, dan pusat zoom terpetakan aman. | [ ] |
| 7 | **Kontrol Notifikasi (Show / Hide / Stop)** | Tarik panel notifikasi saat di dalam game: ketuk **Sembunyikan** menghapus bubble & label berubah jadi **Tampilkan**; ketuk **Tampilkan** memunculkan bubble kembali; ketuk **Stop** mereset zoom ke `1.0x`, menghapus overlay, dan menutup notifikasi. | [ ] |
| 8 | **Auto-Reset Layar Mati (`ACTION_SCREEN_OFF`)** | Saat kondisi zoom aktif (dengan atau tanpa Pan Lock), tekan tombol power untuk mematikan layar lalu nyalakan kembali: zoom otomatis kembali ke `1.0x` dan Pan Lock nonaktif. | [ ] |
| 9 | **Stabilitas RAM/FPS (10 Menit Bermain)** | Jalankan sesi bermain game *landscape fullscreen* selama ≥10 menit dengan beberapa kali zoom/pan/pinch: tidak ada *crash*/ANR, layanan tidak di-kill sistem, FPS game tetap stabil, dan konsumsi memori (`dumpsys meminfo com.safin.screenzoom`) tetap rendah & tidak bocor (*memory leak*). | [ ] |

---

## Panduan Build & Rilis (Developer)

### Prasyarat Lingkungan
- **JDK 17**
- **Android SDK 35** (`compileSdk = 35`, `targetSdk = 35`, `minSdk = 26`)

### Perintah Build, Test & Lint
Jalankan perintah berikut dari root proyek (Windows PowerShell):

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug assembleRelease lintDebug
```

### Lokasi Output APK

| Varian | Lokasi Output |
| :--- | :--- |
| **Debug APK** | `app/build/outputs/apk/debug/app-debug.apk` |
| **Release APK** | `app/build/outputs/apk/release/app-release.apk` *(otomatis memakai `keystore.properties` jika ada, atau fallback ke debug keystore lokal agar tetap langsung bisa di-sideload)* |

### Ringkasan Ukuran APK & Hasil Verifikasi Build

| Item Verifikasi | Hasil |
| :--- | :--- |
| **Versi Aplikasi** | `versionName = 1.0.0` (`versionCode = 1`) |
| **Unit Test (`testDebugUnitTest`)** | **57 / 57 lulus** (`ZoomMathTest`: 50, `ServiceBusTest`: 7; 0 gagal) |
| **Android Lint (`lintDebug`)** | **0 error** (`0 fatal`) |
| **Ukuran Debug APK** | **5,77 MB** (`6.045.519 byte`) |
| **Ukuran Release APK (R8 Minified + Shrink Resources)** | **1,65 MB** (`1.728.940 byte`, **71,4% lebih kecil** dari Debug APK) |
| **Verifikasi Signature (`apksigner verify`)** | **Valid** (siap di-sideload langsung) |

### Signing APK Release untuk Distribusi Sideload Permanen
Build release mengaktifkan R8 (`isMinifyEnabled = true`, `isShrinkResources = true`) dan `app/build.gradle.kts` sudah mendukung pembacaan otomatis `keystore.properties` (dengan *fallback* ke debug keystore lokal bila file belum dibuat). Untuk menandatangani APK release secara permanen dengan *keystore* pribadi (agar pembaruan APK ke depan bisa langsung menimpa versi lama tanpa *uninstall*):

1. **Buat keystore baru** (cukup sekali, simpan file `.jks` di tempat aman dan jangan pernah di-commit ke Git — pola `*.jks`, `*.keystore`, dan `keystore.properties` sudah ada di `.gitignore`):
   ```powershell
   keytool -genkeypair -v -keystore release-keystore.jks -alias screenzoom -keyalg RSA -keysize 2048 -validity 10000
   ```
2. **Buat file `keystore.properties` di root proyek**:
   ```properties
   storeFile=release-keystore.jks
   storePassword=PASSWORD_KEYSTORE_ANDA
   keyAlias=screenzoom
   keyPassword=PASSWORD_KEY_ANDA
   ```
3. **Build APK Release** (Gradle akan otomatis mendeteksi `keystore.properties` dan menandatangani APK dengan keystore rilis tersebut):
   ```powershell
   .\gradlew.bat assembleRelease
   ```

---

## Arsitektur Singkat

![ScreenZoom Overlay Architecture](docs/architecture/screenzoom-stack-diagram.png)

Lihat juga [PLAN.md](PLAN.md) untuk catatan lengkap keputusan desain dan riwayat pengerjaan tiap milestone.
