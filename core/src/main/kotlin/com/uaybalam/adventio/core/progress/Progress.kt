package com.uaybalam.adventio.core.progress

import com.uaybalam.adventio.core.log.Evt
import com.uaybalam.adventio.core.nav.LobbySelection
import com.uaybalam.adventio.core.run.Difficulty

data class StoryRecord(val best: Difficulty, val wins: Int, val firstAtEpochMs: Long)

data class LastPicks(
    val companionId: String? = null,
    val genreId: String? = null,
) {
    fun toSelection(companionIds: Set<String>, playableGenreIds: Set<String>): LobbySelection =
        LobbySelection(
            companionId = companionId?.takeIf { it in companionIds },
            genreId = genreId?.takeIf { it in playableGenreIds },
        )

    companion object {
        fun of(selection: LobbySelection): LastPicks = LastPicks(selection.companionId, selection.genreId)
    }
}

data class Progress(
    val runs: Int = 0,
    val wins: Int = 0,
    val losses: Int = 0,
    val completed: Map<String, StoryRecord> = emptyMap(),
    val last: LastPicks = LastPicks(),
) {
    fun wonCount(storyIds: Set<String>): Int = completed.keys.count { it in storyIds }
}

data class ProgressStep(val progress: Progress, val events: List<Evt> = emptyList())

object ProgressReducer {
    fun finished(
        progress: Progress,
        storyId: String,
        difficulty: Difficulty,
        won: Boolean,
        nowEpochMs: Long,
    ): ProgressStep {
        if (!won) return ProgressStep(progress.copy(runs = progress.runs + 1, losses = progress.losses + 1))
        val previous = progress.completed[storyId]
        val record =
            StoryRecord(
                best = if (previous == null || difficulty > previous.best) difficulty else previous.best,
                wins = (previous?.wins ?: 0) + 1,
                firstAtEpochMs = previous?.firstAtEpochMs ?: nowEpochMs,
            )
        val next =
            progress.copy(
                runs = progress.runs + 1,
                wins = progress.wins + 1,
                completed = progress.completed + (storyId to record),
            )
        val event = Evt("story_completed", "id" to storyId, "first" to (previous == null), "difficulty" to difficulty.name)
        return ProgressStep(next, listOf(event))
    }

    fun picked(progress: Progress, selection: LobbySelection): Progress = progress.copy(last = LastPicks.of(selection))

    fun reset(): Progress = Progress()
}
