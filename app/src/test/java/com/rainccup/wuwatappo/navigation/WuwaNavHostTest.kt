package com.rainccup.wuwatappo.navigation

import org.junit.Assert.assertEquals
import org.junit.Test

class WuwaNavHostTest {

    @Test
    fun `portrait login opens home`() {
        assertEquals(
            Route.Home,
            defaultRightRouteAfterSessionChange(loggedIn = true, isWide = false),
        )
    }

    @Test
    fun `wide login keeps bag as the right pane`() {
        assertEquals(
            Route.Bag,
            defaultRightRouteAfterSessionChange(loggedIn = true, isWide = true),
        )
    }

    @Test
    fun `logged out session keeps the bag fallback`() {
        assertEquals(
            Route.Bag,
            defaultRightRouteAfterSessionChange(loggedIn = false, isWide = false),
        )
        assertEquals(
            Route.Bag,
            defaultRightRouteAfterSessionChange(loggedIn = false, isWide = true),
        )
    }
}
