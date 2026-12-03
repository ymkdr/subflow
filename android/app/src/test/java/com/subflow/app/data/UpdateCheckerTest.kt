package com.subflow.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UpdateCheckerTest {

    private val manifest = """
        {"versionName":"0.5.0","versionCode":9,"url":"https://example.com/app.apk","notes":"n"}
    """.trimIndent()

    @Test
    fun newerVersionIsReported() {
        val info = UpdateChecker.parseManifest(manifest, 7)
        assertEquals("0.5.0", info?.versionName)
        assertEquals(9, info?.versionCode)
    }

    @Test
    fun sameOrOlderVersionIsIgnored() {
        assertNull(UpdateChecker.parseManifest(manifest, 9))
        assertNull(UpdateChecker.parseManifest(manifest, 10))
    }

    @Test
    fun missingUrlIsIgnored() {
        assertNull(UpdateChecker.parseManifest("""{"versionCode":99}""", 7))
    }
}
