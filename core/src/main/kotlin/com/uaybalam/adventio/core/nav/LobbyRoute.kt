package com.uaybalam.adventio.core.nav

enum class LobbyRoute {
    TITLE,
    GENRE,
    STORY,
    COMPANION,
    SETTINGS,
    RUN,
    LICENSE_BLOCKED,
    ;

    companion object {
        fun parse(value: String): LobbyRoute? = entries.firstOrNull { it.name.equals(value.trim(), ignoreCase = true) }
    }
}
