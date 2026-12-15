package dev.appbuilder

/** Indonesian translations for builds on GitHub Actions. Merged into I18n.kt. */
object ActionsTexts {
    val exact: Map<String, String> = mapOf(
        ActionsMsg.SIGN_IN to "Masuk ke GitHub di Pengaturan untuk build dengan GitHub Actions.",
        ActionsMsg.NO_REPO to "Proyek ini belum ada di GitHub. Publikasikan dulu (menu proyek > Git, atau Pengaturan > GitHub).",
        ActionsMsg.NOT_GITHUB to "Remote proyek ini bukan repositori GitHub.",
        ActionsMsg.DETACHED to "Pindah ke sebuah branch dulu. GitHub Actions membangun satu branch.",
        ActionsMsg.UPLOADING to "Mengunggah proyek",
        ActionsMsg.COMMITTING to "Menyimpan perubahan dalam commit",
        ActionsMsg.WAITING_RUNNER to "Menunggu runner GitHub",
        ActionsMsg.STARTING to "Memulai di GitHub",
        ActionsMsg.DOWNLOADING to "Mengunduh aplikasi",
        ActionsMsg.NO_RUN to "GitHub tidak memulai build. Buka tab Actions di repositori untuk melihat sebabnya.",
        ActionsMsg.NO_ARTIFACT to "Build selesai tetapi tidak menghasilkan file aplikasi.",
        ActionsMsg.EXPIRED to "File aplikasi di GitHub sudah kedaluwarsa. Build lagi.",
        ActionsMsg.BAD_ZIP to "File aplikasi yang diunduh tidak bisa dibuka.",
        ActionsMsg.SECRETS_HINT to "Build release memerlukan secret repositori ini: AB_KEYSTORE_BASE64, AB_STORE_PASS, AB_KEY_ALIAS, AB_KEY_PASS.",
        ActionsMsg.NO_DISPATCH to "GitHub belum bisa menjalankan workflow ini. Push file workflow ke branch default repositori, lalu coba lagi.",
        ActionsMsg.WORKFLOW_ADDED to "File workflow App Builder ditambahkan",
        GhMsg.NO_WORKFLOW to "GitHub belum mengenal workflow ini. Push .github/workflows/appbuilder.yml ke branch default, lalu coba lagi.",
        GhMsg.NO_DISPATCH to "Workflow ini tidak bisa dijalankan manual. Perlu pemicu workflow_dispatch.",
        GhMsg.DOWNLOAD_FAILED to "Tidak bisa mengunduh file dari GitHub",
        // screens
        "This phone" to "HP ini", "GitHub Actions" to "GitHub Actions", "Release signing on GitHub" to "Penandatanganan release di GitHub",
        "Your changes are committed and pushed, the app is built on GitHub, then downloaded here." to "Perubahan Anda di-commit dan di-push, aplikasi dibangun di GitHub, lalu diunduh ke sini.",
        "Create or import a signing key first, then copy it here." to "Buat atau impor kunci signing dulu, lalu salin dari sini.",
        "Copy keystore (AB_KEYSTORE_BASE64)" to "Salin keystore (AB_KEYSTORE_BASE64)",
        "Copy password (AB_STORE_PASS, AB_KEY_PASS)" to "Salin password (AB_STORE_PASS, AB_KEY_PASS)",
        "Copy key alias (AB_KEY_ALIAS)" to "Salin alias kunci (AB_KEY_ALIAS)",
        "Open the repository secrets page" to "Buka halaman secret repositori", "Copied" to "Tersalin",
        "Could not read the signing key" to "Kunci signing tidak bisa dibaca",
        "Upload" to "Unggah", "Queue" to "Antrean", "Set up" to "Persiapan", "Download" to "Unduh",
        // quick fix
        "The release signing key is missing on GitHub" to "Kunci signing release belum ada di GitHub",
        "Add the four secrets in the repository settings (Build > Release signing on GitHub helps), then build again." to
            "Tambahkan keempat secret di pengaturan repositori (Build > Penandatanganan release di GitHub membantu), lalu build lagi.",
    )

    val rules: List<Pair<Regex, String>> = listOf(
        Regex("^GitHub is taking longer than (\\d+) minutes\\. The build keeps running on GitHub\\.$") to "GitHub memakan waktu lebih dari $1 menit. Build tetap berjalan di GitHub.",
        Regex("^Building (.+) of (.+) on GitHub$") to "Membangun $1 dari $2 di GitHub",
        Regex("^GitHub run #(\\d+)$") to "Run GitHub #$1",
        Regex("^(Uploading|Counting|Compressing|Writing|Resolving) (.+?)\\s*(\\d+)%$") to "$1 $2 $3%",
    )
}
