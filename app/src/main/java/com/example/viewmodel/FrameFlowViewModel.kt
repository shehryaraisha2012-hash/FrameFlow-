package com.example.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiAnimationPlan
import com.example.ai.AiAnimationService
import com.example.ai.AiMotionSettings
import com.example.data.AnimationFrame
import com.example.data.AnimationLayer
import com.example.data.AnimationProject
import com.example.data.AnimationScene
import com.example.data.AppliedEffect
import com.example.data.AssetInstance
import com.example.data.BuiltInAssetCatalog
import com.example.data.CanvasPreset
import com.example.data.CharacterRig
import com.example.data.DrawTool
import com.example.data.EffectType
import com.example.data.FrameFlowRepository
import com.example.data.LibraryAssetItem
import com.example.data.PartPoseTransform
import com.example.data.ProjectVersionRecord
import com.example.data.PromptTemplate
import com.example.data.PublicShowcase
import com.example.data.SceneSerializer
import com.example.data.StrokePoint
import com.example.data.UserAssetRecord
import com.example.data.UserNotification
import com.example.data.UserProfile
import com.example.data.VectorStroke
import com.example.engine.AnimationEngine
import com.example.engine.CharacterRigEngine
import com.example.engine.VectorEraserEngine
import com.example.studio.SceneRenderer
import com.example.studio.findAssetInstanceAtPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

private const val TAG = "FrameFlowVM"
private const val STOP_TIMEOUT_MS = 5000L
private const val MAX_HISTORY = 30

sealed interface CloudState<out T> {
    data object Loading : CloudState<Nothing>
    data class Success<T>(val data: T) : CloudState<T>
    data class Error(val message: String) : CloudState<Nothing>
}

sealed interface AiAssistantState {
    data object Idle : AiAssistantState
    data object Analyzing : AiAssistantState
    data class Clarification(val question: String, val plan: AiAnimationPlan) : AiAssistantState
    data class Preview(val plan: AiAnimationPlan) : AiAssistantState
    data class Error(val message: String) : AiAssistantState
}

data class StudioEditorState(
    val activeProjectId: String? = null,
    val projectTitle: String = "Untitled Animation",
    val scene: AnimationScene = AnimationScene(),
    val currentFrameIndex: Int = 0,
    val activeLayerIndex: Int = 0,
    val selectedTool: DrawTool = DrawTool.BRUSH,
    val selectedColorArgb: Long = 0xFF1E293B,
    val strokeWidthNorm: Float = 0.0085f,
    val eraserWidthNorm: Float = 0.028f,
    val eraseAllLayers: Boolean = true,
    val onionSkinEnabled: Boolean = true,
    val onionSkinOpacity: Float = 0.30f,
    val zoom: Float = 1f,
    val isPlaying: Boolean = false,
    val selectedAssetInstanceId: String? = null,
    val hasUnsavedChanges: Boolean = false,
    val isSaving: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val statusMessage: String? = null
)

class FrameFlowViewModel(
    private val repository: FrameFlowRepository,
    val currentUserId: String,
    private val userDisplayName: String,
    private val userPhotoUrl: String?
) : ViewModel() {

    private val aiService = AiAnimationService()
    private val undoStack = ArrayDeque<AnimationScene>()
    private val redoStack = ArrayDeque<AnimationScene>()
    private var playbackJob: Job? = null
    private var lastAiPlan: AiAnimationPlan? = null

    private val _studio = MutableStateFlow(StudioEditorState())
    val studio: StateFlow<StudioEditorState> = _studio.asStateFlow()

    private val _aiState = MutableStateFlow<AiAssistantState>(AiAssistantState.Idle)
    val aiState: StateFlow<AiAssistantState> = _aiState.asStateFlow()

    private val _assetBitmaps = MutableStateFlow<Map<String, Bitmap?>>(emptyMap())
    val assetBitmaps: StateFlow<Map<String, Bitmap?>> = _assetBitmaps.asStateFlow()

    private val _likedShowcaseIds = MutableStateFlow<Set<String>>(emptySet())
    val likedShowcaseIds: StateFlow<Set<String>> = _likedShowcaseIds.asStateFlow()

    private val _builtInFavIds = MutableStateFlow<Set<String>>(emptySet())
    val builtInFavIds: StateFlow<Set<String>> = _builtInFavIds.asStateFlow()

    private val _builtInRecentMillis = MutableStateFlow<Map<String, Long>>(emptyMap())
    val builtInRecentMillis: StateFlow<Map<String, Long>> = _builtInRecentMillis.asStateFlow()

    private val _favoritePromptIds = MutableStateFlow<Set<String>>(emptySet())
    val favoritePromptIds: StateFlow<Set<String>> = _favoritePromptIds.asStateFlow()

    private val _pendingAiPrompt = MutableStateFlow<PromptTemplate?>(null)
    val pendingAiPrompt: StateFlow<PromptTemplate?> = _pendingAiPrompt.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    val profileState: StateFlow<CloudState<UserProfile?>> = repository.observeProfile(currentUserId)
        .map<UserProfile?, CloudState<UserProfile?>> { CloudState.Success(it) }
        .catch { err -> emitCloudError(err, "profile") }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), CloudState.Loading)

    val projectsState: StateFlow<CloudState<List<AnimationProject>>> = repository.observeProjects(currentUserId)
        .map<List<AnimationProject>, CloudState<List<AnimationProject>>> { CloudState.Success(it) }
        .catch { err -> emitCloudError(err, "projects") }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), CloudState.Loading)

    val assetsState: StateFlow<CloudState<List<UserAssetRecord>>> = repository.observeAssets(currentUserId)
        .map<List<UserAssetRecord>, CloudState<List<UserAssetRecord>>> { records ->
            // Warm bitmap cache safely
            val updated = _assetBitmaps.value.toMutableMap()
            records.forEach { rec ->
                if (!updated.containsKey(rec.id) && rec.imageBase64.isNotBlank()) {
                    updated[rec.id] = SceneRenderer.decodeBase64Bitmap(rec.imageBase64)
                }
            }
            _assetBitmaps.value = updated
            CloudState.Success(records)
        }
        .flowOn(Dispatchers.Default)
        .catch { err -> emitCloudError(err, "assets") }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), CloudState.Loading)

    val notificationsState: StateFlow<CloudState<List<UserNotification>>> = repository.observeNotifications(currentUserId)
        .map<List<UserNotification>, CloudState<List<UserNotification>>> { CloudState.Success(it) }
        .catch { err -> emitCloudError(err, "notifications") }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), CloudState.Loading)

    val showcasesState: StateFlow<CloudState<List<PublicShowcase>>> = repository.observeShowcases(currentUserId)
        .map<List<PublicShowcase>, CloudState<List<PublicShowcase>>> { CloudState.Success(it) }
        .catch { err -> emitCloudError(err, "showcases") }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), CloudState.Loading)

    val allVersionsState: StateFlow<List<ProjectVersionRecord>> = repository.observeAllVersions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(currentUserId, userDisplayName, userPhotoUrl)
                .onFailure { Log.w(TAG, "Profile init warning: ${it.message}") }
        }
    }

    private suspend fun <T> kotlinx.coroutines.flow.FlowCollector<CloudState<T>>.emitCloudError(
        error: Throwable,
        label: String
    ) {
        if (error is CancellationException) throw error
        Log.w(TAG, "Error observing $label", error)
        emit(CloudState.Error(friendlyStorageMessage(error)))
    }

    private fun friendlyStorageMessage(error: Throwable): String {
        return error.message?.takeIf { it.isNotBlank() } ?: "Could not save changes on this device."
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun showMessage(msg: String) {
        _toastMessage.value = msg
    }

    fun togglePromptFavorite(promptId: String) {
        _favoritePromptIds.update { set ->
            if (promptId in set) set - promptId else set + promptId
        }
    }

    fun queuePromptForAi(template: PromptTemplate) {
        _pendingAiPrompt.value = template
    }

    fun consumePendingAiPrompt() {
        _pendingAiPrompt.value = null
    }

    private fun showToast(msg: String) {
        _toastMessage.value = msg
    }

    // --- HISTORY HELPERS ---

    private fun pushUndo() {
        if (undoStack.size >= MAX_HISTORY) undoStack.removeFirst()
        undoStack.addLast(_studio.value.scene)
        redoStack.clear()
    }

    private fun updateSceneWithUndo(transform: (AnimationScene) -> AnimationScene) {
        pushUndo()
        _studio.update { state ->
            val next = transform(state.scene)
            val frameIdx = state.currentFrameIndex.coerceIn(0, next.frames.lastIndex)
            val layerIdx = state.activeLayerIndex.coerceIn(0, next.frames[frameIdx].layers.lastIndex)
            state.copy(
                scene = next,
                currentFrameIndex = frameIdx,
                activeLayerIndex = layerIdx,
                hasUnsavedChanges = true,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
    }

    fun undo() {
        val prev = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(_studio.value.scene)
        _studio.update { s ->
            val fi = s.currentFrameIndex.coerceIn(0, prev.frames.lastIndex)
            val li = s.activeLayerIndex.coerceIn(0, prev.frames[fi].layers.lastIndex)
            s.copy(
                scene = prev,
                currentFrameIndex = fi,
                activeLayerIndex = li,
                hasUnsavedChanges = true,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(_studio.value.scene)
        _studio.update { s ->
            val fi = s.currentFrameIndex.coerceIn(0, next.frames.lastIndex)
            val li = s.activeLayerIndex.coerceIn(0, next.frames[fi].layers.lastIndex)
            s.copy(
                scene = next,
                currentFrameIndex = fi,
                activeLayerIndex = li,
                hasUnsavedChanges = true,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
    }

    // --- STUDIO TOOLING ---

    fun selectTool(tool: DrawTool) {
        _studio.update { it.copy(selectedTool = tool, selectedAssetInstanceId = null) }
    }

    fun selectColor(colorArgb: Long) {
        _studio.update { it.copy(selectedColorArgb = colorArgb) }
    }

    fun setStrokeWidth(widthNorm: Float) {
        _studio.update { it.copy(strokeWidthNorm = widthNorm.coerceIn(0.002f, 0.080f)) }
    }

    fun setEraserWidth(widthNorm: Float) {
        _studio.update { it.copy(eraserWidthNorm = widthNorm.coerceIn(0.006f, 0.100f)) }
    }

    fun setEraseAllLayers(allLayers: Boolean) {
        _studio.update { it.copy(eraseAllLayers = allLayers) }
    }

    fun eraseAlongPath(path: List<StrokePoint>, canvasAspect: Float) {
        if (path.isEmpty()) return
        val s = _studio.value
        val frame = s.scene.frames.getOrNull(s.currentFrameIndex) ?: return
        val (updatedFrame, didChange) = VectorEraserEngine.eraseFromFrame(
            frame = frame,
            eraserPath = path,
            eraserWidthNorm = s.eraserWidthNorm,
            canvasAspect = canvasAspect,
            activeLayerIndex = s.activeLayerIndex,
            smartAllUnlockedLayers = s.eraseAllLayers
        )
        if (!didChange) {
            if (!s.eraseAllLayers && (frame.layers.getOrNull(s.activeLayerIndex)?.locked == true)) {
                showToast("Layer is locked — unlock it to erase")
            }
            return
        }
        updateSceneWithUndo { scene ->
            scene.copy(
                frames = scene.frames.mapIndexed { fi, f ->
                    if (fi == s.currentFrameIndex) updatedFrame else f
                }
            )
        }
    }

    fun toggleOnionSkin() {
        _studio.update { it.copy(onionSkinEnabled = !it.onionSkinEnabled) }
    }

    fun setOnionSkinOpacity(alpha: Float) {
        _studio.update { it.copy(onionSkinOpacity = alpha.coerceIn(0.05f, 0.8f)) }
    }

    fun setZoom(zoom: Float) {
        _studio.update { it.copy(zoom = zoom.coerceIn(0.5f, 5.0f)) }
    }

    fun setFps(fps: Int) {
        val clamped = fps.coerceIn(1, 60)
        _studio.update { it.copy(scene = it.scene.copy(fps = clamped), hasUnsavedChanges = true) }
    }

    fun setCanvasBackground(colorArgb: Long) {
        updateSceneWithUndo { it.copy(backgroundColorArgb = colorArgb) }
    }

    fun resizeCanvas(preset: CanvasPreset) {
        updateSceneWithUndo { it.copy(canvasWidth = preset.width, canvasHeight = preset.height) }
        showToast("Canvas resized to ${preset.label}")
    }

    fun resizeCanvasCustom(width: Int, height: Int) {
        updateSceneWithUndo {
            it.copy(canvasWidth = width.coerceIn(256, 4096), canvasHeight = height.coerceIn(256, 4096))
        }
        showToast("Canvas resized to ${width}×${height}")
    }

    fun commitStroke(stroke: VectorStroke) {
        if (stroke.points.isEmpty()) return
        val s = _studio.value
        val frame = s.scene.frames.getOrNull(s.currentFrameIndex) ?: return
        val layer = frame.layers.getOrNull(s.activeLayerIndex) ?: return
        if (layer.locked) {
            showToast("Layer \"${layer.name}\" is locked")
            return
        }
        updateSceneWithUndo { scene ->
            scene.copy(
                frames = scene.frames.mapIndexed { fi, f ->
                    if (fi != s.currentFrameIndex) f
                    else f.copy(
                        layers = f.layers.mapIndexed { li, l ->
                            if (li != s.activeLayerIndex) l
                            else l.copy(strokes = l.strokes + stroke)
                        }
                    )
                }
            )
        }
    }

    fun clearActiveLayer() {
        val s = _studio.value
        val frame = s.scene.frames.getOrNull(s.currentFrameIndex) ?: return
        val layer = frame.layers.getOrNull(s.activeLayerIndex) ?: return
        if (layer.locked) {
            showToast("Unlock layer first")
            return
        }
        updateSceneWithUndo { scene ->
            scene.copy(
                frames = scene.frames.mapIndexed { fi, f ->
                    if (fi != s.currentFrameIndex) f
                    else f.copy(
                        layers = f.layers.mapIndexed { li, l ->
                            if (li != s.activeLayerIndex) l
                            else l.copy(strokes = emptyList(), assets = emptyList())
                        }
                    )
                }
            )
        }
    }

    // --- LAYER MANAGEMENT ---

    fun selectLayer(index: Int) {
        _studio.update { s ->
            val f = s.scene.frames[s.currentFrameIndex.coerceIn(0, s.scene.frames.lastIndex)]
            s.copy(activeLayerIndex = index.coerceIn(0, f.layers.lastIndex), selectedAssetInstanceId = null)
        }
    }

    fun addLayer() {
        val s = _studio.value
        val currentCount = s.scene.frames[s.currentFrameIndex].layers.size
        if (currentCount >= 16) {
            showToast("Maximum 16 layers supported")
            return
        }
        updateSceneWithUndo { scene ->
            scene.copy(
                frames = scene.frames.mapIndexed { fi, f ->
                    if (fi != s.currentFrameIndex) f
                    else f.copy(layers = f.layers + AnimationLayer(name = "Layer ${f.layers.size + 1}"))
                }
            )
        }
        _studio.update { it.copy(activeLayerIndex = it.scene.frames[it.currentFrameIndex].layers.lastIndex) }
    }

    fun deleteLayer(index: Int) {
        val s = _studio.value
        val frame = s.scene.frames[s.currentFrameIndex]
        if (frame.layers.size <= 1) {
            showToast("At least one layer is required")
            return
        }
        updateSceneWithUndo { scene ->
            scene.copy(
                frames = scene.frames.mapIndexed { fi, f ->
                    if (fi != s.currentFrameIndex) f
                    else f.copy(layers = f.layers.filterIndexed { li, _ -> li != index })
                }
            )
        }
    }

    fun toggleLayerVisibility(index: Int) {
        updateSceneWithUndo { scene ->
            val fi = _studio.value.currentFrameIndex
            scene.copy(
                frames = scene.frames.mapIndexed { i, f ->
                    if (i != fi) f
                    else f.copy(layers = f.layers.mapIndexed { li, l ->
                        if (li != index) l else l.copy(visible = !l.visible)
                    })
                }
            )
        }
    }

    fun toggleLayerLock(index: Int) {
        updateSceneWithUndo { scene ->
            val fi = _studio.value.currentFrameIndex
            scene.copy(
                frames = scene.frames.mapIndexed { i, f ->
                    if (i != fi) f
                    else f.copy(layers = f.layers.mapIndexed { li, l ->
                        if (li != index) l else l.copy(locked = !l.locked)
                    })
                }
            )
        }
    }

    fun setLayerOpacity(index: Int, opacity: Float) {
        val fi = _studio.value.currentFrameIndex
        _studio.update { s ->
            s.copy(
                hasUnsavedChanges = true,
                scene = s.scene.copy(
                    frames = s.scene.frames.mapIndexed { i, f ->
                        if (i != fi) f
                        else f.copy(layers = f.layers.mapIndexed { li, l ->
                            if (li != index) l else l.copy(opacity = opacity.coerceIn(0f, 1f))
                        })
                    }
                )
            )
        }
    }

    fun moveLayer(fromIndex: Int, delta: Int) {
        val fi = _studio.value.currentFrameIndex
        val layers = _studio.value.scene.frames[fi].layers
        val toIndex = (fromIndex + delta).coerceIn(0, layers.lastIndex)
        if (fromIndex == toIndex) return
        updateSceneWithUndo { scene ->
            scene.copy(
                frames = scene.frames.mapIndexed { i, f ->
                    if (i != fi) f
                    else {
                        val mutable = f.layers.toMutableList()
                        val item = mutable.removeAt(fromIndex)
                        mutable.add(toIndex, item)
                        f.copy(layers = mutable)
                    }
                }
            )
        }
        _studio.update { it.copy(activeLayerIndex = toIndex) }
    }

    // --- TIMELINE & PLAYBACK ---

    fun selectFrame(index: Int) {
        _studio.update { s ->
            val fi = index.coerceIn(0, s.scene.frames.lastIndex)
            val li = s.activeLayerIndex.coerceIn(0, s.scene.frames[fi].layers.lastIndex)
            s.copy(currentFrameIndex = fi, activeLayerIndex = li, selectedAssetInstanceId = null)
        }
    }

    fun stepFrame(delta: Int) {
        val s = _studio.value
        val next = (s.currentFrameIndex + delta).coerceIn(0, s.scene.frames.lastIndex)
        selectFrame(next)
    }

    fun addBlankFrame() {
        val insertAt = _studio.value.currentFrameIndex + 1
        val layerCount = _studio.value.scene.frames[_studio.value.currentFrameIndex].layers.size
        val newFrame = AnimationFrame(
            layers = (0 until layerCount).map { i -> AnimationLayer(name = "Layer ${i + 1}") }
        )
        updateSceneWithUndo { scene ->
            val mutable = scene.frames.toMutableList()
            mutable.add(insertAt.coerceAtMost(mutable.size), newFrame)
            scene.copy(frames = mutable)
        }
        selectFrame(insertAt)
    }

    fun duplicateCurrentFrame() {
        val fi = _studio.value.currentFrameIndex
        val copy = _studio.value.scene.deepCopyFrameWithNewIds(fi)
        updateSceneWithUndo { scene ->
            val mutable = scene.frames.toMutableList()
            mutable.add(fi + 1, copy)
            scene.copy(frames = mutable)
        }
        selectFrame(fi + 1)
    }

    fun deleteCurrentFrame() {
        val s = _studio.value
        if (s.scene.frames.size <= 1) {
            showToast("At least one frame is required")
            return
        }
        val fi = s.currentFrameIndex
        updateSceneWithUndo { scene ->
            scene.copy(frames = scene.frames.filterIndexed { i, _ -> i != fi })
        }
    }

    fun reorderFrame(fromIndex: Int, toIndex: Int) {
        updateSceneWithUndo { scene -> AnimationEngine.reorderFrame(scene, fromIndex, toIndex) }
        selectFrame(toIndex)
    }

    fun reverseTimeline() {
        if (_studio.value.scene.frames.size <= 1) return
        updateSceneWithUndo { scene -> AnimationEngine.reverseFrames(scene) }
        showToast("Timeline reversed")
    }

    fun setFrameDuration(frameIndex: Int, multiplier: Int) {
        updateSceneWithUndo { scene -> AnimationEngine.setFrameDuration(scene, frameIndex, multiplier) }
    }

    fun togglePlayback() {
        if (_studio.value.isPlaying) {
            stopPlayback()
        } else {
            startPlayback()
        }
    }

    fun startPlayback() {
        val s = _studio.value
        val hasEffects = s.scene.effects.any { it.enabled }
        if (s.scene.frames.size <= 1 && !hasEffects) {
            showToast("Add more frames, import an animation preset, or tap AI to animate!")
            return
        }
        playbackJob?.cancel()
        _studio.update { it.copy(isPlaying = true, selectedAssetInstanceId = null) }
        playbackJob = viewModelScope.launch {
            var nextDeadlineNs = System.nanoTime()
            while (_studio.value.isPlaying) {
                val cur = _studio.value
                val fps = cur.scene.fps.coerceIn(1, 60)
                val frame = cur.scene.frames.getOrNull(cur.currentFrameIndex)
                val mult = frame?.durationMultiplier?.coerceIn(1, 10) ?: 1
                val stepNs = (1_000_000_000L / fps) * mult
                nextDeadlineNs += stepNs
                val waitMs = ((nextDeadlineNs - System.nanoTime()) / 1_000_000L).coerceAtLeast(16L)
                delay(waitMs)
                if (System.nanoTime() - nextDeadlineNs > 250_000_000L) {
                    nextDeadlineNs = System.nanoTime()
                }
                _studio.update { st ->
                    if (st.scene.frames.size <= 1) st
                    else {
                        val next = (st.currentFrameIndex + 1) % st.scene.frames.size
                        st.copy(currentFrameIndex = next)
                    }
                }
            }
        }
    }

    fun restartPlaybackFromStart() {
        selectFrame(0)
        startPlayback()
    }

    fun stopPlayback() {
        playbackJob?.cancel()
        playbackJob = null
        _studio.update { it.copy(isPlaying = false) }
    }

    // --- ASSET LIBRARY & STUDIO PLACEMENT ---

    fun addAssetToCurrentFrame(asset: LibraryAssetItem) {
        val s = _studio.value
        val frame = s.scene.frames[s.currentFrameIndex]
        val layer = frame.layers[s.activeLayerIndex]
        if (layer.locked) {
            showToast("Unlock layer \"${layer.name}\" to insert assets")
            return
        }
        val maxZ = layer.assets.maxOfOrNull { it.zOrder } ?: -1
        val newInstance = AssetInstance(
            id = UUID.randomUUID().toString().take(8),
            assetId = asset.id,
            name = asset.name,
            isBuiltIn = asset.isBuiltIn,
            x = 0.5f,
            y = 0.5f,
            scale = if (asset.category == "Backgrounds") 0.92f else 0.42f,
            scaleX = 1f,
            scaleY = 1f,
            rotationDeg = 0f,
            opacity = 1f,
            zOrder = maxZ + 1,
            visible = true,
            locked = false,
            imageBase64 = asset.imageBase64
        )
        if (!asset.isBuiltIn && !asset.imageBase64.isNullOrBlank()) {
            val cache = _assetBitmaps.value.toMutableMap()
            if (!cache.containsKey(asset.id)) {
                cache[asset.id] = SceneRenderer.decodeBase64Bitmap(asset.imageBase64)
                _assetBitmaps.value = cache
            }
        }
        updateSceneWithUndo { scene ->
            scene.copy(
                frames = scene.frames.mapIndexed { fi, f ->
                    if (fi != s.currentFrameIndex) f
                    else f.copy(
                        layers = f.layers.mapIndexed { li, l ->
                            if (li != s.activeLayerIndex) l
                            else l.copy(assets = l.assets + newInstance)
                        }
                    )
                }
            )
        }
        _studio.update { it.copy(selectedAssetInstanceId = newInstance.id) }
        showToast("Added \"${asset.name}\" to canvas")

        // Record recently used
        if (asset.isBuiltIn) {
            _builtInRecentMillis.update { it + (asset.id to System.currentTimeMillis()) }
        } else {
            viewModelScope.launch { repository.markAssetUsed(currentUserId, asset.id) }
        }
    }

    fun selectAssetInstance(instanceId: String?) {
        _studio.update { it.copy(selectedAssetInstanceId = instanceId) }
    }

    fun updateSelectedAssetInstance(transform: (AssetInstance) -> AssetInstance) {
        val s = _studio.value
        val targetId = s.selectedAssetInstanceId ?: return
        _studio.update { st ->
            st.copy(
                hasUnsavedChanges = true,
                scene = st.scene.copy(
                    frames = st.scene.frames.mapIndexed { fi, f ->
                        if (fi != st.currentFrameIndex) f
                        else f.copy(
                            layers = f.layers.map { l ->
                                l.copy(assets = l.assets.map { if (it.id == targetId) transform(it) else it })
                            }
                        )
                    }
                )
            )
        }
    }

    fun removeSelectedAssetInstance() {
        val targetId = _studio.value.selectedAssetInstanceId ?: return
        updateSceneWithUndo { scene ->
            scene.copy(
                frames = scene.frames.mapIndexed { fi, f ->
                    if (fi != _studio.value.currentFrameIndex) f
                    else f.copy(
                        layers = f.layers.map { l ->
                            l.copy(assets = l.assets.filterNot { it.id == targetId })
                        }
                    )
                }
            )
        }
        _studio.update { it.copy(selectedAssetInstanceId = null) }
        showToast("Removed from scene (library file kept)")
    }

    fun importPresetIntoProject(asset: LibraryAssetItem, replaceExisting: Boolean = false) {
        if (!asset.isAnimatedPreset) {
            addAssetToCurrentFrame(asset)
            return
        }
        val presetScene = asset.buildPresetScene()
        val presetFrames = presetScene.frames
        if (presetFrames.isEmpty()) return
        updateSceneWithUndo { scene ->
            val nextRigList = if (scene.characters.isEmpty()) presetScene.characters else scene.characters
            if (replaceExisting) {
                scene.copy(
                    fps = presetScene.fps,
                    backgroundColorArgb = presetScene.backgroundColorArgb,
                    frames = presetFrames,
                    characters = nextRigList,
                    effects = presetScene.effects
                )
            } else {
                val insertAt = (_studio.value.currentFrameIndex + 1).coerceAtMost(scene.frames.size)
                val mutable = scene.frames.toMutableList()
                mutable.addAll(insertAt, presetFrames)
                scene.copy(
                    frames = mutable,
                    characters = nextRigList
                )
            }
        }
        selectFrame(if (replaceExisting) 0 else (_studio.value.currentFrameIndex + 1).coerceAtMost(_studio.value.scene.frames.lastIndex))
        if (asset.isBuiltIn) {
            _builtInRecentMillis.update { it + (asset.id to System.currentTimeMillis()) }
        }
        showToast("Imported ${presetFrames.size}-frame preset \"${asset.name}\" (editable)")
    }

    fun selectAssetAtPoint(normX: Float, normY: Float, canvasAspect: Float): Boolean {
        val s = _studio.value
        val frame = s.scene.frames.getOrNull(s.currentFrameIndex) ?: return false
        val hit = findAssetInstanceAtPoint(frame, normX, normY, canvasAspect)
        _studio.update { it.copy(selectedAssetInstanceId = hit?.id) }
        return hit != null
    }

    fun duplicateSelectedAssetInstance() {
        val s = _studio.value
        val targetId = s.selectedAssetInstanceId ?: return
        var newId: String? = null
        updateSceneWithUndo { scene ->
            scene.copy(
                frames = scene.frames.mapIndexed { fi, f ->
                    if (fi != s.currentFrameIndex) f
                    else f.copy(
                        layers = f.layers.map { l ->
                            val found = l.assets.firstOrNull { it.id == targetId }
                            if (found == null) l
                            else {
                                val nextZ = (l.assets.maxOfOrNull { it.zOrder } ?: 0) + 1
                                val copy = found.copy(
                                    id = UUID.randomUUID().toString().take(8),
                                    x = (found.x + 0.04f).coerceIn(0f, 1f),
                                    y = (found.y + 0.04f).coerceIn(0f, 1f),
                                    zOrder = nextZ
                                )
                                newId = copy.id
                                l.copy(assets = l.assets + copy)
                            }
                        }
                    )
                }
            )
        }
        if (newId != null) {
            _studio.update { it.copy(selectedAssetInstanceId = newId) }
            showToast("Duplicated asset instance")
        }
    }

    fun reorderSelectedAsset(mode: String) {
        val s = _studio.value
        val targetId = s.selectedAssetInstanceId ?: return
        updateSceneWithUndo { scene ->
            scene.copy(
                frames = scene.frames.mapIndexed { fi, f ->
                    if (fi != s.currentFrameIndex) f
                    else f.copy(
                        layers = f.layers.map { l ->
                            val sorted = l.assets.sortedBy { it.zOrder }.toMutableList()
                            val idx = sorted.indexOfFirst { it.id == targetId }
                            if (idx == -1) l
                            else {
                                val item = sorted.removeAt(idx)
                                val nextIdx = when (mode) {
                                    "FRONT" -> sorted.size
                                    "BACK" -> 0
                                    "FORWARD" -> (idx + 1).coerceAtMost(sorted.size)
                                    "BACKWARD" -> (idx - 1).coerceAtLeast(0)
                                    else -> idx
                                }
                                sorted.add(nextIdx, item)
                                l.copy(assets = sorted.mapIndexed { i, a -> a.copy(zOrder = i) })
                            }
                        }
                    )
                }
            )
        }
    }

    fun moveSelectedAssetToLayer(delta: Int) {
        val s = _studio.value
        val targetId = s.selectedAssetInstanceId ?: return
        val frame = s.scene.frames.getOrNull(s.currentFrameIndex) ?: return
        val fromLayerIdx = frame.layers.indexOfFirst { l -> l.assets.any { it.id == targetId } }
        if (fromLayerIdx == -1) return
        val toLayerIdx = (fromLayerIdx + delta).coerceIn(0, frame.layers.lastIndex)
        if (toLayerIdx == fromLayerIdx) return
        val inst = frame.layers[fromLayerIdx].assets.first { it.id == targetId }
        updateSceneWithUndo { scene ->
            scene.copy(
                frames = scene.frames.mapIndexed { fi, f ->
                    if (fi != s.currentFrameIndex) f
                    else f.copy(
                        layers = f.layers.mapIndexed { li, l ->
                            when (li) {
                                fromLayerIdx -> l.copy(assets = l.assets.filterNot { it.id == targetId })
                                toLayerIdx -> {
                                    val nextZ = (l.assets.maxOfOrNull { it.zOrder } ?: -1) + 1
                                    l.copy(assets = l.assets + inst.copy(zOrder = nextZ))
                                }
                                else -> l
                            }
                        }
                    )
                }
            )
        }
        _studio.update { it.copy(activeLayerIndex = toLayerIdx) }
    }

    // --- CHARACTER RIG & CREATE PART ENGINE ---

    fun ensureDefaultRig() {
        val s = _studio.value
        if (s.scene.characters.isNotEmpty()) return
        val rig = CharacterRig(id = "rig_${UUID.randomUUID().toString().take(8)}", name = "Custom Character")
        updateSceneWithUndo { it.copy(characters = listOf(rig)) }
        showToast("Character rig initialized")
    }

    private fun updateActiveRig(transform: (CharacterRig) -> CharacterRig) {
        updateSceneWithUndo { scene ->
            val current = scene.characters.firstOrNull()
                ?: CharacterRig(id = "rig_${UUID.randomUUID().toString().take(8)}", name = "Custom Character")
            val updated = transform(current)
            val rest = if (scene.characters.isEmpty()) emptyList() else scene.characters.drop(1)
            scene.copy(characters = listOf(updated) + rest)
        }
    }

    fun createRigPart(name: String, strokeIds: List<String>, parentPartId: String?) {
        val s = _studio.value
        val frame = s.scene.frames.getOrNull(s.currentFrameIndex) ?: return
        val layer = frame.layers.getOrNull(s.activeLayerIndex) ?: return
        runCatching {
            updateActiveRig { rig ->
                CharacterRigEngine.createPartFromSelection(
                    rig = rig,
                    name = name,
                    strokes = layer.strokes,
                    selectedStrokeIds = strokeIds,
                    parentPartId = parentPartId,
                    layerIndex = s.activeLayerIndex
                )
            }
            showToast("Created part \"$name\"")
        }.onFailure { showToast(it.message ?: "Could not create part") }
    }

    fun renameRigPart(partId: String, newName: String) {
        runCatching {
            updateActiveRig { CharacterRigEngine.renamePart(it, partId, newName) }
        }.onFailure { showToast(it.message ?: "Could not rename part") }
    }

    fun duplicateRigPart(partId: String) {
        updateActiveRig { CharacterRigEngine.duplicatePart(it, partId) }
        showToast("Duplicated rig part")
    }

    fun deleteRigPart(partId: String) {
        updateActiveRig { CharacterRigEngine.deletePartSafely(it, partId) }
        showToast("Part removed (children safely re-parented)")
    }

    fun reattachRigPart(partId: String, newParentId: String?) {
        updateActiveRig { CharacterRigEngine.reattachPart(it, partId, newParentId) }
    }

    fun updateRigPartPivot(partId: String, pivotX: Float, pivotY: Float) {
        _studio.update { st ->
            val current = st.scene.characters.firstOrNull() ?: return@update st
            val updated = CharacterRigEngine.updatePivot(current, partId, pivotX, pivotY)
            st.copy(
                hasUnsavedChanges = true,
                scene = st.scene.copy(characters = listOf(updated) + st.scene.characters.drop(1))
            )
        }
    }

    fun toggleRigPartVisibility(partId: String) {
        updateActiveRig { CharacterRigEngine.toggleVisibility(it, partId) }
    }

    fun toggleRigPartLock(partId: String) {
        updateActiveRig { CharacterRigEngine.toggleLock(it, partId) }
    }

    fun saveCurrentRigPose(poseName: String) {
        updateActiveRig { rig ->
            val currentTransforms = rig.parts.associate { it.id to it.localTransform }
            CharacterRigEngine.savePose(rig, poseName, currentTransforms)
        }
        showToast("Saved pose \"$poseName\"")
    }

    fun applyRigPoseToCurrentFrame(poseName: String) {
        val s = _studio.value
        val rig = s.scene.characters.firstOrNull() ?: return
        val pose = rig.poses.firstOrNull { it.name == poseName } ?: return
        val frame = s.scene.frames.getOrNull(s.currentFrameIndex) ?: return
        val transformed = CharacterRigEngine.applyPoseToFrame(frame, rig, pose.partTransforms, newIds = false)
        updateSceneWithUndo { scene ->
            scene.copy(
                frames = scene.frames.mapIndexed { idx, f -> if (idx == s.currentFrameIndex) transformed else f }
            )
        }
        showToast("Applied pose \"$poseName\"")
    }

    // --- EFFECTS ENGINE ---

    fun addEffect(type: EffectType) {
        val maxIdx = (_studio.value.scene.frames.lastIndex).coerceAtLeast(0)
        val fx = AppliedEffect(
            type = type,
            targetId = "scene",
            startFrame = 0,
            endFrame = maxIdx,
            intensity = 0.65f,
            opacity = 1f,
            enabled = true
        )
        updateSceneWithUndo { it.copy(effects = it.effects + fx) }
        showToast("Added ${type.label} effect")
    }

    fun toggleEffect(effectId: String) {
        updateSceneWithUndo { scene ->
            scene.copy(effects = scene.effects.map { if (it.id == effectId) it.copy(enabled = !it.enabled) else it })
        }
    }

    fun updateEffect(updated: AppliedEffect) {
        _studio.update { st ->
            st.copy(
                hasUnsavedChanges = true,
                scene = st.scene.copy(effects = st.scene.effects.map { if (it.id == updated.id) updated else it })
            )
        }
    }

    fun deleteEffect(effectId: String) {
        updateSceneWithUndo { scene ->
            scene.copy(effects = scene.effects.filterNot { it.id == effectId })
        }
    }

    // --- VERSION HISTORY ---

    fun saveManualSnapshot(label: String) {
        val s = _studio.value
        val pid = s.activeProjectId
        if (pid == null) {
            saveCurrentProject()
            showToast("Save project first to enable version snapshots")
            return
        }
        viewModelScope.launch {
            repository.saveVersion(pid, label.ifBlank { "Manual snapshot" }, s.scene)
                .onSuccess { showToast("Saved snapshot \"${it.label}\"") }
                .onFailure { showToast(friendlyStorageMessage(it)) }
        }
    }

    fun restoreProjectVersion(version: ProjectVersionRecord) {
        val decoded = SceneSerializer.decode(version.sceneJson)
        updateSceneWithUndo { decoded }
        selectFrame(0)
        showToast("Restored version \"${version.label}\"")
    }

    fun deleteProjectVersion(versionId: String) {
        viewModelScope.launch { repository.deleteVersion(versionId) }
    }

    fun toggleAssetFavorite(asset: LibraryAssetItem) {
        if (asset.isBuiltIn) {
            _builtInFavIds.update { set ->
                if (asset.id in set) set - asset.id else set + asset.id
            }
        } else {
            viewModelScope.launch {
                repository.toggleAssetFavorite(currentUserId, asset.id, !asset.isFavorite)
                    .onFailure { showToast(friendlyStorageMessage(it)) }
            }
        }
    }

    fun importImageIntoStudio(
        context: Context,
        uri: Uri,
        name: String = "Imported Image",
        onComplete: (Boolean, String?) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            val compressed = SceneRenderer.compressUriToBase64(context, uri)
            compressed.fold(
                onSuccess = { (b64, fileType) ->
                    val displayName = name.ifBlank { "Imported Image" }
                    repository.addAsset(
                        userId = currentUserId,
                        name = displayName,
                        category = "Imported",
                        fileType = fileType,
                        keywords = "imported, photo, custom",
                        imageBase64 = b64
                    ).fold(
                        onSuccess = { assetId ->
                            val decoded = SceneRenderer.decodeBase64Bitmap(b64)
                            if (decoded != null) {
                                _assetBitmaps.update { it + (assetId to decoded) }
                            }
                            val libItem = LibraryAssetItem(
                                id = assetId,
                                name = displayName,
                                category = "Imported",
                                fileType = fileType,
                                keywords = listOf("imported", "custom"),
                                isBuiltIn = false,
                                imageBase64 = b64
                            )
                            addAssetToCurrentFrame(libItem)
                            showToast("Imported \"$displayName\" onto frame & saved to Library")
                            onComplete(true, null)
                        },
                        onFailure = {
                            val msg = friendlyStorageMessage(it)
                            showToast(msg)
                            onComplete(false, msg)
                        }
                    )
                },
                onFailure = {
                    val msg = it.message ?: "Failed to process selected image."
                    showToast(msg)
                    onComplete(false, msg)
                }
            )
        }
    }

    fun uploadImageAsset(
        context: Context,
        uri: Uri,
        name: String,
        category: String,
        keywords: String,
        onComplete: (Boolean, String?) -> Unit
    ) {
        viewModelScope.launch {
            val compressed = SceneRenderer.compressUriToBase64(context, uri)
            compressed.fold(
                onSuccess = { (b64, fileType) ->
                    repository.addAsset(
                        userId = currentUserId,
                        name = name,
                        category = category,
                        fileType = fileType,
                        keywords = keywords,
                        imageBase64 = b64
                    ).fold(
                        onSuccess = {
                            showToast("Uploaded \"$name\"")
                            onComplete(true, null)
                        },
                        onFailure = {
                            val msg = friendlyStorageMessage(it)
                            showToast(msg)
                            onComplete(false, msg)
                        }
                    )
                },
                onFailure = {
                    val msg = it.message ?: "Failed to process selected image."
                    showToast(msg)
                    onComplete(false, msg)
                }
            )
        }
    }

    fun renameUserAsset(assetId: String, newName: String) {
        viewModelScope.launch {
            repository.renameAsset(currentUserId, assetId, newName)
                .onSuccess { showToast("Asset renamed") }
                .onFailure { showToast(friendlyStorageMessage(it)) }
        }
    }

    fun deleteUserAsset(assetId: String) {
        viewModelScope.launch {
            repository.deleteAsset(currentUserId, assetId)
                .onSuccess { showToast("Asset deleted from library") }
                .onFailure { showToast(friendlyStorageMessage(it)) }
        }
    }

    // --- PROJECT MANAGEMENT ---

    fun openProjectInStudio(project: AnimationProject) {
        stopPlayback()
        undoStack.clear()
        redoStack.clear()
        val decoded = SceneSerializer.decode(project.sceneJson)
        _studio.value = StudioEditorState(
            activeProjectId = project.id,
            projectTitle = project.title,
            scene = decoded,
            currentFrameIndex = 0,
            activeLayerIndex = (decoded.frames.firstOrNull()?.layers?.lastIndex ?: 0),
            hasUnsavedChanges = false
        )
        _aiState.value = AiAssistantState.Idle
        lastAiPlan = null
    }

    fun openSceneInStudio(title: String, scene: AnimationScene) {
        stopPlayback()
        undoStack.clear()
        redoStack.clear()
        _studio.value = StudioEditorState(
            activeProjectId = null,
            projectTitle = title.ifBlank { "Explore Scene" },
            scene = scene,
            currentFrameIndex = 0,
            activeLayerIndex = (scene.frames.firstOrNull()?.layers?.lastIndex ?: 0),
            hasUnsavedChanges = true
        )
        _aiState.value = AiAssistantState.Idle
        lastAiPlan = null
        showToast("Opened \"$title\" in Studio (editable)")
    }

    fun startNewBlankProject(title: String = "Untitled Animation", preset: CanvasPreset = CanvasPreset.CLASSIC_4_3, fps: Int = 12, useStarterRig: Boolean = false) {
        stopPlayback()
        undoStack.clear()
        redoStack.clear()
        val scene = if (useStarterRig) {
            AnimationScene.starterStickFigure().copy(
                canvasWidth = preset.width,
                canvasHeight = preset.height,
                fps = fps
            )
        } else {
            AnimationScene(canvasWidth = preset.width, canvasHeight = preset.height, fps = fps)
        }
        _studio.value = StudioEditorState(
            activeProjectId = null,
            projectTitle = title,
            scene = scene,
            currentFrameIndex = 0,
            activeLayerIndex = scene.frames.first().layers.lastIndex,
            hasUnsavedChanges = true
        )
        _aiState.value = AiAssistantState.Idle
    }

    fun updateStudioTitle(newTitle: String) {
        _studio.update { it.copy(projectTitle = newTitle.take(120), hasUnsavedChanges = true) }
    }

    fun saveCurrentProject() {
        val s = _studio.value
        if (s.isSaving) return
        _studio.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            if (s.activeProjectId == null) {
                repository.createProject(
                    userId = currentUserId,
                    title = s.projectTitle,
                    scene = s.scene
                ).fold(
                    onSuccess = { newId ->
                        _studio.update { it.copy(activeProjectId = newId, isSaving = false, hasUnsavedChanges = false) }
                        showToast("Saved \"${s.projectTitle}\"")
                    },
                    onFailure = {
                        _studio.update { st -> st.copy(isSaving = false) }
                        showToast(friendlyStorageMessage(it))
                    }
                )
            } else {
                repository.saveProjectScene(
                    userId = currentUserId,
                    projectId = s.activeProjectId,
                    title = s.projectTitle,
                    scene = s.scene
                ).fold(
                    onSuccess = {
                        _studio.update { it.copy(isSaving = false, hasUnsavedChanges = false) }
                        showToast("Project saved")
                    },
                    onFailure = {
                        _studio.update { st -> st.copy(isSaving = false) }
                        showToast(friendlyStorageMessage(it))
                    }
                )
            }
        }
    }

    fun createProjectFromDashboard(
        title: String,
        category: String,
        preset: CanvasPreset,
        fps: Int,
        description: String = "",
        backgroundColorArgb: Long = 0xFFFFFFFF,
        openInStudio: Boolean = true,
        onOpened: () -> Unit
    ) {
        val scene = AnimationScene(
            canvasWidth = preset.width,
            canvasHeight = preset.height,
            fps = fps,
            backgroundColorArgb = backgroundColorArgb
        )
        viewModelScope.launch {
            repository.createProject(
                userId = currentUserId,
                title = title,
                description = description,
                category = category,
                scene = scene
            ).fold(
                onSuccess = { id ->
                    if (openInStudio) {
                        stopPlayback()
                        undoStack.clear()
                        redoStack.clear()
                        _studio.value = StudioEditorState(
                            activeProjectId = id,
                            projectTitle = title.ifBlank { "Untitled Animation" },
                            scene = scene,
                            currentFrameIndex = 0,
                            activeLayerIndex = scene.frames.first().layers.lastIndex,
                            hasUnsavedChanges = false
                        )
                        _aiState.value = AiAssistantState.Idle
                        lastAiPlan = null
                        onOpened()
                    } else {
                        showToast("Saved \"${title.ifBlank { "Untitled Animation" }}\"")
                    }
                },
                onFailure = { showToast(friendlyStorageMessage(it)) }
            )
        }
    }

    fun renameProject(projectId: String, newTitle: String) {
        viewModelScope.launch {
            repository.renameProject(currentUserId, projectId, newTitle)
                .onSuccess {
                    if (_studio.value.activeProjectId == projectId) {
                        _studio.update { it.copy(projectTitle = newTitle) }
                    }
                    showToast("Renamed project")
                }
                .onFailure { showToast(friendlyStorageMessage(it)) }
        }
    }

    fun duplicateProject(project: AnimationProject) {
        viewModelScope.launch {
            repository.duplicateProject(currentUserId, project)
                .onSuccess { showToast("Project duplicated") }
                .onFailure { showToast(friendlyStorageMessage(it)) }
        }
    }

    fun toggleProjectFavorite(project: AnimationProject) {
        viewModelScope.launch {
            repository.toggleProjectFavorite(currentUserId, project.id, !project.favorite)
                .onFailure { showToast(friendlyStorageMessage(it)) }
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            repository.deleteProject(currentUserId, projectId)
                .onSuccess {
                    if (_studio.value.activeProjectId == projectId) {
                        _studio.update { it.copy(activeProjectId = null) }
                    }
                    showToast("Project deleted")
                }
                .onFailure { showToast(friendlyStorageMessage(it)) }
        }
    }

    // --- AI ANIMATION ASSISTANT (SLOT 4) ---

    fun generateAiAnimation(instruction: String, settings: AiMotionSettings, isRegenerate: Boolean = false) {
        val cleanPrompt = instruction.trim()
        if (cleanPrompt.isEmpty()) {
            _aiState.value = AiAssistantState.Error("Describe how you want your drawing to move.")
            return
        }
        stopPlayback()
        _aiState.value = AiAssistantState.Analyzing
        val s = _studio.value
        val previous = if (isRegenerate) lastAiPlan else null
        viewModelScope.launch {
            try {
                val frameBitmap = SceneRenderer.renderFrameToBitmap(
                    scene = s.scene,
                    frameIndex = s.currentFrameIndex,
                    maxSide = 512,
                    userAssetBitmaps = _assetBitmaps.value
                )
                val plan = aiService.generateMotionPlan(
                    frameBitmap = frameBitmap,
                    scene = s.scene,
                    sourceFrameIndex = s.currentFrameIndex,
                    activeLayerIndex = s.activeLayerIndex,
                    instruction = cleanPrompt,
                    settings = settings,
                    previousPlan = previous
                )
                frameBitmap.recycle()

                lastAiPlan = plan
                if (plan.needsClarification) {
                    _aiState.value = AiAssistantState.Clarification(plan.clarificationQuestion, plan)
                } else {
                    _aiState.value = AiAssistantState.Preview(plan)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI Animation generation failed", e)
                _aiState.value = AiAssistantState.Error(
                    e.localizedMessage ?: "AI animation failed. Check connection and try again."
                )
            }
        }
    }

    fun acceptAiPreview(replaceExistingFrames: Boolean = false) {
        val preview = _aiState.value as? AiAssistantState.Preview ?: return
        val newFrames = preview.plan.generatedFrames
        if (newFrames.isEmpty()) return

        val beforeScene = _studio.value.scene
        val pid = _studio.value.activeProjectId
        if (pid != null) {
            viewModelScope.launch {
                repository.saveVersion(pid, "Before AI: ${preview.plan.actionSummary.take(40)}", beforeScene)
            }
        }

        val betweenRange = preview.plan.insertBetweenRange
        if (betweenRange != null) {
            val fromIdx = minOf(betweenRange.first, betweenRange.second).coerceIn(0, beforeScene.frames.lastIndex)
            val insertAt = (fromIdx + 1).coerceIn(0, beforeScene.frames.size)
            updateSceneWithUndo { scene ->
                val mutable = scene.frames.toMutableList()
                val safeInsert = insertAt.coerceIn(0, mutable.size)
                mutable.addAll(safeInsert, newFrames)
                val shiftedEffects = scene.effects.map { fx ->
                    when {
                        fx.startFrame >= safeInsert -> fx.copy(
                            startFrame = fx.startFrame + newFrames.size,
                            endFrame = fx.endFrame + newFrames.size
                        )
                        fx.endFrame >= safeInsert -> fx.copy(
                            endFrame = fx.endFrame + newFrames.size
                        )
                        else -> fx
                    }
                }
                scene.copy(frames = mutable, effects = shiftedEffects)
            }
            selectFrame(fromIdx.coerceAtMost(_studio.value.scene.frames.lastIndex))
            _aiState.value = AiAssistantState.Idle
            showToast("Inserted ${newFrames.size} in-betweens between Frame ${fromIdx + 1} and Frame ${fromIdx + 2 + newFrames.size}!")
            viewModelScope.launch {
                repository.addNotification(
                    userId = currentUserId,
                    title = "AI In-Betweens Ready",
                    message = "Inserted ${newFrames.size} smooth in-betweens.",
                    kind = "AI"
                )
            }
            return
        }

        val generatedRig = preview.plan.generatedRig
        val generatedEffects = preview.plan.generatedEffects
        val suggestedBg = preview.plan.suggestedBackgroundColorArgb
        val suggestedFps = preview.plan.suggestedFps
        val isSingleStarterFrame = beforeScene.frames.size == 1 &&
            beforeScene.characters.firstOrNull()?.id == "rig_starter"
        val effectiveReplace = replaceExistingFrames || (preview.plan.usedProFighterEngine && isSingleStarterFrame)
        val insertOffset = if (effectiveReplace) 0 else (_studio.value.currentFrameIndex + 1).coerceAtMost(_studio.value.scene.frames.size)
        val shiftedEffects = generatedEffects.map { fx ->
            fx.copy(
                startFrame = fx.startFrame + insertOffset,
                endFrame = fx.endFrame + insertOffset
            )
        }
        updateSceneWithUndo { scene ->
            val nextRigs = if (generatedRig != null) {
                val rest = scene.characters.filterNot { it.id == generatedRig.id }
                listOf(generatedRig) + rest
            } else scene.characters

            val nextEffects = if (effectiveReplace) {
                shiftedEffects
            } else {
                scene.effects + shiftedEffects
            }

            val applyProStage = suggestedBg != null && (effectiveReplace || isSingleStarterFrame)
            val nextBg = if (applyProStage) suggestedBg!! else scene.backgroundColorArgb
            val nextW = if (applyProStage) 1280 else scene.canvasWidth
            val nextH = if (applyProStage) 720 else scene.canvasHeight
            val nextFps = if (applyProStage && suggestedFps != null) suggestedFps.coerceIn(6, 24) else scene.fps

            if (effectiveReplace) {
                scene.copy(
                    canvasWidth = nextW,
                    canvasHeight = nextH,
                    fps = nextFps,
                    backgroundColorArgb = nextBg,
                    frames = newFrames,
                    characters = nextRigs,
                    effects = nextEffects
                )
            } else {
                val insertAt = (_studio.value.currentFrameIndex + 1).coerceAtMost(scene.frames.size)
                val mutable = scene.frames.toMutableList()
                mutable.addAll(insertAt, newFrames)
                scene.copy(
                    canvasWidth = nextW,
                    canvasHeight = nextH,
                    fps = nextFps,
                    backgroundColorArgb = nextBg,
                    frames = mutable,
                    characters = nextRigs,
                    effects = nextEffects
                )
            }
        }
        selectFrame(if (effectiveReplace) 0 else insertOffset.coerceAtMost(_studio.value.scene.frames.lastIndex))
        _aiState.value = AiAssistantState.Idle
        val fxNote = if (shiftedEffects.isNotEmpty()) " + ${shiftedEffects.size} FX" else ""
        showToast("Added ${newFrames.size} AI frames$fxNote — tap Play to watch!")
        viewModelScope.launch {
            repository.addNotification(
                userId = currentUserId,
                title = "AI Animation Ready",
                message = "Applied \"${preview.plan.actionSummary}\"$fxNote.",
                kind = "AI"
            )
        }
    }

    fun rejectAiPreview() {
        _aiState.value = AiAssistantState.Idle
        showToast("AI preview discarded. Original artwork untouched.")
    }

    // --- EXPORT ---

    fun exportCurrentFrame(context: Context) {
        val s = _studio.value
        val bmp = SceneRenderer.renderFrameToBitmap(s.scene, s.currentFrameIndex, maxSide = 1024, userAssetBitmaps = _assetBitmaps.value)
        SceneRenderer.exportAndShareBitmap(context, bmp, "frameflow_frame_${s.currentFrameIndex + 1}", s.projectTitle)
            .onFailure { showToast(it.message ?: "Export failed") }
        bmp.recycle()
    }

    fun exportStoryboard(context: Context) {
        val s = _studio.value
        val bmp = SceneRenderer.renderStoryboardBitmap(s.scene, userAssetBitmaps = _assetBitmaps.value)
        SceneRenderer.exportAndShareBitmap(context, bmp, "frameflow_storyboard", "${s.projectTitle} Storyboard")
            .onFailure { showToast(it.message ?: "Storyboard export failed") }
        bmp.recycle()
    }

    // --- COMMUNITY / SHOWCASES ---

    fun publishProjectToCommunity(project: AnimationProject, authorName: String) {
        viewModelScope.launch {
            repository.publishShowcase(currentUserId, authorName, project)
                .onSuccess { showToast("Published \"${project.title}\" to Community") }
                .onFailure { showToast(friendlyStorageMessage(it)) }
        }
    }

    fun toggleLikeShowcase(showcase: PublicShowcase) {
        val currentlyLiked = showcase.id in _likedShowcaseIds.value
        _likedShowcaseIds.update { if (currentlyLiked) it - showcase.id else it + showcase.id }
        viewModelScope.launch {
            repository.toggleLikeShowcase(showcase.id, increment = !currentlyLiked)
                .onFailure {
                    _likedShowcaseIds.update { set -> if (currentlyLiked) set + showcase.id else set - showcase.id }
                    showToast(friendlyStorageMessage(it))
                }
        }
    }

    fun remixShowcase(showcase: PublicShowcase, onOpened: () -> Unit) {
        val scene = SceneSerializer.decode(showcase.sceneJson)
        viewModelScope.launch {
            repository.createProject(
                userId = currentUserId,
                title = "${showcase.title} Remix",
                category = showcase.category,
                scene = scene,
                accentHex = showcase.accentHex
            ).fold(
                onSuccess = { id ->
                    _studio.value = StudioEditorState(
                        activeProjectId = id,
                        projectTitle = "${showcase.title} Remix",
                        scene = scene,
                        currentFrameIndex = 0,
                        activeLayerIndex = scene.frames.first().layers.lastIndex
                    )
                    showToast("Remixed into your Studio")
                    onOpened()
                },
                onFailure = { showToast(friendlyStorageMessage(it)) }
            )
        }
    }

    // --- NOTIFICATIONS, PROFILE, SETTINGS ---

    fun markNotificationRead(notifId: String, read: Boolean) {
        viewModelScope.launch {
            repository.markNotificationRead(currentUserId, notifId, read)
                .onFailure { showToast(friendlyStorageMessage(it)) }
        }
    }

    fun deleteNotification(notifId: String) {
        viewModelScope.launch {
            repository.deleteNotification(currentUserId, notifId)
                .onFailure { showToast(friendlyStorageMessage(it)) }
        }
    }

    fun markAllNotificationsRead(list: List<UserNotification>) {
        viewModelScope.launch {
            list.filter { !it.read }.forEach {
                repository.markNotificationRead(currentUserId, it.id, true)
            }
            showToast("All notifications marked read")
        }
    }

    fun updateProfile(username: String, displayName: String, bio: String) {
        viewModelScope.launch {
            repository.updateProfile(currentUserId, username, displayName, bio)
                .onSuccess { showToast("Profile updated") }
                .onFailure { showToast(friendlyStorageMessage(it)) }
        }
    }

    fun updatePreferences(
        preferredFps: Int,
        defaultCanvasPreset: String,
        onionSkinOpacity: Float,
        darkTheme: Boolean,
        autoSave: Boolean
    ) {
        _studio.update { it.copy(onionSkinOpacity = onionSkinOpacity) }
        viewModelScope.launch {
            repository.updatePreferences(currentUserId, preferredFps, defaultCanvasPreset, onionSkinOpacity, darkTheme, autoSave)
                .onSuccess { showToast("Settings saved") }
                .onFailure { showToast(friendlyStorageMessage(it)) }
        }
    }

    // Helper combining Built-In + User Assets into unified library list
    fun mergeLibraryAssets(userRecords: List<UserAssetRecord>): List<LibraryAssetItem> {
        val builtInFavs = _builtInFavIds.value
        val builtInRecents = _builtInRecentMillis.value
        val builtIns = BuiltInAssetCatalog.items.map { item ->
            item.copy(
                isFavorite = item.id in builtInFavs,
                lastUsedMillis = builtInRecents[item.id] ?: 0L
            )
        }
        val userItems = userRecords.map { rec ->
            LibraryAssetItem(
                id = rec.id,
                name = rec.name,
                category = rec.category,
                fileType = rec.fileType,
                keywords = rec.keywords.split(",").map { it.trim() }.filter { it.isNotEmpty() },
                isBuiltIn = false,
                isFavorite = rec.favorite,
                lastUsedMillis = rec.lastUsedAtMillis,
                createdMillis = rec.createdAtMillis,
                vectorStrokes = SceneSerializer.decodeStrokesString(rec.strokeJson),
                imageBase64 = rec.imageBase64.takeIf { it.isNotBlank() }
            )
        }
        return userItems + builtIns
    }

    override fun onCleared() {
        super.onCleared()
        playbackJob?.cancel()
    }
}
