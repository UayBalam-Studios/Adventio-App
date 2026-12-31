package com.uaybalam.adventio.ecs

import com.uaybalam.adventio.config.TheaterConfig
import com.uaybalam.adventio.core.config.TheaterConfigCore
import com.uaybalam.adventio.core.config.TheaterLayout
import com.uaybalam.adventio.core.content.PropCatalog
import com.uaybalam.adventio.core.content.PropRef
import com.uaybalam.adventio.core.props.PropConstraints
import com.uaybalam.adventio.core.props.PropPlacement
import com.uaybalam.adventio.core.props.PropPlanner

sealed interface PropLayout {
    fun plan(
        props: List<PropRef>,
        catalog: PropCatalog,
    ): List<PropPlacement>

    val box: DepthBox?

    val appearEach: Boolean

    val logFields: Array<Pair<String, Any?>>

    data class DepthBox(val depthM: Float, val constraints: PropConstraints)

    class Window(
        private val metersPerDp: Float,
        private val layout: TheaterLayout,
    ) : PropLayout {
        private val constraints = PropConstraints(TheaterConfig.FRONT_ALLOWED, TheaterConfig.BEHIND_ALLOWED)

        override fun plan(
            props: List<PropRef>,
            catalog: PropCatalog,
        ): List<PropPlacement> = PropPlanner.plan(props, catalog, constraints, metersPerDp, TheaterConfig.SCALE, layout)

        override val box = DepthBox(TheaterConfigCore.WINDOW_DEPTH_DP * metersPerDp, constraints)

        override val appearEach = false

        override val logFields: Array<Pair<String, Any?>> =
            arrayOf("front_allowed" to TheaterConfig.FRONT_ALLOWED, "behind_allowed" to TheaterConfig.BEHIND_ALLOWED, "screen" to layout.size.name)
    }

    class Room(
        private val placements: List<PropPlacement>,
        override val logFields: Array<Pair<String, Any?>>,
    ) : PropLayout {
        override fun plan(
            props: List<PropRef>,
            catalog: PropCatalog,
        ): List<PropPlacement> = placements

        override val box: DepthBox? = null

        override val appearEach = true
    }
}
