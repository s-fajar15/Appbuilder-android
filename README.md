<p align="center">
  <img src="assets/icon/icon-rounded-1024.png" alt="Logo App Builder" width="120">
</p>

<h1 align="center">App Builder</h1>

<p align="center"><b>Bangun APK Android langsung di Android.</b></p>

App Builder adalah IDE ringan untuk HP Android ARM64. Kamu bisa menulis kode, mengatur dependensi, lalu membuat APK debug atau release tanpa komputer. JDK, Gradle, dan Android SDK dipasang di dalam aplikasi itu sendiri.

*English: a lightweight IDE that builds Android projects (APK/AAB) on an ARM64 Android phone, using a toolchain installed inside the app.*

<p align="center">
  <img src="assets/screens/01-proyek.png" alt="Daftar proyek" width="22%">
  <img src="assets/screens/02-build-berjalan.png" alt="Build berjalan" width="22%">
  <img src="assets/screens/03-build-gagal.png" alt="Build gagal" width="22%">
  <img src="assets/screens/04-build-berhasil.png" alt="Build berhasil" width="22%">
</p>

> Gambar di atas masih rancangan tampilan. Screenshot dari aplikasi yang berjalan akan menggantikannya.

## Kenapa dibuat

Saya ingin bisa membuat dan memperbaiki aplikasi Android hanya dengan HP. Kebanyakan alat build butuh laptop, dan menjalankan Gradle lewat Termux butuh banyak perintah manual. App Builder menyatukan semuanya: editor, pengelola toolchain, dan layar build yang menjelaskan apa yang sedang terjadi, termasuk saat build gagal.

## Informasi singkat

| | |
|---|---|
| Nama | App Builder |
| Package | `dev.appbuilder` |
| Versi | 0.1 |
| Status | Pengembangan awal. Jalan di satu perangkat, belum diuji luas |
| Platform | Android 8.0 (API 26) ke atas, ARM64 |
| Bahasa | Indonesia dan English |
| Lisensi | MIT |
| Pengembang | [s-fajar15](https://github.com/s-fajar15) |
| Repository | <https://github.com/s-fajar15/Appbuilder-android> |
| Unduh | [Halaman Releases](https://github.com/s-fajar15/Appbuilder-android/releases) |

## Fitur utama

- **Proyek:** buat proyek Android (Kotlin/Java, Compose/XML), Flutter, Dart, Python, Web, dan beberapa bahasa lain. Impor dan ekspor ZIP, impor folder, cari, dan filter.
- **Update dari ZIP:** timpa kode proyek dengan isi ZIP. Ada pratinjau file yang baru dan yang berubah, cadangan otomatis, dan tombol urungkan.
- **Editor:** pewarnaan sintaks banyak bahasa, banyak tab, cari dan ganti (regex), undo/redo, indentasi otomatis, zoom dua jari, word wrap, simpan otomatis, ekstensi dan tema editor.
- **Build:** Debug APK, Release APK, dan Release AAB. Layar build menampilkan persentase, langkah yang sedang jalan, waktu per langkah, memori Gradle, peringatan, dan log langsung yang bisa difilter.
- **Saat build gagal:** daftar error yang bisa diketuk untuk membuka file di barisnya, penjelasan penyebab, dan perbaikan satu ketukan untuk masalah yang umum.
- **Hasil build:** ikon aplikasi, ukuran, versi, waktu tiap tahap, lalu pasang, bagikan, atau simpan.
- **Signing:** buat kunci dengan `keytool`, impor `.jks`/`.p12`, dan cadangkan kunci.
- **SDK Manager:** semua Platform, Build-Tools, dan rilis Gradle. Daftarnya diambil dari sumber resmi.
- **Terminal:** memakai pustaka terminal Termux, dengan perintah `ab` untuk memasang JDK, Gradle, dan SDK.
- **Git dan GitHub:** init, clone, commit, branch, merge, push dan pull lewat HTTPS. Login GitHub dengan token, daftar repo, dan pull request.
- **Build lewat GitHub Actions:** alternatif kalau HP kurang kuat. Aplikasi membuat workflow, push, menunggu hasil, lalu mengunduh APK-nya.
- **Sinkron folder:** proyek yang diimpor dari folder tetap terhubung dengan folder asalnya.
- **Preview Compose:** membaca fungsi `@Preview` tanpa build penuh (hasilnya perkiraan).
- **Cadangan toolchain:** ekspor JDK, Gradle, SDK, dan cache ke satu ZIP supaya tidak perlu mengunduh ulang setelah pasang ulang.
- **Flutter dan Dart:** perlu HP yang sudah di-root.

## Tampilan

<p align="center">
  <img src="assets/screens/01-proyek.png" alt="Proyek" width="30%">
  <img src="assets/screens/02-build-berjalan.png" alt="Build berjalan" width="30%">
</p>
<p align="center">
  <img src="assets/screens/03-build-gagal.png" alt="Build gagal" width="30%">
  <img src="assets/screens/04-build-berhasil.png" alt="Build berhasil" width="30%">
</p>

## Teknologi

- Kotlin 2.1 dan Jetpack Compose (tanpa Material)
- Android Gradle Plugin 8.9.1, Gradle 8.11.1, compileSdk 36, minSdk 26
- JGit untuk Git, pustaka terminal Termux, XZ for Java
- Font Google Sans
- Tes unit JVM dengan JUnit 4

## Persyaratan

- Android **ARM64**, Android 8.0 atau lebih baru.
- Ruang penyimpanan beberapa GB untuk JDK, Gradle, SDK, dan cache.
- Internet untuk build pertama tiap proyek.
- **JDK versi Android (bionic).** JDK Linux desktop (glibc) tidak bisa jalan di Android, dan aplikasi akan menolaknya dengan pesan yang jelas.

JDK 21 untuk Android: <https://github.com/s-fajar15/OpenJDK-21/releases/tag/oepnjdk-21>

## Mulai cepat

1. Pasang APK App Builder, lalu buka **Pengaturan > Lingkungan build**.
2. Pasang **JDK** dan **Gradle**, lalu setujui lisensi Android SDK.
3. Buat proyek baru atau impor ZIP/folder.
4. Buka proyek dan ketuk **Build**.

Panduan lengkap ada di [docs/PANDUAN.md](docs/PANDUAN.md).

## Build dari source

Butuh JDK 17+ dan Android SDK 36.

```bash
gradle wrapper --gradle-version 8.11.1   # sekali saja
./gradlew assembleDebug
./gradlew test                            # tes unit
```

Hasil: `app/build/outputs/apk/debug/app-debug.apk`.

## Struktur kode

```
app/src/main/java/dev/appbuilder/
  MainActivity.kt     navigasi dan state utama
  Screens.kt          daftar proyek, pengaturan, navigasi bawah
  ProjectHub.kt       halaman satu proyek
  ProjectScreen.kt    editor dan hasil build
  BuildManager.kt     menjalankan Gradle, progres, notifikasi
  BuildScreens.kt     layar build, log, SDK
  BuildRunUi.kt       tampilan build yang sedang berjalan
  ZipUpdate.kt        update proyek dari ZIP
  Environment.kt      JDK, Gradle, SDK, unduhan
  Signing.kt          kunci rilis
  Templates.kt        template proyek baru
docs/                 panduan pemakaian
assets/               ikon dan gambar tampilan
```

## Keterbatasan

- **Target SDK 28.** Android 10 ke atas melarang menjalankan file dari penyimpanan aplikasi untuk target yang lebih baru, padahal toolchain harus dijalankan. Jadi aplikasi ini untuk sideload, bukan untuk Play Store, dan Android baru bisa menampilkan peringatan saat memasang.
- `aapt2` harus versi ARM64.
- Baru satu versi JDK yang bisa aktif.
- Persentase progres build adalah perkiraan karena Gradle tidak tahu total tugasnya.
- Release APK, AAB, signing, Git, GitHub Actions, sinkron folder, dan Flutter belum diuji luas di perangkat.

## Dokumentasi

- [Panduan pemakaian](docs/PANDUAN.md)
- [Changelog](CHANGELOG.md)
- [Pustaka pihak ketiga](THIRD_PARTY.md)

## Lisensi

MIT, lihat [LICENSE](LICENSE). Pustaka pihak ketiga punya lisensinya sendiri (JGit: EDL/BSD-3, SLF4J: MIT, Termux terminal: GPLv3). Periksa [THIRD_PARTY.md](THIRD_PARTY.md) sebelum membagikan APK.
