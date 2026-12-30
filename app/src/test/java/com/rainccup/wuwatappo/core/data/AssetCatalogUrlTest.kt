package com.rainccup.wuwatappo.core.data

import org.junit.Assert.assertEquals
import org.junit.Test

class AssetCatalogUrlTest {

    @Test
    fun `relative asset path uses official resource host`() {
        assertEquals(
            "https://mc-wuwatappo.kurogames-global.com/character/foo.png?v=1",
            resolveCatalogAssetUrl("character/foo.png?v=1"),
        )
    }

    @Test
    fun `staging cdn url is rewritten to official resource host`() {
        assertEquals(
            "https://mc-wuwatappo.kurogames-global.com/character/foo.png?v=1",
            resolveCatalogAssetUrl(
                "https://kurowuwabuddy2602.test.modiarts.com/character/foo.png?v=1",
            ),
        )
    }

    @Test
    fun `absolute oss url is kept unchanged`() {
        val url = "https://kuro-wuwa-buddy-2602-cn.cn-shenzhen.oss.aliyuncs.com/character/foo.png"
        assertEquals(url, resolveCatalogAssetUrl(url))
    }
}
