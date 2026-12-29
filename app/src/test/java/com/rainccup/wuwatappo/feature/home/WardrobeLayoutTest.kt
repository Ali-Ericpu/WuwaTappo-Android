package com.rainccup.wuwatappo.feature.home

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WardrobeLayoutTest {

    @Test
    fun `landscape phone uses compact three pane layout`() {
        assertTrue(shouldUseCompactWardrobeLayout(width = 508.dp, height = 200.dp))
    }

    @Test
    fun `portrait phone keeps regular layout`() {
        assertFalse(shouldUseCompactWardrobeLayout(width = 285.dp, height = 660.dp))
    }

    @Test
    fun `tablet with enough height keeps regular wide layout`() {
        assertFalse(shouldUseCompactWardrobeLayout(width = 900.dp, height = 520.dp))
    }

    @Test
    fun `compact layout requires wide content`() {
        assertFalse(shouldUseCompactWardrobeLayout(width = 479.dp, height = 300.dp))
    }

    @Test
    fun `compact layout requires short content`() {
        assertTrue(shouldUseCompactWardrobeLayout(width = 480.dp, height = 479.dp))
        assertFalse(shouldUseCompactWardrobeLayout(width = 480.dp, height = 480.dp))
    }
}
