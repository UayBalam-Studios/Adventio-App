package com.uaybalam.adventio.core.nav

data class LobbySelection(
    val companionId: String? = null,
    val genreId: String? = null,
    val storyId: String? = null,
) {
    fun withCompanion(companionId: String): LobbySelection = copy(companionId = companionId)

    fun withGenre(genreId: String): LobbySelection = if (genreId == this.genreId) this else copy(genreId = genreId, storyId = null)

    fun withStory(storyId: String, genreId: String): LobbySelection = copy(genreId = genreId, storyId = storyId)

    fun beginEnabled(storyValid: Boolean = true): Boolean = companionId != null && genreId != null && storyId != null && storyValid
}
