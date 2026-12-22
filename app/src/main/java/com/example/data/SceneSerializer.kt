package com.example.data

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

object SceneSerializer {

    private fun round4(v: Float): Double = ((v * 10000f).roundToInt() / 10000.0)

    fun encode(scene: AnimationScene): String {
        val root = JSONObject().apply {
            put("v", 2)
            put("w", scene.canvasWidth)
            put("h", scene.canvasHeight)
            put("fps", scene.fps)
            put("bg", scene.backgroundColorArgb)
            put("f", JSONArray().apply {
                scene.frames.forEach { frame ->
                    put(JSONObject().apply {
                        put("id", frame.id)
                        put("d", frame.durationMultiplier)
                        if (frame.label.isNotBlank()) put("lbl", frame.label)
                        put("l", JSONArray().apply {
                            frame.layers.forEach { layer ->
                                put(JSONObject().apply {
                                    put("id", layer.id)
                                    put("n", layer.name)
                                    put("v", layer.visible)
                                    put("lk", layer.locked)
                                    put("o", round4(layer.opacity))
                                    put("s", encodeStrokes(layer.strokes))
                                    put("a", encodeAssetInstances(layer.assets))
                                })
                            }
                        })
                    })
                }
            })
            if (scene.characters.isNotEmpty()) put("ch", encodeCharacters(scene.characters))
            if (scene.tracks.isNotEmpty()) put("tr", encodeTracks(scene.tracks))
            if (scene.effects.isNotEmpty()) put("fx", encodeEffects(scene.effects))
            put("sm", JSONObject().apply {
                put("sf", scene.sequenceMeta.startFrame)
                put("ef", scene.sequenceMeta.endFrame)
                put("sp", round4(scene.sequenceMeta.playbackSpeed))
                put("lp", scene.sequenceMeta.looping)
                put("rv", scene.sequenceMeta.reversePlayback)
            })
        }
        return root.toString()
    }

    fun encodeStrokes(strokes: List<VectorStroke>): JSONArray = JSONArray().apply {
        strokes.forEach { stroke ->
            put(JSONObject().apply {
                put("id", stroke.id)
                put("c", stroke.colorArgb)
                put("w", round4(stroke.widthNorm))
                put("o", round4(stroke.opacity))
                put("t", stroke.tool.name)
                if (stroke.zOrder != 0) put("z", stroke.zOrder)
                if (stroke.filled) put("fl", true)
                put("p", JSONArray().apply {
                    stroke.points.forEach { pt ->
                        put(round4(pt.x))
                        put(round4(pt.y))
                    }
                })
            })
        }
    }

    fun encodeStrokesString(strokes: List<VectorStroke>): String = encodeStrokes(strokes).toString()

    fun decodeStrokesString(json: String?): List<VectorStroke> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            decodeStrokes(JSONArray(json))
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun decodeStrokes(arr: JSONArray?): List<VectorStroke> {
        if (arr == null) return emptyList()
        val list = mutableListOf<VectorStroke>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val ptsArr = obj.optJSONArray("p") ?: JSONArray()
            val pts = mutableListOf<StrokePoint>()
            var j = 0
            while (j + 1 < ptsArr.length()) {
                pts.add(
                    StrokePoint(
                        x = ptsArr.optDouble(j, 0.5).toFloat(),
                        y = ptsArr.optDouble(j + 1, 0.5).toFloat()
                    )
                )
                j += 2
            }
            if (pts.isEmpty()) continue
            val toolName = obj.optString("t", DrawTool.BRUSH.name)
            val tool = DrawTool.entries.firstOrNull { it.name == toolName } ?: DrawTool.BRUSH
            list.add(
                VectorStroke(
                    id = obj.optString("id", "s_$i"),
                    points = pts,
                    colorArgb = obj.optLong("c", 0xFF1E293B),
                    widthNorm = obj.optDouble("w", 0.008).toFloat(),
                    opacity = obj.optDouble("o", 1.0).toFloat(),
                    tool = tool,
                    zOrder = obj.optInt("z", 0),
                    filled = obj.optBoolean("fl", false)
                )
            )
        }
        return list
    }

    private fun encodeAssetInstances(assets: List<AssetInstance>): JSONArray = JSONArray().apply {
        assets.forEach { a ->
            put(JSONObject().apply {
                put("id", a.id)
                put("aid", a.assetId)
                put("n", a.name)
                put("bi", a.isBuiltIn)
                put("x", round4(a.x))
                put("y", round4(a.y))
                put("sc", round4(a.scale))
                if (a.scaleX != 1f) put("sx", round4(a.scaleX))
                if (a.scaleY != 1f) put("sy", round4(a.scaleY))
                put("r", round4(a.rotationDeg))
                put("o", round4(a.opacity))
                put("fx", a.flipX)
                if (a.zOrder != 0) put("z", a.zOrder)
                if (!a.visible) put("v", false)
                if (a.locked) put("lk", true)
                if (!a.imageBase64.isNullOrBlank()) {
                    put("b64", a.imageBase64)
                }
            })
        }
    }

    private fun decodeAssetInstances(arr: JSONArray?): List<AssetInstance> {
        if (arr == null) return emptyList()
        val list = mutableListOf<AssetInstance>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            list.add(
                AssetInstance(
                    id = obj.optString("id", "a_$i"),
                    assetId = obj.optString("aid", ""),
                    name = obj.optString("n", "Asset"),
                    isBuiltIn = obj.optBoolean("bi", true),
                    x = obj.optDouble("x", 0.5).toFloat(),
                    y = obj.optDouble("y", 0.5).toFloat(),
                    scale = obj.optDouble("sc", 0.45).toFloat(),
                    scaleX = obj.optDouble("sx", 1.0).toFloat().coerceIn(0.2f, 3f),
                    scaleY = obj.optDouble("sy", 1.0).toFloat().coerceIn(0.2f, 3f),
                    rotationDeg = obj.optDouble("r", 0.0).toFloat(),
                    opacity = obj.optDouble("o", 1.0).toFloat(),
                    flipX = obj.optBoolean("fx", false),
                    zOrder = obj.optInt("z", i),
                    visible = obj.optBoolean("v", true),
                    locked = obj.optBoolean("lk", false),
                    imageBase64 = obj.optString("b64").takeIf { it.isNotBlank() }
                )
            )
        }
        return list
    }

    private fun encodeCharacters(chars: List<CharacterRig>): JSONArray = JSONArray().apply {
        chars.forEach { rig ->
            put(JSONObject().apply {
                put("id", rig.id)
                put("n", rig.name)
                if (rig.rootPartId != null) put("root", rig.rootPartId)
                put("parts", JSONArray().apply {
                    rig.parts.forEach { p ->
                        put(JSONObject().apply {
                            put("id", p.id)
                            put("cid", p.characterId)
                            put("n", p.name)
                            if (p.parentPartId != null) put("pid", p.parentPartId)
                            put("sids", JSONArray(p.strokeIds))
                            put("px", round4(p.pivotX))
                            put("py", round4(p.pivotY))
                            put("ax", round4(p.attachX))
                            put("ay", round4(p.attachY))
                            put("li", p.layerIndex)
                            put("v", p.visible)
                            put("lk", p.locked)
                            put("z", p.zOrder)
                            if (!p.localTransform.isIdentity()) {
                                put("lt", encodeTransform(p.localTransform))
                            }
                        })
                    }
                })
                if (rig.poses.isNotEmpty()) {
                    put("poses", JSONArray().apply {
                        rig.poses.forEach { pose ->
                            put(JSONObject().apply {
                                put("id", pose.id)
                                put("n", pose.name)
                                put("tx", JSONObject().apply {
                                    pose.partTransforms.forEach { (k, v) -> put(k, encodeTransform(v)) }
                                })
                            })
                        }
                    })
                }
            })
        }
    }

    private fun decodeCharacters(arr: JSONArray?): List<CharacterRig> {
        if (arr == null) return emptyList()
        val list = mutableListOf<CharacterRig>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val partsArr = obj.optJSONArray("parts") ?: JSONArray()
            val parts = mutableListOf<CharacterPart>()
            for (pi in 0 until partsArr.length()) {
                val po = partsArr.optJSONObject(pi) ?: continue
                val sidsArr = po.optJSONArray("sids") ?: JSONArray()
                val sids = (0 until sidsArr.length()).map { sidsArr.optString(it) }.filter { it.isNotBlank() }
                parts.add(
                    CharacterPart(
                        id = po.optString("id", "p_$pi"),
                        characterId = po.optString("cid", obj.optString("id")),
                        name = po.optString("n", "Part $pi"),
                        parentPartId = po.optString("pid").takeIf { it.isNotBlank() },
                        strokeIds = sids,
                        pivotX = po.optDouble("px", 0.5).toFloat(),
                        pivotY = po.optDouble("py", 0.5).toFloat(),
                        attachX = po.optDouble("ax", 0.5).toFloat(),
                        attachY = po.optDouble("ay", 0.5).toFloat(),
                        localTransform = decodeTransform(po.optJSONObject("lt")),
                        layerIndex = po.optInt("li", 1),
                        visible = po.optBoolean("v", true),
                        locked = po.optBoolean("lk", false),
                        zOrder = po.optInt("z", pi)
                    )
                )
            }
            val posesArr = obj.optJSONArray("poses") ?: JSONArray()
            val poses = mutableListOf<CharacterPose>()
            for (qi in 0 until posesArr.length()) {
                val qo = posesArr.optJSONObject(qi) ?: continue
                val txObj = qo.optJSONObject("tx") ?: JSONObject()
                val map = mutableMapOf<String, PartPoseTransform>()
                val keys = txObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    map[k] = decodeTransform(txObj.optJSONObject(k))
                }
                poses.add(CharacterPose(id = qo.optString("id", "pose_$qi"), name = qo.optString("n", "Pose $qi"), partTransforms = map))
            }
            list.add(
                CharacterRig(
                    id = obj.optString("id", "rig_$i"),
                    name = obj.optString("n", "Character"),
                    rootPartId = obj.optString("root").takeIf { it.isNotBlank() },
                    parts = parts,
                    poses = poses
                )
            )
        }
        return list
    }

    private fun encodeTransform(t: PartPoseTransform): JSONObject = JSONObject().apply {
        put("dx", round4(t.dx))
        put("dy", round4(t.dy))
        put("r", round4(t.rotationDeg))
        put("sx", round4(t.scaleX))
        put("sy", round4(t.scaleY))
        if (t.bendX != 0f) put("bx", round4(t.bendX))
        if (t.flipX) put("fx", true)
    }

    private fun decodeTransform(obj: JSONObject?): PartPoseTransform {
        if (obj == null) return PartPoseTransform()
        return PartPoseTransform(
            dx = obj.optDouble("dx", 0.0).toFloat(),
            dy = obj.optDouble("dy", 0.0).toFloat(),
            rotationDeg = obj.optDouble("r", 0.0).toFloat(),
            scaleX = obj.optDouble("sx", 1.0).toFloat().coerceIn(0.2f, 3f),
            scaleY = obj.optDouble("sy", 1.0).toFloat().coerceIn(0.2f, 3f),
            bendX = obj.optDouble("bx", 0.0).toFloat(),
            flipX = obj.optBoolean("fx", false)
        )
    }

    private fun encodeTracks(tracks: List<AnimationTrack>): JSONArray = JSONArray().apply {
        tracks.forEach { tr ->
            put(JSONObject().apply {
                put("id", tr.id)
                put("n", tr.name)
                put("tt", tr.targetType.name)
                put("tid", tr.targetId)
                put("m", tr.muted)
                put("kf", JSONArray().apply {
                    tr.keyframes.forEach { kf ->
                        put(JSONObject().apply {
                            put("id", kf.id)
                            put("fi", kf.frameIndex)
                            put("dx", round4(kf.dx))
                            put("dy", round4(kf.dy))
                            put("r", round4(kf.rotationDeg))
                            put("sx", round4(kf.scaleX))
                            put("sy", round4(kf.scaleY))
                            put("o", round4(kf.opacity))
                            put("v", kf.visible)
                            if (kf.bendX != 0f) put("bx", round4(kf.bendX))
                            put("e", kf.easing.name)
                        })
                    }
                })
            })
        }
    }

    private fun decodeTracks(arr: JSONArray?): List<AnimationTrack> {
        if (arr == null) return emptyList()
        val list = mutableListOf<AnimationTrack>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val kfArr = obj.optJSONArray("kf") ?: JSONArray()
            val kfs = mutableListOf<AnimationKeyframe>()
            for (ki in 0 until kfArr.length()) {
                val ko = kfArr.optJSONObject(ki) ?: continue
                val easeName = ko.optString("e", EasingType.SMOOTH_STEP.name)
                kfs.add(
                    AnimationKeyframe(
                        id = ko.optString("id", "kf_$ki"),
                        frameIndex = ko.optInt("fi", 0),
                        dx = ko.optDouble("dx", 0.0).toFloat(),
                        dy = ko.optDouble("dy", 0.0).toFloat(),
                        rotationDeg = ko.optDouble("r", 0.0).toFloat(),
                        scaleX = ko.optDouble("sx", 1.0).toFloat(),
                        scaleY = ko.optDouble("sy", 1.0).toFloat(),
                        opacity = ko.optDouble("o", 1.0).toFloat(),
                        visible = ko.optBoolean("v", true),
                        bendX = ko.optDouble("bx", 0.0).toFloat(),
                        easing = EasingType.entries.firstOrNull { it.name == easeName } ?: EasingType.SMOOTH_STEP
                    )
                )
            }
            val ttName = obj.optString("tt", TrackTargetType.CHARACTER_PART.name)
            list.add(
                AnimationTrack(
                    id = obj.optString("id", "tr_$i"),
                    name = obj.optString("n", "Track $i"),
                    targetType = TrackTargetType.entries.firstOrNull { it.name == ttName } ?: TrackTargetType.CHARACTER_PART,
                    targetId = obj.optString("tid"),
                    keyframes = kfs,
                    muted = obj.optBoolean("m", false)
                )
            )
        }
        return list
    }

    private fun encodeEffects(effects: List<AppliedEffect>): JSONArray = JSONArray().apply {
        effects.forEach { fx ->
            put(JSONObject().apply {
                put("id", fx.id)
                put("t", fx.type.name)
                put("tid", fx.targetId)
                put("li", fx.targetLayerIndex)
                put("sf", fx.startFrame)
                put("ef", fx.endFrame)
                put("in", round4(fx.intensity))
                put("o", round4(fx.opacity))
                put("en", fx.enabled)
            })
        }
    }

    private fun decodeEffects(arr: JSONArray?): List<AppliedEffect> {
        if (arr == null) return emptyList()
        val list = mutableListOf<AppliedEffect>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val tName = obj.optString("t", EffectType.FADE_IN.name)
            val type = EffectType.entries.firstOrNull { it.name == tName } ?: continue
            list.add(
                AppliedEffect(
                    id = obj.optString("id", "fx_$i"),
                    type = type,
                    targetId = obj.optString("tid", "scene"),
                    targetLayerIndex = obj.optInt("li", -1),
                    startFrame = obj.optInt("sf", 0),
                    endFrame = obj.optInt("ef", 7),
                    intensity = obj.optDouble("in", 0.6).toFloat().coerceIn(0f, 1f),
                    opacity = obj.optDouble("o", 1.0).toFloat().coerceIn(0f, 1f),
                    enabled = obj.optBoolean("en", true)
                )
            )
        }
        return list
    }

    fun decode(json: String?): AnimationScene {
        if (json.isNullOrBlank()) return AnimationScene()
        return try {
            val root = JSONObject(json)
            val framesArr = root.optJSONArray("f") ?: JSONArray()
            val frames = mutableListOf<AnimationFrame>()
            for (fi in 0 until framesArr.length()) {
                val fObj = framesArr.optJSONObject(fi) ?: continue
                val layersArr = fObj.optJSONArray("l") ?: JSONArray()
                val layers = mutableListOf<AnimationLayer>()
                for (li in 0 until layersArr.length()) {
                    val lObj = layersArr.optJSONObject(li) ?: continue
                    layers.add(
                        AnimationLayer(
                            id = lObj.optString("id", "l_$li"),
                            name = lObj.optString("n", "Layer ${li + 1}"),
                            visible = lObj.optBoolean("v", true),
                            locked = lObj.optBoolean("lk", false),
                            opacity = lObj.optDouble("o", 1.0).toFloat(),
                            strokes = decodeStrokes(lObj.optJSONArray("s")),
                            assets = decodeAssetInstances(lObj.optJSONArray("a"))
                        )
                    )
                }
                frames.add(
                    AnimationFrame(
                        id = fObj.optString("id", "f_$fi"),
                        layers = if (layers.isEmpty()) listOf(AnimationLayer()) else layers,
                        durationMultiplier = fObj.optInt("d", 1).coerceIn(1, 10),
                        label = fObj.optString("lbl", "")
                    )
                )
            }
            val sm = root.optJSONObject("sm")
            val seqMeta = if (sm != null) {
                AnimationSequenceMeta(
                    startFrame = sm.optInt("sf", 0),
                    endFrame = sm.optInt("ef", (frames.size - 1).coerceAtLeast(0)),
                    playbackSpeed = sm.optDouble("sp", 1.0).toFloat().coerceIn(0.25f, 3f),
                    looping = sm.optBoolean("lp", true),
                    reversePlayback = sm.optBoolean("rv", false)
                )
            } else AnimationSequenceMeta(endFrame = (frames.size - 1).coerceAtLeast(0))

            AnimationScene(
                canvasWidth = root.optInt("w", 1024).coerceIn(64, 4096),
                canvasHeight = root.optInt("h", 768).coerceIn(64, 4096),
                fps = root.optInt("fps", 12).coerceIn(1, 60),
                backgroundColorArgb = root.optLong("bg", 0xFFFFFFFF),
                frames = if (frames.isEmpty()) listOf(AnimationFrame()) else frames,
                characters = decodeCharacters(root.optJSONArray("ch")),
                tracks = decodeTracks(root.optJSONArray("tr")),
                effects = decodeEffects(root.optJSONArray("fx")),
                sequenceMeta = seqMeta
            )
        } catch (_: Exception) {
            AnimationScene()
        }
    }
}
