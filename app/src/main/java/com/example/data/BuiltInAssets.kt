package com.example.data

import com.example.engine.AnimationEngine
import com.example.engine.StickmanArtEngine

data class LibraryAssetItem(
    val id: String,
    val name: String,
    val category: String,
    val fileType: String,
    val keywords: List<String>,
    val isBuiltIn: Boolean,
    val isFavorite: Boolean = false,
    val lastUsedMillis: Long = 0L,
    val createdMillis: Long = 0L,
    val vectorStrokes: List<VectorStroke> = emptyList(),
    val imageBase64: String? = null,
    val description: String = "",
    val presetKeyframes: List<MotionKeyframeSpec> = emptyList(),
    val presetFrameCount: Int = 0,
    val presetFps: Int = 12,
    val tags: List<String> = emptyList(),
    val previewBgColorArgb: Long = 0xFF0F172A,
    val presetSceneBuilder: (() -> AnimationScene)? = null
) {
    val isAnimatedPreset: Boolean
        get() = presetSceneBuilder != null || (presetKeyframes.isNotEmpty() && presetFrameCount > 1)

    /**
     * Generates full editable timeline frames using the articulated 2-bone StickmanArtEngine
     * (or deterministic AnimationEngine keyframes) without mutating the library asset.
     */
    fun buildPresetScene(canvasPreset: CanvasPreset = CanvasPreset.HD_16_9): AnimationScene {
        presetSceneBuilder?.let { return it() }
        val base = AnimationScene.starterStickFigure().copy(
            canvasWidth = canvasPreset.width,
            canvasHeight = canvasPreset.height,
            fps = presetFps.coerceIn(6, 24)
        )
        val rig = base.characters.first()
        val frames = if (presetKeyframes.isNotEmpty() && presetFrameCount > 1) {
            AnimationEngine.bakeMotionKeyframes(
                sourceFrame = base.frames.first(),
                rig = rig,
                keyframeSpecs = presetKeyframes,
                frameCount = presetFrameCount
            )
        } else {
            base.frames
        }
        return base.copy(frames = frames)
    }
}

object AssetCategories {
    const val ALL = "All"
    const val ANIMATION_PRESETS = "Animations"
    const val VISUAL_EFFECTS = "Visual FX"
    const val CHARACTERS = "Characters"
    const val BACKGROUNDS = "Backgrounds"
    const val PROPS = "Props"
    const val OBJECTS = "Objects"
    const val ANIMATION_ASSETS = "FX Guides"
    const val FAVOURITES = "Favourites"
    const val RECENTLY_USED = "Recent"
    const val USER_UPLOADS = "Imported"

    val uploadCategories = listOf(
        CHARACTERS, BACKGROUNDS, PROPS, OBJECTS, VISUAL_EFFECTS, ANIMATION_ASSETS
    )

    val filterTabs = listOf(
        ALL,
        ANIMATION_PRESETS,
        VISUAL_EFFECTS,
        CHARACTERS,
        BACKGROUNDS,
        PROPS,
        OBJECTS,
        USER_UPLOADS,
        FAVOURITES,
        RECENTLY_USED
    )
}

object BuiltInAssetCatalog {

    private fun artPreset(
        id: String,
        name: String,
        desc: String,
        keywords: List<String>,
        created: Long,
        frames: Int,
        fps: Int,
        bgArgb: Long = 0xFF0F172A,
        tags: List<String> = emptyList(),
        builder: () -> AnimationScene
    ): LibraryAssetItem {
        val sample = builder()
        val midFrame = sample.frames[(sample.frames.size * 0.44f).toInt().coerceIn(0, sample.frames.lastIndex)]
        val previewStrokes = midFrame.layers.flatMap { it.strokes }
        return LibraryAssetItem(
            id = id,
            name = name,
            category = AssetCategories.ANIMATION_PRESETS,
            fileType = "PRESET",
            keywords = keywords,
            isBuiltIn = true,
            createdMillis = created,
            vectorStrokes = previewStrokes,
            description = desc,
            presetFrameCount = frames,
            presetFps = fps,
            tags = tags,
            previewBgColorArgb = bgArgb,
            presetSceneBuilder = builder
        )
    }

    val items: List<LibraryAssetItem> = listOf(

        // === HIGH-QUALITY EDITABLE 2-BONE ANIMATION PRESETS (FIRST & FEATURED) ===
        artPreset(
            id = "pr_straight_punch",
            name = "Punch vs Opponent",
            desc = "12-frame straight punch with wind-up, opponent recoil, hit-stop, smear arc, starburst & screen shake.",
            keywords = listOf("punch", "opponent", "fight", "combat", "impact", "fx", "preset", "12"),
            created = 3001L,
            frames = 12,
            fps = 14,
            bgArgb = 0xFF0F172A,
            tags = listOf("combat", "opponent", "fx")
        ) { StickmanArtEngine.buildTwoFighterPunchScene(frameCount = 12, fps = 14, darkStage = true) },

        artPreset(
            id = "pr_jab_cross_combo",
            name = "Jab-Cross Combo KO",
            desc = "14-frame crisp 2-hit boxing combo: snap jab → windup coil → heavy cross KO impact flash & knockback.",
            keywords = listOf("combo", "jab", "cross", "punch", "opponent", "boxing", "ko", "fx"),
            created = 3002L,
            frames = 14,
            fps = 16,
            bgArgb = 0xFF141328,
            tags = listOf("combo", "punch", "ko")
        ) { StickmanArtEngine.buildJabCrossComboScene(frameCount = 14, fps = 16) },

        artPreset(
            id = "pr_roundhouse_kick",
            name = "Roundhouse Kick",
            desc = "12-frame pivoting high roundhouse kick with golden smear arc, hit-stop burst & opponent launch.",
            keywords = listOf("roundhouse", "kick", "spin", "opponent", "martial", "combat", "fx"),
            created = 3003L,
            frames = 12,
            fps = 14,
            bgArgb = 0xFF141328,
            tags = listOf("kick", "spin", "fx")
        ) { StickmanArtEngine.buildRoundhouseKickScene(frameCount = 12, fps = 14) },

        artPreset(
            id = "pr_uppercut",
            name = "Rising Uppercut KO",
            desc = "12-frame crouch coil exploding into a launching uppercut with chalk slash arc & neon shockwave.",
            keywords = listOf("uppercut", "punch", "ko", "opponent", "launch", "combat", "fx"),
            created = 3004L,
            frames = 12,
            fps = 14,
            bgArgb = 0xFF070A12,
            tags = listOf("uppercut", "ko", "neon")
        ) { StickmanArtEngine.buildUppercutScene(frameCount = 12, fps = 14) },

        artPreset(
            id = "pr_flying_kick",
            name = "Flying Jump Kick",
            desc = "12-frame rooftop ninja leap kick with trailing scarf, speed lines, shockwave burst & rival knockback.",
            keywords = listOf("kick", "flying", "ninja", "fight", "opponent", "rooftop", "fx"),
            created = 3003L,
            frames = 12,
            fps = 14,
            bgArgb = 0xFF0B1120,
            tags = listOf("kick", "ninja", "rooftop")
        ) { StickmanArtEngine.buildFlyingKickScene(frameCount = 12, fps = 14) },

        artPreset(
            id = "pr_heavy_landing",
            name = "Hero Slam Landing",
            desc = "12-frame sky drop slamming into superhero landing pose with lightning crack, twin dust clouds & shake.",
            keywords = listOf("landing", "heavy", "slam", "hero", "shockwave", "dust", "fx"),
            created = 3004L,
            frames = 12,
            fps = 12,
            bgArgb = 0xFF0B1120,
            tags = listOf("landing", "hero", "impact")
        ) { StickmanArtEngine.buildHeroLandingScene(frameCount = 12, fps = 12) },

        artPreset(
            id = "pr_energy_slash",
            name = "Energy Slash Wave",
            desc = "12-frame dynamic forward slash unleashing a traveling cyan chalk wave across a dark neon stage.",
            keywords = listOf("slash", "energy", "wave", "chalk", "ninja", "fx", "attack"),
            created = 3005L,
            frames = 12,
            fps = 14,
            bgArgb = 0xFF070A12,
            tags = listOf("slash", "fx", "wave")
        ) { StickmanArtEngine.buildEnergySlashScene(frameCount = 12, fps = 14) },

        artPreset(
            id = "pr_power_charge",
            name = "Power-Up Aura",
            desc = "10-frame battle stance channeling golden aura rings, lightning sparks & pulsing stance.",
            keywords = listOf("power", "aura", "charge", "lightning", "energy", "fx"),
            created = 3006L,
            frames = 10,
            fps = 12,
            bgArgb = 0xFF0F172A,
            tags = listOf("aura", "lightning", "charge")
        ) { StickmanArtEngine.buildPowerChargeScene(frameCount = 10, fps = 12) },

        artPreset(
            id = "pr_walk_cycle",
            name = "Articulated Walk",
            desc = "10-frame fluid walk cycle with real knee bends, heel-toe stride, arm swing & grounded contact shadow.",
            keywords = listOf("walk", "cycle", "loop", "movement", "stickman"),
            created = 3007L,
            frames = 10,
            fps = 12,
            bgArgb = 0xFFF8FAFC,
            tags = listOf("walk", "loop", "clean")
        ) { StickmanArtEngine.buildWalkCycleScene(frameCount = 10, fps = 12) },

        artPreset(
            id = "pr_run_sprint",
            name = "Ninja Sprint Loop",
            desc = "8-frame high-speed forward sprint with flowing cyan scarf, speed lines & footstep dust puffs.",
            keywords = listOf("run", "sprint", "ninja", "fast", "loop", "speed"),
            created = 3008L,
            frames = 8,
            fps = 16,
            bgArgb = 0xFF070A12,
            tags = listOf("run", "sprint", "ninja")
        ) { StickmanArtEngine.buildRunSprintScene(frameCount = 8, fps = 16) },

        artPreset(
            id = "pr_high_jump",
            name = "Parkour High Jump",
            desc = "12-frame parabolic leap demonstrating crouch anticipation, airborne tuck & dust-puff landing.",
            keywords = listOf("jump", "parkour", "leap", "air", "dust"),
            created = 3009L,
            frames = 12,
            fps = 12,
            bgArgb = 0xFFF8FAFC,
            tags = listOf("jump", "arc", "parkour")
        ) { StickmanArtEngine.buildHighJumpScene(frameCount = 12, fps = 12) },

        artPreset(
            id = "pr_side_dodge",
            name = "Backstep Dodge",
            desc = "10-frame evasive snap backstep featuring ghost afterimage trail and speed lines.",
            keywords = listOf("dodge", "evade", "afterimage", "backstep", "fight"),
            created = 3010L,
            frames = 10,
            fps = 14,
            bgArgb = 0xFFF8FAFC,
            tags = listOf("dodge", "afterimage", "action")
        ) { StickmanArtEngine.buildBackstepDodgeScene(frameCount = 10, fps = 14) },

        artPreset(
            id = "pr_friendly_wave",
            name = "Friendly Wave",
            desc = "8-frame smooth articulated elbow wave with subtle torso sway and head tilt.",
            keywords = listOf("wave", "hello", "greet", "idle", "character"),
            created = 3011L,
            frames = 8,
            fps = 10,
            bgArgb = 0xFFF8FAFC,
            tags = listOf("wave", "gesture", "clean")
        ) { StickmanArtEngine.buildFriendlyWaveScene(frameCount = 8, fps = 10) },

        // === VISUAL EFFECTS (BOLD FILLED ANIME / COMIC VFX) ===
        LibraryAssetItem(
            id = "bi_fx_impact",
            name = "Impact Starburst",
            category = AssetCategories.VISUAL_EFFECTS,
            fileType = "VECTOR",
            keywords = listOf("impact", "boom", "hit", "punch", "starburst", "fx"),
            isBuiltIn = true,
            createdMillis = 2001L,
            description = "Layered crimson, amber & white comic impact flash for punches and collisions.",
            previewBgColorArgb = 0xFF0F172A,
            vectorStrokes = StickmanArtEngine.impactStarburst(0.50f, 0.50f, 0.36f, aspect = 1f)
        ),
        LibraryAssetItem(
            id = "bi_fx_chalk_wave",
            name = "Chalk Slash Wave",
            category = AssetCategories.VISUAL_EFFECTS,
            fileType = "VECTOR",
            keywords = listOf("chalk", "wave", "slash", "energy", "sword", "fx"),
            isBuiltIn = true,
            createdMillis = 2002L,
            description = "Sweeping glowing cyan anime slash arc with bright white leading edge.",
            previewBgColorArgb = 0xFF070A12,
            vectorStrokes = StickmanArtEngine.chalkWaveSlash(0.48f, 0.52f, scale = 1.65f)
        ),
        LibraryAssetItem(
            id = "bi_fx_shockwave",
            name = "Shockwave Ring",
            category = AssetCategories.VISUAL_EFFECTS,
            fileType = "VECTOR",
            keywords = listOf("shockwave", "ring", "blast", "landing", "fx"),
            isBuiltIn = true,
            createdMillis = 2003L,
            description = "Dual concentric energy ring built for ground slams and sonic punches.",
            previewBgColorArgb = 0xFF0F172A,
            vectorStrokes = StickmanArtEngine.shockwaveRing(0.50f, 0.52f, 0.34f, 0xFF22D3EE, aspect = 1f, flatY = 0.42f)
        ),
        LibraryAssetItem(
            id = "bi_fx_dust",
            name = "Billowing Dust Cloud",
            category = AssetCategories.VISUAL_EFFECTS,
            fileType = "VECTOR",
            keywords = listOf("dust", "puff", "smoke", "landing", "dash", "fx"),
            isBuiltIn = true,
            createdMillis = 2004L,
            description = "Soft multi-puff filled dust burst for footsteps, slides, and heavy landings.",
            previewBgColorArgb = 0xFF1E293B,
            vectorStrokes = StickmanArtEngine.dustCloud(0.50f, 0.58f, scale = 3.2f, color = 0xFFCBD5E1)
        ),
        LibraryAssetItem(
            id = "bi_fx_speedlines",
            name = "Anime Speed Lines",
            category = AssetCategories.VISUAL_EFFECTS,
            fileType = "VECTOR",
            keywords = listOf("speed", "lines", "dash", "run", "punch", "fx"),
            isBuiltIn = true,
            createdMillis = 2005L,
            description = "High-contrast directional speed streaks in cyan, white, and amber.",
            previewBgColorArgb = 0xFF070A12,
            vectorStrokes = StickmanArtEngine.speedLines(1f, 0xFF22D3EE, 0.95f)
        ),
        LibraryAssetItem(
            id = "bi_fx_smear",
            name = "Punch Smear Arc",
            category = AssetCategories.VISUAL_EFFECTS,
            fileType = "VECTOR",
            keywords = listOf("smear", "punch", "whoosh", "motion", "fx"),
            isBuiltIn = true,
            createdMillis = 2006L,
            description = "Tapered motion blur wedge trailing behind high-velocity strikes.",
            previewBgColorArgb = 0xFF0F172A,
            vectorStrokes = StickmanArtEngine.punchSmear(0.12f, 0.52f, 0.86f, 0.48f, 0xFFEF4444, 0xFFFFFFFF, 0.95f)
        ),
        LibraryAssetItem(
            id = "bi_fx_lightning",
            name = "Lightning Crack",
            category = AssetCategories.VISUAL_EFFECTS,
            fileType = "VECTOR",
            keywords = listOf("lightning", "electric", "spark", "power", "fx"),
            isBuiltIn = true,
            createdMillis = 2007L,
            description = "Jagged electric arc with bright inner core for power-ups and crits.",
            previewBgColorArgb = 0xFF070A12,
            vectorStrokes = StickmanArtEngine.lightningBolt(0.50f, 0.08f, 0.92f, 0xFF38BDF8, 1f) +
                StickmanArtEngine.impactStarburst(0.50f, 0.50f, 0.16f, 0xFF38BDF8, 0xFF22D3EE, alpha = 0.75f, aspect = 1f)
        ),
        LibraryAssetItem(
            id = "bi_fx_aura",
            name = "Golden Power Aura",
            category = AssetCategories.VISUAL_EFFECTS,
            fileType = "VECTOR",
            keywords = listOf("aura", "glow", "power", "energy", "charge", "fx"),
            isBuiltIn = true,
            createdMillis = 2008L,
            description = "Layered rising energy glow oval and base shock rings.",
            previewBgColorArgb = 0xFF0F172A,
            vectorStrokes = listOf(
                StickmanArtEngine.filledEllipse(0.50f, 0.48f, 0.28f, 0.36f, 0xFFF59E0B, 0.42f),
                StickmanArtEngine.filledEllipse(0.50f, 0.52f, 0.18f, 0.26f, 0xFFFEF3C7, 0.55f)
            ) + StickmanArtEngine.shockwaveRing(0.50f, 0.80f, 0.34f, 0xFF22D3EE, 0.9f, aspect = 1f, flatY = 0.24f)
        ),

        // === ARTICULATED 2-BONE CHARACTER MODELS ===
        LibraryAssetItem(
            id = "bi_char_striker",
            name = "Crimson Striker",
            category = AssetCategories.CHARACTERS,
            fileType = "VECTOR",
            keywords = listOf("fighter", "striker", "red", "stickman", "hero", "character"),
            isBuiltIn = true,
            createdMillis = 1001L,
            description = "Articulated martial artist with crimson headband, boxing gloves & fighting stance.",
            previewBgColorArgb = 0xFFF8FAFC,
            vectorStrokes = StickmanArtEngine.renderFighter(
                StickmanArtEngine.FighterPose(hipX = 0.48f, hipY = 0.57f, torsoDeg = 10f, fShoulderDeg = 18f, fElbowDeg = -92f, bShoulderDeg = 42f, bElbowDeg = -88f, fHipDeg = 64f, fKneeDeg = 30f, bHipDeg = 122f, bKneeDeg = 12f, scale = 1.08f),
                StickmanArtEngine.STRIKER_STYLE,
                facing = 1f, groundY = 0.84f, aspect = 1f
            )
        ),
        LibraryAssetItem(
            id = "bi_char_rival",
            name = "Cyan Rival (Opponent)",
            category = AssetCategories.CHARACTERS,
            fileType = "VECTOR",
            keywords = listOf("opponent", "rival", "enemy", "blue", "cyan", "stickman", "fight"),
            isBuiltIn = true,
            createdMillis = 1002L,
            description = "Ideal sparring opponent with cyan headband facing left in guard stance.",
            previewBgColorArgb = 0xFFF8FAFC,
            vectorStrokes = StickmanArtEngine.renderFighter(
                StickmanArtEngine.FighterPose(hipX = 0.52f, hipY = 0.57f, torsoDeg = 8f, fShoulderDeg = 22f, fElbowDeg = -94f, bShoulderDeg = 46f, bElbowDeg = -86f, fHipDeg = 66f, fKneeDeg = 28f, bHipDeg = 120f, bKneeDeg = 14f, scale = 1.08f),
                StickmanArtEngine.RIVAL_STYLE,
                facing = -1f, groundY = 0.84f, aspect = 1f
            )
        ),
        LibraryAssetItem(
            id = "bi_char_ninja",
            name = "Phantom Ninja",
            category = AssetCategories.CHARACTERS,
            fileType = "VECTOR",
            keywords = listOf("ninja", "scarf", "fast", "agile", "stickman", "character"),
            isBuiltIn = true,
            createdMillis = 1003L,
            description = "Crouched assassin pose with trailing cyan scarf and sharp visor eye.",
            previewBgColorArgb = 0xFF0F172A,
            vectorStrokes = StickmanArtEngine.renderFighter(
                StickmanArtEngine.FighterPose(hipX = 0.50f, hipY = 0.58f, torsoDeg = 20f, fShoulderDeg = 32f, fElbowDeg = -70f, bShoulderDeg = 135f, bElbowDeg = -25f, fHipDeg = 54f, fKneeDeg = 46f, bHipDeg = 130f, bKneeDeg = 18f, scale = 1.06f, scarfWave = 1.2f),
                StickmanArtEngine.LIGHT_STRIKER_STYLE.copy(accentColor = 0xFF22D3EE, hasScarf = true, hasGloves = false),
                facing = 1f, groundY = 0.84f, aspect = 1f
            )
        ),
        LibraryAssetItem(
            id = "bi_char_hero",
            name = "Cape Hero",
            category = AssetCategories.CHARACTERS,
            fileType = "VECTOR",
            keywords = listOf("hero", "cape", "violet", "superhero", "stickman"),
            isBuiltIn = true,
            createdMillis = 1004L,
            description = "Grounded superhero silhouette with flowing violet cape and bold chest posture.",
            previewBgColorArgb = 0xFFF8FAFC,
            vectorStrokes = StickmanArtEngine.renderFighter(
                StickmanArtEngine.FighterPose(hipX = 0.50f, hipY = 0.57f, torsoDeg = 4f, fShoulderDeg = 82f, fElbowDeg = -32f, bShoulderDeg = 102f, bElbowDeg = -38f, fHipDeg = 74f, fKneeDeg = 10f, bHipDeg = 108f, bKneeDeg = 10f, scale = 1.08f, scarfWave = 0.6f),
                StickmanArtEngine.HERO_STYLE,
                facing = 1f, groundY = 0.84f, aspect = 1f
            )
        ),

        // === STAGES & BACKGROUNDS ===
        LibraryAssetItem(
            id = "bi_bg_dojo",
            name = "Sunset Dojo Stage",
            category = AssetCategories.BACKGROUNDS,
            fileType = "VECTOR",
            keywords = listOf("dojo", "stage", "fight", "arena", "sunset", "background"),
            isBuiltIn = true,
            createdMillis = 1010L,
            description = "Warm dusk sky, glowing sun, mountain silhouette, dojo pillars & hanging lanterns.",
            previewBgColorArgb = 0xFF1E1B4B,
            vectorStrokes = StickmanArtEngine.dojoStageStrokes()
        ),
        LibraryAssetItem(
            id = "bi_bg_rooftop",
            name = "Midnight Rooftop",
            category = AssetCategories.BACKGROUNDS,
            fileType = "VECTOR",
            keywords = listOf("city", "rooftop", "night", "moon", "background"),
            isBuiltIn = true,
            createdMillis = 1011L,
            description = "Lit city skyline under a bright full moon with crisp cyan rooftop stage edge.",
            previewBgColorArgb = 0xFF0B1120,
            vectorStrokes = StickmanArtEngine.rooftopNightStrokes()
        ),
        LibraryAssetItem(
            id = "bi_bg_neon",
            name = "Neon Grid Arena",
            category = AssetCategories.BACKGROUNDS,
            fileType = "VECTOR",
            keywords = listOf("neon", "grid", "cyber", "arena", "background"),
            isBuiltIn = true,
            createdMillis = 1012L,
            description = "Deep dark training void with glowing violet perspective grid floor.",
            previewBgColorArgb = 0xFF070A12,
            vectorStrokes = StickmanArtEngine.neonArenaStrokes()
        ),

        // === PROPS & OBJECTS ===
        LibraryAssetItem(
            id = "bi_prop_dummy",
            name = "Heavy Training Bag",
            category = AssetCategories.PROPS,
            fileType = "VECTOR",
            keywords = listOf("bag", "punching", "dummy", "dojo", "prop", "fight"),
            isBuiltIn = true,
            createdMillis = 1020L,
            description = "Red heavy punching bag hanging from chain mount for strike practice.",
            previewBgColorArgb = 0xFF1E293B,
            vectorStrokes = listOf(
                StickmanArtEngine.lineStroke(listOf(0.50f to 0.04f, 0.50f to 0.24f), 0xFF94A3B8, 0.022f),
                StickmanArtEngine.filledRect(0.36f, 0.24f, 0.64f, 0.80f, 0xFFDC2626),
                StickmanArtEngine.filledRect(0.36f, 0.24f, 0.44f, 0.80f, 0xFFFCA5A5, 0.4f),
                StickmanArtEngine.filledRect(0.36f, 0.42f, 0.64f, 0.49f, 0xFF0F172A),
                StickmanArtEngine.filledEllipse(0.50f, 0.86f, 0.16f, 0.03f, 0x55000000)
            )
        ),
        LibraryAssetItem(
            id = "bi_prop_katana",
            name = "Energy Katana",
            category = AssetCategories.PROPS,
            fileType = "VECTOR",
            keywords = listOf("sword", "katana", "blade", "weapon", "prop"),
            isBuiltIn = true,
            createdMillis = 1021L,
            description = "Sleek glowing cyan energy blade with dark wrapped handle and guard.",
            previewBgColorArgb = 0xFF0F172A,
            vectorStrokes = listOf(
                StickmanArtEngine.filledPoly(listOf(0.28f to 0.72f, 0.82f to 0.16f, 0.88f to 0.18f, 0.34f to 0.76f), 0xFF22D3EE),
                StickmanArtEngine.lineStroke(listOf(0.30f to 0.72f, 0.84f to 0.17f), 0xFFFFFFFF, 0.012f),
                StickmanArtEngine.lineStroke(listOf(0.23f to 0.66f, 0.38f to 0.81f), 0xFFF59E0B, 0.032f),
                StickmanArtEngine.lineStroke(listOf(0.14f to 0.88f, 0.29f to 0.73f), 0xFF0F172A, 0.044f)
            )
        ),
        LibraryAssetItem(
            id = "bi_prop_ball",
            name = "Bouncy Ball",
            category = AssetCategories.PROPS,
            fileType = "VECTOR",
            keywords = listOf("ball", "bounce", "squash", "practice", "prop"),
            isBuiltIn = true,
            createdMillis = 1022L,
            description = "Glossy filled animation ball ideal for squash-and-stretch studies.",
            previewBgColorArgb = 0xFFF8FAFC,
            vectorStrokes = listOf(
                StickmanArtEngine.filledEllipse(0.50f, 0.50f, 0.28f, 0.28f, 0xFFEF4444),
                StickmanArtEngine.filledEllipse(0.40f, 0.38f, 0.08f, 0.06f, 0xFFFFFFFF, 0.75f),
                StickmanArtEngine.filledEllipse(0.50f, 0.83f, 0.20f, 0.035f, 0x33000000)
            )
        ),
        LibraryAssetItem(
            id = "bi_obj_shield",
            name = "Energy Shield",
            category = AssetCategories.OBJECTS,
            fileType = "VECTOR",
            keywords = listOf("shield", "guard", "block", "defense", "object"),
            isBuiltIn = true,
            createdMillis = 1030L,
            description = "Translucent glowing barrier shield for blocks and parries.",
            previewBgColorArgb = 0xFF0F172A,
            vectorStrokes = listOf(
                StickmanArtEngine.filledPoly(listOf(0.50f to 0.14f, 0.82f to 0.28f, 0.76f to 0.66f, 0.50f to 0.88f, 0.24f to 0.66f, 0.18f to 0.28f), 0xFF22D3EE, 0.35f),
                StickmanArtEngine.lineStroke(listOf(0.50f to 0.14f, 0.82f to 0.28f, 0.76f to 0.66f, 0.50f to 0.88f, 0.24f to 0.66f, 0.18f to 0.28f, 0.50f to 0.14f), 0xFF22D3EE, 0.028f),
                StickmanArtEngine.lineStroke(listOf(0.50f to 0.24f, 0.50f to 0.76f), 0xFFFFFFFF, 0.014f, 0.8f)
            )
        ),
        LibraryAssetItem(
            id = "bi_obj_cloud",
            name = "Stylized Cloud",
            category = AssetCategories.OBJECTS,
            fileType = "VECTOR",
            keywords = listOf("cloud", "sky", "object", "weather"),
            isBuiltIn = true,
            createdMillis = 1031L,
            description = "Crisp layered sky cloud for daylight scenes and transitions.",
            previewBgColorArgb = 0xFF1E293B,
            vectorStrokes = listOf(
                StickmanArtEngine.filledEllipse(0.32f, 0.58f, 0.16f, 0.12f, 0xFFCBD5E1),
                StickmanArtEngine.filledEllipse(0.52f, 0.46f, 0.20f, 0.18f, 0xFFFFFFFF),
                StickmanArtEngine.filledEllipse(0.70f, 0.58f, 0.15f, 0.12f, 0xFFE2E8F0)
            )
        ),
        LibraryAssetItem(
            id = "bi_obj_arc",
            name = "Motion Arc Guide",
            category = AssetCategories.OBJECTS,
            fileType = "VECTOR",
            keywords = listOf("arc", "trajectory", "arrow", "guide", "object"),
            isBuiltIn = true,
            createdMillis = 1032L,
            description = "Reference jump/swing trajectory curve for spacing frames.",
            previewBgColorArgb = 0xFF0F172A,
            vectorStrokes = listOf(
                StickmanArtEngine.lineStroke(listOf(0.14f to 0.72f, 0.32f to 0.38f, 0.54f to 0.26f, 0.76f to 0.38f, 0.88f to 0.68f), 0xFF10B981, 0.026f),
                StickmanArtEngine.filledPoly(listOf(0.80f to 0.62f, 0.90f to 0.72f, 0.92f to 0.56f), 0xFF10B981)
            )
        )
    )

    fun findById(id: String): LibraryAssetItem? = items.firstOrNull { it.id == id }
}
