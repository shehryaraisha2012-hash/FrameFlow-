package com.example.ui.studio

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.HorizontalRule
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.ViewModule
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.studio.CanvasViewport
import com.example.ai.AiMotionSettings
import com.example.data.AppliedEffect
import com.example.data.CanvasPreset
import com.example.data.DrawTool
import com.example.data.EffectType
import com.example.data.LibraryAssetItem
import com.example.data.ProjectVersionRecord
import com.example.data.PromptTemplate
import com.example.data.StrokePoint
import com.example.data.VectorStroke
import com.example.studio.drawAnimationFrame
import com.example.studio.drawVectorStroke
import com.example.ui.assets.AssetPickerSheet
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioViolet
import com.example.viewmodel.AiAssistantState
import com.example.viewmodel.StudioEditorState
import kotlin.math.max
import kotlin.math.min

private val STUDIO_COLORS = listOf(
    0xFF1E293B, 0xFF7C5CFC, 0xFF22D3EE, 0xFF10B981,
    0xFFF59E0B, 0xFFEF4444, 0xFFEC4899, 0xFF3B82F6,
    0xFFFFFFFF
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnimationStudioScreen(
    state: StudioEditorState,
    aiState: AiAssistantState,
    libraryAssets: List<LibraryAssetItem>,
    bitmapCache: Map<String, Bitmap?>,
    openAiInitially: Boolean,
    onConsumedOpenAi: () -> Unit,
    pendingAiPrompt: PromptTemplate? = null,
    onConsumedPendingAiPrompt: () -> Unit = {},
    favoritePromptIds: Set<String> = emptySet(),
    onTogglePromptFavorite: (String) -> Unit = {},
    onShowMessage: (String) -> Unit = {},
    onBack: () -> Unit,
    onUpdateTitle: (String) -> Unit,
    onSave: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSelectTool: (DrawTool) -> Unit,
    onSelectColor: (Long) -> Unit,
    onStrokeWidthChange: (Float) -> Unit,
    onEraserWidthChange: (Float) -> Unit = {},
    onEraseAllLayersChange: (Boolean) -> Unit = {},
    onEraseAlongPath: (List<StrokePoint>, Float) -> Unit = { _, _ -> },
    onToggleOnionSkin: () -> Unit,
    onZoomChange: (Float) -> Unit,
    onFpsChange: (Int) -> Unit,
    onResizeCanvas: (CanvasPreset) -> Unit,
    onChangeBackground: (Long) -> Unit,
    onCommitStroke: (VectorStroke) -> Unit,
    onClearActiveLayer: () -> Unit,
    onSelectLayer: (Int) -> Unit,
    onAddLayer: () -> Unit,
    onDeleteLayer: (Int) -> Unit,
    onToggleLayerVisibility: (Int) -> Unit,
    onToggleLayerLock: (Int) -> Unit,
    onSetLayerOpacity: (Int, Float) -> Unit,
    onMoveLayer: (Int, Int) -> Unit,
    onSelectFrame: (Int) -> Unit,
    onStepFrame: (Int) -> Unit,
    onAddBlankFrame: () -> Unit,
    onDuplicateFrame: () -> Unit,
    onDeleteFrame: () -> Unit,
    onTogglePlay: () -> Unit,
    onRestartPlay: () -> Unit = onTogglePlay,
    onImportImageUri: (Uri) -> Unit = {},
    onAddAsset: (LibraryAssetItem) -> Unit,
    onImportPreset: (LibraryAssetItem, Boolean) -> Unit = { a, _ -> onAddAsset(a) },
    onToggleAssetFavorite: (LibraryAssetItem) -> Unit = {},
    onSelectAssetInstance: (String?) -> Unit,
    onSelectAssetAtPoint: (Float, Float, Float) -> Boolean = { _, _, _ -> false },
    onTransformSelectedAsset: (dx: Float, dy: Float, scale: Float?, rotationDeg: Float?, flipX: Boolean?) -> Unit,
    onTransformSelectedAssetExtended: (scaleX: Float?, scaleY: Float?, opacity: Float?) -> Unit = { _, _, _ -> },
    onDuplicateSelectedAsset: () -> Unit = {},
    onReorderSelectedAsset: (String) -> Unit = {},
    onMoveSelectedAssetLayer: (Int) -> Unit = {},
    onRemoveSelectedAsset: () -> Unit,
    onReverseTimeline: () -> Unit = {},
    onGenerateAi: (String, AiMotionSettings, Boolean) -> Unit,
    onAcceptAi: (Boolean) -> Unit,
    onRejectAi: () -> Unit,
    onExportFrame: () -> Unit,
    onExportStoryboard: () -> Unit,
    versions: List<ProjectVersionRecord> = emptyList(),
    onSaveVersionSnapshot: (String) -> Unit = {},
    onRestoreVersion: (ProjectVersionRecord) -> Unit = {},
    onDeleteVersion: (String) -> Unit = {},
    onEnsureRig: () -> Unit = {},
    onCreateRigPart: (String, List<String>, String?) -> Unit = { _, _, _ -> },
    onRenameRigPart: (String, String) -> Unit = { _, _ -> },
    onDuplicateRigPart: (String) -> Unit = {},
    onDeleteRigPart: (String) -> Unit = {},
    onReattachRigPart: (String, String?) -> Unit = { _, _ -> },
    onUpdateRigPartPivot: (String, Float, Float) -> Unit = { _, _, _ -> },
    onToggleRigPartVisibility: (String) -> Unit = {},
    onToggleRigPartLock: (String) -> Unit = {},
    onSaveRigPose: (String) -> Unit = {},
    onApplyRigPose: (String) -> Unit = {},
    onAddEffect: (EffectType) -> Unit = {},
    onToggleEffect: (String) -> Unit = {},
    onUpdateEffect: (AppliedEffect) -> Unit = {},
    onDeleteEffect: (String) -> Unit = {}
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    context.hashCode()
    val studioImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onImportImageUri(uri)
    }

    var showLayersSheet by remember { mutableStateOf(false) }
    var showAssetsSheet by remember { mutableStateOf(false) }
    var showRigSheet by remember { mutableStateOf(false) }
    var showEffectsSheet by remember { mutableStateOf(false) }
    var showVersionsDialog by remember { mutableStateOf(false) }
    var pendingPresetAsset by remember { mutableStateOf<LibraryAssetItem?>(null) }
    var showAiSheet by remember { mutableStateOf(openAiInitially) }
    var showResizeDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showExportMenu by remember { mutableStateOf(false) }
    var showBrushBar by remember { mutableStateOf(true) }

    LaunchedEffect(openAiInitially, pendingAiPrompt) {
        if (openAiInitially || pendingAiPrompt != null) {
            showAiSheet = true
            onConsumedOpenAi()
        }
    }

    val currentFrame = state.scene.frames.getOrNull(state.currentFrameIndex)
    val prevFrame = if (state.onionSkinEnabled && state.currentFrameIndex > 0) {
        state.scene.frames.getOrNull(state.currentFrameIndex - 1)
    } else null
    val nextFrame = if (state.onionSkinEnabled && state.currentFrameIndex < state.scene.frames.lastIndex) {
        state.scene.frames.getOrNull(state.currentFrameIndex + 1)
    } else null
    val selectedAsset = currentFrame?.layers
        ?.flatMap { it.assets }
        ?.firstOrNull { it.id == state.selectedAssetInstanceId }

    val livePoints = remember { mutableStateListOf<StrokePoint>() }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var isPinching by remember { mutableStateOf(false) }

    LaunchedEffect(state.activeProjectId) {
        panOffset = Offset.Zero
    }
    LaunchedEffect(state.zoom) {
        if (state.zoom <= 1.01f && panOffset != Offset.Zero) {
            panOffset = Offset.Zero
        }
    }

    val latestZoom = rememberUpdatedState(state.zoom)
    val latestPan = rememberUpdatedState(panOffset)
    val latestOnZoomChange = rememberUpdatedState(onZoomChange)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // 1. TOP BAR
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 3.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("studio_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { showRenameDialog = true }
                        .padding(horizontal = 4.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = state.projectTitle,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (state.hasUnsavedChanges) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .background(StudioAmber, CircleShape)
                            )
                        }
                    }
                    Text(
                        text = "${state.scene.canvasWidth}×${state.scene.canvasHeight} • ${state.scene.fps} FPS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(end = 6.dp)
                ) {
                    Surface(
                        onClick = { showExportMenu = true },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("studio_export_menu")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Filled.Download,
                                contentDescription = "Export",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                "Export",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    Surface(
                        onClick = { if (!state.isSaving) onSave() },
                        shape = RoundedCornerShape(12.dp),
                        color = if (state.hasUnsavedChanges) StudioViolet else StudioEmerald.copy(alpha = 0.22f),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("studio_save")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (state.isSaving) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = Color.White
                                )
                            } else {
                                Icon(
                                    if (state.hasUnsavedChanges) Icons.Filled.Save else Icons.Filled.Check,
                                    contentDescription = "Save project",
                                    tint = if (state.hasUnsavedChanges) Color.White else StudioEmerald,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                if (state.hasUnsavedChanges) "Save" else "Saved",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = if (state.hasUnsavedChanges) Color.White else StudioEmerald
                            )
                        }
                    }
                }
            }
        }

        // 2. CANVAS STAGE
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds()
                .background(Color(0xFF070A0F))
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        var localPinching = false
                        var localZoom = latestZoom.value
                        var localPan = latestPan.value
                        do {
                            val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                            val pressedCount = event.changes.count { it.pressed }
                            if (pressedCount >= 2) {
                                if (!localPinching) {
                                    localPinching = true
                                    isPinching = true
                                    livePoints.clear()
                                    localZoom = latestZoom.value
                                    localPan = latestPan.value
                                }
                                val zoomFactor = event.calculateZoom()
                                val panDelta = event.calculatePan()
                                val centroid = event.calculateCentroid(useCurrent = true)
                                val nextZoom = CanvasViewport.applyZoomDelta(localZoom, zoomFactor)
                                val (nx, ny) = if (centroid.isSpecified) {
                                    CanvasViewport.updateFocalPan(
                                        currentPanX = localPan.x,
                                        currentPanY = localPan.y,
                                        previousZoom = localZoom,
                                        nextZoom = nextZoom,
                                        centroidX = centroid.x,
                                        centroidY = centroid.y,
                                        panDeltaX = panDelta.x,
                                        panDeltaY = panDelta.y,
                                        stageWidthPx = size.width.toFloat(),
                                        stageHeightPx = size.height.toFloat()
                                    )
                                } else {
                                    CanvasViewport.clampPan(
                                        panX = localPan.x + panDelta.x,
                                        panY = localPan.y + panDelta.y,
                                        zoom = nextZoom,
                                        stageWidthPx = size.width.toFloat(),
                                        stageHeightPx = size.height.toFloat()
                                    )
                                }
                                localZoom = nextZoom
                                localPan = Offset(nx, ny)
                                panOffset = localPan
                                latestOnZoomChange.value(localZoom)
                                event.changes.forEach { it.consume() }
                            } else if (localPinching) {
                                // Keep consuming until ALL fingers lift so releasing a pinch never leaves a stray mark.
                                event.changes.forEach { it.consume() }
                            }
                        } while (event.changes.any { it.pressed })
                        if (localPinching) {
                            isPinching = false
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            val aspect = (state.scene.canvasWidth.toFloat() / state.scene.canvasHeight.toFloat()).coerceIn(0.45f, 2.4f)
            val activeSizeNorm = if (state.selectedTool == DrawTool.ERASER) state.eraserWidthNorm else state.strokeWidthNorm
            val canvasModifier = Modifier
                .padding(14.dp)
                .aspectRatio(aspect)
                .graphicsLayer(
                    scaleX = state.zoom,
                    scaleY = state.zoom,
                    translationX = panOffset.x,
                    translationY = panOffset.y
                )
                .clip(RoundedCornerShape(10.dp))
                .background(Color(state.scene.backgroundColorArgb.toInt()))
                .border(1.5.dp, Color(0xFF2E374D), RoundedCornerShape(10.dp))
                .pointerInput(
                    state.selectedTool,
                    state.eraserWidthNorm,
                    state.eraseAllLayers,
                    state.activeLayerIndex,
                    state.currentFrameIndex,
                    state.isPlaying,
                    aspect
                ) {
                    if (state.isPlaying) return@pointerInput
                    detectTapGestures { offset ->
                        if (isPinching) return@detectTapGestures
                        val nx = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        val ny = (offset.y / size.height.toFloat()).coerceIn(0f, 1f)
                        val hitAsset = onSelectAssetAtPoint(nx, ny, aspect)
                        if (!hitAsset && state.selectedTool == DrawTool.ERASER) {
                            onEraseAlongPath(listOf(StrokePoint(nx, ny)), aspect)
                        }
                    }
                }
                .pointerInput(
                    state.selectedTool,
                    state.selectedColorArgb,
                    state.strokeWidthNorm,
                    state.eraserWidthNorm,
                    state.eraseAllLayers,
                    state.currentFrameIndex,
                    state.activeLayerIndex,
                    state.selectedAssetInstanceId,
                    state.isPlaying,
                    aspect
                ) {
                    if (state.isPlaying) return@pointerInput
                    detectDragGestures(
                        onDragStart = { offset ->
                            if (isPinching) return@detectDragGestures
                            if (selectedAsset != null) {
                                // Drag selected asset
                            } else {
                                livePoints.clear()
                                val nx = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                val ny = (offset.y / size.height.toFloat()).coerceIn(0f, 1f)
                                livePoints.add(StrokePoint(nx, ny))
                            }
                        },
                        onDrag = { change, dragAmount ->
                            if (isPinching) {
                                livePoints.clear()
                                return@detectDragGestures
                            }
                            change.consume()
                            if (selectedAsset != null) {
                                onTransformSelectedAsset(
                                    dragAmount.x / size.width.toFloat(),
                                    dragAmount.y / size.height.toFloat(),
                                    null, null, null
                                )
                            } else {
                                val nx = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                val ny = (change.position.y / size.height.toFloat()).coerceIn(0f, 1f)
                                val last = livePoints.lastOrNull()
                                if (last == null ||
                                    kotlin.math.abs(nx - last.x) > 0.002f ||
                                    kotlin.math.abs(ny - last.y) > 0.002f
                                ) {
                                    if (state.selectedTool in listOf(DrawTool.LINE, DrawTool.CIRCLE, DrawTool.RECT) && livePoints.size >= 2) {
                                        livePoints[1] = StrokePoint(nx, ny)
                                    } else {
                                        livePoints.add(StrokePoint(nx, ny))
                                    }
                                }
                            }
                        },
                        onDragEnd = {
                            if (!isPinching && selectedAsset == null && livePoints.isNotEmpty()) {
                                if (state.selectedTool == DrawTool.ERASER) {
                                    onEraseAlongPath(livePoints.toList(), aspect)
                                } else {
                                    onCommitStroke(
                                        VectorStroke(
                                            points = livePoints.toList(),
                                            colorArgb = state.selectedColorArgb,
                                            widthNorm = state.strokeWidthNorm,
                                            tool = state.selectedTool
                                        )
                                    )
                                }
                            }
                            livePoints.clear()
                        },
                        onDragCancel = { livePoints.clear() }
                    )
                }

            Box(modifier = canvasModifier) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                        .testTag("studio_drawing_canvas")
                ) {
                    // Onion skin previous frame (Cyan)
                    if (!state.isPlaying && prevFrame != null) {
                        drawAnimationFrame(
                            frame = prevFrame,
                            bitmapCache = bitmapCache,
                            tintOverride = StudioCyan,
                            alphaMultiplier = state.onionSkinOpacity
                        )
                    }
                    // Onion skin next frame (Emerald)
                    if (!state.isPlaying && nextFrame != null) {
                        drawAnimationFrame(
                            frame = nextFrame,
                            bitmapCache = bitmapCache,
                            tintOverride = StudioEmerald,
                            alphaMultiplier = state.onionSkinOpacity * 0.7f
                        )
                    }
                    // Active Frame
                    if (currentFrame != null) {
                        drawAnimationFrame(
                            frame = currentFrame,
                            bitmapCache = bitmapCache,
                            selectedAssetInstanceId = if (state.isPlaying) null else state.selectedAssetInstanceId,
                            effects = state.scene.effects,
                            frameIndex = state.currentFrameIndex
                        )
                    }
                    // Live stroke or eraser preview
                    if (livePoints.isNotEmpty()) {
                        if (state.selectedTool == DrawTool.ERASER) {
                            drawVectorStroke(
                                VectorStroke(
                                    points = livePoints.toList(),
                                    colorArgb = 0x55EF4444,
                                    widthNorm = activeSizeNorm,
                                    opacity = 0.35f,
                                    tool = DrawTool.BRUSH
                                )
                            )
                            val tip = livePoints.last()
                            val center = Offset(tip.x * size.width, tip.y * size.height)
                            val radiusPx = (activeSizeNorm * size.width * 0.5f).coerceAtLeast(4f)
                            drawCircle(
                                color = Color(0x44FFFFFF),
                                radius = radiusPx,
                                center = center
                            )
                            drawCircle(
                                color = Color(0xFFEF4444),
                                radius = radiusPx,
                                center = center,
                                style = Stroke(width = 2.5f)
                            )
                        } else {
                            drawVectorStroke(
                                VectorStroke(
                                    points = livePoints.toList(),
                                    colorArgb = state.selectedColorArgb,
                                    widthNorm = state.strokeWidthNorm,
                                    tool = state.selectedTool
                                )
                            )
                        }
                    }
                }
            }

            // Floating Undo / Redo / Resize Controls (top left)
            Surface(
                color = Color(0xCC141822),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onUndo, enabled = state.canUndo, modifier = Modifier.testTag("studio_undo")) {
                        Icon(
                            Icons.AutoMirrored.Filled.Undo,
                            contentDescription = "Undo",
                            tint = if (state.canUndo) Color.White else Color(0x55FFFFFF),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onRedo, enabled = state.canRedo, modifier = Modifier.testTag("studio_redo")) {
                        Icon(
                            Icons.AutoMirrored.Filled.Redo,
                            contentDescription = "Redo",
                            tint = if (state.canRedo) Color.White else Color(0x55FFFFFF),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = { showResizeDialog = true }, modifier = Modifier.testTag("studio_resize")) {
                        Icon(
                            Icons.Filled.AspectRatio,
                            contentDescription = "Resize canvas",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Floating Zoom Controls (top right) — tap percentage to reset zoom & pan
            Surface(
                color = Color(0xCC141822),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = {
                        val next = (state.zoom - 0.25f).coerceIn(CanvasViewport.MIN_ZOOM, CanvasViewport.MAX_ZOOM)
                        onZoomChange(next)
                        if (next <= 1.01f) panOffset = Offset.Zero
                    }) {
                        Icon(Icons.Filled.ZoomOut, contentDescription = "Zoom out", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    Surface(
                        onClick = {
                            onZoomChange(1f)
                            panOffset = Offset.Zero
                        },
                        color = Color.Transparent,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("studio_zoom_reset")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 6.dp)
                        ) {
                            Text(
                                "${(state.zoom * 100).toInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (kotlin.math.abs(state.zoom - 1f) > 0.02f || panOffset != Offset.Zero) StudioCyan else Color.White,
                                fontWeight = if (kotlin.math.abs(state.zoom - 1f) > 0.02f) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                    IconButton(onClick = {
                        onZoomChange((state.zoom + 0.25f).coerceIn(CanvasViewport.MIN_ZOOM, CanvasViewport.MAX_ZOOM))
                    }) {
                        Icon(Icons.Filled.ZoomIn, contentDescription = "Zoom in", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }
            }

            // Selected Asset Quick Transform Strip
            if (selectedAsset != null && !state.isPlaying) {
                Surface(
                    color = Color(0xEE141822),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    LazyRow(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        item {
                            Text(
                                selectedAsset.name,
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                modifier = Modifier.padding(end = 6.dp)
                            )
                        }
                        item {
                            IconButton(onClick = { onTransformSelectedAsset(0f, 0f, (selectedAsset.scale - 0.08f).coerceAtLeast(0.15f), null, null) }) {
                                Icon(Icons.Filled.ZoomOut, contentDescription = "Shrink", tint = StudioCyan, modifier = Modifier.size(18.dp))
                            }
                        }
                        item {
                            IconButton(onClick = { onTransformSelectedAsset(0f, 0f, (selectedAsset.scale + 0.08f).coerceAtMost(1.8f), null, null) }) {
                                Icon(Icons.Filled.ZoomIn, contentDescription = "Enlarge", tint = StudioCyan, modifier = Modifier.size(18.dp))
                            }
                        }
                        item {
                            IconButton(onClick = { onTransformSelectedAsset(0f, 0f, null, (selectedAsset.rotationDeg + 15f) % 360f, null) }) {
                                Icon(Icons.Filled.RotateRight, contentDescription = "Rotate 15 degrees", tint = StudioAmber, modifier = Modifier.size(18.dp))
                            }
                        }
                        item {
                            IconButton(onClick = { onTransformSelectedAsset(0f, 0f, null, null, !selectedAsset.flipX) }) {
                                Icon(Icons.Filled.Flip, contentDescription = "Flip horizontally", tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                        }
                        item {
                            TextButton(onClick = { onTransformSelectedAssetExtended((selectedAsset.scaleX - 0.12f).coerceAtLeast(0.3f), null, null) }) {
                                Text("W-", color = StudioCyan)
                            }
                        }
                        item {
                            TextButton(onClick = { onTransformSelectedAssetExtended((selectedAsset.scaleX + 0.12f).coerceAtMost(2.5f), null, null) }) {
                                Text("W+", color = StudioCyan)
                            }
                        }
                        item {
                            TextButton(onClick = { onTransformSelectedAssetExtended(null, (selectedAsset.scaleY - 0.12f).coerceAtLeast(0.3f), null) }) {
                                Text("H-", color = StudioEmerald)
                            }
                        }
                        item {
                            TextButton(onClick = { onTransformSelectedAssetExtended(null, (selectedAsset.scaleY + 0.12f).coerceAtMost(2.5f), null) }) {
                                Text("H+", color = StudioEmerald)
                            }
                        }
                        item {
                            TextButton(onClick = {
                                val nextOp = when {
                                    selectedAsset.opacity > 0.85f -> 0.65f
                                    selectedAsset.opacity > 0.45f -> 0.35f
                                    else -> 1f
                                }
                                onTransformSelectedAssetExtended(null, null, nextOp)
                            }) {
                                Text("${(selectedAsset.opacity * 100).toInt()}%", color = Color.White)
                            }
                        }
                        item { TextButton(onClick = { onReorderSelectedAsset("FRONT") }) { Text("Front", color = StudioAmber) } }
                        item { TextButton(onClick = { onReorderSelectedAsset("FORWARD") }) { Text("Fwd", color = Color.White) } }
                        item { TextButton(onClick = { onReorderSelectedAsset("BACKWARD") }) { Text("Back", color = Color.White) } }
                        item { TextButton(onClick = { onReorderSelectedAsset("BACK") }) { Text("Btm", color = StudioAmber) } }
                        item { TextButton(onClick = { onMoveSelectedAssetLayer(1) }) { Text("Lyr+", color = StudioViolet) } }
                        item { TextButton(onClick = { onMoveSelectedAssetLayer(-1) }) { Text("Lyr-", color = StudioViolet) } }
                        item {
                            IconButton(onClick = onDuplicateSelectedAsset) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = "Duplicate asset", tint = StudioEmerald, modifier = Modifier.size(18.dp))
                            }
                        }
                        item {
                            IconButton(onClick = onRemoveSelectedAsset) {
                                Icon(Icons.Filled.Delete, contentDescription = "Remove from scene", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                            }
                        }
                        item { TextButton(onClick = { onSelectAssetInstance(null) }) { Text("Done") } }
                    }
                }
            }
        }

        // 3. BRUSH / ERASER SIZE & COLOR DRAWER (visible by default for fast control)
        if (showBrushBar) {
            val isEraser = state.selectedTool == DrawTool.ERASER
            val currentSizeNorm = if (isEraser) state.eraserWidthNorm else state.strokeWidthNorm
            val minSize = if (isEraser) 0.006f else 0.002f
            val maxSize = if (isEraser) 0.100f else 0.080f
            val sizePxLabel = (currentSizeNorm * 1024f).toInt().coerceAtLeast(1)
            val previewDotDp = (currentSizeNorm * 380f).coerceIn(4f, 30f).dp
            val sizePresets = if (isEraser) {
                listOf("Tiny" to 0.010f, "S" to 0.020f, "M" to 0.032f, "L" to 0.052f, "XL" to 0.080f)
            } else {
                listOf("XS" to 0.003f, "S" to 0.006f, "M" to 0.012f, "L" to 0.024f, "XL" to 0.044f)
            }
            val applySize: (Float) -> Unit = { v ->
                if (isEraser) onEraserWidthChange(v) else onStrokeWidthChange(v)
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth().testTag("studio_brush_size_drawer")
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // Row 1: Colors (Brush/Shapes) OR Scope Chips (Eraser) + Clear Layer
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isEraser) {
                            item {
                                FilterChip(
                                    selected = state.eraseAllLayers,
                                    onClick = { onEraseAllLayersChange(true) },
                                    label = { Text("Smart Erase") },
                                    modifier = Modifier.testTag("eraser_scope_smart")
                                )
                            }
                            item {
                                FilterChip(
                                    selected = !state.eraseAllLayers,
                                    onClick = { onEraseAllLayersChange(false) },
                                    label = { Text("Active Layer") },
                                    modifier = Modifier.testTag("eraser_scope_active")
                                )
                            }
                        } else {
                            items(STUDIO_COLORS) { c ->
                                val isSelected = state.selectedColorArgb == c
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(Color(c.toInt()))
                                        .border(if (isSelected) 3.dp else 1.dp, if (isSelected) StudioViolet else Color(0xFF64748B), CircleShape)
                                        .clickable { onSelectColor(c) }
                                )
                            }
                            item {
                                FilterChip(
                                    selected = state.scene.backgroundColorArgb == 0xFF0F172A,
                                    onClick = {
                                        onChangeBackground(if (state.scene.backgroundColorArgb == 0xFFFFFFFF) 0xFF0F172A else 0xFFFFFFFF)
                                    },
                                    label = { Text(if (state.scene.backgroundColorArgb == 0xFFFFFFFF) "Light Bg" else "Dark Bg") }
                                )
                            }
                        }
                        item {
                            TextButton(onClick = onClearActiveLayer) {
                                Text("Clear Layer", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }

                    // Row 2: Live Size Preview + Label + Minus / Slider / Plus
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surface)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(previewDotDp)
                                    .clip(CircleShape)
                                    .background(if (isEraser) Color.White else Color(state.selectedColorArgb.toInt()))
                                    .border(
                                        width = if (isEraser) 2.dp else 1.dp,
                                        color = if (isEraser) Color(0xFFEF4444) else MaterialTheme.colorScheme.outline,
                                        shape = CircleShape
                                    )
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Column(modifier = Modifier.width(56.dp)) {
                            Text(
                                if (isEraser) "Eraser" else "Brush",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "$sizePxLabel px",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isEraser) Color(0xFFEF4444) else StudioViolet,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.testTag("studio_size_readout")
                            )
                        }
                        IconButton(
                            onClick = { applySize((currentSizeNorm - if (isEraser) 0.008f else 0.004f).coerceIn(minSize, maxSize)) },
                            modifier = Modifier.testTag("studio_size_minus")
                        ) {
                            Icon(Icons.Filled.Remove, contentDescription = "Smaller size")
                        }
                        Slider(
                            value = currentSizeNorm.coerceIn(minSize, maxSize),
                            onValueChange = applySize,
                            valueRange = minSize..maxSize,
                            colors = SliderDefaults.colors(
                                thumbColor = if (isEraser) Color(0xFFEF4444) else StudioViolet,
                                activeTrackColor = if (isEraser) Color(0xFFEF4444) else StudioViolet
                            ),
                            modifier = Modifier.weight(1f).testTag("studio_size_slider")
                        )
                        IconButton(
                            onClick = { applySize((currentSizeNorm + if (isEraser) 0.008f else 0.004f).coerceIn(minSize, maxSize)) },
                            modifier = Modifier.testTag("studio_size_plus")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "Larger size")
                        }
                    }

                    // Row 3: Quick Size Presets
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(sizePresets) { (label, presetVal) ->
                            val selected = kotlin.math.abs(currentSizeNorm - presetVal) < (if (isEraser) 0.004f else 0.002f)
                            FilterChip(
                                selected = selected,
                                onClick = { applySize(presetVal) },
                                label = { Text("$label (${(presetVal * 1024f).toInt()}px)") },
                                modifier = Modifier.testTag("size_preset_${label.lowercase()}")
                            )
                        }
                    }
                }
            }
        }

        // 4. TOOL DOCK
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item {
                    ToolButton(Icons.Filled.Brush, "Brush", state.selectedTool == DrawTool.BRUSH) {
                        onSelectTool(DrawTool.BRUSH)
                        showBrushBar = true
                    }
                }
                item {
                    ToolButton(Icons.Filled.Edit, "Pencil", state.selectedTool == DrawTool.PENCIL) {
                        onSelectTool(DrawTool.PENCIL)
                        showBrushBar = true
                    }
                }
                item {
                    ToolButton(
                        Icons.Filled.CleaningServices,
                        "Erase",
                        state.selectedTool == DrawTool.ERASER,
                        accent = Color(0xFFEF4444)
                    ) {
                        onSelectTool(DrawTool.ERASER)
                        showBrushBar = true
                    }
                }
                item {
                    ToolButton(Icons.Filled.HorizontalRule, "Line", state.selectedTool == DrawTool.LINE) {
                        onSelectTool(DrawTool.LINE)
                    }
                }
                item {
                    ToolButton(Icons.Filled.RadioButtonUnchecked, "Circle", state.selectedTool == DrawTool.CIRCLE) {
                        onSelectTool(DrawTool.CIRCLE)
                    }
                }
                item {
                    ToolButton(Icons.Filled.CheckBoxOutlineBlank, "Rect", state.selectedTool == DrawTool.RECT) {
                        onSelectTool(DrawTool.RECT)
                    }
                }
                item {
                    // Explicit Size & Color Drawer toggle with live diameter dot
                    val isErasing = state.selectedTool == DrawTool.ERASER
                    val liveSizeNorm = if (isErasing) state.eraserWidthNorm else state.strokeWidthNorm
                    val dotSize = (liveSizeNorm * 280f).coerceIn(6f, 22f).dp
                    Surface(
                        onClick = { showBrushBar = !showBrushBar },
                        shape = RoundedCornerShape(10.dp),
                        color = if (showBrushBar) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                        modifier = Modifier.height(48.dp).testTag("studio_size_toggle_button")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(22.dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(dotSize)
                                        .clip(CircleShape)
                                        .background(if (isErasing) Color.White else Color(state.selectedColorArgb.toInt()))
                                        .border(
                                            width = if (isErasing) 2.dp else 1.5.dp,
                                            color = if (isErasing) Color(0xFFEF4444) else MaterialTheme.colorScheme.outline,
                                            shape = CircleShape
                                        )
                                )
                            }
                            Text("Size", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                item {
                    ToolButton(Icons.Filled.Visibility, "Onion", state.onionSkinEnabled, StudioCyan) { onToggleOnionSkin() }
                }
                item {
                    ToolButton(Icons.Filled.Layers, "Layers", showLayersSheet) { showLayersSheet = true }
                }
                item {
                    ToolButton(Icons.Filled.AccessibilityNew, "Rig", showRigSheet, StudioViolet) { showRigSheet = true }
                }
                item {
                    ToolButton(Icons.Filled.AutoFixHigh, "FX", showEffectsSheet || state.scene.effects.isNotEmpty(), StudioAmber) { showEffectsSheet = true }
                }
                item {
                    ToolButton(Icons.Filled.Collections, "Assets", showAssetsSheet) { showAssetsSheet = true }
                }
                item {
                    ToolButton(Icons.Filled.AddPhotoAlternate, "Import", false, StudioCyan) {
                        studioImagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                }
                item {
                    Button(
                        onClick = { showAiSheet = true },
                        colors = ButtonDefaults.buttonColors(containerColor = StudioEmerald, contentColor = Color(0xFF041F15)),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier.height(40.dp).testTag("studio_ai_button")
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("AI", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // 5. TIMELINE & PLAYBACK BAR
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 4.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onRestartPlay, modifier = Modifier.testTag("timeline_restart")) {
                            Icon(Icons.Filled.SkipPrevious, contentDescription = "Jump to start & play")
                        }
                        IconButton(onClick = { onStepFrame(-1) }, modifier = Modifier.testTag("timeline_prev")) {
                            Icon(Icons.Filled.ChevronLeft, contentDescription = "Previous frame")
                        }
                        Surface(
                            onClick = onTogglePlay,
                            shape = CircleShape,
                            color = if (state.isPlaying) StudioEmerald else StudioViolet,
                            modifier = Modifier.size(48.dp).testTag("timeline_play")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = if (state.isPlaying) "Pause" else "Play",
                                    tint = if (state.isPlaying) Color(0xFF041F15) else Color.White
                                )
                            }
                        }
                        IconButton(onClick = { onStepFrame(1) }, modifier = Modifier.testTag("timeline_next")) {
                            Icon(Icons.Filled.ChevronRight, contentDescription = "Next frame")
                        }
                        Text(
                            "${state.currentFrameIndex + 1}/${state.scene.frames.size}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            onClick = {
                                val next = when {
                                    state.scene.fps < 8 -> 8
                                    state.scene.fps < 12 -> 12
                                    state.scene.fps < 18 -> 18
                                    state.scene.fps < 24 -> 24
                                    else -> 6
                                }
                                onFpsChange(next)
                            },
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.padding(end = 4.dp)
                        ) {
                            Text(
                                "${state.scene.fps} FPS",
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioAmber,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                            )
                        }
                        IconButton(onClick = onAddBlankFrame, modifier = Modifier.testTag("timeline_add_frame")) {
                            Icon(Icons.Filled.Add, contentDescription = "Add blank frame")
                        }
                        IconButton(onClick = onDuplicateFrame, modifier = Modifier.testTag("timeline_dup_frame")) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = "Duplicate frame", modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = onReverseTimeline, modifier = Modifier.testTag("timeline_reverse")) {
                            Icon(Icons.Filled.SwapHoriz, contentDescription = "Reverse timeline", modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = onDeleteFrame, modifier = Modifier.testTag("timeline_del_frame")) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete frame", modifier = Modifier.size(18.dp))
                        }
                    }
                }

                // Frame thumbnail strip
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    itemsIndexed(state.scene.frames) { idx, frame ->
                        val isCurrent = idx == state.currentFrameIndex
                        Surface(
                            onClick = { onSelectFrame(idx) },
                            shape = RoundedCornerShape(8.dp),
                            color = Color(state.scene.backgroundColorArgb.toInt()),
                            modifier = Modifier
                                .size(width = 66.dp, height = 50.dp)
                                .border(
                                    width = if (isCurrent) 2.5.dp else 1.dp,
                                    color = if (isCurrent) StudioAmber else MaterialTheme.colorScheme.outline,
                                    shape = RoundedCornerShape(8.dp)
                                )
                        ) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    drawAnimationFrame(frame, bitmapCache)
                                }
                                Text(
                                    "${idx + 1}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isCurrent) StudioAmber else Color(0xFF475569),
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(start = 4.dp, top = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // SHEETS & DIALOGS
    if (showLayersSheet && currentFrame != null) {
        ModalBottomSheet(onDismissRequest = { showLayersSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Layers (${currentFrame.layers.size})", style = MaterialTheme.typography.titleLarge)
                    Button(onClick = onAddLayer) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("New Layer")
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(currentFrame.layers) { idx, layer ->
                        val active = idx == state.activeLayerIndex
                        Surface(
                            onClick = { onSelectLayer(idx) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        "${layer.name} (${layer.strokes.size} strokes)",
                                        style = MaterialTheme.typography.titleSmall,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = { onMoveLayer(idx, 1) }) {
                                        Icon(Icons.Filled.ArrowUpward, contentDescription = "Move layer forward (up)", modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(onClick = { onMoveLayer(idx, -1) }) {
                                        Icon(Icons.Filled.ArrowDownward, contentDescription = "Move layer backward (down)", modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(onClick = { onToggleLayerVisibility(idx) }) {
                                        Icon(
                                            if (layer.visible) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                                            contentDescription = "Toggle visibility",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(onClick = { onToggleLayerLock(idx) }) {
                                        Icon(
                                            if (layer.locked) Icons.Filled.Lock else Icons.Filled.LockOpen,
                                            contentDescription = "Toggle lock",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(onClick = { onDeleteLayer(idx) }) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Delete layer", modifier = Modifier.size(18.dp))
                                    }
                                }
                                Slider(
                                    value = layer.opacity,
                                    onValueChange = { onSetLayerOpacity(idx, it) },
                                    valueRange = 0.05f..1f
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    if (showAssetsSheet) {
        AssetPickerSheet(
            assets = libraryAssets,
            bitmapCache = bitmapCache,
            onDismiss = { showAssetsSheet = false },
            onSelectAsset = { asset ->
                showAssetsSheet = false
                if (asset.isAnimatedPreset) {
                    pendingPresetAsset = asset
                } else {
                    onAddAsset(asset)
                }
            },
            onToggleFavorite = onToggleAssetFavorite,
            onImportImageUri = onImportImageUri
        )
    }

    if (showRigSheet && currentFrame != null) {
        val activeLayer = currentFrame.layers.getOrNull(state.activeLayerIndex)
        CharacterRigSheet(
            rig = state.scene.characters.firstOrNull(),
            layerStrokes = activeLayer?.strokes.orEmpty(),
            onDismiss = { showRigSheet = false },
            onEnsureRig = onEnsureRig,
            onCreatePart = onCreateRigPart,
            onRenamePart = onRenameRigPart,
            onDuplicatePart = onDuplicateRigPart,
            onDeletePart = onDeleteRigPart,
            onReattachPart = onReattachRigPart,
            onUpdatePivot = onUpdateRigPartPivot,
            onToggleVisibility = onToggleRigPartVisibility,
            onToggleLock = onToggleRigPartLock,
            onSavePose = onSaveRigPose,
            onApplyPose = onApplyRigPose
        )
    }

    if (showEffectsSheet) {
        EffectsSheet(
            effects = state.scene.effects,
            frameCount = state.scene.frames.size,
            onDismiss = { showEffectsSheet = false },
            onAddEffect = onAddEffect,
            onToggleEffect = onToggleEffect,
            onUpdateEffect = onUpdateEffect,
            onDeleteEffect = onDeleteEffect
        )
    }

    pendingPresetAsset?.let { preset ->
        AlertDialog(
            onDismissRequest = { pendingPresetAsset = null },
            title = { Text("Import Preset: ${preset.name}") },
            text = {
                Text(
                    "This editable animation preset contains ${preset.presetFrameCount} frames at ${preset.presetFps} FPS. Append after the current frame or replace the timeline?",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                Button(onClick = {
                    onImportPreset(preset, false)
                    pendingPresetAsset = null
                }) { Text("Append Frames") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = {
                        onImportPreset(preset, true)
                        pendingPresetAsset = null
                    }) { Text("Replace") }
                    TextButton(onClick = { pendingPresetAsset = null }) { Text("Cancel") }
                }
            }
        )
    }

    if (showVersionsDialog) {
        var snapLabel by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showVersionsDialog = false },
            title = { Text("Version History") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = snapLabel,
                            onValueChange = { snapLabel = it },
                            placeholder = { Text("Snapshot label") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(onClick = {
                            onSaveVersionSnapshot(snapLabel.trim())
                            snapLabel = ""
                        }) { Text("Save") }
                    }
                    if (versions.isEmpty()) {
                        Text(
                            "No snapshots saved yet. Accepting AI animations or tapping Save creates restore points here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        LazyColumn(modifier = Modifier.height(220.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(versions, key = { it.id }) { v ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(v.label, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${v.frameCount} frame(s)", style = MaterialTheme.typography.labelSmall, color = StudioCyan)
                                        }
                                        TextButton(onClick = {
                                            onRestoreVersion(v)
                                            showVersionsDialog = false
                                        }) { Text("Restore") }
                                        IconButton(onClick = { onDeleteVersion(v.id) }) {
                                            Icon(Icons.Filled.Delete, contentDescription = "Delete version", modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showVersionsDialog = false }) { Text("Close") } }
        )
    }

    if (showAiSheet) {
        AiAssistantSheet(
            aiState = aiState,
            scene = state.scene,
            bitmapCache = bitmapCache,
            initialPrompt = pendingAiPrompt,
            onConsumedInitialPrompt = onConsumedPendingAiPrompt,
            favoritePromptIds = favoritePromptIds,
            onTogglePromptFavorite = onTogglePromptFavorite,
            onShowMessage = onShowMessage,
            onDismiss = { showAiSheet = false },
            onGenerate = onGenerateAi,
            onAccept = { replace ->
                onAcceptAi(replace)
                showAiSheet = false
            },
            onReject = onRejectAi
        )
    }

    if (showResizeDialog) {
        AlertDialog(
            onDismissRequest = { showResizeDialog = false },
            title = { Text("Resize Canvas") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Normalized coordinates keep your drawings crisp across aspect ratios.", style = MaterialTheme.typography.bodySmall)
                    CanvasPreset.entries.forEach { preset ->
                        Surface(
                            onClick = { onResizeCanvas(preset); showResizeDialog = false },
                            shape = RoundedCornerShape(12.dp),
                            color = if (state.scene.canvasWidth == preset.width && state.scene.canvasHeight == preset.height)
                                MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(preset.label, style = MaterialTheme.typography.titleSmall)
                                Text("${preset.width} × ${preset.height}", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showResizeDialog = false }) { Text("Close") } }
        )
    }

    if (showRenameDialog) {
        var draft by remember { mutableStateOf(state.projectTitle) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Rename Project") },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    singleLine = true,
                    label = { Text("Title") }
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (draft.isNotBlank()) onUpdateTitle(draft.trim())
                    showRenameDialog = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showRenameDialog = false }) { Text("Cancel") } }
        )
    }

    if (showExportMenu) {
        val previewAspect = (state.scene.canvasWidth.toFloat() / state.scene.canvasHeight.toFloat()).coerceIn(0.6f, 1.85f)
        ModalBottomSheet(onDismissRequest = { showExportMenu = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    "Export & Save",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .height(62.dp)
                                .aspectRatio(previewAspect)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(state.scene.backgroundColorArgb.toInt()))
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                        ) {
                            if (currentFrame != null) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    drawAnimationFrame(currentFrame, bitmapCache)
                                }
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                state.projectTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${state.scene.frames.size} frames • ${state.scene.fps} FPS",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "${state.scene.canvasWidth}×${state.scene.canvasHeight}",
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioCyan
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { showExportMenu = false; onSave() },
                        colors = ButtonDefaults.buttonColors(containerColor = StudioViolet),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (state.hasUnsavedChanges) "Save Now" else "Saved")
                    }
                    OutlinedButton(
                        onClick = { showExportMenu = false; showResizeDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Filled.AspectRatio, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Canvas Size")
                    }
                }
                ExportPopupOptionRow(
                    icon = Icons.Filled.Image,
                    title = "Export Current Frame (PNG)",
                    subtitle = "Save frame #${state.currentFrameIndex + 1} as a crisp image",
                    accent = StudioCyan,
                    onClick = { showExportMenu = false; onExportFrame() }
                )
                ExportPopupOptionRow(
                    icon = Icons.Filled.ViewModule,
                    title = "Export Storyboard Sheet (PNG)",
                    subtitle = "All ${state.scene.frames.size} frames laid out in one sheet",
                    accent = StudioEmerald,
                    onClick = { showExportMenu = false; onExportStoryboard() }
                )
                ExportPopupOptionRow(
                    icon = Icons.Filled.History,
                    title = "Version History (${versions.size})",
                    subtitle = "Create snapshots or restore earlier edits",
                    accent = StudioAmber,
                    onClick = { showExportMenu = false; showVersionsDialog = true }
                )
            }
        }
    }
}

@Composable
private fun ExportPopupOptionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = accent.copy(alpha = 0.16f),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ToolButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    accent: Color = StudioViolet,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (active) accent.copy(alpha = 0.22f) else Color.Transparent,
        modifier = Modifier.size(width = 48.dp, height = 48.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                icon,
                contentDescription = label,
                tint = if (active) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}
