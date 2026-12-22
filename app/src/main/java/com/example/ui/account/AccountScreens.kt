package com.example.ui.account

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.CanvasPreset
import com.example.data.UserNotification
import com.example.data.UserProfile
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioViolet
import com.example.viewmodel.CloudState

@Composable
fun NotificationsScreen(
    notificationsState: CloudState<List<UserNotification>>,
    onMarkRead: (String, Boolean) -> Unit,
    onDelete: (String) -> Unit,
    onMarkAllRead: (List<UserNotification>) -> Unit
) {
    val list = (notificationsState as? CloudState.Success)?.data.orEmpty()
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("ACTIVITY", style = MaterialTheme.typography.labelSmall, color = StudioCyan)
                    Text("Notifications", style = MaterialTheme.typography.headlineLarge)
                }
                if (list.any { !it.read }) {
                    TextButton(onClick = { onMarkAllRead(list) }) {
                        Icon(Icons.Filled.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Mark all")
                    }
                }
            }
        }
        when (notificationsState) {
            is CloudState.Loading -> item { Text("Loading...", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            is CloudState.Error -> item { Text(notificationsState.message, color = MaterialTheme.colorScheme.error) }
            is CloudState.Success -> {
                if (list.isEmpty()) {
                    item {
                        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Filled.Notifications, contentDescription = null, tint = StudioViolet, modifier = Modifier.size(36.dp))
                                Spacer(Modifier.height(8.dp))
                                Text("You're all caught up", style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    }
                } else {
                    items(list, key = { it.id }) { notif ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (notif.read) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    if (notif.kind == "AI") Icons.Filled.AutoAwesome else Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = if (notif.kind == "AI") StudioEmerald else StudioAmber,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(notif.title, style = MaterialTheme.typography.titleSmall)
                                    Text(notif.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (!notif.read) {
                                    TextButton(onClick = { onMarkRead(notif.id, true) }) { Text("Read") }
                                }
                                IconButton(onClick = { onDelete(notif.id) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ProfileScreen(
    profileState: CloudState<UserProfile?>,
    projectCount: Int,
    assetCount: Int,
    onSaveProfile: (username: String, displayName: String, bio: String) -> Unit,
    onNavigateSettings: () -> Unit
) {
    val profile = (profileState as? CloudState.Success)?.data
    var username by remember(profile?.username) { mutableStateOf(profile?.username ?: "") }
    var displayName by remember(profile?.displayName) { mutableStateOf(profile?.displayName ?: "") }
    var bio by remember(profile?.bio) { mutableStateOf(profile?.bio ?: "") }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("ACCOUNT", style = MaterialTheme.typography.labelSmall, color = StudioCyan)
                    Text("Creator Profile", style = MaterialTheme.typography.headlineLarge)
                }
                IconButton(onClick = onNavigateSettings) {
                    Icon(Icons.Filled.Settings, contentDescription = "Open settings")
                }
            }
        }
        item {
            Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = CircleShape, color = StudioViolet, modifier = Modifier.size(58.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Text((displayName.ifBlank { "A" }).take(1).uppercase(), style = MaterialTheme.typography.headlineMedium, color = androidx.compose.ui.graphics.Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(displayName.ifBlank { "Animator" }, style = MaterialTheme.typography.titleLarge)
                        Text("@${username.ifBlank { "creator" }}", style = MaterialTheme.typography.labelMedium, color = StudioCyan)
                    }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.weight(1f)) {
                    Column(Modifier.padding(14.dp)) {
                        Text("$projectCount", style = MaterialTheme.typography.headlineMedium, color = StudioViolet)
                        Text("Saved Projects", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.weight(1f)) {
                    Column(Modifier.padding(14.dp)) {
                        Text("$assetCount", style = MaterialTheme.typography.headlineMedium, color = StudioEmerald)
                        Text("Library Assets", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        item {
            Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Edit Profile", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(value = displayName, onValueChange = { displayName = it }, label = { Text("Display Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("Username") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = bio, onValueChange = { bio = it }, label = { Text("Bio") }, minLines = 2, maxLines = 3, modifier = Modifier.fillMaxWidth())
                    Button(
                        onClick = { onSaveProfile(username, displayName, bio) },
                        colors = ButtonDefaults.buttonColors(containerColor = StudioViolet),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Save Profile") }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    profileState: CloudState<UserProfile?>,
    darkTheme: Boolean,
    onSavePreferences: (fps: Int, preset: String, onionOpacity: Float, darkTheme: Boolean, autoSave: Boolean) -> Unit
) {
    val profile = (profileState as? CloudState.Success)?.data
    var fps by remember(profile?.preferredFps) { mutableIntStateOf((profile?.preferredFps ?: 12L).toInt()) }
    var preset by remember(profile?.defaultCanvasPreset) { mutableStateOf(profile?.defaultCanvasPreset ?: CanvasPreset.CLASSIC_4_3.name) }
    var onion by remember(profile?.onionSkinOpacity) { mutableFloatStateOf((profile?.onionSkinOpacity ?: 0.32).toFloat()) }
    var dark by remember(darkTheme) { mutableStateOf(darkTheme) }
    var autoSave by remember(profile?.autoSave) { mutableStateOf(profile?.autoSave ?: true) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column {
                Text("PREFERENCES", style = MaterialTheme.typography.labelSmall, color = StudioCyan)
                Text("Studio Settings", style = MaterialTheme.typography.headlineLarge)
            }
        }
        item {
            Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Dark Studio Theme", style = MaterialTheme.typography.titleSmall)
                        Switch(checked = dark, onCheckedChange = { dark = it })
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Auto-save prompts", style = MaterialTheme.typography.titleSmall)
                        Switch(checked = autoSave, onCheckedChange = { autoSave = it })
                    }
                    Text("Default Frame Rate: $fps FPS", style = MaterialTheme.typography.titleSmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf(6, 8, 12, 18, 24)) { v ->
                            FilterChip(selected = fps == v, onClick = { fps = v }, label = { Text("$v FPS") })
                        }
                    }
                    Text("Default Canvas Preset", style = MaterialTheme.typography.titleSmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(CanvasPreset.entries) { p ->
                            FilterChip(selected = preset == p.name, onClick = { preset = p.name }, label = { Text(p.label) })
                        }
                    }
                    Text("Onion Skin Opacity: ${(onion * 100).toInt()}%", style = MaterialTheme.typography.titleSmall)
                    Slider(value = onion, onValueChange = { onion = it }, valueRange = 0.08f..0.75f)
                    Button(
                        onClick = { onSavePreferences(fps, preset, onion, dark, autoSave) },
                        colors = ButtonDefaults.buttonColors(containerColor = StudioViolet),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Save Settings") }
                }
            }
        }
        item {
            Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Storage & AI Architecture", style = MaterialTheme.typography.titleSmall, color = StudioEmerald)
                    Text("Storage: Saved locally on this device (no sign-in required)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("AI Engine: Gemini multimodal motion rigging via Firebase AI Logic + App Check", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
