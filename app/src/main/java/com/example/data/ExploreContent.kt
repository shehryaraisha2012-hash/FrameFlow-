package com.example.data

import com.example.engine.StickmanArtEngine

data class ExploreCollection(
    val id: String,
    val title: String,
    val category: String,
    val description: String,
    val tags: List<String>,
    val fps: Int,
    val frameCount: Int,
    val difficulty: String,
    val accentHex: String,
    val isComingSoon: Boolean = false,
    val isOfficialSample: Boolean = true,
    val presetAssetId: String? = null
) {
    fun buildScene(): AnimationScene {
        val asset = presetAssetId?.let { BuiltInAssetCatalog.findById(it) }
        return if (asset != null && asset.isAnimatedPreset) {
            asset.buildPresetScene()
        } else {
            StickmanArtEngine.buildTwoFighterPunchScene(frameCount = frameCount.coerceIn(8, 16), fps = fps)
        }
    }
}

object ExploreCatalog {

    val categories = listOf(
        "All",
        "Fighting Animations",
        "Action",
        "Movement",
        "Visual FX",
        "Character Rigs",
        "Community"
    )

    val collections: List<ExploreCollection> = listOf(
        // === FEATURED COMBAT PACKS (LIVE PREVIEWABLE + COMING SOON MULTI-COMBO PACKS) ===
        ExploreCollection(
            id = "col_fight_combo_pack",
            title = "Pro Sparring Combo Pack",
            category = "Fighting Animations",
            description = "Full multi-hit dojo combo chains, counter-blocks, parries & cinematic KO replays.",
            tags = listOf("combat", "combo", "sparring", "hit-stop"),
            fps = 14,
            frameCount = 24,
            difficulty = "Advanced",
            accentHex = "#EF4444",
            isComingSoon = true,
            presetAssetId = "pr_straight_punch"
        ),
        ExploreCollection(
            id = "col_fight_kicks",
            title = "Martial Kicks & Sweeps",
            category = "Fighting Animations",
            description = "Spinning hook kicks, roundhouses, aerial knee strikes & ground recovery chains.",
            tags = listOf("kicks", "martial-arts", "action"),
            fps = 14,
            frameCount = 16,
            difficulty = "Intermediate",
            accentHex = "#F59E0B",
            isComingSoon = true,
            presetAssetId = "pr_flying_kick"
        ),

        // === READY-MADE HIGH-QUALITY PLAYABLE & EDITABLE ANIMATIONS ===
        ExploreCollection(
            id = "col_straight_punch",
            title = "Dojo Straight Punch vs Rival",
            category = "Action",
            description = "12-frame articulated straight punch with coil anticipation, smear arc, starburst impact, hit-stop, screen shake & opponent knockback.",
            tags = listOf("punch", "opponent", "dojo", "hit-stop"),
            fps = 14,
            frameCount = 12,
            difficulty = "Beginner",
            accentHex = "#EF4444",
            presetAssetId = "pr_straight_punch"
        ),
        ExploreCollection(
            id = "col_uppercut",
            title = "Rising Uppercut KO",
            category = "Action",
            description = "Low crouch wind-up exploding vertically through neon shockwave launch and chalk arc trail.",
            tags = listOf("uppercut", "ko", "neon", "shockwave"),
            fps = 14,
            frameCount = 12,
            difficulty = "Intermediate",
            accentHex = "#7C5CFC",
            presetAssetId = "pr_uppercut"
        ),
        ExploreCollection(
            id = "col_flying_kick",
            title = "Rooftop Flying Jump Kick",
            category = "Action",
            description = "Midnight skyline ninja leap kick with speed lines, billowing scarf & dramatic rival recoil.",
            tags = listOf("kick", "ninja", "rooftop", "speedlines"),
            fps = 14,
            frameCount = 12,
            difficulty = "Intermediate",
            accentHex = "#22D3EE",
            presetAssetId = "pr_flying_kick"
        ),
        ExploreCollection(
            id = "col_heavy_landing",
            title = "Superhero Slam Landing",
            category = "Action",
            description = "Vertical drop into compressed knee-down slam with lightning crack, shockwave ring & twin dust bursts.",
            tags = listOf("landing", "hero", "slam", "dust"),
            fps = 12,
            frameCount = 12,
            difficulty = "Beginner",
            accentHex = "#F59E0B",
            presetAssetId = "pr_heavy_landing"
        ),
        ExploreCollection(
            id = "col_fx_chalk_wave",
            title = "Energy Slash Chalk Wave",
            category = "Visual FX",
            description = "High-contrast ninja slash unleashing a glowing cyan anime chalk wave across a dark arena.",
            tags = listOf("slash", "chalk", "wave", "fx"),
            fps = 14,
            frameCount = 12,
            difficulty = "Intermediate",
            accentHex = "#22D3EE",
            presetAssetId = "pr_energy_slash"
        ),
        ExploreCollection(
            id = "col_fx_power_charge",
            title = "Power-Up Lightning Aura",
            category = "Visual FX",
            description = "Grounded battle stance radiating golden aura pulses, shockwave rings & alternating lightning bolts.",
            tags = listOf("aura", "lightning", "energy", "charge"),
            fps = 12,
            frameCount = 10,
            difficulty = "Beginner",
            accentHex = "#F59E0B",
            presetAssetId = "pr_power_charge"
        ),
        ExploreCollection(
            id = "col_walk_cycle",
            title = "Articulated Walk Cycle",
            category = "Movement",
            description = "Clean 10-frame looping walk using true 2-bone knee bends, arm counter-swing & dynamic contact shadow.",
            tags = listOf("walk", "loop", "cycle", "2-bone"),
            fps = 12,
            frameCount = 10,
            difficulty = "Beginner",
            accentHex = "#10B981",
            presetAssetId = "pr_walk_cycle"
        ),
        ExploreCollection(
            id = "col_run_sprint",
            title = "Ninja Sprint Loop",
            category = "Movement",
            description = "Fast 16 FPS leaning sprint with speed streaks, flowing scarf physics & footstep dust puffs.",
            tags = listOf("run", "sprint", "ninja", "speed"),
            fps = 16,
            frameCount = 8,
            difficulty = "Beginner",
            accentHex = "#7C5CFC",
            presetAssetId = "pr_run_sprint"
        ),
        ExploreCollection(
            id = "col_high_jump",
            title = "Parkour High Jump Arc",
            category = "Movement",
            description = "12-frame crouch anticipation, airborne tuck apex & soft dust-puff recovery landing.",
            tags = listOf("jump", "parkour", "arc", "physics"),
            fps = 12,
            frameCount = 12,
            difficulty = "Beginner",
            accentHex = "#22D3EE",
            presetAssetId = "pr_high_jump"
        ),
        ExploreCollection(
            id = "col_fx_dodge",
            title = "Backstep Dodge & Afterimage",
            category = "Character Rigs",
            description = "Snappy evasive backstep featuring a translucent ghost afterimage layer and speed lines.",
            tags = listOf("dodge", "afterimage", "rig", "action"),
            fps = 14,
            frameCount = 10,
            difficulty = "Intermediate",
            accentHex = "#10B981",
            presetAssetId = "pr_side_dodge"
        )
    )

    fun buildDemoScene(collection: ExploreCollection): AnimationScene = collection.buildScene()
}
