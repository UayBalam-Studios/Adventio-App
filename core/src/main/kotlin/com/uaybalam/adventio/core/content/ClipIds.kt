package com.uaybalam.adventio.core.content

object ClipIds {
    const val INTRO = "intro"

    const val GATE_OFFER = "gate-offer"

    const val GATE = "gate"

    const val BREACH_OFFER = "breach-offer"

    const val BREACH = "breach"

    const val CONSOLE_OFFER = "console-offer"
    const val CONSOLE_CUT = "console-cut"
    const val CONSOLE_WIN = "console-win"
    const val PRELUDE = "prelude"
    const val EPILOGUE = "epilogue"

    fun storyClip(storyId: String, name: String): String = "$storyId/$name"

    fun story(story: Story): List<String> {
        val names =
            listOf(INTRO) + (if (story.gate != null) listOf(GATE_OFFER, GATE) else emptyList()) + listOfNotNull(story.prelude?.let { PRELUDE }) +
                story.scenes.map { it.id } + story.scenes.flatMap { scene -> scene.options.map { it.id } } +
                (if (story.breach != null) listOf(BREACH_OFFER, BREACH) else emptyList()) +
                (if (story.console != null) listOf(CONSOLE_OFFER, CONSOLE_CUT, CONSOLE_WIN) else emptyList()) + EPILOGUE
        return names.map { storyClip(story.id, it) }
    }
}
