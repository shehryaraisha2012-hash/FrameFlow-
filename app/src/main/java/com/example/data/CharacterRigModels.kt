package com.example.data

import java.util.UUID

/**
 * Local transform offset for a single rigged character part relative to its pivot.
 */
data class PartPoseTransform(
    val dx: Float = 0f,
    val dy: Float = 0f,
    val rotationDeg: Float = 0f,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val bendX: Float = 0f,
    val flipX: Boolean = false
) {
    fun isIdentity(): Boolean =
        dx == 0f && dy == 0f && rotationDeg == 0f && scaleX == 1f && scaleY == 1f && bendX == 0f && !flipX
}

/**
 * Independently editable body/object part belonging to a CharacterRig.
 * Supports arbitrary user-defined names, hierarchies, pivots, and attachments.
 */
data class CharacterPart(
    val id: String = UUID.randomUUID().toString().take(8),
    val characterId: String = "",
    val name: String,
    val parentPartId: String? = null,
    val strokeIds: List<String> = emptyList(),
    val pivotX: Float = 0.5f,
    val pivotY: Float = 0.5f,
    val attachX: Float = 0.5f,
    val attachY: Float = 0.5f,
    val localTransform: PartPoseTransform = PartPoseTransform(),
    val layerIndex: Int = 1,
    val visible: Boolean = true,
    val locked: Boolean = false,
    val zOrder: Int = 0
)

data class CharacterPose(
    val id: String = UUID.randomUUID().toString().take(8),
    val name: String,
    val partTransforms: Map<String, PartPoseTransform> = emptyMap()
)

data class CharacterRig(
    val id: String = UUID.randomUUID().toString().take(8),
    val name: String = "Custom Character",
    val rootPartId: String? = null,
    val parts: List<CharacterPart> = emptyList(),
    val poses: List<CharacterPose> = emptyList()
) {
    fun findPart(partId: String): CharacterPart? = parts.firstOrNull { it.id == partId }
    fun findPartByName(name: String): CharacterPart? = parts.firstOrNull { it.name.equals(name, ignoreCase = true) }
    fun childrenOf(parentId: String): List<CharacterPart> = parts.filter { it.parentPartId == parentId }
}

data class RigValidationResult(
    val isValid: Boolean,
    val errors: List<String> = emptyList(),
    val warnings: List<String> = emptyList()
)
