package com.uaybalam.adventio.core.theme

import com.uaybalam.adventio.core.config.TheaterConfigCore

enum class UiTheme(val genreId: String?, val screenCornerDp: Float) {
    LOBBY(null, TheaterConfigCore.VIDEO_CORNER_DP),
    FANTASY("FANTASY", TheaterConfigCore.FANTASY_SCREEN_CORNER_DP),
    SCIFI("SCIFI", TheaterConfigCore.SCIFI_SCREEN_CORNER_DP),
    ACTION("ACTION", TheaterConfigCore.ACTION_SCREEN_CORNER_DP),
    ;

    companion object {
        fun forStory(genreId: String?): UiTheme = entries.firstOrNull { it.genreId != null && it.genreId == genreId } ?: LOBBY

        fun isFallback(genreId: String?): Boolean = genreId != null && forStory(genreId) == LOBBY
    }
}
