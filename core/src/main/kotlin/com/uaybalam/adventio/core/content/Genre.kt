package com.uaybalam.adventio.core.content

import kotlinx.serialization.Serializable

@Serializable
data class Genre(
    val id: String,
    val name: String,
    val tagline: String,
    val style: String,
    val accent: String,
    val order: Int,
    val hidden: Boolean = false,
)

@Serializable
data class GenresFile(val version: Int = 1, val genres: List<Genre>)
