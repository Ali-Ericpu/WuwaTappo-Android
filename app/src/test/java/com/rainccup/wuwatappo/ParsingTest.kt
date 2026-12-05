package com.rainccup.wuwatappo

import com.rainccup.wuwatappo.core.network.ApiEnvelope
import com.rainccup.wuwatappo.core.network.MeDto
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class ParsingTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `me envelope parses`() {
        val text = """
            {"code":0,"data":{"id":3180,"nickname":"Raincup","total_click_count":12,
            "left_treasure_chest":1,"right_treasure_chest":0,"role_id":"101888148",
            "player_id":"101888148","server_id":"76402","room_no":""}}
        """.trimIndent()
        val envelope = json.decodeFromString<ApiEnvelope<MeDto>>(text)
        assertEquals(0, envelope.code)
        assertEquals(3180L, envelope.data?.id)
        assertEquals("Raincup", envelope.data?.nickname)
    }

    @Test
    fun `unknown fields are ignored`() {
        val text = """{"code":0,"extra":true,"data":{"id":1,"unknown_field":"x"}}"""
        val envelope = json.decodeFromString<ApiEnvelope<MeDto>>(text)
        assertEquals(1L, envelope.data?.id)
    }

    @Test
    fun `error envelope keeps code and message`() {
        val text = """{"code":10003,"message":"invalid token"}"""
        val envelope = json.decodeFromString<ApiEnvelope<MeDto>>(text)
        assertEquals(10003, envelope.code)
        assertEquals("invalid token", envelope.message)
    }
}
