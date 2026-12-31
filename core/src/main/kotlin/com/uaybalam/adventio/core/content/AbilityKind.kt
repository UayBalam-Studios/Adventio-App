package com.uaybalam.adventio.core.content

enum class AbilityKind {
    REVEAL,
    GUARD,
    TIME,
    ;

    val rescues: Boolean get() = this == GUARD

    companion object {
        fun parse(value: String): AbilityKind? = entries.firstOrNull { it.name == value }
    }
}
