package com.uaybalam.adventio.core.content

import com.uaybalam.adventio.core.config.TheaterSlot
import com.uaybalam.adventio.core.run.Difficulty
import kotlinx.serialization.Serializable

@Serializable
data class Story(
    val id: String,
    val genre: String,
    val difficulty: String = "NORMAL",
    val title: String,
    val logline: String,
    val setting: Setting,
    val gate: StoryGate? = null,
    val prelude: Prelude? = null,
    val props: List<PropRef> = emptyList(),
    val swingDuring: List<String> = emptyList(),
    val music: String? = null,
    val openingMusic: String? = null,
    val creature: StoryCreature? = null,
    val scenes: List<Scene>,
    val epilogue: Epilogue,
    val hidden: Boolean = false,
    val breach: StoryBreach? = null,
    val console: StoryConsole? = null,
) {
    val level: Difficulty? get() = Difficulty.entries.firstOrNull { it.name == difficulty }

    val breachScene: Int? get() = breach?.let { breach -> scenes.indexOfFirst { it.id == breach.after }.takeIf { it >= 0 } }

    val consoleScene: Int? get() = console?.let { console -> scenes.indexOfFirst { it.id == console.after }.takeIf { it >= 0 } }

    val hasTimedGame: Boolean get() = gate != null || breach != null || (console != null && level == Difficulty.HARD)

    fun scene(index: Int): Scene = scenes[index]

    fun option(optionId: String): Option? = scenes.firstNotNullOfOrNull { scene -> scene.options.firstOrNull { it.id == optionId } }

    fun minigame(index: Int): SceneMinigame? = scenes.getOrNull(index)?.minigame
}

@Serializable
data class Setting(val intro: String, val anchor: String, val video: String, val audio: String)

@Serializable
data class Prelude(val text: String, val video: String)

@Serializable
data class StoryGate(val kind: String, val offer: String, val outcome: String, val video: String, val offerVideo: String = "") {
    val game: MinigameKind? get() = MinigameKind.entries.firstOrNull { it.name == kind }
}

@Serializable
data class StoryBreach(val kind: String, val after: String, val offer: String, val offerVideo: String, val outcome: String, val video: String) {
    val game: MinigameKind? get() = MinigameKind.entries.firstOrNull { it.name == kind }
}

@Serializable
data class Scene(
    val id: String,
    val situation: String,
    val video: String,
    val hint: String,
    val minigame: SceneMinigame? = null,
    val options: List<Option>,
)

@Serializable
data class SceneMinigame(val kind: String, val win: String, val lose: String) {
    val game: MinigameKind? get() = MinigameKind.entries.firstOrNull { it.name == kind }
}

@Serializable
data class StoryConsole(
    val kind: String,
    val after: String,
    val offer: String,
    val offerVideo: String,
    val cut: String,
    val cutVideo: String,
    val win: String,
    val winVideo: String,
    val lose: String,
) {
    val game: MinigameKind? get() = MinigameKind.entries.firstOrNull { it.name == kind }
}

enum class MinigameKind {
    BALLISTA,

    GATE,

    BREACH,

    STOPWORD,
}

@Serializable
data class Option(
    val id: String,
    val text: String,
    val losing: Boolean,
    val outcome: String,
    val video: String,
)

@Serializable
data class Epilogue(val text: String, val video: String)

@Serializable
data class PropRef(val asset: String, val slot: String? = null, val yawDeg: Float = 0f, val room: RoomSpot? = null) {
    val theaterSlot: TheaterSlot? get() = TheaterSlot.entries.firstOrNull { it.name == slot }
}

@Serializable
data class RoomSpot(val x: Float, val z: Float, val yawDeg: Float = 0f)

@Serializable
data class StoryCreature(
    val model: String,
    val fallOn: List<String> = emptyList(),
    val breatheOn: List<String> = emptyList(),
    val arrives: String = ClipIds.INTRO,
)
