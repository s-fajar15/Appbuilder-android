# Changelog

Semua perubahan penting pada App Builder dicatat di sini.
Formatnya mengikuti [Keep a Changelog](https://keepachangelog.com/id-ID/1.1.0/) dan versinya mengikuti [Semantic Versioning](https://semver.org/lang/id/).

## [Belum dirilis]

### Ditambahkan
- **Update dari ZIP.** Tile baru "Update ZIP" di halaman proyek. File di dalam ZIP menimpa file proyek, dengan pratinjau file baru, berubah, dan hanya di proyek. Cadangan dibuat otomatis dan ada tombol Urungkan. Folder pembungkus dibuang otomatis, dan opsi menghapus file yang tidak ada di ZIP tersedia (mati secara bawaan).
- Estimasi sisa waktu, jumlah unduhan atau tugas, dan filter log (Semua, Peringatan, Error) di layar build yang sedang berjalan.

### Diubah
- **Tampilan baru.** Mode gelap dengan aksen lime dan sudut lebih bulat.
  - Navigasi bawah berupa dock melayang; tab aktif berwarna lime dan menampilkan labelnya.
  - Daftar proyek memakai kartu lime besar untuk proyek yang sedang dibangun atau terakhir dibuka, dan grid dua kolom untuk proyek lainnya.
  - Build berjalan menampilkan persentase besar, lima segmen langkah, kartu langkah saat ini, dan empat tile angka (waktu di langkah ini, memori Gradle, unduhan atau tugas, peringatan dan error).
  - Build gagal dan berhasil memakai judul besar dan tile ringkasan. Layar hasil menampilkan ukuran, waktu, dan peringatan.
  - Kartu build di tab Build mengikuti gaya yang sama.

## [0.1.0] - 2026-10-20

Rilis pertama.

### Ditambahkan

**Proyek dan editor**
- Buat proyek Android (Kotlin/Java, Compose/XML), impor dan ekspor ZIP, cari, filter, hapus.
- Proyek bukan Android: Python, Web, JavaScript, C, C++, Go, Rust, Shell, Lua, dan kosong. Proyek Web dibuka di pratinjau dalam aplikasi.
- Impor dari folder, buka folder di tempatnya (tanpa salinan), dan jelajah penyimpanan.
- Sinkron folder untuk proyek yang diimpor dari folder: file baru atau berubah disalin dua arah, tidak pernah menghapus, dan jika kedua sisi berubah pengguna memilih versinya.
- Editor dengan pewarnaan sintaks banyak bahasa, nomor baris, indentasi otomatis, tutup kurung otomatis, undo/redo, cari dan ganti (regex), pindah ke baris, zoom dua jari, word wrap, tombol Tab, garis indent, dan simpan otomatis.
- Banyak tab file, pohon file sebagai panel samping, pencarian teks di semua file, dan penanda perubahan Git di gutter.
- Ekstensi editor: lima tema, pewarna pasangan kurung, penanda TODO, pembersih spasi akhir, alat JSON dan teks, serta paket snippet. Ada juga palet perintah.
- Buka file dari WhatsApp, Telegram, atau file manager lewat "Buka dengan" dan Bagikan.
- Compose Preview: membaca `@Preview` dari kode tanpa build penuh.
- Konfigurasi proyek (nama, application ID, versi, SDK, Kotlin, Gradle) dan pengelola dependensi dengan daftar library populer.

**Build**
- Debug APK, Release APK, dan Release AAB di perangkat ARM64 lewat Gradle yang berjalan di dalam aplikasi.
- Layar build dengan langkah, timer, memori Gradle, dan log langsung. Error bisa diketuk untuk membuka file di barisnya. Tersedia riwayat build, 30 log terakhir, dan pemulihan setelah aplikasi terhenti.
- Build tetap berjalan di latar belakang dengan notifikasi progres dan tombol batal.
- Build lewat GitHub Actions untuk proyek Android dan Flutter.
- Pemilihan versi Gradle otomatis dari pengaturan pengguna, `gradle-wrapper.properties`, atau kebutuhan Android Gradle Plugin.
- Pemeriksaan sebelum build, memori Gradle otomatis, kartu diagnosis dengan perbaikan satu ketukan, dan laporan error yang datanya dibersihkan dulu.
- Hasil build menampilkan ikon asli aplikasi; pasang, bagikan, atau simpan ke penyimpanan. APK yang dipecah per CPU dipilih sesuai HP.
- Signing: buat kunci, impor `.jks`/`.p12`, cadangkan dan hapus.

**Toolchain**
- Android SDK Manager: semua Platform, Build-Tools, dan rilis Gradle stabil, diambil dari sumber resmi. Platform sesuai `compileSdk` dipasang otomatis.
- JDK dari rilis GitHub, arsip, atau repositori Termux (17, 21, 25). Pemasangan berjalan di latar belakang.
- Diagnostik yang benar-benar menjalankan `java`, `gradle`, dan `aapt2`.
- Cadangan toolchain: ekspor dan impor JDK, Gradle, SDK, dan cache dalam satu ZIP.
- Terminal berbasis pustaka terminal Termux dengan banyak sesi, tombol ekstra, pengaturan tampilan, dan perintah `ab` untuk memasang komponen.

**Git dan GitHub**
- Git lewat HTTPS: init, clone, status, stage, commit, riwayat, diff, branch, merge, remote, fetch, pull, push, dan editor `.gitignore`.
- GitHub: login dengan token (disimpan terenkripsi), daftar repositori, clone, buat repositori, pull request, dan status workflow.

**Flutter dan Dart**
- Template Flutter dan Dart, deteksi `pubspec.yaml`, pengelola versi SDK, dan build `flutter build apk`. Perlu HP yang di-root.

**Antarmuka**
- Navigasi tiga tab (Proyek, Build, Pengaturan), halaman proyek dengan semua alat, dan tema terang, gelap, atau ikut sistem.
- Bahasa Indonesia dan English.
- Ikon aplikasi: huruf A dengan blok kursor terminal.

### Diperbaiki
- Crash saat build gagal terlalu cepat.
- `libz.so.1` dan `libandroid-shmem.so` tidak ditemukan pada JDK dari Termux.
- Gradle gagal memulai daemon karena izin `jspawnhelper`.
- Error Room/KSP karena `sqlite-jdbc` salah mendeteksi Android.
- Versi Gradle yang diminta proyek diabaikan.
- Build berhasil tapi APK tidak ditemukan pada proyek yang memecah APK per CPU.
- "Immutable workspace contents have been modified": ada tombol hapus cache lalu build lagi.
- Release lint crash dengan SDK 37.1 (`NumberFormatException`). Lint release dimatikan di aplikasi dan proyek baru; APK yang dihasilkan sama.
- Daftar SDK memahami versi dengan bagian minor (android-37.0, 37.1).
- Tombol Berhenti bekerja saat Gradle masih mengunduh.
- Hapus proyek dari daftar.
- File yang dibuka dari WhatsApp atau Telegram sekarang benar-benar terbuka di editor.
- Pesan kegagalan impor folder menampilkan alasan sebenarnya.

### Keamanan
- JDK Linux desktop (glibc) ditolak sebelum dipasang, dan JDK yang sedang berfungsi tidak pernah tertimpa.
- Lisensi Android SDK hanya disetujui lewat tindakan pengguna.

### Diketahui
- Target SDK 28, jadi tidak untuk Play Store.
- Release APK, AAB, signing, Git, GitHub Actions, sinkron folder, dan Flutter belum diuji luas.
- Baru diuji di satu perangkat ARM64.

[Belum dirilis]: https://github.com/s-fajar15/Appbuilder-android/compare/v0.1.0...HEAD
[0.1.0]: https://github.com/s-fajar15/Appbuilder-android/releases/tag/v0.1.0
