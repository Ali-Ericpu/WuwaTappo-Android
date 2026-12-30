package com.rainccup.wuwatappo

import com.rainccup.wuwatappo.core.data.resolveCharacterNameFromDict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NameResolutionTest {

    private val dictionary = mapOf(
        "1209" to "莫宁",
        "role_1209_1007.png" to "呢绒梦",
        "1102" to "散华",
        "role_1102_1007.png" to "叱妖诰",
    )

    @Test
    fun `epic character full name wins over base role name`() {
        assertEquals("呢绒梦", resolveCharacterNameFromDict(dictionary, "role_1209_1007.png", "1209"))
        assertEquals("呢绒梦", resolveCharacterNameFromDict(dictionary, "role_1209_1007", "1209"))
        assertEquals("叱妖诰", resolveCharacterNameFromDict(dictionary, "role_1102_1007.png"))
    }

    @Test
    fun `normal asset falls back to role id or regex role`() {
        assertEquals("莫宁", resolveCharacterNameFromDict(dictionary, "role_1209_1001.png", "1209"))
        assertEquals("莫宁", resolveCharacterNameFromDict(dictionary, "role_1209_1001.png"))
        assertEquals("莫宁", resolveCharacterNameFromDict(dictionary, "unknown.png", "1209"))
    }

    @Test
    fun `unknown character has no name`() {
        assertNull(resolveCharacterNameFromDict(dictionary, "role_9999_1007.png", "9999"))
        assertNull(resolveCharacterNameFromDict(dictionary, "", null))
    }
}
