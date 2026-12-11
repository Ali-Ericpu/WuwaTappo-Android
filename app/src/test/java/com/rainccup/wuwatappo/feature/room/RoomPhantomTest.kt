package com.rainccup.wuwatappo.feature.room

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 怪盗模式计数边界：只统计房间内其他玩家的点击，避免回显自己的点击。
 */
class RoomPhantomTest {

    @Test
    fun `steals other players clicks inside a room`() {
        assertTrue(shouldStealClick(true, "room-1", userId = 200L, selfId = 100L))
    }

    @Test
    fun `does not steal when disabled`() {
        assertFalse(shouldStealClick(false, "room-1", userId = 200L, selfId = 100L))
    }

    @Test
    fun `does not steal own echoed click`() {
        assertFalse(shouldStealClick(true, "room-1", userId = 100L, selfId = 100L))
    }

    @Test
    fun `does not steal outside a room`() {
        assertFalse(shouldStealClick(true, "", userId = 200L, selfId = 100L))
    }

    @Test
    fun `ignores unknown user`() {
        assertFalse(shouldStealClick(true, "room-1", userId = 0L, selfId = 100L))
    }
}
