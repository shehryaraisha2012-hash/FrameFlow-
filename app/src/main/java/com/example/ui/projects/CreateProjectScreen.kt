package com.example.ui.projects

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.CanvasPreset
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioViolet
import kotlin.math.roundToInt

private val CANVAS_BG_SWATCHES = listOf(
    0xFFFFFFFF to "White",
    0xFFFBF6EE to "Paper",
    0xFFE2E8F0 to "Mist",
    0xFF1E293B to "Slate",
    0xFF0F172A to "Night"
)

private val PROJECT_CATEGORIES = listOf("Character", "Action", "FX", "Story", "Loop", "Sketch")

@Composable
fun CreateProjectScreen(
    defaultFps: Int,
    onBack: () -> Unit,
    onCreate: (
        title: String,
        description: String,
        category: String,
        preset: CanvasPreset,
        fps: Int,
        backgroundColorArgb: Long,
        openInStudio: Boolean
    ) -> Unit
) {
    BackHandler { onBack() }

    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Character") }
    var preset by remember { mutableStateOf(CanvasPreset.HD_16_9) }
    var fps by remember { mutableIntStateOf(defaultFps.coerceIn(4, 30)) }
    var backgroundArgb by remember { mutableLongStateOf(0xFFFFFFFF) }

    val resolvedTitle = title.trim().ifBlank { "Untitled Animation" }
    val previewAspect = (preset.width.toFloat() / preset.height.toFloat()).coerceIn(0.56f, 1.85f)
    val isLightBg = backgroundArgb in listOf(0xFFFFFFFFL, 0xFFFBF6EEL, 0xFFE2E8F0L)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top Header with side Save action
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("create_project_back")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close")
                }
                Column(modifier = Modifier.weight(1f).padding(horizontal = 4.dp)) {
                    Text(
                        "New Project",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "Starts with a blank canvas",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    onClick = {
                        onCreate(
                            resolvedTitle,
                            description.trim(),
                            category,
                            preset,
                            fps,
                            backgroundArgb,
                            false
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .padding(end = 6.dp)
                        .testTag("create_project_save_only")
                ) {
                    Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save")
                }
            }
        }

        // Form Body
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Live Canvas Preview Card
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xFF0A0E16),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize().padding(18.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .aspectRatio(previewAspect)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(backgroundArgb.toInt()))
                                .border(1.5.dp, Color(0xFF334155), RoundedCornerShape(10.dp))
                        ) {
                            Surface(
                                color = if (isLightBg) Color(0x180F172A) else Color(0x28FFFFFF),
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp)
                            ) {
                                Text(
                                    "${preset.width}×${preset.height} • $fps FPS",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isLightBg) Color(0xFF334155) else Color(0xFFE2E8F0),
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Name & Notes
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "PROJECT DETAILS",
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioCyan
                    )
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it.take(80) },
                        label = { Text("Project name") },
                        placeholder = { Text("Untitled Animation") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("new_project_title_input")
                    )
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it.take(240) },
                        label = { Text("Notes (optional)") },
                        placeholder = { Text("Scene idea, timing, or style notes") },
                        maxLines = 3,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("new_project_notes_input")
                    )
                }
            }

            // Category
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "CATEGORY",
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioCyan
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(PROJECT_CATEGORIES) { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = { category = cat },
                                label = { Text(cat) }
                            )
                        }
                    }
                }
            }

            // Canvas Ratio & Size
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "CANVAS SIZE",
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioCyan
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CanvasPreset.entries.forEach { p ->
                            val selected = preset == p
                            val chipAspect = (p.width.toFloat() / p.height.toFloat()).coerceIn(0.6f, 1.8f)
                            Surface(
                                onClick = { preset = p },
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                modifier = Modifier
                                    .weight(1f)
                                    .border(
                                        width = if (selected) 2.dp else 1.dp,
                                        color = if (selected) StudioViolet else MaterialTheme.colorScheme.outlineVariant,
                                        shape = RoundedCornerShape(14.dp)
                                    )
                                    .testTag("canvas_preset_${p.name.lowercase()}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier.height(26.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .height(if (chipAspect >= 1f) (24f / chipAspect).dp.coerceAtLeast(13.dp) else 24.dp)
                                                .aspectRatio(chipAspect)
                                                .border(
                                                    width = 1.5.dp,
                                                    color = if (selected) StudioViolet else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    shape = RoundedCornerShape(4.dp)
                                                )
                                        )
                                    }
                                    Text(
                                        p.label.substringBefore(" "),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1
                                    )
                                    Text(
                                        "${p.width}×${p.height}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Background Color
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "BACKGROUND",
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioCyan
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CANVAS_BG_SWATCHES.forEach { (argb, label) ->
                            val selected = backgroundArgb == argb
                            val light = argb in listOf(0xFFFFFFFFL, 0xFFFBF6EEL, 0xFFE2E8F0L)
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clickable { backgroundArgb = argb }
                                    .padding(4.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(Color(argb.toInt()))
                                        .border(
                                            width = if (selected) 3.dp else 1.dp,
                                            color = if (selected) StudioViolet else MaterialTheme.colorScheme.outline,
                                            shape = CircleShape
                                        )
                                ) {
                                    if (selected) {
                                        Icon(
                                            Icons.Filled.Check,
                                            contentDescription = "Selected $label",
                                            tint = if (light) Color(0xFF0F172A) else Color.White,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Frame Rate
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Frame Rate",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                "$fps FPS",
                                style = MaterialTheme.typography.titleMedium,
                                color = StudioViolet,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Slider(
                            value = fps.toFloat(),
                            onValueChange = { fps = it.roundToInt().coerceIn(4, 30) },
                            valueRange = 4f..30f,
                            colors = SliderDefaults.colors(
                                thumbColor = StudioViolet,
                                activeTrackColor = StudioViolet
                            )
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(8, 12, 16, 24).forEach { v ->
                                FilterChip(
                                    selected = fps == v,
                                    onClick = { fps = v },
                                    label = { Text("$v fps") }
                                )
                            }
                        }
                        Text(
                            "12 FPS gives classic smooth hand-drawn motion.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Sticky Bottom Action Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        onCreate(
                            resolvedTitle,
                            description.trim(),
                            category,
                            preset,
                            fps,
                            backgroundArgb,
                            true
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StudioViolet),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("confirm_create_project_button")
                ) {
                    Icon(Icons.Filled.Brush, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Create & Start Drawing", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
