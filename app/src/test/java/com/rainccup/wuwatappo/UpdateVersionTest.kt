package com.rainccup.wuwatappo

import com.rainccup.wuwatappo.core.update.isNewerVersion
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateVersionTest {
    @Test
    fun `newer numeric versions are detected`() {
        assertTrue(isNewerVersion("1.0.7", "1.0.6.6"))
        assertTrue(isNewerVersion("v1.0.6.10", "1.0.6.9"))
        assertTrue(isNewerVersion("1.0.6.7", "1.0.6.6"))
        assertTrue(isNewerVersion("1.0.6.6.fix1", "1.0.6.6"))
        assertTrue(isNewerVersion("1.0.6.6.fix2", "1.0.6.6.fix1"))
    }

    @Test
    fun `same or older versions are not newer`() {
        assertFalse(isNewerVersion("1.0.6.6", "1.0.6.6"))
        assertFalse(isNewerVersion("1.0.6", "1.0.6.0"))
        assertFalse(isNewerVersion("1.0.6.5", "1.0.6.6"))
        assertFalse(isNewerVersion("1.0.6.6", "1.0.6.6.fix1"))
    }
}