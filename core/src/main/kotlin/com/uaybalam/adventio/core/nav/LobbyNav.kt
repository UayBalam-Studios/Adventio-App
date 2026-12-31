package com.uaybalam.adventio.core.nav

import com.uaybalam.adventio.core.nav.LobbyRoute.COMPANION
import com.uaybalam.adventio.core.nav.LobbyRoute.GENRE
import com.uaybalam.adventio.core.nav.LobbyRoute.LICENSE_BLOCKED
import com.uaybalam.adventio.core.nav.LobbyRoute.RUN
import com.uaybalam.adventio.core.nav.LobbyRoute.STORY
import com.uaybalam.adventio.core.nav.LobbyRoute.TITLE

data class LobbyNav(val stack: List<LobbyRoute> = listOf(TITLE)) {
    init {
        require(stack.isNotEmpty()) { "the back stack is never empty" }
    }

    val current: LobbyRoute get() = stack.last()

    fun push(route: LobbyRoute): LobbyNav = if (route == current) this else LobbyNav(stack + route)

    fun pop(): LobbyNav =
        if (stack.size == 1 || current == TITLE || current == LICENSE_BLOCKED) this else LobbyNav(stack.dropLast(1))

    fun resetTo(route: LobbyRoute): LobbyNav = LobbyNav(listOf(route))

    fun advance(): LobbyNav {
        val index = SETUP_ORDER.indexOf(current)
        return if (index in 1 until SETUP_ORDER.lastIndex) push(SETUP_ORDER[index + 1]) else this
    }

    fun runStarted(): LobbyNav = LobbyNav(listOf(RUN))

    fun runEnded(target: LobbyRoute): LobbyNav {
        val index = SETUP_ORDER.indexOf(target)
        require(index >= 0) { "runEnded target must be a setup route: $target" }
        return LobbyNav(SETUP_ORDER.take(index + 1))
    }

    companion object {
        val SETUP_ORDER = listOf(TITLE, GENRE, STORY, COMPANION)
    }
}
