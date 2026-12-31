package com.uaybalam.adventio.core.progress

import com.uaybalam.adventio.core.config.RunConfig
import com.uaybalam.adventio.core.content.ContentBundle
import com.uaybalam.adventio.core.run.AbilityRules
import com.uaybalam.adventio.core.run.Difficulty
import com.uaybalam.adventio.core.run.RunSetup
import com.uaybalam.adventio.core.run.SceneStart
import kotlin.math.abs

data class RunSnapshot(
    val runId: String,
    val storyId: String,
    val companionId: String,
    val difficulty: Difficulty,
    val seed: Long,
    val runNumber: Int,
    val scene: Int,
    val chargesLeft: Int,
    val revealedScenes: Set<Int>,
    val rngDraws: Int,
    val savedAtEpochMs: Long,
) {
    val setup: RunSetup get() = RunSetup(runId, storyId, companionId, difficulty, seed, runNumber)

    val sceneStart: SceneStart get() = SceneStart(scene, chargesLeft, revealedScenes, rngDraws)

    companion object {
        fun of(setup: RunSetup, start: SceneStart, savedAtEpochMs: Long): RunSnapshot =
            RunSnapshot(
                runId = setup.runId,
                storyId = setup.storyId,
                companionId = setup.companionId,
                difficulty = setup.difficulty,
                seed = setup.seed,
                runNumber = setup.runNumber,
                scene = start.scene,
                chargesLeft = start.charges,
                revealedScenes = start.revealed,
                rngDraws = start.rngDraws,
                savedAtEpochMs = savedAtEpochMs,
            )
    }
}

object SnapshotPolicy {
    const val EXPIRED = "expired"
    const val STORY_MISSING = "story_missing"

    const val DIFFICULTY_CHANGED = "difficulty_changed"
    const val COMPANION_MISSING = "companion_missing"
    const val INVALID = "invalid"

    private const val MAX_DRAWS_PER_SCENE = 2

    fun check(snapshot: RunSnapshot, nowEpochMs: Long, bundle: ContentBundle): String? {
        if (abs(nowEpochMs - snapshot.savedAtEpochMs) > RunConfig.RESUME_MAX_AGE_MS) return EXPIRED
        val story = bundle.story(snapshot.storyId) ?: return STORY_MISSING
        if (story.level != snapshot.difficulty) return DIFFICULTY_CHANGED
        val companion = bundle.companion(snapshot.companionId) ?: return COMPANION_MISSING
        val kind = companion.ability.abilityKind ?: return INVALID
        val fits =
            snapshot.scene in story.scenes.indices &&
                snapshot.chargesLeft in 0..AbilityRules.charges(kind, snapshot.difficulty) &&
                snapshot.revealedScenes.all { it in 0 until snapshot.scene } &&
                snapshot.rngDraws in 0..MAX_DRAWS_PER_SCENE * snapshot.scene
        return if (fits) null else INVALID
    }
}
