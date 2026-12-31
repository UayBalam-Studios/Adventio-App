package com.uaybalam.adventio.core.content

import kotlinx.serialization.Serializable

@Serializable
data class PropCatalog(val version: Int = 1, val props: List<PropAsset>) {
    fun asset(id: String): PropAsset? = props.firstOrNull { it.id == id }
}

@Serializable
data class PropAsset(
    val id: String,
    val heightDp: Float,
    val halfWidthFrac: Float,
    val file: String,
    val ph: String? = null,
    val swing: PropSwing? = null,
    val effect: String? = null,
    val display: String? = null,
)

@Serializable
data class PropSwing(val part: String, val degrees: Float, val periodS: Float)
