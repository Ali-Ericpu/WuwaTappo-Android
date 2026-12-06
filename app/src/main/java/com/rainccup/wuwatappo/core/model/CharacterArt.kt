package com.rainccup.wuwatappo.core.model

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
