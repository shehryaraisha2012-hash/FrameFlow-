package com.example.data

import java.util.UUID

enum class EffectType(val label: String, val description: String) {
    FADE_IN("Fade In", "Smoothly fades target from transparent to opaque"),
    FADE_OUT("Fade Out", "Smoothly fades target to transparent"),
    OPACITY("Opacity", "Sets constant transparency across selected frames"),
    SCALE_PULSE("Scale Pulse", "Rhythmic breathing/impact scale pulse"),
    ROTATE_SPIN("Spin", "Continuous rotation around target center"),
    SHAKE("Impact Shake", "Subtle kinetic shake for hits or landings"),
    MOTION_TRAIL("Motion Trail", "Adds trailing echo ghost frames"),
    BLUR("Soft Blur", "Applies soft visual atmospheric diffusion")
}

data class AppliedEffect(
    val id: String = UUID.randomUUID().toString().take(8),
    val type: EffectType,
    val targetId: String = "scene", // layer ID, asset instance ID, or "scene"
    val targetLayerIndex: Int = -1,
    val startFrame: Int = 0,
    val endFrame: Int = 7,
    val intensity: Float = 0.6f,
    val opacity: Float = 1f,
    val enabled: Boolean = true
)
