package com.example.data

/**
 * Curated prompt blueprints grouped by category so FrameFlow ships 600+ distinct,
 * natural, searchable 2D animation prompts covering locomotion, combat, VFX,
 * acrobatics, weapons, power-ups, gestures, and everyday actions.
 */
internal object PromptLibraryData {

    private data class VariationSpec(
        val prefix: String,
        val suffix: String,
        val frameCount: Int,
        val direction: String = "Auto",
        val loop: Boolean = false,
        val mode: String = "AUTO",
        val extraTag: String
    )

    private fun buildFromSeeds(
        category: PromptCategory,
        idPrefix: String,
        bases: List<Pair<String, String>>, // title to prompt core phrase
        variations: List<VariationSpec>,
        baseTags: List<String>
    ): List<PromptTemplate> {
        val out = ArrayList<PromptTemplate>(bases.size * variations.size)
        var counter = 1
        for ((title, core) in bases) {
            for (v in variations) {
                val fullTitle = if (v.prefix.isBlank()) title else "${v.prefix} $title"
                val text = "${core.trimEnd('.', ' ')} ${v.suffix}".replace(Regex("\\s+"), " ").trim()
                val tags = (baseTags + v.extraTag + title.lowercase().split(" ", "-", "/"))
                    .map { it.trim().lowercase() }
                    .filter { it.length >= 2 }
                    .distinct()
                out += PromptTemplate(
                    id = "${idPrefix}_$counter",
                    title = fullTitle,
                    prompt = text,
                    category = category,
                    recommendedFrames = v.frameCount,
                    recommendedDirection = v.direction,
                    recommendedLoop = v.loop,
                    recommendedMode = v.mode,
                    tags = tags
                )
                counter++
            }
        }
        return out
    }

    val walkingPrompts: List<PromptTemplate> by lazy {
        val bases = listOf(
            "Casual Walk" to "Character walking forward smoothly with relaxed arm swing",
            "Brisk Walk" to "Fast purposeful walking stride with crisp heel-toe foot contact",
            "Stealth Sneak" to "Crouched sneaky walking tiptoe with careful quiet steps",
            "Heavy March" to "Strong marching walk with high knees and bold arm pump",
            "Tired Trudge" to "Exhausted slouching walk dragging feet slowly across the floor",
            "Confident Strut" to "Bold swagger walking cycle with chest up and rhythmic shoulder bounce",
            "Careful Tiptoe" to "Balancing high on toes while walking forward quietly",
            "Injured Limp" to "Slow asymmetric walking limp favoring one leg",
            "Zombie Shamble" to "Eerie hunched walking shamble with outstretched stiff arms",
            "Robot Walk" to "Mechanical rigid walking stride with sharp locked joint pauses",
            "Sad Slump Walk" to "Downcast walking cycle with hanging head and slow heavy steps",
            "Happy Skip-Walk" to "Upbeat bouncy walking stride with cheerful hopping motion",
            "Uphill Walk" to "Steep forward-leaning walking climb pushing strongly off each leg",
            "Wind-Resistant Walk" to "Leaning hard into strong gusts while walking against the wind",
            "Patrol Walk" to "Steady alert guard walking cycle scanning back and forth"
        )
        val vars = listOf(
            VariationSpec("", "in 10 frames as a seamless loop.", 10, "Right", true, "AUTO", "loop"),
            VariationSpec("Leftward", "going to the left in 10 frames as a seamless loop.", 10, "Left", true, "AUTO", "left"),
            VariationSpec("Dusty", "in 12 frames with small dust puff footstep effects.", 12, "Right", true, "AUTO", "effects"),
            VariationSpec("Slow-Mo", "in 16 frames with smooth cinematic easing.", 16, "Right", true, "PRO_FIGHTER", "slow")
        )
        buildFromSeeds(
            PromptCategory.WALKING, "walk", bases, vars,
            listOf("walk", "walking", "stride", "footstep", "locomotion", "cycle", "move")
        )
    }

    val runningPrompts: List<PromptTemplate> by lazy {
        val bases = listOf(
            "Ninja Sprint" to "High-speed leaning ninja running cycle with trailing scarf",
            "Marathon Jog" to "Steady rhythmic jogging run with balanced arms and light knees",
            "Frantic Escape" to "Panic-fueled fast running sprint pumping arms frantically",
            "Burst Dash" to "Explosive sprint takeoff exploding from crouch into full run",
            "Hurdle Sprint" to "Running forward and leaping cleanly over low obstacles",
            "Skid-Stop Run" to "Sprinting fast then slamming heels down into a dramatic skid stop",
            "Chase Sprint" to "Determined forward sprint leaning low with fierce momentum",
            "Exhausted Jog" to "Heavy breathless running stride with slumped tired shoulders",
            "Zig-Zag Dash" to "Agile weaving running sprint dodging left and right",
            "Treadmill Run" to "Energetic in-place running loop with crisp knee lift",
            "Power Charge Run" to "Aggressive charging sprint leaning hard into an attack",
            "Leap-Run" to "Long bounding running strides floating briefly between steps",
            "Backwards Jog" to "Cautious backward running jog keeping eyes locked ahead",
            "Light Sprint" to "Quick airy running cycle barely touching the ground",
            "Afterimage Rush" to "Superhuman blitz running sprint leaving glowing ghost trails"
        )
        val vars = listOf(
            VariationSpec("", "in 8 frames as a fast seamless loop.", 8, "Right", true, "PRO_FIGHTER", "fast"),
            VariationSpec("Leftward", "to the left in 8 frames as a seamless loop.", 8, "Left", true, "PRO_FIGHTER", "left"),
            VariationSpec("Speed-FX", "in 10 frames with anime speed lines and dust puff effects.", 10, "Right", true, "PRO_FIGHTER", "effects"),
            VariationSpec("Neon", "in 10 frames in a dark neon arena with cyan trail effects.", 10, "Right", false, "PRO_FIGHTER", "neon")
        )
        buildFromSeeds(
            PromptCategory.RUNNING, "run", bases, vars,
            listOf("run", "running", "sprint", "jog", "dash", "fast", "speed", "cycle")
        )
    }

    val punchPrompts: List<PromptTemplate> by lazy {
        val bases = listOf(
            "Straight Cross Punch" to "Land a punch straight to opponent jaw with full hip twist",
            "Jab-Cross Combo" to "Land a fast jab-cross combo knocking opponent back",
            "Rising Uppercut" to "Explode from crouch into a rising uppercut launching opponent",
            "Heavy Haymaker" to "Wind back wide and land a devastating haymaker punch to opponent",
            "Body Hook Shot" to "Step in tight and land a sharp liver hook punch to opponent",
            "Superman Punch" to "Leap forward and land a flying superman punch to opponent",
            "Counter Punch" to "Slip past incoming strike and land a crisp counter punch to opponent",
            "Backfist Strike" to "Snap a whipping spinning backfist strike across opponent",
            "Flurry Barrage" to "Throw a rapid boxing punch combo finishing with a heavy cross",
            "Power Straight" to "Coil shoulders deeply then land a thunderous punch to opponent",
            "Overhead Hammer Fist" to "Jump high and slam a downward hammer punch onto opponent",
            "Lunging Jab" to "Dart forward and land a snappy lead jab straight to opponent",
            "Double-Fist Smash" to "Bring both fists together for a double smash punch to opponent",
            "One-Inch Punch" to "Deliver a tight explosive short-range punch blasting opponent back",
            "Low-to-High Punch" to "Feint low then snap an upward straight punch to opponent chin",
            "Shoryu Launch" to "Spiral upward with a blazing uppercut punch knocking opponent skyward",
            "Meteor Punch" to "Dive downward with a fiery meteor punch slamming opponent back"
        )
        val vars = listOf(
            VariationSpec("", "in 12 frames with impact flash, starburst and screen shake effects.", 12, "Right", false, "PRO_FIGHTER", "impact"),
            VariationSpec("Fire FX", "in 12 frames with fiery red-gold smear arc and spark effects.", 12, "Right", false, "PRO_FIGHTER", "fire"),
            VariationSpec("Lightning", "in 14 frames with cyan lightning bolts and shockwave effects.", 14, "Right", false, "PRO_FIGHTER", "lightning"),
            VariationSpec("Blocked", "in 12 frames while opponent blocks with shockwave spark effects.", 12, "Right", false, "PRO_FIGHTER", "block")
        )
        buildFromSeeds(
            PromptCategory.PUNCHES, "punch", bases, vars,
            listOf("punch", "hit", "fight", "opponent", "combat", "strike", "effects", "ko")
        )
    }

    val kickPrompts: List<PromptTemplate> by lazy {
        val bases = listOf(
            "Roundhouse Kick" to "Pivot hard and land a high roundhouse kick to opponent",
            "Flying Jump Kick" to "Leap across the stage and land a flying kick to opponent",
            "Spinning Tornado Kick" to "Spin airborne into a tornado roundhouse kick hitting opponent",
            "Axe Kick" to "Raise leg vertically high and slam an axe kick onto opponent",
            "Low Sweep Kick" to "Drop low and spin a sweeping kick knocking opponent off balance",
            "Side Thrust Kick" to "Chamber knee tight and drive a straight side kick into opponent",
            "Dropkick" to "Launch both feet forward in an explosive double dropkick to opponent",
            "Flying Knee" to "Drive a jumping knee strike straight into opponent chest",
            "Backflip Kick" to "Flip backward while arcing a flash kick across opponent chin",
            "Front Snap Kick" to "Snap a crisp front push kick sending opponent sliding back",
            "Crescent Kick" to "Swing leg wide in a glowing crescent arc kick against opponent",
            "Heel Hook Kick" to "Whip heel backward in a precision spinning hook kick to opponent",
            "Parkour Backflip" to "Tuck knees tight into a crisp acrobatic backflip landing cleanly",
            "Frontflip Tuck" to "Sprint forward into a tight mid-air frontflip roll",
            "Cartwheel Vault" to "Flow smoothly through an energetic sideways acrobatic cartwheel"
        )
        val vars = listOf(
            VariationSpec("", "in 12 frames with smear arc and impact effects.", 12, "Right", false, "PRO_FIGHTER", "impact"),
            VariationSpec("Gold FX", "in 12 frames on a sunset dojo stage with golden spark effects.", 12, "Right", false, "PRO_FIGHTER", "gold"),
            VariationSpec("Rooftop", "in 14 frames on a midnight rooftop with cyan shockwave effects.", 14, "Right", false, "PRO_FIGHTER", "rooftop"),
            VariationSpec("Neon", "in 12 frames in a neon arena with speed line effects.", 12, "Right", false, "PRO_FIGHTER", "neon")
        )
        buildFromSeeds(
            PromptCategory.KICKS, "kick", bases, vars,
            listOf("kick", "flip", "acrobatic", "martial", "opponent", "combat", "effects")
        )
    }

    val effectsPrompts: List<PromptTemplate> by lazy {
        val bases = listOf(
            "Impact Starburst" to "Trigger a crisp comic impact starburst burst effect with sparks",
            "Shockwave Ring" to "Emit expanding concentric shockwave ring blast effects",
            "Lightning Crack" to "Strike jagged electric cyan lightning bolt effects with screen shake",
            "Billowing Dust Puff" to "Burst soft rolling dust cloud puff effects along the ground",
            "Anime Speed Lines" to "Flash high-contrast horizontal anime speed line motion effects",
            "Chalk Slash Wave" to "Sweep a glowing crescent chalk energy wave slash effect across screen",
            "Fire Explosion" to "Detonate a bright fiery explosion burst effect with flying sparks",
            "Smoke Bomb Poof" to "Drop a thick expanding smoke bomb cloud effect clearing slowly",
            "Sonic Boom Cone" to "Rip open a layered white sonic boom ring effect mid-punch",
            "Power Aura Flare" to "Radiate rising golden energy aura flare effects around the fighter",
            "Violet Void Burst" to "Pulse dark violet shockwave energy burst effects outward",
            "Screen Shake Slam" to "Deliver a ground slam with heavy camera shake and debris effects",
            "Ghost Afterimages" to "Leave crisp fading ghost afterimage trail effects behind movement",
            "Sparks Shower" to "Spray hot metallic hit sparks outward from a sharp clash effect",
            "Electric Charge Arc" to "Crackle looping electric blue arcs around arms and fists effect",
            "Ground Crack Wave" to "Crack the floor outward with dust plumes and shockwave ring effect",
            "Energy Flash Frame" to "Flash a dramatic black-and-white Sakuga impact frame effect",
            "Wind Gust Swirl" to "Curl bright white wind gust ribbons sweeping horizontally effect",
            "Healing Glow Pulse" to "Pulse gentle emerald sparkle aura ring effects upward",
            "Laser Flash Sweep" to "Fire a piercing beam streak effect with white glowing core"
        )
        val vars = listOf(
            VariationSpec("", "in 10 frames synced cleanly to the climax.", 10, "Auto", false, "PRO_FIGHTER", "fx"),
            VariationSpec("Cyan", "in 12 frames using glowing cyan energy effects.", 12, "Auto", false, "PRO_FIGHTER", "cyan"),
            VariationSpec("Gold", "in 12 frames using radiant golden spark effects.", 12, "Auto", false, "PRO_FIGHTER", "gold"),
            VariationSpec("Intense", "in 14 frames with extra screen shake and double impact bursts.", 14, "Auto", false, "PRO_FIGHTER", "shake")
        )
        buildFromSeeds(
            PromptCategory.EFFECTS, "fx", bases, vars,
            listOf("effect", "effects", "fx", "vfx", "visual", "burst", "shockwave", "spark", "energy")
        )
    }

    val weaponPrompts: List<PromptTemplate> by lazy {
        val bases = listOf(
            "Katana Draw Slash" to "Dash forward with a blazing katana quick-draw slash wave",
            "Cross X-Slash" to "Unleash twin diagonal sword slashes forming a glowing X wave",
            "Overhead Cleave" to "Leap upward and bring a giant blade slamming down with shockwave",
            "Crescent Beam Wave" to "Swing blade horizontally launching a traveling cyan energy wave",
            "Spear Thrust" to "Lunge deep driving a crisp piercing spear thrust forward",
            "Staff Whirlwind" to "Spin bo staff rapidly in a blur defensive whirlwind",
            "Heavy Hammer Slam" to "Heave a colossal hammer overhead into a ground-cracking slam",
            "Dagger Flurry" to "Execute rapid twin dagger slash arcs darting forward",
            "Shield Bash" to "Charge behind energy shield slamming opponent back with sparks",
            "Sword Parry Clash" to "Block incoming blade with ringing metallic spark burst",
            "Rising Fang Slash" to "Sweep sword upward launching glowing arc and shockwave",
            "Scythe Reap Arc" to "Swing a wide violet scythe slash trailing dark energy",
            "Arrow Draw Release" to "Pull bow taut then release a supersonic streak arrow",
            "Whip Crack Snap" to "Crack a flexible whip outward ending in a sharp spark pop",
            "Final Blade Finisher" to "Sheathe katana right as a delayed slash wave erupts behind opponent"
        )
        val vars = listOf(
            VariationSpec("", "in 12 frames with chalk slash wave and spark effects.", 12, "Right", false, "PRO_FIGHTER", "slash"),
            VariationSpec("Neon", "in 12 frames inside a dark neon arena with cyan blade trails.", 12, "Right", false, "PRO_FIGHTER", "neon"),
            VariationSpec("Crimson", "in 14 frames with fiery red slash arcs and screen shake.", 14, "Right", false, "PRO_FIGHTER", "fire"),
            VariationSpec("Parry", "in 12 frames as opponent blocks generating spark burst effects.", 12, "Right", false, "PRO_FIGHTER", "block")
        )
        buildFromSeeds(
            PromptCategory.WEAPONS, "wpn", bases, vars,
            listOf("weapon", "sword", "katana", "slash", "blade", "wave", "combat", "effects")
        )
    }

    val jumpPrompts: List<PromptTemplate> by lazy {
        val bases = listOf(
            "Hero Slam Landing" to "Drop from the sky into a superhero 3-point slam landing",
            "Parkour High Jump" to "Crouch low then spring into a tucked high jump and soft landing",
            "Long Leap" to "Bound horizontally across the gap landing in a forward roll",
            "Double Jump" to "Leap once then kick off mid-air ring for a second boost jump",
            "Sky Drop Crash" to "Plummet straight down cracking the floor with twin dust clouds",
            "Shockwave Stomp" to "Hop up and stomp fiercely sending ground shockwave rings outward",
            "Moon Float Jump" to "Perform a slow graceful floaty low-gravity jump arc",
            "Springboard Launch" to "Explode upward from deep squat into a towering vertical leap",
            "Cannonball Dive" to "Tuck tightly mid-air dropping into a heavy impact landing",
            "Hop Over Obstacle" to "Light agile jump arching neatly over an imaginary hurdle",
            "Rocket Takeoff" to "Blast off the floor straight upward leaving billowing smoke puffs",
            "Drop Landing Roll" to "Fall from high ledge and roll smoothly to absorb momentum",
            "Pogo Bounce" to "Continuous energetic vertical bouncing hops in rhythm",
            "Side Leap Dodge" to "Spring diagonally away from danger landing ready in guard"
        )
        val vars = listOf(
            VariationSpec("", "in 12 frames with squash-and-stretch and dust puff effects.", 12, "Auto", false, "PRO_FIGHTER", "arc"),
            VariationSpec("Rooftop", "in 12 frames on a midnight rooftop with shockwave effects.", 12, "Auto", false, "PRO_FIGHTER", "rooftop"),
            VariationSpec("Violet", "in 14 frames with violet lightning slam effects and shake.", 14, "Auto", false, "PRO_FIGHTER", "violet"),
            VariationSpec("Loop", "in 10 frames as a clean looping vertical bounce.", 10, "In-Place", true, "AUTO", "loop")
        )
        buildFromSeeds(
            PromptCategory.JUMPS, "jmp", bases, vars,
            listOf("jump", "leap", "landing", "slam", "hop", "air", "dust", "effects")
        )
    }

    val dodgePrompts: List<PromptTemplate> by lazy {
        val bases = listOf(
            "Backstep Dodge" to "Snap backward swiftly into an evasive backstep dodge",
            "Matrix Lean Back" to "Arch spine dramatically backward dodging a high punch",
            "Duck Under Hook" to "Drop knees low letting a sweeping attack whiff overhead",
            "Guard Block" to "Raise forearms tight to block an incoming punch with spark burst",
            "Energy Shield Block" to "Project a glowing barrier shield absorbing heavy strike shockwave",
            "Parry Deflect" to "Flick incoming strike aside sending bright spark streaks flying",
            "Hit Recoil Stagger" to "Snap head back violently staggering from a clean punch",
            "Knockback Skid Slide" to "Fly backward from impact and skid across floor kicking dust",
            "Dizzy Sway" to "Wobble side to side off balance recovering from a heavy hit",
            "Kip-Up Recovery" to "Spring smoothly back onto feet directly from the ground",
            "Side Roll Evade" to "Tuck shoulder into a fast evasive roll returning to stance",
            "Dramatic Collapse" to "Drop to one knee then slump forward defeated after KO blow",
            "Slip & Weave" to "Weave head left and right rhythmically evading combo punches",
            "Counter Guard" to "Absorb impact firmly then lean forward ready to counter"
        )
        val vars = listOf(
            VariationSpec("", "in 10 frames with crisp anticipation and recovery.", 10, "Auto", false, "PRO_FIGHTER", "evade"),
            VariationSpec("Afterimage", "in 10 frames leaving cyan afterimage trail effects.", 10, "Left", false, "PRO_FIGHTER", "trail"),
            VariationSpec("Sparks", "in 12 frames with shockwave ring and spark burst effects.", 12, "Auto", false, "PRO_FIGHTER", "sparks"),
            VariationSpec("KO", "in 14 frames with heavy screen shake and ground dust clouds.", 14, "Right", false, "PRO_FIGHTER", "ko")
        )
        buildFromSeeds(
            PromptCategory.DODGES, "ddg", bases, vars,
            listOf("dodge", "block", "parry", "guard", "evade", "hit", "recoil", "reaction", "effects")
        )
    }

    val emotePrompts: List<PromptTemplate> by lazy {
        val bases = listOf(
            "Friendly Wave" to "Wave right hand happily hello with gentle torso sway",
            "Double Wave" to "Wave both hands enthusiastically overhead greeting friends",
            "Victory Cheer" to "Pump both fists upward celebrating a huge victory jump",
            "Fighting Stance" to "Drop into crisp balanced martial arts fighting guard stance",
            "Respectful Bow" to "Bow torso forward smoothly with calm martial respect",
            "Power Flex" to "Flex both arms proudly showing strong heroic posture",
            "Thumbs Up" to "Extend arm warmly giving an upbeat thumbs up nod",
            "Bring It On Taunt" to "Beckon opponent forward playfully with confident stance",
            "Clap Hands" to "Clap hands rhythmically in cheerful steady applause",
            "Happy Laugh" to "Throw head back bouncing shoulders in joyful laughter",
            "Surprise Gasp" to "Jolt backward slightly hands raised in comical shock",
            "Shrug" to "Raise both palms and shoulders in a casual confused shrug",
            "Thinking Pose" to "Lean head subtly tapping chin in thoughtful stillness",
            "Proud Salute" to "Snap arm cleanly into a sharp crisp salute stance"
        )
        val vars = listOf(
            VariationSpec("", "in 8 frames with smooth expressive easing.", 8, "Auto", true, "AUTO", "smooth"),
            VariationSpec("Playful", "in 10 frames with lively bouncy squash-and-stretch.", 10, "Auto", true, "AUTO", "bouncy"),
            VariationSpec("My Art", "in 10 frames animating my exact drawn strokes cleanly.", 10, "Auto", true, "KEEP_STROKES", "strokes")
        )
        buildFromSeeds(
            PromptCategory.EMOTES, "emo", bases, vars,
            listOf("wave", "emote", "gesture", "pose", "idle", "greet", "character", "hello")
        )
    }

    val powerUpPrompts: List<PromptTemplate> by lazy {
        val bases = listOf(
            "Golden Aura Charge" to "Channel fiery golden power-up aura flaring around fighting stance",
            "Lightning Surge" to "Crack crackling cyan lightning arcs rising during transformation",
            "Void Awakening" to "Release swirling violet shadow energy exploding from body",
            "Spirit Beam Charge" to "Cup hands pulling bright glowing energy orb before firing beam",
            "Levitation Float" to "Rise effortlessly off the ground floating with glowing rings",
            "Fireball Conjure" to "Ignite blazing fireball swirling in palm then toss forward",
            "Power Roar Burst" to "Arch back roaring upward shattering the floor with shockwave",
            "Ice Crystal Nova" to "Stomp triggering sharp radiant cyan frost burst rings",
            "Wind Vortex Spin" to "Whip swirling cyclone gusts spiraling rapidly around character",
            "Meteor Summon" to "Point skyward channeling golden beam descending like meteor",
            "Portal Flash Step" to "Vanish into neon ring flash reappearing cleanly ahead",
            "Shield Dome Surge" to "Expand shimmering energy barrier dome pulsing outward",
            "Overdrive Pulse" to "Pulse escalating neon energy rings radiating faster each frame",
            "Energy Transfer" to "Raise both palms sending glowing waves surging forward"
        )
        val vars = listOf(
            VariationSpec("", "in 10 frames with glowing aura rings and sparks.", 10, "Auto", true, "PRO_FIGHTER", "aura"),
            VariationSpec("Lightning", "in 12 frames with cyan lightning bolts and screen shake.", 12, "Auto", false, "PRO_FIGHTER", "lightning"),
            VariationSpec("Gold", "in 12 frames with intense golden energy bursts.", 12, "Auto", false, "PRO_FIGHTER", "gold"),
            VariationSpec("Dark", "in 14 frames inside a dark neon arena with violet blast waves.", 14, "Auto", false, "PRO_FIGHTER", "neon")
        )
        buildFromSeeds(
            PromptCategory.POWERUPS, "pwr", bases, vars,
            listOf("power", "aura", "charge", "magic", "energy", "transform", "lightning", "effects")
        )
    }

    val sportsPrompts: List<PromptTemplate> by lazy {
        val bases = listOf(
            "Soccer Power Shot" to "Sprint in and kick a fierce soccer shot with dust burst",
            "Basketball Jump Shot" to "Leap vertically smoothly releasing a clean basketball shot",
            "Baseball Home Run" to "Twist hips through a powerful baseball bat swing follow-through",
            "Shadow Boxing" to "Bounce on toes throwing crisp jab-cross-slip shadow boxing drills",
            "Tennis Smash" to "Leap overhead slamming a fast angled tennis serve smash",
            "Skateboard Ollie" to "Pop tail down tucking cleanly through a mid-air ollie landing",
            "Hip-Hop Dance Groove" to "Bounce rhythmically with arms swinging in upbeat dance loop",
            "Push-Ups Drill" to "Lower chest smoothly and push cleanly back up in rhythm",
            "Jumping Jacks" to "Crisp cardio jumping jacks spreading arms and legs cleanly",
            "Warmup Stretch" to "Reach arms high side-to-side in smooth flexible warmup",
            "Trip & Stumble" to "Catch toe forward flailing arms before catching balance",
            "Sit Down Rest" to "Lower smoothly into a relaxed seated resting pose",
            "Stand Up Ready" to "Push off knees standing confidently into alert posture",
            "Ladder Climb" to "Climb upward alternating hand and foot grasps rhythmically"
        )
        val vars = listOf(
            VariationSpec("", "in 10 frames with smooth natural timing.", 10, "Auto", false, "AUTO", "action"),
            VariationSpec("Loop", "in 12 frames as a crisp seamless looping cycle.", 12, "Auto", true, "AUTO", "loop"),
            VariationSpec("FX", "in 12 frames with speed lines and dust puff effects.", 12, "Right", false, "PRO_FIGHTER", "effects")
        )
        buildFromSeeds(
            PromptCategory.SPORTS, "spt", bases, vars,
            listOf("sport", "everyday", "dance", "exercise", "action", "daily", "move")
        )
    }
}
