package com.rainccup.wuwatappo

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCompatibilityTest {

    @Test
    fun `old session prompts after upgrading to 1_0_7`() {
        assertTrue(shouldShowUpdateCompatibilityNotice(null, 10700, true))
        assertTrue(shouldShowUpdateCompatibilityNotice(1011, 10700, true))
        assertTrue(shouldShowUpdateCompatibilityNotice(1011, 10701, true))
    }

    @Test
    fun `new session or repeated launch does not prompt`() {
        assertFalse(shouldShowUpdateCompatibilityNotice(null, 10700, false))
        assertFalse(shouldShowUpdateCompatibilityNotice(10700, 10700, true))
        assertFalse(shouldShowUpdateCompatibilityNotice(10700, 10701, true))
        assertFalse(shouldShowUpdateCompatibilityNotice(null, 10611, true))
    }
}
