package com.example.ui.studio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.CharacterPart
import com.example.data.CharacterRig
import com.example.data.VectorStroke
import com.example.engine.CharacterRigEngine
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioViolet

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CharacterRigSheet(
    rig: CharacterRig?,
    layerStrokes: List<VectorStroke>,
    onDismiss: () -> Unit,
    onEnsureRig: () -> Unit,
    onCreatePart: (name: String, strokeIds: List<String>, parentPartId: String?) -> Unit,
    onRenamePart: (partId: String, newName: String) -> Unit,
    onDuplicatePart: (partId: String) -> Unit,
    onDeletePart: (partId: String) -> Unit,
    onReattachPart: (partId: String, newParentId: String?) -> Unit,
    onUpdatePivot: (partId: String, pivotX: Float, pivotY: Float) -> Unit,
    onToggleVisibility: (partId: String) -> Unit,
    onToggleLock: (partId: String) -> Unit,
    onSavePose: (poseName: String) -> Unit,
    onApplyPose: (poseName: String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var newPartName by remember { mutableStateOf("") }
    var selectedParentId by remember { mutableStateOf<String?>(null) }
    val pickedStrokeIds = remember { mutableStateListOf<String>() }
    var showCreateSection by remember { mutableStateOf(false) }
    var poseName by remember { mutableStateOf("") }
    var editingPartId by remember { mutableStateOf<String?>(null) }
    var renameDraft by remember { mutableStateOf("") }

    val sortedParts = remember(rig) { rig?.parts?.sortedBy { it.zOrder }.orEmpty() }
    val validation = remember(rig, layerStrokes) {
        rig?.let { CharacterRigEngine.validateRig(it, layerStrokes.map { s -> s.id }.toSet()) }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = rig?.name ?: "Character Rig",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "${sortedParts.size} rigged parts • hierarchical parent→child pivots",
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioCyan
                    )
                }
                if (rig == null) {
                    Button(onClick = onEnsureRig, modifier = Modifier.testTag("rig_init_button")) {
                        Text("Create Rig")
                    }
                } else {
                    Button(
                        onClick = { showCreateSection = !showCreateSection },
                        modifier = Modifier.testTag("rig_toggle_create_part")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Create Part")
                    }
                }
            }

            if (validation != null && (!validation.isValid || validation.warnings.isNotEmpty())) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (validation.isValid) StudioAmber.copy(alpha = 0.14f) else MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = (validation.errors + validation.warnings).firstOrNull().orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (validation.isValid) StudioAmber else MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            // Create Part Panel
            if (rig != null && showCreateSection) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Create Custom Body / Object Part", style = MaterialTheme.typography.titleSmall)
                        OutlinedTextField(
                            value = newPartName,
                            onValueChange = { newPartName = it },
                            label = { Text("Part name (e.g. sword, tail, left_hand)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("rig_part_name_input")
                        )
                        Text("Attach to parent part:", style = MaterialTheme.typography.labelSmall)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item {
                                FilterChip(
                                    selected = selectedParentId == null,
                                    onClick = { selectedParentId = null },
                                    label = { Text("Root (None)") }
                                )
                            }
                            items(sortedParts, key = { it.id }) { p ->
                                FilterChip(
                                    selected = selectedParentId == p.id,
                                    onClick = { selectedParentId = p.id },
                                    label = { Text(p.name) }
                                )
                            }
                        }
                        Text(
                            "Select strokes from active layer (${pickedStrokeIds.size} selected):",
                            style = MaterialTheme.typography.labelSmall
                        )
                        if (layerStrokes.isEmpty()) {
                            Text(
                                "Draw strokes on the active layer first to assign them to a part.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                layerStrokes.forEachIndexed { idx, s ->
                                    val selected = s.id in pickedStrokeIds
                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            if (selected) pickedStrokeIds.remove(s.id) else pickedStrokeIds.add(s.id)
                                        },
                                        label = { Text("#${idx + 1} (${s.id.take(5)})") }
                                    )
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                enabled = newPartName.isNotBlank() && pickedStrokeIds.isNotEmpty(),
                                onClick = {
                                    onCreatePart(newPartName.trim(), pickedStrokeIds.toList(), selectedParentId)
                                    newPartName = ""
                                    pickedStrokeIds.clear()
                                    showCreateSection = false
                                },
                                modifier = Modifier.testTag("rig_confirm_create_part")
                            ) {
                                Text("Add Part to Rig")
                            }
                            TextButton(onClick = { showCreateSection = false }) { Text("Cancel") }
                        }
                    }
                }
            }

            // Saved Poses Bar
            if (rig != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = poseName,
                                onValueChange = { poseName = it },
                                placeholder = { Text("Pose name") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            OutlinedButton(
                                onClick = {
                                    onSavePose(poseName.ifBlank { "Pose ${rig.poses.size + 1}" })
                                    poseName = ""
                                }
                            ) {
                                Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Save")
                            }
                        }
                        if (rig.poses.isNotEmpty()) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(rig.poses, key = { it.id }) { pose ->
                                    FilterChip(
                                        selected = false,
                                        onClick = { onApplyPose(pose.name) },
                                        label = { Text(pose.name) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider()

            // Parts List
            LazyColumn(
                modifier = Modifier.fillMaxWidth().height(290.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (sortedParts.isEmpty()) {
                    item {
                        Text(
                            "No rigged parts yet. Tap \"Create Rig\" or let the AI Assistant rig your character automatically.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    }
                } else {
                    items(sortedParts, key = { it.id }) { part ->
                        PartEditorCard(
                            part = part,
                            allParts = sortedParts,
                            isRenaming = editingPartId == part.id,
                            renameDraft = renameDraft,
                            onStartRename = {
                                editingPartId = part.id
                                renameDraft = part.name
                            },
                            onRenameDraftChange = { renameDraft = it },
                            onCommitRename = {
                                if (renameDraft.isNotBlank()) onRenamePart(part.id, renameDraft.trim())
                                editingPartId = null
                            },
                            onDuplicate = { onDuplicatePart(part.id) },
                            onDelete = { onDeletePart(part.id) },
                            onReattach = { newPid -> onReattachPart(part.id, newPid) },
                            onUpdatePivot = { px, py -> onUpdatePivot(part.id, px, py) },
                            onToggleVisibility = { onToggleVisibility(part.id) },
                            onToggleLock = { onToggleLock(part.id) }
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun PartEditorCard(
    part: CharacterPart,
    allParts: List<CharacterPart>,
    isRenaming: Boolean,
    renameDraft: String,
    onStartRename: () -> Unit,
    onRenameDraftChange: (String) -> Unit,
    onCommitRename: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onReattach: (String?) -> Unit,
    onUpdatePivot: (Float, Float) -> Unit,
    onToggleVisibility: () -> Unit,
    onToggleLock: () -> Unit
) {
    var parentMenuOpen by remember { mutableStateOf(false) }
    val parentLabel = allParts.firstOrNull { it.id == part.parentPartId }?.name ?: "Root"

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isRenaming) {
                    OutlinedTextField(
                        value = renameDraft,
                        onValueChange = onRenameDraftChange,
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onCommitRename) { Text("OK") }
                } else {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = part.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${part.strokeIds.size} stroke(s) • parent: $parentLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (part.parentPartId == null) StudioEmerald else StudioViolet
                        )
                    }
                    TextButton(onClick = onStartRename) { Text("Rename") }
                }
                IconButton(onClick = onToggleVisibility) {
                    Icon(
                        if (part.visible) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                        contentDescription = "Toggle part visibility",
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = onToggleLock) {
                    Icon(
                        if (part.locked) Icons.Filled.Lock else Icons.Filled.LockOpen,
                        contentDescription = "Toggle part lock",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    onClick = { parentMenuOpen = true },
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = "Parent: $parentLabel",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                    DropdownMenu(expanded = parentMenuOpen, onDismissRequest = { parentMenuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Detach (Root)") },
                            leadingIcon = { Icon(Icons.Filled.LinkOff, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            onClick = { parentMenuOpen = false; onReattach(null) }
                        )
                        allParts.filter { it.id != part.id }.forEach { candidate ->
                            DropdownMenuItem(
                                text = { Text(candidate.name) },
                                onClick = { parentMenuOpen = false; onReattach(candidate.id) }
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                IconButton(onClick = onDuplicate) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = "Duplicate part", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete part safely", tint = Color(0xFFEF4444), modifier = Modifier.size(18.dp))
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Pivot X", style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(46.dp))
                Slider(
                    value = part.pivotX,
                    onValueChange = { onUpdatePivot(it, part.pivotY) },
                    valueRange = 0f..1f,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Pivot Y", style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(46.dp))
                Slider(
                    value = part.pivotY,
                    onValueChange = { onUpdatePivot(part.pivotX, it) },
                    valueRange = 0f..1f,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
