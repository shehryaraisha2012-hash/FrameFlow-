package com.example.engine

import com.example.data.AnimationFrame
import com.example.data.AnimationLayer
import com.example.data.AnimationScene
import com.example.data.AppliedEffect
import com.example.data.DrawTool
import com.example.data.EasingType
import com.example.data.EffectType
import com.example.data.StrokePoint
import com.example.data.VectorStroke
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * High-contrast, isotropic 2-bone articulated stick-fighter & anime VFX choreography engine.
 *
 * Key guarantees:
 * - Exact isotropic aspect correction (`dx / aspect`) so heads, gloves, starbursts, and
 *   limb lengths remain 100% rigid and circular at every angle on any aspect ratio.
 * - Athletic tapered silhouettes (wider shoulders, tapered waist, thicker upper limbs,
 *   slimmer forearms/shins, dark-dimmed back limbs for instant 3D depth reading).
 * - Exact fist-to-jaw / foot-to-head contact alignment + anime sakuga impact flash frames,
 *   hit-stop holds (`durationMultiplier = 2`), curved smear arcs, sparks, and floor skids.
 */
object StickmanArtEngine {

    const val DEFAULT_ASPECT = 16f / 9f

    enum class ImpactPalette(
        val primary: Long,
        val secondary: Long,
        val core: Long,
        val ring: Long
    ) {
        FIRE(primary = 0xFFEF4444, secondary = 0xFFF59E0B, core = 0xFFFFFFFF, ring = 0xFFFEF08A),
        CYAN(primary = 0xFF06B6D4, secondary = 0xFF38BDF8, core = 0xFFFFFFFF, ring = 0xFF22D3EE),
        VIOLET(primary = 0xFF7C3AED, secondary = 0xFFA855F7, core = 0xFFFFFFFF, ring = 0xFFE879F9),
        GOLD(primary = 0xFFD97706, secondary = 0xFFFACC15, core = 0xFFFFFFFF, ring = 0xFFFEF9C3);

        companion object {
            fun fromName(name: String?): ImpactPalette =
                entries.firstOrNull { it.name.equals(name?.trim(), ignoreCase = true) } ?: FIRE
        }
    }

    enum class StageTheme(val bgColorArgb: Long, val isDark: Boolean) {
        DOJO(0xFF141328, true),
        ROOFTOP(0xFF0B1120, true),
        NEON_ARENA(0xFF070A12, true),
        LIGHT_STUDIO(0xFFF8FAFC, false);

        companion object {
            fun fromName(name: String?): StageTheme =
                entries.firstOrNull { it.name.equals(name?.trim(), ignoreCase = true) } ?: DOJO
        }
    }

    data class FighterPose(
        val hipX: Float = 0.5f,
        val hipY: Float = 0.59f,
        val torsoDeg: Float = 0f,        // 0 = upright, + = lean toward facing direction
        val headTiltDeg: Float = 0f,
        val fShoulderDeg: Float = 55f,   // 0 = forward horizontal, +90 = down, -90 = up
        val fElbowDeg: Float = -90f,     // bend relative to upper arm
        val bShoulderDeg: Float = 32f,
        val bElbowDeg: Float = -100f,
        val fHipDeg: Float = 66f,
        val fKneeDeg: Float = 26f,
        val bHipDeg: Float = 118f,
        val bKneeDeg: Float = 12f,
        val scale: Float = 1f,
        val fistScale: Float = 1f,
        val backFistScale: Float = 1f,
        val scarfWave: Float = 0f
    )

    data class FighterStyle(
        val bodyColor: Long = 0xFF0F172A,
        val backLimbColor: Long = 0xFF334155,
        val rimColor: Long = 0xFF64748B,
        val accentColor: Long = 0xFFEF4444,
        val eyeColor: Long = 0xFFFFFFFF,
        val shadowColor: Long = 0x44000000,
        val hasScarf: Boolean = false,
        val hasBandana: Boolean = true,
        val hasBelt: Boolean = true,
        val hasGloves: Boolean = true,
        val hasCape: Boolean = false
    )

    enum class StickmanColorOption(
        val label: String,
        val bodyArgb: Long,
        val backLimbArgb: Long,
        val rimArgb: Long,
        val eyeArgb: Long
    ) {
        CLOUD_WHITE("White", 0xFFF8FAFC, 0xFFCBD5E1, 0xFF475569, 0xFF0F172A),
        INK_BLACK("Black", 0xFF0F172A, 0xFF334155, 0xFF94A3B8, 0xFFFFFFFF),
        CRIMSON("Red", 0xFFEF4444, 0xFFB91C1C, 0xFFFCA5A5, 0xFFFFFFFF),
        CYAN("Blue", 0xFF06B6D4, 0xFF0E7490, 0xFFA5F3FC, 0xFFFFFFFF),
        VIOLET("Purple", 0xFF7C3AED, 0xFF5B21B6, 0xFFDDD6FE, 0xFFFFFFFF),
        GOLD("Gold", 0xFFF59E0B, 0xFFB45309, 0xFFFEF08A, 0xFF0F172A),
        EMERALD("Green", 0xFF10B981, 0xFF047857, 0xFFA7F3D0, 0xFFFFFFFF)
    }

    data class StickmanAppearanceSpec(
        val withBands: Boolean = true,
        val heroColor: StickmanColorOption = StickmanColorOption.CLOUD_WHITE,
        val bandColorArgb: Long = 0xFFEF4444,
        val rivalColor: StickmanColorOption = StickmanColorOption.CYAN,
        val rivalBandColorArgb: Long = 0xFFF59E0B
    )

    fun buildFighterStyle(
        color: StickmanColorOption,
        bandColorArgb: Long,
        withBands: Boolean
    ): FighterStyle = FighterStyle(
        bodyColor = color.bodyArgb,
        backLimbColor = color.backLimbArgb,
        rimColor = color.rimArgb,
        accentColor = bandColorArgb,
        eyeColor = color.eyeArgb,
        hasScarf = false,
        hasBandana = withBands,
        hasBelt = withBands,
        hasGloves = withBands,
        hasCape = false
    )

    data class FighterJoints(
        val hip: Pair<Float, Float>,
        val shoulder: Pair<Float, Float>,
        val head: Pair<Float, Float>,
        val fElbow: Pair<Float, Float>,
        val fFist: Pair<Float, Float>,
        val bElbow: Pair<Float, Float>,
        val bFist: Pair<Float, Float>,
        val fKnee: Pair<Float, Float>,
        val fFoot: Pair<Float, Float>,
        val bKnee: Pair<Float, Float>,
        val bFoot: Pair<Float, Float>
    )

    // --- ISOTROPIC GEOMETRY HELPERS ---

    /** Converts a unit direction & length in normalized Y units to exact aspect-corrected (x, y). */
    private fun polar(
        originX: Float,
        originY: Float,
        lenY: Float,
        angleDeg: Float,
        facing: Float,
        aspect: Float = DEFAULT_ASPECT
    ): Pair<Float, Float> {
        val rad = Math.toRadians(angleDeg.toDouble())
        val dx = (cos(rad).toFloat() * lenY * facing) / aspect.coerceAtLeast(0.5f)
        val dy = sin(rad).toFloat() * lenY
        return (originX + dx) to (originY + dy)
    }

    /** Distance in isotropic visual units (Y=1, X=aspect). */
    fun visualDistance(a: Pair<Float, Float>, b: Pair<Float, Float>, aspect: Float = DEFAULT_ASPECT): Float {
        val dx = (b.first - a.first) * aspect
        val dy = b.second - a.second
        return sqrt(dx * dx + dy * dy)
    }

    fun filledOval(
        cx: Float,
        cy: Float,
        radiusY: Float,
        color: Long,
        alpha: Float = 1f,
        steps: Int = 20,
        aspect: Float = DEFAULT_ASPECT,
        stretchX: Float = 1f
    ): VectorStroke {
        val rx = (radiusY * stretchX) / aspect.coerceAtLeast(0.5f)
        return VectorStroke(
            points = (0..steps).map { i ->
                val a = (i.toFloat() / steps) * PI * 2.0
                StrokePoint(cx + cos(a).toFloat() * rx, cy + sin(a).toFloat() * radiusY)
            },
            colorArgb = color,
            opacity = alpha,
            widthNorm = 0.003f,
            filled = true
        )
    }

    fun filledEllipse(
        cx: Float,
        cy: Float,
        rx: Float,
        ry: Float,
        color: Long,
        alpha: Float = 1f,
        steps: Int = 22
    ): VectorStroke = VectorStroke(
        points = (0..steps).map { i ->
            val a = (i.toFloat() / steps) * PI * 2.0
            StrokePoint(cx + cos(a).toFloat() * rx, cy + sin(a).toFloat() * ry)
        },
        colorArgb = color,
        opacity = alpha,
        widthNorm = 0.003f,
        filled = true
    )

    fun filledRect(left: Float, top: Float, right: Float, bottom: Float, color: Long, alpha: Float = 1f): VectorStroke =
        VectorStroke(
            points = listOf(StrokePoint(left, top), StrokePoint(right, bottom)),
            colorArgb = color,
            opacity = alpha,
            widthNorm = 0.003f,
            tool = DrawTool.RECT,
            filled = true
        )

    fun filledPoly(pts: List<Pair<Float, Float>>, color: Long, alpha: Float = 1f): VectorStroke =
        VectorStroke(
            points = pts.map { StrokePoint(it.first, it.second) },
            colorArgb = color,
            opacity = alpha,
            widthNorm = 0.003f,
            filled = true
        )

    fun lineStroke(pts: List<Pair<Float, Float>>, color: Long, width: Float, alpha: Float = 1f): VectorStroke =
        VectorStroke(
            points = pts.map { StrokePoint(it.first, it.second) },
            colorArgb = color,
            widthNorm = width,
            opacity = alpha
        )

    fun ringStroke(
        cx: Float,
        cy: Float,
        rx: Float,
        ry: Float,
        color: Long,
        width: Float,
        alpha: Float = 1f,
        steps: Int = 26
    ): VectorStroke = VectorStroke(
        points = (0..steps).map { i ->
            val a = (i.toFloat() / steps) * PI * 2.0
            StrokePoint(cx + cos(a).toFloat() * rx, cy + sin(a).toFloat() * ry)
        },
        colorArgb = color,
        widthNorm = width,
        opacity = alpha
    )

    /** Builds a crisp tapered capsule polygon between two points (thick start, slimmer end). */
    private fun taperedSegment(
        a: Pair<Float, Float>,
        b: Pair<Float, Float>,
        startRadiusY: Float,
        endRadiusY: Float,
        color: Long,
        alpha: Float = 1f,
        aspect: Float = DEFAULT_ASPECT
    ): VectorStroke {
        val vx = (b.first - a.first) * aspect
        val vy = b.second - a.second
        val len = sqrt(vx * vx + vy * vy).coerceAtLeast(0.0001f)
        val nx = -vy / len
        val ny = vx / len
        val p1 = (a.first + (nx * startRadiusY) / aspect) to (a.second + ny * startRadiusY)
        val p2 = (b.first + (nx * endRadiusY) / aspect) to (b.second + ny * endRadiusY)
        val p3 = (b.first - (nx * endRadiusY) / aspect) to (b.second - ny * endRadiusY)
        val p4 = (a.first - (nx * startRadiusY) / aspect) to (a.second - ny * startRadiusY)
        return filledPoly(listOf(p1, p2, p3, p4), color, alpha)
    }

    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

    /** Interpolates angles along the shortest circular arc to prevent 300°+ backward limb flips. */
    fun lerpAngleDeg(a: Float, b: Float, t: Float): Float {
        val diff = ((b - a + 540f) % 360f) - 180f
        return a + diff * t
    }

    fun lerpPose(a: FighterPose, b: FighterPose, rawT: Float, easing: EasingType = EasingType.SMOOTH_STEP): FighterPose {
        val t = AnimationEngine.evaluateEasing(rawT, easing)
        return FighterPose(
            hipX = lerp(a.hipX, b.hipX, t),
            hipY = lerp(a.hipY, b.hipY, t),
            torsoDeg = lerpAngleDeg(a.torsoDeg, b.torsoDeg, t),
            headTiltDeg = lerpAngleDeg(a.headTiltDeg, b.headTiltDeg, t),
            fShoulderDeg = lerpAngleDeg(a.fShoulderDeg, b.fShoulderDeg, t),
            fElbowDeg = lerpAngleDeg(a.fElbowDeg, b.fElbowDeg, t),
            bShoulderDeg = lerpAngleDeg(a.bShoulderDeg, b.bShoulderDeg, t),
            bElbowDeg = lerpAngleDeg(a.bElbowDeg, b.bElbowDeg, t),
            fHipDeg = lerpAngleDeg(a.fHipDeg, b.fHipDeg, t),
            fKneeDeg = lerpAngleDeg(a.fKneeDeg, b.fKneeDeg, t),
            bHipDeg = lerpAngleDeg(a.bHipDeg, b.bHipDeg, t),
            bKneeDeg = lerpAngleDeg(a.bKneeDeg, b.bKneeDeg, t),
            scale = lerp(a.scale, b.scale, t),
            fistScale = lerp(a.fistScale, b.fistScale, t),
            backFistScale = lerp(a.backFistScale, b.backFistScale, t),
            scarfWave = lerp(a.scarfWave, b.scarfWave, t)
        )
    }

    fun samplePoses(keys: List<Triple<Float, EasingType, FighterPose>>, globalT: Float): FighterPose {
        if (keys.isEmpty()) return FighterPose()
        if (globalT <= keys.first().first) return keys.first().third
        if (globalT >= keys.last().first) return keys.last().third
        for (i in 0 until keys.lastIndex) {
            val k0 = keys[i]
            val k1 = keys[i + 1]
            if (globalT in k0.first..k1.first) {
                val span = (k1.first - k0.first).coerceAtLeast(0.0001f)
                return lerpPose(k0.third, k1.third, (globalT - k0.first) / span, k0.second)
            }
        }
        return keys.last().third
    }

    // --- 2-BONE ARTICULATED SOLVER ---

    fun solveJoints(pose: FighterPose, facing: Float = 1f, aspect: Float = DEFAULT_ASPECT): FighterJoints {
        val s = pose.scale
        val torsoLen = 0.20f * s
        val neckLen = 0.028f * s
        val headR = 0.056f * s
        val upperArm = 0.118f * s
        val foreArm = 0.116f * s
        val thigh = 0.132f * s
        val shin = 0.132f * s

        val hip = pose.hipX to pose.hipY
        val shoulder = polar(hip.first, hip.second, torsoLen, -90f + pose.torsoDeg, facing, aspect)
        val head = polar(shoulder.first, shoulder.second, neckLen + headR, -90f + pose.torsoDeg + pose.headTiltDeg, facing, aspect)

        val bElbow = polar(shoulder.first, shoulder.second, upperArm, pose.bShoulderDeg, facing, aspect)
        val bFist = polar(bElbow.first, bElbow.second, foreArm, pose.bShoulderDeg + pose.bElbowDeg, facing, aspect)
        val fElbow = polar(shoulder.first, shoulder.second, upperArm, pose.fShoulderDeg, facing, aspect)
        val fFist = polar(fElbow.first, fElbow.second, foreArm, pose.fShoulderDeg + pose.fElbowDeg, facing, aspect)

        val bKnee = polar(hip.first, hip.second, thigh, pose.bHipDeg, facing, aspect)
        val bFoot = polar(bKnee.first, bKnee.second, shin, pose.bHipDeg + pose.bKneeDeg, facing, aspect)
        val fKnee = polar(hip.first, hip.second, thigh, pose.fHipDeg, facing, aspect)
        val fFoot = polar(fKnee.first, fKnee.second, shin, pose.fHipDeg + pose.fKneeDeg, facing, aspect)

        return FighterJoints(hip, shoulder, head, fElbow, fFist, bElbow, bFist, fKnee, fFoot, bKnee, bFoot)
    }

    /** Computes ground contact shadow scale based on lowest foot height relative to groundY. */
    fun renderFighter(
        pose: FighterPose,
        style: FighterStyle,
        facing: Float = 1f,
        groundY: Float = 0.80f,
        aspect: Float = DEFAULT_ASPECT,
        includeShadow: Boolean = true,
        idPrefix: String = "f",
        silhouetteOverrideColor: Long? = null
    ): List<VectorStroke> {
        val j = solveJoints(pose, facing, aspect)
        val s = pose.scale
        val bodyCol = silhouetteOverrideColor ?: style.bodyColor
        val backCol = silhouetteOverrideColor ?: style.backLimbColor
        val accentCol = silhouetteOverrideColor ?: style.accentColor
        val eyeCol = if (silhouetteOverrideColor != null) 0xFF000000 else style.eyeColor
        val headR = 0.056f * s
        val out = mutableListOf<VectorStroke>()

        // Ground contact shadow aligned under fighter center of mass
        if (includeShadow && silhouetteOverrideColor == null) {
            val lowestFoot = maxOf(j.fFoot.second, j.bFoot.second)
            val lift = (groundY - lowestFoot).coerceIn(0f, 0.45f)
            val shScale = (1f - lift * 1.6f).coerceIn(0.28f, 1.08f)
            out += filledEllipse(
                cx = pose.hipX,
                cy = groundY + 0.008f,
                rx = (0.10f * s * shScale) / aspect * 1.55f,
                ry = 0.017f * s * shScale,
                color = style.shadowColor,
                alpha = (0.58f * shScale).coerceIn(0.14f, 0.58f)
            ).copy(id = "${idPrefix}_shadow")
        }

        // Flowing cape behind torso
        if (style.hasCape) {
            val wave = sin(pose.scarfWave.toDouble()).toFloat() * 0.036f
            out += filledPoly(
                listOf(
                    j.shoulder,
                    (j.shoulder.first - facing * 0.095f * s) to (j.shoulder.second + 0.075f * s + wave),
                    (j.hip.first - facing * 0.125f * s) to (j.hip.second + 0.155f * s - wave),
                    (j.hip.first - facing * 0.025f * s) to (j.hip.second + 0.045f * s)
                ),
                color = accentCol,
                alpha = 0.94f
            ).copy(id = "${idPrefix}_cape")
        }

        // Trailing headband/scarf tails
        if (style.hasScarf) {
            val w1 = sin(pose.scarfWave.toDouble()).toFloat() * 0.030f
            val w2 = cos(pose.scarfWave.toDouble() * 1.35).toFloat() * 0.025f
            out += lineStroke(
                listOf(
                    j.shoulder,
                    (j.shoulder.first - facing * 0.055f * s) to (j.shoulder.second - 0.014f * s + w1),
                    (j.shoulder.first - facing * 0.115f * s) to (j.shoulder.second + 0.022f * s + w2)
                ),
                accentCol,
                width = 0.018f * s
            ).copy(id = "${idPrefix}_scarf")
        }

        // Back leg (tapered thigh + shin + rounded knee + dark shoe)
        out += taperedSegment(j.hip, j.bKnee, 0.026f * s, 0.019f * s, backCol, aspect = aspect).copy(id = "${idPrefix}_bthigh")
        out += filledOval(j.bKnee.first, j.bKnee.second, 0.019f * s, backCol, aspect = aspect).copy(id = "${idPrefix}_bknee")
        out += taperedSegment(j.bKnee, j.bFoot, 0.019f * s, 0.013f * s, backCol, aspect = aspect).copy(id = "${idPrefix}_bshin")
        out += filledOval(
            j.bFoot.first + facing * 0.011f / aspect * s,
            j.bFoot.second,
            0.016f * s,
            backCol,
            aspect = aspect,
            stretchX = 1.65f
        ).copy(id = "${idPrefix}_bfoot")

        // Back arm (tapered upper + forearm + glove)
        out += taperedSegment(j.shoulder, j.bElbow, 0.021f * s, 0.015f * s, backCol, aspect = aspect).copy(id = "${idPrefix}_buarm")
        out += filledOval(j.bElbow.first, j.bElbow.second, 0.015f * s, backCol, aspect = aspect).copy(id = "${idPrefix}_belbow")
        out += taperedSegment(j.bElbow, j.bFist, 0.015f * s, 0.012f * s, backCol, aspect = aspect).copy(id = "${idPrefix}_bfarm")
        if (style.hasGloves) {
            val br = 0.026f * s * pose.backFistScale
            out += filledOval(j.bFist.first, j.bFist.second, br, accentCol, alpha = 0.88f, aspect = aspect, stretchX = 1.12f).copy(id = "${idPrefix}_bglove")
        }

        // Athletic tapered torso (broad chest, slim waist) + optional sash belt
        out += taperedSegment(j.hip, j.shoulder, 0.024f * s, 0.036f * s, bodyCol, aspect = aspect).copy(id = "${idPrefix}_torso")
        out += filledOval(j.hip.first, j.hip.second, 0.025f * s, bodyCol, aspect = aspect).copy(id = "${idPrefix}_pelvis")
        out += filledOval(j.shoulder.first, j.shoulder.second, 0.034f * s, bodyCol, aspect = aspect).copy(id = "${idPrefix}_chest")
        if (style.hasBelt) {
            out += lineStroke(
                listOf(
                    (j.hip.first - 0.028f * s / aspect) to (j.hip.second - 0.016f * s),
                    (j.hip.first + 0.028f * s / aspect) to (j.hip.second - 0.016f * s)
                ),
                accentCol,
                width = 0.014f * s
            ).copy(id = "${idPrefix}_belt")
        }

        // Front leg + rounded knee + clean shoe/foot
        out += taperedSegment(j.hip, j.fKnee, 0.028f * s, 0.020f * s, bodyCol, aspect = aspect).copy(id = "${idPrefix}_fthigh")
        out += filledOval(j.fKnee.first, j.fKnee.second, 0.020f * s, bodyCol, aspect = aspect).copy(id = "${idPrefix}_fknee")
        out += taperedSegment(j.fKnee, j.fFoot, 0.020f * s, 0.014f * s, bodyCol, aspect = aspect).copy(id = "${idPrefix}_fshin")
        val footColor = if (style.hasGloves || style.hasBelt) accentCol else bodyCol
        out += filledOval(
            j.fFoot.first + facing * 0.013f / aspect * s,
            j.fFoot.second,
            0.017f * s,
            footColor,
            aspect = aspect,
            stretchX = 1.75f
        ).copy(id = "${idPrefix}_ffoot")

        // Head (true crisp circle!) + subtle rim + headband + angled fierce eye slit
        out += filledOval(j.head.first, j.head.second, headR, bodyCol, aspect = aspect).copy(id = "${idPrefix}_head")
        if (silhouetteOverrideColor == null && style.rimColor != bodyCol) {
            out += ringStroke(
                cx = j.head.first,
                cy = j.head.second,
                rx = headR / aspect,
                ry = headR,
                color = style.rimColor,
                width = 0.004f * s,
                alpha = 0.55f
            ).copy(id = "${idPrefix}_head_rim")
        }
        if (style.hasBandana) {
            val bandY = j.head.second - headR * 0.28f
            val hRx = headR / aspect
            out += lineStroke(
                listOf(
                    (j.head.first - hRx * 0.96f) to bandY,
                    (j.head.first + hRx * 0.96f) to bandY
                ),
                accentCol,
                width = 0.015f * s
            ).copy(id = "${idPrefix}_band")
            val wave1 = sin(pose.scarfWave.toDouble()).toFloat() * 0.024f
            val wave2 = cos(pose.scarfWave.toDouble() * 1.4).toFloat() * 0.018f
            out += lineStroke(
                listOf(
                    (j.head.first - facing * hRx * 0.88f) to bandY,
                    (j.head.first - facing * (hRx + 0.045f * s / aspect)) to (bandY + 0.012f * s + wave1),
                    (j.head.first - facing * (hRx + 0.088f * s / aspect)) to (bandY + 0.028f * s + wave2)
                ),
                accentCol,
                width = 0.011f * s
            ).copy(id = "${idPrefix}_band_tail")
        }
        // Sharp determined anime eye slit (slanted forward)
        if (silhouetteOverrideColor == null) {
            val hRx = headR / aspect
            val ex = j.head.first + facing * hRx * 0.42f
            val ey = j.head.second + headR * 0.06f
            out += lineStroke(
                listOf(
                    (ex - facing * hRx * 0.22f) to (ey - headR * 0.14f),
                    (ex + facing * hRx * 0.24f) to (ey + headR * 0.02f)
                ),
                eyeCol,
                width = 0.010f * s
            ).copy(id = "${idPrefix}_eye")
        }

        // Front arm + optional boxing glove or clean simple stickman fist
        out += taperedSegment(j.shoulder, j.fElbow, 0.022f * s, 0.016f * s, bodyCol, aspect = aspect).copy(id = "${idPrefix}_fuarm")
        out += filledOval(j.fElbow.first, j.fElbow.second, 0.016f * s, bodyCol, aspect = aspect).copy(id = "${idPrefix}_felbow")
        out += taperedSegment(j.fElbow, j.fFist, 0.016f * s, 0.013f * s, bodyCol, aspect = aspect).copy(id = "${idPrefix}_ffarm")
        if (style.hasGloves) {
            val fRad = 0.029f * s * pose.fistScale
            out += filledOval(j.fFist.first, j.fFist.second, fRad, accentCol, aspect = aspect, stretchX = 1.15f).copy(id = "${idPrefix}_fglove")
            if (silhouetteOverrideColor == null) {
                out += filledOval(
                    j.fFist.first + facing * (fRad * 0.25f / aspect),
                    j.fFist.second - fRad * 0.22f,
                    fRad * 0.30f,
                    0xFFFFFFFF,
                    alpha = 0.78f,
                    aspect = aspect
                ).copy(id = "${idPrefix}_fshine")
            }
        } else {
            out += filledOval(j.fFist.first, j.fFist.second, 0.016f * s * pose.fistScale, bodyCol, aspect = aspect).copy(id = "${idPrefix}_fhand")
        }
        return out
    }

    // --- SAKUGA ANIME VFX GENERATORS (ISOTROPIC!) ---

    fun impactStarburst(
        cx: Float,
        cy: Float,
        radiusY: Float,
        primaryColor: Long = 0xFFEF4444,
        secondaryColor: Long = 0xFFF59E0B,
        coreColor: Long = 0xFFFFFFFF,
        spikes: Int = 12,
        alpha: Float = 1f,
        aspect: Float = DEFAULT_ASPECT,
        phaseOffset: Double = 0.0
    ): List<VectorStroke> {
        val outerPts = (0 until spikes * 2).map { i ->
            val a = (i.toFloat() / (spikes * 2)) * PI * 2.0 + phaseOffset
            val r = if (i % 2 == 0) radiusY * (1f + if (i % 4 == 0) 0.22f else -0.08f) else radiusY * 0.30f
            (cx + cos(a).toFloat() * r / aspect) to (cy + sin(a).toFloat() * r)
        }
        val innerPts = (0 until spikes * 2).map { i ->
            val a = (i.toFloat() / (spikes * 2)) * PI * 2.0 + phaseOffset + 0.14
            val r = if (i % 2 == 0) radiusY * 0.68f else radiusY * 0.20f
            (cx + cos(a).toFloat() * r / aspect) to (cy + sin(a).toFloat() * r)
        }
        return listOf(
            filledPoly(outerPts, primaryColor, alpha * 0.94f),
            filledPoly(innerPts, secondaryColor, alpha),
            filledOval(cx, cy, radiusY * 0.26f, coreColor, alpha, aspect = aspect)
        )
    }

    /** Crisp radiating debris/spark streaks bursting outward from impact point. */
    fun hitSparks(
        cx: Float,
        cy: Float,
        progress: Float,
        color: Long = 0xFFFEF08A,
        alpha: Float = 1f,
        aspect: Float = DEFAULT_ASPECT,
        directionBias: Float = 1f
    ): List<VectorStroke> {
        val angles = listOf(-0.85, -0.45, -0.15, 0.18, 0.48, 0.82, 2.55, -2.65)
        return angles.mapIndexed { idx, ang ->
            val baseDist = 0.045f + progress * (0.14f + (idx % 3) * 0.045f)
            val tailDist = (baseDist - 0.055f * (1f - progress * 0.4f)).coerceAtLeast(0.015f)
            val dir = if (directionBias >= 0f) ang else (PI - ang)
            val x1 = cx + cos(dir).toFloat() * tailDist / aspect
            val y1 = cy + sin(dir).toFloat() * tailDist
            val x2 = cx + cos(dir).toFloat() * baseDist / aspect
            val y2 = cy + sin(dir).toFloat() * baseDist
            lineStroke(
                listOf(x1 to y1, x2 to y2),
                if (idx % 2 == 0) color else 0xFFFFFFFF,
                width = (0.010f - progress * 0.004f).coerceAtLeast(0.004f),
                alpha = alpha
            )
        }
    }

    /** High-impact anime radial speed lines focusing toward an impact center (cx, cy). */
    fun radialImpactLines(
        cx: Float,
        cy: Float,
        color: Long = 0xFFFFFFFF,
        alpha: Float = 0.9f,
        aspect: Float = DEFAULT_ASPECT,
        count: Int = 18
    ): List<VectorStroke> = (0 until count).map { i ->
        val a = (i.toFloat() / count) * PI * 2.0 + 0.07
        val rInner = if (i % 2 == 0) 0.17f else 0.24f
        val rOuter = 0.78f
        val x1 = cx + cos(a).toFloat() * rInner / aspect
        val y1 = cy + sin(a).toFloat() * rInner
        val x2 = cx + cos(a).toFloat() * rOuter / aspect
        val y2 = cy + sin(a).toFloat() * rOuter
        lineStroke(
            listOf(x1 to y1, x2 to y2),
            if (i % 3 == 0) 0xFF000000 else color,
            width = if (i % 3 == 0) 0.009f else 0.006f,
            alpha = alpha
        )
    }

    fun shockwaveRing(
        cx: Float,
        cy: Float,
        radiusY: Float,
        color: Long = 0xFF22D3EE,
        alpha: Float = 0.9f,
        aspect: Float = DEFAULT_ASPECT,
        flatY: Float = 1f
    ): List<VectorStroke> {
        val rx = radiusY / aspect
        val ry = radiusY * flatY
        return listOf(
            ringStroke(cx, cy, rx, ry, color, width = 0.020f, alpha = alpha),
            ringStroke(cx, cy, rx * 0.76f, ry * 0.76f, 0xFFFFFFFF, width = 0.009f, alpha = alpha * 0.88f)
        )
    }

    fun dustCloud(
        cx: Float,
        cy: Float,
        scale: Float = 1f,
        color: Long = 0xFFE2E8F0,
        alpha: Float = 0.85f,
        aspect: Float = DEFAULT_ASPECT
    ): List<VectorStroke> = listOf(
        filledOval(cx - 0.045f * scale / aspect, cy, 0.028f * scale, color, alpha * 0.82f, aspect = aspect, stretchX = 1.4f),
        filledOval(cx, cy - 0.018f * scale, 0.038f * scale, 0xFFFFFFFF, alpha, aspect = aspect, stretchX = 1.35f),
        filledOval(cx + 0.048f * scale / aspect, cy + 0.004f * scale, 0.026f * scale, color, alpha * 0.78f, aspect = aspect, stretchX = 1.3f)
    )

    fun speedLines(
        direction: Float = 1f,
        color: Long = 0xFF22D3EE,
        alpha: Float = 0.72f
    ): List<VectorStroke> = listOf(
        lineStroke(listOf(0.04f to 0.19f, 0.42f to 0.19f), color, 0.008f, alpha),
        lineStroke(listOf(0.12f to 0.31f, 0.68f to 0.31f), 0xFFFFFFFF, 0.007f, alpha * 0.82f),
        lineStroke(listOf(0.06f to 0.45f, 0.56f to 0.45f), 0xFFF59E0B, 0.010f, alpha * 0.92f),
        lineStroke(listOf(0.18f to 0.61f, 0.74f to 0.61f), color, 0.008f, alpha * 0.76f),
        lineStroke(listOf(0.08f to 0.74f, 0.50f to 0.74f), 0xFFFFFFFF, 0.006f, alpha * 0.62f)
    ).map { st ->
        if (direction < 0f) st.copy(points = st.points.map { StrokePoint(1f - it.x, it.y) }) else st
    }

    /** Bold crescent/cone smear arc tracing a punch or kick trajectory. */
    fun punchSmear(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        color: Long = 0xFFF59E0B,
        coreColor: Long = 0xFFFFFFFF,
        alpha: Float = 0.9f
    ): List<VectorStroke> {
        val midX = (startX + endX) * 0.5f
        val midY = (startY + endY) * 0.5f
        return listOf(
            filledPoly(
                listOf(
                    startX to (startY - 0.012f),
                    midX to (midY - 0.036f),
                    endX to (endY - 0.052f),
                    (endX + 0.022f) to endY,
                    endX to (endY + 0.052f),
                    midX to (midY + 0.032f),
                    startX to (startY + 0.012f)
                ),
                color = color,
                alpha = alpha * 0.64f
            ),
            lineStroke(listOf(startX to startY, midX to (midY - 0.008f), endX to endY), coreColor, 0.014f, alpha)
        )
    }

    fun chalkWaveSlash(
        cx: Float = 0.58f,
        cy: Float = 0.48f,
        scale: Float = 1f,
        alpha: Float = 0.95f,
        color: Long = 0xFF22D3EE
    ): List<VectorStroke> = listOf(
        filledPoly(
            listOf(
                (cx - 0.12f * scale) to (cy + 0.18f * scale),
                (cx - 0.03f * scale) to (cy - 0.16f * scale),
                (cx + 0.09f * scale) to (cy - 0.24f * scale),
                (cx + 0.16f * scale) to (cy - 0.04f * scale),
                (cx + 0.05f * scale) to (cy - 0.10f * scale),
                (cx - 0.02f * scale) to (cy + 0.12f * scale)
            ),
            color,
            alpha * 0.86f
        ),
        lineStroke(
            listOf(
                (cx - 0.10f * scale) to (cy + 0.16f * scale),
                (cx - 0.01f * scale) to (cy - 0.14f * scale),
                (cx + 0.13f * scale) to (cy - 0.06f * scale)
            ),
            0xFFFFFFFF,
            0.015f * scale,
            alpha
        )
    )

    fun lightningBolt(
        cx: Float,
        topY: Float,
        bottomY: Float,
        color: Long = 0xFF38BDF8,
        alpha: Float = 0.95f
    ): List<VectorStroke> {
        val h = bottomY - topY
        val pts = listOf(
            cx to topY,
            (cx - 0.038f) to (topY + h * 0.26f),
            (cx + 0.022f) to (topY + h * 0.34f),
            (cx - 0.032f) to (topY + h * 0.66f),
            (cx + 0.018f) to (topY + h * 0.72f),
            (cx - 0.012f) to bottomY
        )
        return listOf(
            lineStroke(pts, color, 0.018f, alpha),
            lineStroke(pts, 0xFFFFFFFF, 0.007f, alpha)
        )
    }

    // --- STAGE BACKGROUNDS ---

    fun dojoStageStrokes(aspect: Float = DEFAULT_ASPECT): List<VectorStroke> = listOf(
        filledRect(0f, 0f, 1f, 0.32f, 0xFF141328),
        filledRect(0f, 0.32f, 1f, 0.58f, 0xFF282252),
        filledRect(0f, 0.58f, 1f, 0.80f, 0xFF9A3412, alpha = 0.62f),
        filledOval(0.50f, 0.49f, 0.19f, 0xFFF59E0B, alpha = 0.78f, aspect = aspect),
        filledOval(0.50f, 0.49f, 0.13f, 0xFFFEF3C7, alpha = 0.88f, aspect = aspect),
        filledPoly(
            listOf(0f to 0.80f, 0.16f to 0.58f, 0.36f to 0.72f, 0.60f to 0.53f, 0.84f to 0.69f, 1f to 0.57f, 1f to 0.80f),
            0xFF181D2B,
            alpha = 0.9f
        ),
        filledRect(0f, 0.80f, 1f, 1f, 0xFF191E2A),
        lineStroke(listOf(0f to 0.80f, 1f to 0.80f), 0xFFF59E0B, 0.006f, alpha = 0.78f),
        filledRect(0.025f, 0.0f, 0.062f, 0.80f, 0xFF0B0E17),
        filledRect(0.938f, 0.0f, 0.975f, 0.80f, 0xFF0B0E17),
        filledRect(0f, 0.0f, 1f, 0.075f, 0xFF7F1D1D, alpha = 0.92f),
        filledOval(0.13f, 0.21f, 0.044f, 0xFFEF4444, alpha = 0.92f, aspect = aspect, stretchX = 0.72f),
        filledOval(0.87f, 0.21f, 0.044f, 0xFFEF4444, alpha = 0.92f, aspect = aspect, stretchX = 0.72f)
    )

    fun rooftopNightStrokes(aspect: Float = DEFAULT_ASPECT): List<VectorStroke> = listOf(
        filledRect(0f, 0f, 1f, 0.42f, 0xFF0B1120),
        filledRect(0f, 0.42f, 1f, 0.80f, 0xFF1E293B),
        filledOval(0.82f, 0.19f, 0.095f, 0xFFFEF9C3, alpha = 0.92f, aspect = aspect),
        filledRect(0.03f, 0.44f, 0.21f, 0.80f, 0xFF0F172A),
        filledRect(0.24f, 0.28f, 0.42f, 0.80f, 0xFF111827),
        filledRect(0.47f, 0.48f, 0.69f, 0.80f, 0xFF0F172A),
        filledRect(0.73f, 0.34f, 0.95f, 0.80f, 0xFF111827),
        filledRect(0.28f, 0.36f, 0.31f, 0.41f, 0xFFF59E0B, 0.85f),
        filledRect(0.35f, 0.36f, 0.38f, 0.41f, 0xFF22D3EE, 0.85f),
        filledRect(0.28f, 0.46f, 0.31f, 0.51f, 0xFF22D3EE, 0.75f),
        filledRect(0.78f, 0.42f, 0.81f, 0.47f, 0xFFF59E0B, 0.85f),
        filledRect(0.85f, 0.42f, 0.88f, 0.47f, 0xFF22D3EE, 0.85f),
        filledRect(0f, 0.80f, 1f, 1f, 0xFF1A2233),
        lineStroke(listOf(0f to 0.80f, 1f to 0.80f), 0xFF22D3EE, 0.006f, 0.85f)
    )

    fun neonArenaStrokes(aspect: Float = DEFAULT_ASPECT): List<VectorStroke> = listOf(
        filledRect(0f, 0f, 1f, 0.74f, 0xFF070A12),
        filledRect(0f, 0.74f, 1f, 1f, 0xFF0F172A),
        lineStroke(listOf(0f to 0.74f, 1f to 0.74f), 0xFF7C5CFC, 0.009f, 0.92f),
        lineStroke(listOf(0f to 0.86f, 1f to 0.86f), 0xFF22D3EE, 0.005f, 0.50f),
        lineStroke(listOf(0.5f to 0.74f, 0.12f to 1f), 0xFF7C5CFC, 0.005f, 0.4f),
        lineStroke(listOf(0.5f to 0.74f, 0.5f to 1f), 0xFF7C5CFC, 0.005f, 0.4f),
        lineStroke(listOf(0.5f to 0.74f, 0.88f to 1f), 0xFF7C5CFC, 0.005f, 0.4f),
        filledOval(0.5f, 0.36f, 0.25f, 0xFF7C5CFC, 0.16f, aspect = aspect)
    )

    fun cleanLightStageStrokes(): List<VectorStroke> = listOf(
        filledRect(0f, 0f, 1f, 0.80f, 0xFFF8FAFC),
        filledRect(0f, 0.80f, 1f, 1f, 0xFFE2E8F0),
        lineStroke(listOf(0.05f to 0.80f, 0.95f to 0.80f), 0xFF94A3B8, 0.006f, 0.75f)
    )

    private fun stageStrokes(theme: StageTheme): List<VectorStroke> = when (theme) {
        StageTheme.DOJO -> dojoStageStrokes()
        StageTheme.ROOFTOP -> rooftopNightStrokes()
        StageTheme.NEON_ARENA -> neonArenaStrokes()
        StageTheme.LIGHT_STUDIO -> cleanLightStageStrokes()
    }

    // --- FIGHTER STYLE PRESETS ---

    val STRIKER_STYLE = FighterStyle(bodyColor = 0xFF0F172A, backLimbColor = 0xFF334155, accentColor = 0xFFEF4444, hasBandana = true, hasGloves = true)
    val RIVAL_STYLE = FighterStyle(bodyColor = 0xFF1E293B, backLimbColor = 0xFF475569, accentColor = 0xFF22D3EE, hasBandana = true, hasGloves = true)
    val HERO_STYLE = FighterStyle(bodyColor = 0xFF0F172A, backLimbColor = 0xFF334155, accentColor = 0xFF7C5CFC, hasCape = true, hasBandana = false, hasGloves = true)
    val NINJA_STYLE = FighterStyle(bodyColor = 0xFF090D16, backLimbColor = 0xFF334155, accentColor = 0xFF22D3EE, hasScarf = true, hasBandana = true, hasGloves = false)
    val LIGHT_STRIKER_STYLE = FighterStyle(bodyColor = 0xFFF8FAFC, backLimbColor = 0xFF94A3B8, accentColor = 0xFFEF4444, eyeColor = 0xFF0F172A, hasBandana = true, hasGloves = true)
    val LIGHT_RIVAL_STYLE = FighterStyle(bodyColor = 0xFFCBD5E1, backLimbColor = 0xFF64748B, accentColor = 0xFF22D3EE, eyeColor = 0xFF0F172A, hasBandana = true, hasGloves = true)

    // --- GEMINI-DIRECTED MASTER COMBAT CHOREOGRAPHER ---

    fun buildDirectedCombatScene(
        actionType: String,
        frameCount: Int = 12,
        fps: Int = 14,
        stageTheme: StageTheme = StageTheme.DOJO,
        palette: ImpactPalette = ImpactPalette.FIRE,
        opponentStyle: String = "STUNNED_KO",
        hitTimeT: Float = 0.44f,
        knockback: Float = 0.85f,
        includeImpactFlash: Boolean = true,
        extraFxTriggers: List<AiFxTrigger> = emptyList(),
        appearance: StickmanAppearanceSpec? = null
    ): AnimationScene {
        val base = when (actionType.uppercase()) {
            "JAB_CROSS_COMBO", "COMBO" -> buildJabCrossComboScene(frameCount, fps, stageTheme, palette, appearance)
            "UPPERCUT" -> buildUppercutScene(frameCount, fps, stageTheme, palette, appearance)
            "DOWN_SLAM", "SLAM", "METEOR_SLAM" -> StorySequenceEngine.buildDownSlamScene(frameCount, fps, stageTheme, palette, appearance)
            "ENERGY_BEAM", "BEAM", "KAMEHAMEHA", "LASER" -> StorySequenceEngine.buildEnergyBeamScene(frameCount, fps, stageTheme, palette, appearance)
            "ROUNDHOUSE_KICK" -> buildRoundhouseKickScene(frameCount, fps, stageTheme, palette, appearance)
            "FLYING_KICK", "KICK" -> buildFlyingKickScene(frameCount, fps, stageTheme, palette, appearance)
            "ENERGY_SLASH", "SLASH" -> buildEnergySlashScene(frameCount, fps, stageTheme, palette, appearance)
            "HERO_LANDING", "LANDING" -> buildHeroLandingScene(frameCount, fps, stageTheme, palette, appearance)
            "POWER_CHARGE", "CHARGE" -> buildPowerChargeScene(frameCount, fps, stageTheme, palette, appearance)
            "BACKSTEP_DODGE", "DODGE" -> buildBackstepDodgeScene(frameCount, fps, appearance)
            "RUN_SPRINT", "SPRINT", "RUN" -> buildRunSprintScene(frameCount, fps, appearance)
            "WALK_CYCLE", "WALK" -> buildWalkCycleScene(frameCount, fps, appearance)
            "HIGH_JUMP", "JUMP" -> buildHighJumpScene(frameCount, fps, appearance)
            "FRIENDLY_WAVE", "WAVE" -> buildFriendlyWaveScene(frameCount, fps, appearance)
            else -> buildTwoFighterPunchScene(
                frameCount = frameCount,
                fps = fps,
                darkStage = stageTheme.isDark,
                stageTheme = stageTheme,
                palette = palette,
                opponentReaction = opponentStyle,
                hitTimeT = hitTimeT,
                knockback = knockback,
                includeImpactFlash = includeImpactFlash,
                appearance = appearance
            )
        }
        if (extraFxTriggers.isEmpty()) return base
        val extraOnly = extraFxTriggers.filter {
            it.type.uppercase() in setOf("LIGHTNING", "CHALK_WAVE", "SLASH", "SCREEN_SHAKE", "SHAKE", "MOTION_TRAIL", "SCALE_PULSE", "FADE_OUT")
        }
        if (extraOnly.isEmpty()) return base
        val (frames, extraFx) = attachOpponentAndFx(base.frames, AiOpponentSpec(enabled = false), extraOnly)
        return base.copy(
            frames = frames,
            effects = (base.effects + extraFx).distinctBy { "${it.type}_${it.startFrame}_${it.endFrame}" }
        )
    }

    private fun resolveStrikerAndRival(
        stageTheme: StageTheme,
        palette: ImpactPalette,
        appearance: StickmanAppearanceSpec?
    ): Pair<FighterStyle, FighterStyle> {
        if (appearance != null) {
            val s = buildFighterStyle(appearance.heroColor, appearance.bandColorArgb, appearance.withBands)
            val r = buildFighterStyle(appearance.rivalColor, appearance.rivalBandColorArgb, appearance.withBands)
            return s to r
        }
        val s = if (stageTheme.isDark) LIGHT_STRIKER_STYLE.copy(accentColor = palette.primary) else STRIKER_STYLE.copy(accentColor = palette.primary)
        val r = if (stageTheme.isDark) LIGHT_RIVAL_STYLE else RIVAL_STYLE
        return s to r
    }

    // --- FULL MULTI-FRAME COMBAT & ACTION SCENE BUILDERS ---

    /**
     * Signature 12-frame Sakuga Straight Cross Punch vs Opponent:
     * Exact fist-to-jaw alignment + deep coil anticipation + fiery smear + impact flash frame
     * + hit-stop hold (`durationMultiplier = 2`) + starburst + shockwave + sparks + knockback skid!
     */
    fun buildTwoFighterPunchScene(
        frameCount: Int = 12,
        fps: Int = 14,
        darkStage: Boolean = true,
        stageTheme: StageTheme = if (darkStage) StageTheme.DOJO else StageTheme.LIGHT_STUDIO,
        palette: ImpactPalette = ImpactPalette.FIRE,
        opponentReaction: String = "STUNNED_KO",
        hitTimeT: Float = 0.44f,
        knockback: Float = 0.85f,
        includeImpactFlash: Boolean = true,
        appearance: StickmanAppearanceSpec? = null
    ): AnimationScene {
        val n = frameCount.coerceIn(6, 24)
        val (striker, rival) = resolveStrikerAndRival(stageTheme, palette, appearance)
        val bg = stageStrokes(stageTheme)
        val hT = hitTimeT.coerceIn(0.32f, 0.58f)
        val kb = knockback.coerceIn(0.3f, 1.0f) * 0.22f
        val groundY = 0.80f

        // Compute exact striker hipX so full-extension punch lands squarely on opponent jaw at ~0.585
        val fighterKeys = listOf(
            Triple(0.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.30f, hipY = 0.56f, torsoDeg = 8f, fShoulderDeg = 28f, fElbowDeg = -102f, bShoulderDeg = 12f, bElbowDeg = -96f, fHipDeg = 60f, fKneeDeg = 32f, bHipDeg = 124f, bKneeDeg = 14f)),
            Triple((hT - 0.18f).coerceAtLeast(0.12f), EasingType.EASE_IN, FighterPose(hipX = 0.25f, hipY = 0.59f, torsoDeg = -18f, headTiltDeg = 6f, fShoulderDeg = 158f, fElbowDeg = -112f, bShoulderDeg = 10f, bElbowDeg = -84f, fHipDeg = 56f, fKneeDeg = 42f, bHipDeg = 132f, bKneeDeg = 18f)),
            Triple(hT, EasingType.EASE_OUT, FighterPose(hipX = 0.44f, hipY = 0.57f, torsoDeg = 26f, headTiltDeg = -10f, fShoulderDeg = -8f, fElbowDeg = 2f, bShoulderDeg = 145f, bElbowDeg = -64f, fHipDeg = 46f, fKneeDeg = 42f, bHipDeg = 142f, bKneeDeg = 4f, fistScale = 1.62f)),
            Triple((hT + 0.12f).coerceAtMost(0.75f), EasingType.SMOOTH_STEP, FighterPose(hipX = 0.445f, hipY = 0.57f, torsoDeg = 24f, headTiltDeg = -8f, fShoulderDeg = -6f, fElbowDeg = 4f, bShoulderDeg = 142f, bElbowDeg = -62f, fHipDeg = 48f, fKneeDeg = 38f, bHipDeg = 138f, bKneeDeg = 6f, fistScale = 1.38f)),
            Triple(1.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.32f, hipY = 0.56f, torsoDeg = 8f, fShoulderDeg = 28f, fElbowDeg = -102f, bShoulderDeg = 14f, bElbowDeg = -96f, fHipDeg = 60f, fKneeDeg = 32f, bHipDeg = 124f, bKneeDeg = 14f))
        )

        val rivalKeys = when (opponentReaction.uppercase()) {
            "DODGING" -> listOf(
                Triple(0.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.61f, hipY = 0.56f, torsoDeg = 8f, fShoulderDeg = 30f, fElbowDeg = -98f, bShoulderDeg = 18f, bElbowDeg = -95f, fHipDeg = 62f, fKneeDeg = 30f, bHipDeg = 122f, bKneeDeg = 14f)),
                Triple((hT - 0.06f).coerceAtLeast(0.15f), EasingType.EASE_OUT, FighterPose(hipX = 0.64f, hipY = 0.64f, torsoDeg = -28f, headTiltDeg = -16f, fShoulderDeg = 48f, fElbowDeg = -90f, bShoulderDeg = 32f, bElbowDeg = -90f, fHipDeg = 44f, fKneeDeg = 66f, bHipDeg = 136f, bKneeDeg = 36f)),
                Triple(1.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.68f, hipY = 0.56f, torsoDeg = 8f))
            )
            "BLOCKING" -> listOf(
                Triple(0.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.61f, hipY = 0.56f, torsoDeg = 8f, fShoulderDeg = 22f, fElbowDeg = -108f, bShoulderDeg = 16f, bElbowDeg = -112f, fHipDeg = 60f, fKneeDeg = 32f, bHipDeg = 122f, bKneeDeg = 14f)),
                Triple(hT, EasingType.EASE_OUT, FighterPose(hipX = 0.62f, hipY = 0.58f, torsoDeg = -12f, headTiltDeg = 6f, fShoulderDeg = -32f, fElbowDeg = -105f, bShoulderDeg = -26f, bElbowDeg = -112f, fHipDeg = 56f, fKneeDeg = 38f, bHipDeg = 132f, bKneeDeg = 14f)),
                Triple((hT + 0.25f).coerceAtMost(0.9f), EasingType.SMOOTH_STEP, FighterPose(hipX = 0.69f, hipY = 0.58f, torsoDeg = -8f, fShoulderDeg = -18f, fElbowDeg = -108f, bShoulderDeg = -10f, bElbowDeg = -105f, fHipDeg = 60f, fKneeDeg = 32f, bHipDeg = 126f, bKneeDeg = 12f)),
                Triple(1.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.67f, hipY = 0.56f, torsoDeg = 8f))
            )
            else -> listOf(
                Triple(0.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.61f, hipY = 0.56f, torsoDeg = 6f, fShoulderDeg = 28f, fElbowDeg = -96f, bShoulderDeg = 18f, bElbowDeg = -92f, fHipDeg = 62f, fKneeDeg = 28f, bHipDeg = 122f, bKneeDeg = 14f)),
                Triple((hT - 0.04f).coerceAtLeast(0.18f), EasingType.EASE_OUT, FighterPose(hipX = 0.60f, hipY = 0.56f, torsoDeg = 6f, fShoulderDeg = 28f, fElbowDeg = -96f, bShoulderDeg = 18f, bElbowDeg = -92f, fHipDeg = 62f, fKneeDeg = 28f, bHipDeg = 122f, bKneeDeg = 14f)),
                Triple((hT + 0.03f).coerceAtMost(0.85f), EasingType.EASE_OUT, FighterPose(hipX = 0.63f, hipY = 0.54f, torsoDeg = -34f, headTiltDeg = -36f, fShoulderDeg = -46f, fElbowDeg = -38f, bShoulderDeg = -22f, bElbowDeg = -26f, fHipDeg = 76f, fKneeDeg = 22f, bHipDeg = 112f, bKneeDeg = 30f)),
                Triple((hT + 0.28f).coerceAtMost(0.92f), EasingType.EASE_OUT, FighterPose(hipX = (0.63f + kb * 0.85f).coerceAtMost(0.88f), hipY = 0.58f, torsoDeg = -42f, headTiltDeg = -28f, fShoulderDeg = -18f, fElbowDeg = -24f, bShoulderDeg = 18f, bElbowDeg = -38f, fHipDeg = 62f, fKneeDeg = 46f, bHipDeg = 128f, bKneeDeg = 16f)),
                Triple(1.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = (0.63f + kb).coerceAtMost(0.90f), hipY = 0.59f, torsoDeg = -16f, headTiltDeg = -8f, fShoulderDeg = 32f, fElbowDeg = -82f, bShoulderDeg = 52f, bElbowDeg = -70f, fHipDeg = 58f, fKneeDeg = 36f, bHipDeg = 124f, bKneeDeg = 16f))
            )
        }

        val impactFrameIdx = (hT * (n - 1)).toInt().coerceIn(1, (n - 2).coerceAtLeast(1))
        val frames = List(n) { i ->
            val t = i.toFloat() / (n - 1).coerceAtLeast(1)
            val fPose = samplePoses(fighterKeys, t).copy(scarfWave = t * 14f)
            val rPose = samplePoses(rivalKeys, t).copy(scarfWave = t * 14f + 1.2f)
            val fj = solveJoints(fPose, facing = 1f)
            val rj = solveJoints(rPose, facing = -1f)
            val contactX = (fj.fFist.first + rj.head.first) * 0.5f
            val contactY = (fj.fFist.second + rj.head.second) * 0.5f
            val isImpactFlash = includeImpactFlash && i == impactFrameIdx && !opponentReaction.equals("DODGING", true)

            val fxStrokes = mutableListOf<VectorStroke>()
            if (t in (hT - 0.14f)..(hT + 0.02f)) {
                fxStrokes += speedLines(1f, palette.secondary, 0.75f)
                fxStrokes += punchSmear(fj.shoulder.first, fj.shoulder.second, fj.fFist.first, fj.fFist.second, palette.secondary, palette.core, 0.92f)
                fxStrokes += dustCloud(fPose.hipX - 0.06f, groundY - 0.01f, scale = 0.85f, alpha = 0.78f)
            }
            if (!opponentReaction.equals("DODGING", true) && t in (hT - 0.02f)..(hT + 0.24f)) {
                val p = ((t - hT) / 0.24f).coerceIn(0f, 1f)
                val alpha = (1f - p * 0.72f).coerceIn(0.22f, 1f)
                fxStrokes += impactStarburst(contactX, contactY, 0.115f + p * 0.085f, palette.primary, palette.secondary, palette.core, spikes = 12, alpha = alpha)
                fxStrokes += shockwaveRing(contactX, contactY, 0.065f + p * 0.19f, palette.ring, alpha * 0.92f)
                fxStrokes += hitSparks(contactX, contactY, p, palette.ring, alpha)
            }
            if (t in (hT + 0.12f)..0.95f && !opponentReaction.equals("DODGING", true)) {
                val dp = ((t - (hT + 0.12f)) / 0.36f).coerceIn(0f, 1f)
                fxStrokes += dustCloud(rPose.hipX + 0.04f, groundY - 0.01f, scale = 0.72f + dp * 0.65f, alpha = (1f - dp * 0.82f).coerceIn(0.15f, 0.85f))
            }

            AnimationFrame(
                durationMultiplier = 1,
                label = if (isImpactFlash) "Impact!" else "",
                layers = buildList {
                    add(AnimationLayer(name = "Background", strokes = bg))
                    if (isImpactFlash) {
                        add(
                            AnimationLayer(
                                name = "Impact Flash",
                                strokes = listOf(filledOval(contactX, contactY, 0.22f, palette.ring, alpha = 0.24f)) +
                                    radialImpactLines(contactX, contactY, palette.ring, 0.65f, count = 16)
                            )
                        )
                    }
                    add(AnimationLayer(name = "Opponent", strokes = renderFighter(rPose, rival, facing = -1f, groundY = groundY, idPrefix = "opp_$i")))
                    add(AnimationLayer(name = "Fighter", strokes = renderFighter(fPose, striker, facing = 1f, groundY = groundY, idPrefix = "hero_$i")))
                    add(AnimationLayer(name = "Visual FX", strokes = fxStrokes))
                }
            )
        }
        return AnimationScene(
            canvasWidth = 1280,
            canvasHeight = 720,
            fps = fps,
            backgroundColorArgb = stageTheme.bgColorArgb,
            frames = frames,
            effects = listOf(
                AppliedEffect(
                    type = EffectType.SHAKE,
                    startFrame = impactFrameIdx,
                    endFrame = (impactFrameIdx + 2).coerceAtMost(n - 1),
                    intensity = if (opponentReaction.equals("DODGING", true)) 0.25f else 0.88f,
                    enabled = !opponentReaction.equals("DODGING", true)
                )
            )
        )
    }

    /** Crisp 2-hit anime Jab → Heavy Cross Combo finishing with KO & knockback! */
    fun buildJabCrossComboScene(
        frameCount: Int = 14,
        fps: Int = 16,
        stageTheme: StageTheme = StageTheme.DOJO,
        palette: ImpactPalette = ImpactPalette.FIRE,
        appearance: StickmanAppearanceSpec? = null
    ): AnimationScene {
        val n = frameCount.coerceIn(10, 24)
        val (striker, rival) = resolveStrikerAndRival(stageTheme, palette, appearance)
        val bg = stageStrokes(stageTheme)
        val groundY = 0.80f

        val fKeys = listOf(
            Triple(0.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.28f, hipY = 0.56f, torsoDeg = 8f, fShoulderDeg = 28f, fElbowDeg = -102f, bShoulderDeg = 14f, bElbowDeg = -98f)),
            Triple(0.24f, EasingType.EASE_OUT, FighterPose(hipX = 0.39f, hipY = 0.56f, torsoDeg = 18f, fShoulderDeg = -4f, fElbowDeg = 2f, bShoulderDeg = 135f, bElbowDeg = -68f, fHipDeg = 52f, fKneeDeg = 34f, bHipDeg = 136f, bKneeDeg = 6f, fistScale = 1.38f)),
            Triple(0.42f, EasingType.EASE_IN, FighterPose(hipX = 0.34f, hipY = 0.59f, torsoDeg = -22f, fShoulderDeg = 162f, fElbowDeg = -114f, bShoulderDeg = 12f, bElbowDeg = -88f, fHipDeg = 54f, fKneeDeg = 42f, bHipDeg = 134f, bKneeDeg = 18f)),
            Triple(0.62f, EasingType.EASE_OUT, FighterPose(hipX = 0.45f, hipY = 0.57f, torsoDeg = 28f, fShoulderDeg = -10f, fElbowDeg = 2f, bShoulderDeg = 152f, bElbowDeg = -60f, fHipDeg = 44f, fKneeDeg = 42f, bHipDeg = 144f, bKneeDeg = 2f, fistScale = 1.72f)),
            Triple(0.76f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.45f, hipY = 0.57f, torsoDeg = 24f, fShoulderDeg = -6f, fElbowDeg = 6f, fistScale = 1.3f)),
            Triple(1.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.31f, hipY = 0.56f, torsoDeg = 8f, fShoulderDeg = 28f, fElbowDeg = -102f))
        )
        val rKeys = listOf(
            Triple(0.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.59f, hipY = 0.56f, torsoDeg = 8f)),
            Triple(0.27f, EasingType.EASE_OUT, FighterPose(hipX = 0.62f, hipY = 0.56f, torsoDeg = -20f, headTiltDeg = -20f, fShoulderDeg = -28f, bShoulderDeg = -18f)),
            Triple(0.56f, EasingType.EASE_OUT, FighterPose(hipX = 0.61f, hipY = 0.57f, torsoDeg = -10f, headTiltDeg = -10f)),
            Triple(0.66f, EasingType.EASE_OUT, FighterPose(hipX = 0.67f, hipY = 0.53f, torsoDeg = -40f, headTiltDeg = -38f, fShoulderDeg = -52f, bShoulderDeg = -28f)),
            Triple(0.88f, EasingType.EASE_OUT, FighterPose(hipX = 0.85f, hipY = 0.59f, torsoDeg = -46f, headTiltDeg = -30f, fShoulderDeg = -22f, bShoulderDeg = 22f)),
            Triple(1.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.87f, hipY = 0.60f, torsoDeg = -20f, headTiltDeg = -10f))
        )

        val koIdx = (0.62f * (n - 1)).toInt().coerceIn(1, n - 2)
        val frames = List(n) { i ->
            val t = i.toFloat() / (n - 1).coerceAtLeast(1)
            val fp = samplePoses(fKeys, t).copy(scarfWave = t * 18f)
            val rp = samplePoses(rKeys, t).copy(scarfWave = t * 18f + 1f)
            val fj = solveJoints(fp, 1f)
            val rj = solveJoints(rp, -1f)
            val cx = (fj.fFist.first + rj.head.first) * 0.5f
            val cy = (fj.fFist.second + rj.head.second) * 0.5f

            val fx = mutableListOf<VectorStroke>()
            if (t in 0.21f..0.33f) {
                val p = ((t - 0.21f) / 0.12f).coerceIn(0f, 1f)
                fx += impactStarburst(cx, cy, 0.075f + p * 0.04f, palette.secondary, palette.ring, 0xFFFFFFFF, spikes = 8, alpha = 1f - p * 0.6f)
                fx += hitSparks(cx, cy, p, 0xFFFFFFFF, 1f - p * 0.5f)
            }
            if (t in 0.50f..0.63f) {
                fx += speedLines(1f, palette.secondary, 0.78f)
                fx += punchSmear(fj.shoulder.first, fj.shoulder.second, fj.fFist.first, fj.fFist.second, palette.primary, palette.core, 0.94f)
            }
            if (t in 0.60f..0.82f) {
                val p = ((t - 0.60f) / 0.22f).coerceIn(0f, 1f)
                fx += impactStarburst(cx, cy, 0.13f + p * 0.09f, palette.primary, palette.secondary, palette.core, spikes = 14, alpha = 1f - p * 0.7f)
                fx += shockwaveRing(cx, cy, 0.08f + p * 0.22f, palette.ring, 1f - p * 0.75f)
                fx += hitSparks(cx, cy, p, palette.ring, 1f - p * 0.6f)
            }

            AnimationFrame(
                durationMultiplier = 1,
                label = if (i == koIdx) "KO!" else "",
                layers = buildList {
                    add(AnimationLayer(name = "Background", strokes = bg))
                    if (i == koIdx) {
                        add(AnimationLayer(name = "Impact Flash", strokes = listOf(filledOval(cx, cy, 0.24f, palette.ring, 0.25f)) + radialImpactLines(cx, cy, palette.ring, 0.70f, count = 16)))
                    }
                    add(AnimationLayer(name = "Opponent", strokes = renderFighter(rp, rival, -1f, groundY)))
                    add(AnimationLayer(name = "Fighter", strokes = renderFighter(fp, striker, 1f, groundY)))
                    add(AnimationLayer(name = "Visual FX", strokes = fx))
                }
            )
        }
        return AnimationScene(
            canvasWidth = 1280,
            canvasHeight = 720,
            fps = fps,
            backgroundColorArgb = stageTheme.bgColorArgb,
            frames = frames,
            effects = listOf(
                AppliedEffect(type = EffectType.SHAKE, startFrame = koIdx, endFrame = (koIdx + 3).coerceAtMost(n - 1), intensity = 0.95f)
            )
        )
    }

    fun buildUppercutScene(
        frameCount: Int = 12,
        fps: Int = 14,
        stageTheme: StageTheme = StageTheme.NEON_ARENA,
        palette: ImpactPalette = ImpactPalette.CYAN,
        appearance: StickmanAppearanceSpec? = null
    ): AnimationScene {
        val n = frameCount.coerceIn(8, 24)
        val bg = stageStrokes(stageTheme)
        val (striker, rival) = resolveStrikerAndRival(stageTheme, palette, appearance)
        val groundY = 0.80f
        val fKeys = listOf(
            Triple(0.00f, EasingType.EASE_IN, FighterPose(hipX = 0.30f, hipY = 0.56f, torsoDeg = 8f)),
            Triple(0.26f, EasingType.EASE_IN, FighterPose(hipX = 0.37f, hipY = 0.66f, torsoDeg = 24f, fShoulderDeg = 112f, fElbowDeg = -46f, fHipDeg = 42f, fKneeDeg = 72f, bHipDeg = 138f, bKneeDeg = 28f)),
            Triple(0.48f, EasingType.EASE_OUT, FighterPose(hipX = 0.46f, hipY = 0.40f, torsoDeg = -16f, headTiltDeg = -18f, fShoulderDeg = -90f, fElbowDeg = -20f, bShoulderDeg = 118f, bElbowDeg = -40f, fHipDeg = 72f, fKneeDeg = 44f, bHipDeg = 110f, bKneeDeg = 12f, fistScale = 1.62f)),
            Triple(0.62f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.46f, hipY = 0.45f, torsoDeg = -10f, fShoulderDeg = -84f, fElbowDeg = -28f, fistScale = 1.3f)),
            Triple(1.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.34f, hipY = 0.56f, torsoDeg = 6f))
        )
        val rKeys = listOf(
            Triple(0.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.58f, hipY = 0.56f)),
            Triple(0.44f, EasingType.EASE_OUT, FighterPose(hipX = 0.58f, hipY = 0.56f)),
            Triple(0.60f, EasingType.EASE_OUT, FighterPose(hipX = 0.68f, hipY = 0.28f, torsoDeg = -44f, headTiltDeg = -32f, fShoulderDeg = -52f, bShoulderDeg = -32f, fHipDeg = 92f, bHipDeg = 112f)),
            Triple(0.86f, EasingType.EASE_IN, FighterPose(hipX = 0.78f, hipY = 0.56f, torsoDeg = -22f)),
            Triple(1.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.78f, hipY = 0.58f, torsoDeg = -8f))
        )
        val hit = (n * 0.48f).toInt().coerceIn(1, n - 2)
        val frames = List(n) { i ->
            val t = i.toFloat() / (n - 1).coerceAtLeast(1)
            val fp = samplePoses(fKeys, t).copy(scarfWave = t * 12f)
            val rp = samplePoses(rKeys, t).copy(scarfWave = t * 12f)
            val fj = solveJoints(fp, 1f)
            val fx = mutableListOf<VectorStroke>()
            if (t in 0.40f..0.72f) {
                val p = ((t - 0.40f) / 0.32f).coerceIn(0f, 1f)
                fx += chalkWaveSlash(fj.fFist.first - 0.03f, fj.fFist.second + 0.08f, 0.95f, 1f - p * 0.6f, palette.ring)
                fx += impactStarburst(fj.fFist.first, fj.fFist.second, 0.11f + p * 0.07f, palette.primary, palette.secondary, palette.core, alpha = 1f - p * 0.65f)
                fx += shockwaveRing(0.46f, 0.78f, 0.16f + p * 0.22f, palette.ring, 1f - p * 0.72f, flatY = 0.25f)
                fx += hitSparks(fj.fFist.first, fj.fFist.second, p, palette.ring, 1f - p * 0.6f)
            }
            AnimationFrame(
                durationMultiplier = 1,
                label = if (i == hit) "KO!" else "",
                layers = buildList {
                    add(AnimationLayer(name = "Background", strokes = bg))
                    if (i == hit) {
                        add(AnimationLayer(name = "Impact Flash", strokes = listOf(filledOval(fj.fFist.first, fj.fFist.second, 0.22f, palette.ring, 0.24f)) + radialImpactLines(fj.fFist.first, fj.fFist.second, palette.ring, 0.65f)))
                    }
                    add(AnimationLayer(name = "Opponent", strokes = renderFighter(rp, rival, -1f, groundY)))
                    add(AnimationLayer(name = "Fighter", strokes = renderFighter(fp, striker, 1f, groundY)))
                    add(AnimationLayer(name = "Visual FX", strokes = fx))
                }
            )
        }
        return AnimationScene(1280, 720, fps, stageTheme.bgColorArgb, frames, effects = listOf(AppliedEffect(type = EffectType.SHAKE, startFrame = hit, endFrame = (hit + 2).coerceAtMost(n - 1), intensity = 0.9f)))
    }

    fun buildRoundhouseKickScene(
        frameCount: Int = 12,
        fps: Int = 14,
        stageTheme: StageTheme = StageTheme.DOJO,
        palette: ImpactPalette = ImpactPalette.GOLD,
        appearance: StickmanAppearanceSpec? = null
    ): AnimationScene {
        val n = frameCount.coerceIn(8, 24)
        val bg = stageStrokes(stageTheme)
        val (striker, rival) = resolveStrikerAndRival(stageTheme, palette, appearance)
        val groundY = 0.80f
        val fKeys = listOf(
            Triple(0.00f, EasingType.EASE_IN, FighterPose(hipX = 0.30f, hipY = 0.56f, torsoDeg = 8f)),
            Triple(0.24f, EasingType.EASE_IN, FighterPose(hipX = 0.34f, hipY = 0.55f, torsoDeg = -18f, fHipDeg = 22f, fKneeDeg = 92f, bHipDeg = 96f, bKneeDeg = 10f, fShoulderDeg = 140f, bShoulderDeg = -45f)),
            Triple(0.46f, EasingType.EASE_OUT, FighterPose(hipX = 0.42f, hipY = 0.53f, torsoDeg = -34f, headTiltDeg = 18f, fHipDeg = -14f, fKneeDeg = 4f, bHipDeg = 98f, bKneeDeg = 8f, fShoulderDeg = 152f, bShoulderDeg = -55f)),
            Triple(0.60f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.42f, hipY = 0.54f, torsoDeg = -28f, fHipDeg = -8f, fKneeDeg = 12f)),
            Triple(1.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.32f, hipY = 0.56f, torsoDeg = 8f))
        )
        val rKeys = listOf(
            Triple(0.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.62f, hipY = 0.56f)),
            Triple(0.42f, EasingType.EASE_OUT, FighterPose(hipX = 0.62f, hipY = 0.56f)),
            Triple(0.60f, EasingType.EASE_OUT, FighterPose(hipX = 0.72f, hipY = 0.52f, torsoDeg = -44f, headTiltDeg = -34f, fShoulderDeg = -48f, bShoulderDeg = -22f)),
            Triple(1.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.84f, hipY = 0.58f, torsoDeg = -18f))
        )
        val hit = (n * 0.46f).toInt().coerceIn(1, n - 2)
        val frames = List(n) { i ->
            val t = i.toFloat() / (n - 1).coerceAtLeast(1)
            val fp = samplePoses(fKeys, t).copy(scarfWave = t * 14f)
            val rp = samplePoses(rKeys, t).copy(scarfWave = t * 14f)
            val fj = solveJoints(fp, 1f)
            val rj = solveJoints(rp, -1f)
            val cx = (fj.fFoot.first + rj.head.first) * 0.5f
            val cy = (fj.fFoot.second + rj.head.second) * 0.5f
            val fx = mutableListOf<VectorStroke>()
            if (t in 0.34f..0.50f) {
                fx += chalkWaveSlash(fj.fFoot.first - 0.04f, fj.fFoot.second + 0.03f, 1.0f, 0.88f, palette.secondary)
            }
            if (t in 0.44f..0.68f) {
                val p = ((t - 0.44f) / 0.24f).coerceIn(0f, 1f)
                fx += impactStarburst(cx, cy, 0.12f + p * 0.08f, palette.primary, palette.secondary, palette.core, alpha = 1f - p * 0.65f)
                fx += shockwaveRing(cx, cy, 0.07f + p * 0.18f, palette.ring, 1f - p * 0.7f)
                fx += hitSparks(cx, cy, p, palette.ring, 1f - p * 0.5f)
            }
            AnimationFrame(
                durationMultiplier = 1,
                layers = buildList {
                    add(AnimationLayer(name = "Background", strokes = bg))
                    if (i == hit) {
                        add(AnimationLayer(name = "Impact Flash", strokes = listOf(filledOval(cx, cy, 0.22f, palette.ring, 0.24f)) + radialImpactLines(cx, cy, palette.ring, 0.65f)))
                    }
                    add(AnimationLayer(name = "Opponent", strokes = renderFighter(rp, rival, -1f, groundY)))
                    add(AnimationLayer(name = "Fighter", strokes = renderFighter(fp, striker, 1f, groundY)))
                    add(AnimationLayer(name = "Visual FX", strokes = fx))
                }
            )
        }
        return AnimationScene(1280, 720, fps, stageTheme.bgColorArgb, frames, effects = listOf(AppliedEffect(type = EffectType.SHAKE, startFrame = hit, endFrame = (hit + 2).coerceAtMost(n - 1), intensity = 0.88f)))
    }

    fun buildFlyingKickScene(
        frameCount: Int = 12,
        fps: Int = 14,
        stageTheme: StageTheme = StageTheme.ROOFTOP,
        palette: ImpactPalette = ImpactPalette.CYAN,
        appearance: StickmanAppearanceSpec? = null
    ): AnimationScene {
        val n = frameCount.coerceIn(8, 24)
        val bg = stageStrokes(stageTheme)
        val (striker, rival) = resolveStrikerAndRival(stageTheme, palette, appearance)
        val groundY = 0.80f
        val fKeys = listOf(
            Triple(0.00f, EasingType.EASE_IN, FighterPose(hipX = 0.22f, hipY = 0.60f, torsoDeg = 18f, fHipDeg = 52f, fKneeDeg = 55f, bHipDeg = 132f, bKneeDeg = 16f)),
            Triple(0.30f, EasingType.EASE_OUT, FighterPose(hipX = 0.36f, hipY = 0.41f, torsoDeg = -22f, fHipDeg = -8f, fKneeDeg = 4f, bHipDeg = 88f, bKneeDeg = 72f, fShoulderDeg = 145f, bShoulderDeg = -35f)),
            Triple(0.54f, EasingType.EASE_OUT, FighterPose(hipX = 0.48f, hipY = 0.43f, torsoDeg = -26f, fHipDeg = -6f, fKneeDeg = 2f, bHipDeg = 92f, bKneeDeg = 68f, fShoulderDeg = 152f, bShoulderDeg = -45f)),
            Triple(1.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.34f, hipY = 0.56f, torsoDeg = 8f))
        )
        val rKeys = listOf(
            Triple(0.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.66f, hipY = 0.56f)),
            Triple(0.42f, EasingType.EASE_OUT, FighterPose(hipX = 0.66f, hipY = 0.56f)),
            Triple(0.64f, EasingType.EASE_OUT, FighterPose(hipX = 0.84f, hipY = 0.54f, torsoDeg = -40f, headTiltDeg = -28f, fShoulderDeg = -30f, bShoulderDeg = 12f)),
            Triple(1.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.86f, hipY = 0.58f, torsoDeg = -18f))
        )
        val hit = (n * 0.46f).toInt().coerceIn(1, n - 2)
        val frames = List(n) { i ->
            val t = i.toFloat() / (n - 1).coerceAtLeast(1)
            val fp = samplePoses(fKeys, t).copy(scarfWave = t * 14f)
            val rp = samplePoses(rKeys, t).copy(scarfWave = t * 14f)
            val fj = solveJoints(fp, 1f)
            val rj = solveJoints(rp, -1f)
            val cx = (fj.fFoot.first + rj.shoulder.first) * 0.5f
            val cy = (fj.fFoot.second + rj.shoulder.second) * 0.5f
            val fx = mutableListOf<VectorStroke>()
            if (t in 0.22f..0.58f) fx += speedLines(1f, palette.ring, 0.72f)
            if (t in 0.42f..0.70f) {
                val p = ((t - 0.42f) / 0.28f).coerceIn(0f, 1f)
                fx += impactStarburst(cx, cy, 0.12f + p * 0.07f, palette.primary, palette.secondary, palette.core, alpha = 1f - p * 0.65f)
                fx += shockwaveRing(cx, cy, 0.07f + p * 0.19f, palette.ring, 1f - p * 0.75f)
                fx += hitSparks(cx, cy, p, palette.ring, 1f - p * 0.6f)
            }
            AnimationFrame(
                durationMultiplier = 1,
                layers = listOf(
                    AnimationLayer(name = "Background", strokes = bg),
                    AnimationLayer(name = "Opponent", strokes = renderFighter(rp, rival, -1f, groundY)),
                    AnimationLayer(name = "Fighter", strokes = renderFighter(fp, striker, 1f, groundY)),
                    AnimationLayer(name = "Visual FX", strokes = fx)
                )
            )
        }
        return AnimationScene(1280, 720, fps, stageTheme.bgColorArgb, frames, effects = listOf(AppliedEffect(type = EffectType.SHAKE, startFrame = hit, endFrame = (hit + 2).coerceAtMost(n - 1), intensity = 0.85f)))
    }

    fun buildHeroLandingScene(
        frameCount: Int = 12,
        fps: Int = 12,
        stageTheme: StageTheme = StageTheme.ROOFTOP,
        palette: ImpactPalette = ImpactPalette.VIOLET,
        appearance: StickmanAppearanceSpec? = null
    ): AnimationScene {
        val n = frameCount.coerceIn(8, 24)
        val bg = stageStrokes(stageTheme)
        val heroStyle = appearance?.let { buildFighterStyle(it.heroColor, it.bandColorArgb, it.withBands) }
            ?: HERO_STYLE.copy(bodyColor = 0xFFF8FAFC, backLimbColor = 0xFF94A3B8, accentColor = palette.primary, eyeColor = 0xFF0F172A)
        val groundY = 0.80f
        val keys = listOf(
            Triple(0.00f, EasingType.EASE_IN, FighterPose(hipX = 0.50f, hipY = 0.14f, torsoDeg = 12f, fShoulderDeg = -60f, bShoulderDeg = 135f, fHipDeg = 76f, fKneeDeg = 50f, bHipDeg = 104f, bKneeDeg = 18f)),
            Triple(0.32f, EasingType.EASE_OUT, FighterPose(hipX = 0.50f, hipY = 0.67f, torsoDeg = 34f, headTiltDeg = -18f, fShoulderDeg = 92f, fElbowDeg = -10f, bShoulderDeg = 148f, bElbowDeg = -32f, fHipDeg = 38f, fKneeDeg = 92f, bHipDeg = 135f, bKneeDeg = 36f)),
            Triple(0.65f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.50f, hipY = 0.65f, torsoDeg = 28f, headTiltDeg = -12f, fShoulderDeg = 88f, fElbowDeg = -12f, bShoulderDeg = 142f, bElbowDeg = -30f, fHipDeg = 42f, fKneeDeg = 86f, bHipDeg = 130f, bKneeDeg = 32f)),
            Triple(1.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.50f, hipY = 0.55f, torsoDeg = 4f))
        )
        val slam = (n * 0.32f).toInt().coerceIn(0, n - 1)
        val frames = List(n) { i ->
            val t = i.toFloat() / (n - 1).coerceAtLeast(1)
            val fp = samplePoses(keys, t).copy(scarfWave = t * 10f)
            val fx = mutableListOf<VectorStroke>()
            if (t < 0.34f) {
                fx += lineStroke(listOf(0.46f to (fp.hipY - 0.18f), 0.46f to (fp.hipY + 0.04f)), palette.primary, 0.012f, 0.72f)
                fx += lineStroke(listOf(0.54f to (fp.hipY - 0.22f), 0.54f to (fp.hipY + 0.02f)), palette.ring, 0.010f, 0.68f)
            }
            if (t in 0.30f..0.78f) {
                val p = ((t - 0.30f) / 0.48f).coerceIn(0f, 1f)
                fx += shockwaveRing(0.50f, groundY, 0.12f + p * 0.42f, palette.ring, 1f - p * 0.8f, flatY = 0.24f)
                fx += dustCloud(0.39f - p * 0.14f, groundY - 0.01f, 0.85f + p * 0.65f, alpha = 1f - p * 0.8f)
                fx += dustCloud(0.61f + p * 0.14f, groundY - 0.01f, 0.85f + p * 0.65f, alpha = 1f - p * 0.8f)
            }
            if (t in 0.30f..0.46f) {
                fx += lightningBolt(0.50f, 0.05f, groundY, palette.primary, 0.84f)
            }
            AnimationFrame(
                durationMultiplier = 1,
                layers = listOf(
                    AnimationLayer(name = "Background", strokes = bg),
                    AnimationLayer(name = "Hero", strokes = renderFighter(fp, heroStyle, 1f, groundY)),
                    AnimationLayer(name = "Visual FX", strokes = fx)
                )
            )
        }
        return AnimationScene(1280, 720, fps, stageTheme.bgColorArgb, frames, effects = listOf(AppliedEffect(type = EffectType.SHAKE, startFrame = slam, endFrame = (slam + 3).coerceAtMost(n - 1), intensity = 0.92f)))
    }

    fun buildWalkCycleScene(frameCount: Int = 10, fps: Int = 12, appearance: StickmanAppearanceSpec? = null): AnimationScene {
        val n = frameCount.coerceIn(6, 20)
        val stageIsDark = appearance != null && appearance.heroColor == StickmanColorOption.CLOUD_WHITE
        val bg = if (stageIsDark) neonArenaStrokes() else cleanLightStageStrokes()
        val groundY = if (stageIsDark) 0.74f else 0.80f
        val style = appearance?.let { buildFighterStyle(it.heroColor, it.bandColorArgb, it.withBands) } ?: STRIKER_STYLE
        val frames = List(n) { i ->
            val phase = (i.toFloat() / n.toFloat()) * PI * 2.0
            val stride = sin(phase).toFloat()
            val bob = -abs(cos(phase)).toFloat() * 0.022f
            val fp = FighterPose(
                hipX = 0.50f,
                hipY = 0.555f + bob,
                torsoDeg = 7f + stride * 2f,
                fHipDeg = 90f - stride * 32f,
                fKneeDeg = (if (stride < 0f) -stride * 38f else 8f),
                bHipDeg = 90f + stride * 32f,
                bKneeDeg = (if (stride > 0f) stride * 38f else 8f),
                fShoulderDeg = 90f + stride * 32f,
                fElbowDeg = -36f,
                bShoulderDeg = 90f - stride * 32f,
                bElbowDeg = -36f,
                scarfWave = phase.toFloat()
            )
            AnimationFrame(
                layers = listOf(
                    AnimationLayer(name = "Background", strokes = bg),
                    AnimationLayer(name = "Character", strokes = renderFighter(fp, style, 1f, groundY))
                )
            )
        }
        return AnimationScene(1280, 720, fps, if (stageIsDark) 0xFF070A12 else 0xFFF8FAFC, frames)
    }

    fun buildRunSprintScene(frameCount: Int = 8, fps: Int = 16, appearance: StickmanAppearanceSpec? = null): AnimationScene {
        val n = frameCount.coerceIn(6, 20)
        val bg = neonArenaStrokes()
        val groundY = 0.74f
        val style = appearance?.let { buildFighterStyle(it.heroColor, it.bandColorArgb, it.withBands) }
            ?: NINJA_STYLE.copy(bodyColor = 0xFFF8FAFC, backLimbColor = 0xFF94A3B8, eyeColor = 0xFF0F172A)
        val frames = List(n) { i ->
            val phase = (i.toFloat() / n.toFloat()) * PI * 2.0
            val stride = sin(phase).toFloat()
            val bob = -abs(cos(phase)).toFloat() * 0.042f
            val fp = FighterPose(
                hipX = 0.50f,
                hipY = 0.515f + bob,
                torsoDeg = 24f,
                headTiltDeg = -10f,
                fHipDeg = 88f - stride * 50f,
                fKneeDeg = (if (stride < 0f) -stride * 62f + 16f else 18f),
                bHipDeg = 88f + stride * 50f,
                bKneeDeg = (if (stride > 0f) stride * 62f + 16f else 18f),
                fShoulderDeg = 82f + stride * 56f,
                fElbowDeg = -78f,
                bShoulderDeg = 82f - stride * 56f,
                bElbowDeg = -78f,
                scarfWave = phase.toFloat() * 1.6f
            )
            val fx = speedLines(1f, 0xFF22D3EE, 0.52f) +
                if (abs(cos(phase)) > 0.72) dustCloud(0.41f, groundY - 0.01f, 0.65f, 0xFFCBD5E1, 0.55f) else emptyList()
            AnimationFrame(
                layers = listOf(
                    AnimationLayer(name = "Background", strokes = bg),
                    AnimationLayer(name = "Ninja", strokes = renderFighter(fp, style, 1f, groundY)),
                    AnimationLayer(name = "Visual FX", strokes = fx)
                )
            )
        }
        return AnimationScene(1280, 720, fps, 0xFF070A12, frames)
    }

    fun buildHighJumpScene(frameCount: Int = 12, fps: Int = 12, appearance: StickmanAppearanceSpec? = null): AnimationScene {
        val n = frameCount.coerceIn(8, 24)
        val stageIsDark = appearance != null && appearance.heroColor == StickmanColorOption.CLOUD_WHITE
        val bg = if (stageIsDark) neonArenaStrokes() else cleanLightStageStrokes()
        val groundY = if (stageIsDark) 0.74f else 0.80f
        val style = appearance?.let { buildFighterStyle(it.heroColor, it.bandColorArgb, it.withBands) } ?: HERO_STYLE
        val keys = listOf(
            Triple(0.00f, EasingType.EASE_IN, FighterPose(hipX = 0.30f, hipY = 0.56f, torsoDeg = 6f)),
            Triple(0.20f, EasingType.EASE_OUT, FighterPose(hipX = 0.33f, hipY = 0.66f, torsoDeg = 22f, fHipDeg = 46f, fKneeDeg = 72f, bHipDeg = 124f, bKneeDeg = 32f, fShoulderDeg = 135f, bShoulderDeg = 148f)),
            Triple(0.50f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.50f, hipY = 0.28f, torsoDeg = 12f, fHipDeg = 42f, fKneeDeg = 82f, bHipDeg = 112f, bKneeDeg = 44f, fShoulderDeg = -58f, bShoulderDeg = -28f)),
            Triple(0.80f, EasingType.EASE_OUT, FighterPose(hipX = 0.67f, hipY = 0.65f, torsoDeg = 24f, fHipDeg = 48f, fKneeDeg = 68f, bHipDeg = 128f, bKneeDeg = 30f, fShoulderDeg = 78f, bShoulderDeg = 128f)),
            Triple(1.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.70f, hipY = 0.56f, torsoDeg = 4f))
        )
        val frames = List(n) { i ->
            val t = i.toFloat() / (n - 1).coerceAtLeast(1)
            val fp = samplePoses(keys, t).copy(scarfWave = t * 10f)
            val fx = mutableListOf<VectorStroke>()
            if (t in 0.18f..0.32f) fx += dustCloud(0.32f, groundY - 0.01f, 0.8f, 0xFF94A3B8, 0.7f)
            if (t in 0.76f..0.95f) {
                val p = ((t - 0.76f) / 0.19f).coerceIn(0f, 1f)
                fx += dustCloud(0.67f, groundY - 0.01f, 0.7f + p * 0.6f, 0xFF94A3B8, 0.8f - p * 0.6f)
            }
            AnimationFrame(
                layers = listOf(
                    AnimationLayer(name = "Background", strokes = bg),
                    AnimationLayer(name = "Character", strokes = renderFighter(fp, style, 1f, groundY)),
                    AnimationLayer(name = "Visual FX", strokes = fx)
                )
            )
        }
        return AnimationScene(1280, 720, fps, if (stageIsDark) 0xFF070A12 else 0xFFF8FAFC, frames)
    }

    fun buildEnergySlashScene(
        frameCount: Int = 12,
        fps: Int = 14,
        stageTheme: StageTheme = StageTheme.NEON_ARENA,
        palette: ImpactPalette = ImpactPalette.CYAN,
        appearance: StickmanAppearanceSpec? = null
    ): AnimationScene {
        val n = frameCount.coerceIn(8, 24)
        val bg = stageStrokes(stageTheme)
        val groundY = if (stageTheme == StageTheme.NEON_ARENA) 0.74f else 0.80f
        val (striker, _) = resolveStrikerAndRival(stageTheme, palette, appearance)
        val keys = listOf(
            Triple(0.00f, EasingType.EASE_IN, FighterPose(hipX = 0.30f, hipY = 0.52f, torsoDeg = -12f, fShoulderDeg = -114f, fElbowDeg = -25f)),
            Triple(0.34f, EasingType.EASE_OUT, FighterPose(hipX = 0.42f, hipY = 0.55f, torsoDeg = 24f, fShoulderDeg = 18f, fElbowDeg = 4f, fistScale = 1.28f)),
            Triple(0.75f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.42f, hipY = 0.55f, torsoDeg = 18f, fShoulderDeg = 26f, fElbowDeg = -12f)),
            Triple(1.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.32f, hipY = 0.52f, torsoDeg = 6f))
        )
        val frames = List(n) { i ->
            val t = i.toFloat() / (n - 1).coerceAtLeast(1)
            val fp = samplePoses(keys, t).copy(scarfWave = t * 12f)
            val fx = mutableListOf<VectorStroke>()
            if (t in 0.25f..0.90f) {
                val p = ((t - 0.25f) / 0.65f).coerceIn(0f, 1f)
                fx += chalkWaveSlash(cx = 0.54f + p * 0.28f, cy = 0.46f, scale = 1.0f + p * 0.35f, alpha = 1f - p * 0.62f, color = palette.ring)
            }
            if (t in 0.30f..0.48f) fx += speedLines(1f, palette.ring, 0.58f)
            AnimationFrame(
                layers = listOf(
                    AnimationLayer(name = "Background", strokes = bg),
                    AnimationLayer(name = "Ninja", strokes = renderFighter(fp, striker, 1f, groundY)),
                    AnimationLayer(name = "Visual FX", strokes = fx)
                )
            )
        }
        return AnimationScene(1280, 720, fps, stageTheme.bgColorArgb, frames)
    }

    fun buildBackstepDodgeScene(frameCount: Int = 10, fps: Int = 14, appearance: StickmanAppearanceSpec? = null): AnimationScene {
        val n = frameCount.coerceIn(6, 20)
        val stageIsDark = appearance != null && appearance.heroColor == StickmanColorOption.CLOUD_WHITE
        val bg = if (stageIsDark) neonArenaStrokes() else cleanLightStageStrokes()
        val groundY = if (stageIsDark) 0.74f else 0.80f
        val style = appearance?.let { buildFighterStyle(it.heroColor, it.bandColorArgb, it.withBands) } ?: NINJA_STYLE
        val keys = listOf(
            Triple(0.00f, EasingType.EASE_OUT, FighterPose(hipX = 0.60f, hipY = 0.56f, torsoDeg = 8f)),
            Triple(0.40f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.36f, hipY = 0.59f, torsoDeg = -22f, fShoulderDeg = -32f, fHipDeg = 58f, fKneeDeg = 32f, bHipDeg = 132f, bKneeDeg = 18f)),
            Triple(1.00f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.58f, hipY = 0.56f, torsoDeg = 8f))
        )
        val frames = List(n) { i ->
            val t = i.toFloat() / (n - 1).coerceAtLeast(1)
            val fp = samplePoses(keys, t).copy(scarfWave = t * 11f)
            val prev = samplePoses(keys, (t - 0.10f).coerceAtLeast(0f))
            val fx = if (t in 0.15f..0.60f) speedLines(-1f, 0xFF22D3EE, 0.52f) else emptyList()
            AnimationFrame(
                layers = listOf(
                    AnimationLayer(name = "Background", strokes = bg),
                    AnimationLayer(name = "Afterimage", opacity = 0.32f, strokes = renderFighter(prev, RIVAL_STYLE, 1f, groundY, includeShadow = false)),
                    AnimationLayer(name = "Fighter", strokes = renderFighter(fp, style, 1f, groundY)),
                    AnimationLayer(name = "Visual FX", strokes = fx)
                )
            )
        }
        return AnimationScene(1280, 720, fps, if (stageIsDark) 0xFF070A12 else 0xFFF8FAFC, frames)
    }

    fun buildFriendlyWaveScene(frameCount: Int = 8, fps: Int = 10, appearance: StickmanAppearanceSpec? = null): AnimationScene {
        val n = frameCount.coerceIn(6, 16)
        val stageIsDark = appearance != null && appearance.heroColor == StickmanColorOption.CLOUD_WHITE
        val bg = if (stageIsDark) neonArenaStrokes() else cleanLightStageStrokes()
        val groundY = if (stageIsDark) 0.74f else 0.80f
        val style = appearance?.let { buildFighterStyle(it.heroColor, it.bandColorArgb, it.withBands) } ?: STRIKER_STYLE
        val frames = List(n) { i ->
            val p = (i.toFloat() / n) * PI * 2.0
            val wave = sin(p * 2.0).toFloat() * 24f
            val fp = FighterPose(
                hipX = 0.50f,
                hipY = 0.56f,
                torsoDeg = sin(p).toFloat() * 3f,
                headTiltDeg = sin(p).toFloat() * -5f,
                fShoulderDeg = -64f,
                fElbowDeg = -46f + wave,
                bShoulderDeg = 95f,
                bElbowDeg = -20f,
                fHipDeg = 78f,
                fKneeDeg = 8f,
                bHipDeg = 102f,
                bKneeDeg = 8f
            )
            AnimationFrame(
                layers = listOf(
                    AnimationLayer(name = "Background", strokes = bg),
                    AnimationLayer(name = "Character", strokes = renderFighter(fp, style, 1f, groundY))
                )
            )
        }
        return AnimationScene(1280, 720, fps, if (stageIsDark) 0xFF070A12 else 0xFFF8FAFC, frames)
    }

    fun buildPowerChargeScene(
        frameCount: Int = 10,
        fps: Int = 12,
        stageTheme: StageTheme = StageTheme.DOJO,
        palette: ImpactPalette = ImpactPalette.GOLD,
        appearance: StickmanAppearanceSpec? = null
    ): AnimationScene {
        val n = frameCount.coerceIn(6, 20)
        val bg = stageStrokes(stageTheme)
        val (striker, _) = resolveStrikerAndRival(stageTheme, palette, appearance)
        val groundY = 0.80f
        val frames = List(n) { i ->
            val t = i.toFloat() / (n - 1).coerceAtLeast(1)
            val pulse = sin(t * PI * 4.0).toFloat()
            val fp = FighterPose(
                hipX = 0.50f,
                hipY = 0.60f + pulse * 0.008f,
                torsoDeg = 8f,
                fShoulderDeg = 35f,
                fElbowDeg = -85f,
                bShoulderDeg = 55f,
                bElbowDeg = -85f,
                fHipDeg = 60f,
                fKneeDeg = 42f,
                bHipDeg = 122f,
                bKneeDeg = 34f,
                scarfWave = t * 18f
            )
            val fx = listOf(
                filledOval(0.50f, 0.55f, 0.28f + pulse * 0.04f, palette.secondary, alpha = 0.26f, stretchX = 0.65f),
                ringStroke(0.50f, groundY, 0.14f + (t * 0.18f % 0.16f), 0.036f, palette.ring, 0.015f, 0.78f),
                ringStroke(0.50f, groundY, 0.10f + ((t * 0.18f + 0.08f) % 0.16f), 0.028f, palette.secondary, 0.013f, 0.72f)
            ) + lightningBolt(0.39f, 0.14f, groundY, palette.ring, if (i % 2 == 0) 0.78f else 0.12f) +
                lightningBolt(0.61f, 0.18f, groundY, palette.secondary, if (i % 2 == 1) 0.78f else 0.12f)
            AnimationFrame(
                layers = listOf(
                    AnimationLayer(name = "Background", strokes = bg),
                    AnimationLayer(name = "Aura FX", strokes = fx),
                    AnimationLayer(name = "Fighter", strokes = renderFighter(fp, striker, 1f, groundY))
                )
            )
        }
        return AnimationScene(1280, 720, fps, stageTheme.bgColorArgb, frames)
    }

    // --- AI CHOREOGRAPHY HELPER: ADD OPPONENT & VFX TO ANY GENERATED FRAMES ---

    data class AiFxTrigger(
        val type: String, // IMPACT_BURST, CHALK_WAVE, SHOCKWAVE, DUST_PUFF, SPEED_LINES, LIGHTNING, SCREEN_SHAKE, MOTION_TRAIL
        val startT: Float,
        val endT: Float,
        val x: Float = 0.60f,
        val y: Float = 0.40f,
        val scale: Float = 1f,
        val intensity: Float = 0.85f
    )

    data class AiOpponentSpec(
        val enabled: Boolean = false,
        val hitTimeT: Float = 0.44f,
        val knockback: Float = 0.82f,
        val style: String = "STUNNED_KO" // STANDING_RIVAL, DODGING, BLOCKING, STUNNED_KO
    )

    fun attachOpponentAndFx(
        frames: List<AnimationFrame>,
        opponent: AiOpponentSpec,
        fxTriggers: List<AiFxTrigger>
    ): Pair<List<AnimationFrame>, List<AppliedEffect>> {
        if (frames.isEmpty()) return frames to emptyList()
        val n = frames.size
        val appliedEffects = mutableListOf<AppliedEffect>()

        fxTriggers.forEach { fx ->
            val sIdx = (fx.startT.coerceIn(0f, 1f) * (n - 1)).toInt()
            val eIdx = (fx.endT.coerceIn(fx.startT, 1f) * (n - 1)).toInt().coerceAtLeast(sIdx)
            when (fx.type.uppercase()) {
                "SCREEN_SHAKE", "SHAKE" -> appliedEffects += AppliedEffect(type = EffectType.SHAKE, startFrame = sIdx, endFrame = eIdx, intensity = fx.intensity.coerceIn(0.2f, 1f))
                "MOTION_TRAIL" -> appliedEffects += AppliedEffect(type = EffectType.MOTION_TRAIL, startFrame = sIdx, endFrame = eIdx, intensity = fx.intensity.coerceIn(0.2f, 1f))
                "SCALE_PULSE" -> appliedEffects += AppliedEffect(type = EffectType.SCALE_PULSE, startFrame = sIdx, endFrame = eIdx, intensity = fx.intensity.coerceIn(0.2f, 1f))
                "FADE_OUT" -> appliedEffects += AppliedEffect(type = EffectType.FADE_OUT, startFrame = sIdx, endFrame = eIdx, intensity = fx.intensity.coerceIn(0.2f, 1f))
            }
        }

        val hitT = opponent.hitTimeT.coerceIn(0.15f, 0.85f)
        val kb = opponent.knockback.coerceIn(0.15f, 1f) * 0.22f
        val opponentKeys = when (opponent.style.uppercase()) {
            "DODGING" -> listOf(
                Triple(0f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.68f, hipY = 0.56f)),
                Triple(hitT, EasingType.EASE_OUT, FighterPose(hipX = 0.78f, hipY = 0.63f, torsoDeg = -28f, fShoulderDeg = -32f)),
                Triple(1f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.70f, hipY = 0.56f))
            )
            "BLOCKING" -> listOf(
                Triple(0f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.66f, hipY = 0.56f, fShoulderDeg = -18f, fElbowDeg = -108f, bShoulderDeg = -12f, bElbowDeg = -108f)),
                Triple(hitT, EasingType.EASE_OUT, FighterPose(hipX = 0.69f, hipY = 0.58f, torsoDeg = -14f, fShoulderDeg = -32f, fElbowDeg = -105f)),
                Triple(1f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.72f, hipY = 0.56f))
            )
            else -> listOf(
                Triple(0f, EasingType.SMOOTH_STEP, FighterPose(hipX = 0.66f, hipY = 0.56f, torsoDeg = 6f, fShoulderDeg = 28f, fElbowDeg = -90f)),
                Triple((hitT - 0.05f).coerceAtLeast(0.05f), EasingType.EASE_OUT, FighterPose(hipX = 0.66f, hipY = 0.56f, torsoDeg = 6f, fShoulderDeg = 28f, fElbowDeg = -90f)),
                Triple((hitT + 0.06f).coerceAtMost(0.95f), EasingType.EASE_OUT, FighterPose(hipX = (0.68f + kb * 0.55f).coerceAtMost(0.88f), hipY = 0.54f, torsoDeg = -36f, headTiltDeg = -30f, fShoulderDeg = -42f, bShoulderDeg = -20f)),
                Triple(1f, EasingType.SMOOTH_STEP, FighterPose(hipX = (0.68f + kb).coerceAtMost(0.90f), hipY = 0.59f, torsoDeg = -16f, headTiltDeg = -10f, fShoulderDeg = 35f, fElbowDeg = -65f))
            )
        }

        val outFrames = frames.mapIndexed { i, frame ->
            val t = if (n == 1) 0f else i.toFloat() / (n - 1).toFloat()
            val extraLayers = mutableListOf<AnimationLayer>()

            if (opponent.enabled) {
                val oppPose = samplePoses(opponentKeys, t).copy(scarfWave = t * 12f)
                extraLayers += AnimationLayer(
                    name = "Opponent",
                    strokes = renderFighter(oppPose, RIVAL_STYLE, facing = -1f, groundY = 0.80f, idPrefix = "ai_opp_$i")
                )
            }

            val fxStrokes = mutableListOf<VectorStroke>()
            fxTriggers.forEach { fx ->
                if (t in fx.startT..fx.endT) {
                    val span = (fx.endT - fx.startT).coerceAtLeast(0.05f)
                    val p = ((t - fx.startT) / span).coerceIn(0f, 1f)
                    val alpha = (1f - p * 0.7f).coerceIn(0.25f, 1f) * fx.intensity.coerceIn(0.35f, 1f)
                    when (fx.type.uppercase()) {
                        "IMPACT_BURST", "IMPACT" -> fxStrokes += impactStarburst(fx.x, fx.y, (0.095f + p * 0.065f) * fx.scale, alpha = alpha)
                        "CHALK_WAVE", "SLASH" -> fxStrokes += chalkWaveSlash(fx.x, fx.y, fx.scale, alpha)
                        "SHOCKWAVE" -> fxStrokes += shockwaveRing(fx.x, fx.y, (0.065f + p * 0.16f) * fx.scale, 0xFF22D3EE, alpha)
                        "DUST_PUFF", "DUST" -> fxStrokes += dustCloud(fx.x, fx.y, fx.scale * (0.8f + p * 0.5f), alpha = alpha)
                        "SPEED_LINES" -> fxStrokes += speedLines(1f, 0xFF22D3EE, alpha)
                        "LIGHTNING" -> fxStrokes += lightningBolt(fx.x, (fx.y - 0.25f).coerceAtLeast(0.04f), (fx.y + 0.25f).coerceAtMost(0.88f), 0xFF38BDF8, alpha)
                    }
                }
            }
            if (fxStrokes.isNotEmpty()) {
                extraLayers += AnimationLayer(name = "AI Visual FX", strokes = fxStrokes)
            }

            if (extraLayers.isEmpty()) frame else frame.copy(
                durationMultiplier = if (opponent.enabled && abs(t - hitT) < 0.06f) 2 else frame.durationMultiplier,
                layers = frame.layers + extraLayers
            )
        }
        return outFrames to appliedEffects
    }
}
