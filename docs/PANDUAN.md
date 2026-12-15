# Panduan App Builder

## 1. Menyiapkan lingkungan build

Buka **Pengaturan > Lingkungan build** (atau kartu "Lingkungan build" di tab Build).

1. **JDK:** ketuk JDK lalu **Install**, atau **Import archive** untuk arsip sendiri. Pakai JDK versi Android (bionic), bukan JDK Linux desktop.
2. **Gradle:** ketuk **Install**. Versi lain diunduh otomatis sesuai `gradle-wrapper.properties` proyek.
3. **Lisensi:** buka *Android SDK license*, baca, lalu setujui.
4. Ketuk **Run diagnostics** untuk memeriksa JDK, Gradle, Platform, dan `aapt2` sekaligus.

Platform sesuai `compileSdk` proyek dipasang otomatis sebelum build.

Lewat terminal bisa juga: `ab help` menampilkan semua perintah pemasangan.

## 2. Membuat atau memasukkan proyek

Tombol **New project** di tab Proyek membuka satu lembar berisi:

- template baru (Android, Flutter, Dart, Python, Web, JavaScript, C, C++, Go, Rust, Shell, Lua, kosong),
- impor ZIP,
- impor folder,
- clone dari Git,
- jelajah penyimpanan.

Proyek bukan Android bisa dibuka langsung di folder asalnya tanpa salinan (butuh izin akses semua file).

## 3. Build

Buka proyek, lalu ketuk **Build**.

1. Pilih apa yang dibuat: Debug APK, Release APK, atau Release AAB.
2. Pilih tempatnya: **HP ini** atau **GitHub Actions**.

Selama build berjalan layar menampilkan:

- persentase dan perkiraan sisa waktu,
- lima langkah (Konfigurasi, Dependensi, Kotlin, Dex, Kemas) beserta durasinya,
- langkah dan tugas Gradle yang sedang jalan,
- waktu di langkah ini, memori Gradle, jumlah unduhan atau tugas, serta peringatan dan error,
- log langsung dengan filter Semua / Peringatan / Error.

Build bisa dijalankan di latar belakang. Notifikasi menampilkan progres dan tombol batal.

### Kalau build gagal

Layar hasil menunjukkan di mana build berhenti, jumlah error, dan daftar error. Ketuk error untuk membuka file di baris itu. Untuk masalah yang umum (versi Gradle kurang, lisensi belum disetujui, cache rusak, lint release crash di SDK baru) ada kartu dengan tombol perbaikan satu ketukan. Laporan error bisa disalin atau dibagikan, dan data pribadi dibersihkan dulu.

## 4. Update kode dari ZIP

Cocok kalau kamu mengedit kode di tempat lain (misalnya di laptop atau hasil unduhan dari GitHub) dan ingin memasukkannya ke proyek.

1. Buka proyek, ketuk tile **Update ZIP**, lalu pilih file ZIP.
2. Pratinjau menampilkan jumlah file **Baru**, **Berubah**, dan **Hanya di proyek**, lengkap dengan daftar filenya.
3. Ketuk **Timpa**. File yang sama di proyek diganti dengan isi ZIP.
4. Kalau hasilnya tidak sesuai, ketuk **Urungkan** pada pesan yang muncul.

Hal yang perlu diketahui:

- Folder pembungkus (misalnya `repo-main/` dari GitHub) dibuang otomatis.
- `build/`, `.gradle/`, `.git/`, `local.properties`, dan berkas `.appbuilder*` tidak disentuh.
- File yang ada di proyek tapi tidak ada di ZIP dibiarkan. Opsi *Hapus file yang tidak ada di ZIP* bersifat opsional dan mati secara bawaan.
- Sebelum menimpa, semua file yang akan diganti atau dihapus dicadangkan, jadi urungkan mengembalikan keadaan semula.
- Entri ZIP dengan path berbahaya (`../`) diabaikan.

## 5. Signing rilis

Di layar build pilih Release, lalu buat kunci baru atau impor `.jks`/`.p12`. Kunci diterapkan lewat skrip Gradle sementara, file proyek tidak diubah. Cadangkan kunci kamu: kalau hilang, APK tidak bisa diperbarui di atas versi lama.

## 6. Build lewat GitHub Actions

Pilih **GitHub Actions** di layar build. Aplikasi membuat `.github/workflows/appbuilder.yml`, melakukan commit dan push, menjalankan workflow, menampilkan progresnya, lalu mengunduh APK/AAB.

Syarat: login GitHub di Pengaturan (token dengan izin `repo` dan `workflow`) dan proyek sudah punya remote GitHub. Untuk build release, tambahkan secret repositori `AB_KEYSTORE_BASE64`, `AB_STORE_PASS`, `AB_KEY_ALIAS`, dan `AB_KEY_PASS`. Sheet "Penandatanganan release di GitHub" menyalinnya untukmu.

## 7. Sinkron folder

Proyek yang diimpor dari folder tetap terhubung. Menu proyek > **Sinkron folder** membawa file baru atau yang berubah dari folder asal, dan mengirim perubahanmu kembali. Kalau kedua sisi berubah, kamu memilih versi yang dipakai. File tidak pernah dihapus.

## 8. Cadangan toolchain

**Lingkungan build > Backup** mengekspor JDK, Gradle, platform, build-tools, dan pustaka yang sudah diunduh ke satu ZIP. Impor setelah memasang ulang aplikasi supaya tidak perlu mengunduh lagi.

## 9. Pemecahan masalah

| Gejala | Penyebab umum |
|---|---|
| `libz.so.1 not found` atau `libandroid-shmem.so not found` | Library bawaan JDK build Termux. Jalankan **Run diagnostics**. Paket hasil *Export package* membawa library ini sendiri. |
| *Minimum supported Gradle version is X* | Pilih **Pakai Gradle X dan build ulang**, atau perbarui `gradle-wrapper.properties`. |
| *licences have not been accepted* | Setujui lisensi lewat **Review SDK license**. |
| JDK ditolak ("glibc") | Itu JDK Linux desktop. Pakai build Android (bionic). |
| Error Room/KSP di `kspDebugKotlin` | Sudah ditangani aplikasi. Kirim log kalau masih muncul. |
| Build berhenti tanpa pesan | Android menghentikan aplikasi untuk menghemat baterai. Izinkan pengecualian penghemat baterai saat diminta. |
