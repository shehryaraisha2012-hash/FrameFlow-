package com.example.data

import com.example.engine.StorySequenceEngine.StoryBeatType

/**
 * Curated multi-beat Story & Combo prompt blueprints (420+ distinct sequences) designed for
 * FrameFlow's Auto-Frame Story Engine (e.g. Dash -> Punch -> Uppercut -> Down Slam -> Beam).
 */
internal object StoryComboPromptData {

    private data class BeatPhrase(
        val shortName: String,
        val phrase: String,
        val beat: StoryBeatType,
        val tags: List<String>
    )

    private val iconicStories: List<PromptTemplate> by lazy {
        val raw = listOf(
            Triple(
                "Punch-Uppercut-Slam-Beam Showcase",
                "First land a punch, then give an uppercut, then down slam him, and then fire a massive energy beam with cyan lightning FX",
                listOf(StoryBeatType.CROSS_PUNCH, StoryBeatType.UPPERCUT, StoryBeatType.DOWN_SLAM, StoryBeatType.ENERGY_BEAM)
            ),
            Triple(
                "Dash Combo Roundhouse Beam",
                "Dash in fast, unleash a jab-cross combo, whip a roundhouse kick, and finally blast a kamehameha beam",
                listOf(StoryBeatType.RUN_IN, StoryBeatType.JAB_CROSS_COMBO, StoryBeatType.ROUNDHOUSE_KICK, StoryBeatType.ENERGY_BEAM)
            ),
            Triple(
                "Power Charge Uppercut Beam",
                "First power up your aura, then deliver a rising uppercut, and then fire an energy beam blast in a neon arena",
                listOf(StoryBeatType.POWER_CHARGE, StoryBeatType.UPPERCUT, StoryBeatType.ENERGY_BEAM)
            ),
            Triple(
                "Sky Drop Slam Counter",
                "First hero landing onto the rooftop, then backstep dodge, then spin into a roundhouse kick, and then down slam him",
                listOf(StoryBeatType.HERO_LANDING, StoryBeatType.BACKSTEP_DODGE, StoryBeatType.ROUNDHOUSE_KICK, StoryBeatType.DOWN_SLAM)
            ),
            Triple(
                "Samurai Dash Slash Uppercut",
                "Dash in quickly, cut with an energy slash, launch with an uppercut, and then down slam him with violet shockwave FX",
                listOf(StoryBeatType.RUN_IN, StoryBeatType.ENERGY_SLASH, StoryBeatType.UPPERCUT, StoryBeatType.DOWN_SLAM)
            ),
            Triple(
                "Dragon Awakening Full Boss Chain",
                "First walk in calmly, then power charge golden aura, then unleash a jab-cross combo, then uppercut him, then down slam him, and finally fire a kamehameha beam",
                listOf(StoryBeatType.WALK_IN, StoryBeatType.POWER_CHARGE, StoryBeatType.JAB_CROSS_COMBO, StoryBeatType.UPPERCUT, StoryBeatType.DOWN_SLAM, StoryBeatType.ENERGY_BEAM)
            ),
            Triple(
                "Flying Kick Slam Laser",
                "First high jump forward, then land a flying kick, then down slam him, and then fire a laser beam with electric sparks",
                listOf(StoryBeatType.HIGH_JUMP, StoryBeatType.FLYING_KICK, StoryBeatType.DOWN_SLAM, StoryBeatType.ENERGY_BEAM)
            ),
            Triple(
                "Dojo Duel Reversal Chain",
                "Walk in smoothly, backstep dodge the rival, land a cross punch, follow with a roundhouse kick, and finish with a fiery energy beam",
                listOf(StoryBeatType.WALK_IN, StoryBeatType.BACKSTEP_DODGE, StoryBeatType.CROSS_PUNCH, StoryBeatType.ROUNDHOUSE_KICK, StoryBeatType.ENERGY_BEAM)
            ),
            Triple(
                "Air Juggle Triple Finisher",
                "Land a heavy punch, next rise with a shoryu uppercut, next smash down with an air slam, and finally blast an energy beam",
                listOf(StoryBeatType.CROSS_PUNCH, StoryBeatType.UPPERCUT, StoryBeatType.DOWN_SLAM, StoryBeatType.ENERGY_BEAM)
            ),
            Triple(
                "Shadow Ninja Assassination",
                "Dash in silently, unleash two energy slashes, leap high, and then meteor slam him with cyan sparks",
                listOf(StoryBeatType.RUN_IN, StoryBeatType.ENERGY_SLASH, StoryBeatType.HIGH_JUMP, StoryBeatType.DOWN_SLAM)
            ),
            Triple(
                "Friendly Greeting Sparring Finisher",
                "Wave hello first, then dash in fast, land a jab-cross combo, uppercut him skyward, and fire a gold energy beam",
                listOf(StoryBeatType.FRIENDLY_WAVE, StoryBeatType.RUN_IN, StoryBeatType.JAB_CROSS_COMBO, StoryBeatType.UPPERCUT, StoryBeatType.ENERGY_BEAM)
            ),
            Triple(
                "Triple Kinetic Barrage",
                "Dash forward, land a cross punch, whip a flying kick, slash across the rival, and fire a final flash beam",
                listOf(StoryBeatType.RUN_IN, StoryBeatType.CROSS_PUNCH, StoryBeatType.FLYING_KICK, StoryBeatType.ENERGY_SLASH, StoryBeatType.ENERGY_BEAM)
            )
        )

        raw.mapIndexed { idx, (title, promptText, beats) ->
            PromptTemplate(
                id = "story_iconic_${idx + 1}",
                title = title,
                prompt = promptText,
                category = PromptCategory.STORY_COMBOS,
                recommendedFrames = beats.sumOf { it.defaultFrames },
                recommendedDirection = "Right",
                recommendedLoop = false,
                recommendedMode = "PRO_FIGHTER",
                recommendedAutoFrames = true,
                tags = listOf("story", "combo", "chain", "auto") +
                    beats.flatMap { it.label.lowercase().split(" ") }.distinct()
            )
        }
    }

    val storyComboPrompts: List<PromptTemplate> by lazy {
        val openers = listOf(
            BeatPhrase("Walk-In", "First walk forward steadily", StoryBeatType.WALK_IN, listOf("walk")),
            BeatPhrase("Blitz Dash", "First dash in fast", StoryBeatType.RUN_IN, listOf("dash", "run")),
            BeatPhrase("Aura Charge", "First power up glowing aura", StoryBeatType.POWER_CHARGE, listOf("power", "aura")),
            BeatPhrase("Slip Dodge", "First backstep dodge away", StoryBeatType.BACKSTEP_DODGE, listOf("dodge")),
            BeatPhrase("Sky Drop", "First hero landing on stage", StoryBeatType.HERO_LANDING, listOf("landing")),
            BeatPhrase("Acro Jump", "First high jump into range", StoryBeatType.HIGH_JUMP, listOf("jump")),
            BeatPhrase("Playful Wave", "First wave hello calmly", StoryBeatType.FRIENDLY_WAVE, listOf("wave"))
        )

        val strikers = listOf(
            BeatPhrase("Punch", "land a solid cross punch", StoryBeatType.CROSS_PUNCH, listOf("punch")),
            BeatPhrase("Jab-Cross", "unleash a jab-cross combo", StoryBeatType.JAB_CROSS_COMBO, listOf("combo", "punch")),
            BeatPhrase("Roundhouse", "whip a high roundhouse kick", StoryBeatType.ROUNDHOUSE_KICK, listOf("kick", "roundhouse")),
            BeatPhrase("Flying Kick", "launch a flying kick", StoryBeatType.FLYING_KICK, listOf("kick", "flying")),
            BeatPhrase("Blade Slash", "slice with a sharp energy slash", StoryBeatType.ENERGY_SLASH, listOf("slash", "sword"))
        )

        val escalations = listOf(
            BeatPhrase("Uppercut", "rise with an uppercut", StoryBeatType.UPPERCUT, listOf("uppercut")),
            BeatPhrase("Air Slam", "crush down with a down slam", StoryBeatType.DOWN_SLAM, listOf("slam", "down")),
            BeatPhrase("Spin Kick", "follow with a spinning roundhouse kick", StoryBeatType.ROUNDHOUSE_KICK, listOf("kick")),
            BeatPhrase("Ki Surge", "charge up fierce energy aura", StoryBeatType.POWER_CHARGE, listOf("charge", "power"))
        )

        val finishers = listOf(
            FinisherSpec("Meteor Slam", "down slam him with shockwave FX", listOf(StoryBeatType.DOWN_SLAM), listOf("slam", "effects")),
            FinisherSpec("Energy Beam", "fire a blazing energy beam with cyan sparks FX", listOf(StoryBeatType.ENERGY_BEAM), listOf("beam", "effects")),
            FinisherSpec("Kamehameha", "blast a massive kamehameha beam in a neon arena", listOf(StoryBeatType.ENERGY_BEAM), listOf("beam", "kamehameha", "neon")),
            FinisherSpec("Slam & Beam", "down slam him, and finally fire an energy beam with fiery explosion FX", listOf(StoryBeatType.DOWN_SLAM, StoryBeatType.ENERGY_BEAM), listOf("slam", "beam", "effects"))
        )

        val connectors = listOf(
            Triple("then", "next", "and then"),
            Triple("next", "then", "finally"),
            Triple("then", "after that", "and finally")
        )

        val generated = ArrayList<PromptTemplate>(420)
        generated.addAll(iconicStories)

        var counter = 1
        val seenTitles = iconicStories.map { it.title.lowercase() }.toMutableSet()
        val seenPrompts = iconicStories.map { it.prompt.lowercase() }.toMutableSet()

        for (op in openers) {
            for (st in strikers) {
                for (esc in escalations) {
                    // Keep adjacent beats fresh and avoid identical follow-ups
                    if (op.beat == esc.beat || st.beat == esc.beat) continue
                    for (fin in finishers) {
                        if (esc.beat == fin.firstBeat) continue
                        val (c1, c2, c3) = connectors[(counter) % connectors.size]
                        val allBeats = listOf(op.beat, st.beat, esc.beat) + fin.beats
                        val rawTitle = "${op.shortName} → ${st.shortName} → ${esc.shortName} → ${fin.shortName}"
                        val rawPrompt = "${op.phrase}, $c1 ${st.phrase}, $c2 ${esc.phrase}, $c3 ${fin.phrase}."
                        if (seenTitles.add(rawTitle.lowercase()) && seenPrompts.add(rawPrompt.lowercase())) {
                            val tags = (listOf("story", "combo", "chain", "auto") +
                                op.tags + st.tags + esc.tags + fin.tags).distinct()
                            generated += PromptTemplate(
                                id = "story_$counter",
                                title = rawTitle,
                                prompt = rawPrompt,
                                category = PromptCategory.STORY_COMBOS,
                                recommendedFrames = allBeats.sumOf { it.defaultFrames },
                                recommendedDirection = "Right",
                                recommendedLoop = false,
                                recommendedMode = "PRO_FIGHTER",
                                recommendedAutoFrames = true,
                                tags = tags
                            )
                            counter++
                        }
                    }
                }
            }
        }

        // Top up with compact 3-beat rapid combo chains to ensure 420+ Story & Combo prompts
        val rapidStrikers = listOf(
            BeatPhrase("Cross Punch", "First land a heavy cross punch", StoryBeatType.CROSS_PUNCH, listOf("punch")),
            BeatPhrase("Flurry Combo", "First unleash a jab-cross combo", StoryBeatType.JAB_CROSS_COMBO, listOf("combo", "punch")),
            BeatPhrase("Katana Slash", "First cut with a katana energy slash", StoryBeatType.ENERGY_SLASH, listOf("slash", "sword")),
            BeatPhrase("Dropkick", "First land a flying kick", StoryBeatType.FLYING_KICK, listOf("kick")),
            BeatPhrase("Tornado Kick", "First spin into a roundhouse kick", StoryBeatType.ROUNDHOUSE_KICK, listOf("kick", "roundhouse")),
            BeatPhrase("Dash Strike", "First dash in fast", StoryBeatType.RUN_IN, listOf("dash", "run"))
        )
        val rapidMids = listOf(
            BeatPhrase("Uppercut Launch", "rise into a blazing uppercut", StoryBeatType.UPPERCUT, listOf("uppercut")),
            BeatPhrase("Air Down Slam", "smash him with a down slam", StoryBeatType.DOWN_SLAM, listOf("slam")),
            BeatPhrase("Aura Burst", "power charge blazing golden aura", StoryBeatType.POWER_CHARGE, listOf("power", "aura")),
            BeatPhrase("Evasive Step", "backstep dodge cleanly", StoryBeatType.BACKSTEP_DODGE, listOf("dodge")),
            BeatPhrase("High Vault", "leap with a high jump", StoryBeatType.HIGH_JUMP, listOf("jump")),
            BeatPhrase("Crescent Slash", "slice cleanly with an energy slash", StoryBeatType.ENERGY_SLASH, listOf("slash"))
        )
        val rapidFinishers = listOf(
            FinisherSpec("Final Beam", "fire a piercing energy beam in a sunset dojo", listOf(StoryBeatType.ENERGY_BEAM), listOf("beam", "dojo")),
            FinisherSpec("Laser Blast", "blast a radiant laser beam with golden aura FX", listOf(StoryBeatType.ENERGY_BEAM), listOf("beam", "laser", "effects")),
            FinisherSpec("Crater Slam", "slam him down into the ground with dust cloud FX", listOf(StoryBeatType.DOWN_SLAM), listOf("slam", "effects")),
            FinisherSpec("Double Uppercut", "deliver a knockout rising uppercut with impact flash", listOf(StoryBeatType.UPPERCUT), listOf("uppercut", "effects"))
        )

        for (rs in rapidStrikers) {
            for (rm in rapidMids) {
                if (rs.beat == rm.beat) continue
                for (rf in rapidFinishers) {
                    if (rm.beat == rf.firstBeat) continue
                    val allBeats = listOf(rs.beat, rm.beat) + rf.beats
                    val rawTitle = "${rs.shortName} → ${rm.shortName} → ${rf.shortName}"
                    val rawPrompt = "${rs.phrase}, then ${rm.phrase}, and finally ${rf.phrase}."
                    if (seenTitles.add(rawTitle.lowercase()) && seenPrompts.add(rawPrompt.lowercase())) {
                        val tags = (listOf("story", "combo", "chain", "auto") +
                            rs.tags + rm.tags + rf.tags).distinct()
                        generated += PromptTemplate(
                            id = "story_$counter",
                            title = rawTitle,
                            prompt = rawPrompt,
                            category = PromptCategory.STORY_COMBOS,
                            recommendedFrames = allBeats.sumOf { it.defaultFrames },
                            recommendedDirection = "Right",
                            recommendedLoop = false,
                            recommendedMode = "PRO_FIGHTER",
                            recommendedAutoFrames = true,
                            tags = tags
                        )
                        counter++
                    }
                }
            }
        }

        generated
    }

    private data class FinisherSpec(
        val shortName: String,
        val phrase: String,
        val beats: List<StoryBeatType>,
        val tags: List<String>
    ) {
        val firstBeat: StoryBeatType get() = beats.first()
    }
}
