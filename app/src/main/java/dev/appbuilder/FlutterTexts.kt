package dev.appbuilder

/** Indonesian translations for Flutter and Dart: Toolchain section, install messages, build labels. Merged into I18n.kt. */
object FlutterTexts {
    val exact: Map<String, String> = mapOf(
        // build
        "Stopping" to "Menghentikan", "Prepare" to "Persiapan", "Resolve packages" to "Mengambil paket", "Compile" to "Kompilasi",
        "Starting Flutter" to "Memulai Flutter", "Root access" to "Akses root", "Linux environment" to "Lingkungan Linux",
        "Flutter SDK" to "Flutter SDK", "Dart SDK" to "Dart SDK", "Pub packages" to "Paket Pub",
        // new project / import
        "Flutter builds the APK in a Linux environment on this phone (root needed). Set up Linux and a Flutter SDK in Toolchain first." to
            "Flutter membangun APK di lingkungan Linux pada HP ini (perlu root). Siapkan Linux dan Flutter SDK di Toolchain dulu.",
        "Dart runs in a Linux environment on this phone (root needed). Set up Linux and a Dart SDK in Toolchain first." to
            "Dart berjalan di lingkungan Linux pada HP ini (perlu root). Siapkan Linux dan Dart SDK di Toolchain dulu.",
        "Flutter builds the APK in a Linux environment on this phone (root needed). Set up Linux and a Flutter SDK in Toolchain." to
            "Flutter membangun APK di lingkungan Linux pada HP ini (perlu root). Siapkan Linux dan Flutter SDK di Toolchain.",
        "Dart runs in a Linux environment on this phone (root needed). Set up Linux and a Dart SDK in Toolchain." to
            "Dart berjalan di lingkungan Linux pada HP ini (perlu root). Siapkan Linux dan Dart SDK di Toolchain.",
        "Flutter project" to "Proyek Flutter", "Dart project" to "Proyek Dart",
        // toolchain section
        "Flutter and Dart" to "Flutter dan Dart", "arm64 · chroot" to "arm64 · chroot",
        "Ubuntu ARM64 · needs root" to "Ubuntu ARM64 · perlu root", "Ready" to "Siap", "Not installed" to "Belum dipasang",
        "Scanning…" to "Memindai…", "Install" to "Pasang", "Install in terminal" to "Pasang di terminal",
        "Open Linux terminal" to "Buka terminal Linux", "Stop mounts" to "Hentikan mount",
        "Flutter versions" to "Versi Flutter", "Dart versions" to "Versi Dart",
        "Flutter and Dart run inside this Ubuntu ARM64 filesystem, started with root (chroot)." to
            "Flutter dan Dart berjalan di dalam filesystem Ubuntu ARM64 ini, dimulai dengan root (chroot).",
        "Flutter and Dart are Linux programs. They run inside an Ubuntu ARM64 filesystem on your phone, started with root (chroot). Setting it up downloads about 400 MB." to
            "Flutter dan Dart adalah program Linux. Keduanya berjalan di dalam filesystem Ubuntu ARM64 di HP Anda, dimulai dengan root (chroot). Penyiapan mengunduh sekitar 400 MB.",
        "Remove the Linux environment?" to "Hapus lingkungan Linux?",
        "This deletes the Ubuntu filesystem. Flutter and Dart SDKs stay, but cannot run until Linux is installed again." to
            "Ini menghapus filesystem Ubuntu. SDK Flutter dan Dart tetap ada, tetapi tidak bisa jalan sampai Linux dipasang lagi.",
        "Use this version" to "Pakai versi ini", "Latest installed" to "Terbaru sudah dipasang",
        "Set up the Linux environment first" to "Siapkan lingkungan Linux dulu",
        "Offline: showing installed versions only." to "Offline: hanya menampilkan versi yang terpasang.",
        // install messages
        "Downloading the package list" to "Mengunduh daftar paket", "Verifying" to "Memverifikasi", "Extracting Linux" to "Mengekstrak Linux",
        "Installing packages" to "Memasang paket",
        "Root access is needed to set up the Linux environment" to "Akses root diperlukan untuk menyiapkan lingkungan Linux",
        "Root access is needed to remove the Linux environment" to "Akses root diperlukan untuk menghapus lingkungan Linux",
        "The Linux environment did not finish installing" to "Lingkungan Linux belum selesai dipasang",
        "Set up the Linux environment first (ab install linux)" to "Siapkan lingkungan Linux dulu (ab install linux)",
        "No ARM64 Ubuntu Base in the listing" to "Ubuntu Base ARM64 tidak ada di daftar",
        "Checksum mismatch" to "Checksum tidak cocok", "Invalid version" to "Versi tidak valid",
        // quick fixes
        "Root access was not granted" to "Akses root belum diberikan", "Flutter is not set up yet" to "Flutter belum disiapkan",
        "Allow root for App Builder in your root manager, then build again." to "Izinkan root untuk App Builder di aplikasi root Anda, lalu build lagi.",
        "Install the Linux environment and a Flutter SDK in Toolchain, then build again." to "Pasang lingkungan Linux dan Flutter SDK di Toolchain, lalu build lagi.",
        "Open Toolchain" to "Buka Toolchain", "Other APKs from this build" to "APK lain dari build ini",
        "Gradle's cache of converted libraries is damaged" to "Cache pustaka hasil konversi milik Gradle rusak",
        "Clear that cache and build again. The downloaded libraries are kept, so only a few minutes of conversion are repeated." to
            "Hapus cache itu lalu build lagi. Pustaka yang sudah diunduh tetap ada, jadi hanya konversi beberapa menit yang diulang.",
        "Clear the cache and build again" to "Hapus cache dan build lagi", "Cleared the cache of converted libraries" to "Cache pustaka hasil konversi dihapus",
        "This Flutter version cannot make a release build on the phone" to "Versi Flutter ini tidak bisa membuat build release di HP",
        "Build a debug APK instead, or install another Flutter version in Toolchain." to "Build APK debug saja, atau pasang versi Flutter lain di Toolchain.",
        "gen_snapshot for ARM64 Linux is missing in this Flutter version" to "gen_snapshot untuk Linux ARM64 tidak ada di versi Flutter ini",
        "The Pub packages do not fit together" to "Paket Pub tidak cocok satu sama lain",
        "Change the package versions in pubspec.yaml, or use a Flutter version that matches the SDK constraint." to
            "Ubah versi paket di pubspec.yaml, atau pakai versi Flutter yang sesuai batas SDK.",
    )

    val rules: List<Pair<Regex, String>> = listOf(
        Regex("^Flutter · Gradle (\\d+) MB$") to "Flutter · Gradle $1 MB",
        Regex("^Downloading (Flutter|Dart|Linux)(?: (.+?))? (\\d+)%$") to "Mengunduh $1 $2 $3%",
        Regex("^Downloading Linux (.+)$") to "Mengunduh Linux $1",
        Regex("^Downloading (Flutter|Dart) (.+)$") to "Mengunduh $1 $2",
        Regex("^Extracting Dart (.+)$") to "Mengekstrak Dart $1",
        Regex("^(Flutter|Dart) (.+) already installed$") to "$1 $2 sudah terpasang",
        Regex("^(Flutter|Dart) (.+) is not installed$") to "$1 $2 belum dipasang",
        Regex("^Preparing Flutter (.+) \\(first start downloads Dart and the Android tools\\)$") to "Menyiapkan Flutter $1 (start pertama mengunduh Dart dan alat Android)",
        Regex("^Flutter (.+) could not prepare its tools for ARM64 Linux \\(exit (\\d+)\\)\\. Try a newer version\\.$") to "Flutter $1 gagal menyiapkan alatnya untuk Linux ARM64 (kode $2). Coba versi lebih baru.",
        Regex("^Dart (.+) could not be installed$") to "Dart $1 gagal dipasang",
        Regex("^(.+) failed \\(exit (\\d+)\\)$") to "$1 gagal (kode $2)",
        Regex("^Checksum mismatch for (.+)$") to "Checksum $1 tidak cocok",
        Regex("^Could not delete (.+)$") to "Tidak bisa menghapus $1",
        Regex("^Install latest (.+)$") to "Pasang terbaru $1",
        Regex("^(Flutter|Dart) versions$") to "Versi $1",
        Regex("^Failed: (.+)$") to "Gagal: $1",
        Regex("^(\\d+) cache folders were modified$") to "$1 folder cache berubah",
    )
}
