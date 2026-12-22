package com.example.ui.studio

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VerifiedUser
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ai.AiMotionSettings
import com.example.data.AnimationScene
import com.example.data.PromptLibraryCatalog
import com.example.data.PromptTemplate
import com.example.engine.InBetweenEngine
import com.example.engine.StickmanArtEngine
import com.example.studio.drawAnimationFrame
import com.example.ui.prompts.PromptBrowserContent
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioViolet
import com.example.viewmodel.AiAssistantState
import kotlinx.coroutines.delay

private val QUICK_PROMPTS = listOf(
    "First land a punch, then uppercut, then down slam him, then fire a beam",
    "In frame 1 to frame 2, add 5 in-betweens",
    "Dash in, jab-cross combo, roundhouse kick, then beam",
    "Power charge aura, then uppercut, then energy beam blast",
    "Land a punch in 12 frames to opponent, add effects",
    "Jab-cross combo KO in 14 frames",
    "Down slam him with shockwave FX",
    "Walking forward smoothly in 10 frames loop"
)

private val BAND_COLOR_CHOICES = listOf(
    "Red" to 0xFFEF4444L,
    "Gold" to 0xFFF59E0BL,
    "Cyan" to 0xFF06B6D4L,
    "Violet" to 0xFF7C3AEDL,
    "Green" to 0xFF10B981L,
    "White" to 0xFFF8FAFC,
    "Black" to 0xFF0F172A
)

private val ANIMATION_MODES = listOf(
    "AUTO" to "Auto",
    "PRO_FIGHTER" to "Pro Fighter",
    "KEEP_STROKES" to "My Strokes"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiAssistantSheet(
    aiState: AiAssistantState,
    scene: AnimationScene,
    bitmapCache: Map<String, Bitmap?>,
    initialPrompt: PromptTemplate? = null,
    onConsumedInitialPrompt: () -> Unit = {},
    favoritePromptIds: Set<String> = emptySet(),
    onTogglePromptFavorite: (String) -> Unit = {},
    onShowMessage: (String) -> Unit = {},
    onDismiss: () -> Unit,
    onGenerate: (String, AiMotionSettings, Boolean) -> Unit,
    onAccept: (replaceExisting: Boolean) -> Unit,
    onReject: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showPromptBrowser by remember { mutableStateOf(false) }
    var prompt by remember { mutableStateOf("First land a punch, then uppercut, then down slam him, then fire a beam") }
    var lastSubmittedPrompt by remember { mutableStateOf("") }
    var refinement by remember { mutableStateOf("") }
    var autoFrameCount by remember { mutableStateOf(true) }
    var frameCount by remember { mutableFloatStateOf(12f) }
    var motionStyle by remember { mutableStateOf("Snappy") }
    var direction by remember { mutableStateOf("Right") }
    var animationMode by remember { mutableStateOf("AUTO") }
    var loop by remember { mutableStateOf(false) }

    // Stickman visual customization (asked on every animation generation prompt)
    var withBands by remember { mutableStateOf(true) }
    var heroColor by remember { mutableStateOf(StickmanArtEngine.StickmanColorOption.CLOUD_WHITE) }
    var bandColorArgb by remember { mutableLongStateOf(0xFFEF4444L) }
    var rivalColor by remember { mutableStateOf(StickmanArtEngine.StickmanColorOption.CYAN) }
    var rivalBandColorArgb by remember { mutableLongStateOf(0xFFF59E0BL) }
    var showCustomizeStickmanDialog by remember { mutableStateOf(false) }
    var pendingPromptText by remember { mutableStateOf("") }
    var pendingIsTweak by remember { mutableStateOf(false) }

    fun applyTemplate(t: PromptTemplate) {
        prompt = t.prompt
        if (t.recommendedAutoFrames) {
            autoFrameCount = true
        } else {
            autoFrameCount = false
            frameCount = t.recommendedFrames.coerceIn(4, 24).toFloat()
        }
        direction = t.recommendedDirection
        loop = t.recommendedLoop
        animationMode = t.recommendedMode
        refinement = ""
        showPromptBrowser = false
    }

    LaunchedEffect(initialPrompt) {
        if (initialPrompt != null) {
            applyTemplate(initialPrompt)
            onConsumedInitialPrompt()
        }
    }

    fun buildCurrentSettings(): AiMotionSettings = AiMotionSettings(
        frameCount = frameCount.toInt().coerceIn(4, 24),
        motionStyle = motionStyle,
        direction = direction,
        loop = loop,
        preserveStyle = animationMode != "PRO_FIGHTER",
        animationMode = animationMode,
        autoFrameCount = autoFrameCount,
        stickmanAppearance = StickmanArtEngine.StickmanAppearanceSpec(
            withBands = withBands,
            heroColor = heroColor,
            bandColorArgb = bandColorArgb,
            rivalColor = rivalColor,
            rivalBandColorArgb = rivalBandColorArgb
        )
    )

    fun triggerAiSubmit(rawPrompt: String, isTweak: Boolean = false) {
        val clean = rawPrompt.trim()
        if (clean.isEmpty()) {
            onGenerate(rawPrompt, buildCurrentSettings(), isTweak)
            return
        }
        if (InBetweenEngine.isInBetweenInstruction(clean)) {
            lastSubmittedPrompt = clean
            onGenerate(rawPrompt, buildCurrentSettings(), isTweak)
        } else {
            pendingPromptText = rawPrompt
            pendingIsTweak = isTweak
            showCustomizeStickmanDialog = true
        }
    }

    val settings = buildCurrentSettings()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        if (showPromptBrowser) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.88f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { showPromptBrowser = false },
                        modifier = Modifier.testTag("ai_prompt_browser_back")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to AI Director")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Prompt Library", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "${PromptLibraryCatalog.totalCount} prompts — tap any to load into AI",
                            style = MaterialTheme.typography.bodySmall,
                            color = StudioEmerald
                        )
                    }
                }
                PromptBrowserContent(
                    favoriteIds = favoritePromptIds,
                    onToggleFavorite = onTogglePromptFavorite,
                    onSelectPrompt = { applyTemplate(it) },
                    onShowMessage = onShowMessage,
                    actionLabel = "Use",
                    modifier = Modifier.fillMaxSize()
                )
            }
            return@ModalBottomSheet
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = StudioEmerald.copy(alpha = 0.18f),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = StudioEmerald)
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("AI Animation Director", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Pro 2-bone choreography or animate your custom strokes",
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioEmerald
                    )
                }
            }

            // Guarantee Pill
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = StudioCyan, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        when (animationMode) {
                            "PRO_FIGHTER" -> "Directs full isotropic 2-bone fighters with exact hit contact, impact flash frames, sparks & stage lighting."
                            "KEEP_STROKES" -> "Preserves your exact drawn strokes, colors, brush thickness, and line identity across every frame."
                            else -> "Auto upgrades starter templates to Pro 2-Bone fighters for crisp combat & locomotion, while preserving custom artwork."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Prompt input
            OutlinedTextField(
                value = prompt,
                onValueChange = { prompt = it },
                label = { Text("Tell AI your move, story, or in-betweens") },
                placeholder = { Text("e.g., First punch, then uppercut, then beam • OR • In frame 1 to frame 2, add in-betweens") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth().testTag("ai_prompt_input")
            )

            // Browse 640+ Prompts button
            OutlinedButton(
                onClick = { showPromptBrowser = true },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().testTag("ai_open_prompt_library")
            ) {
                Icon(Icons.Filled.MenuBook, contentDescription = null, tint = StudioCyan, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    "Browse Prompt Library (${PromptLibraryCatalog.totalCount} prompts)",
                    color = StudioCyan,
                    fontWeight = FontWeight.SemiBold
                )
            }

            // Quick examples
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(QUICK_PROMPTS) { example ->
                    FilterChip(
                        selected = prompt == example,
                        onClick = {
                            prompt = example
                            when {
                                example.contains("14 frames") -> {
                                    autoFrameCount = false
                                    frameCount = 14f
                                }
                                example.contains("12 frames") -> {
                                    autoFrameCount = false
                                    frameCount = 12f
                                }
                                example.contains("10 frames") -> {
                                    autoFrameCount = false
                                    frameCount = 10f
                                }
                                example.contains("8 frames") -> {
                                    autoFrameCount = false
                                    frameCount = 8f
                                }
                                else -> {
                                    autoFrameCount = true
                                }
                            }
                            loop = example.contains("loop", ignoreCase = true)
                        },
                        label = { Text(example) }
                    )
                }
            }

            // Animation Mode Selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Mode", style = MaterialTheme.typography.labelLarge)
                ANIMATION_MODES.forEach { (key, label) ->
                    FilterChip(
                        selected = animationMode == key,
                        onClick = { animationMode = key },
                        label = { Text(label) },
                        modifier = Modifier.testTag("ai_mode_${key.lowercase()}")
                    )
                }
            }

            // Motion Settings
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Generated Frames", style = MaterialTheme.typography.labelLarge)
                            Text(
                                if (autoFrameCount) "Auto (fits story)" else "${frameCount.toInt()} frames",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (autoFrameCount) StudioEmerald else StudioAmber
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Auto", style = MaterialTheme.typography.labelMedium)
                            Switch(
                                checked = autoFrameCount,
                                onCheckedChange = { autoFrameCount = it },
                                modifier = Modifier.testTag("ai_auto_frames_toggle")
                            )
                        }
                    }
                    if (autoFrameCount) {
                        Text(
                            "AI picks the right frames for single moves or full stories (up to 120f).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Slider(
                            value = frameCount,
                            onValueChange = { frameCount = it },
                            valueRange = 4f..24f,
                            steps = 19,
                            modifier = Modifier.testTag("ai_manual_frames_slider")
                        )
                    }
                    Text("Motion Style", style = MaterialTheme.typography.labelLarge)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("Smooth", "Snappy", "Subtle", "Dynamic")) { st ->
                            FilterChip(selected = motionStyle == st, onClick = { motionStyle = st }, label = { Text(st) })
                        }
                    }
                    Text("Direction", style = MaterialTheme.typography.labelLarge)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("Auto", "Right", "Left", "In-Place")) { dir ->
                            FilterChip(selected = direction == dir, onClick = { direction = dir }, label = { Text(dir) })
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Seamless loop cycle", style = MaterialTheme.typography.labelLarge)
                        Switch(checked = loop, onCheckedChange = { loop = it })
                    }
                }
            }

            // State-specific Output Panel
            when (aiState) {
                is AiAssistantState.Idle -> {
                    Button(
                        onClick = { triggerAiSubmit(prompt, false) },
                        colors = ButtonDefaults.buttonColors(containerColor = StudioEmerald, contentColor = Color(0xFF041F15)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(52.dp).testTag("ai_generate_button")
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            when {
                                InBetweenEngine.isInBetweenInstruction(prompt) -> "Generate In-Betweens"
                                animationMode == "KEEP_STROKES" -> "Animate My Drawing"
                                else -> "Generate AI Animation"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                is AiAssistantState.Analyzing -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = StudioViolet.copy(alpha = 0.14f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp), color = StudioEmerald, strokeWidth = 3.dp)
                            Spacer(modifier = Modifier.width(14.dp))
                            Column {
                                Text("Directing your animation with Gemini...", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Auto-sizing every move, impact flash, story beat & FX.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                is AiAssistantState.Clarification -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = StudioAmber.copy(alpha = 0.16f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Quick Clarification", style = MaterialTheme.typography.titleSmall, color = StudioAmber)
                            Text(aiState.question, style = MaterialTheme.typography.bodyMedium)
                            Button(
                                onClick = { triggerAiSubmit(prompt, false) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Generate with updated prompt")
                            }
                        }
                    }
                }

                is AiAssistantState.Error -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("AI Generation Error", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onErrorContainer)
                            Text(aiState.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
                            Button(onClick = { triggerAiSubmit(prompt, false) }) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Retry")
                            }
                        }
                    }
                }

                is AiAssistantState.Preview -> {
                    val plan = aiState.plan
                    val promptChanged = prompt.trim().isNotEmpty() && prompt.trim() != lastSubmittedPrompt
                    val betweenRange = plan.insertBetweenRange
                    val previewFrames = remember(plan, betweenRange, scene.frames) {
                        if (betweenRange != null && scene.frames.size >= 2) {
                            val fromF = scene.frames.getOrNull(betweenRange.first)
                            val toF = scene.frames.getOrNull(betweenRange.second)
                            buildList {
                                if (fromF != null) add(fromF)
                                addAll(plan.generatedFrames)
                                if (toF != null) add(toF)
                            }
                        } else {
                            plan.generatedFrames
                        }
                    }
                    val previewFps = (plan.suggestedFps ?: scene.fps).coerceIn(4, 30)
                    var previewIndex by remember(plan, previewFrames.size) { mutableIntStateOf(0) }
                    LaunchedEffect(plan, previewFrames.size, previewFps) {
                        if (previewFrames.size <= 1) return@LaunchedEffect
                        var nextDeadlineNs = System.nanoTime()
                        while (true) {
                            val current = previewFrames.getOrNull(previewIndex)
                            val mul = current?.durationMultiplier?.coerceIn(1, 6) ?: 1
                            nextDeadlineNs += (1_000_000_000L / previewFps) * mul
                            val waitMs = ((nextDeadlineNs - System.nanoTime()) / 1_000_000L).coerceAtLeast(16L)
                            delay(waitMs)
                            if (System.nanoTime() - nextDeadlineNs > 250_000_000L) {
                                nextDeadlineNs = System.nanoTime()
                            }
                            previewIndex = (previewIndex + 1) % previewFrames.size.coerceAtLeast(1)
                        }
                    }

                    // Always allow running a fresh edited/library prompt without clinging to previous plan
                    if (promptChanged) {
                        Button(
                            onClick = { triggerAiSubmit(prompt, false) },
                            colors = ButtonDefaults.buttonColors(containerColor = StudioCyan, contentColor = Color(0xFF041A24)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().testTag("ai_generate_new_button")
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Generate New Prompt", fontWeight = FontWeight.Bold)
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(plan.actionSummary, style = MaterialTheme.typography.titleMedium, color = StudioEmerald, modifier = Modifier.weight(1f))
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (plan.validation.qualityScore >= 85) StudioEmerald.copy(alpha = 0.2f) else StudioAmber.copy(alpha = 0.2f)
                                ) {
                                    Text(
                                        "QC ${plan.validation.qualityScore}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (plan.validation.qualityScore >= 85) StudioEmerald else StudioAmber,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    "F${previewIndex + 1}/${previewFrames.size}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = StudioAmber
                                )
                            }

                            if (betweenRange != null || plan.isStorySequence || plan.usedProFighterEngine || plan.hasOpponent || plan.fxCount > 0) {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (betweenRange != null) {
                                        item {
                                            Surface(shape = RoundedCornerShape(6.dp), color = StudioCyan.copy(alpha = 0.22f)) {
                                                Text(
                                                    "In-Between Insert (F${betweenRange.first + 1} → F${betweenRange.second + 1})",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = StudioCyan,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                                )
                                            }
                                        }
                                    }
                                    if (plan.isStorySequence) {
                                        item {
                                            val durationSec = String.format("%.1f", plan.generatedFrames.size / previewFps.toFloat())
                                            Surface(shape = RoundedCornerShape(6.dp), color = StudioViolet.copy(alpha = 0.25f)) {
                                                Text(
                                                    "Story (${plan.storyBeatsSummary.size} beats • ~${durationSec}s @ ${previewFps}fps)",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                                )
                                            }
                                        }
                                    }
                                    if (plan.usedProFighterEngine) {
                                        item {
                                            Surface(shape = RoundedCornerShape(6.dp), color = StudioEmerald.copy(alpha = 0.2f)) {
                                                Text("Pro 2-Bone", style = MaterialTheme.typography.labelSmall, color = StudioEmerald, modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp))
                                            }
                                        }
                                    }
                                    if (plan.hasOpponent) {
                                        item {
                                            Surface(shape = RoundedCornerShape(6.dp), color = StudioCyan.copy(alpha = 0.2f)) {
                                                Text("2 Fighters", style = MaterialTheme.typography.labelSmall, color = StudioCyan, modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp))
                                            }
                                        }
                                    }
                                    if (plan.fxCount > 0) {
                                        item {
                                            Surface(shape = RoundedCornerShape(6.dp), color = StudioAmber.copy(alpha = 0.2f)) {
                                                Text("${plan.fxCount} FX Synced", style = MaterialTheme.typography.labelSmall, color = StudioAmber, modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp))
                                            }
                                        }
                                    }
                                }
                            }

                            if (plan.storyBeatsSummary.isNotEmpty()) {
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.testTag("ai_story_beats_row")
                                ) {
                                    items(plan.storyBeatsSummary.size) { idx ->
                                        val beatLabel = plan.storyBeatsSummary[idx]
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = StudioEmerald.copy(alpha = 0.16f)
                                            ) {
                                                Text(
                                                    beatLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = StudioEmerald,
                                                    fontWeight = FontWeight.SemiBold,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                            if (idx < plan.storyBeatsSummary.lastIndex) {
                                                Text(
                                                    "→",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = StudioCyan
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            val previewBgColor = Color((plan.suggestedBackgroundColorArgb ?: scene.backgroundColorArgb).toInt())
                            val previewAspect = if (plan.suggestedBackgroundColorArgb != null) {
                                16f / 9f
                            } else {
                                (scene.canvasWidth.toFloat() / scene.canvasHeight.toFloat()).coerceIn(0.8f, 1.8f)
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(previewAspect)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(previewBgColor)
                                    .border(1.5.dp, StudioEmerald, RoundedCornerShape(12.dp))
                            ) {
                                val pf = previewFrames.getOrNull(previewIndex)
                                if (pf != null) {
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        drawAnimationFrame(
                                            frame = pf,
                                            bitmapCache = bitmapCache,
                                            effects = if (betweenRange == null) plan.generatedEffects else emptyList(),
                                            frameIndex = previewIndex
                                        )
                                    }
                                }
                            }

                            Text(plan.interpretation, style = MaterialTheme.typography.bodySmall)
                            if (plan.motionPlanSummary.isNotBlank()) {
                                Text(
                                    "${plan.generatedFrames.size} smooth frames: ${plan.motionPlanSummary}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StudioCyan
                                )
                            }
                            if (plan.validation.warnings.isNotEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = StudioAmber.copy(alpha = 0.14f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        plan.validation.warnings.joinToString(" • "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = StudioAmber,
                                        modifier = Modifier.padding(8.dp)
                                    )
                                }
                            }
                            if (plan.detectedParts.isNotEmpty()) {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(plan.detectedParts) { part ->
                                        val label = if (!part.parentName.isNullOrBlank()) {
                                            "${part.name} → ${part.parentName} (${part.strokeIds.size})"
                                        } else {
                                            "${part.name} (${part.strokeIds.size})"
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = StudioViolet.copy(alpha = 0.2f)
                                        ) {
                                            Text(
                                                label,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = refinement,
                                onValueChange = { refinement = it },
                                label = { Text("Refinement tweak (optional)") },
                                placeholder = { Text("e.g., Make it faster, switch to left, add lightning") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("ai_refinement_input")
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Button(
                                    onClick = { onAccept(false) },
                                    colors = ButtonDefaults.buttonColors(containerColor = StudioEmerald, contentColor = Color(0xFF041F15)),
                                    modifier = Modifier.weight(1f).testTag("ai_accept_append_button")
                                ) {
                                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        if (betweenRange != null) {
                                            "Insert Between F${betweenRange.first + 1} & F${betweenRange.second + 1}"
                                        } else {
                                            "Append"
                                        }
                                    )
                                }
                                if (betweenRange == null) {
                                    OutlinedButton(
                                        onClick = { onAccept(true) },
                                        modifier = Modifier.weight(1f).testTag("ai_accept_replace_button")
                                    ) {
                                        Text("Replace")
                                    }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(
                                    onClick = {
                                        val isTweak = refinement.isNotBlank()
                                        val nextPrompt = refinement.trim().ifBlank { prompt }
                                        refinement = ""
                                        triggerAiSubmit(nextPrompt, isTweak)
                                    },
                                    modifier = Modifier.weight(1f).testTag("ai_regenerate_button")
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (refinement.isNotBlank()) "Apply Tweak" else "Regenerate")
                                }
                                OutlinedButton(
                                    onClick = onReject,
                                    modifier = Modifier.weight(1f).testTag("ai_reject_button")
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Reject")
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showCustomizeStickmanDialog) {
        CustomizeStickmanDialog(
            withBands = withBands,
            onWithBandsChange = { withBands = it },
            heroColor = heroColor,
            onHeroColorChange = { heroColor = it },
            bandColorArgb = bandColorArgb,
            onBandColorChange = { bandColorArgb = it },
            rivalColor = rivalColor,
            onRivalColorChange = { rivalColor = it },
            onDismiss = { showCustomizeStickmanDialog = false },
            onConfirm = {
                showCustomizeStickmanDialog = false
                lastSubmittedPrompt = pendingPromptText.trim()
                onGenerate(pendingPromptText, buildCurrentSettings(), pendingIsTweak)
            }
        )
    }
}

@Composable
private fun CustomizeStickmanDialog(
    withBands: Boolean,
    onWithBandsChange: (Boolean) -> Unit,
    heroColor: StickmanArtEngine.StickmanColorOption,
    onHeroColorChange: (StickmanArtEngine.StickmanColorOption) -> Unit,
    bandColorArgb: Long,
    onBandColorChange: (Long) -> Unit,
    rivalColor: StickmanArtEngine.StickmanColorOption,
    onRivalColorChange: (StickmanArtEngine.StickmanColorOption) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("ai_stickman_customize_dialog"),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Stickman Style & Color", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Choose bands or simple stickman & pick your colors before generating.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Stickman Gear", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        onClick = { onWithBandsChange(true) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (withBands) StudioEmerald.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant,
                        border = androidx.compose.foundation.BorderStroke(
                            width = if (withBands) 1.5.dp else 1.dp,
                            color = if (withBands) StudioEmerald else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("stickman_mode_bands")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("With Bands", style = MaterialTheme.typography.titleSmall, color = if (withBands) StudioEmerald else MaterialTheme.colorScheme.onSurface)
                            Text("Headband, belt & wraps", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Surface(
                        onClick = { onWithBandsChange(false) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (!withBands) StudioCyan.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant,
                        border = androidx.compose.foundation.BorderStroke(
                            width = if (!withBands) 1.5.dp else 1.dp,
                            color = if (!withBands) StudioCyan else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("stickman_mode_simple")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("Simple Stickman", style = MaterialTheme.typography.titleSmall, color = if (!withBands) StudioCyan else MaterialTheme.colorScheme.onSurface)
                            Text("Clean classic silhouette", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                Text("Hero Color (${heroColor.label})", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(StickmanArtEngine.StickmanColorOption.entries) { opt ->
                        ColorSwatchCircle(
                            colorArgb = opt.bodyArgb,
                            selected = heroColor == opt,
                            label = "Hero stickman color ${opt.label}",
                            tag = "hero_color_${opt.name.lowercase()}",
                            onClick = { onHeroColorChange(opt) }
                        )
                    }
                }

                if (withBands) {
                    Text("Band Color", style = MaterialTheme.typography.labelLarge)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(BAND_COLOR_CHOICES) { (label, argb) ->
                            ColorSwatchCircle(
                                colorArgb = argb,
                                selected = bandColorArgb == argb,
                                label = "Band color $label",
                                tag = "band_color_${label.lowercase()}",
                                onClick = { onBandColorChange(argb) }
                            )
                        }
                    }
                }

                Text("Fighter 2 Color (${rivalColor.label})", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(StickmanArtEngine.StickmanColorOption.entries) { opt ->
                        ColorSwatchCircle(
                            colorArgb = opt.bodyArgb,
                            selected = rivalColor == opt,
                            label = "Fighter 2 color ${opt.label}",
                            tag = "rival_color_${opt.name.lowercase()}",
                            onClick = { onRivalColorChange(opt) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = StudioEmerald, contentColor = Color(0xFF041F15)),
                modifier = Modifier.testTag("stickman_dialog_confirm")
            ) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Generate", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("stickman_dialog_cancel")
            ) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun ColorSwatchCircle(
    colorArgb: Long,
    selected: Boolean,
    label: String,
    tag: String,
    onClick: () -> Unit
) {
    val fillColor = Color(colorArgb.toInt())
    val checkColor = if (colorArgb == 0xFFF8FAFC || colorArgb == 0xFFF59E0BL) Color(0xFF0F172A) else Color.White
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(48.dp)
            .clip(CircleShape)
            .semantics { contentDescription = label }
            .clickable(role = Role.RadioButton, onClick = onClick)
            .testTag(tag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(fillColor)
                .border(
                    width = if (selected) 2.5.dp else 1.dp,
                    color = if (selected) StudioEmerald else Color.Gray.copy(alpha = 0.5f),
                    shape = CircleShape
                )
        ) {
            if (selected) {
                Icon(
                    Icons.Filled.Check,
                    contentDescription = null,
                    tint = checkColor,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
