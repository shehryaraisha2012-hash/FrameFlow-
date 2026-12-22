package com.example.ui.explore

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AnimationProject
import com.example.data.AnimationScene
import com.example.data.ExploreCatalog
import com.example.data.ExploreCollection
import com.example.data.PublicShowcase
import com.example.data.SceneSerializer
import com.example.studio.drawAnimationFrame
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioViolet
import com.example.viewmodel.CloudState
import kotlinx.coroutines.delay

@Composable
fun ExploreCommunityScreen(
    showcasesState: CloudState<List<PublicShowcase>>,
    userProjects: List<AnimationProject>,
    likedIds: Set<String>,
    initialTab: Int = 0,
    onToggleLike: (PublicShowcase) -> Unit,
    onRemix: (PublicShowcase) -> Unit,
    onPublishProject: (AnimationProject) -> Unit,
    onStartStarter: () -> Unit,
    onOpenExploreScene: (title: String, scene: AnimationScene) -> Unit = { _, _ -> onStartStarter() }
) {
    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }
    var selectedCategory by remember { mutableStateOf("All") }
    var query by remember { mutableStateOf("") }

    val filteredCollections = remember(selectedCategory, query) {
        val q = query.trim().lowercase()
        ExploreCatalog.collections.filter { col ->
            val catOk = selectedCategory == "All" || col.category == selectedCategory
            val qOk = q.isEmpty() ||
                col.title.lowercase().contains(q) ||
                col.description.lowercase().contains(q) ||
                col.tags.any { it.lowercase().contains(q) }
            catOk && qOk
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column {
                Text(if (activeTab == 0) "EXPLORE LIBRARY" else "COMMUNITY", style = MaterialTheme.typography.labelSmall, color = StudioCyan)
                Text(if (activeTab == 0) "Collections & Presets" else "Creator Feed", style = MaterialTheme.typography.headlineLarge)
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = activeTab == 0, onClick = { activeTab = 0 }, label = { Text("Explore") })
                FilterChip(selected = activeTab == 1, onClick = { activeTab = 1 }, label = { Text("Community") })
            }
        }

        if (activeTab == 0) {
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search punch, jump, walk, FX, tags...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(ExploreCatalog.categories.filterNot { it == "Community" }) { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat) }
                        )
                    }
                }
            }

            // Highlight banner for Fighting Animations Coming Soon when viewing All or Fighting Animations
            if (selectedCategory == "All" || selectedCategory == "Fighting Animations") {
                item {
                    FightingComingSoonBanner()
                }
            }

            item {
                SpotlightCard(
                    imageRes = R.drawable.img_showcase_city,
                    badge = "OFFICIAL STUDY",
                    title = "Rooftop Leap — Onion Skin Study",
                    subtitle = "12 FPS dynamic arc jump with crisp cyan & amber motion trails.",
                    accent = StudioCyan,
                    onTry = {
                        val col = ExploreCatalog.collections.first { it.id == "col_high_jump" }
                        onOpenExploreScene(col.title, ExploreCatalog.buildDemoScene(col))
                    }
                )
            }

            items(filteredCollections, key = { it.id }) { col ->
                ExploreCollectionCard(
                    collection = col,
                    onRemix = {
                        onOpenExploreScene(col.title, ExploreCatalog.buildDemoScene(col))
                    }
                )
            }
        } else {
            if (userProjects.isNotEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Public, contentDescription = null, tint = StudioViolet, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Share a Project to Community", style = MaterialTheme.typography.titleSmall)
                            }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(userProjects.take(5), key = { it.id }) { proj ->
                                    OutlinedButton(onClick = { onPublishProject(proj) }) {
                                        Text("Publish \"${proj.title.take(16)}\"")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Text("Official Sample Showcase", style = MaterialTheme.typography.titleMedium, color = StudioEmerald)
            }
            items(ExploreCatalog.collections.filter { !it.isComingSoon }.take(4), key = { "sample_${it.id}" }) { col ->
                ExploreCollectionCard(
                    collection = col,
                    onRemix = {
                        onOpenExploreScene(col.title, ExploreCatalog.buildDemoScene(col))
                    }
                )
            }

            item {
                Text("Your Published Showcases", style = MaterialTheme.typography.titleMedium)
            }
            when (showcasesState) {
                is CloudState.Loading -> item {
                    Text("Loading showcases...", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                is CloudState.Error -> item {
                    Text(showcasesState.message, color = MaterialTheme.colorScheme.error)
                }
                is CloudState.Success -> {
                    if (showcasesState.data.isEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("No user showcases yet", style = MaterialTheme.typography.titleMedium)
                                    Spacer(Modifier.height(4.dp))
                                    Text("Publish any saved project from My Projects to feature it here alongside official samples.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    } else {
                        items(showcasesState.data, key = { it.id }) { sc ->
                            ShowcaseCard(
                                showcase = sc,
                                liked = sc.id in likedIds,
                                onLike = { onToggleLike(sc) },
                                onRemix = { onRemix(sc) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FightingComingSoonBanner() {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF2B1218),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFFEF4444).copy(alpha = 0.22f),
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Schedule, contentDescription = "Coming soon", tint = Color(0xFFFCA5A5))
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Fighting Animations", style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold)
                    Surface(color = StudioAmber, shape = RoundedCornerShape(6.dp)) {
                        Text("COMING SOON", style = MaterialTheme.typography.labelSmall, color = Color(0xFF1F1300), fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    "Multi-character combos, martial kicks, counters & hit-stop FX packs are in production. Preview teasers below.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFE2E8F0)
                )
            }
        }
    }
}

@Composable
private fun ExploreCollectionCard(
    collection: ExploreCollection,
    onRemix: () -> Unit
) {
    val scene = remember(collection.id) { ExploreCatalog.buildDemoScene(collection) }
    var frameIdx by remember(collection.id) { mutableIntStateOf(0) }
    LaunchedEffect(scene) {
        if (scene.frames.size > 1) {
            while (true) {
                val cur = scene.frames.getOrNull(frameIdx)
                val mul = cur?.durationMultiplier?.coerceIn(1, 6) ?: 1
                delay(((1000L / scene.fps.coerceIn(6, 20)) * mul).coerceAtLeast(50L))
                frameIdx = (frameIdx + 1) % scene.frames.size
            }
        }
    }

    val accent = runCatching { Color(android.graphics.Color.parseColor(collection.accentHex)) }.getOrDefault(StudioViolet)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(scene.backgroundColorArgb.toInt()))
            ) {
                val frame = scene.frames.getOrNull(frameIdx)
                if (frame != null) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawAnimationFrame(
                            frame = frame,
                            bitmapCache = emptyMap(),
                            effects = scene.effects,
                            frameIndex = frameIdx
                        )
                    }
                }
                Row(
                    modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(color = Color(0xCC0B0E14), shape = RoundedCornerShape(8.dp)) {
                        Row(modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Verified, contentDescription = null, tint = accent, modifier = Modifier.size(12.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(collection.category, style = MaterialTheme.typography.labelSmall, color = Color.White)
                        }
                    }
                    if (collection.isComingSoon) {
                        Surface(color = StudioAmber, shape = RoundedCornerShape(8.dp)) {
                            Text("COMING SOON", style = MaterialTheme.typography.labelSmall, color = Color(0xFF1F1300), fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp))
                        }
                    }
                }
                Surface(color = Color(0xCC0B0E14), shape = RoundedCornerShape(8.dp), modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp)) {
                    Text("${collection.frameCount}f • ${collection.fps} FPS • ${collection.difficulty}", style = MaterialTheme.typography.labelSmall, color = Color.White, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                }
            }

            Text(collection.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(collection.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(collection.tags) { tag ->
                    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(8.dp)) {
                        Text("#$tag", style = MaterialTheme.typography.labelSmall, color = StudioCyan, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                    }
                }
            }

            Button(
                onClick = onRemix,
                enabled = !collection.isComingSoon,
                colors = ButtonDefaults.buttonColors(containerColor = if (collection.isComingSoon) MaterialTheme.colorScheme.surfaceVariant else StudioViolet),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(if (collection.isComingSoon) Icons.Filled.Schedule else Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (collection.isComingSoon) "Coming Soon" else "Open Editable in Studio")
            }
        }
    }
}

@Composable
private fun SpotlightCard(
    imageRes: Int,
    badge: String,
    title: String,
    subtitle: String,
    accent: Color,
    onTry: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth().height(190.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    ) {
        Box(Modifier.fillMaxSize()) {
            Image(
                painter = painterResource(id = imageRes),
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier.fillMaxSize().background(
                    Brush.verticalGradient(0f to Color.Transparent, 0.45f to Color(0x660B0E14), 1f to Color(0xEE0B0E14))
                )
            )
            Column(
                modifier = Modifier.fillMaxSize().padding(16.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(color = accent.copy(alpha = 0.25f), shape = RoundedCornerShape(10.dp)) {
                    Text(badge, style = MaterialTheme.typography.labelSmall, color = Color.White, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold)
                        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Color(0xFFCBD5E1))
                    }
                    Button(
                        onClick = onTry,
                        colors = ButtonDefaults.buttonColors(containerColor = StudioViolet),
                        shape = RoundedCornerShape(10.dp)
                    ) { Text("Open") }
                }
            }
        }
    }
}

@Composable
private fun ShowcaseCard(
    showcase: PublicShowcase,
    liked: Boolean,
    onLike: () -> Unit,
    onRemix: () -> Unit
) {
    val decodedScene = remember(showcase.sceneJson) { SceneSerializer.decode(showcase.sceneJson) }
    val firstFrame = decodedScene.frames.firstOrNull()
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(decodedScene.backgroundColorArgb.toInt()))
            ) {
                if (firstFrame != null) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawAnimationFrame(
                            frame = firstFrame,
                            bitmapCache = emptyMap(),
                            effects = decodedScene.effects,
                            frameIndex = 0
                        )
                    }
                }
                Surface(
                    color = Color(0xCC0B0E14),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp)
                ) {
                    Text("${showcase.frameCount}f • ${showcase.fps}fps", style = MaterialTheme.typography.labelSmall, color = Color.White, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(showcase.title, style = MaterialTheme.typography.titleMedium)
                    Text("by ${showcase.authorName} • ${showcase.category}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = onLike) {
                    Icon(
                        if (liked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = "Like",
                        tint = if (liked) StudioAmber else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text("${showcase.likeCount}", style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.width(6.dp))
                OutlinedButton(onClick = onRemix) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Remix")
                }
            }
        }
    }
}
