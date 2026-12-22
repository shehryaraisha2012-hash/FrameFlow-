package com.example.ui.assets

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AssetCategories
import com.example.data.LibraryAssetItem
import com.example.studio.drawAnimationFrame
import com.example.studio.drawVectorStroke
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioViolet
import kotlinx.coroutines.delay

enum class AssetSort(val label: String) {
    NEWEST("Newest"),
    OLDEST("Oldest"),
    ALPHA("A–Z"),
    RECENT("Recently Used")
}

@Composable
fun AssetLibraryScreen(
    assets: List<LibraryAssetItem>,
    bitmapCache: Map<String, Bitmap?>,
    onAddToStudio: (LibraryAssetItem) -> Unit,
    onToggleFavorite: (LibraryAssetItem) -> Unit,
    onUploadImage: (Uri, String, String, String, (Boolean, String?) -> Unit) -> Unit = { _, _, _, _, _ -> },
    @Suppress("UNUSED_PARAMETER") onRenameAsset: (String, String) -> Unit = { _, _ -> },
    onDeleteAsset: (String) -> Unit = {}
) {
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(AssetCategories.ALL) }
    var selectedFileType by remember { mutableStateOf("ALL") }
    var selectedSort by remember { mutableStateOf(AssetSort.ALPHA) }
    var previewAsset by remember { mutableStateOf<LibraryAssetItem?>(null) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val defaultName = "Imported ${(System.currentTimeMillis() % 1000)}"
            onUploadImage(uri, defaultName, AssetCategories.USER_UPLOADS, "imported, custom") { _, _ -> }
        }
    }

    val filtered = remember(assets, query, selectedCategory, selectedFileType, selectedSort) {
        val q = query.trim().lowercase()
        assets.filter { item ->
            val catMatch = when (selectedCategory) {
                AssetCategories.ALL -> true
                AssetCategories.FAVOURITES -> item.isFavorite
                AssetCategories.RECENTLY_USED -> item.lastUsedMillis > 0L
                else -> item.category == selectedCategory
            }
            val typeMatch = selectedFileType == "ALL" || item.fileType == selectedFileType
            val qMatch = q.isEmpty() ||
                item.name.lowercase().contains(q) ||
                item.description.lowercase().contains(q) ||
                item.keywords.any { it.lowercase().contains(q) } ||
                item.category.lowercase().contains(q)
            catMatch && typeMatch && qMatch
        }.let { list ->
            when (selectedSort) {
                AssetSort.NEWEST -> list.sortedByDescending { it.createdMillis }
                AssetSort.OLDEST -> list.sortedBy { it.createdMillis }
                AssetSort.ALPHA -> list.sortedBy { it.name.lowercase() }
                AssetSort.RECENT -> list.sortedByDescending { it.lastUsedMillis }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("ASSET LIBRARY", style = MaterialTheme.typography.labelSmall, color = StudioCyan)
                Text("${filtered.size} Assets", style = MaterialTheme.typography.headlineLarge)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (query.isNotBlank() || selectedCategory != AssetCategories.ALL || selectedFileType != "ALL") {
                    TextButton(onClick = {
                        query = ""
                        selectedCategory = AssetCategories.ALL
                        selectedFileType = "ALL"
                    }) {
                        Text("Clear")
                    }
                }
                Button(
                    onClick = {
                        imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StudioEmerald, contentColor = Color(0xFF041F15)),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("asset_import_button")
                ) {
                    Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Import")
                }
            }
        }

        // Search bar
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search punches, characters, FX, keywords...") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Filled.Clear, contentDescription = "Clear search")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .testTag("asset_search_input")
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Category chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(AssetCategories.filterTabs) { cat ->
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { selectedCategory = cat },
                    label = { Text(cat) }
                )
            }
        }

        // File-type + Sort row
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(listOf("ALL", "VECTOR", "PRESET")) { ft ->
                FilterChip(
                    selected = selectedFileType == ft,
                    onClick = { selectedFileType = ft },
                    label = { Text(ft) }
                )
            }
            items(AssetSort.entries) { s ->
                FilterChip(
                    selected = selectedSort == s,
                    onClick = { selectedSort = s },
                    label = { Text(s.label) }
                )
            }
        }

        // Asset Grid
        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("No matching assets", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "Try clearing filters or browsing another built-in collection.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 156.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filtered, key = { it.id }) { asset ->
                    AssetCard(
                        asset = asset,
                        bitmap = bitmapCache[asset.id],
                        onPreview = { previewAsset = asset },
                        onAdd = { onAddToStudio(asset) },
                        onToggleFavorite = { onToggleFavorite(asset) }
                    )
                }
            }
        }
    }

    // Preview Modal (animates presets live!)
    previewAsset?.let { asset ->
        val presetScene = remember(asset.id) { if (asset.isAnimatedPreset) asset.buildPresetScene() else null }
        var previewFrameIdx by remember(asset.id) { mutableIntStateOf(0) }
        LaunchedEffect(presetScene) {
            if (presetScene != null && presetScene.frames.size > 1) {
                while (true) {
                    val f = presetScene.frames.getOrNull(previewFrameIdx)
                    val mult = f?.durationMultiplier?.coerceIn(1, 6) ?: 1
                    delay(((1000L / presetScene.fps.coerceIn(6, 20)) * mult).coerceAtLeast(50L))
                    previewFrameIdx = (previewFrameIdx + 1) % presetScene.frames.size
                }
            }
        }
        val bgColor = if (presetScene != null) Color(presetScene.backgroundColorArgb.toInt())
        else Color(asset.previewBgColorArgb.toInt())

        AlertDialog(
            onDismissRequest = { previewAsset = null },
            title = { Text(asset.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(if (asset.isAnimatedPreset) 16f / 9f else 1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(bgColor)
                    ) {
                        if (presetScene != null) {
                            val pf = presetScene.frames.getOrNull(previewFrameIdx)
                            if (pf != null) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    drawAnimationFrame(
                                        frame = pf,
                                        bitmapCache = bitmapCache,
                                        effects = presetScene.effects,
                                        frameIndex = previewFrameIdx
                                    )
                                }
                            }
                        } else {
                            AssetThumbnail(asset = asset, bitmap = bitmapCache[asset.id], modifier = Modifier.fillMaxSize().padding(12.dp))
                        }
                    }
                    Text(
                        if (asset.isAnimatedPreset) "${asset.category} • ${asset.presetFrameCount} frames @ ${asset.presetFps} FPS (Live Preview)"
                        else "${asset.category} • ${asset.fileType}",
                        style = MaterialTheme.typography.labelMedium,
                        color = StudioCyan
                    )
                    if (asset.description.isNotBlank()) {
                        Text(asset.description, style = MaterialTheme.typography.bodySmall)
                    }
                    if (asset.keywords.isNotEmpty()) {
                        Text("Tags: ${asset.keywords.joinToString(", ")}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (!asset.isBuiltIn) {
                        OutlinedButton(
                            onClick = { onDeleteAsset(asset.id); previewAsset = null },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Delete Imported Asset", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { onAddToStudio(asset); previewAsset = null }) {
                    Text(if (asset.isAnimatedPreset) "Import Preset" else "Add to Studio")
                }
            },
            dismissButton = {
                TextButton(onClick = { previewAsset = null }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun AssetCard(
    asset: LibraryAssetItem,
    bitmap: Bitmap?,
    onPreview: () -> Unit,
    onAdd: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    Surface(
        onClick = onPreview,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.15f)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(asset.previewBgColorArgb.toInt()))
            ) {
                AssetThumbnail(asset = asset, bitmap = bitmap, modifier = Modifier.fillMaxSize().padding(if (asset.isAnimatedPreset || asset.category == AssetCategories.BACKGROUNDS) 0.dp else 8.dp))
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier.align(Alignment.TopEnd)
                ) {
                    Icon(
                        if (asset.isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = "Toggle favourite",
                        tint = if (asset.isFavorite) StudioAmber else Color(0xFF64748B),
                        modifier = Modifier.size(20.dp)
                    )
                }
                Surface(
                    color = if (asset.isAnimatedPreset) StudioEmerald else Color(0xCC0B0E14),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.align(Alignment.BottomStart).padding(6.dp)
                ) {
                    Text(
                        if (asset.isAnimatedPreset) "${asset.presetFrameCount}f PRESET" else asset.fileType,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (asset.isAnimatedPreset) Color(0xFF041F15) else Color.White,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
            }
            Column(modifier = Modifier.padding(start = 10.dp, end = 10.dp, bottom = 8.dp)) {
                Text(asset.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(asset.category, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = onAdd,
                    colors = ButtonDefaults.buttonColors(containerColor = if (asset.isAnimatedPreset) StudioEmerald else StudioViolet, contentColor = if (asset.isAnimatedPreset) Color(0xFF041F15) else Color.White),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier.fillMaxWidth().height(36.dp)
                ) {
                    Icon(if (asset.isAnimatedPreset) Icons.Filled.MovieCreation else Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (asset.isAnimatedPreset) "Import" else "Add", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
fun AssetThumbnail(asset: LibraryAssetItem, bitmap: Bitmap?, modifier: Modifier = Modifier) {
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = asset.name,
            contentScale = ContentScale.Fit,
            modifier = modifier
        )
    } else {
        Canvas(modifier = modifier) {
            asset.vectorStrokes.forEach { stroke ->
                drawVectorStroke(stroke)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssetPickerSheet(
    assets: List<LibraryAssetItem>,
    bitmapCache: Map<String, Bitmap?>,
    onDismiss: () -> Unit,
    onSelectAsset: (LibraryAssetItem) -> Unit,
    onToggleFavorite: (LibraryAssetItem) -> Unit = {},
    onImportImageUri: ((Uri) -> Unit)? = null
) {
    var selectedCat by remember { mutableStateOf(AssetCategories.ALL) }
    var search by remember { mutableStateOf("") }
    val pickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null && onImportImageUri != null) {
            onImportImageUri(uri)
            onDismiss()
        }
    }
    val filtered = remember(assets, selectedCat, search) {
        val q = search.trim().lowercase()
        assets.filter { item ->
            val catOk = when (selectedCat) {
                AssetCategories.ALL -> true
                AssetCategories.FAVOURITES -> item.isFavorite
                AssetCategories.RECENTLY_USED -> item.lastUsedMillis > 0L
                else -> item.category == selectedCat
            }
            val qOk = q.isEmpty() ||
                item.name.lowercase().contains(q) ||
                item.keywords.any { it.lowercase().contains(q) }
            catOk && qOk
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Assets & Presets", style = MaterialTheme.typography.titleLarge)
                    Text("Tap any animation, FX, character, stage, or import your own image.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (onImportImageUri != null) {
                    Button(
                        onClick = {
                            pickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = StudioEmerald, contentColor = Color(0xFF041F15)),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Import")
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Search punches, FX, stickman, stages...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(AssetCategories.filterTabs) { cat ->
                    FilterChip(selected = selectedCat == cat, onClick = { selectedCat = cat }, label = { Text(cat) })
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(bottom = 28.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.height(340.dp)
            ) {
                items(filtered, key = { it.id }) { asset ->
                    Surface(
                        onClick = { onSelectAsset(asset) },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Column(
                            modifier = Modifier.padding(6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(asset.previewBgColorArgb.toInt()))
                            ) {
                                AssetThumbnail(asset = asset, bitmap = bitmapCache[asset.id], modifier = Modifier.fillMaxSize().padding(if (asset.isAnimatedPreset || asset.category == AssetCategories.BACKGROUNDS) 0.dp else 6.dp))
                                IconButton(
                                    onClick = { onToggleFavorite(asset) },
                                    modifier = Modifier.align(Alignment.TopEnd).size(32.dp)
                                ) {
                                    Icon(
                                        if (asset.isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                        contentDescription = "Favourite",
                                        tint = if (asset.isFavorite) StudioAmber else Color(0xFF94A3B8),
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                if (asset.isAnimatedPreset) {
                                    Surface(color = StudioEmerald, shape = RoundedCornerShape(4.dp), modifier = Modifier.align(Alignment.BottomStart).padding(3.dp)) {
                                        Text("${asset.presetFrameCount}f", style = MaterialTheme.typography.labelSmall, color = Color(0xFF041F15), modifier = Modifier.padding(horizontal = 3.dp, vertical = 1.dp))
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(asset.name, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}
