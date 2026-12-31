package com.uaybalam.adventio.ecs

import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.resource.Material
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.ecs.resource.ShaderGraphMaterial
import com.pico.spatial.core.ecs.resource.UnlitMaterial

data class MaterialSlot(val entity: Entity, val index: Int, val material: Material) {
    fun put(replacement: Material) {
        requireNotNull(entity.components.get<ModelComponent>()).materials[index] = replacement
    }
}

object MaterialSlots {
    fun all(model: Entity): List<MaterialSlot> =
        descendants(model).flatMap { entity ->
            val materials = entity.components.get<ModelComponent>()?.materials ?: return@flatMap emptyList()
            (0 until materials.size).map { i -> MaterialSlot(entity, i, materials[i]) }
        }

    fun named(
        model: Entity,
        name: String,
    ): MaterialSlot? = all(model).firstOrNull { nameOf(it.material) == name }

    fun names(model: Entity): String = all(model).joinToString("|") { nameOf(it.material) }

    fun nameOf(material: Material): String =
        when (material) {
            is PhysicallyBasedMaterial -> material.getName()
            is ShaderGraphMaterial -> material.getName()
            is UnlitMaterial -> material.getName()
            else -> ""
        }

    fun descendants(entity: Entity): List<Entity> = listOf(entity) + entity.getChildren().flatMap { descendants(it) }
}
