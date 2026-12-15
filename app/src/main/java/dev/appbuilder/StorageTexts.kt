package dev.appbuilder

/** Indonesian translations for folders opened in place. Merged into I18n.kt. */
object StorageTexts {
    val exact: Map<String, String> = mapOf(
        StorageMsg.OPEN_FOLDER to "Buka folder",
        StorageMsg.ALLOW to "Izinkan akses ke semua file",
        StorageMsg.NEEDS_ACCESS to "Untuk mengedit file di tempat aslinya, App Builder perlu akses ke semua file. Aktifkan di layar berikutnya, lalu kembali.",
        StorageMsg.NO_PATH to "Folder ini tidak bisa dibuka di tempat. Folder akan diimpor sebagai salinan.",
        StorageMsg.OPENED_IN_PLACE to "Dibuka di tempat aslinya",
        StorageMsg.NEW_FOLDER to "Folder baru",
        StorageMsg.NEW_FOLDER_HERE to "Folder baru di sini",
        StorageMsg.FOLDER_NAME to "Nama folder",
        StorageMsg.REMOVE_TITLE to "Hapus dari daftar?",
        StorageMsg.REMOVE_BODY to "Folder dan isinya tetap ada di penyimpanan. Hanya pintasan di App Builder yang dihapus.",
        StorageMsg.REMOVE to "Hapus",
        StorageMsg.COPY_FOR_BUILD to "Proyek Android dan Flutter diimpor sebagai salinan dan disinkronkan dengan folder.",
        StorageMsg.BROWSE to "Jelajahi penyimpanan",
        StorageMsg.BROWSE_TITLE to "Jelajahi file",
        "OK" to "OK", "Show hidden files" to "Tampilkan file tersembunyi", "New" to "Baru",
        StorageMsg.OPEN_THIS_FOLDER to "Buka folder ini",
        StorageMsg.EMPTY_FOLDER to "Folder ini kosong.",
        StorageMsg.USE_IMPORT to "Ini proyek Android atau Flutter. Gunakan Import folder supaya tetap tersinkron.",
        StorageMsg.FILE_EXISTS to "File atau folder dengan nama ini sudah ada.",
        StorageMsg.SAVE_IN to "Simpan di",
        StorageMsg.IN_STORAGE to "Penyimpanan HP",
        StorageMsg.IN_APP to "App Builder",
        StorageMsg.CHANGE_FOLDER to "Ganti folder",
        StorageMsg.CANT_CREATE to "Tidak bisa membuat folder di sini.",
        StorageMsg.START to "Mulai",
        StorageMsg.OPEN_FROM_STORAGE to "Buka dari penyimpanan",
        StorageMsg.GLASS to "Efek kaca",
        StorageMsg.GLASS_HINT to "Bilah dan sheet transparan tipis. Matikan untuk tampilan solid.",
        StorageMsg.IN_PLACE to "Di tempat",
        StorageMsg.SECTION_EDITOR to "Editor",
        StorageMsg.SECTION_TOOLS to "Akun dan build",
        "Step" to "Langkah", "Live log" to "Log langsung", "View all" to "Lihat semua",
        StorageMsg.OPENED_COPY to "Dibuka sebagai salinan di App Builder. File aslinya tidak diubah.",
        StorageMsg.MISSING to "Folder ini sudah tidak ada di penyimpanan.",
    )

    val rules: List<Pair<Regex, String>> = emptyList()
}
