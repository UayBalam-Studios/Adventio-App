package com.uaybalam.adventio.core.room

import com.uaybalam.adventio.core.config.RoomMeshConfigCore
import com.uaybalam.adventio.core.props.Vec3

enum class RoomMeshMode { OCCLUDE, WIRE, OFF }

enum class RoomMeshLabels {
    FURNITURE,
    NO_FLOOR,
    ALL,
    ;

    fun keeps(label: String): Boolean =
        when (this) {
            FURNITURE -> label in RoomMeshConfigCore.FURNITURE_LABELS
            NO_FLOOR -> label != RoomMeshConfigCore.FLOOR_LABEL
            ALL -> true
        }
}

data class MeshBounds(val center: Vec3, val halfExtent: Vec3)

class MeshSplit(val kept: IntArray, val rest: IntArray) {
    val keptTriangles: Int get() = kept.size / 3
    val restTriangles: Int get() = rest.size / 3
}

object RoomMeshFilter {
    fun split(
        vertexCount: Int,
        indices: List<Int>,
        labels: List<String>,
        wanted: RoomMeshLabels,
    ): MeshSplit? {
        if (indices.size % TRIANGLE != 0) return null
        if (indices.any { it < 0 || it >= vertexCount }) return null
        if (labels.size != vertexCount) {
            val all = indices.toIntArray()
            return if (labels.isNotEmpty() && labels.all(wanted::keeps)) MeshSplit(all, IntArray(0)) else MeshSplit(IntArray(0), all)
        }
        val byName = HashMap<String, Boolean>()
        val keeps = BooleanArray(vertexCount) { byName.getOrPut(labels[it]) { wanted.keeps(labels[it]) } }
        val kept = IntArray(indices.size)
        val rest = IntArray(indices.size)
        var k = 0
        var r = 0
        var t = 0
        while (t < indices.size) {
            val a = indices[t]
            val b = indices[t + 1]
            val c = indices[t + 2]
            val votes = (if (keeps[a]) 1 else 0) + (if (keeps[b]) 1 else 0) + (if (keeps[c]) 1 else 0)
            if (votes >= RoomMeshConfigCore.KEEP_VOTES) {
                kept[k++] = a
                kept[k++] = b
                kept[k++] = c
            } else {
                rest[r++] = a
                rest[r++] = b
                rest[r++] = c
            }
            t += TRIANGLE
        }
        return MeshSplit(kept.copyOf(k), rest.copyOf(r))
    }

    fun bounds(
        xyz: FloatArray,
        indices: IntArray,
    ): MeshBounds? {
        if (indices.isEmpty()) return null
        val min = FloatArray(AXES) { Float.POSITIVE_INFINITY }
        val max = FloatArray(AXES) { Float.NEGATIVE_INFINITY }
        for (i in indices) {
            for (k in 0 until AXES) {
                val v = xyz[i * AXES + k]
                if (v < min[k]) min[k] = v
                if (v > max[k]) max[k] = v
            }
        }
        fun mid(k: Int) = (min[k] + max[k]) / 2
        fun half(k: Int) = (max[k] - min[k]) / 2
        return MeshBounds(Vec3(mid(0), mid(1), mid(2)), Vec3(half(0), half(1), half(2)))
    }

    fun labelCounts(labels: List<String>): String =
        labels.groupingBy { it }.eachCount().entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(RoomMeshConfigCore.LOG_LABELS)
            .joinToString("|") { "${it.key}:${it.value}" }

    private const val TRIANGLE = 3
    private const val AXES = 3
}

class RoomMeshBudget(private val max: Int = RoomMeshConfigCore.MAX_TRIANGLES) {
    private val counts = HashMap<String, Int>()

    val total: Int get() = counts.values.sum()

    val anchors: Int get() = counts.size

    fun fits(
        anchor: String,
        triangles: Int,
    ): Boolean = total - (counts[anchor] ?: 0) + triangles <= max

    fun set(
        anchor: String,
        triangles: Int,
    ) {
        counts[anchor] = triangles
    }

    fun remove(anchor: String) {
        counts.remove(anchor)
    }

    fun clear() = counts.clear()
}
