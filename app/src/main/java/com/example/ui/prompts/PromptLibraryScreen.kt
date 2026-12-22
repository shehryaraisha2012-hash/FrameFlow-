package com.example.ui.prompts

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.PromptCategory
import com.example.data.PromptLibraryCatalog
import com.example.data.PromptTemplate
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioViolet

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PromptLibraryScreen(
    favoriteIds: Set<String>,
    onToggleFavorite: (String) -> Unit,
    onUsePrompt: (PromptTemplate) -> Unit,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit = {}
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Prompt Library", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "${PromptLibraryCatalog.totalCount} ready-to-animate AI prompts",
                            style = MaterialTheme.typography.bodySmall,
                            color = StudioEmerald
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("prompt_library_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        PromptBrowserContent(
            favoriteIds = favoriteIds,
            onToggleFavorite = onToggleFavorite,
            onSelectPrompt = onUsePrompt,
            onShowMessage = onShowMessage,
            actionLabel = "Try in AI",
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background)
        )
    }
}

@Composable
fun PromptBrowserContent(
    favoriteIds: Set<String>,
    onToggleFavorite: (String) -> Unit,
    onSelectPrompt: (PromptTemplate) -> Unit,
    onShowMessage: (String) -> Unit = {},
    actionLabel: String = "Use Prompt",
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(PromptCategory.ALL) }
    var favoritesOnly by remember { mutableStateOf(false) }

    val filtered = remember(searchQuery, selectedCategory, favoritesOnly, favoriteIds) {
        PromptLibraryCatalog.search(
            query = searchQuery,
            category = selectedCategory,
            favoritesOnly = favoritesOnly,
            favoriteIds = favoriteIds
        )
    }

    Column(
        modifier = modifier.padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Search box
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search walking, running, punch, effects...") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Search prompts") },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { searchQuery = "" },
                        modifier = Modifier.testTag("prompt_search_clear")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Clear search")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("prompt_library_search_input")
        )

        // Category Chips + Saved Filter
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                FilterChip(
                    selected = favoritesOnly,
                    onClick = { favoritesOnly = !favoritesOnly },
                    leadingIcon = {
                        Icon(
                            if (favoritesOnly) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text("Saved (${favoriteIds.size})") },
                    modifier = Modifier.testTag("prompt_filter_saved")
                )
            }
            items(PromptCategory.browsable) { cat ->
                val count = PromptLibraryCatalog.countByCategory(cat)
                FilterChip(
                    selected = selectedCategory == cat && !favoritesOnly,
                    onClick = {
                        favoritesOnly = false
                        selectedCategory = cat
                    },
                    label = { Text("${cat.shortLabel} ($count)") },
                    modifier = Modifier.testTag("prompt_cat_${cat.name.lowercase()}")
                )
            }
        }

        // Result count bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (searchQuery.isBlank()) {
                    "${filtered.size} prompts in ${if (favoritesOnly) "Saved" else selectedCategory.label}"
                } else {
                    "${filtered.size} matches for \"${searchQuery.trim()}\""
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (searchQuery.isNotBlank() || selectedCategory != PromptCategory.ALL || favoritesOnly) {
                Surface(
                    onClick = {
                        searchQuery = ""
                        selectedCategory = PromptCategory.ALL
                        favoritesOnly = false
                    },
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        "Reset",
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioCyan,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Filled.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(40.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("No matching prompts", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Try searching \"walking\", \"running\", \"punch\", \"kick\", or \"effects\".",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.id }) { item ->
                    val isFav = item.id in favoriteIds
                    PromptCard(
                        item = item,
                        isFavorite = isFav,
                        actionLabel = actionLabel,
                        onToggleFavorite = { onToggleFavorite(item.id) },
                        onCopy = {
                            copyPromptToClipboard(context, item.prompt)
                            onShowMessage("Copied \"${item.title}\"")
                        },
                        onUse = { onSelectPrompt(item) }
                    )
                }
            }
        }
    }
}

@Composable
private fun PromptCard(
    item: PromptTemplate,
    isFavorite: Boolean,
    actionLabel: String,
    onToggleFavorite: () -> Unit,
    onCopy: () -> Unit,
    onUse: () -> Unit
) {
    val accent = categoryAccentColor(item.category)
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = accent.copy(alpha = 0.18f)
                ) {
                    Text(
                        item.category.shortLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    item.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier.testTag("prompt_fav_${item.id}")
                ) {
                    Icon(
                        if (isFavorite) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                        contentDescription = if (isFavorite) "Remove bookmark" else "Bookmark prompt",
                        tint = if (isFavorite) StudioAmber else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                item.prompt,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (item.recommendedAutoFrames) {
                        MetaTag("Auto • ~${item.recommendedFrames}f")
                        MetaTag("Story")
                    } else {
                        MetaTag("${item.recommendedFrames}f")
                    }
                    if (item.recommendedLoop) MetaTag("Loop")
                    if (item.recommendedDirection != "Auto") MetaTag(item.recommendedDirection)
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onCopy,
                        modifier = Modifier.testTag("prompt_copy_${item.id}")
                    ) {
                        Icon(
                            Icons.Filled.ContentCopy,
                            contentDescription = "Copy prompt",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Button(
                        onClick = onUse,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = StudioEmerald,
                            contentColor = Color(0xFF041F15)
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("prompt_use_${item.id}")
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(actionLabel, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun MetaTag(label: String) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

private fun categoryAccentColor(category: PromptCategory): Color = when (category) {
    PromptCategory.STORY_COMBOS -> StudioViolet
    PromptCategory.WALKING -> StudioCyan
    PromptCategory.RUNNING -> StudioEmerald
    PromptCategory.PUNCHES -> Color(0xFFEF4444)
    PromptCategory.KICKS -> StudioAmber
    PromptCategory.EFFECTS -> StudioViolet
    PromptCategory.WEAPONS -> Color(0xFF38BDF8)
    PromptCategory.JUMPS -> Color(0xFFA78BFA)
    PromptCategory.DODGES -> Color(0xFF14B8A6)
    PromptCategory.EMOTES -> Color(0xFFF472B6)
    PromptCategory.POWERUPS -> StudioAmber
    PromptCategory.SPORTS -> StudioEmerald
    PromptCategory.ALL -> StudioCyan
}

private fun copyPromptToClipboard(context: Context, text: String) {
    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cb.setPrimaryClip(ClipData.newPlainText("FrameFlow Prompt", text))
}
