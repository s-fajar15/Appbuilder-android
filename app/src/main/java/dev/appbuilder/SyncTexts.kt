package dev.appbuilder

/** Indonesian translations for the folder sync. Merged into I18n.kt. */
object SyncTexts {
    val exact: Map<String, String> = mapOf(
        SyncMsg.NOT_LINKED to "Proyek ini belum terhubung ke folder.",
        SyncMsg.LOST_ACCESS to "App Builder tidak bisa lagi membuka folder yang terhubung. Hubungkan lagi.",
        SyncMsg.NOTHING to "Semuanya sudah sama.",
        SyncMsg.DONE to "Tersinkron dengan folder",
        SyncMsg.LINKED to "Terhubung ke folder",
        SyncMsg.UNLINKED to "Hubungan dihapus. File tetap di tempatnya.",
        SyncMsg.CHECKING to "Memeriksa folder",
        SyncMsg.READ_ONLY to "Folder tidak bisa ditulis. Hanya perubahan dari folder yang bisa diambil.",
        "Folder sync" to "Sinkron folder", "Syncing" to "Menyinkronkan", "Sync now" to "Sinkronkan sekarang",
        "This project is a copy. Link it to a folder to bring in files you add there, and to send your changes back." to
            "Proyek ini adalah salinan. Hubungkan ke folder untuk membawa masuk file yang Anda tambah di sana, dan mengirim perubahan Anda kembali.",
        "Choose the folder" to "Pilih folder", "Choose another folder" to "Pilih folder lain", "Remove the link" to "Hapus hubungan",
        "Use the folder's version" to "Pakai versi folder", "Keep the project's version" to "Pertahankan versi proyek",
        "From folder" to "Dari folder", "To folder" to "Ke folder", "Both changed" to "Keduanya berubah",
    )

    val rules: List<Pair<Regex, String>> = listOf(
        Regex("^(\\d+) from the folder$") to "$1 dari folder",
        Regex("^(\\d+) to the folder$") to "$1 ke folder",
        Regex("^(\\d+) in both$") to "$1 di keduanya",
        Regex("^Could not copy (.+?)( \\(\\+\\d+\\))?$") to "Gagal menyalin $1$2",
    )
}
