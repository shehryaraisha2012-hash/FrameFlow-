package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.AnimationFrame
import com.example.data.AnimationScene
import com.example.data.AnimationValidationReport
import com.example.data.AppliedEffect
import com.example.data.CharacterPart
import com.example.data.CharacterRig
import com.example.data.EasingType
import com.example.data.MotionKeyframeSpec
import com.example.data.PartPoseTransform
import com.example.data.VectorStroke
import com.example.engine.AnimationEngine
import com.example.engine.AnimationValidator
import com.example.engine.InBetweenEngine
import com.example.engine.StickmanArtEngine
import com.example.engine.StorySequenceEngine
import com.example.engine.StorySequenceEngine.StoryBeatSpec
import com.example.engine.StorySequenceEngine.StoryBeatType
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseStoppedException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private const val TAG = "AiAnimationService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
)
private val FRAME_COUNT_REGEX = Regex("\\b(?:in\\s+)?(\\d{1,2})\\s*(?:frames?|fps|f)\\b", RegexOption.IGNORE_CASE)

internal fun extractRequestedFrameCount(instruction: String): Int? {
    val match = FRAME_COUNT_REGEX.find(instruction) ?: return null
    val raw = match.groupValues.getOrNull(1)?.toIntOrNull() ?: return null
    if (match.value.contains("fps", ignoreCase = true)) return null
    return raw.coerceIn(4, 24)
}

private val STARTER_STROKE_IDS = setOf(
    "torso", "head", "eye_l", "eye_r", "smile",
    "arm_l", "arm_r", "leg_l", "leg_r", "ground"
)

private val PRO_COMBAT_KEYWORDS = listOf(
    "punch", "uppercut", "jab", "cross", "combo", "kick", "roundhouse",
    "opponent", "enemy", "rival", "fight", "spar", "ko", "slash", "sword",
    "katana", "landing", "slam", "down slam", "meteor slam", "superhero",
    "aura", "power up", "power-up", "beam", "kamehameha", "laser",
    "dodge", "backstep", "block", "parry", "walk", "walking", "run", "running",
    "sprint", "jog", "dash", "jump", "flip", "lightning", "explosion", "shockwave",
    "fx", "effect", "effects", "then"
)

private val VALID_PRO_ACTIONS = setOf(
    "CROSS_PUNCH", "JAB_CROSS_COMBO", "UPPERCUT", "DOWN_SLAM", "ROUNDHOUSE_KICK",
    "FLYING_KICK", "ENERGY_SLASH", "HERO_LANDING", "POWER_CHARGE", "ENERGY_BEAM",
    "BACKSTEP_DODGE", "RUN_SPRINT", "WALK_CYCLE", "HIGH_JUMP", "FRIENDLY_WAVE"
)

private val STORY_DELIMITER_REGEX = Regex(
    "(?:\\s*(?:->|→|;|\\n|,|\\band\\s+then\\b|\\bthen\\b|\\bafter\\s+that\\b|\\bnext\\b|\\bfinally\\b|\\bfollowed\\s+by\\b)\\s*)+",
    RegexOption.IGNORE_CASE
)

private val STORY_PREFIX_REGEX = Regex(
    "^(?:first(?:ly)?|now|start(?:ing)?\\s+(?:by|with)|and|also|afterwards|lastly)\\s+",
    RegexOption.IGNORE_CASE
)

private fun hasWord(text: String, vararg words: String): Boolean {
    return words.any { w ->
        Regex("\\b${Regex.escape(w)}\\b", RegexOption.IGNORE_CASE).containsMatchIn(text)
    }
}

private fun mapClauseToBeatType(clause: String): StoryBeatType? {
    val clean = STORY_PREFIX_REGEX.replace(clause.trim().lowercase(), "").trim()
    if (clean.isBlank()) return null

    val mentionsWaveFx = hasWord(clean, "shockwave", "energy wave", "slash wave", "blast wave", "beam wave", "wave slash")
    val mentionsWeapon = hasWord(clean, "slash", "slashes", "sword", "katana", "blade", "cleave", "scythe", "spear", "dagger", "staff", "hammer")

    return when {
        hasWord(clean, "beam", "kamehameha", "laser", "final flash", "blast beam", "energy beam", "blast him") -> StoryBeatType.ENERGY_BEAM
        hasWord(clean, "down slam", "air slam", "meteor slam", "slam him", "slam down", "smash down", "spike") -> StoryBeatType.DOWN_SLAM
        hasWord(clean, "combo", "flurry", "barrage", "two punches", "1-2") ||
            (hasWord(clean, "jab") && hasWord(clean, "cross")) -> StoryBeatType.JAB_CROSS_COMBO
        hasWord(clean, "uppercut", "shoryu", "rising punch") -> StoryBeatType.UPPERCUT
        hasWord(clean, "flying kick", "jump kick", "dropkick", "flying knee") -> StoryBeatType.FLYING_KICK
        hasWord(clean, "roundhouse", "spin kick", "tornado kick", "axe kick", "sweep kick", "heel hook") -> StoryBeatType.ROUNDHOUSE_KICK
        hasWord(clean, "kick", "kicks", "kicking", "knee") -> StoryBeatType.ROUNDHOUSE_KICK
        mentionsWeapon -> StoryBeatType.ENERGY_SLASH
        hasWord(clean, "punch", "punches", "punching", "jab", "haymaker", "hook", "backfist", "straight", "cross", "hit him") -> StoryBeatType.CROSS_PUNCH
        hasWord(clean, "power up", "power-up", "aura", "charge", "charging", "transform", "transformation", "awakening", "vortex") -> StoryBeatType.POWER_CHARGE
        hasWord(clean, "hero landing", "superhero landing", "3-point", "sky drop", "ground landing", "landing") -> StoryBeatType.HERO_LANDING
        hasWord(clean, "slam", "smash", "crush") -> StoryBeatType.DOWN_SLAM
        hasWord(clean, "dodge", "dodging", "backstep", "evade", "duck", "weave", "matrix", "slip") -> StoryBeatType.BACKSTEP_DODGE
        hasWord(clean, "run", "running", "sprint", "sprinting", "jog", "jogging", "dash", "chase") -> StoryBeatType.RUN_IN
        hasWord(clean, "walk", "walking", "stroll", "march", "approach", "sneak", "sneaking", "tiptoe", "strut", "patrol") -> StoryBeatType.WALK_IN
        hasWord(clean, "jump", "jumping", "leap", "hop", "bounce", "backflip", "frontflip", "cartwheel") -> StoryBeatType.HIGH_JUMP
        hasWord(clean, "hello", "hi", "goodbye", "bye", "greet", "greeting", "friendly wave", "double wave") ||
            (hasWord(clean, "wave", "waving") && !mentionsWaveFx && !mentionsWeapon) -> StoryBeatType.FRIENDLY_WAVE
        else -> null
    }
}

/**
 * Extracts an ordered sequence of story beats when the prompt chains 2 or more moves
 * (e.g. "first land a punch, then give a uppercut, then down slam him, and then give it a beam").
 */
internal fun extractOrderedStoryBeats(instruction: String): List<StoryBeatSpec> {
    val clauses = STORY_DELIMITER_REGEX.split(instruction)
        .map { it.trim() }
        .filter { it.isNotEmpty() }
    if (clauses.size < 2) return emptyList()
    val beats = clauses.mapNotNull { clause ->
        mapClauseToBeatType(clause)?.let { StoryBeatSpec(type = it) }
    }
    return if (beats.size >= 2) beats else emptyList()
}

internal fun resolveProAction(instruction: String, aiAction: String): String {
    val low = instruction.lowercase()
    val cleanAi = aiAction.trim().uppercase().takeIf { it in VALID_PRO_ACTIONS }

    val mentionsPunch = hasWord(low, "punch", "punches", "punching", "jab", "haymaker", "hook", "backfist", "straight", "cross", "uppercut")
    val mentionsKick = hasWord(low, "kick", "kicks", "kicking", "roundhouse", "dropkick", "knee")
    val mentionsWeapon = hasWord(low, "slash", "slashes", "sword", "katana", "blade", "cleave", "scythe", "spear", "dagger", "staff", "hammer")
    val mentionsWaveFx = hasWord(low, "shockwave", "energy wave", "slash wave", "blast wave", "beam wave", "wave slash")
    val mentionsGreetWave = hasWord(low, "hello", "hi", "goodbye", "bye", "greet", "greeting", "friendly wave", "double wave") ||
        (hasWord(low, "wave", "waving") && !mentionsWaveFx && !mentionsWeapon)

    return when {
        // 1. Signature energy beam & down-slam intents BEFORE generic punch/landing/charge
        hasWord(low, "beam", "kamehameha", "laser", "final flash", "blast beam", "energy beam") -> "ENERGY_BEAM"
        hasWord(low, "down slam", "air slam", "meteor slam", "slam him", "slam down", "smash down", "spike") -> "DOWN_SLAM"

        // 2. Specific strike / combo intents BEFORE generic "land" / "wave" / "jump"
        hasWord(low, "combo", "flurry", "barrage", "two punches", "1-2") ||
            (hasWord(low, "jab") && hasWord(low, "cross")) -> "JAB_CROSS_COMBO"
        hasWord(low, "uppercut", "shoryu") -> "UPPERCUT"
        hasWord(low, "flying kick", "jump kick", "dropkick", "flying knee") -> "FLYING_KICK"
        hasWord(low, "roundhouse", "spin kick", "tornado kick", "axe kick", "sweep kick", "heel hook") -> "ROUNDHOUSE_KICK"
        mentionsKick -> if (hasWord(low, "flying", "air", "jump", "leap")) "FLYING_KICK" else "ROUNDHOUSE_KICK"
        mentionsWeapon -> "ENERGY_SLASH"
        mentionsPunch -> "CROSS_PUNCH"

        // 3. Locomotion (word-boundary safe so "moonwalk" / "sidewalk" / "drunk" don't misroute)
        hasWord(low, "walk", "walking", "stroll", "march", "sneak", "sneaking", "tiptoe", "strut", "limp", "shamble", "trudge", "patrol") -> "WALK_CYCLE"
        hasWord(low, "run", "running", "sprint", "sprinting", "jog", "jogging", "dash", "hurdle", "chase") -> "RUN_SPRINT"

        // 4. Evasion & Defense
        hasWord(low, "dodge", "dodging", "backstep", "evade", "duck", "weave", "matrix", "slip") -> "BACKSTEP_DODGE"

        // 5. Power-Ups / Energy / Pure FX
        hasWord(low, "power up", "power-up", "aura", "charge", "charging", "transform", "transformation", "awakening", "fireball", "levitation", "vortex", "healing") -> "POWER_CHARGE"

        // 6. Landings & Jumps ("land a punch" is already captured above!)
        hasWord(low, "hero landing", "superhero landing", "slam landing", "3-point", "sky drop", "crash", "stomp", "ground slam") ||
            (hasWord(low, "landing", "land", "slam") && !mentionsPunch && !mentionsKick && !mentionsWeapon) -> "HERO_LANDING"
        hasWord(low, "jump", "jumping", "leap", "hop", "bounce", "pogo", "backflip", "frontflip", "cartwheel", "ollie") -> "HIGH_JUMP"

        // 7. Friendly greeting wave (never catches "shockwave" or "energy wave")
        mentionsGreetWave -> "FRIENDLY_WAVE"

        // 8. Standalone VFX / FX prompts — respect Gemini's choice or pick a dramatic showcase move
        hasWord(low, "lightning", "electric", "spark", "sparks", "blast", "explosion", "smoke", "effect", "effects", "fx", "vfx") ->
            cleanAi ?: if (hasWord(low, "opponent", "enemy", "rival", "fight")) "CROSS_PUNCH" else "POWER_CHARGE"

        // 9. Trust Gemini's own chosen actionType if valid!
        cleanAi != null -> cleanAi
        else -> "CROSS_PUNCH"
    }
}

internal fun resolveStageTheme(
    instruction: String,
    aiStage: String,
    resolvedAction: String
): StickmanArtEngine.StageTheme {
    val low = instruction.lowercase()
    return when {
        hasWord(low, "rooftop", "city", "moon", "midnight") -> StickmanArtEngine.StageTheme.ROOFTOP
        hasWord(low, "neon", "cyber", "void", "dark arena") -> StickmanArtEngine.StageTheme.NEON_ARENA
        hasWord(low, "white", "clean", "light", "minimal", "studio") -> StickmanArtEngine.StageTheme.LIGHT_STUDIO
        hasWord(low, "dojo", "sunset", "dusk") -> StickmanArtEngine.StageTheme.DOJO
        aiStage.isNotBlank() -> StickmanArtEngine.StageTheme.fromName(aiStage)
        resolvedAction in setOf("FLYING_KICK", "HERO_LANDING") -> StickmanArtEngine.StageTheme.ROOFTOP
        resolvedAction in setOf("UPPERCUT", "DOWN_SLAM", "ENERGY_BEAM", "ENERGY_SLASH") -> StickmanArtEngine.StageTheme.NEON_ARENA
        resolvedAction in setOf("WALK_CYCLE", "HIGH_JUMP", "FRIENDLY_WAVE", "BACKSTEP_DODGE") -> StickmanArtEngine.StageTheme.LIGHT_STUDIO
        else -> StickmanArtEngine.StageTheme.DOJO
    }
}

internal fun resolveImpactPalette(
    instruction: String,
    aiPalette: String,
    resolvedAction: String
): StickmanArtEngine.ImpactPalette {
    val low = instruction.lowercase()
    return when {
        hasWord(low, "cyan", "ice", "blue", "electric", "lightning", "emerald", "frost") -> StickmanArtEngine.ImpactPalette.CYAN
        hasWord(low, "violet", "purple", "shadow", "void", "dark") -> StickmanArtEngine.ImpactPalette.VIOLET
        hasWord(low, "gold", "golden", "yellow", "super") -> StickmanArtEngine.ImpactPalette.GOLD
        hasWord(low, "fire", "fiery", "red", "crimson", "explosion", "meteor") -> StickmanArtEngine.ImpactPalette.FIRE
        aiPalette.isNotBlank() -> StickmanArtEngine.ImpactPalette.fromName(aiPalette)
        resolvedAction in setOf("UPPERCUT", "FLYING_KICK", "ENERGY_SLASH", "ENERGY_BEAM") -> StickmanArtEngine.ImpactPalette.CYAN
        resolvedAction in setOf("HERO_LANDING", "DOWN_SLAM") -> StickmanArtEngine.ImpactPalette.VIOLET
        resolvedAction in setOf("ROUNDHOUSE_KICK", "POWER_CHARGE") -> StickmanArtEngine.ImpactPalette.GOLD
        else -> StickmanArtEngine.ImpactPalette.FIRE
    }
}

internal fun resolveOpponentStyle(instruction: String, opponentStyleRaw: String): String {
    val low = instruction.lowercase()
    return when {
        hasWord(low, "block", "blocks", "blocked", "blocking", "guard", "parry", "shield") -> "BLOCKING"
        hasWord(low, "dodge", "dodges", "dodging", "miss", "evade", "whiff") -> "DODGING"
        opponentStyleRaw in setOf("BLOCKING", "DODGING", "STUNNED_KO") -> opponentStyleRaw
        else -> "STUNNED_KO"
    }
}

internal fun shouldMirrorLeft(instruction: String, directionSetting: String): Boolean {
    if (directionSetting.equals("Left", ignoreCase = true)) return true
    if (directionSetting.equals("Right", ignoreCase = true)) return false
    val low = instruction.lowercase()
    return hasWord(low, "left", "leftward", "backward", "backwards") && !hasWord(low, "right")
}

internal fun mirrorFramesHorizontally(frames: List<AnimationFrame>): List<AnimationFrame> =
    frames.map { frame ->
        frame.copy(
            layers = frame.layers.map { layer ->
                if (layer.name.equals("Background", true)) layer
                else layer.copy(
                    strokes = layer.strokes.map { stroke ->
                        stroke.copy(
                            points = stroke.points.map { p -> p.copy(x = (1f - p.x).coerceIn(-0.4f, 1.4f)) }
                        )
                    }
                )
            }
        )
    }

data class AiMotionSettings(
    val frameCount: Int = 8,
    val motionStyle: String = "Smooth",
    val direction: String = "Auto",
    val loop: Boolean = true,
    val preserveStyle: Boolean = true,
    val animationMode: String = "AUTO", // "AUTO", "PRO_FIGHTER", "KEEP_STROKES"
    val autoFrameCount: Boolean = true,
    val stickmanAppearance: StickmanArtEngine.StickmanAppearanceSpec = StickmanArtEngine.StickmanAppearanceSpec()
)

data class DetectedRigPart(
    val name: String,
    val parentName: String?,
    val strokeIds: List<String>,
    val pivotX: Float,
    val pivotY: Float
)

data class AiAnimationPlan(
    val id: String = UUID.randomUUID().toString().take(8),
    val needsClarification: Boolean,
    val clarificationQuestion: String,
    val interpretation: String,
    val actionSummary: String,
    val motionPlanSummary: String,
    val detectedParts: List<DetectedRigPart>,
    val keyframes: List<MotionKeyframeSpec>,
    val generatedRig: CharacterRig?,
    val generatedFrames: List<AnimationFrame>,
    val validation: AnimationValidationReport,
    val stylePreservationNote: String,
    val originalInstruction: String,
    val generatedEffects: List<AppliedEffect> = emptyList(),
    val hasOpponent: Boolean = false,
    val fxCount: Int = 0,
    val suggestedBackgroundColorArgb: Long? = null,
    val suggestedFps: Int? = null,
    val usedProFighterEngine: Boolean = false,
    val storyBeatsSummary: List<String> = emptyList(),
    val isStorySequence: Boolean = false,
    val insertBetweenRange: Pair<Int, Int>? = null
)

/**
 * Real multimodal Gemini AI Animation Director & Motion Rigger via Firebase AI Logic.
 *
 * Uses compact pose keyframes + hierarchical parent-child rig propagation baked by
 * [AnimationEngine] so output never truncates, limbs stay attached around anatomical
 * pivots, and original artwork strokes/colors/proportions are preserved exactly.
 */
class AiAnimationService {

    private val partTransformSchema = Schema.obj(
        properties = mapOf(
            "partName" to Schema.string(description = "Exact part name matching detectedParts"),
            "dx" to Schema.double(description = "Local horizontal delta (-0.45..0.45)"),
            "dy" to Schema.double(description = "Local vertical delta (-0.45..0.45)"),
            "rotationDeg" to Schema.double(description = "Rotation in degrees around pivot (-180..180)"),
            "scaleX" to Schema.double(description = "Horizontal scale around pivot (0.6..1.5)"),
            "scaleY" to Schema.double(description = "Vertical scale around pivot (0.6..1.5)"),
            "bendX" to Schema.double(description = "Optional tip bend offset (-0.12..0.12)")
        ),
        optionalProperties = listOf("dx", "dy", "scaleX", "scaleY", "bendX")
    )

    private val responseSchema = Schema.obj(
        properties = mapOf(
            "needsClarification" to Schema.boolean(description = "True only if request is too ambiguous to animate faithfully"),
            "clarificationQuestion" to Schema.string(description = "Short question if needsClarification is true, else empty string"),
            "interpretation" to Schema.string(description = "Summary of subject, action, direction, speed, and preserved constraints"),
            "actionSummary" to Schema.string(description = "Short title e.g. 'Smooth 10-frame jump arc'"),
            "motionPlanSummary" to Schema.string(description = "Brief pose-by-pose motion plan (start -> mid -> end)"),
            "stylePreservationNote" to Schema.string(description = "How original strokes, colors, and proportions are preserved"),
            "requestedFrameCount" to Schema.integer(description = "If user explicitly asked for a number of frames (e.g. 'in 12 frames'), echo that clamped 4..24; else 0"),
            "actionType" to Schema.enumeration(
                values = listOf(
                    "CROSS_PUNCH", "JAB_CROSS_COMBO", "UPPERCUT", "DOWN_SLAM", "ROUNDHOUSE_KICK",
                    "FLYING_KICK", "ENERGY_SLASH", "HERO_LANDING", "POWER_CHARGE", "ENERGY_BEAM",
                    "BACKSTEP_DODGE", "RUN_SPRINT", "WALK_CYCLE", "HIGH_JUMP", "FRIENDLY_WAVE"
                ),
                description = "Best matching pro 2-bone choreography move when directing a single fighter move"
            ),
            "storyBeats" to Schema.array(
                description = "When the user describes a multi-step story or combo chain (e.g. 'first punch, then uppercut, then down slam, then beam'), list EVERY beat in exact chronological order. Leave empty for single moves.",
                items = Schema.obj(
                    properties = mapOf(
                        "beatType" to Schema.enumeration(
                            values = StoryBeatType.entries.map { it.name },
                            description = "Chronological move type for this story beat"
                        ),
                        "palette" to Schema.enumeration(
                            values = listOf("FIRE", "CYAN", "VIOLET", "GOLD"),
                            description = "Optional VFX palette for this beat"
                        )
                    ),
                    optionalProperties = listOf("palette")
                )
            ),
            "stageTheme" to Schema.enumeration(
                values = listOf("DOJO", "ROOFTOP", "NEON_ARENA", "LIGHT_STUDIO"),
                description = "Atmosphere/stage backdrop matching the prompt mood"
            ),
            "impactPalette" to Schema.enumeration(
                values = listOf("FIRE", "CYAN", "VIOLET", "GOLD"),
                description = "Impact VFX & energy color palette"
            ),
            "includeImpactFlash" to Schema.boolean(description = "True for punch/kick/combo/uppercut/down slam/beam hits to insert a Sakuga black-and-white impact flash frame"),
            "addOpponent" to Schema.boolean(description = "True when user asks to fight, punch, kick, hit, slash, slam, beam, or interact with an opponent/enemy/rival"),
            "opponentStyle" to Schema.enumeration(
                values = listOf("NONE", "STANDING_RIVAL", "DODGING", "BLOCKING", "STUNNED_KO"),
                description = "How the opponent reacts when hit"
            ),
            "opponentHitTimeT" to Schema.double(description = "Normalized impact time t (0.15..0.85) when the attack lands on the opponent"),
            "opponentKnockback" to Schema.double(description = "Knockback force 0.0..1.0"),
            "fxEvents" to Schema.array(
                description = "Timed anime visual effects and camera shake synced to the action/impact",
                items = Schema.obj(
                    properties = mapOf(
                        "fxType" to Schema.enumeration(
                            values = listOf(
                                "IMPACT_BURST", "CHALK_WAVE", "SHOCKWAVE", "DUST_PUFF",
                                "SPEED_LINES", "LIGHTNING", "SCREEN_SHAKE", "MOTION_TRAIL",
                                "SCALE_PULSE", "FADE_OUT"
                            ),
                            description = "Visual FX type"
                        ),
                        "startT" to Schema.double(description = "Start time 0.0..1.0"),
                        "endT" to Schema.double(description = "End time 0.0..1.0"),
                        "x" to Schema.double(description = "Normalized X position 0.0..1.0 (e.g. 0.65 for impact on right)"),
                        "y" to Schema.double(description = "Normalized Y position 0.0..1.0 (e.g. 0.44 for punch height)"),
                        "scale" to Schema.double(description = "Effect scale 0.5..1.8"),
                        "intensity" to Schema.double(description = "Effect intensity 0.2..1.0")
                    ),
                    optionalProperties = listOf("x", "y", "scale", "intensity")
                )
            ),
            "detectedParts" to Schema.array(
                description = "Hierarchical parts mapped to exact stroke IDs with anatomical pivot coordinates (0..1)",
                items = Schema.obj(
                    properties = mapOf(
                        "name" to Schema.string(description = "Unique part name (e.g. torso, head, left_arm, right_arm, left_leg, right_leg, body)"),
                        "parentName" to Schema.string(description = "Parent part name for hierarchy (e.g. head/arms/legs attach to torso), or empty string for root/static"),
                        "strokeIds" to Schema.array(items = Schema.string(), description = "Exact stroke IDs from the provided manifest"),
                        "pivotX" to Schema.double(description = "Pivot joint X in 0..1 space"),
                        "pivotY" to Schema.double(description = "Pivot joint Y in 0..1 space")
                    ),
                    optionalProperties = listOf("parentName")
                )
            ),
            "keyframes" to Schema.array(
                description = "3 to 6 compact key poses across t=0.0..1.0. Our deterministic engine smoothly interpolates all requested intermediate frames with parent->child rig propagation!",
                items = Schema.obj(
                    properties = mapOf(
                        "t" to Schema.double(description = "Normalized time from 0.0 (start) to 1.0 (end)"),
                        "easing" to Schema.enumeration(
                            values = listOf("LINEAR", "EASE_IN", "EASE_OUT", "EASE_IN_OUT", "SMOOTH_STEP"),
                            description = "Interpolation curve from this keyframe to the next"
                        ),
                        "transforms" to Schema.array(
                            items = partTransformSchema,
                            description = "Only parts that move in this pose"
                        )
                    )
                )
            )
        ),
        optionalProperties = listOf(
            "clarificationQuestion", "motionPlanSummary", "requestedFrameCount",
            "actionType", "storyBeats", "stageTheme", "impactPalette", "includeImpactFlash",
            "addOpponent", "opponentStyle", "opponentHitTimeT", "opponentKnockback", "fxEvents"
        )
    )

    private val systemText = """
        You are FrameFlow's Principal 2D Animation Director, Sakuga Combat Choreographer & Motion Rigger.
        
        MODE SELECTION:
        - When PRO CHOREOGRAPHY MODE is true (blank canvas, default unmodified starter template, or user asks for a dynamic fight/combat move),
          set detectedParts=[], keyframes=[], and direct the full anime stick-fighter scene via:
          actionType, stageTheme, impactPalette, includeImpactFlash, requestedFrameCount,
          addOpponent, opponentStyle ("STUNNED_KO", "BLOCKING", or "DODGING"), opponentHitTimeT (0.40..0.52),
          opponentKnockback (0.65..0.95), and optional extra fxEvents (e.g. LIGHTNING, CHALK_WAVE, SCREEN_SHAKE).
          Our isotropic 2-bone StickmanArtEngine will render tapered fighters, exact fist-to-jaw contact, smear arcs, sparks & hit-stop flash frames!
        - When KEEP STROKES MODE is true (user drew custom artwork to preserve), map their EXACT real stroke IDs into
          a hierarchical character/object rig (detectedParts with parentName), then output ONLY 3 to 6 compact pose KEYFRAMES (t from 0.0 to 1.0).
        
        COMBAT, STORY SEQUENCES, OPPONENT & EFFECTS RULES:
        - When the prompt asks for a multi-step story/sequence (2+ moves in order, e.g. "first land a punch, then uppercut, then down slam him, then fire a beam"):
          Populate `storyBeats` with EVERY move in exact chronological order using StoryBeatType names:
          WALK_IN, RUN_IN, CROSS_PUNCH, JAB_CROSS_COMBO, UPPERCUT, DOWN_SLAM, ROUNDHOUSE_KICK, FLYING_KICK,
          ENERGY_SLASH, POWER_CHARGE, ENERGY_BEAM, HERO_LANDING, BACKSTEP_DODGE, HIGH_JUMP, FRIENDLY_WAVE.
          Do NOT drop or reorder any beat! Our StorySequenceEngine automatically allocates the ideal frame count for every beat (up to 120 frames total).
        - When frame count is AUTO, set requestedFrameCount=0 unless the user explicitly typed a number of frames.
        - Honor explicit frame counts requested by the user (e.g. "in 12 frames" -> requestedFrameCount=12).
        - Pick the best actionType for single moves:
          • "combo", "jab cross", "two punches" -> JAB_CROSS_COMBO
          • "beam", "kamehameha", "laser" -> ENERGY_BEAM
          • "down slam", "meteor slam", "slam him", "spike" -> DOWN_SLAM
          • "roundhouse", "spin kick" -> ROUNDHOUSE_KICK
          • "flying kick", "jump kick" -> FLYING_KICK
          • "uppercut" -> UPPERCUT
          • "slash", "sword", "katana" -> ENERGY_SLASH
          • "hero landing", "superhero landing" -> HERO_LANDING
          • "charge", "power up", "aura" -> POWER_CHARGE
          • "dodge", "backstep" -> BACKSTEP_DODGE
          • "punch", "hit", "knockout" -> CROSS_PUNCH
        - Pick stageTheme to maximize dramatic contrast (DOJO for punches/combos/kicks, ROOFTOP for flying kicks/landings, NEON_ARENA for uppercuts/down slams/beams/slashes, LIGHT_STUDIO only if user asks for white/clean/minimal).
        - Pick opponentStyle="BLOCKING" if user asks for a block/guard/parry, "DODGING" for miss/evade, else "STUNNED_KO".
        - Pick impactPalette to match the energy mood (FIRE for brutal punches/combos, CYAN for beams/lightning/slashes/uppercuts, VIOLET for landings/down slams, GOLD for roundhouse/power-ups).
        - Always set includeImpactFlash=true on solid hits (punches, combos, uppercuts, down slams, beams, kicks).
        
        CRITICAL HIERARCHY RULES (when keeping custom user strokes):
        - Put root body/torso motion (walking dx, jumping dy, squash/stretch scaleY, leaning rotationDeg) on the root part (e.g. "torso" with parentName="").
        - Attach child parts ("head", "left_arm", "right_arm", "left_leg", "right_leg") with parentName="torso" so they NEVER detach!
        - DO NOT repeat the torso's dx/dy on child parts! Child transforms are purely LOCAL relative to their parent pivot.
        - Assign flat ground/background lines to "background_static" with parentName="" and DO NOT move it.
        - If an existing custom user rig is provided, preserve its part names, strokeIds, parents, and pivots unless empty.
        - Set needsClarification=true ONLY if the prompt is completely meaningless.
    """.trimIndent()

    private fun buildModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = content { text(systemText) },
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = responseSchema
                maxOutputTokens = 6144
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryModel by lazy {
        buildModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        buildModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; failing over to gemini-3.5-flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary model transient failure; failing over to gemini-3.5-flash-lite", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun generateMotionPlan(
        frameBitmap: Bitmap,
        scene: AnimationScene,
        sourceFrameIndex: Int,
        activeLayerIndex: Int,
        instruction: String,
        settings: AiMotionSettings,
        previousPlan: AiAnimationPlan? = null
    ): AiAnimationPlan {
        val sourceFrame = scene.frames[sourceFrameIndex.coerceIn(0, scene.frames.lastIndex)]
        val existingRig = scene.characters.firstOrNull()

        if (InBetweenEngine.isInBetweenInstruction(instruction)) {
            if (scene.frames.size < 2) {
                return AiAnimationPlan(
                    needsClarification = true,
                    clarificationQuestion = "Add or draw at least 2 frames in your project first so AI can create in-betweens between them.",
                    interpretation = "Requested frame in-betweening, but project has only ${scene.frames.size} frame.",
                    actionSummary = "Need 2+ frames for In-Betweens",
                    motionPlanSummary = "",
                    detectedParts = emptyList(),
                    keyframes = emptyList(),
                    generatedRig = existingRig,
                    generatedFrames = emptyList(),
                    validation = AnimationValidator.validate(sourceFrame, listOf(sourceFrame), existingRig),
                    stylePreservationNote = "In-betweens preserve exact strokes & colors between your two selected frames.",
                    originalInstruction = instruction
                )
            }
            val defaultCount = if (settings.autoFrameCount) 5 else settings.frameCount.coerceIn(1, 24)
            val fallbackFrom = sourceFrameIndex.coerceIn(0, scene.frames.lastIndex - 1)
            val req = InBetweenEngine.parseInBetweenRequest(
                instruction = instruction,
                totalFrames = scene.frames.size,
                currentFrameIndex = sourceFrameIndex,
                fallbackCount = defaultCount
            ) ?: InBetweenEngine.InBetweenRequest(
                fromFrameIndex = fallbackFrom,
                toFrameIndex = (fallbackFrom + 1).coerceAtMost(scene.frames.lastIndex),
                inBetweenCount = defaultCount
            )
            val fromFrame = scene.frames[req.fromFrameIndex]
            val toFrame = scene.frames[req.toFrameIndex]
            val ibFrames = InBetweenEngine.generateInBetweens(
                fromFrame = fromFrame,
                toFrame = toFrame,
                count = req.inBetweenCount
            )
            val fullValidationSeq = listOf(fromFrame) + ibFrames + listOf(toFrame)
            val validation = AnimationValidator.validate(fromFrame, fullValidationSeq, existingRig)
            val fromNum = req.fromFrameIndex + 1
            val toNum = req.toFrameIndex + 1
            return AiAnimationPlan(
                needsClarification = false,
                clarificationQuestion = "",
                interpretation = "Generated ${ibFrames.size} smooth in-between frames bridging Frame $fromNum to Frame $toNum.",
                actionSummary = "${ibFrames.size} In-Betweens (F$fromNum → F$toNum)",
                motionPlanSummary = "Arc-length resampled strokes & transforms morphed smoothly from Frame $fromNum to Frame $toNum",
                detectedParts = emptyList(),
                keyframes = emptyList(),
                generatedRig = existingRig,
                generatedFrames = ibFrames,
                validation = validation,
                stylePreservationNote = "Preserves every stroke, color, thickness, layer & placed asset smoothly across Frame $fromNum → Frame $toNum.",
                originalInstruction = instruction,
                insertBetweenRange = req.fromFrameIndex to req.toFrameIndex
            )
        }

        val allVisibleStrokes = mutableListOf<Pair<Int, VectorStroke>>()
        sourceFrame.layers.forEachIndexed { li, layer ->
            if (layer.visible) {
                layer.strokes.forEach { stroke -> allVisibleStrokes.add(li to stroke) }
            }
        }
        val blankCanvasMode = allVisibleStrokes.isEmpty()
        val isUnmodifiedStarter = existingRig?.id == "rig_starter" &&
            allVisibleStrokes.isNotEmpty() &&
            allVisibleStrokes.all { it.second.id in STARTER_STROKE_IDS }
        val lowInstruction = instruction.lowercase()
        val promptRequestsCombat = PRO_COMBAT_KEYWORDS.any { it in lowInstruction }
        val useProChoreography = when (settings.animationMode.uppercase()) {
            "PRO_FIGHTER" -> true
            "KEEP_STROKES" -> blankCanvasMode
            else -> blankCanvasMode || isUnmodifiedStarter || (promptRequestsCombat && isUnmodifiedStarter)
        }
        val effectiveFrameCount = extractRequestedFrameCount(instruction) ?: settings.frameCount.coerceIn(4, 24)
        val effectiveSettings = settings.copy(frameCount = effectiveFrameCount)

        val manifest = if (useProChoreography) "[]" else buildStrokeManifest(allVisibleStrokes)
        val rigContext = when {
            useProChoreography -> "PRO CHOREOGRAPHY MODE: Direct a full isotropic 2-bone stick-fighter scene via actionType, stageTheme, impactPalette, includeImpactFlash, requestedFrameCount, addOpponent, opponentStyle, opponentHitTimeT, opponentKnockback, and optional extra fxEvents."
            existingRig != null && existingRig.parts.isNotEmpty() -> buildRigManifest(existingRig)
            else -> "No custom rig yet — infer hierarchical parts from stroke geometry."
        }

        val regenContext = if (previousPlan != null) {
            """
            REGENERATION CONTEXT:
            - Previous instruction: "${previousPlan.originalInstruction}"
            - Previous plan: ${previousPlan.motionPlanSummary}
            - Existing parts: ${previousPlan.detectedParts.joinToString { "${it.name}(parent=${it.parentName ?: "root"})" }}
            Apply the user's new instruction as a refinement while keeping compatible constraints.
            """.trimIndent()
        } else ""

        val keyframeCountHint = if (effectiveSettings.loop) "4 to 5" else "3 to 5"
        val frameCountInstruction = if (settings.autoFrameCount && extractRequestedFrameCount(instruction) == null) {
            "AUTO (choose ideal frames automatically for every beat in the story; set requestedFrameCount=0)"
        } else {
            "$effectiveFrameCount (explicit target)"
        }
        val promptText = """
            User animation instruction: "$instruction"
            $regenContext
            Settings:
            - Output frame count: $frameCountInstruction
            - Project FPS: ${scene.fps}
            - Motion style: ${effectiveSettings.motionStyle}
            - Direction: ${effectiveSettings.direction}
            - Loop cycle: ${effectiveSettings.loop}
            - Mode: ${effectiveSettings.animationMode}
            - PRO CHOREOGRAPHY MODE: $useProChoreography
            - Preserve original drawing strictly: ${effectiveSettings.preserveStyle && !useProChoreography}
            
            Existing Character Rig:
            $rigContext
            
            Stroke manifest (use ONLY these exact IDs; empty in PRO CHOREOGRAPHY MODE):
            $manifest
            
            Output actionType, storyBeats (if 2+ sequential moves/story), stageTheme, impactPalette, includeImpactFlash, requestedFrameCount, addOpponent, opponentStyle, opponentHitTimeT, opponentKnockback, fxEvents,
            and ${if (useProChoreography) "empty detectedParts/keyframes" else "detectedParts (with parentName) and $keyframeCountHint compact keyframes spanning t=0.0 to t=1.0"}.
            Active layer index: $activeLayerIndex
        """.trimIndent()

        val promptContent = content {
            if (!useProChoreography && !blankCanvasMode) {
                image(frameBitmap)
            }
            text(promptText)
        }

        val rawJson = try {
            runWithFallback { model ->
                val buffer = StringBuilder()
                model.generateContentStream(promptContent).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) buffer.append(delta)
                }
                buffer.toString()
            }
        } catch (e: ResponseStoppedException) {
            Log.e(TAG, "AI response truncated / stopped", e)
            throw IllegalStateException("AI output was cut short. Try reducing frame count or simplifying your prompt.")
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI request timed out on both primary and fallback", e)
            throw IllegalStateException("AI took too long to respond. Please check your internet connection and retry.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = e.message.orEmpty()
            Log.e(TAG, "AI generation failed: $msg", e)
            val friendly = when {
                "403" in msg || "app check" in msg.lowercase() ->
                    "AI authentication failed (App Check / HTTP 403). Please rebuild and reopen the app from AI Studio."
                "400" in msg ->
                    "AI request rejected (HTTP 400). Try a shorter animation instruction."
                "429" in msg || "quota" in msg.lowercase() ->
                    "AI quota limit reached right now. Wait a few seconds and retry."
                else -> e.localizedMessage ?: "AI animation request failed."
            }
            throw IllegalStateException(friendly, e)
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("AI returned an empty response. Please try again.")
        }

        return parseAndBakePlan(
            rawJson = rawJson,
            sourceFrame = sourceFrame,
            existingRig = existingRig,
            instruction = instruction,
            settings = effectiveSettings,
            sceneFps = scene.fps,
            useProChoreography = useProChoreography,
            validStrokeIds = allVisibleStrokes.map { it.second.id }.toSet()
        )
    }

    private fun buildStrokeManifest(strokes: List<Pair<Int, VectorStroke>>): String {
        val arr = JSONArray()
        strokes.forEach { (layerIdx, s) ->
            val minX = s.points.minOf { it.x }
            val maxX = s.points.maxOf { it.x }
            val minY = s.points.minOf { it.y }
            val maxY = s.points.maxOf { it.y }
            arr.put(JSONObject().apply {
                put("id", s.id)
                put("layer", layerIdx)
                put("color", String.format("#%06X", (0xFFFFFF and s.colorArgb.toInt())))
                put("box", JSONArray(listOf(r3(minX), r3(minY), r3(maxX), r3(maxY))))
                put("pts", s.points.size)
            })
        }
        return arr.toString()
    }

    private fun buildRigManifest(rig: CharacterRig): String {
        val arr = JSONArray()
        rig.parts.forEach { p ->
            arr.put(JSONObject().apply {
                put("name", p.name)
                put("parent", p.parentPartId?.let { pid -> rig.findPart(pid)?.name } ?: "")
                put("strokeIds", JSONArray(p.strokeIds))
                put("pivot", JSONArray(listOf(r3(p.pivotX), r3(p.pivotY))))
            })
        }
        return "Character \"${rig.name}\": $arr"
    }

    private fun r3(v: Float): Double = (v * 1000f).toInt() / 1000.0

    private fun parseAndBakePlan(
        rawJson: String,
        sourceFrame: AnimationFrame,
        existingRig: CharacterRig?,
        instruction: String,
        settings: AiMotionSettings,
        sceneFps: Int,
        useProChoreography: Boolean,
        validStrokeIds: Set<String>
    ): AiAnimationPlan {
        val root = try {
            JSONObject(rawJson)
        } catch (e: Exception) {
            Log.e(TAG, "Malformed JSON from AI: ${rawJson.take(400)}", e)
            throw IllegalStateException("AI returned unreadable animation data. Please retry.")
        }

        val needsClarification = root.optBoolean("needsClarification", false)
        val clarificationQ = root.optString("clarificationQuestion", "")
        val interpretation = root.optString("interpretation", "Animated your scene.")
        val requestedFrames = root.optInt("requestedFrameCount", 0)
        val finalFrameCount = (extractRequestedFrameCount(instruction)
            ?: if (requestedFrames in 4..24) requestedFrames else settings.frameCount)
            .coerceIn(4, 24)
        val actionSummary = root.optString("actionSummary", "$finalFrameCount-frame AI motion")
        val motionPlanSummary = root.optString("motionPlanSummary", "Interpolated hierarchical keyframe motion.")
        val preservationNote = root.optString(
            "stylePreservationNote",
            if (useProChoreography) "Choreographed with isotropic 2-bone fighters, exact contact impact flash, sparks & stage lighting."
            else "Transformed clones of your exact original strokes with identity, colors, and proportions preserved."
        )

        // Parse opponent & FX directives from Gemini
        val lowPrompt = instruction.lowercase()
        val promptWantsOpponent = listOf("opponent", "enemy", "rival", "other guy", "punch", "kick", "uppercut", "spar", "fight")
            .any { it in lowPrompt }
        val promptWantsFx = listOf("effect", "fx", "burst", "shockwave", "explosion", "spark", "smoke", "dust", "lightning", "slash", "shake")
            .any { it in lowPrompt }

        val addOpponent = root.optBoolean("addOpponent", false) || (promptWantsOpponent && ("opponent" in lowPrompt || "enemy" in lowPrompt || "rival" in lowPrompt))
        val opponentStyleRaw = root.optString("opponentStyle", if (addOpponent) "STUNNED_KO" else "NONE")
        val opponentHitT = root.optDouble("opponentHitTimeT", 0.44).toFloat().coerceIn(0.15f, 0.85f)
        val opponentKnockback = root.optDouble("opponentKnockback", 0.78).toFloat().coerceIn(0.15f, 1f)

        val fxArr = root.optJSONArray("fxEvents") ?: JSONArray()
        val parsedFx = mutableListOf<StickmanArtEngine.AiFxTrigger>()
        for (fi in 0 until fxArr.length()) {
            val fObj = fxArr.optJSONObject(fi) ?: continue
            val type = fObj.optString("fxType", "").trim()
            if (type.isBlank()) continue
            val st = fObj.optDouble("startT", opponentHitT.toDouble()).toFloat().coerceIn(0f, 1f)
            val et = fObj.optDouble("endT", (st + 0.18f).toDouble()).toFloat().coerceIn(st, 1f)
            parsedFx += StickmanArtEngine.AiFxTrigger(
                type = type,
                startT = st,
                endT = et,
                x = fObj.optDouble("x", 0.62).toFloat().coerceIn(0.05f, 0.95f),
                y = fObj.optDouble("y", 0.43).toFloat().coerceIn(0.05f, 0.95f),
                scale = fObj.optDouble("scale", 1.0).toFloat().coerceIn(0.5f, 1.8f),
                intensity = fObj.optDouble("intensity", 0.85).toFloat().coerceIn(0.2f, 1f)
            )
        }
        // Guarantee vivid combat FX when user explicitly asked for effects or landed a hit
        if (parsedFx.isEmpty() && (promptWantsFx || addOpponent)) {
            parsedFx += StickmanArtEngine.AiFxTrigger("SPEED_LINES", (opponentHitT - 0.14f).coerceAtLeast(0f), opponentHitT, 0.5f, 0.5f, 1f, 0.75f)
            parsedFx += StickmanArtEngine.AiFxTrigger("IMPACT_BURST", (opponentHitT - 0.02f).coerceAtLeast(0f), (opponentHitT + 0.16f).coerceAtMost(1f), 0.62f, 0.43f, 1.15f, 0.95f)
            parsedFx += StickmanArtEngine.AiFxTrigger("SHOCKWAVE", opponentHitT, (opponentHitT + 0.22f).coerceAtMost(1f), 0.62f, 0.43f, 1.1f, 0.88f)
            parsedFx += StickmanArtEngine.AiFxTrigger("DUST_PUFF", opponentHitT, (opponentHitT + 0.28f).coerceAtMost(1f), 0.42f, 0.80f, 1f, 0.8f)
            parsedFx += StickmanArtEngine.AiFxTrigger("SCREEN_SHAKE", opponentHitT, (opponentHitT + 0.14f).coerceAtMost(1f), 0.5f, 0.5f, 1f, 0.82f)
        }

        val opponentSpec = StickmanArtEngine.AiOpponentSpec(
            enabled = addOpponent,
            hitTimeT = opponentHitT,
            knockback = opponentKnockback,
            style = if (opponentStyleRaw == "NONE") "STUNNED_KO" else opponentStyleRaw
        )

        val partsArr = root.optJSONArray("detectedParts") ?: JSONArray()
        val detectedParts = mutableListOf<DetectedRigPart>()
        for (i in 0 until partsArr.length()) {
            val obj = partsArr.optJSONObject(i) ?: continue
            val name = obj.optString("name", "part_$i").trim().ifBlank { "part_$i" }
            val parentName = obj.optString("parentName", "").trim().takeIf { it.isNotBlank() && !it.equals(name, true) }
            val px = obj.optDouble("pivotX", 0.5).toFloat().coerceIn(0f, 1f)
            val py = obj.optDouble("pivotY", 0.5).toFloat().coerceIn(0f, 1f)
            val idsArr = obj.optJSONArray("strokeIds") ?: JSONArray()
            val ids = (0 until idsArr.length())
                .map { idsArr.optString(it) }
                .filter { it in validStrokeIds }
            if (ids.isNotEmpty()) {
                detectedParts.add(DetectedRigPart(name, parentName, ids, px, py))
            }
        }

        if (needsClarification && !useProChoreography) {
            return AiAnimationPlan(
                needsClarification = true,
                clarificationQuestion = clarificationQ.ifBlank { "Could you clarify the exact action, direction, or speed?" },
                interpretation = interpretation,
                actionSummary = actionSummary,
                motionPlanSummary = motionPlanSummary,
                detectedParts = detectedParts,
                keyframes = emptyList(),
                generatedRig = existingRig,
                generatedFrames = emptyList(),
                validation = AnimationValidator.validate(sourceFrame, listOf(sourceFrame), existingRig),
                stylePreservationNote = preservationNote,
                originalInstruction = instruction
            )
        }

        // Pro 2-bone choreography mode: Gemini directs single move or full multi-beat story!
        if (useProChoreography) {
            val aiAction = root.optString("actionType", "").trim().uppercase()
            val resolvedAction = resolveProAction(instruction, aiAction)

            val aiStage = root.optString("stageTheme", "").trim().uppercase()
            val resolvedStage = resolveStageTheme(instruction, aiStage, resolvedAction)

            val aiPalette = root.optString("impactPalette", "").trim().uppercase()
            val resolvedPalette = resolveImpactPalette(instruction, aiPalette, resolvedAction)

            val resolvedOpponentStyle = resolveOpponentStyle(instruction, opponentStyleRaw)

            val styleFpsOffset = when (settings.motionStyle.lowercase()) {
                "snappy", "dynamic" -> 2
                "subtle" -> -2
                else -> 0
            }
            val effectiveFps = (sceneFps + styleFpsOffset).coerceIn(8, 22)
            val includeFlash = if (hasWord(lowPrompt, "no flash", "without flash")) {
                false
            } else {
                root.optBoolean("includeImpactFlash", true)
            }
            val explicitPromptFrames = extractRequestedFrameCount(instruction)

            // Parse ordered story beats from prompt first (deterministic guarantee), then Gemini fallback
            val promptBeats = extractOrderedStoryBeats(instruction)
            val aiBeatsArr = root.optJSONArray("storyBeats") ?: JSONArray()
            val aiBeats = mutableListOf<StoryBeatSpec>()
            for (bi in 0 until aiBeatsArr.length()) {
                val bObj = aiBeatsArr.optJSONObject(bi) ?: continue
                val bType = StoryBeatType.fromName(bObj.optString("beatType", "")) ?: continue
                val bPal = bObj.optString("palette", "").takeIf { it.isNotBlank() }?.let {
                    StickmanArtEngine.ImpactPalette.fromName(it)
                }
                aiBeats += StoryBeatSpec(type = bType, palette = bPal)
            }
            val resolvedBeats = when {
                promptBeats.size >= 2 -> promptBeats
                aiBeats.size >= 2 -> aiBeats
                else -> emptyList()
            }

            if (resolvedBeats.isNotEmpty()) {
                val baseBeats = if (explicitPromptFrames != null) {
                    val targetTotal = explicitPromptFrames.coerceIn(4, StorySequenceEngine.MAX_STORY_FRAMES)
                    val autoTotal = resolvedBeats.sumOf { it.type.defaultFrames }.coerceAtLeast(1)
                    resolvedBeats.map { beat ->
                        val scaled = (beat.type.defaultFrames.toFloat() * targetTotal / autoTotal).toInt().coerceIn(5, 24)
                        beat.copy(frameCount = scaled)
                    }
                } else {
                    resolvedBeats
                }
                val expandedBeats = StorySequenceEngine.expandTwoFighterStoryBeats(baseBeats)
                val allocatedCounts = StorySequenceEngine.allocateFrameCounts(expandedBeats)
                val beatSummaryList = expandedBeats.zip(allocatedCounts).map { (beat, count) ->
                    "${beat.type.label} (${count}f)"
                }
                val storyStage = if (aiStage.isNotBlank() || hasWord(lowPrompt, "rooftop", "city", "dojo", "sunset", "white", "clean", "light", "minimal", "studio")) {
                    resolvedStage
                } else {
                    StickmanArtEngine.StageTheme.NEON_ARENA
                }
                val storyFps = 12
                val rawStoryScene = StorySequenceEngine.buildStoryScene(
                    beats = baseBeats,
                    fps = storyFps,
                    stageTheme = storyStage,
                    defaultPalette = resolvedPalette,
                    includeImpactFlash = includeFlash,
                    appearance = settings.stickmanAppearance,
                    expandStories = true
                )
                val finalFrames = if (shouldMirrorLeft(instruction, settings.direction)) {
                    mirrorFramesHorizontally(rawStoryScene.frames)
                } else {
                    rawStoryScene.frames
                }
                val validation = AnimationValidator.validate(finalFrames.first(), finalFrames, null)
                val sec = String.format("%.1f", finalFrames.size / storyFps.toFloat())
                return AiAnimationPlan(
                    needsClarification = false,
                    clarificationQuestion = "",
                    interpretation = interpretation,
                    actionSummary = "${finalFrames.size}-frame 2-Fighter Story (${sec}s @ ${storyFps}fps)",
                    motionPlanSummary = beatSummaryList.joinToString(" → "),
                    detectedParts = emptyList(),
                    keyframes = emptyList(),
                    generatedRig = existingRig,
                    generatedFrames = finalFrames,
                    validation = validation,
                    stylePreservationNote = "Full two-fighter duel with active counterplay, seamless transitions, customized stickmen & extended finale.",
                    originalInstruction = instruction,
                    generatedEffects = rawStoryScene.effects,
                    hasOpponent = finalFrames.any { f -> f.layers.any { it.name.equals("Opponent", true) } },
                    fxCount = rawStoryScene.effects.size + expandedBeats.count { it.type.hasImpactFlash },
                    suggestedBackgroundColorArgb = rawStoryScene.backgroundColorArgb,
                    suggestedFps = storyFps,
                    usedProFighterEngine = true,
                    storyBeatsSummary = beatSummaryList,
                    isStorySequence = true
                )
            }

            // Single-move choreography (auto-pick ideal length when Auto Frames is enabled and prompt didn't specify a count)
            val singleFrameCount = if (settings.autoFrameCount && explicitPromptFrames == null) {
                (StoryBeatType.fromName(resolvedAction)?.defaultFrames ?: 12).coerceIn(8, 16)
            } else {
                finalFrameCount
            }
            val rawProScene = StickmanArtEngine.buildDirectedCombatScene(
                actionType = resolvedAction,
                frameCount = singleFrameCount,
                fps = effectiveFps,
                stageTheme = resolvedStage,
                palette = resolvedPalette,
                opponentStyle = resolvedOpponentStyle,
                hitTimeT = opponentHitT,
                knockback = opponentKnockback,
                includeImpactFlash = includeFlash,
                extraFxTriggers = parsedFx,
                appearance = settings.stickmanAppearance
            )
            val finalFrames = if (shouldMirrorLeft(instruction, settings.direction)) {
                mirrorFramesHorizontally(rawProScene.frames)
            } else {
                rawProScene.frames
            }
            val validation = AnimationValidator.validate(finalFrames.first(), finalFrames, null)
            val singleSummary = if (settings.autoFrameCount && explicitPromptFrames == null) {
                "$singleFrameCount-frame AI ${resolvedAction.lowercase().replace('_', ' ')}"
            } else {
                actionSummary.ifBlank { "$singleFrameCount-frame AI ${resolvedAction.lowercase().replace('_', ' ')}" }
            }
            return AiAnimationPlan(
                needsClarification = false,
                clarificationQuestion = "",
                interpretation = interpretation,
                actionSummary = singleSummary,
                motionPlanSummary = motionPlanSummary,
                detectedParts = emptyList(),
                keyframes = emptyList(),
                generatedRig = existingRig,
                generatedFrames = finalFrames,
                validation = validation,
                stylePreservationNote = preservationNote,
                originalInstruction = instruction,
                generatedEffects = rawProScene.effects,
                hasOpponent = addOpponent || finalFrames.first().layers.any { it.name.equals("Opponent", true) },
                fxCount = parsedFx.size + rawProScene.effects.size,
                suggestedBackgroundColorArgb = rawProScene.backgroundColorArgb,
                suggestedFps = effectiveFps,
                usedProFighterEngine = true
            )
        }

        // Convert detected parts into a real hierarchical CharacterRig
        val rigId = existingRig?.id ?: "rig_${UUID.randomUUID().toString().take(8)}"
        val nameToId = detectedParts.associate { it.name.lowercase() to "part_${UUID.randomUUID().toString().take(8)}" }
        val rigParts = detectedParts.mapIndexed { idx, dp ->
            val pid = nameToId[dp.name.lowercase()] ?: "part_$idx"
            val parentId = dp.parentName?.lowercase()?.let { nameToId[it] }?.takeIf { it != pid }
            CharacterPart(
                id = pid,
                characterId = rigId,
                name = dp.name,
                parentPartId = parentId,
                strokeIds = dp.strokeIds,
                pivotX = dp.pivotX,
                pivotY = dp.pivotY,
                attachX = dp.pivotX,
                attachY = dp.pivotY,
                zOrder = idx
            )
        }
        val activeRig = if (rigParts.isNotEmpty()) {
            CharacterRig(
                id = rigId,
                name = existingRig?.name ?: "AI Rigged Character",
                rootPartId = rigParts.firstOrNull { it.parentPartId == null }?.id ?: rigParts.first().id,
                parts = rigParts,
                poses = existingRig?.poses.orEmpty()
            )
        } else existingRig ?: CharacterRig(id = rigId, name = "Character")

        // Parse compact keyframe poses
        val kfArr = root.optJSONArray("keyframes") ?: JSONArray()
        val keyframes = mutableListOf<MotionKeyframeSpec>()
        for (ki in 0 until kfArr.length()) {
            val kObj = kfArr.optJSONObject(ki) ?: continue
            val t = kObj.optDouble("t", if (kfArr.length() <= 1) 0.0 else ki.toDouble() / (kfArr.length() - 1))
                .toFloat().coerceIn(0f, 1f)
            val easingName = kObj.optString("easing", "SMOOTH_STEP")
            val easing = EasingType.entries.firstOrNull { it.name.equals(easingName, true) } ?: EasingType.SMOOTH_STEP
            val txArr = kObj.optJSONArray("transforms") ?: JSONArray()
            val txMap = mutableMapOf<String, PartPoseTransform>()
            for (ti in 0 until txArr.length()) {
                val tObj = txArr.optJSONObject(ti) ?: continue
                val pName = tObj.optString("partName", "").trim()
                if (pName.isNotBlank()) {
                    txMap[pName] = PartPoseTransform(
                        dx = tObj.optDouble("dx", 0.0).toFloat().coerceIn(-0.5f, 0.5f),
                        dy = tObj.optDouble("dy", 0.0).toFloat().coerceIn(-0.5f, 0.5f),
                        rotationDeg = tObj.optDouble("rotationDeg", 0.0).toFloat().coerceIn(-180f, 180f),
                        scaleX = tObj.optDouble("scaleX", 1.0).toFloat().coerceIn(0.55f, 1.6f),
                        scaleY = tObj.optDouble("scaleY", 1.0).toFloat().coerceIn(0.55f, 1.6f),
                        bendX = tObj.optDouble("bendX", 0.0).toFloat().coerceIn(-0.15f, 0.15f)
                    )
                }
            }
            keyframes.add(MotionKeyframeSpec(t = t, easing = easing, partTransforms = txMap))
        }

        if (keyframes.isEmpty()) {
            throw IllegalStateException("AI could not build valid keyframes for this prompt. Describe the movement more clearly.")
        }

        // Bake smoothly via our deterministic hierarchical AnimationEngine
        val bakedFrames = AnimationEngine.bakeMotionKeyframes(
            sourceFrame = sourceFrame,
            rig = activeRig,
            keyframeSpecs = keyframes,
            frameCount = finalFrameCount
        )

        val validation = AnimationValidator.validate(sourceFrame, bakedFrames, activeRig)
        if (!validation.isValid) {
            throw IllegalStateException(validation.errors.firstOrNull() ?: "Generated animation failed quality validation.")
        }

        // Attach AI-directed Opponent & VFX layers + screen effects on top of the preserved user strokes
        val (enhancedFrames, generatedEffects) = if (opponentSpec.enabled || parsedFx.isNotEmpty()) {
            StickmanArtEngine.attachOpponentAndFx(bakedFrames, opponentSpec, parsedFx)
        } else {
            bakedFrames to emptyList()
        }

        return AiAnimationPlan(
            needsClarification = false,
            clarificationQuestion = "",
            interpretation = interpretation,
            actionSummary = actionSummary,
            motionPlanSummary = motionPlanSummary,
            detectedParts = detectedParts,
            keyframes = keyframes,
            generatedRig = activeRig,
            generatedFrames = enhancedFrames,
            validation = validation,
            stylePreservationNote = preservationNote,
            originalInstruction = instruction,
            generatedEffects = generatedEffects,
            hasOpponent = opponentSpec.enabled,
            fxCount = parsedFx.size
        )
    }
}
