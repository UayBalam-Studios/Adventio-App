package com.uaybalam.adventio.core.content

import kotlinx.serialization.Serializable

@Serializable
data class Lobby(val version: Int = 1, val props: List<PropRef> = emptyList())
