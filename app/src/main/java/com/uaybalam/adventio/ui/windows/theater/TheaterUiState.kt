package com.uaybalam.adventio.ui.windows.theater

import com.uaybalam.adventio.core.config.ScreenSize
import com.uaybalam.adventio.core.config.SettingsConfig
import com.uaybalam.adventio.core.content.AbilityKind
import com.uaybalam.adventio.core.content.Companion
import com.uaybalam.adventio.core.content.Genre
import com.uaybalam.adventio.core.content.Story
import com.uaybalam.adventio.core.nav.LobbyNav
import com.uaybalam.adventio.core.nav.LobbySelection
import com.uaybalam.adventio.core.run.Difficulty
import com.uaybalam.adventio.core.run.RunUi
import com.uaybalam.adventio.core.theme.UiTheme

data class SettingsUi(
    val soundEffects: Boolean = true,
    val textScale: Float = SettingsConfig.DEFAULT_TEXT_SCALE,
    val reduceMotion: Boolean = false,
    val narration: Boolean = true,
    val music: Boolean = true,
    val screenSize: ScreenSize = ScreenSize.DEFAULT,
    val language: String = LANGUAGE_EN,
) {
    companion object {
        const val LANGUAGE_SYSTEM = "system"
        const val LANGUAGE_EN = "en"
        const val LANGUAGE_ZH = "zh-CN"
    }
}

data class ResumeUi(val storyTitle: String, val sceneNumber: Int)

enum class ContentStatus { LOADING, READY, FAILED }

data class GenreUi(val genre: Genre, val enabled: Boolean, val won: Int, val total: Int, val art: String? = null)

data class StoryCardUi(val story: Story, val thumbnail: String?, val won: Boolean)

data class SetupCatalog(
    val companions: List<Companion> = emptyList(),
    val genres: List<GenreUi> = emptyList(),
    val stories: List<StoryCardUi> = emptyList(),
    val storiesTotal: Int = 0,
    val companionArt: Map<String, String> = emptyMap(),
) {
    fun companion(id: String?): Companion? = companions.firstOrNull { it.id == id }

    fun genre(id: String?): Genre? = genres.firstOrNull { it.genre.id == id }?.genre

    fun story(id: String?): StoryCardUi? = stories.firstOrNull { it.story.id == id }

    fun storiesFor(genreId: String?): List<StoryCardUi> = stories.filter { it.story.genre == genreId }
}

data class StoryHeader(
    val runId: String,
    val storyId: String,
    val storyTitle: String,
    val genreId: String,
    val genreAccent: String?,
    val companionId: String,
    val companionName: String,
    val companionArt: String?,
    val abilityName: String,
    val abilityKind: AbilityKind,
    val difficulty: Difficulty,
)

data class PauseMenuUi(val restartArmed: Boolean = false, val exitArmed: Boolean = false)

data class StoryUi(
    val header: StoryHeader,
    val run: RunUi,
    val pauseMenu: PauseMenuUi = PauseMenuUi(),
)

data class TheaterUiState(
    val contentStatus: ContentStatus = ContentStatus.LOADING,
    val catalog: SetupCatalog = SetupCatalog(),
    val nav: LobbyNav = LobbyNav(),
    val selection: LobbySelection = LobbySelection(),
    val settings: SettingsUi = SettingsUi(),
    val resetArmed: Boolean = false,
    val story: StoryUi? = null,
    val storiesWon: Int = 0,
    val resume: ResumeUi? = null,
    val themeOverride: UiTheme? = null,
    val hoverCard: Int? = null,
    val bookMoving: Boolean = false,
)

fun TheaterUiState.uiTheme(): UiTheme = story?.let { themeOverride ?: UiTheme.forStory(it.header.genreId) } ?: UiTheme.LOBBY

enum class ResultAction { PLAY_AGAIN, TRY_AGAIN, CHANGE_COMPANION, CHANGE_STORY, LOBBY }

sealed interface TheaterEvent {
    data object Play : TheaterEvent

    data object RestoreRun : TheaterEvent

    data object OpenSettings : TheaterEvent

    data object Back : TheaterEvent

    data object PrimaryAction : TheaterEvent

    data class SelectCompanion(val companionId: String) : TheaterEvent

    data class SelectGenre(val genreId: String) : TheaterEvent

    data class SelectStory(val storyId: String) : TheaterEvent

    data object BeginStory : TheaterEvent

    data object ContinueRun : TheaterEvent

    data class ChooseOption(val optionId: String) : TheaterEvent

    data object StartMinigame : TheaterEvent

    data object UseAbility : TheaterEvent

    data object PauseRun : TheaterEvent

    data object ResumeRun : TheaterEvent

    data object RestartStory : TheaterEvent

    data object ExitStory : TheaterEvent

    data class Result(val action: ResultAction) : TheaterEvent

    data class SetSoundEffects(val on: Boolean) : TheaterEvent

    data class SetTextScale(val scale: Float) : TheaterEvent

    data class SetReduceMotion(val on: Boolean) : TheaterEvent

    data class SetNarration(val on: Boolean) : TheaterEvent

    data class SetMusic(val on: Boolean) : TheaterEvent

    data class SetScreenSize(val size: ScreenSize) : TheaterEvent

    data class SetLanguage(val tag: String) : TheaterEvent

    data object ResetProgress : TheaterEvent
}
