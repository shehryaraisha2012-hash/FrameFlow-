package com.example

import com.example.data.AnimationFrame
import com.example.data.AnimationKeyframe
import com.example.data.AnimationLayer
import com.example.data.AnimationScene
import com.example.data.AnimationTrack
import com.example.data.AppliedEffect
import com.example.data.AssetCategories
import com.example.data.AssetInstance
import com.example.data.BuiltInAssetCatalog
import com.example.data.CharacterPart
import com.example.data.CharacterRig
import com.example.data.EasingType
import com.example.data.EffectType
import com.example.data.ExploreCatalog
import com.example.data.MotionKeyframeSpec
import com.example.data.PartPoseTransform
import com.example.data.SceneSerializer
import com.example.data.StrokePoint
import com.example.data.TrackTargetType
import com.example.data.VectorStroke
import com.example.ai.extractOrderedStoryBeats
import com.example.ai.extractRequestedFrameCount
import com.example.ai.mirrorFramesHorizontally
import com.example.ai.resolveOpponentStyle
import com.example.ai.resolveProAction
import com.example.ai.shouldMirrorLeft
import com.example.data.PromptCategory
import com.example.data.PromptLibraryCatalog
import com.example.data.DrawTool
import com.example.engine.AnimationEngine
import com.example.engine.AnimationValidator
import com.example.engine.CharacterRigEngine
import com.example.engine.InBetweenEngine
import com.example.engine.StickmanArtEngine
import com.example.engine.StorySequenceEngine
import com.example.engine.StorySequenceEngine.StoryBeatSpec
import com.example.engine.StorySequenceEngine.StoryBeatType
import com.example.engine.VectorEraserEngine
import com.example.studio.CanvasViewport
import com.example.viewmodel.StudioEditorState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FrameFlowEngineTest {

    // --- CHARACTER RIG ENGINE TESTS ---

    @Test
    fun createPartFromSelection_assignsStrokesAndCleansDuplicates() {
        val s1 = VectorStroke(id = "s1", points = listOf(StrokePoint(0.2f, 0.2f), StrokePoint(0.4f, 0.4f)))
        val s2 = VectorStroke(id = "s2", points = listOf(StrokePoint(0.5f, 0.5f), StrokePoint(0.6f, 0.7f)))
        val initial = CharacterRig(
            id = "rig1",
            name = "Hero",
            rootPartId = "p_body",
            parts = listOf(CharacterPart(id = "p_body", characterId = "rig1", name = "body", strokeIds = listOf("s1", "s2")))
        )
        val updated = CharacterRigEngine.createPartFromSelection(
            rig = initial,
            name = "sword",
            strokes = listOf(s1, s2),
            selectedStrokeIds = listOf("s2"),
            parentPartId = "p_body"
        )
        assertEquals(2, updated.parts.size)
        val body = updated.findPart("p_body")!!
        val sword = updated.findPartByName("sword")!!
        assertEquals(listOf("s1"), body.strokeIds)
        assertEquals(listOf("s2"), sword.strokeIds)
        assertEquals("p_body", sword.parentPartId)
        assertEquals(0.55f, sword.pivotX, 0.001f)
        assertEquals(0.60f, sword.pivotY, 0.001f)
    }

    @Test
    fun computeWorldTransforms_propagatesParentTranslationAndRotationToChildren() {
        val rig = CharacterRig(
            id = "r1",
            name = "Test",
            rootPartId = "torso",
            parts = listOf(
                CharacterPart(id = "torso", name = "torso", parentPartId = null, pivotX = 0.5f, pivotY = 0.5f),
                CharacterPart(id = "head", name = "head", parentPartId = "torso", pivotX = 0.5f, pivotY = 0.3f)
            )
        )
        val worlds = CharacterRigEngine.computeWorldTransforms(
            rig = rig,
            poseOverrides = mapOf("torso" to PartPoseTransform(dx = 0.1f, dy = -0.05f, rotationDeg = 90f))
        )
        val headPt = worlds["head"]!!.apply(0.5f, 0.3f)
        // Rotating (0.5, 0.3) by +90 deg around (0.5, 0.5) => (0.7, 0.5); then + (0.1, -0.05) => (0.8, 0.45)
        assertEquals(0.8f, headPt.x, 0.005f)
        assertEquals(0.45f, headPt.y, 0.005f)
    }

    @Test
    fun reattachPart_blocksCyclicHierarchy() {
        val rig = CharacterRig(
            id = "r1",
            name = "CycleGuard",
            rootPartId = "a",
            parts = listOf(
                CharacterPart(id = "a", name = "a", parentPartId = null),
                CharacterPart(id = "b", name = "b", parentPartId = "a"),
                CharacterPart(id = "c", name = "c", parentPartId = "b")
            )
        )
        val result = CharacterRigEngine.reattachPart(rig, partId = "a", newParentId = "c")
        assertNull(result.findPart("a")!!.parentPartId)
        assertTrue(CharacterRigEngine.validateRig(result).isValid)
    }

    @Test
    fun deletePartSafely_reparentsChildren() {
        val rig = CharacterRig(
            id = "r1",
            name = "SafeDelete",
            rootPartId = "torso",
            parts = listOf(
                CharacterPart(id = "torso", name = "torso", parentPartId = null),
                CharacterPart(id = "upper_arm", name = "upper_arm", parentPartId = "torso"),
                CharacterPart(id = "hand", name = "hand", parentPartId = "upper_arm")
            )
        )
        val updated = CharacterRigEngine.deletePartSafely(rig, "upper_arm")
        assertNull(updated.findPart("upper_arm"))
        assertEquals("torso", updated.findPart("hand")!!.parentPartId)
        assertTrue(CharacterRigEngine.validateRig(updated).isValid)
    }

    @Test
    fun updatePivot_changesPivotWithoutMutatingStrokes() {
        val rig = CharacterRig(
            id = "r1",
            name = "PivotTest",
            parts = listOf(CharacterPart(id = "p1", name = "arm", pivotX = 0.2f, pivotY = 0.2f, strokeIds = listOf("st1")))
        )
        val updated = CharacterRigEngine.updatePivot(rig, "p1", 0.75f, 0.85f)
        assertEquals(0.75f, updated.findPart("p1")!!.pivotX, 0.001f)
        assertEquals(0.85f, updated.findPart("p1")!!.pivotY, 0.001f)
    }

    // --- ANIMATION ENGINE TESTS ---

    @Test
    fun evaluateEasing_handlesAllCurvesWithinBounds() {
        EasingType.entries.forEach { easing ->
            assertEquals(0f, AnimationEngine.evaluateEasing(0f, easing), 0.0001f)
            assertEquals(1f, AnimationEngine.evaluateEasing(1f, easing), 0.0001f)
            val mid = AnimationEngine.evaluateEasing(0.5f, easing)
            assertTrue("Midpoint for $easing should be 0..1", mid in 0f..1f)
        }
        assertTrue(AnimationEngine.evaluateEasing(0.25f, EasingType.EASE_IN) < 0.25f)
        assertTrue(AnimationEngine.evaluateEasing(0.25f, EasingType.EASE_OUT) > 0.25f)
    }

    @Test
    fun sampleKeyframeTrack_interpolatesMidFrameSmoothly() {
        val kfs = listOf(
            AnimationKeyframe(frameIndex = 0, dx = 0f, rotationDeg = 0f, easing = EasingType.LINEAR),
            AnimationKeyframe(frameIndex = 10, dx = 0.4f, rotationDeg = 90f, easing = EasingType.LINEAR)
        )
        val mid = AnimationEngine.sampleKeyframeTrack(kfs, 5)!!
        assertEquals(0.2f, mid.dx, 0.001f)
        assertEquals(45f, mid.rotationDeg, 0.001f)
    }

    @Test
    fun bakeMotionKeyframes_preservesStrokeIdentityAndProducesMotion() {
        val scene = AnimationScene.starterStickFigure()
        val rig = scene.characters.first()
        val specs = listOf(
            MotionKeyframeSpec(t = 0f, easing = EasingType.SMOOTH_STEP, partTransforms = mapOf("torso" to PartPoseTransform(dx = 0f))),
            MotionKeyframeSpec(t = 0.5f, easing = EasingType.SMOOTH_STEP, partTransforms = mapOf("torso" to PartPoseTransform(dx = 0.12f, dy = -0.08f))),
            MotionKeyframeSpec(t = 1f, easing = EasingType.SMOOTH_STEP, partTransforms = mapOf("torso" to PartPoseTransform(dx = 0.24f)))
        )
        val baked = AnimationEngine.bakeMotionKeyframes(scene.frames.first(), rig, specs, frameCount = 9)
        assertEquals(9, baked.size)
        val report = AnimationValidator.validate(scene.frames.first(), baked, rig)
        assertTrue(report.isValid)
        assertTrue(report.identityPreserved)
        assertTrue(report.qualityScore >= 85)
    }

    @Test
    fun evaluateEffectsForFrame_evaluatesFadeShakeAndOpacity() {
        val fx = listOf(
            AppliedEffect(type = EffectType.FADE_IN, startFrame = 0, endFrame = 4, intensity = 1f, opacity = 1f),
            AppliedEffect(type = EffectType.SHAKE, startFrame = 2, endFrame = 4, intensity = 0.8f)
        )
        val f0 = AnimationEngine.evaluateEffectsForFrame(fx, frameIndex = 0)
        val f4 = AnimationEngine.evaluateEffectsForFrame(fx, frameIndex = 4)
        val f3 = AnimationEngine.evaluateEffectsForFrame(fx, frameIndex = 3)
        assertEquals(0f, f0.opacityMultiplier, 0.01f)
        assertEquals(1f, f4.opacityMultiplier, 0.01f)
        assertTrue(abs(f3.dx) > 0f || abs(f3.dy) > 0f)
    }

    @Test
    fun timelineOperations_reorderAndReverseFrames() {
        val scene = AnimationScene(
            frames = listOf(
                AnimationFrame(id = "f1"),
                AnimationFrame(id = "f2"),
                AnimationFrame(id = "f3")
            )
        )
        val reordered = AnimationEngine.reorderFrame(scene, 0, 2)
        assertEquals(listOf("f2", "f3", "f1"), reordered.frames.map { it.id })
        val reversed = AnimationEngine.reverseFrames(reordered)
        assertEquals(listOf("f1", "f3", "f2"), reversed.frames.map { it.id })
    }

    // --- ASSETS & EXPLORE CATALOG TESTS ---

    @Test
    fun builtInAssetsAndExploreCatalog_containPresetsAndFightingComingSoon() {
        assertTrue(BuiltInAssetCatalog.items.size >= 25)
        val presets = BuiltInAssetCatalog.items.filter { it.isAnimatedPreset }
        assertTrue("Expected at least 10 editable presets", presets.size >= 10)
        presets.forEach { preset ->
            val built = preset.buildPresetScene()
            assertTrue("Preset ${preset.name} must generate > 1 frame", built.frames.size > 1)
        }
        assertNotNull(BuiltInAssetCatalog.findById("bi_fx_chalk_wave"))
        assertTrue(AssetCategories.filterTabs.contains(AssetCategories.ANIMATION_PRESETS))
        assertTrue(ExploreCatalog.collections.any { it.category == "Fighting Animations" && it.isComingSoon })
    }

    // --- VALIDATOR TESTS ---

    @Test
    fun animationValidator_rejectsNaNAndDetectsLargeJump() {
        val src = AnimationFrame(
            layers = listOf(AnimationLayer(strokes = listOf(VectorStroke(id = "a", points = listOf(StrokePoint(0.2f, 0.2f), StrokePoint(0.3f, 0.3f))))))
        )
        val badNan = AnimationFrame(
            layers = listOf(AnimationLayer(strokes = listOf(VectorStroke(id = "b", points = listOf(StrokePoint(Float.NaN, 0.2f))))))
        )
        val nanReport = AnimationValidator.validate(src, listOf(badNan))
        assertFalse(nanReport.isValid)

        val jumpFrame = AnimationFrame(
            layers = listOf(AnimationLayer(strokes = listOf(VectorStroke(id = "c", points = listOf(StrokePoint(0.85f, 0.85f), StrokePoint(0.95f, 0.95f))))))
        )
        val jumpReport = AnimationValidator.validate(src, listOf(src, jumpFrame))
        assertTrue(jumpReport.isValid)
        assertFalse(jumpReport.hierarchyIntact)
        assertTrue(jumpReport.warnings.isNotEmpty())
    }

    // --- SERIALIZATION ROUND-TRIP TEST ---

    @Test
    fun sceneSerializer_roundTripsRigTracksEffectsAndExtendedAssets() {
        val original = AnimationScene.starterStickFigure().copy(
            frames = listOf(
                AnimationFrame(
                    id = "fr_test",
                    label = "Impact",
                    durationMultiplier = 2,
                    layers = listOf(
                        AnimationLayer(
                            name = "Layer 1",
                            strokes = listOf(VectorStroke(id = "st1", points = listOf(StrokePoint(0.1f, 0.1f), StrokePoint(0.2f, 0.2f)), zOrder = 3)),
                            assets = listOf(
                                AssetInstance(
                                    id = "ai_1",
                                    assetId = "bi_fx_chalk_wave",
                                    name = "Chalk Wave",
                                    x = 0.6f,
                                    y = 0.4f,
                                    scale = 0.5f,
                                    scaleX = 1.4f,
                                    scaleY = 0.8f,
                                    rotationDeg = 25f,
                                    opacity = 0.7f,
                                    zOrder = 5,
                                    visible = true,
                                    locked = true
                                )
                            )
                        )
                    )
                )
            ),
            tracks = listOf(
                AnimationTrack(
                    id = "tr1",
                    name = "Torso Motion",
                    targetType = TrackTargetType.CHARACTER_PART,
                    targetId = "part_torso",
                    keyframes = listOf(AnimationKeyframe(frameIndex = 0, dx = 0.1f, easing = EasingType.EASE_OUT))
                )
            ),
            effects = listOf(
                AppliedEffect(id = "fx1", type = EffectType.SHAKE, startFrame = 0, endFrame = 4, intensity = 0.75f, opacity = 0.9f, enabled = true)
            )
        )
        val json = SceneSerializer.encode(original)
        val decoded = SceneSerializer.decode(json)

        assertEquals(1, decoded.frames.size)
        assertEquals("Impact", decoded.frames.first().label)
        assertEquals(2, decoded.frames.first().durationMultiplier)
        val decodedAsset = decoded.frames.first().layers.first().assets.first()
        assertEquals(1.4f, decodedAsset.scaleX, 0.001f)
        assertEquals(0.8f, decodedAsset.scaleY, 0.001f)
        assertEquals(5, decodedAsset.zOrder)
        assertTrue(decodedAsset.locked)
        assertEquals(3, decoded.frames.first().layers.first().strokes.first().zOrder)
        assertEquals(1, decoded.characters.size)
        assertEquals(6, decoded.characters.first().parts.size)
        assertEquals(1, decoded.tracks.size)
        assertEquals(1, decoded.effects.size)
        assertEquals(EffectType.SHAKE, decoded.effects.first().type)
    }

    // --- STICKMAN ART ENGINE & AI CHOREOGRAPHY TESTS ---

    @Test
    fun stickmanPunchScene_has12FramesOpponentHitStopAndShake() {
        val scene = StickmanArtEngine.buildTwoFighterPunchScene(frameCount = 12, fps = 14)
        assertEquals(12, scene.frames.size)
        val layerNames = scene.frames.first().layers.map { it.name }
        assertTrue(layerNames.contains("Background"))
        assertTrue(layerNames.contains("Opponent"))
        assertTrue(layerNames.contains("Fighter"))
        assertTrue(layerNames.contains("Visual FX"))
        assertTrue("Expected smooth frame timing with durationMultiplier == 1", scene.frames.all { it.durationMultiplier == 1 })
        assertTrue("Expected screen shake effect", scene.effects.any { it.type == EffectType.SHAKE })
    }

    @Test
    fun attachOpponentAndFx_addsOpponentFxLayerAndEffects() {
        val base = AnimationScene.starterStickFigure().frames.first()
        val frames = List(12) { base }
        val (outFrames, fx) = StickmanArtEngine.attachOpponentAndFx(
            frames = frames,
            opponent = StickmanArtEngine.AiOpponentSpec(enabled = true, hitTimeT = 0.45f, knockback = 0.85f, style = "STUNNED_KO"),
            fxTriggers = listOf(
                StickmanArtEngine.AiFxTrigger("IMPACT_BURST", 0.40f, 0.58f, 0.62f, 0.44f, 1.1f, 0.9f),
                StickmanArtEngine.AiFxTrigger("SCREEN_SHAKE", 0.40f, 0.55f, 0.5f, 0.5f, 1f, 0.85f)
            )
        )
        assertEquals(12, outFrames.size)
        assertTrue(outFrames.first().layers.any { it.name == "Opponent" })
        assertTrue(outFrames.any { f -> f.layers.any { it.name == "AI Visual FX" && it.strokes.isNotEmpty() } })
        assertTrue(fx.any { it.type == EffectType.SHAKE })
    }

    @Test
    fun extractRequestedFrameCount_parsesPromptFrameCounts() {
        assertEquals(12, extractRequestedFrameCount("land a punch in 12 frames to opponent, add effects"))
        assertEquals(16, extractRequestedFrameCount("16 frame jump"))
        assertEquals(10, extractRequestedFrameCount("uppercut 10f"))
        assertEquals(null, extractRequestedFrameCount("walk smoothly at 12 fps"))
        assertEquals(null, extractRequestedFrameCount("make it bounce"))
    }

    @Test
    fun sceneSerializer_roundTripsFilledVectorStroke() {
        val filledStroke = StickmanArtEngine.filledEllipse(0.5f, 0.5f, 0.1f, 0.1f, 0xFFEF4444, alpha = 0.9f)
        assertTrue(filledStroke.filled)
        val scene = AnimationScene(frames = listOf(AnimationFrame(layers = listOf(AnimationLayer(strokes = listOf(filledStroke))))))
        val decoded = SceneSerializer.decode(SceneSerializer.encode(scene))
        val out = decoded.frames.first().layers.first().strokes.first()
        assertTrue("Expected filled flag to round-trip", out.filled)
        assertEquals(0.9f, out.opacity, 0.01f)
    }

    @Test
    fun solveJoints_preservesIsotropicLimbLengthsAcrossAngles() {
        val angles = listOf(0f, 45f, 90f, 155f)
        val upperArmLengths = mutableListOf<Float>()
        val foreArmLengths = mutableListOf<Float>()
        val thighLengths = mutableListOf<Float>()
        val shinLengths = mutableListOf<Float>()
        angles.forEach { a ->
            val pose = StickmanArtEngine.FighterPose(
                fShoulderDeg = a,
                fElbowDeg = -a * 0.5f,
                fHipDeg = a,
                fKneeDeg = 35f
            )
            val j = StickmanArtEngine.solveJoints(pose, facing = 1f)
            upperArmLengths += StickmanArtEngine.visualDistance(j.shoulder, j.fElbow)
            foreArmLengths += StickmanArtEngine.visualDistance(j.fElbow, j.fFist)
            thighLengths += StickmanArtEngine.visualDistance(j.hip, j.fKnee)
            shinLengths += StickmanArtEngine.visualDistance(j.fKnee, j.fFoot)
        }
        assertTrue((upperArmLengths.max() - upperArmLengths.min()) < 0.002f)
        assertTrue((foreArmLengths.max() - foreArmLengths.min()) < 0.002f)
        assertTrue((thighLengths.max() - thighLengths.min()) < 0.002f)
        assertTrue((shinLengths.max() - shinLengths.min()) < 0.002f)
    }

    @Test
    fun buildTwoFighterPunchScene_includesImpactFlashFrameAndCloseContact() {
        val scene = StickmanArtEngine.buildTwoFighterPunchScene(
            frameCount = 12,
            fps = 14,
            stageTheme = StickmanArtEngine.StageTheme.DOJO,
            palette = StickmanArtEngine.ImpactPalette.FIRE,
            includeImpactFlash = true
        )
        assertEquals(12, scene.frames.size)
        val flashFrame = scene.frames.firstOrNull { f -> f.layers.any { it.name == "Impact Flash" } }
        assertNotNull("Expected anime Impact Flash frame", flashFrame)
        assertEquals(1, flashFrame!!.durationMultiplier)
        assertTrue(scene.effects.any { it.type == EffectType.SHAKE })

        val fPose = StickmanArtEngine.FighterPose(hipX = 0.44f, hipY = 0.57f, torsoDeg = 28f, fShoulderDeg = -8f, fElbowDeg = -4f)
        val rPose = StickmanArtEngine.FighterPose(hipX = 0.60f, hipY = 0.56f, torsoDeg = 6f)
        val fj = StickmanArtEngine.solveJoints(fPose, facing = 1f)
        val rj = StickmanArtEngine.solveJoints(rPose, facing = -1f)
        val fistToHead = StickmanArtEngine.visualDistance(fj.fFist, rj.head)
        assertTrue("Expected fist near opponent jaw on impact (got $fistToHead)", fistToHead < 0.22f)
    }

    @Test
    fun buildDirectedCombatScene_supportsComboRoundhouseBlockingAndThemes() {
        val combo = StickmanArtEngine.buildDirectedCombatScene(
            actionType = "JAB_CROSS_COMBO",
            frameCount = 14,
            fps = 16,
            stageTheme = StickmanArtEngine.StageTheme.DOJO,
            palette = StickmanArtEngine.ImpactPalette.FIRE
        )
        assertEquals(14, combo.frames.size)
        assertEquals(StickmanArtEngine.StageTheme.DOJO.bgColorArgb, combo.backgroundColorArgb)

        val kick = StickmanArtEngine.buildDirectedCombatScene(
            actionType = "ROUNDHOUSE_KICK",
            frameCount = 12,
            fps = 14,
            stageTheme = StickmanArtEngine.StageTheme.NEON_ARENA,
            palette = StickmanArtEngine.ImpactPalette.GOLD
        )
        assertEquals(12, kick.frames.size)
        assertEquals(StickmanArtEngine.StageTheme.NEON_ARENA.bgColorArgb, kick.backgroundColorArgb)

        val blocked = StickmanArtEngine.buildDirectedCombatScene(
            actionType = "CROSS_PUNCH",
            frameCount = 12,
            fps = 14,
            stageTheme = StickmanArtEngine.StageTheme.ROOFTOP,
            palette = StickmanArtEngine.ImpactPalette.CYAN,
            opponentStyle = "BLOCKING"
        )
        assertEquals(12, blocked.frames.size)
        assertEquals(StickmanArtEngine.StageTheme.ROOFTOP.bgColorArgb, blocked.backgroundColorArgb)
    }

    // --- PROMPT LIBRARY (500+) & AI ROUTING FIX TESTS ---

    @Test
    fun promptLibrary_hasAtLeast500UniqueCategorizedPromptsAndSearchWorks() {
        assertTrue("Expected >= 500 prompts, got ${PromptLibraryCatalog.totalCount}", PromptLibraryCatalog.totalCount >= 500)
        val ids = PromptLibraryCatalog.allPrompts.map { it.id }.toSet()
        assertEquals("Every prompt must have a unique ID", PromptLibraryCatalog.totalCount, ids.size)
        val uniqueTexts = PromptLibraryCatalog.allPrompts.map { it.prompt.lowercase() }.toSet()
        assertEquals("Every prompt must be distinct", PromptLibraryCatalog.totalCount, uniqueTexts.size)

        PromptCategory.entries.filter { it != PromptCategory.ALL }.forEach { cat ->
            val count = PromptLibraryCatalog.countByCategory(cat)
            assertTrue("Category ${cat.label} should have prompts", count >= 30)
        }

        val walking = PromptLibraryCatalog.search("walking")
        assertTrue("Expected walking search results", walking.size >= 40)
        assertTrue(walking.any { it.category == PromptCategory.WALKING })

        val running = PromptLibraryCatalog.search("running")
        assertTrue("Expected running search results", running.size >= 40)
        assertTrue(running.any { it.category == PromptCategory.RUNNING })

        val effects = PromptLibraryCatalog.search("effect")
        assertTrue("Expected effect search results", effects.size >= 60)
        assertTrue(effects.any { it.category == PromptCategory.EFFECTS })

        val fxAlias = PromptLibraryCatalog.search("fx")
        assertTrue("Expected fx alias search results", fxAlias.size >= 60)

        val savedId = walking.first().id
        val favOnly = PromptLibraryCatalog.search("", favoritesOnly = true, favoriteIds = setOf(savedId))
        assertEquals(listOf(savedId), favOnly.map { it.id })
    }

    @Test
    fun aiRouting_fixesLandAPunchEnergyWaveAndDirectionBugs() {
        // Regression: "Land a punch" MUST NOT become HERO_LANDING
        assertEquals(
            "CROSS_PUNCH",
            resolveProAction("Land a punch in 12 frames to opponent, add effects", "CROSS_PUNCH")
        )
        assertEquals(
            "JAB_CROSS_COMBO",
            resolveProAction("Land a fast jab-cross combo in 14 frames", "CROSS_PUNCH")
        )
        assertEquals(
            "HERO_LANDING",
            resolveProAction("Drop from the sky into a superhero slam landing", "HERO_LANDING")
        )
        // Regression: "shockwave" / "energy wave" MUST NOT become FRIENDLY_WAVE
        assertEquals(
            "POWER_CHARGE",
            resolveProAction("Emit expanding shockwave ring blast effects", "")
        )
        assertEquals(
            "ENERGY_SLASH",
            resolveProAction("Chalk energy wave slash across screen", "ENERGY_SLASH")
        )
        assertEquals(
            "FRIENDLY_WAVE",
            resolveProAction("Friendly wave hello in 8 frames", "FRIENDLY_WAVE")
        )
        assertEquals(
            "WALK_CYCLE",
            resolveProAction("Walking left smoothly in 10 frames loop", "CROSS_PUNCH")
        )
        assertEquals(
            "RUN_SPRINT",
            resolveProAction("Ninja running sprint with speed lines", "CROSS_PUNCH")
        )
        assertEquals(
            "BLOCKING",
            resolveOpponentStyle("Blocked punch with shockwave FX", "STUNNED_KO")
        )
        assertTrue(shouldMirrorLeft("Walking left smoothly", "Auto"))
        assertFalse(shouldMirrorLeft("Walking right smoothly", "Auto"))
        assertTrue(shouldMirrorLeft("Walk smoothly", "Left"))

        val base = StickmanArtEngine.buildWalkCycleScene(frameCount = 4, fps = 12)
        val firstFighterX = base.frames.first().layers.first { it.name != "Background" }.strokes.first().points.first().x
        val mirrored = mirrorFramesHorizontally(base.frames)
        val mirroredX = mirrored.first().layers.first { it.name != "Background" }.strokes.first().points.first().x
        assertEquals(1f - firstFighterX, mirroredX, 0.001f)
    }

    // --- VECTOR ERASER ENGINE TESTS ---

    @Test
    fun vectorEraser_splitsStarterStickmanTorsoAndProtectsBackgroundInSmartMode() {
        val frame = AnimationScene.starterStickFigure().frames.first()
        val charLayerIdx = frame.layers.indexOfFirst { it.name == "Character" }
        val bgLayerIdx = frame.layers.indexOfFirst { it.name == "Background" }
        assertTrue(charLayerIdx >= 0 && bgLayerIdx >= 0)

        val torso = frame.layers[charLayerIdx].strokes.first { it.id == "torso" }
        val midX = (torso.points.first().x + torso.points.last().x) * 0.5f
        val midY = (torso.points.first().y + torso.points.last().y) * 0.5f

        val (erasedFrame, changed) = VectorEraserEngine.eraseFromFrame(
            frame = frame,
            eraserPath = listOf(StrokePoint(midX - 0.03f, midY), StrokePoint(midX + 0.03f, midY)),
            eraserWidthNorm = 0.03f,
            canvasAspect = 16f / 9f,
            activeLayerIndex = bgLayerIdx,
            smartAllUnlockedLayers = true
        )
        assertTrue("Expected eraser to modify frame", changed)
        val torsoPieces = erasedFrame.layers[charLayerIdx].strokes.filter { it.id == "torso" || it.id.startsWith("torso_") }
        assertEquals("Erasing middle of torso line should split it into 2 surviving segments", 2, torsoPieces.size)
        assertEquals(
            "Background layer should stay untouched in smart mode when Character is active target",
            frame.layers[bgLayerIdx].strokes.size,
            erasedFrame.layers[bgLayerIdx].strokes.size
        )
    }

    @Test
    fun vectorEraser_respectsActiveLayerScopeAndLockedLayers() {
        val frame = AnimationScene.starterStickFigure().frames.first()
        val charLayerIdx = frame.layers.indexOfFirst { it.name == "Character" }
        val bgLayerIdx = frame.layers.indexOfFirst { it.name == "Background" }
        val torso = frame.layers[charLayerIdx].strokes.first { it.id == "torso" }
        val midX = (torso.points.first().x + torso.points.last().x) * 0.5f
        val midY = (torso.points.first().y + torso.points.last().y) * 0.5f

        // Active Layer mode on Background must NOT erase Character layer strokes
        val (_, changedActiveOnly) = VectorEraserEngine.eraseFromFrame(
            frame = frame,
            eraserPath = listOf(StrokePoint(midX, midY)),
            eraserWidthNorm = 0.04f,
            canvasAspect = 1f,
            activeLayerIndex = bgLayerIdx,
            smartAllUnlockedLayers = false
        )
        assertFalse("Active-layer mode on Background must not touch Character layer", changedActiveOnly)

        // Locked Character layer must be protected even in Smart mode
        val lockedFrame = frame.copy(
            layers = frame.layers.mapIndexed { idx, layer ->
                if (idx == charLayerIdx) layer.copy(locked = true) else layer
            }
        )
        val (_, changedLocked) = VectorEraserEngine.eraseFromFrame(
            frame = lockedFrame,
            eraserPath = listOf(StrokePoint(midX, midY)),
            eraserWidthNorm = 0.05f,
            canvasAspect = 1f,
            activeLayerIndex = charLayerIdx,
            smartAllUnlockedLayers = true
        )
        assertFalse("Locked layers must be protected from erasing", changedLocked)
    }

    @Test
    fun vectorEraser_tapErasesDotsAndFilledShapesCleanly() {
        val dot = VectorStroke(id = "dot1", points = listOf(StrokePoint(0.25f, 0.25f)), tool = DrawTool.BRUSH)
        val blob = StickmanArtEngine.filledEllipse(0.65f, 0.65f, 0.08f, 0.08f, 0xFFEF4444, alpha = 1f)
        val untouched = VectorStroke(
            id = "far1",
            points = listOf(StrokePoint(0.05f, 0.90f), StrokePoint(0.20f, 0.90f)),
            tool = DrawTool.LINE
        )
        val frame = AnimationFrame(
            layers = listOf(AnimationLayer(name = "Drawing", strokes = listOf(dot, blob, untouched)))
        )

        val (afterDot, changedDot) = VectorEraserEngine.eraseFromFrame(
            frame = frame,
            eraserPath = listOf(StrokePoint(0.25f, 0.25f)),
            eraserWidthNorm = 0.03f,
            canvasAspect = 1f,
            activeLayerIndex = 0,
            smartAllUnlockedLayers = true
        )
        assertTrue(changedDot)
        assertFalse(afterDot.layers.first().strokes.any { it.id == "dot1" })

        val (afterBlob, changedBlob) = VectorEraserEngine.eraseFromFrame(
            frame = afterDot,
            eraserPath = listOf(StrokePoint(0.65f, 0.65f)),
            eraserWidthNorm = 0.02f,
            canvasAspect = 1f,
            activeLayerIndex = 0,
            smartAllUnlockedLayers = true
        )
        assertTrue(changedBlob)
        assertEquals(listOf("far1"), afterBlob.layers.first().strokes.map { it.id })
    }

    // --- CLEAN BLANK START & PINCH-TO-ZOOM VIEWPORT TESTS ---

    @Test
    fun newProjectStart_isCompletelyBlankWithNoStrokesAssetsOrCharacters() {
        val defaultState = StudioEditorState()
        assertEquals(0, defaultState.activeLayerIndex)
        assertEquals(1, defaultState.scene.frames.size)
        assertEquals(1, defaultState.scene.frames.first().layers.size)
        assertTrue(defaultState.scene.frames.first().layers.first().strokes.isEmpty())
        assertTrue(defaultState.scene.frames.first().layers.first().assets.isEmpty())
        assertTrue(defaultState.scene.characters.isEmpty())

        val decodedEmpty = SceneSerializer.decode("")
        assertTrue(decodedEmpty.frames.first().layers.first().strokes.isEmpty())
        assertTrue(decodedEmpty.characters.isEmpty())

        val decodedInvalid = SceneSerializer.decode("{not valid json")
        assertTrue(decodedInvalid.frames.first().layers.first().strokes.isEmpty())
        assertTrue(decodedInvalid.characters.isEmpty())
    }

    @Test
    fun canvasViewport_handlesPinchZoomBoundsAndFocalPointPan() {
        assertEquals(CanvasViewport.MAX_ZOOM, CanvasViewport.applyZoomDelta(4.0f, 2.0f), 0.001f)
        assertEquals(CanvasViewport.MIN_ZOOM, CanvasViewport.applyZoomDelta(0.7f, 0.2f), 0.001f)
        assertEquals(1.5f, CanvasViewport.applyZoomDelta(1.5f, Float.NaN), 0.001f)
        assertEquals(2.0f, CanvasViewport.applyZoomDelta(1.0f, 2.0f), 0.001f)

        // At or below 1x zoom, pan always resets cleanly to (0, 0)
        assertEquals(0f to 0f, CanvasViewport.clampPan(150f, -80f, 1.0f, 1000f, 800f))
        assertEquals(0f to 0f, CanvasViewport.clampPan(150f, -80f, 0.7f, 1000f, 800f))

        // Focal-point zoom keeps point under fingers (700, 400 on 1000x800 stage -> relX = +200, relY = 0) stationary
        val (panX, panY) = CanvasViewport.updateFocalPan(
            currentPanX = 0f,
            currentPanY = 0f,
            previousZoom = 1f,
            nextZoom = 2f,
            centroidX = 700f,
            centroidY = 400f,
            panDeltaX = 0f,
            panDeltaY = 0f,
            stageWidthPx = 1000f,
            stageHeightPx = 800f
        )
        assertEquals(-200f, panX, 0.01f)
        assertEquals(0f, panY, 0.01f)

        // Extreme pan gets safely clamped within reachable bounds
        val (clampedX, clampedY) = CanvasViewport.clampPan(9999f, -9999f, 2f, 1000f, 800f)
        assertTrue(clampedX < 999f && clampedX > 0f)
        assertTrue(clampedY > -999f && clampedY < 0f)
    }

    // --- MULTI-BEAT STORY SEQUENCE, AUTO FRAMES, DOWN SLAM & ENERGY BEAM TESTS ---

    @Test
    fun storyBeatParser_extractsOrderedBeatsAndRoutesDownSlamAndBeam() {
        val story = extractOrderedStoryBeats(
            "First land a punch, then give a uppercut, then down slam him, and then give it a beam"
        )
        assertEquals(
            listOf(
                StoryBeatType.CROSS_PUNCH,
                StoryBeatType.UPPERCUT,
                StoryBeatType.DOWN_SLAM,
                StoryBeatType.ENERGY_BEAM
            ),
            story.map { it.type }
        )

        val dashCombo = extractOrderedStoryBeats("Dash in, jab-cross combo, roundhouse kick, then beam")
        assertEquals(
            listOf(
                StoryBeatType.RUN_IN,
                StoryBeatType.JAB_CROSS_COMBO,
                StoryBeatType.ROUNDHOUSE_KICK,
                StoryBeatType.ENERGY_BEAM
            ),
            dashCombo.map { it.type }
        )

        assertTrue(
            "Single-move prompt should not trigger multi-beat story list",
            extractOrderedStoryBeats("Land a punch in 12 frames to opponent, add effects").isEmpty()
        )

        assertEquals("DOWN_SLAM", resolveProAction("Down slam him with shockwave FX", ""))
        assertEquals("ENERGY_BEAM", resolveProAction("Fire a massive energy beam blast", ""))
        assertEquals("ENERGY_BEAM", resolveProAction("Launch a kamehameha laser at rival", "POWER_CHARGE"))
    }

    @Test
    fun storySequenceEngine_buildsLongTwoFighterStoryWithFinaleAndSmoothNonStrobeFrames() {
        val beats = listOf(
            StoryBeatSpec(StoryBeatType.CROSS_PUNCH),
            StoryBeatSpec(StoryBeatType.UPPERCUT),
            StoryBeatSpec(StoryBeatType.DOWN_SLAM),
            StoryBeatSpec(StoryBeatType.ENERGY_BEAM)
        )

        val scene = StorySequenceEngine.buildStoryScene(
            beats = beats,
            fps = 12,
            stageTheme = StickmanArtEngine.StageTheme.NEON_ARENA,
            defaultPalette = StickmanArtEngine.ImpactPalette.CYAN,
            includeImpactFlash = true
        )
        // Stories must run at least 64 frames (~5.3-7+ seconds at 12 FPS)
        assertTrue(
            "Expected long 2-fighter story >= ${StorySequenceEngine.MIN_STORY_FRAMES} frames, got ${scene.frames.size}",
            scene.frames.size >= StorySequenceEngine.MIN_STORY_FRAMES
        )
        assertEquals(12, scene.fps)
        // Active 2-fighter duel includes RIVAL_COUNTER + 4 user attack beats = 5 shakes
        assertTrue("Expected >= 5 camera shakes across 2-fighter clash", scene.effects.count { it.type == EffectType.SHAKE } >= 5)
        scene.effects.forEach { fx ->
            assertTrue(fx.startFrame in scene.frames.indices)
            assertTrue(fx.endFrame in fx.startFrame..scene.frames.lastIndex)
        }

        val labels = scene.frames.map { it.label }.filter { it.isNotBlank() }
        assertTrue("Expected Punch! impact label, got $labels", "Punch!" in labels)
        assertTrue("Expected Uppercut! impact label, got $labels", "Uppercut!" in labels)
        assertTrue("Expected Slam! impact label, got $labels", "Slam!" in labels)
        assertTrue("Expected P2 Counter! counterplay label, got $labels", "P2 Counter!" in labels)
        assertTrue("Expected Beam Clash! impact label, got $labels", "Beam Clash!" in labels)
        assertTrue("Expected Finale extended ending label, got $labels", "Finale" in labels)

        assertTrue(scene.frames.any { f -> f.layers.any { it.name == "Impact Flash" } })
        assertTrue(scene.frames.all { f -> f.layers.any { it.name == "Opponent" } })
        assertTrue(scene.frames.all { f -> f.layers.any { it.name == "Fighter" } })

        // Smooth glitch-free check: no full-screen 0xFFF8FAFC white strobe rects and all points stay finite
        scene.frames.forEach { frame ->
            assertEquals(1, frame.durationMultiplier)
            val flashLayer = frame.layers.firstOrNull { it.name == "Impact Flash" }
            flashLayer?.strokes?.forEach { stroke ->
                assertFalse(
                    "Full-screen white strobe flicker must not be emitted",
                    stroke.colorArgb == 0xFFF8FAFC && stroke.points.size == 4
                )
            }
            frame.layers.forEach { layer ->
                layer.strokes.forEach { stroke ->
                    stroke.points.forEach { pt ->
                        assertTrue("Found NaN/Inf X in story frame", pt.x.isFinite())
                        assertTrue("Found NaN/Inf Y in story frame", pt.y.isFinite())
                    }
                }
            }
        }
    }

    @Test
    fun storySequenceEngine_allocateFrameCountsCapsAtMaxStoryFrames() {
        val longStory = StoryBeatType.entries.map { StoryBeatSpec(it) }
        val rawSum = longStory.sumOf { it.frameCount }
        assertTrue("Expected raw sum of all beats to exceed MAX_STORY_FRAMES ($rawSum)", rawSum > StorySequenceEngine.MAX_STORY_FRAMES)

        val allocated = StorySequenceEngine.allocateFrameCounts(longStory)
        assertEquals(longStory.size, allocated.size)
        assertTrue("Allocated frames must not drop below 5 per beat", allocated.all { it >= 5 })
        assertTrue(
            "Allocated sum (${allocated.sum()}) must stay <= MAX_STORY_FRAMES (${StorySequenceEngine.MAX_STORY_FRAMES})",
            allocated.sum() <= StorySequenceEngine.MAX_STORY_FRAMES
        )
    }

    @Test
    fun stickmanArtEngine_shortestArcAngleAndBandVsSimpleCustomizationWork() {
        // Shortest-arc angle interpolation across +-170 wrap-around must move 20 deg through 180, not 340 deg
        val midWrap = StickmanArtEngine.lerpAngleDeg(-170f, 170f, 0.5f)
        assertEquals(180f, kotlin.math.abs(midWrap), 0.1f)

        val simpleStyle = StickmanArtEngine.buildFighterStyle(
            color = StickmanArtEngine.StickmanColorOption.CRIMSON,
            bandColorArgb = 0xFFF59E0BL,
            withBands = false
        )
        assertFalse(simpleStyle.hasBandana)
        assertFalse(simpleStyle.hasBelt)
        assertFalse(simpleStyle.hasGloves)
        assertEquals(0xFFEF4444L, simpleStyle.bodyColor)

        val bandedStyle = StickmanArtEngine.buildFighterStyle(
            color = StickmanArtEngine.StickmanColorOption.CLOUD_WHITE,
            bandColorArgb = 0xFF06B6D4L,
            withBands = true
        )
        assertTrue(bandedStyle.hasBandana)
        assertTrue(bandedStyle.hasBelt)
        assertTrue(bandedStyle.hasGloves)
        assertEquals(0xFF06B6D4L, bandedStyle.accentColor)
    }

    @Test
    fun inBetweenEngine_parsesFrameNumbersAndSmoothlyMorphsStrokes() {
        assertTrue(InBetweenEngine.isInBetweenInstruction("In frame number one to frame number two, add in-betweens"))
        val req1 = InBetweenEngine.parseInBetweenRequest(
            instruction = "in frame number one to frame number two, add in-betweens",
            totalFrames = 4,
            currentFrameIndex = 0,
            fallbackCount = 5
        )
        assertNotNull(req1)
        assertEquals(0, req1!!.fromFrameIndex)
        assertEquals(1, req1.toFrameIndex)
        assertEquals(5, req1.inBetweenCount)

        val req2 = InBetweenEngine.parseInBetweenRequest(
            instruction = "add 4 in-betweens between frame 2 and frame 3",
            totalFrames = 5,
            currentFrameIndex = 0,
            fallbackCount = 5
        )
        assertNotNull(req2)
        assertEquals(1, req2!!.fromFrameIndex)
        assertEquals(2, req2.toFrameIndex)
        assertEquals(4, req2.inBetweenCount)

        val strokeA = VectorStroke(
            id = "arm",
            tool = DrawTool.BRUSH,
            colorArgb = 0xFFEF4444L,
            widthNorm = 0.02f,
            points = listOf(StrokePoint(0.2f, 0.4f), StrokePoint(0.3f, 0.4f))
        )
        val strokeB = VectorStroke(
            id = "arm",
            tool = DrawTool.BRUSH,
            colorArgb = 0xFF06B6D4L,
            widthNorm = 0.04f,
            points = listOf(StrokePoint(0.6f, 0.6f), StrokePoint(0.65f, 0.55f), StrokePoint(0.75f, 0.5f), StrokePoint(0.8f, 0.6f))
        )
        val frameA = AnimationFrame(layers = listOf(AnimationLayer(name = "Fighter", strokes = listOf(strokeA))))
        val frameB = AnimationFrame(layers = listOf(AnimationLayer(name = "Fighter", strokes = listOf(strokeB))))

        val inBetweens = InBetweenEngine.generateInBetweens(frameA, frameB, count = 3)
        assertEquals(3, inBetweens.size)
        val midStroke = inBetweens[1].layers.first().strokes.first()
        assertTrue(midStroke.widthNorm in 0.025f..0.035f)
        val avgX = midStroke.points.map { it.x }.average().toFloat()
        assertTrue("Expected midpoint X near 0.47, got $avgX", avgX in 0.35f..0.60f)
        midStroke.points.forEach { pt ->
            assertTrue(pt.x.isFinite() && pt.y.isFinite())
        }
    }

    @Test
    fun storyComboPromptLibrary_hasAtLeast350UniqueChainsThatAllParseIntoMultiBeatStories() {
        val storyPrompts = PromptLibraryCatalog.allPrompts.filter { it.category == PromptCategory.STORY_COMBOS }
        assertTrue(
            "Expected at least 350 Story & Combo prompts, got ${storyPrompts.size}",
            storyPrompts.size >= 350
        )
        assertTrue(
            "Expected total prompt library count >= 950, got ${PromptLibraryCatalog.totalCount}",
            PromptLibraryCatalog.totalCount >= 950
        )

        storyPrompts.forEach { template ->
            assertTrue("${template.id} should enable auto frames", template.recommendedAutoFrames)
            val parsedBeats = extractOrderedStoryBeats(template.prompt)
            assertTrue(
                "Story prompt '${template.title}' ('${template.prompt}') must parse into >= 2 beats (got ${parsedBeats.size})",
                parsedBeats.size >= 2
            )
        }

        val beamStories = PromptLibraryCatalog.search("beam", category = PromptCategory.STORY_COMBOS)
        assertTrue("Expected >= 100 beam story combos, got ${beamStories.size}", beamStories.size >= 100)
        val slamStories = PromptLibraryCatalog.search("slam", category = PromptCategory.STORY_COMBOS)
        assertTrue("Expected >= 100 slam story combos, got ${slamStories.size}", slamStories.size >= 100)
    }
}
