package dev.jotnar.skald.data.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatesTest {
    @Test fun comparesNumberByNumber() {
        assertTrue(Updates.isNewer("0.10.0", "0.9.1"))
        assertTrue(Updates.isNewer("0.4.1", "0.4"))
        assertFalse(Updates.isNewer("0.4.1", "0.4.1"))
        assertFalse(Updates.isNewer("0.4.0", "0.4.1"))
        assertFalse(Updates.isNewer("nightly", "0.4.1"))
        assertFalse(Updates.isNewer("", "0.4.1"))
    }

    @Test fun onlyFinalReleasesWithAVersionTag() {
        assertEquals("0.5.0", Updates.latestVersion("""{"tag_name":"v0.5.0","draft":false,"prerelease":false}"""))
        assertNull(Updates.latestVersion("""{"tag_name":"v0.5.0","prerelease":true}"""))
        assertNull(Updates.latestVersion("""{"tag_name":"v0.5.0/../../x"}"""))
        assertNull(Updates.latestVersion("""{"message":"Not Found"}"""))
    }
}
