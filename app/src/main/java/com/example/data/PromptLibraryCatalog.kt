package com.example.data

enum class PromptCategory(val label: String, val shortLabel: String) {
    ALL("All Prompts", "All"),
    STORY_COMBOS("Story & Combos", "Stories"),
    WALKING("Walking", "Walk"),
    RUNNING("Running", "Run"),
    PUNCHES("Punches & Combos", "Punch"),
    KICKS("Kicks & Acrobatics", "Kick"),
    EFFECTS("Effects & VFX", "Effects"),
    WEAPONS("Weapons & Slashes", "Weapons"),
    JUMPS("Jumps & Landings", "Jumps"),
    DODGES("Dodges & Blocks", "Blocks"),
    EMOTES("Emotes & Gestures", "Emotes"),
    POWERUPS("Power-Ups & Magic", "Power"),
    SPORTS("Sports & Everyday", "Sports");

    companion object {
        val browsable: List<PromptCategory> = entries
    }
}

data class PromptTemplate(
    val id: String,
    val title: String,
    val prompt: String,
    val category: PromptCategory,
    val recommendedFrames: Int = 12,
    val recommendedDirection: String = "Auto",
    val recommendedLoop: Boolean = false,
    val recommendedMode: String = "AUTO", // "AUTO", "PRO_FIGHTER", "KEEP_STROKES"
    val recommendedAutoFrames: Boolean = false,
    val tags: List<String> = emptyList()
)

/**
 * Searchable, categorized Prompt Library containing 1,000+ ready-to-run prompts for
 * FrameFlow's AI Animation Director (multi-beat story combos, walking, running, punches,
 * kicks, effects/VFX, weapons, jumps, dodges, emotes, power-ups, and sports/everyday).
 */
object PromptLibraryCatalog {

    val allPrompts: List<PromptTemplate> by lazy {
        buildList {
            addAll(StoryComboPromptData.storyComboPrompts)
            addAll(PromptLibraryData.walkingPrompts)
            addAll(PromptLibraryData.runningPrompts)
            addAll(PromptLibraryData.punchPrompts)
            addAll(PromptLibraryData.kickPrompts)
            addAll(PromptLibraryData.effectsPrompts)
            addAll(PromptLibraryData.weaponPrompts)
            addAll(PromptLibraryData.jumpPrompts)
            addAll(PromptLibraryData.dodgePrompts)
            addAll(PromptLibraryData.emotePrompts)
            addAll(PromptLibraryData.powerUpPrompts)
            addAll(PromptLibraryData.sportsPrompts)
        }
    }

    val totalCount: Int
        get() = allPrompts.size

    fun countByCategory(category: PromptCategory): Int =
        if (category == PromptCategory.ALL) allPrompts.size
        else allPrompts.count { it.category == category }

    fun search(
        query: String,
        category: PromptCategory = PromptCategory.ALL,
        favoritesOnly: Boolean = false,
        favoriteIds: Set<String> = emptySet()
    ): List<PromptTemplate> {
        val base = allPrompts.filter { item ->
            val catOk = category == PromptCategory.ALL || item.category == category
            val favOk = !favoritesOnly || item.id in favoriteIds
            catOk && favOk
        }
        val clean = query.trim().lowercase()
        if (clean.isEmpty()) return base
        val terms = clean.split(Regex("\\s+")).filter { it.isNotBlank() }
        return base.filter { item ->
            val haystack = buildString {
                append(item.title.lowercase()).append(' ')
                append(item.prompt.lowercase()).append(' ')
                append(item.category.label.lowercase()).append(' ')
                append(item.category.shortLabel.lowercase()).append(' ')
                item.tags.forEach { append(it).append(' ') }
            }
            terms.all { term ->
                when (term) {
                    "fx", "vfx" -> haystack.contains("effect") || haystack.contains("fx") || haystack.contains("vfx")
                    "walk" -> haystack.contains("walk")
                    "run" -> haystack.contains("run") || haystack.contains("sprint") || haystack.contains("jog")
                    else -> haystack.contains(term)
                }
            }
        }
    }
}
