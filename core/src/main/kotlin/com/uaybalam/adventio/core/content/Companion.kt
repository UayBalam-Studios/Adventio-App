package com.uaybalam.adventio.core.content

import kotlinx.serialization.Serializable

@Serializable
data class Companion(
    val id: String,
    val name: String,
    val title: String,
    val backstory: String,
    val personality: Personality,
    val equipment: Equipment,
    val presentation: String,
    val ability: Ability,
)

@Serializable
data class Personality(val tag: String, val line: String)

@Serializable
data class Equipment(val name: String)

@Serializable
data class Ability(
    val kind: String,
    val name: String,
    val rescueLine: String? = null,
) {
    val abilityKind: AbilityKind? get() = AbilityKind.parse(kind)
}

@Serializable
data class CompanionsFile(val version: Int = 1, val companions: List<com.uaybalam.adventio.core.content.Companion>)
