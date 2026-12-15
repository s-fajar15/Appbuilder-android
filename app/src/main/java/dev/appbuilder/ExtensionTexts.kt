package dev.appbuilder

/** Indonesian translations for the extensions screens. Merged into I18n.kt. */
object ExtensionTexts {
    val exact: Map<String, String> = mapOf(
        ExtMsg.TITLE to "Ekstensi",
        ExtMsg.SEARCH_HINT to "Cari ekstensi",
        ExtMsg.BROWSE to "Jelajahi",
        ExtMsg.INSTALL to "Pasang",
        ExtMsg.UNINSTALL to "Copot",
        ExtMsg.NOTE to "Ekstensi bawaan bekerja tanpa internet. Ekstensi marketplace (VSIX) belum didukung.",
        ExtMsg.NONE_INSTALLED to "Belum ada ekstensi terpasang. Buka Jelajahi untuk menambah.",
        ExtMsg.NO_MATCH to "Tidak ada ekstensi yang cocok.",
        ExtMsg.EXPLORER to "Penjelajah",
        ExtMsg.SEARCH_FILES to "Cari di semua file",
        ExtMsg.NO_RESULTS to "Tidak ada hasil.",
        ExtMsg.SEARCHING to "Mencari...",
        ExtMsg.PALETTE to "Palet perintah",
        ExtMsg.PALETTE_HINT to "Ketik perintah",
        ExtMsg.NO_COMMANDS to "Tidak ada perintah yang cocok.",
        ExtMsg.DONE to "Selesai",
        ExtMsg.BAD_JSON to "Ini bukan JSON yang valid.",
        ExtMsg.NEEDS_SELECTION to "Pilih teks dulu.",
        ExtMsg.NO_COMMENT to "Bahasa ini tidak punya komentar satu baris.",
        ExtMsg.SNIPPET to "Snippet",
        ExtMsg.ACTIVE_THEME to "Tema aktif",
        ExtMsg.DEFAULT_THEME to "App Builder (bawaan)",
        "Tool" to "Alat", "Snippets" to "Snippet",
        "Calm dark colours with soft blue and orange for code." to "Warna gelap yang tenang dengan biru dan oranye lembut untuk kode.",
        "The classic warm dark theme with pink keywords and yellow strings." to "Tema gelap hangat klasik dengan keyword merah muda dan string kuning.",
        "Dark purple theme with high contrast." to "Tema ungu gelap dengan kontras tinggi.",
        "Low-glare teal theme made for long sessions." to "Tema teal tidak silau untuk sesi panjang.",
        "A bright theme for reading code outdoors." to "Tema terang untuk membaca kode di luar ruangan.",
        "Colours matching brackets by depth so nesting is easy to follow." to "Mewarnai kurung berpasangan menurut kedalaman supaya mudah diikuti.",
        "Highlights TODO, FIXME, NOTE and HACK inside comments." to "Menyorot TODO, FIXME, NOTE dan HACK di dalam komentar.",
        "Removes spaces at the end of lines when a file is saved." to "Menghapus spasi di akhir baris saat file disimpan.",
        "Makes every saved file end with one new line." to "Membuat setiap file tersimpan diakhiri satu baris baru.",
        "Adds Format JSON and Minify JSON to the command palette." to "Menambah Format JSON dan Minify JSON ke palet perintah.",
        "Sort lines, remove duplicate lines, change case and duplicate a line." to "Urutkan baris, hapus baris ganda, ubah huruf besar kecil, dan gandakan baris.",
        "Ready-made def, class, loop, try and main blocks." to "Blok def, class, loop, try dan main yang siap pakai.",
        "Ready-made function, arrow, fetch, loop and class blocks for JS and TS." to "Blok function, arrow, fetch, loop dan class siap pakai untuk JS dan TS.",
        "A page skeleton, link, script and form blocks." to "Kerangka halaman, link, script dan form.",
        // palette commands
        "Word wrap" to "Bungkus baris", "No log yet." to "Belum ada log.",
        "Format JSON" to "Format JSON", "Minify JSON" to "Padatkan JSON",
        "Sort lines" to "Urutkan baris", "Remove duplicate lines" to "Hapus baris ganda", "Uppercase selection" to "Huruf besar pada pilihan",
        "Lowercase selection" to "Huruf kecil pada pilihan", "Duplicate line" to "Gandakan baris", "Toggle line comment" to "Aktif/nonaktifkan komentar baris",
        
        "Extensions: Browse" to "Ekstensi: Jelajahi", "Go to file" to "Buka file",
    )

    val rules: List<Pair<Regex, String>> = emptyList()
}
