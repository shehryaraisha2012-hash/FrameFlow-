package com.example.engine

import com.example.data.AnimationFrame
import com.example.data.AnimationLayer
import com.example.data.AnimationScene
import com.example.data.AppliedEffect
import com.example.data.EasingType
import com.example.data.EffectType
import com.example.data.VectorStroke
import com.example.engine.StickmanArtEngine.FighterPose
import com.example.engine.StickmanArtEngine.FighterStyle
import com.example.engine.StickmanArtEngine.ImpactPalette
import com.example.engine.StickmanArtEngine.StageTheme
import com.example.engine.StickmanArtEngine.StickmanAppearanceSpec
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Multi-beat anime story & 2-fighter choreography sequencer.
 * Automatically sizes every beat so multi-move stories run >= 64 frames (~5.3–7s at 12 FPS),
 * includes two-sided rival counterplay (not a passive NPC), blends poses seamlessly across
 * beats without teleporting, and finishes with an extended cinematic finale.
 */
object StorySequenceEngine {

    const val MIN_STORY_FRAMES = 64
    const val MAX_STORY_FRAMES = 150

    enum class StoryBeatType(
        val label: String,
        val defaultFrames: Int,
        val hasImpactFlash: Boolean = false
    ) {
        WALK_IN("Walk In", 11),
        RUN_IN("Dash In", 10),
        CROSS_PUNCH("Punch", 12, hasImpactFlash = true),
        JAB_CROSS_COMBO("Combo", 15, hasImpactFlash = true),
        UPPERCUT("Uppercut", 13, hasImpactFlash = true),
        DOWN_SLAM("Down Slam", 14, hasImpactFlash = true),
        ROUNDHOUSE_KICK("Roundhouse", 13, hasImpactFlash = true),
        FLYING_KICK("Flying Kick", 13, hasImpactFlash = true),
        ENERGY_SLASH("Slash", 13, hasImpactFlash = true),
        POWER_CHARGE("Power Up", 12),
        ENERGY_BEAM("Beam Clash", 17, hasImpactFlash = true),
        HERO_LANDING("Hero Land", 12),
        BACKSTEP_DODGE("Dodge", 11),
        HIGH_JUMP("Jump", 12),
        FRIENDLY_WAVE("Wave", 10),
        RIVAL_COUNTER("P2 Counter", 14, hasImpactFlash = true),
        CONCLUSION_FINALE("Finale", 18, hasImpactFlash = false);

        companion object {
            fun fromName(raw: String): StoryBeatType? {
                val key = raw.trim().uppercase().replace("-", "_").replace(" ", "_")
                return when (key) {
                    "WALK", "WALK_CYCLE", "WALK_IN", "APPROACH" -> WALK_IN
                    "RUN", "RUN_SPRINT", "SPRINT", "DASH", "RUN_IN", "DASH_IN" -> RUN_IN
                    "PUNCH", "CROSS_PUNCH", "HOOK", "STRAIGHT", "HAYMAKER" -> CROSS_PUNCH
                    "COMBO", "JAB_CROSS_COMBO", "JAB_CROSS", "FLURRY" -> JAB_CROSS_COMBO
                    "UPPERCUT", "SHORYU", "RISING_PUNCH" -> UPPERCUT
                    "DOWN_SLAM", "SLAM", "METEOR_SLAM", "SPIKE", "SMASH_DOWN", "AIR_SLAM" -> DOWN_SLAM
                    "ROUNDHOUSE", "ROUNDHOUSE_KICK", "SPIN_KICK" -> ROUNDHOUSE_KICK
                    "FLYING_KICK", "JUMP_KICK", "DROPKICK", "KICK" -> FLYING_KICK
                    "ENERGY_SLASH", "SLASH", "SWORD_SLASH", "KATANA" -> ENERGY_SLASH
                    "POWER_CHARGE", "CHARGE", "POWER_UP", "AURA" -> POWER_CHARGE
                    "ENERGY_BEAM", "BEAM", "BEAM_CLASH", "KAMEHAMEHA", "LASER", "BLAST_BEAM", "FINAL_FLASH" -> ENERGY_BEAM
                    "HERO_LANDING", "LANDING" -> HERO_LANDING
                    "BACKSTEP_DODGE", "BACKSTEP", "DODGE", "EVADE" -> BACKSTEP_DODGE
                    "HIGH_JUMP", "JUMP", "LEAP", "FLIP" -> HIGH_JUMP
                    "FRIENDLY_WAVE", "WAVE" -> FRIENDLY_WAVE
                    "RIVAL_COUNTER", "COUNTER", "P2_COUNTER" -> RIVAL_COUNTER
                    "CONCLUSION", "FINALE", "CONCLUSION_FINALE", "OUTRO" -> CONCLUSION_FINALE
                    else -> entries.firstOrNull { it.name == key }
                }
            }
        }
    }

    data class StoryBeatSpec(
        val type: StoryBeatType,
        val frameCount: Int = type.defaultFrames,
        val palette: ImpactPalette? = null
    )

    private data class BeatTimeline(
        val fKeys: List<Triple<Float, EasingType, FighterPose>>,
        val rKeys: List<Triple<Float, EasingType, FighterPose>>,
        val hitT: Float,
        val label: String,
        val shakeIntensity: Float,
        val fxBuilder: (t: Float, fp: FighterPose, rp: FighterPose, palette: ImpactPalette, groundY: Float) -> List<VectorStroke>
    )

    private fun stageStrokesFor(theme: StageTheme): List<VectorStroke> = when (theme) {
        StageTheme.DOJO -> StickmanArtEngine.dojoStageStrokes()
        StageTheme.ROOFTOP -> StickmanArtEngine.rooftopNightStrokes()
        StageTheme.NEON_ARENA -> StickmanArtEngine.neonArenaStrokes()
        StageTheme.LIGHT_STUDIO -> StickmanArtEngine.cleanLightStageStrokes()
    }

    private fun groundYFor(theme: StageTheme): Float =
        if (theme == StageTheme.NEON_ARENA) 0.74f else 0.80f

    /** Layered Kamehameha-style anime energy beam shooting horizontally from striker toward clash point/target. */
    fun energyBeamVfx(
        originX: Float,
        originY: Float,
        targetX: Float,
        progress: Float,
        palette: ImpactPalette,
        alpha: Float = 1f,
        aspect: Float = StickmanArtEngine.DEFAULT_ASPECT
    ): List<VectorStroke> {
        val out = mutableListOf<VectorStroke>()
        val beamReach = (originX + (targetX - originX) * (progress * 3.0f).coerceIn(0.08f, 1f)).coerceAtMost(0.95f)
        val widthScale = when {
            progress < 0.18f -> 0.55f + (progress / 0.18f) * 0.65f
            progress > 0.76f -> (1f - (progress - 0.76f) / 0.24f).coerceIn(0.18f, 1f)
            else -> 1.0f + sin(progress * PI * 10.0).toFloat() * 0.12f
        }
        val halfH = 0.056f * widthScale

        out += StickmanArtEngine.filledRect(originX, originY - halfH * 1.45f, beamReach, originY + halfH * 1.45f, palette.primary, alpha * 0.34f)
        out += StickmanArtEngine.filledRect(originX, originY - halfH * 0.92f, beamReach, originY + halfH * 0.92f, palette.secondary, alpha * 0.88f)
        out += StickmanArtEngine.filledRect(originX, originY - halfH * 0.42f, beamReach, originY + halfH * 0.42f, 0xFFFFFFFF, alpha)

        val ringCount = 3
        val span = (beamReach - originX).coerceAtLeast(0.06f)
        for (k in 0 until ringCount) {
            val phase = ((progress * 2.8f + k.toFloat() / ringCount) % 1f)
            val rx = originX + span * phase
            out += StickmanArtEngine.ringStroke(
                cx = rx,
                cy = originY,
                rx = 0.018f / aspect,
                ry = halfH * 1.38f,
                color = if (k % 2 == 0) palette.ring else 0xFFFFFFFF,
                width = 0.012f,
                alpha = alpha * (1f - phase * 0.35f)
            )
        }

        out += StickmanArtEngine.impactStarburst(
            cx = originX,
            cy = originY,
            radiusY = halfH * 1.85f,
            primaryColor = palette.primary,
            secondaryColor = palette.secondary,
            coreColor = 0xFFFFFFFF,
            spikes = 10,
            alpha = alpha,
            phaseOffset = progress * 4.0
        )

        if (progress >= 0.22f) {
            val expP = ((progress - 0.22f) / 0.78f).coerceIn(0f, 1f)
            out += StickmanArtEngine.impactStarburst(
                cx = beamReach.coerceAtMost(0.95f),
                cy = originY,
                radiusY = 0.14f + expP * 0.08f,
                primaryColor = palette.primary,
                secondaryColor = palette.secondary,
                coreColor = 0xFFFFFFFF,
                spikes = 12,
                alpha = alpha,
                phaseOffset = -progress * 5.0
            )
            out += StickmanArtEngine.shockwaveRing(
                cx = beamReach.coerceAtMost(0.95f),
                cy = originY,
                radiusY = 0.09f + expP * 0.18f,
                color = palette.ring,
                alpha = alpha * 0.88f
            )
            out += StickmanArtEngine.hitSparks(beamReach.coerceAtMost(0.92f), originY, expP, palette.ring, alpha)
        }
        return out
    }

    /**
     * Expands multi-beat stories (2+ moves) into a true two-fighter duel with a counterattack
     * by Fighter 2 and an extended cinematic finale so stories run at least 64 frames (~5.3–7s @ 12 FPS).
     */
    fun expandTwoFighterStoryBeats(beats: List<StoryBeatSpec>): List<StoryBeatSpec> {
        if (beats.size < 2) return beats
        val list = beats.toMutableList()
        if (list.none { it.type == StoryBeatType.RIVAL_COUNTER }) {
            val hasPureCombat = list.any { it.type.hasImpactFlash }
            if (hasPureCombat) {
                val insertIdx = (list.size / 2).coerceIn(1, list.size)
                list.add(insertIdx, StoryBeatSpec(StoryBeatType.RIVAL_COUNTER, palette = ImpactPalette.FIRE))
            }
        }
        if (list.lastOrNull()?.type != StoryBeatType.CONCLUSION_FINALE) {
            list.add(StoryBeatSpec(StoryBeatType.CONCLUSION_FINALE))
        }
        val currentSum = list.sumOf { it.frameCount }
        if (currentSum < MIN_STORY_FRAMES) {
            val scale = MIN_STORY_FRAMES.toFloat() / currentSum.coerceAtLeast(1)
            val expanded = list.map { b ->
                val target = (b.frameCount * scale).roundToInt().coerceIn(8, 26)
                b.copy(frameCount = target)
            }.toMutableList()
            while (expanded.sumOf { it.frameCount } < MIN_STORY_FRAMES) {
                val minIdx = expanded.indices.minByOrNull { expanded[it].frameCount } ?: break
                if (expanded[minIdx].frameCount >= 26) break
                expanded[minIdx] = expanded[minIdx].copy(frameCount = expanded[minIdx].frameCount + 1)
            }
            return expanded
        }
        return list
    }

    /** Auto-sums recommended frames per beat, scaling gracefully if total exceeds [MAX_STORY_FRAMES]. */
    fun allocateFrameCounts(beats: List<StoryBeatSpec>): List<Int> {
        if (beats.isEmpty()) return emptyList()
        val raw = beats.map { it.frameCount.coerceIn(5, 26) }
        val total = raw.sum()
        if (total <= MAX_STORY_FRAMES) return raw
        val scale = MAX_STORY_FRAMES.toFloat() / total.toFloat()
        val scaled = raw.map { (it * scale).roundToInt().coerceAtLeast(5) }.toMutableList()
        while (scaled.sum() > MAX_STORY_FRAMES) {
            val maxIdx = scaled.indices.maxByOrNull { scaled[it] } ?: break
            if (scaled[maxIdx] <= 5) break
            scaled[maxIdx] -= 1
        }
        return scaled
    }

    /**
     * Smoothly transitions from [prevPose] into the start of [keys] over `[0f..blendWindow]`
     * WITHOUT dropping `keys[0]` or snapping/teleporting fighters between beats.
     */
    private fun blendIntoTimeline(
        prevPose: FighterPose?,
        keys: List<Triple<Float, EasingType, FighterPose>>,
        blendWindow: Float = 0.16f
    ): List<Triple<Float, EasingType, FighterPose>> {
        if (prevPose == null || keys.isEmpty()) return keys
        val safePrev = prevPose.copy(
            hipX = prevPose.hipX.coerceIn(0.14f, 0.86f),
            hipY = prevPose.hipY.coerceIn(0.16f, 0.72f)
        )
        val out = mutableListOf(Triple(0f, EasingType.SMOOTH_STEP, safePrev))
        keys.forEach { (t, easing, pose) ->
            val remappedT = (blendWindow + t.coerceIn(0f, 1f) * (1f - blendWindow)).coerceIn(0.01f, 1f)
            out += Triple(remappedT, easing, pose)
        }
        return out
    }

    private fun resolveFighterStyles(
        stageTheme: StageTheme,
        defaultPalette: ImpactPalette,
        appearance: StickmanAppearanceSpec?
    ): Pair<FighterStyle, FighterStyle> {
        if (appearance != null) {
            return StickmanArtEngine.buildFighterStyle(
                color = appearance.heroColor,
                bandColorArgb = appearance.bandColorArgb,
                withBands = appearance.withBands
            ) to StickmanArtEngine.buildFighterStyle(
                color = appearance.rivalColor,
                bandColorArgb = appearance.rivalBandColorArgb,
                withBands = appearance.withBands
            )
        }
        val striker = if (stageTheme.isDark) {
            StickmanArtEngine.LIGHT_STRIKER_STYLE.copy(accentColor = defaultPalette.primary)
        } else {
            StickmanArtEngine.STRIKER_STYLE.copy(accentColor = defaultPalette.primary)
        }
        val rival = if (stageTheme.isDark) StickmanArtEngine.LIGHT_RIVAL_STYLE else StickmanArtEngine.RIVAL_STYLE
        return striker to rival
    }

    fun buildStoryScene(
        beats: List<StoryBeatSpec>,
        fps: Int = 12,
        stageTheme: StageTheme = StageTheme.NEON_ARENA,
        defaultPalette: ImpactPalette = ImpactPalette.CYAN,
        includeImpactFlash: Boolean = true,
        appearance: StickmanAppearanceSpec? = null,
        expandStories: Boolean = true
    ): AnimationScene {
        val baseBeats = if (beats.isEmpty()) listOf(StoryBeatSpec(StoryBeatType.CROSS_PUNCH)) else beats
        val safeBeats = if (expandStories && baseBeats.size >= 2) {
            expandTwoFighterStoryBeats(baseBeats)
        } else {
            baseBeats
        }
        val counts = allocateFrameCounts(safeBeats)
        val bg = stageStrokesFor(stageTheme)
        val groundY = groundYFor(stageTheme)
        val (striker, rival) = resolveFighterStyles(stageTheme, defaultPalette, appearance)

        val showOpponentAny = safeBeats.any {
            it.type !in setOf(StoryBeatType.HERO_LANDING, StoryBeatType.HIGH_JUMP, StoryBeatType.FRIENDLY_WAVE)
        }

        val allFrames = mutableListOf<AnimationFrame>()
        val allEffects = mutableListOf<AppliedEffect>()
        var prevFighterPose: FighterPose? = null
        var prevRivalPose: FighterPose? = null
        var prevBeatType: StoryBeatType? = null

        safeBeats.forEachIndexed { beatIdx, beat ->
            val n = counts[beatIdx]
            val palette = beat.palette ?: defaultPaletteForBeat(beat.type, defaultPalette)
            val timeline = buildBeatTimeline(beat.type, prevBeatType, groundY)
            val hitLocalIdx = (timeline.hitT * (n - 1)).toInt().coerceIn(0, (n - 1).coerceAtLeast(0))
            val beatStartGlobalIdx = allFrames.size

            val blendedFKeys = blendIntoTimeline(prevFighterPose, timeline.fKeys)
            val blendedRKeys = blendIntoTimeline(prevRivalPose, timeline.rKeys)

            var lastFP = prevFighterPose ?: FighterPose()
            var lastRP = prevRivalPose ?: FighterPose()

            for (i in 0 until n) {
                val t = if (n <= 1) 1f else i.toFloat() / (n - 1)
                val fp = StickmanArtEngine.samplePoses(blendedFKeys, t).copy(scarfWave = (beatIdx * 10f) + t * 14f)
                val rp = StickmanArtEngine.samplePoses(blendedRKeys, t).copy(scarfWave = (beatIdx * 10f) + t * 14f + 1.1f)
                lastFP = fp
                lastRP = rp

                val isFlash = includeImpactFlash && beat.type.hasImpactFlash && i == hitLocalIdx
                val fx = timeline.fxBuilder(t, fp, rp, palette, groundY)

                val frameLabel = when {
                    i == 0 && beatIdx > 0 -> timeline.label
                    i == hitLocalIdx && beat.type.hasImpactFlash -> "${timeline.label}!"
                    beatIdx == 0 && i == 0 -> timeline.label
                    else -> ""
                }

                // Localized translucent Impact Flash over stage background (never white full-screen strobe flicker)
                val layers = buildList {
                    add(AnimationLayer(name = "Background", strokes = bg))
                    if (isFlash) {
                        val fj = StickmanArtEngine.solveJoints(fp, 1f)
                        val rj = StickmanArtEngine.solveJoints(rp, -1f)
                        val cx = when (beat.type) {
                            StoryBeatType.ENERGY_BEAM -> 0.56f
                            StoryBeatType.RIVAL_COUNTER -> fj.head.first.coerceIn(0.20f, 0.80f)
                            else -> ((fj.fFist.first + rj.head.first) * 0.5f).coerceIn(0.22f, 0.85f)
                        }
                        val cy = if (beat.type == StoryBeatType.ENERGY_BEAM) {
                            fp.hipY - 0.14f
                        } else {
                            ((fj.fFist.second + rj.head.second) * 0.5f).coerceIn(0.18f, 0.78f)
                        }
                        val flashStrokes = listOf(
                            StickmanArtEngine.filledOval(cx, cy, 0.20f, palette.ring, alpha = 0.26f)
                        ) + StickmanArtEngine.radialImpactLines(cx, cy, palette.ring, 0.62f, count = 16)
                        add(AnimationLayer(name = "Impact Flash", strokes = flashStrokes))
                    }
                    if (showOpponentAny) {
                        add(AnimationLayer(name = "Opponent", strokes = StickmanArtEngine.renderFighter(rp, rival, -1f, groundY, idPrefix = "opp_${beatIdx}_$i")))
                    }
                    add(AnimationLayer(name = "Fighter", strokes = StickmanArtEngine.renderFighter(fp, striker, 1f, groundY, idPrefix = "hero_${beatIdx}_$i")))
                    add(AnimationLayer(name = "Visual FX", strokes = fx))
                }

                allFrames += AnimationFrame(
                    durationMultiplier = 1,
                    label = frameLabel,
                    layers = layers
                )
            }

            if (timeline.shakeIntensity > 0f) {
                val shakeStart = beatStartGlobalIdx + hitLocalIdx
                val shakeEnd = (shakeStart + 2).coerceAtMost(allFrames.lastIndex)
                allEffects += AppliedEffect(
                    type = EffectType.SHAKE,
                    startFrame = shakeStart,
                    endFrame = shakeEnd,
                    intensity = timeline.shakeIntensity
                )
            }

            prevFighterPose = lastFP
            prevRivalPose = lastRP
            prevBeatType = beat.type
        }

        return AnimationScene(
            canvasWidth = 1280,
            canvasHeight = 720,
            fps = fps,
            backgroundColorArgb = stageTheme.bgColorArgb,
            frames = allFrames,
            effects = allEffects
        )
    }

    fun buildDownSlamScene(
        frameCount: Int = 14,
        fps: Int = 12,
        stageTheme: StageTheme = StageTheme.NEON_ARENA,
        palette: ImpactPalette = ImpactPalette.VIOLET,
        appearance: StickmanAppearanceSpec? = null
    ): AnimationScene = buildStoryScene(
        beats = listOf(StoryBeatSpec(StoryBeatType.DOWN_SLAM, frameCount = frameCount.coerceIn(8, 24), palette = palette)),
        fps = fps,
        stageTheme = stageTheme,
        defaultPalette = palette,
        appearance = appearance,
        expandStories = false
    )

    fun buildEnergyBeamScene(
        frameCount: Int = 16,
        fps: Int = 12,
        stageTheme: StageTheme = StageTheme.NEON_ARENA,
        palette: ImpactPalette = ImpactPalette.CYAN,
        appearance: StickmanAppearanceSpec? = null
    ): AnimationScene = buildStoryScene(
        beats = listOf(StoryBeatSpec(StoryBeatType.ENERGY_BEAM, frameCount = frameCount.coerceIn(8, 24), palette = palette)),
        fps = fps,
        stageTheme = stageTheme,
        defaultPalette = palette,
        appearance = appearance,
        expandStories = false
    )

    private fun defaultPaletteForBeat(type: StoryBeatType, fallback: ImpactPalette): ImpactPalette = when (type) {
        StoryBeatType.CROSS_PUNCH, StoryBeatType.JAB_CROSS_COMBO, StoryBeatType.RIVAL_COUNTER -> ImpactPalette.FIRE
        StoryBeatType.UPPERCUT, StoryBeatType.ENERGY_BEAM, StoryBeatType.ENERGY_SLASH -> ImpactPalette.CYAN
        StoryBeatType.DOWN_SLAM, StoryBeatType.HERO_LANDING -> ImpactPalette.VIOLET
        StoryBeatType.ROUNDHOUSE_KICK, StoryBeatType.POWER_CHARGE, StoryBeatType.CONCLUSION_FINALE -> ImpactPalette.GOLD
        else -> fallback
    }

    private fun buildBeatTimeline(
        type: StoryBeatType,
        prevType: StoryBeatType?,
        groundY: Float
    ): BeatTimeline = when (type) {
        StoryBeatType.WALK_IN -> BeatTimeline(
            fKeys = listOf(
                Triple(0f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.22f, hipY = 0.56f, torsoDeg = 8f, fHipDeg = 74f, bHipDeg = 108f)),
                Triple(0.5f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.30f, hipY = 0.54f, torsoDeg = 10f, fHipDeg = 108f, bHipDeg = 72f)),
                Triple(1f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.35f, hipY = 0.56f, torsoDeg = 8f, fHipDeg = 78f, bHipDeg = 102f))
            ),
            rKeys = listOf(
                Triple(0f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.72f, hipY = 0.56f, torsoDeg = 8f, fShoulderDeg = 28f, fElbowDeg = -102f, fHipDeg = 106f, bHipDeg = 74f)),
                Triple(0.5f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.66f, hipY = 0.54f, torsoDeg = 12f, fShoulderDeg = 20f, fElbowDeg = -108f, fHipDeg = 74f, bHipDeg = 106f)),
                Triple(1f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.62f, hipY = 0.56f, torsoDeg = 10f, fShoulderDeg = 18f, fElbowDeg = -108f))
            ),
            hitT = 0.5f,
            label = "Face Off",
            shakeIntensity = 0f,
            fxBuilder = { _, fp, rp, _, gy ->
                StickmanArtEngine.dustCloud(fp.hipX - 0.04f, gy - 0.01f, 0.55f, alpha = 0.45f) +
                    StickmanArtEngine.dustCloud(rp.hipX + 0.04f, gy - 0.01f, 0.55f, alpha = 0.45f)
            }
        )

        StoryBeatType.RUN_IN -> BeatTimeline(
            fKeys = listOf(
                Triple(0f, EasingType.EASE_IN, FighterPose(hipX = 0.18f, hipY = 0.54f, torsoDeg = 26f, fHipDeg = 60f, fKneeDeg = 42f, bHipDeg = 132f, bKneeDeg = 22f)),
                Triple(0.55f, EasingType.EASE_OUT, FighterPose(hipX = 0.31f, hipY = 0.52f, torsoDeg = 28f, fHipDeg = 122f, fKneeDeg = 32f, bHipDeg = 54f, bKneeDeg = 44f)),
                Triple(1f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.38f, hipY = 0.56f, torsoDeg = 12f, fHipDeg = 56f, bHipDeg = 126f))
            ),
            rKeys = listOf(
                Triple(0f, EasingType.EASE_IN, FighterPose(hipX = 0.74f, hipY = 0.55f, torsoDeg = 20f, fHipDeg = 64f, bHipDeg = 124f)),
                Triple(0.55f, EasingType.EASE_OUT, FighterPose(hipX = 0.65f, hipY = 0.54f, torsoDeg = 22f, fShoulderDeg = 14f, fElbowDeg = -112f)),
                Triple(1f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.60f, hipY = 0.56f, torsoDeg = 12f, fShoulderDeg = 12f, fElbowDeg = -110f))
            ),
            hitT = 0.55f,
            label = "Clash Dash",
            shakeIntensity = 0f,
            fxBuilder = { t, fp, rp, pal, gy ->
                StickmanArtEngine.speedLines(1f, pal.ring, 0.68f) +
                    if (t > 0.3f) {
                        StickmanArtEngine.dustCloud(fp.hipX - 0.08f, gy - 0.01f, 0.8f, alpha = 0.68f) +
                            StickmanArtEngine.dustCloud(rp.hipX + 0.08f, gy - 0.01f, 0.75f, alpha = 0.62f)
                    } else emptyList()
            }
        )

        StoryBeatType.CROSS_PUNCH -> BeatTimeline(
            fKeys = listOf(
                Triple(0.00f, EasingType.EASE_IN, FighterPose(hipX = 0.32f, hipY = 0.56f, torsoDeg = 8f, fShoulderDeg = 28f, fElbowDeg = -102f, bShoulderDeg = 12f, bElbowDeg = -96f)),
                Triple(0.24f, EasingType.EASE_IN, FighterPose(hipX = 0.35f, hipY = 0.59f, torsoDeg = -20f, fShoulderDeg = 158f, fElbowDeg = -112f, bShoulderDeg = 16f, bElbowDeg = -92f, fHipDeg = 56f, fKneeDeg = 38f, bHipDeg = 132f, bKneeDeg = 14f)),
                Triple(0.44f, EasingType.EASE_OUT, FighterPose(hipX = 0.44f, hipY = 0.57f, torsoDeg = 28f, fShoulderDeg = -8f, fElbowDeg = 2f, bShoulderDeg = 152f, bElbowDeg = -64f, fHipDeg = 46f, fKneeDeg = 40f, bHipDeg = 142f, bKneeDeg = 4f, fistScale = 1.65f)),
                Triple(0.76f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.41f, hipY = 0.57f, torsoDeg = 16f, fShoulderDeg = 12f, fElbowDeg = -46f, fistScale = 1.25f)),
                Triple(1.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.38f, hipY = 0.56f, torsoDeg = 10f, fShoulderDeg = 26f, fElbowDeg = -92f))
            ),
            rKeys = listOf(
                // Fighter 2 lunges with a jab that clashes/gets beaten cleanly
                Triple(0.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.61f, hipY = 0.56f, torsoDeg = 12f, fShoulderDeg = 16f, fElbowDeg = -104f)),
                Triple(0.26f, EasingType.EASE_IN, FighterPose(hipX = 0.58f, hipY = 0.56f, torsoDeg = 20f, fShoulderDeg = -6f, fElbowDeg = -14f, bShoulderDeg = 18f, bElbowDeg = -102f)),
                Triple(0.54f, EasingType.EASE_OUT, FighterPose(hipX = 0.66f, hipY = 0.55f, torsoDeg = -32f, headTiltDeg = -24f, fShoulderDeg = -46f, bShoulderDeg = -22f)),
                Triple(1.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.63f, hipY = 0.56f, torsoDeg = 6f, fShoulderDeg = 14f, fElbowDeg = -106f))
            ),
            hitT = 0.44f,
            label = "Punch",
            shakeIntensity = 0.85f,
            fxBuilder = { t, fp, rp, pal, gy ->
                val fj = StickmanArtEngine.solveJoints(fp, 1f)
                val rj = StickmanArtEngine.solveJoints(rp, -1f)
                val cx = (fj.fFist.first + rj.head.first) * 0.5f
                val cy = (fj.fFist.second + rj.head.second) * 0.5f
                val out = mutableListOf<VectorStroke>()
                if (t in 0.24f..0.48f) {
                    out += StickmanArtEngine.punchSmear(fj.shoulder.first, fj.shoulder.second, fj.fFist.first, fj.fFist.second, pal.secondary, pal.core, 0.9f)
                    out += StickmanArtEngine.speedLines(1f, pal.secondary, 0.68f)
                }
                if (t in 0.40f..0.72f) {
                    val p = ((t - 0.40f) / 0.32f).coerceIn(0f, 1f)
                    out += StickmanArtEngine.impactStarburst(cx, cy, 0.11f + p * 0.08f, pal.primary, pal.secondary, pal.core, alpha = 1f - p * 0.68f)
                    out += StickmanArtEngine.shockwaveRing(cx, cy, 0.06f + p * 0.17f, pal.ring, 1f - p * 0.7f)
                    out += StickmanArtEngine.hitSparks(cx, cy, p, pal.ring, 1f - p * 0.55f)
                }
                if (t > 0.52f) out += StickmanArtEngine.dustCloud(rp.hipX + 0.03f, gy - 0.01f, 0.75f, alpha = 0.6f)
                out
            }
        )

        StoryBeatType.JAB_CROSS_COMBO -> BeatTimeline(
            fKeys = listOf(
                Triple(0.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.32f, hipY = 0.56f, torsoDeg = 8f)),
                Triple(0.24f, EasingType.EASE_OUT, FighterPose(hipX = 0.41f, hipY = 0.56f, torsoDeg = 18f, fShoulderDeg = -4f, fElbowDeg = 2f, fistScale = 1.4f)),
                Triple(0.42f, EasingType.EASE_IN, FighterPose(hipX = 0.36f, hipY = 0.59f, torsoDeg = -22f, fShoulderDeg = 160f, fElbowDeg = -114f, bShoulderDeg = 14f, bElbowDeg = -88f)),
                Triple(0.64f, EasingType.EASE_OUT, FighterPose(hipX = 0.45f, hipY = 0.57f, torsoDeg = 28f, fShoulderDeg = -10f, fElbowDeg = 2f, fistScale = 1.72f)),
                Triple(1.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.39f, hipY = 0.56f, torsoDeg = 10f))
            ),
            rKeys = listOf(
                // Fighter 2 blocks first jab with cross-guard, tries counter, eats heavy cross!
                Triple(0.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.60f, hipY = 0.56f, fShoulderDeg = -24f, fElbowDeg = -112f)),
                Triple(0.28f, EasingType.EASE_OUT, FighterPose(hipX = 0.63f, hipY = 0.57f, torsoDeg = -12f, fShoulderDeg = -32f, fElbowDeg = -110f, bShoulderDeg = -22f, bElbowDeg = -112f)),
                Triple(0.46f, EasingType.EASE_IN, FighterPose(hipX = 0.60f, hipY = 0.56f, torsoDeg = 14f, fShoulderDeg = 6f, fElbowDeg = -34f)),
                Triple(0.68f, EasingType.EASE_OUT, FighterPose(hipX = 0.70f, hipY = 0.54f, torsoDeg = -40f, headTiltDeg = -30f)),
                Triple(1.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.68f, hipY = 0.56f, torsoDeg = -14f, fShoulderDeg = 18f, fElbowDeg = -104f))
            ),
            hitT = 0.64f,
            label = "Combo",
            shakeIntensity = 0.90f,
            fxBuilder = { t, fp, rp, pal, gy ->
                val fj = StickmanArtEngine.solveJoints(fp, 1f)
                val out = mutableListOf<VectorStroke>()
                if (t in 0.20f..0.38f) {
                    out += StickmanArtEngine.impactStarburst(fj.fFist.first, fj.fFist.second, 0.085f, pal.secondary, pal.primary, 0xFFFFFFFF, alpha = 0.9f)
                }
                if (t in 0.58f..0.85f) {
                    val p = ((t - 0.58f) / 0.27f).coerceIn(0f, 1f)
                    out += StickmanArtEngine.impactStarburst(fj.fFist.first, fj.fFist.second, 0.13f + p * 0.08f, pal.primary, pal.secondary, 0xFFFFFFFF, alpha = 1f - p * 0.65f)
                    out += StickmanArtEngine.shockwaveRing(fj.fFist.first, fj.fFist.second, 0.07f + p * 0.19f, pal.ring, 1f - p * 0.7f)
                    out += StickmanArtEngine.hitSparks(fj.fFist.first, fj.fFist.second, p, pal.ring, 1f - p * 0.55f)
                    out += StickmanArtEngine.dustCloud(rp.hipX + 0.04f, gy - 0.01f, 0.85f, alpha = 0.65f)
                }
                out
            }
        )

        StoryBeatType.UPPERCUT -> BeatTimeline(
            fKeys = listOf(
                Triple(0.00f, EasingType.EASE_IN, FighterPose(hipX = 0.36f, hipY = 0.56f, torsoDeg = 8f)),
                Triple(0.26f, EasingType.EASE_IN, FighterPose(hipX = 0.42f, hipY = 0.66f, torsoDeg = 24f, fShoulderDeg = 112f, fElbowDeg = -46f, fHipDeg = 42f, fKneeDeg = 72f, bHipDeg = 138f, bKneeDeg = 28f)),
                Triple(0.50f, EasingType.EASE_OUT, FighterPose(hipX = 0.49f, hipY = 0.38f, torsoDeg = -16f, headTiltDeg = -18f, fShoulderDeg = -92f, fElbowDeg = -18f, bShoulderDeg = 118f, bElbowDeg = -40f, fHipDeg = 72f, fKneeDeg = 44f, bHipDeg = 110f, bKneeDeg = 12f, fistScale = 1.65f)),
                Triple(0.76f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.49f, hipY = 0.42f, torsoDeg = -10f, fShoulderDeg = -84f, fElbowDeg = -28f, fistScale = 1.3f)),
                Triple(1.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.46f, hipY = 0.46f, torsoDeg = -4f, fShoulderDeg = -60f, fElbowDeg = -34f))
            ),
            rKeys = listOf(
                Triple(0.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.62f, hipY = 0.56f, torsoDeg = 14f, fShoulderDeg = 10f, fElbowDeg = -80f)),
                Triple(0.42f, EasingType.EASE_OUT, FighterPose(hipX = 0.61f, hipY = 0.56f, torsoDeg = 10f, fShoulderDeg = -6f, fElbowDeg = -36f)),
                Triple(0.70f, EasingType.EASE_OUT, FighterPose(hipX = 0.66f, hipY = 0.25f, torsoDeg = -46f, headTiltDeg = -34f, fShoulderDeg = -52f, bShoulderDeg = -32f, fHipDeg = 92f, bHipDeg = 112f)),
                Triple(1.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.68f, hipY = 0.24f, torsoDeg = -56f, headTiltDeg = -28f, fShoulderDeg = -65f, bShoulderDeg = -45f, fHipDeg = 102f, bHipDeg = 118f))
            ),
            hitT = 0.50f,
            label = "Uppercut",
            shakeIntensity = 0.90f,
            fxBuilder = { t, fp, _, pal, gy ->
                val fj = StickmanArtEngine.solveJoints(fp, 1f)
                val out = mutableListOf<VectorStroke>()
                if (t in 0.36f..0.78f) {
                    val p = ((t - 0.36f) / 0.42f).coerceIn(0f, 1f)
                    out += StickmanArtEngine.chalkWaveSlash(fj.fFist.first - 0.02f, fj.fFist.second + 0.08f, 0.95f, 1f - p * 0.58f, pal.ring)
                    out += StickmanArtEngine.impactStarburst(fj.fFist.first, fj.fFist.second, 0.12f + p * 0.07f, pal.primary, pal.secondary, pal.core, alpha = 1f - p * 0.65f)
                    out += StickmanArtEngine.shockwaveRing(0.49f, gy - 0.02f, 0.16f + p * 0.22f, pal.ring, 1f - p * 0.72f, flatY = 0.25f)
                    out += StickmanArtEngine.hitSparks(fj.fFist.first, fj.fFist.second, p, pal.ring, 1f - p * 0.55f)
                }
                out
            }
        )

        StoryBeatType.DOWN_SLAM -> {
            val rivalAirStart = if (prevType == StoryBeatType.UPPERCUT) {
                FighterPose(hipX = 0.68f, hipY = 0.24f, torsoDeg = -56f, headTiltDeg = -28f)
            } else {
                FighterPose(hipX = 0.66f, hipY = 0.32f, torsoDeg = -32f, headTiltDeg = -18f)
            }
            BeatTimeline(
                fKeys = listOf(
                    Triple(0.00f, EasingType.EASE_IN, FighterPose(hipX = 0.48f, hipY = 0.38f, torsoDeg = -12f, fShoulderDeg = -84f)),
                    Triple(0.30f, EasingType.EASE_IN, FighterPose(hipX = 0.58f, hipY = 0.16f, torsoDeg = -18f, fShoulderDeg = -128f, fElbowDeg = -22f, bShoulderDeg = -118f, bElbowDeg = -26f, fHipDeg = 60f, fKneeDeg = 76f, bHipDeg = 122f, bKneeDeg = 42f, fistScale = 1.45f)),
                    Triple(0.56f, EasingType.EASE_OUT, FighterPose(hipX = 0.56f, hipY = 0.45f, torsoDeg = 44f, headTiltDeg = 20f, fShoulderDeg = 68f, fElbowDeg = 4f, bShoulderDeg = 58f, bElbowDeg = 8f, fHipDeg = 58f, fKneeDeg = 62f, bHipDeg = 124f, bKneeDeg = 32f, fistScale = 1.75f)),
                    Triple(1.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.36f, hipY = 0.58f, torsoDeg = 14f, fShoulderDeg = 34f, fElbowDeg = -86f, bShoulderDeg = 48f, bElbowDeg = -82f))
                ),
                rKeys = listOf(
                    Triple(0.00f, EasingType.SMOOTH_STEP, rivalAirStart),
                    Triple(0.30f, EasingType.EASE_IN, FighterPose(hipX = 0.66f, hipY = 0.22f, torsoDeg = -58f, headTiltDeg = -20f)),
                    Triple(0.56f, EasingType.EASE_OUT, FighterPose(hipX = 0.72f, hipY = 0.68f, torsoDeg = -76f, headTiltDeg = 12f, fHipDeg = 38f, fKneeDeg = 68f, bHipDeg = 142f, bKneeDeg = 18f)),
                    Triple(0.80f, EasingType.EASE_OUT, FighterPose(hipX = 0.74f, hipY = 0.52f, torsoDeg = -28f, headTiltDeg = -14f)),
                    Triple(1.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.76f, hipY = 0.57f, torsoDeg = 8f, fShoulderDeg = 22f, fElbowDeg = -96f))
                ),
                hitT = 0.56f,
                label = "Slam",
                shakeIntensity = 0.96f,
                fxBuilder = { t, fp, rp, pal, gy ->
                    val out = mutableListOf<VectorStroke>()
                    if (t in 0.26f..0.58f) {
                        out += StickmanArtEngine.lineStroke(listOf(0.58f to (fp.hipY - 0.14f), 0.66f to (rp.hipY + 0.08f)), pal.primary, 0.015f, 0.80f)
                        out += StickmanArtEngine.lineStroke(listOf(0.68f to (fp.hipY - 0.18f), 0.72f to (rp.hipY + 0.10f)), pal.ring, 0.012f, 0.74f)
                    }
                    if (t in 0.52f..0.88f) {
                        val p = ((t - 0.52f) / 0.36f).coerceIn(0f, 1f)
                        out += StickmanArtEngine.shockwaveRing(0.72f, gy, 0.14f + p * 0.38f, pal.ring, 1f - p * 0.76f, flatY = 0.22f)
                        out += StickmanArtEngine.impactStarburst(0.72f, gy - 0.06f, 0.14f + p * 0.08f, pal.primary, pal.secondary, 0xFFFFFFFF, spikes = 14, alpha = 1f - p * 0.66f)
                        out += StickmanArtEngine.dustCloud(0.60f - p * 0.14f, gy - 0.01f, 0.95f + p * 0.65f, alpha = 1f - p * 0.72f)
                        out += StickmanArtEngine.dustCloud(0.84f + p * 0.10f, gy - 0.01f, 0.95f + p * 0.65f, alpha = 1f - p * 0.72f)
                        out += StickmanArtEngine.lightningBolt(0.72f, 0.06f, gy, pal.primary, (1f - p) * 0.85f)
                    }
                    out
                }
            )
        }

        StoryBeatType.ROUNDHOUSE_KICK -> BeatTimeline(
            fKeys = listOf(
                Triple(0.00f, EasingType.EASE_IN, FighterPose(hipX = 0.34f, hipY = 0.56f, torsoDeg = 8f)),
                Triple(0.24f, EasingType.EASE_IN, FighterPose(hipX = 0.38f, hipY = 0.55f, torsoDeg = -18f, fHipDeg = 22f, fKneeDeg = 92f, bHipDeg = 96f, bKneeDeg = 10f)),
                Triple(0.48f, EasingType.EASE_OUT, FighterPose(hipX = 0.44f, hipY = 0.53f, torsoDeg = -34f, headTiltDeg = 18f, fHipDeg = -14f, fKneeDeg = 4f, bHipDeg = 98f, bKneeDeg = 8f)),
                Triple(1.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.36f, hipY = 0.56f, torsoDeg = 8f))
            ),
            rKeys = listOf(
                Triple(0.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.62f, hipY = 0.56f, fShoulderDeg = -20f, fElbowDeg = -108f)),
                Triple(0.42f, EasingType.EASE_OUT, FighterPose(hipX = 0.62f, hipY = 0.57f, torsoDeg = -8f, fShoulderDeg = -28f, fElbowDeg = -112f)),
                Triple(0.68f, EasingType.EASE_OUT, FighterPose(hipX = 0.72f, hipY = 0.52f, torsoDeg = -40f, headTiltDeg = -30f)),
                Triple(1.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.72f, hipY = 0.56f, torsoDeg = 8f, fShoulderDeg = 24f, fElbowDeg = -100f))
            ),
            hitT = 0.48f,
            label = "Kick",
            shakeIntensity = 0.88f,
            fxBuilder = { t, fp, rp, pal, _ ->
                val fj = StickmanArtEngine.solveJoints(fp, 1f)
                val rj = StickmanArtEngine.solveJoints(rp, -1f)
                val cx = (fj.fFoot.first + rj.head.first) * 0.5f
                val cy = (fj.fFoot.second + rj.head.second) * 0.5f
                val out = mutableListOf<VectorStroke>()
                if (t in 0.34f..0.52f) out += StickmanArtEngine.chalkWaveSlash(fj.fFoot.first - 0.04f, fj.fFoot.second + 0.03f, 1f, 0.88f, pal.secondary)
                if (t in 0.44f..0.72f) {
                    val p = ((t - 0.44f) / 0.28f).coerceIn(0f, 1f)
                    out += StickmanArtEngine.impactStarburst(cx, cy, 0.12f + p * 0.08f, pal.primary, pal.secondary, 0xFFFFFFFF, alpha = 1f - p * 0.65f)
                    out += StickmanArtEngine.shockwaveRing(cx, cy, 0.07f + p * 0.18f, pal.ring, 1f - p * 0.7f)
                    out += StickmanArtEngine.hitSparks(cx, cy, p, pal.ring, 1f - p * 0.5f)
                }
                out
            }
        )

        StoryBeatType.FLYING_KICK -> BeatTimeline(
            fKeys = listOf(
                Triple(0.00f, EasingType.EASE_IN, FighterPose(hipX = 0.24f, hipY = 0.58f, torsoDeg = 18f, fHipDeg = 52f, fKneeDeg = 55f)),
                Triple(0.38f, EasingType.EASE_OUT, FighterPose(hipX = 0.42f, hipY = 0.41f, torsoDeg = -22f, fHipDeg = -8f, fKneeDeg = 4f, bHipDeg = 88f, bKneeDeg = 72f)),
                Triple(0.62f, EasingType.EASE_OUT, FighterPose(hipX = 0.48f, hipY = 0.43f, torsoDeg = -26f, fHipDeg = -6f, fKneeDeg = 2f)),
                Triple(1.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.36f, hipY = 0.56f, torsoDeg = 8f))
            ),
            rKeys = listOf(
                Triple(0.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.66f, hipY = 0.56f, torsoDeg = 10f)),
                Triple(0.42f, EasingType.EASE_OUT, FighterPose(hipX = 0.66f, hipY = 0.56f, fShoulderDeg = -28f, fElbowDeg = -108f)),
                Triple(0.72f, EasingType.EASE_OUT, FighterPose(hipX = 0.76f, hipY = 0.54f, torsoDeg = -38f, headTiltDeg = -26f)),
                Triple(1.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.72f, hipY = 0.56f, torsoDeg = 6f, fShoulderDeg = 24f, fElbowDeg = -102f))
            ),
            hitT = 0.48f,
            label = "Fly Kick",
            shakeIntensity = 0.85f,
            fxBuilder = { t, fp, rp, pal, _ ->
                val fj = StickmanArtEngine.solveJoints(fp, 1f)
                val rj = StickmanArtEngine.solveJoints(rp, -1f)
                val out = mutableListOf<VectorStroke>()
                if (t in 0.22f..0.60f) out += StickmanArtEngine.speedLines(1f, pal.ring, 0.72f)
                if (t in 0.44f..0.74f) {
                    val p = ((t - 0.44f) / 0.30f).coerceIn(0f, 1f)
                    val cx = (fj.fFoot.first + rj.shoulder.first) * 0.5f
                    val cy = (fj.fFoot.second + rj.shoulder.second) * 0.5f
                    out += StickmanArtEngine.impactStarburst(cx, cy, 0.12f + p * 0.07f, pal.primary, pal.secondary, 0xFFFFFFFF, alpha = 1f - p * 0.65f)
                    out += StickmanArtEngine.shockwaveRing(cx, cy, 0.07f + p * 0.19f, pal.ring, 1f - p * 0.75f)
                }
                out
            }
        )

        StoryBeatType.ENERGY_SLASH -> BeatTimeline(
            fKeys = listOf(
                Triple(0.00f, EasingType.EASE_IN, FighterPose(hipX = 0.32f, hipY = 0.54f, torsoDeg = -14f, fShoulderDeg = -114f, fElbowDeg = -25f)),
                Triple(0.42f, EasingType.EASE_OUT, FighterPose(hipX = 0.44f, hipY = 0.55f, torsoDeg = 24f, fShoulderDeg = 18f, fElbowDeg = 4f, fistScale = 1.32f)),
                Triple(1.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.36f, hipY = 0.56f, torsoDeg = 6f))
            ),
            rKeys = listOf(
                Triple(0.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.66f, hipY = 0.56f)),
                Triple(0.46f, EasingType.EASE_OUT, FighterPose(hipX = 0.73f, hipY = 0.54f, torsoDeg = -32f, fShoulderDeg = -26f, fElbowDeg = -104f)),
                Triple(1.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.72f, hipY = 0.56f, torsoDeg = 4f))
            ),
            hitT = 0.42f,
            label = "Slash",
            shakeIntensity = 0.80f,
            fxBuilder = { t, _, _, pal, _ ->
                if (t in 0.28f..0.92f) {
                    val p = ((t - 0.28f) / 0.64f).coerceIn(0f, 1f)
                    StickmanArtEngine.chalkWaveSlash(0.52f + p * 0.24f, 0.46f, 1.0f + p * 0.3f, 1f - p * 0.6f, pal.ring)
                } else emptyList()
            }
        )

        StoryBeatType.POWER_CHARGE -> BeatTimeline(
            fKeys = listOf(
                Triple(0.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.30f, hipY = 0.58f, torsoDeg = 10f, fShoulderDeg = 35f, fElbowDeg = -85f, bShoulderDeg = 55f, bElbowDeg = -85f, fHipDeg = 60f, fKneeDeg = 42f, bHipDeg = 122f, bKneeDeg = 34f)),
                Triple(0.50f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.30f, hipY = 0.60f, torsoDeg = -6f, headTiltDeg = -14f, fShoulderDeg = 40f, fElbowDeg = -92f, bShoulderDeg = 60f, bElbowDeg = -92f, fHipDeg = 58f, fKneeDeg = 46f, bHipDeg = 124f, bKneeDeg = 38f)),
                Triple(1.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.28f, hipY = 0.58f, torsoDeg = 4f, fShoulderDeg = 115f, fElbowDeg = -58f, bShoulderDeg = 125f, bElbowDeg = -52f))
            ),
            rKeys = listOf(
                // Both fighters power up side-to-side before clashing!
                Triple(0.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.72f, hipY = 0.58f, torsoDeg = 10f, fShoulderDeg = 35f, fElbowDeg = -85f)),
                Triple(0.50f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.72f, hipY = 0.60f, torsoDeg = -8f, headTiltDeg = -12f, fShoulderDeg = 42f, fElbowDeg = -92f, bShoulderDeg = 56f, bElbowDeg = -90f)),
                Triple(1.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.72f, hipY = 0.58f, torsoDeg = 6f, fShoulderDeg = 112f, fElbowDeg = -58f))
            ),
            hitT = 0.5f,
            label = "Double Charge",
            shakeIntensity = 0.62f,
            fxBuilder = { t, fp, rp, pal, gy ->
                val pulse = sin(t * PI * 4.0).toFloat()
                listOf(
                    StickmanArtEngine.filledOval(fp.hipX, fp.hipY - 0.04f, 0.28f + pulse * 0.04f, pal.secondary, 0.28f, stretchX = 0.65f),
                    StickmanArtEngine.ringStroke(fp.hipX, gy, 0.14f + (t * 0.16f % 0.14f), 0.036f, pal.ring, 0.015f, 0.78f),
                    StickmanArtEngine.filledOval(rp.hipX, rp.hipY - 0.04f, 0.26f - pulse * 0.04f, ImpactPalette.FIRE.primary, 0.24f, stretchX = 0.65f),
                    StickmanArtEngine.ringStroke(rp.hipX, gy, 0.13f + (t * 0.16f % 0.14f), 0.034f, ImpactPalette.FIRE.ring, 0.014f, 0.72f)
                ) + StickmanArtEngine.lightningBolt(fp.hipX - 0.08f, 0.16f, gy, pal.ring, 0.76f) +
                    StickmanArtEngine.lightningBolt(rp.hipX + 0.08f, 0.18f, gy, ImpactPalette.FIRE.ring, 0.72f)
            }
        )

        StoryBeatType.RIVAL_COUNTER -> BeatTimeline(
            fKeys = listOf(
                Triple(0.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.42f, hipY = 0.56f, torsoDeg = 10f, fShoulderDeg = 22f, fElbowDeg = -96f)),
                Triple(0.32f, EasingType.EASE_OUT, FighterPose(hipX = 0.43f, hipY = 0.56f, torsoDeg = 6f, fShoulderDeg = -28f, fElbowDeg = -108f)),
                Triple(0.56f, EasingType.EASE_OUT, FighterPose(hipX = 0.30f, hipY = 0.54f, torsoDeg = -34f, headTiltDeg = -28f, fShoulderDeg = -46f, bShoulderDeg = -20f)),
                Triple(1.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.32f, hipY = 0.56f, torsoDeg = 8f, fShoulderDeg = 28f, fElbowDeg = -100f))
            ),
            rKeys = listOf(
                Triple(0.00f, EasingType.EASE_IN, FighterPose(hipX = 0.66f, hipY = 0.56f, torsoDeg = 12f, fShoulderDeg = 20f, fElbowDeg = -104f)),
                Triple(0.24f, EasingType.EASE_IN, FighterPose(hipX = 0.62f, hipY = 0.58f, torsoDeg = -22f, fShoulderDeg = 152f, fElbowDeg = -104f, bShoulderDeg = 18f)),
                Triple(0.50f, EasingType.EASE_OUT, FighterPose(hipX = 0.54f, hipY = 0.55f, torsoDeg = 28f, fShoulderDeg = -10f, fElbowDeg = 2f, fistScale = 1.65f)),
                Triple(0.76f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.58f, hipY = 0.56f, torsoDeg = 12f, fShoulderDeg = 18f, fElbowDeg = -84f)),
                Triple(1.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.64f, hipY = 0.56f, torsoDeg = 8f, fShoulderDeg = 24f, fElbowDeg = -102f))
            ),
            hitT = 0.50f,
            label = "P2 Counter",
            shakeIntensity = 0.90f,
            fxBuilder = { t, fp, rp, _, gy ->
                val fj = StickmanArtEngine.solveJoints(fp, 1f)
                val rj = StickmanArtEngine.solveJoints(rp, -1f)
                val cx = (rj.fFist.first + fj.head.first) * 0.5f
                val cy = (rj.fFist.second + fj.head.second) * 0.5f
                val pal = ImpactPalette.FIRE
                val out = mutableListOf<VectorStroke>()
                if (t in 0.30f..0.52f) {
                    out += StickmanArtEngine.punchSmear(rj.shoulder.first, rj.shoulder.second, rj.fFist.first, rj.fFist.second, pal.secondary, pal.core, 0.92f)
                    out += StickmanArtEngine.speedLines(-1f, pal.secondary, 0.7f)
                }
                if (t in 0.46f..0.76f) {
                    val p = ((t - 0.46f) / 0.30f).coerceIn(0f, 1f)
                    out += StickmanArtEngine.impactStarburst(cx, cy, 0.12f + p * 0.08f, pal.primary, pal.secondary, 0xFFFFFFFF, alpha = 1f - p * 0.65f)
                    out += StickmanArtEngine.shockwaveRing(cx, cy, 0.07f + p * 0.18f, pal.ring, 1f - p * 0.7f)
                    out += StickmanArtEngine.hitSparks(cx, cy, p, pal.ring, 1f - p * 0.55f)
                    out += StickmanArtEngine.dustCloud(fp.hipX - 0.04f, gy - 0.01f, 0.8f, alpha = 0.6f)
                }
                out
            }
        )

        StoryBeatType.ENERGY_BEAM -> BeatTimeline(
            fKeys = listOf(
                Triple(0.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.25f, hipY = 0.58f, torsoDeg = -12f, fShoulderDeg = 135f, fElbowDeg = -64f, bShoulderDeg = 148f, bElbowDeg = -58f, fHipDeg = 54f, fKneeDeg = 46f, bHipDeg = 128f, bKneeDeg = 32f)),
                Triple(0.28f, EasingType.EASE_IN, FighterPose(hipX = 0.22f, hipY = 0.60f, torsoDeg = -16f, headTiltDeg = -8f, fShoulderDeg = 145f, fElbowDeg = -52f, bShoulderDeg = 158f, bElbowDeg = -46f, fHipDeg = 50f, fKneeDeg = 48f, bHipDeg = 130f, bKneeDeg = 34f, fistScale = 1.4f)),
                Triple(0.42f, EasingType.EASE_OUT, FighterPose(hipX = 0.25f, hipY = 0.57f, torsoDeg = 22f, fShoulderDeg = 2f, fElbowDeg = 2f, bShoulderDeg = 8f, bElbowDeg = 4f, fHipDeg = 48f, fKneeDeg = 42f, bHipDeg = 138f, bKneeDeg = 14f, fistScale = 1.6f)),
                Triple(0.84f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.26f, hipY = 0.57f, torsoDeg = 20f, fShoulderDeg = 0f, fElbowDeg = 4f, bShoulderDeg = 6f, bElbowDeg = 6f, fHipDeg = 48f, fKneeDeg = 42f, bHipDeg = 138f, bKneeDeg = 14f, fistScale = 1.45f)),
                Triple(1.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.28f, hipY = 0.56f, torsoDeg = 8f, fShoulderDeg = 24f, fElbowDeg = -64f))
            ),
            rKeys = listOf(
                // Fighter 2 charges and fires a counter beam before losing the struggle cleanly inside screen bounds!
                Triple(0.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.74f, hipY = 0.58f, torsoDeg = -10f, fShoulderDeg = 132f, fElbowDeg = -60f, bShoulderDeg = 142f, bElbowDeg = -56f)),
                Triple(0.36f, EasingType.EASE_OUT, FighterPose(hipX = 0.74f, hipY = 0.57f, torsoDeg = 20f, fShoulderDeg = 2f, fElbowDeg = 2f, bShoulderDeg = 8f, bElbowDeg = 4f, fistScale = 1.45f)),
                Triple(0.72f, EasingType.EASE_IN, FighterPose(hipX = 0.80f, hipY = 0.54f, torsoDeg = -28f, headTiltDeg = -22f, fShoulderDeg = -34f, bShoulderDeg = -18f)),
                Triple(1.00f, EasingType.EASE_OUT, FighterPose(hipX = 0.84f, hipY = 0.59f, torsoDeg = -36f, headTiltDeg = -18f, fShoulderDeg = -18f, bShoulderDeg = 18f))
            ),
            hitT = 0.44f,
            label = "Beam Clash",
            shakeIntensity = 0.95f,
            fxBuilder = { t, fp, rp, pal, gy ->
                val fj = StickmanArtEngine.solveJoints(fp, 1f)
                val rj = StickmanArtEngine.solveJoints(rp, -1f)
                val out = mutableListOf<VectorStroke>()
                if (t < 0.36f) {
                    val p = (t / 0.36f).coerceIn(0f, 1f)
                    val orbR = 0.035f + p * 0.068f
                    out += StickmanArtEngine.filledOval(fj.fFist.first, fj.fFist.second, orbR * 1.4f, pal.primary, 0.38f + p * 0.3f)
                    out += StickmanArtEngine.filledOval(fj.fFist.first, fj.fFist.second, orbR, pal.secondary, 0.85f)
                    out += StickmanArtEngine.filledOval(fj.fFist.first, fj.fFist.second, orbR * 0.52f, 0xFFFFFFFF, 1f)
                    out += StickmanArtEngine.filledOval(rj.fFist.first, rj.fFist.second, orbR * 0.95f, ImpactPalette.FIRE.secondary, 0.72f)
                    out += StickmanArtEngine.lightningBolt(fp.hipX - 0.09f, 0.24f, gy, pal.ring, 0.72f)
                } else {
                    val beamP = ((t - 0.36f) / 0.64f).coerceIn(0f, 1f)
                    val clashTargetX = if (beamP < 0.48f) {
                        0.55f + beamP * 0.20f
                    } else {
                        rp.hipX.coerceIn(0.66f, 0.86f)
                    }
                    out += StickmanArtEngine.speedLines(1f, pal.ring, 0.65f)
                    out += energyBeamVfx(
                        originX = fj.fFist.first,
                        originY = fj.fFist.second,
                        targetX = clashTargetX,
                        progress = beamP,
                        palette = pal,
                        alpha = if (beamP > 0.85f) ((1f - beamP) / 0.15f).coerceIn(0.25f, 1f) else 1f
                    )
                    if (beamP < 0.52f) {
                        // P2 counter beam holding off briefly at clash point!
                        out += energyBeamVfx(
                            originX = rj.fFist.first,
                            originY = rj.fFist.second,
                            targetX = clashTargetX,
                            progress = (beamP * 1.4f).coerceIn(0.15f, 0.85f),
                            palette = ImpactPalette.FIRE,
                            alpha = (1f - beamP * 1.5f).coerceIn(0.2f, 0.85f)
                        )
                    }
                    out += StickmanArtEngine.dustCloud(fp.hipX - 0.08f, gy - 0.01f, 0.9f, alpha = 0.72f)
                }
                out
            }
        )

        StoryBeatType.CONCLUSION_FINALE -> BeatTimeline(
            fKeys = listOf(
                Triple(0.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.28f, hipY = 0.56f, torsoDeg = 10f, fShoulderDeg = 20f, fElbowDeg = -74f, bShoulderDeg = 24f, bElbowDeg = -84f)),
                Triple(0.38f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.34f, hipY = 0.56f, torsoDeg = 4f, fShoulderDeg = 38f, fElbowDeg = -72f, bShoulderDeg = 46f, bElbowDeg = -64f)),
                Triple(0.74f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.36f, hipY = 0.56f, torsoDeg = -2f, headTiltDeg = -4f, fShoulderDeg = 68f, fElbowDeg = -22f, bShoulderDeg = 76f, bElbowDeg = -18f)),
                Triple(1.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.36f, hipY = 0.56f, torsoDeg = 0f, headTiltDeg = 0f, fShoulderDeg = 74f, fElbowDeg = -16f, bShoulderDeg = 78f, bElbowDeg = -14f))
            ),
            rKeys = listOf(
                // Exhausted Fighter 2 drops to one knee, catches breath, then rises to a respectful salute/nod
                Triple(0.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.80f, hipY = 0.59f, torsoDeg = -28f, headTiltDeg = -12f)),
                Triple(0.34f, EasingType.EASE_OUT, FighterPose(hipX = 0.78f, hipY = 0.67f, torsoDeg = 28f, headTiltDeg = 14f, fShoulderDeg = 82f, fElbowDeg = -18f, bShoulderDeg = 72f, bElbowDeg = -42f, fHipDeg = 38f, fKneeDeg = 90f, bHipDeg = 136f, bKneeDeg = 44f)),
                Triple(0.68f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.74f, hipY = 0.62f, torsoDeg = 12f, headTiltDeg = 4f, fShoulderDeg = 52f, fElbowDeg = -44f, fHipDeg = 54f, fKneeDeg = 56f, bHipDeg = 126f, bKneeDeg = 26f)),
                Triple(1.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.72f, hipY = 0.56f, torsoDeg = 4f, headTiltDeg = 2f, fShoulderDeg = 68f, fElbowDeg = -26f, bShoulderDeg = 74f, bElbowDeg = -20f))
            ),
            hitT = 0.38f,
            label = "Finale",
            shakeIntensity = 0f,
            fxBuilder = { t, fp, rp, pal, gy ->
                val fade = (1f - t * 0.78f).coerceIn(0.18f, 0.9f)
                listOf(
                    StickmanArtEngine.ringStroke(fp.hipX, gy, 0.14f + t * 0.22f, 0.032f, pal.ring, 0.010f, fade * 0.55f),
                    StickmanArtEngine.ringStroke(rp.hipX, gy, 0.12f + t * 0.18f, 0.028f, ImpactPalette.FIRE.ring, 0.009f, fade * 0.45f)
                ) + StickmanArtEngine.dustCloud(fp.hipX + 0.14f * t, gy - 0.01f, 0.70f + t * 0.35f, alpha = fade * 0.48f) +
                    StickmanArtEngine.dustCloud(rp.hipX - 0.12f * t, gy - 0.01f, 0.78f + t * 0.35f, alpha = fade * 0.48f)
            }
        )

        StoryBeatType.HERO_LANDING -> BeatTimeline(
            fKeys = listOf(
                Triple(0.00f, EasingType.EASE_IN, FighterPose(hipX = 0.45f, hipY = 0.18f, torsoDeg = 12f)),
                Triple(0.38f, EasingType.EASE_OUT, FighterPose(hipX = 0.45f, hipY = 0.67f, torsoDeg = 34f, headTiltDeg = -18f, fShoulderDeg = 92f, fElbowDeg = -10f, bShoulderDeg = 148f, bElbowDeg = -32f, fHipDeg = 38f, fKneeDeg = 92f, bHipDeg = 135f, bKneeDeg = 36f)),
                Triple(1.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.45f, hipY = 0.56f, torsoDeg = 4f))
            ),
            rKeys = listOf(
                Triple(0f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.72f, hipY = 0.56f, torsoDeg = -8f)),
                Triple(1f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.70f, hipY = 0.56f, torsoDeg = 6f))
            ),
            hitT = 0.38f,
            label = "Land",
            shakeIntensity = 0.90f,
            fxBuilder = { t, _, _, pal, gy ->
                if (t in 0.34f..0.84f) {
                    val p = ((t - 0.34f) / 0.50f).coerceIn(0f, 1f)
                    StickmanArtEngine.shockwaveRing(0.45f, gy, 0.12f + p * 0.40f, pal.ring, 1f - p * 0.8f, flatY = 0.24f) +
                        StickmanArtEngine.dustCloud(0.34f - p * 0.12f, gy - 0.01f, 0.85f + p * 0.6f, alpha = 1f - p * 0.8f) +
                        StickmanArtEngine.dustCloud(0.56f + p * 0.12f, gy - 0.01f, 0.85f + p * 0.6f, alpha = 1f - p * 0.8f)
                } else emptyList()
            }
        )

        StoryBeatType.BACKSTEP_DODGE -> BeatTimeline(
            fKeys = listOf(
                Triple(0f, EasingType.EASE_OUT, FighterPose(hipX = 0.48f, hipY = 0.56f, torsoDeg = 8f)),
                Triple(0.45f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.28f, hipY = 0.59f, torsoDeg = -22f, fShoulderDeg = -32f)),
                Triple(1f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.36f, hipY = 0.56f, torsoDeg = 8f))
            ),
            rKeys = listOf(
                Triple(0f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.64f, hipY = 0.56f)),
                Triple(0.45f, EasingType.EASE_OUT, FighterPose(hipX = 0.54f, hipY = 0.56f, torsoDeg = 22f, fShoulderDeg = -8f, fElbowDeg = 2f)),
                Triple(1f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.62f, hipY = 0.56f, torsoDeg = 8f))
            ),
            hitT = 0.45f,
            label = "Dodge",
            shakeIntensity = 0f,
            fxBuilder = { _, _, _, pal, _ -> StickmanArtEngine.speedLines(-1f, pal.ring, 0.55f) }
        )

        StoryBeatType.HIGH_JUMP -> BeatTimeline(
            fKeys = listOf(
                Triple(0f, EasingType.EASE_IN, FighterPose(hipX = 0.30f, hipY = 0.56f)),
                Triple(0.5f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.46f, hipY = 0.28f, torsoDeg = 12f, fHipDeg = 42f, fKneeDeg = 82f)),
                Triple(1f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.52f, hipY = 0.56f, torsoDeg = 4f))
            ),
            rKeys = listOf(
                Triple(0f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.72f, hipY = 0.56f)),
                Triple(1f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.70f, hipY = 0.56f))
            ),
            hitT = 0.5f,
            label = "Jump",
            shakeIntensity = 0f,
            fxBuilder = { t, _, _, _, gy -> if (t < 0.25f) StickmanArtEngine.dustCloud(0.30f, gy - 0.01f, 0.7f, alpha = 0.65f) else emptyList() }
        )

        StoryBeatType.FRIENDLY_WAVE -> BeatTimeline(
            fKeys = listOf(
                Triple(0f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.42f, hipY = 0.56f, fShoulderDeg = -64f, fElbowDeg = -46f)),
                Triple(0.5f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.42f, hipY = 0.56f, fShoulderDeg = -64f, fElbowDeg = -18f)),
                Triple(1f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.42f, hipY = 0.56f, fShoulderDeg = -64f, fElbowDeg = -46f))
            ),
            rKeys = listOf(
                Triple(0f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.72f, hipY = 0.56f, fShoulderDeg = -64f, fElbowDeg = -40f)),
                Triple(1f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.72f, hipY = 0.56f, fShoulderDeg = -64f, fElbowDeg = -22f))
            ),
            hitT = 0.5f,
            label = "Wave",
            shakeIntensity = 0f,
            fxBuilder = { _, _, _, _, _ -> emptyList() }
        )
    }
}
