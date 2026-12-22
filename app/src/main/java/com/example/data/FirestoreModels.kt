package com.example.data

import androidx.annotation.Keep

@Keep
data class UserProfile(
    val id: String = "",
    val userId: String = "",
    val username: String = "",
    val displayName: String = "",
    val bio: String = "",
    val photoUrl: String = "",
    val preferredFps: Long = 12L,
    val defaultCanvasPreset: String = CanvasPreset.CLASSIC_4_3.name,
    val onionSkinOpacity: Double = 0.32,
    val darkTheme: Boolean = true,
    val autoSave: Boolean = true,
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L
)

@Keep
data class AnimationProject(
    val id: String = "",
    val userId: String = "",
    val title: String = "Untitled Animation",
    val description: String = "",
    val category: String = "Character",
    val canvasWidth: Long = 1024L,
    val canvasHeight: Long = 768L,
    val fps: Long = 12L,
    val layerCount: Long = 1L,
    val frameCount: Long = 1L,
    val favorite: Boolean = false,
    val thumbnailColorHex: String = "#7C5CFC",
    val sceneJson: String = "",
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L
)

@Keep
data class UserAssetRecord(
    val id: String = "",
    val userId: String = "",
    val name: String = "",
    val category: String = AssetCategories.USER_UPLOADS,
    val fileType: String = "PNG",
    val keywords: String = "",
    val strokeJson: String = "",
    val imageBase64: String = "",
    val favorite: Boolean = false,
    val lastUsedAtMillis: Long = 0L,
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L
)

@Keep
data class UserNotification(
    val id: String = "",
    val userId: String = "",
    val title: String = "",
    val message: String = "",
    val kind: String = "INFO",
    val read: Boolean = false,
    val createdAtMillis: Long = 0L
)

@Keep
data class PublicShowcase(
    val id: String = "",
    val authorUid: String = "",
    val authorName: String = "",
    val title: String = "",
    val category: String = "Character",
    val fps: Long = 12L,
    val frameCount: Long = 1L,
    val likeCount: Long = 0L,
    val published: Boolean = true,
    val accentHex: String = "#7C5CFC",
    val sceneJson: String = "",
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L
)
