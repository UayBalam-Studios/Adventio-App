package com.uaybalam.adventio.core.book

import com.uaybalam.adventio.core.nav.LobbyRoute

enum class BookView(val order: Int) {
    COVER(-1),
    SETTINGS(0),
    GENRE(1),
    STORY(2),
    COMPANION(3),
    BLANK(4),
    AWAY(5),
    ;

    val isSpread: Boolean get() = this != COVER && this != AWAY

    companion object {
        fun forRoute(route: LobbyRoute): BookView =
            when (route) {
                LobbyRoute.TITLE, LobbyRoute.LICENSE_BLOCKED -> COVER
                LobbyRoute.GENRE -> GENRE
                LobbyRoute.STORY -> STORY
                LobbyRoute.COMPANION -> COMPANION
                LobbyRoute.SETTINGS -> SETTINGS
                LobbyRoute.RUN -> AWAY
            }

        fun parse(value: String): BookView? = entries.firstOrNull { it.name.equals(value.trim(), ignoreCase = true) }
    }
}

enum class BookPage {
    GUIDE_GENRE,
    GUIDE_STORY,
    GUIDE_COMPANION,
    GENRES,
    STORIES,
    COMPANIONS,
    SETTINGS_LEFT,
    SETTINGS_RIGHT,
    BLANK,
}

data class BookSpread(val left: BookPage, val right: BookPage) {
    companion object {
        fun of(view: BookView): BookSpread? =
            when (view) {
                BookView.GENRE -> BookSpread(BookPage.GUIDE_GENRE, BookPage.GENRES)
                BookView.STORY -> BookSpread(BookPage.GUIDE_STORY, BookPage.STORIES)
                BookView.COMPANION -> BookSpread(BookPage.GUIDE_COMPANION, BookPage.COMPANIONS)
                BookView.SETTINGS -> BookSpread(BookPage.SETTINGS_LEFT, BookPage.SETTINGS_RIGHT)
                BookView.BLANK -> BookSpread(BookPage.BLANK, BookPage.BLANK)
                BookView.COVER, BookView.AWAY -> null
            }
    }
}
