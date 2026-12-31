package com.uaybalam.adventio.core.content

data class ContentBundle(
    val genres: List<Genre>,
    val companions: List<Companion>,
    val stories: List<Story>,
    val catalog: PropCatalog,
    val lobby: Lobby = Lobby(),
) {
    fun genre(id: String?): Genre? = genres.firstOrNull { it.id == id }

    fun companion(id: String?): Companion? = companions.firstOrNull { it.id == id }

    fun story(id: String?): Story? = stories.firstOrNull { it.id == id }

    fun storiesFor(genreId: String?): List<Story> = stories.filter { it.genre == genreId }

    fun shown(): ContentBundle {
        val genres = genres.filterNot { it.hidden }
        val genreIds = genres.map { it.id }.toSet()
        return copy(genres = genres, stories = stories.filter { !it.hidden && it.genre in genreIds })
    }
}
