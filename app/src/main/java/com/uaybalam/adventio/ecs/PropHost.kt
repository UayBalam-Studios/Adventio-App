package com.uaybalam.adventio.ecs

import com.pico.spatial.core.container.SpatialViewContent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.uaybalam.adventio.core.props.PropPlacement

sealed interface PropHost {
    val logFields: Array<Pair<String, Any?>>

    fun add(
        holder: Entity,
        placement: PropPlacement,
    ): Boolean

    fun remove(holder: Entity)

    fun bounds(holder: Entity): Pair<Vector3, Vector3>

    class Window(private val content: SpatialViewContent) : PropHost {
        override val logFields: Array<Pair<String, Any?>> = emptyArray()

        override fun add(
            holder: Entity,
            placement: PropPlacement,
        ): Boolean {
            val transform = transformOf(holder)
            val p = placement.position
            transform.position = Vector3(p.x, p.y, p.z)
            transform.eulerAngles = EulerAngles(0f, placement.yawDeg, 0f)
            transform.scaleVector = Vector3(placement.scale, placement.scale, placement.scale)
            content.addEntity(holder)
            return true
        }

        override fun remove(holder: Entity) = content.removeEntity(holder)

        override fun bounds(holder: Entity): Pair<Vector3, Vector3> = holder.getVisualBounds(null).let { it.min to it.max }
    }

    class Room(private val root: Entity) : PropHost {
        override val logFields: Array<Pair<String, Any?>> = arrayOf("space" to "room")

        override fun add(
            holder: Entity,
            placement: PropPlacement,
        ): Boolean {
            val transform = transformOf(holder)
            val p = placement.position
            transform.position = root.convertPositionFrom(Vector3(p.x, p.y, p.z), null)
            transform.quaternion = root.convertRotationFrom(EulerAngles(0f, placement.yawDeg, 0f).toQuat(), null)
            transform.scaleVector = Vector3(placement.scale, placement.scale, placement.scale)
            return root.addChild(holder)
        }

        override fun remove(holder: Entity) {
            root.removeChild(holder)
        }

        override fun bounds(holder: Entity): Pair<Vector3, Vector3> =
            holder.getVisualBounds(null).let { root.convertPositionTo(it.min, null) to root.convertPositionTo(it.max, null) }
    }
}

private fun transformOf(entity: Entity): TransformComponent = entity.components.get<TransformComponent>() ?: TransformComponent().also { entity.components.set(it) }
