package com.localkey.ime.layout

data class EmojiEntry(
    val glyph: String,
    val keywords: String
)

data class EmojiSection(
    val id: String,
    val tabIcon: String,
    val title: String,
    val items: List<EmojiEntry>
)

/**
 * Rich offline Unicode emoji catalog (500+ emojis across 7 static categories + Recent)
 * with local keyword search.
 */
object EmojiCatalog {

    private fun e(glyph: String, keywords: String) = EmojiEntry(glyph, keywords)

    val categories: List<EmojiSection> = listOf(
        EmojiSection(
            id = "smileys",
            tabIcon = "😀",
            title = "Smileys & Emotion",
            items = listOf(
                e("😀", "grin happy smile"), e("😃", "smiley happy"), e("😄", "smile laugh happy"),
                e("😁", "grin beam"), e("😆", "laugh haha"), e("😅", "sweat laugh relief"),
                e("🤣", "rofl laugh lol"), e("😂", "joy laugh tears lol"), e("🙂", "slight smile"),
                e("🙃", "upside down"), e("🫠", "melting"), e("😉", "wink"),
                e("😊", "blush smile"), e("😇", "angel halo"), e("🥰", "love hearts adore"),
                e("😍", "heart eyes love"), e("🤩", "star struck wow"), e("😘", "kiss love"),
                e("😗", "kiss"), e("☺️", "relaxed blush"), e("😚", "kiss closed eyes"),
                e("😙", "kiss"), e("🥲", "tear smile"), e("😋", "yum tasty"),
                e("😛", "tongue"), e("😜", "wink tongue"), e("🤪", "zany crazy"),
                e("😝", "squint tongue"), e("🤑", "money rich"), e("🤗", "hug"),
                e("🤭", "oops giggle"), e("🫢", "gasp"), e("🫣", "peek"),
                e("🤫", "shh quiet"), e("🤔", "think hmm"), e("🫡", "salute"),
                e("🤐", "zip quiet"), e("🤨", "raised eyebrow"), e("😐", "neutral"),
                e("😑", "expressionless"), e("😶", "no mouth"), e("🫥", "dotted"),
                e("😏", "smirk"), e("😒", "unamused"), e("🙄", "eyeroll"),
                e("😬", "grimace awkward"), e("😮‍💨", "exhale sigh"), e("🤥", "lie pinocchio"),
                e("😌", "relieved calm"), e("😔", "pensive sad"), e("😪", "sleepy"),
                e("🤤", "drool"), e("😴", "sleep zzz"), e("😷", "mask sick"),
                e("🤒", "fever sick"), e("🤕", "bandage hurt"), e("🤢", "nausea"),
                e("🤮", "vomit"), e("🤧", "sneeze"), e("🥵", "hot heat"),
                e("🥶", "cold freeze"), e("🥴", "woozy"), e("😵", "dizzy"),
                e("🤯", "mind blown"), e("🤠", "cowboy"), e("🥳", "party celebrate"),
                e("🥸", "disguise"), e("😎", "cool sunglasses"), e("🤓", "nerd geek"),
                e("🧐", "monocle inspect"), e("😕", "confused"), e("🫤", "diagonal"),
                e("😟", "worried"), e("🙁", "frown sad"), e("☹️", "sad"),
                e("😮", "open mouth wow"), e("😯", "hushed"), e("😲", "astonished"),
                e("😳", "flushed"), e("🥺", "pleading puppy eyes"), e("🥹", "holding tears"),
                e("😦", "frown"), e("😧", "anguished"), e("😨", "fear"),
                e("😰", "anxious sweat"), e("😥", "sad relief"), e("😢", "cry sad"),
                e("😭", "sob cry loud"), e("😱", "scream shock"), e("😖", "confounded"),
                e("😣", "persevere"), e("😞", "disappointed"), e("😓", "downcast sweat"),
                e("😩", "weary"), e("😫", "tired"), e("🥱", "yawn bored"),
                e("😤", "triumph huff"), e("😡", "angry mad rage"), e("😠", "angry"),
                e("🤬", "cursing swear"), e("😈", "devil"), e("👿", "angry devil"),
                e("💀", "skull dead"), e("☠️", "skull crossbones"), e("💩", "poop"),
                e("🤡", "clown"), e("👹", "ogre"), e("👺", "goblin"),
                e("👻", "ghost boo"), e("👽", "alien ufo"), e("👾", "arcade space invader"),
                e("🤖", "robot ai bot"), e("😺", "cat smile"), e("😸", "cat grin"),
                e("😹", "cat joy"), e("😻", "cat love"), e("😼", "cat smirk"),
                e("😽", "cat kiss"), e("🙀", "cat scream"), e("😿", "cat cry"),
                e("😾", "cat angry"), e("🙈", "monkey see no evil"), e("🙉", "monkey hear"),
                e("🙊", "monkey speak")
            )
        ),
        EmojiSection(
            id = "people",
            tabIcon = "👋",
            title = "Gestures & People",
            items = listOf(
                e("👋", "wave hi bye hello"), e("🤚", "raised back hand"), e("🖐️", "hand five"),
                e("✋", "stop high five"), e("🖖", "vulcan"), e("🫱", "right hand"),
                e("🫲", "left hand"), e("🫳", "palm down"), e("🫴", "palm up"),
                e("👌", "ok okay"), e("🤌", "pinched"), e("🤏", "tiny small"),
                e("✌️", "peace victory"), e("🤞", "fingers crossed luck"), e("🫰", "finger heart"),
                e("🤟", "love you"), e("🤘", "rock metal"), e("🤙", "call me shaka"),
                e("👈", "point left"), e("👉", "point right"), e("👆", "point up"),
                e("🖕", "middle finger"), e("👇", "point down"), e("☝️", "index up"),
                e("🫵", "point you"), e("👍", "thumbs up yes good like"), e("👎", "thumbs down no bad"),
                e("✊", "fist power"), e("👊", "punch bump"), e("🤛", "left fist"),
                e("🤜", "right fist"), e("👏", "clap bravo"), e("🙌", "hooray praise"),
                e("🫶", "heart hands love"), e("👐", "open hands"), e("🤲", "palms up"),
                e("🤝", "handshake deal"), e("🙏", "pray please thanks namaste"), e("✍️", "write pen"),
                e("💅", "nails"), e("🤳", "selfie"), e("💪", "muscle strong flex"),
                e("🦾", "robot arm"), e("🦵", "leg"), e("🦶", "foot"),
                e("👂", "ear listen"), e("👃", "nose"), e("🧠", "brain smart ai"),
                e("🫀", "heart organ"), e("🫁", "lungs"), e("🦷", "tooth"),
                e("🦴", "bone"), e("👀", "eyes look"), e("👁️", "eye"),
                e("👅", "tongue"), e("👄", "lips mouth"), e("🫦", "biting lip"),
                e("👶", "baby"), e("🧒", "child"), e("👦", "boy"),
                e("👧", "girl"), e("🧑", "person"), e("👨", "man"),
                e("👩", "woman"), e("🧔", "beard"), e("👴", "old man"),
                e("👵", "old woman"), e("🤦", "facepalm"), e("🤷", "shrug idk"),
                e("🙋", "raise hand"), e("🙇", "bow sorry"), e("💃", "dance"),
                e("🕺", "dance"), e("🏃", "run"), e("🚶", "walk"),
                e("🧘", "yoga meditate"), e("🛌", "sleep bed")
            )
        ),
        EmojiSection(
            id = "nature",
            tabIcon = "🐶",
            title = "Animals & Nature",
            items = listOf(
                e("🐶", "dog puppy"), e("🐱", "cat kitty"), e("🐭", "mouse"),
                e("🐹", "hamster"), e("🐰", "rabbit bunny"), e("🦊", "fox"),
                e("🐻", "bear"), e("🐼", "panda"), e("🐻‍❄️", "polar bear"),
                e("🐨", "koala"), e("🐯", "tiger"), e("🦁", "lion"),
                e("🐮", "cow"), e("🐷", "pig"), e("🐸", "frog"),
                e("🐵", "monkey"), e("🐔", "chicken"), e("🐧", "penguin"),
                e("🐦", "bird"), e("🐤", "chick"), e("🦅", "eagle"),
                e("🦉", "owl"), e("🦇", "bat"), e("🐺", "wolf"),
                e("🐗", "boar"), e("🐴", "horse"), e("🦄", "unicorn"),
                e("🐝", "bee"), e("🦋", "butterfly"), e("🐌", "snail"),
                e("🐞", "ladybug"), e("🐢", "turtle"), e("🐍", "snake"),
                e("🦎", "lizard"), e("🦖", "dinosaur"), e("🦕", "dino"),
                e("🐙", "octopus"), e("🐬", "dolphin"), e("🐳", "whale"),
                e("🦈", "shark"), e("🐊", "crocodile"), e("🐘", "elephant"),
                e("🦒", "giraffe"), e("🐪", "camel"), e("🦘", "kangaroo"),
                e("🐾", "paw"), e("💐", "bouquet flowers"), e("🌸", "cherry blossom"),
                e("🌹", "rose flower"), e("🌺", "hibiscus"), e("🌻", "sunflower"),
                e("🌼", "blossom"), e("🌷", "tulip"), e("🌱", "seedling plant"),
                e("🌲", "evergreen tree"), e("🌳", "tree"), e("🌴", "palm tree"),
                e("🌵", "cactus"), e("🍀", "four leaf clover luck"), e("🍁", "maple leaf"),
                e("🍂", "fallen leaf"), e("🍃", "leaf wind"), e("🍄", "mushroom"),
                e("🌍", "earth globe world"), e("🌎", "earth americas"), e("🌏", "earth asia"),
                e("🌑", "new moon"), e("🌕", "full moon"), e("🌙", "crescent moon"),
                e("☀️", "sun sunny"), e("⭐", "star"), e("🌟", "glowing star"),
                e("⚡", "lightning zap bolt"), e("🔥", "fire hot lit"), e("💧", "water drop"),
                e("🌊", "wave ocean"), e("🌈", "rainbow"), e("☁️", "cloud"),
                e("🌧️", "rain"), e("⛈️", "thunderstorm"), e("❄️", "snow cold")
            )
        ),
        EmojiSection(
            id = "food",
            tabIcon = "🍕",
            title = "Food & Drink",
            items = listOf(
                e("🍏", "green apple"), e("🍎", "red apple"), e("🍐", "pear"),
                e("🍊", "orange"), e("🍋", "lemon"), e("🍌", "banana"),
                e("🍉", "watermelon"), e("🍇", "grapes"), e("🍓", "strawberry"),
                e("🫐", "blueberry"), e("🍒", "cherries"), e("🍑", "peach"),
                e("🥭", "mango"), e("🍍", "pineapple"), e("🥥", "coconut"),
                e("🥑", "avocado"), e("🍅", "tomato"), e("🥕", "carrot"),
                e("🌽", "corn"), e("🌶️", "chili spicy"), e("🥔", "potato"),
                e("🍞", "bread"), e("🥐", "croissant"), e("🥨", "pretzel"),
                e("🧀", "cheese"), e("🥚", "egg"), e("🍳", "cooking egg"),
                e("🥞", "pancakes"), e("🥓", "bacon"), e("🥩", "steak meat"),
                e("🍗", "chicken leg"), e("🌭", "hotdog"), e("🍔", "burger"),
                e("🍟", "fries"), e("🍕", "pizza"), e("🥪", "sandwich"),
                e("🌮", "taco"), e("🌯", "burrito"), e("🍜", "ramen noodles"),
                e("🍝", "pasta spaghetti"), e("🍛", "curry rice"), e("🍣", "sushi"),
                e("🍱", "bento"), e("🥟", "dumpling"), e("🍤", "shrimp"),
                e("🍦", "ice cream"), e("🍧", "shaved ice"), e("🍩", "donut"),
                e("🍪", "cookie"), e("🎂", "birthday cake"), e("🍰", "cake"),
                e("🧁", "cupcake"), e("🍫", "chocolate"), e("🍬", "candy"),
                e("🍿", "popcorn"), e("☕", "coffee chai tea"), e("🍵", "tea matcha"),
                e("🧋", "boba bubble tea"), e("🥤", "soda drink"), e("🧃", "juice"),
                e("🍺", "beer"), e("🍻", "cheers beer"), e("🥂", "champagne cheers"),
                e("🍷", "wine"), e("🍸", "cocktail"), e("🥃", "whiskey")
            )
        ),
        EmojiSection(
            id = "travel",
            tabIcon = "🚀",
            title = "Activity & Travel",
            items = listOf(
                e("⚽", "soccer football"), e("🏀", "basketball"), e("🏈", "football"),
                e("⚾", "baseball"), e("🎾", "tennis"), e("🏐", "volleyball"),
                e("🏏", "cricket"), e("🏓", "ping pong"), e("🏸", "badminton"),
                e("🥊", "boxing"), e("🎯", "target bullseye"), e("🎱", "pool 8ball"),
                e("🎮", "gaming controller video game"), e("🕹️", "joystick"), e("🎲", "dice"),
                e("♟️", "chess"), e("🎨", "art paint"), e("🎬", "movie film"),
                e("🎤", "mic karaoke sing"), e("🎧", "headphones music"), e("🎼", "music score"),
                e("🎹", "piano"), e("🎸", "guitar"), e("🥁", "drum"),
                e("🏆", "trophy win"), e("🥇", "gold medal 1st"), e("🥈", "silver"),
                e("🥉", "bronze"), e("🎉", "party confetti"), e("🎊", "celebrate"),
                e("🚗", "car drive"), e("🚕", "taxi"), e("🚙", "suv"),
                e("🚌", "bus"), e("🏎️", "race car"), e("🚓", "police"),
                e("🚑", "ambulance"), e("🚒", "fire truck"), e("🚲", "bike bicycle"),
                e("🛵", "scooter"), e("🏍️", "motorcycle"), e("🚆", "train"),
                e("🚇", "metro subway"), e("✈️", "plane flight travel"), e("🚀", "rocket launch space"),
                e("🛸", "ufo"), e("🚁", "helicopter"), e("⛵", "sailboat"),
                e("🚢", "ship"), e("🏠", "home house"), e("🏢", "office building"),
                e("🏥", "hospital"), e("🏫", "school"), e("🏛️", "museum"),
                e("⛺", "camping tent"), e("🏖️", "beach"), e("🏔️", "mountain"),
                e("🗽", "statue liberty"), e("🗼", "tokyo tower"), e("🗺️", "map")
            )
        ),
        EmojiSection(
            id = "objects",
            tabIcon = "💡",
            title = "Objects & Tech",
            items = listOf(
                e("⌚", "watch time"), e("📱", "phone mobile smartphone"), e("📲", "phone call"),
                e("💻", "laptop computer"), e("⌨️", "keyboard typing"), e("🖥️", "desktop monitor"),
                e("🖨️", "printer"), e("🖱️", "mouse"), e("💾", "floppy save"),
                e("💿", "cd disc"), e("📀", "dvd"), e("📷", "camera photo"),
                e("📸", "camera flash"), e("📹", "video camera"), e("🎥", "cinema"),
                e("☎️", "telephone"), e("📞", "phone receiver"), e("📺", "tv"),
                e("📻", "radio"), e("🎙️", "studio mic podcast"), e("⏰", "alarm clock"),
                e("⏱️", "stopwatch timer"), e("🔋", "battery power"), e("🔌", "plug charge"),
                e("💡", "bulb idea"), e("🔦", "flashlight"), e("🕯️", "candle"),
                e("💸", "money cash"), e("💵", "dollar"), e("💳", "credit card"),
                e("💎", "gem diamond"), e("⚖️", "scale balance"), e("🔧", "wrench tool fix"),
                e("🔨", "hammer"), e("⚙️", "gear settings"), e("🧲", "magnet"),
                e("🔫", "water gun"), e("💣", "bomb"), e("🧨", "firecracker"),
                e("🛡️", "shield security privacy"), e("🔑", "key lock"), e("🗝️", "old key"),
                e("🔒", "lock secure private"), e("🔓", "unlock"), e("📦", "box package"),
                e("📫", "mailbox"), e("✉️", "email envelope"), e("📝", "note memo write"),
                e("📄", "document file"), e("📁", "folder"), e("📅", "calendar date"),
                e("📈", "chart up"), e("📉", "chart down"), e("📌", "pin"),
                e("📎", "paperclip"), e("✂️", "scissors cut"), e("🗑️", "trash delete"),
                e("🔍", "search magnify"), e("🔎", "search"), e("📚", "books"),
                e("📖", "open book read"), e("🎁", "gift present"), e("🎈", "balloon")
            )
        ),
        EmojiSection(
            id = "symbols",
            tabIcon = "❤️",
            title = "Symbols & Flags",
            items = listOf(
                e("❤️", "red heart love"), e("🩷", "pink heart"), e("🧡", "orange heart"),
                e("💛", "yellow heart"), e("💚", "green heart"), e("💙", "blue heart"),
                e("💜", "purple heart"), e("🖤", "black heart"), e("🤍", "white heart"),
                e("🤎", "brown heart"), e("💔", "broken heart"), e("❤️‍🔥", "heart fire"),
                e("💕", "two hearts"), e("💞", "revolving hearts"), e("💓", "beating heart"),
                e("💗", "growing heart"), e("💖", "sparkling heart"), e("💘", "cupid heart"),
                e("💝", "gift heart"), e("✨", "sparkles magic ai"), e("💫", "dizzy star"),
                e("💥", "boom explosion"), e("💯", "100 hundred perfect"), e("💢", "anger"),
                e("💬", "speech bubble chat"), e("💭", "thought bubble"), e("💤", "zzz sleep"),
                e("✅", "check yes done"), e("☑️", "checkbox"), e("✔️", "checkmark"),
                e("❌", "cross no cancel"), e("❎", "cross"), e("➕", "plus add"),
                e("➖", "minus"), e("➗", "divide"), e("✖️", "multiply"),
                e("♾️", "infinity"), e("‼️", "double exclamation"), e("⁉️", "interrobang"),
                e("❓", "question"), e("❗", "exclamation"), e("⚠️", "warning alert"),
                e("🚫", "prohibited ban"), e("♻️", "recycle"), e("🔱", "trident"),
                e("⚜️", "fleur"), e("🔰", "beginner"), e("⭕", "circle"),
                e("🔴", "red circle"), e("🟠", "orange circle"), e("🟡", "yellow circle"),
                e("🟢", "green circle"), e("🔵", "blue circle"), e("🟣", "purple circle"),
                e("⚫", "black circle"), e("⚪", "white circle"), e("🔺", "red triangle"),
                e("➡️", "arrow right"), e("⬅️", "arrow left"), e("⬆️", "arrow up"),
                e("⬇️", "arrow down"), e("🔄", "refresh cycle"), e("🎵", "music note"),
                e("🎶", "music notes"), e("🇮🇳", "india flag in"), e("🇺🇸", "usa america flag us"),
                e("🇬🇧", "uk britain flag gb"), e("🇯🇵", "japan flag jp"), e("🇨🇦", "canada flag ca"),
                e("🇩🇪", "germany flag de"), e("🇫🇷", "france flag fr"), e("🇰🇷", "korea flag kr"),
                e("🇦🇺", "australia flag au"), e("🇧🇷", "brazil flag br"), e("🇪🇸", "spain flag es"),
                e("🇮🇹", "italy flag it"), e("🇨🇳", "china flag cn"), e("🇸🇬", "singapore flag sg")
            )
        )
    )

    private val allEntries: List<EmojiEntry> = categories.flatMap { it.items }

    fun search(query: String, limit: Int = 48): List<String> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        val exactStart = ArrayList<String>()
        val contains = ArrayList<String>()
        for (item in allEntries) {
            val words = item.keywords.split(' ')
            if (words.any { it.startsWith(q) }) {
                exactStart.add(item.glyph)
            } else if (item.keywords.contains(q)) {
                contains.add(item.glyph)
            }
        }
        return (exactStart + contains).distinct().take(limit)
    }

    fun totalCount(): Int = allEntries.size
}
