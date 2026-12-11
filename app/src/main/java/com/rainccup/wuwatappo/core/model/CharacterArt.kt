package com.rainccup.wuwatappo.core.model

/**
 * 角色立绘的一层素材及其相对偏移。
 *
 * offset 用于身体/头部图层在容器内对齐，myOffset 是桌面端导出时使用的偏移，
 * Android 端目前只消费 offset。
 */
data class ArtLayer(
    val url: String,
    val offsetX: Int = 0,
    val offsetY: Int = 0,
    val myOffsetX: Int = 0,
    val myOffsetY: Int = 0,
)

data class CharacterFrame(
    val body: ArtLayer?,
    val head: ArtLayer?,
)

data class CharacterArt(
    val frames: List<CharacterFrame>,
    val full: ArtLayer?,
)