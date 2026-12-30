package com.starcommunications.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {
    @Test
    fun parsesVersionFile() {
        val parsed = UpdateChecker.parse(
            """{"version":"0.1.2","versionCode":3,"downloadPage":"https://example.test/download"}""",
        )
        assertEquals(UpdateChecker.LatestBuild("0.1.2", 3), parsed)
    }

    @Test
    fun rejectsMissingOrInvalidFields() {
        assertNull(UpdateChecker.parse("""{"version":"0.1.2"}"""))
        assertNull(UpdateChecker.parse("""{"versionCode":3}"""))
        assertNull(UpdateChecker.parse("""{"version":"","versionCode":3}"""))
        assertNull(UpdateChecker.parse("""{"version":"0.1.2","versionCode":0}"""))
        assertNull(UpdateChecker.parse("not json"))
    }

    @Test
    fun comparesByVersionCode() {
        val latest = UpdateChecker.LatestBuild("0.1.2", 3)
        assertTrue(UpdateChecker.isNewer(latest, 2))
        assertFalse(UpdateChecker.isNewer(latest, 3))
        assertFalse(UpdateChecker.isNewer(latest, 4))
    }
}
