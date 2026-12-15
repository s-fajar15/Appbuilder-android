package dev.appbuilder

import org.junit.Assert.assertEquals
import org.junit.Test

class SdkLevelsTest {
    @Test fun minorVersionsCountAsTheirApiLevel() {
        assertEquals(37, SdkLevels.major("37.1"))
        assertEquals(36, SdkLevels.major("36"))
        assertEquals(null, SdkLevels.major("x"))
    }

    @Test fun picksThePlainIdThenTheNewestMinor() {
        assertEquals("37", SdkLevels.pick(37, listOf("36", "37", "37.1")))
        assertEquals("37.1", SdkLevels.pick(37, listOf("36.1", "37.0", "37.1")))
        assertEquals("37.0", SdkLevels.pick(37, listOf("36", "37.0")))
        assertEquals(null, SdkLevels.pick(38, listOf("36", "37.0")))
    }
}
