package ai.lime.mobile.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelDownloadManagerTest {
    @Test
    fun acceptsExactly64HexCharacters() {
        assertTrue(ModelDownloadManager.isValidSha256("a".repeat(64)))
        assertTrue(ModelDownloadManager.isValidSha256("0123456789abcdef".repeat(4)))
    }

    @Test
    fun rejectsMalformedHashes() {
        assertFalse(ModelDownloadManager.isValidSha256(""))
        assertFalse(ModelDownloadManager.isValidSha256("a".repeat(63)))
        assertFalse(ModelDownloadManager.isValidSha256("g".repeat(64)))
        assertFalse(ModelDownloadManager.isValidSha256("a".repeat(65)))
    }
}
