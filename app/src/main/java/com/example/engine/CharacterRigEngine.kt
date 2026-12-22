package com.example.engine

import com.example.data.AnimationFrame
import com.example.data.CharacterPart
import com.example.data.CharacterPose
import com.example.data.CharacterRig
import com.example.data.PartPoseTransform
import com.example.data.RigValidationResult
import com.example.data.StrokePoint
import com.example.data.VectorStroke
import java.util.UUID
import kotlin.math.cos
import kotlin.math.sin

/**
 * Deterministic 2D character rigging and Create Part engine.
 * Supports arbitrary user-defined hierarchies, pivot updates without moving
 * source artwork, hierarchical parent->child transform propagation, and rig validation.
 */
object CharacterRigEngine {

    data class WorldTransform(
        val matrix: FloatArray // 2D affine [a, b, c, d, tx, ty]
    ) {
        fun apply(x: Float, y: Float): StrokePoint {
            return StrokePoint(
                x = matrix[0] * x + matrix[2] * y + matrix[4],
                y = matrix[1] * x + matrix[3] * y + matrix[5]
            )
        }

        fun transformVector(vx: Float, vy: Float): StrokePoint {
            return StrokePoint(
                x = matrix[0] * vx + matrix[2] * vy,
                y = matrix[1] * vx + matrix[3] * vy
            )
        }

        companion object {
            fun identity(): WorldTransform = WorldTransform(floatArrayOf(1f, 0f, 0f, 1f, 0f, 0f))

            fun multiply(parent: WorldTransform, local: WorldTransform): WorldTransform {
                val p = parent.matrix
                val l = local.matrix
                return WorldTransform(
                    floatArrayOf(
                        p[0] * l[0] + p[2] * l[1],
                        p[1] * l[0] + p[3] * l[1],
                        p[0] * l[2] + p[2] * l[3],
                        p[1] * l[2] + p[3] * l[3],
                        p[0] * l[4] + p[2] * l[5] + p[4],
                        p[1] * l[4] + p[3] * l[5] + p[5]
                    )
                )
            }

            fun aroundPivot(
                pivotX: Float,
                pivotY: Float,
                tx: PartPoseTransform
            ): WorldTransform {
                val rad = Math.toRadians(tx.rotationDeg.toDouble())
                val cosA = cos(rad).toFloat()
                val sinA = sin(rad).toFloat()
                val sx = tx.scaleX * if (tx.flipX) -1f else 1f
                val sy = tx.scaleY

                // M = T(pivot + d) * R * S * T(-pivot)
                val a = cosA * sx
                val b = sinA * sx
                val c = -sinA * sy
                val d = cosA * sy
                val e = (pivotX + tx.dx) - (a * pivotX + c * pivotY)
                val f = (pivotY + tx.dy) - (b * pivotX + d * pivotY)
                return WorldTransform(floatArrayOf(a, b, c, d, e, f))
            }
        }
    }

    fun createPartFromSelection(
        rig: CharacterRig,
        name: String,
        strokes: List<VectorStroke>,
        selectedStrokeIds: List<String>,
        parentPartId: String? = null,
        layerIndex: Int = 1,
        pivotOverride: StrokePoint? = null
    ): CharacterRig {
        val cleanName = name.trim().ifBlank { "Part ${rig.parts.size + 1}" }.take(60)
        val matchedStrokes = strokes.filter { it.id in selectedStrokeIds }
        require(matchedStrokes.isNotEmpty()) { "Select at least one stroke to create a part." }

        val allPts = matchedStrokes.flatMap { it.points }
        val minX = allPts.minOf { it.x }
        val maxX = allPts.maxOf { it.x }
        val minY = allPts.minOf { it.y }
        val maxY = allPts.maxOf { it.y }
        val pivot = pivotOverride ?: StrokePoint((minX + maxX) * 0.5f, (minY + maxY) * 0.5f)
        val validParent = parentPartId?.takeIf { pid -> rig.parts.any { it.id == pid } }

        val partId = "part_${UUID.randomUUID().toString().take(8)}"
        val newPart = CharacterPart(
            id = partId,
            characterId = rig.id,
            name = cleanName,
            parentPartId = validParent,
            strokeIds = matchedStrokes.map { it.id },
            pivotX = pivot.x.coerceIn(0f, 1f),
            pivotY = pivot.y.coerceIn(0f, 1f),
            attachX = pivot.x.coerceIn(0f, 1f),
            attachY = pivot.y.coerceIn(0f, 1f),
            layerIndex = layerIndex,
            zOrder = (rig.parts.maxOfOrNull { it.zOrder } ?: -1) + 1
        )

        // Ensure no stroke belongs to two parts simultaneously (keeps rig clean)
        val cleanedExisting = rig.parts.map { existing ->
            existing.copy(strokeIds = existing.strokeIds.filterNot { it in selectedStrokeIds })
        }
        return rig.copy(
            rootPartId = rig.rootPartId ?: partId,
            parts = cleanedExisting + newPart
        )
    }

    fun renamePart(rig: CharacterRig, partId: String, newName: String): CharacterRig {
        val clean = newName.trim().take(60)
        require(clean.isNotEmpty()) { "Part name cannot be empty." }
        return rig.copy(parts = rig.parts.map { if (it.id == partId) it.copy(name = clean) else it })
    }

    fun duplicatePart(rig: CharacterRig, partId: String): CharacterRig {
        val src = rig.findPart(partId) ?: return rig
        val copy = src.copy(
            id = "part_${UUID.randomUUID().toString().take(8)}",
            name = "${src.name} Copy",
            strokeIds = emptyList(), // Independent rig node ready for new strokes
            zOrder = (rig.parts.maxOfOrNull { it.zOrder } ?: 0) + 1
        )
        return rig.copy(parts = rig.parts + copy)
    }

    fun deletePartSafely(rig: CharacterRig, partId: String): CharacterRig {
        val target = rig.findPart(partId) ?: return rig
        // Re-parent orphaned children to target's parent so hierarchy never breaks
        val remaining = rig.parts
            .filterNot { it.id == partId }
            .map { part ->
                if (part.parentPartId == partId) part.copy(parentPartId = target.parentPartId) else part
            }
        val nextRoot = if (rig.rootPartId == partId) {
            remaining.firstOrNull { it.parentPartId == null }?.id ?: remaining.firstOrNull()?.id
        } else rig.rootPartId
        return rig.copy(rootPartId = nextRoot, parts = remaining)
    }

    fun updatePivot(rig: CharacterRig, partId: String, pivotX: Float, pivotY: Float): CharacterRig {
        return rig.copy(
            parts = rig.parts.map {
                if (it.id == partId) {
                    it.copy(pivotX = pivotX.coerceIn(0f, 1f), pivotY = pivotY.coerceIn(0f, 1f))
                } else it
            }
        )
    }

    fun reattachPart(rig: CharacterRig, partId: String, newParentId: String?): CharacterRig {
        if (partId == newParentId) return rig
        if (newParentId != null && isDescendant(rig, candidateId = newParentId, ancestorId = partId)) {
            return rig // Prevent cycle
        }
        val validParent = newParentId?.takeIf { pid -> rig.parts.any { it.id == pid } }
        return rig.copy(
            parts = rig.parts.map { if (it.id == partId) it.copy(parentPartId = validParent) else it }
        )
    }

    fun detachPart(rig: CharacterRig, partId: String): CharacterRig = reattachPart(rig, partId, null)

    fun toggleVisibility(rig: CharacterRig, partId: String): CharacterRig =
        rig.copy(parts = rig.parts.map { if (it.id == partId) it.copy(visible = !it.visible) else it })

    fun toggleLock(rig: CharacterRig, partId: String): CharacterRig =
        rig.copy(parts = rig.parts.map { if (it.id == partId) it.copy(locked = !it.locked) else it })

    fun reorderPart(rig: CharacterRig, partId: String, delta: Int): CharacterRig {
        val sorted = rig.parts.sortedBy { it.zOrder }.toMutableList()
        val idx = sorted.indexOfFirst { it.id == partId }
        if (idx == -1) return rig
        val next = (idx + delta).coerceIn(0, sorted.lastIndex)
        if (idx == next) return rig
        val item = sorted.removeAt(idx)
        sorted.add(next, item)
        return rig.copy(parts = sorted.mapIndexed { i, p -> p.copy(zOrder = i) })
    }

    fun savePose(rig: CharacterRig, name: String, transforms: Map<String, PartPoseTransform>): CharacterRig {
        val pose = CharacterPose(
            name = name.trim().ifBlank { "Pose ${rig.poses.size + 1}" },
            partTransforms = transforms
        )
        return rig.copy(poses = rig.poses + pose)
    }

    fun isDescendant(rig: CharacterRig, candidateId: String, ancestorId: String): Boolean {
        var current = rig.findPart(candidateId)?.parentPartId
        val visited = mutableSetOf<String>()
        while (current != null && visited.add(current)) {
            if (current == ancestorId) return true
            current = rig.findPart(current)?.parentPartId
        }
        return false
    }

    /**
     * Computes hierarchical world affine transform for every part in the rig.
     * Parent rotation/translation/scale cleanly propagates to all attached children.
     */
    fun computeWorldTransforms(
        rig: CharacterRig,
        poseOverrides: Map<String, PartPoseTransform>
    ): Map<String, WorldTransform> {
        val byId = rig.parts.associateBy { it.id }
        val byName = rig.parts.associateBy { it.name.lowercase() }
        val memo = mutableMapOf<String, WorldTransform>()
        val visiting = mutableSetOf<String>()

        fun resolve(part: CharacterPart): WorldTransform {
            memo[part.id]?.let { return it }
            if (!visiting.add(part.id)) return WorldTransform.identity()

            val localPose = poseOverrides[part.id]
                ?: poseOverrides[part.name]
                ?: poseOverrides[part.name.lowercase()]
                ?: byName[part.name.lowercase()]?.let { poseOverrides[it.name] }
                ?: part.localTransform

            val localMatrix = WorldTransform.aroundPivot(part.pivotX, part.pivotY, localPose)
            val parent = part.parentPartId?.let { byId[it] }
            val world = if (parent != null) {
                WorldTransform.multiply(resolve(parent), localMatrix)
            } else {
                localMatrix
            }

            visiting.remove(part.id)
            memo[part.id] = world
            return world
        }

        rig.parts.forEach { resolve(it) }
        return memo
    }

    /**
     * Applies hierarchical world transforms cleanly to clones of the source frame's strokes.
     * Original strokes are never mutated.
     */
    fun applyPoseToFrame(
        sourceFrame: AnimationFrame,
        rig: CharacterRig,
        poseOverrides: Map<String, PartPoseTransform>,
        newIds: Boolean = true
    ): AnimationFrame {
        val worlds = computeWorldTransforms(rig, poseOverrides)
        val strokeToPart = mutableMapOf<String, CharacterPart>()
        rig.parts.forEach { part ->
            part.strokeIds.forEach { sid -> strokeToPart[sid] = part }
        }

        val updatedLayers = sourceFrame.layers.map { layer ->
            layer.copy(
                id = if (newIds) UUID.randomUUID().toString().take(8) else layer.id,
                assets = layer.assets.map { a ->
                    if (newIds) a.copy(id = UUID.randomUUID().toString().take(8)) else a
                },
                strokes = layer.strokes.map { stroke ->
                    val part = strokeToPart[stroke.id]
                    if (part == null) {
                        if (newIds) stroke.copy(id = UUID.randomUUID().toString().take(8)) else stroke
                    } else if (!part.visible) {
                        stroke.copy(
                            id = if (newIds) UUID.randomUUID().toString().take(8) else stroke.id,
                            opacity = 0f
                        )
                    } else {
                        val world = worlds[part.id] ?: WorldTransform.identity()
                        val localPose = poseOverrides[part.id]
                            ?: poseOverrides[part.name]
                            ?: poseOverrides[part.name.lowercase()]
                            ?: part.localTransform
                        val denom = (stroke.points.size - 1).coerceAtLeast(1).toFloat()
                        val pts = stroke.points.mapIndexed { idx, pt ->
                            val t = idx / denom
                            val bendOffset = localPose.bendX * t * t
                            val p = world.apply(pt.x + bendOffset, pt.y)
                            StrokePoint(
                                x = p.x.coerceIn(-0.2f, 1.2f),
                                y = p.y.coerceIn(-0.2f, 1.2f)
                            )
                        }
                        stroke.copy(
                            id = if (newIds) UUID.randomUUID().toString().take(8) else stroke.id,
                            points = pts
                        )
                    }
                }
            )
        }
        return sourceFrame.copy(
            id = if (newIds) UUID.randomUUID().toString().take(8) else sourceFrame.id,
            layers = updatedLayers
        )
    }

    fun validateRig(rig: CharacterRig, allStrokeIds: Set<String>? = null): RigValidationResult {
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        val ids = rig.parts.map { it.id }.toSet()

        if (rig.parts.size != ids.size) errors.add("Duplicate part IDs found in rig \"${rig.name}\".")

        rig.parts.forEach { part ->
            val pId = part.parentPartId
            if (pId != null && pId !in ids) {
                errors.add("Part \"${part.name}\" references missing parent ID \"$pId\".")
            }
            if (pId != null && isDescendant(rig, candidateId = pId, ancestorId = part.id)) {
                errors.add("Cyclic hierarchy detected involving \"${part.name}\".")
            }
            if (part.pivotX !in 0f..1f || part.pivotY !in 0f..1f) {
                warnings.add("Part \"${part.name}\" pivot is outside canvas bounds (0..1).")
            }
            if (part.strokeIds.isEmpty()) {
                warnings.add("Part \"${part.name}\" has no assigned strokes yet.")
            }
            if (allStrokeIds != null) {
                val missing = part.strokeIds.filterNot { it in allStrokeIds }
                if (missing.isNotEmpty()) {
                    warnings.add("Part \"${part.name}\" references ${missing.size} stroke(s) not on this frame.")
                }
            }
        }
        return RigValidationResult(isValid = errors.isEmpty(), errors = errors, warnings = warnings)
    }
}
