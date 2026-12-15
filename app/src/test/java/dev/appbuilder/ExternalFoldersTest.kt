package dev.appbuilder

import org.junit.Assert.*
import org.junit.Test

class ExternalFoldersTest {
    @Test fun primaryPath() {
        assertEquals("/storage/emulated/0/Download/kynox", ExternalFolders.treeToPath("primary:Download/kynox"))
        assertEquals("/storage/emulated/0", ExternalFolders.treeToPath("primary:"))
        assertEquals("/storage/emulated/0/a", ExternalFolders.treeToPath("primary:a/"))
    }
    @Test fun sdCardPath() {
        assertEquals("/storage/1A2B-3C4D/code", ExternalFolders.treeToPath("1A2B-3C4D:code"))
    }
    @Test fun otherProvidersAreNotPaths() {
        assertNull(ExternalFolders.treeToPath("raw:/storage/emulated/0/Download"))
        assertNull(ExternalFolders.treeToPath("msf:1234"))
        assertNull(ExternalFolders.treeToPath("nocolon"))
        assertNull(ExternalFolders.treeToPath("primary:../etc"))
    }
    @Test fun folderNames() {
        assertTrue(ExternalFolders.validFolderName("src"))
        assertTrue(ExternalFolders.validFolderName(" my app "))
        assertFalse(ExternalFolders.validFolderName(""))
        assertFalse(ExternalFolders.validFolderName("a/b"))
        assertFalse(ExternalFolders.validFolderName(".."))
    }
    @Test fun registry() {
        val l = ExternalFolders.add(ExternalFolders.add(emptyList(), "/storage/emulated/0/a"), "/storage/emulated/0/a")
        assertEquals(1, l.size)
        assertEquals(l, ExternalFolders.parse(ExternalFolders.format(l)))
        assertEquals(emptyList<String>(), ExternalFolders.remove(l, "/storage/emulated/0/a"))
        assertEquals(listOf("/x"), ExternalFolders.parse("junk\n\n/x\n/x\n"))
    }
    @Test fun inside() {
        assertTrue(ExternalFolders.inside("/data/files/Projects/a", "/data/files/Projects"))
        assertFalse(ExternalFolders.inside("/data/files/Projects2/a", "/data/files/Projects"))
    }
    @Test fun buildProjectsNeedACopy() {
        assertTrue(ExternalFolders.needsCopy(listOf("settings.gradle.kts", "app"), null))
        assertTrue(ExternalFolders.needsCopy(listOf("MyApp/settings.gradle", "MyApp/app"), null))
        assertTrue(ExternalFolders.needsCopy(listOf("pubspec.yaml", "lib"), "name: a\ndependencies:\n  flutter:\n    sdk: flutter\n"))
        assertFalse(ExternalFolders.needsCopy(listOf("pubspec.yaml", "bin"), "name: a\ndependencies:\n  args: ^2.0.0\n"))
        assertFalse(ExternalFolders.needsCopy(listOf("main.py", "utils/helpers.py", "package.json"), null))
        assertFalse(ExternalFolders.needsCopy(listOf("a/b/settings.gradle"), null))
        assertFalse(ExternalFolders.needsCopy(emptyList(), null))
    }
    @Test fun storagePaths() {
        assertEquals("/storage/emulated/0/Projek/main.py", ExternalFolders.normalizeStoragePath("/storage/emulated/0/Projek/main.py"))
        assertEquals("/storage/emulated/0/Projek/main.py", ExternalFolders.normalizeStoragePath("/sdcard/Projek/main.py"))
        assertEquals("/storage/emulated/0/a.py", ExternalFolders.normalizeStoragePath("/mnt/user/0/primary/a.py"))
        assertEquals("/storage/emulated/0/a.py", ExternalFolders.normalizeStoragePath("/data/media/0/a.py"))
        assertEquals("/storage/emulated/0/a.py", ExternalFolders.normalizeStoragePath("/mnt/pass_through/0/emulated/0/a.py"))
        assertEquals("/storage/1A2B-3C4D/a.py", ExternalFolders.normalizeStoragePath("/storage/1A2B-3C4D/a.py"))
        assertNull(ExternalFolders.normalizeStoragePath("/data/data/dev.appbuilder/files/a.py"))
        assertNull(ExternalFolders.normalizeStoragePath("/sdcard/../etc/passwd"))
        assertNull(ExternalFolders.normalizeStoragePath("/sdcardx/a"))
    }
    @Test fun templatesInStorage() {
        assertTrue(ExternalFolders.canLiveInStorage("python"))
        assertTrue(ExternalFolders.canLiveInStorage("node"))
        assertTrue(ExternalFolders.canLiveInStorage("web"))
        assertFalse(ExternalFolders.canLiveInStorage("android"))
        assertFalse(ExternalFolders.canLiveInStorage("flutter"))
        assertFalse(ExternalFolders.canLiveInStorage("dart"))
        assertEquals("/storage/emulated/0/Projek", ExternalFolders.defaultParent())
    }
    @Test fun texts() {
        for (m in listOf(StorageMsg.OPEN_FOLDER, StorageMsg.ALLOW, StorageMsg.NEEDS_ACCESS, StorageMsg.NO_PATH, StorageMsg.OPENED_IN_PLACE, StorageMsg.NEW_FOLDER, StorageMsg.NEW_FOLDER_HERE, StorageMsg.FOLDER_NAME, StorageMsg.REMOVE_TITLE, StorageMsg.REMOVE_BODY, StorageMsg.REMOVE, StorageMsg.MISSING, StorageMsg.COPY_FOR_BUILD, StorageMsg.BROWSE, StorageMsg.BROWSE_TITLE, StorageMsg.OPEN_THIS_FOLDER, StorageMsg.EMPTY_FOLDER, StorageMsg.USE_IMPORT, StorageMsg.FILE_EXISTS, StorageMsg.SAVE_IN, StorageMsg.IN_STORAGE, StorageMsg.IN_APP, StorageMsg.CHANGE_FOLDER, StorageMsg.CANT_CREATE))
            assertTrue(m, StorageTexts.exact.containsKey(m))
    }
}
