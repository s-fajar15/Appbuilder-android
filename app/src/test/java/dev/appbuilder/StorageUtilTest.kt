package dev.appbuilder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class StorageUtilTest {
    @Test fun formatsSizes() {
        assertEquals("0 B", StorageUtil.format(0)); assertEquals("12 KB", StorageUtil.format(12_345)); assertEquals("186 MB", StorageUtil.format(186_400_000))
        assertEquals("1.2 GB", StorageUtil.format(1_240_000_000)); assertEquals("999 KB", StorageUtil.format(999_999))
    }

    @Test fun sumsFilesAndIgnoresLinks() {
        val d = Files.createTempDirectory("st").toFile()
        File(d, "a").writeBytes(ByteArray(100)); File(d, "sub").mkdir(); File(d, "sub/b").writeBytes(ByteArray(50))
        val outside = Files.createTempDirectory("out").toFile(); File(outside, "big").writeBytes(ByteArray(10_000))
        Files.createSymbolicLink(File(d, "link").toPath(), outside.toPath())
        assertEquals(150L, StorageUtil.dirSize(d)); assertEquals(0L, StorageUtil.dirSize(File(d, "missing")))
    }

    @Test fun barWeightsKeepSmallPartsVisible() {
        val w = StorageUtil.weights(listOf(800, 2, 0))
        assertEquals(0f, w[2], 0f); assertTrue(w[1] >= 0.04f); assertTrue(w[0] > 0.9f)
        assertEquals(listOf(0f, 0f), StorageUtil.weights(listOf(0, 0)))
    }
}
