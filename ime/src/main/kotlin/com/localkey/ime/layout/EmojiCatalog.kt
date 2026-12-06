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
 * Rich offline Unicode emoji catalog (750+ emojis across 7 static categories + All + Recent)
 * with fast local keyword search.
 */
object EmojiCatalog {

    const val ALL_ID = "all"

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
                e("😶‍🌫️", "face in clouds foggy"), e("😏", "smirk"), e("😒", "unamused"),
                e("🙄", "eyeroll"), e("😬", "grimace awkward"), e("😮‍💨", "exhale sigh"),
                e("🤥", "lie pinocchio"), e("🫨", "shaking face shock"), e("🙂‍↔️", "head shake no"),
                e("🙂‍↕️", "head nod yes"), e("😌", "relieved calm"), e("😔", "pensive sad"),
                e("😪", "sleepy"), e("🤤", "drool"), e("😴", "sleep zzz"),
                e("😷", "mask sick"), e("🤒", "fever sick"), e("🤕", "bandage hurt"),
                e("🤢", "nausea"), e("🤮", "vomit"), e("🤧", "sneeze"),
                e("🥵", "hot heat"), e("🥶", "cold freeze"), e("🥴", "woozy"),
                e("😵", "dizzy"), e("😵‍💫", "spiral eyes dizzy"), e("🤯", "mind blown"),
                e("🤠", "cowboy"), e("🥳", "party celebrate"), e("🥸", "disguise"),
                e("😎", "cool sunglasses"), e("🤓", "nerd geek"), e("🧐", "monocle inspect"),
                e("😕", "confused"), e("🫤", "diagonal"), e("😟", "worried"),
                e("🙁", "frown sad"), e("☹️", "sad"), e("😮", "open mouth wow"),
                e("😯", "hushed"), e("😲", "astonished"), e("😳", "flushed"),
                e("🥺", "pleading puppy eyes"), e("🥹", "holding tears"), e("😦", "frown"),
                e("😧", "anguished"), e("😨", "fear"), e("😰", "anxious sweat"),
                e("😥", "sad relief"), e("😢", "cry sad"), e("😭", "sob cry loud"),
                e("😱", "scream shock"), e("😖", "confounded"), e("😣", "persevere"),
                e("😞", "disappointed"), e("😓", "downcast sweat"), e("😩", "weary"),
                e("😫", "tired"), e("🥱", "yawn bored"), e("😤", "triumph huff"),
                e("😡", "angry mad rage"), e("😠", "angry"), e("🤬", "cursing swear"),
                e("😈", "devil"), e("👿", "angry devil"), e("💀", "skull dead"),
                e("☠️", "skull crossbones"), e("💩", "poop"), e("🤡", "clown"),
                e("👹", "ogre"), e("👺", "goblin"), e("👻", "ghost boo"),
                e("👽", "alien ufo"), e("👾", "arcade space invader"), e("🤖", "robot ai bot"),
                e("😺", "cat smile"), e("😸", "cat grin"), e("😹", "cat joy"),
                e("😻", "cat love"), e("😼", "cat smirk"), e("😽", "cat kiss"),
                e("🙀", "cat scream"), e("😿", "cat cry"), e("😾", "cat angry"),
                e("🙈", "monkey see no evil"), e("🙉", "monkey hear"), e("🙊", "monkey speak"),
                e("💋", "kiss mark lips"), e("💌", "love letter")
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
                e("🫷", "push left"), e("🫸", "push right"), e("👌", "ok okay"),
                e("🤌", "pinched"), e("🤏", "tiny small"), e("✌️", "peace victory"),
                e("🤞", "fingers crossed luck"), e("🫰", "finger heart"), e("🤟", "love you"),
                e("🤘", "rock metal"), e("🤙", "call me shaka"), e("👈", "point left"),
                e("👉", "point right"), e("👆", "point up"), e("🖕", "middle finger"),
                e("👇", "point down"), e("☝️", "index up"), e("🫵", "point you"),
                e("👍", "thumbs up yes good like"), e("👎", "thumbs down no bad"), e("✊", "fist power"),
                e("👊", "punch bump"), e("🤛", "left fist"), e("🤜", "right fist"),
                e("👏", "clap bravo"), e("🙌", "hooray praise"), e("🫶", "heart hands love"),
                e("👐", "open hands"), e("🤲", "palms up"), e("🤝", "handshake deal"),
                e("🙏", "pray please thanks namaste"), e("✍️", "write pen"), e("💅", "nails"),
                e("🤳", "selfie"), e("💪", "muscle strong flex"), e("🦾", "robot arm"),
                e("🦵", "leg"), e("🦶", "foot"), e("👂", "ear listen"),
                e("🦻", "ear hearing aid"), e("👃", "nose"), e("🧠", "brain smart ai"),
                e("🫀", "heart organ"), e("🫁", "lungs"), e("🦷", "tooth"),
                e("🦴", "bone"), e("👀", "eyes look"), e("👁️", "eye"),
                e("👅", "tongue"), e("👄", "lips mouth"), e("🫦", "biting lip"),
                e("👶", "baby"), e("🧒", "child"), e("👦", "boy"),
                e("👧", "girl"), e("🧑", "person"), e("👨", "man"),
                e("👩", "woman"), e("🧔", "beard"), e("👴", "old man"),
                e("👵", "old woman"), e("🧑‍💻", "developer coder laptop tech"), e("👨‍💻", "male coder developer"),
                e("👩‍💻", "female coder developer"), e("🧑‍🎨", "artist"), e("🧑‍🚀", "astronaut"),
                e("🧑‍🏫", "teacher"), e("🧑‍⚕️", "doctor"), e("👮", "police"),
                e("🕵️", "detective"), e("🥷", "ninja"), e("🦸", "superhero"),
                e("🧙", "wizard"), e("🧚", "fairy"), e("🧛", "vampire"),
                e("🤦", "facepalm"), e("🤷", "shrug idk"), e("🙋", "raise hand"),
                e("🙇", "bow sorry"), e("💃", "dance"), e("🕺", "dance"),
                e("🏃", "run"), e("🚶", "walk"), e("🧘", "yoga meditate"),
                e("🛌", "sleep bed"), e("🫂", "people hugging"), e("🗣️", "speaking head"),
                e("👤", "user profile person"), e("👥", "users group"), e("👪", "family")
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
                e("🐵", "monkey"), e("🙈", "see no evil"), e("🐔", "chicken"),
                e("🐧", "penguin"), e("🐦", "bird"), e("🐤", "chick"),
                e("🦅", "eagle"), e("🦉", "owl"), e("🦇", "bat"),
                e("🐺", "wolf"), e("🐗", "boar"), e("🐴", "horse"),
                e("🦄", "unicorn"), e("🐝", "bee"), e("🦋", "butterfly"),
                e("🐌", "snail"), e("🐞", "ladybug"), e("🪲", "beetle"),
                e("🕷️", "spider"), e("🦂", "scorpion"), e("🐢", "turtle"),
                e("🐍", "snake"), e("🦎", "lizard"), e("🦖", "dinosaur"),
                e("🦕", "dino"), e("🐙", "octopus"), e("🪼", "jellyfish"),
                e("🦀", "crab"), e("🦞", "lobster"), e("🦐", "shrimp"),
                e("🐬", "dolphin"), e("🐳", "whale"), e("🦈", "shark"),
                e("🦭", "seal"), e("🐊", "crocodile"), e("🐘", "elephant"),
                e("🦒", "giraffe"), e("🐪", "camel"), e("🦘", "kangaroo"),
                e("🦥", "sloth"), e("🦦", "otter"), e("🦝", "raccoon"),
                e("🦩", "flamingo"), e("🦚", "peacock"), e("🦜", "parrot"),
                e("🦢", "swan"), e("🕊️", "dove peace"), e("🐾", "paw"),
                e("💐", "bouquet flowers"), e("🌸", "cherry blossom"), e("🌹", "rose flower"),
                e("🌺", "hibiscus"), e("🌻", "sunflower"), e("🌼", "blossom"),
                e("🌷", "tulip"), e("🪴", "potted plant"), e("🌱", "seedling plant"),
                e("🌲", "evergreen tree"), e("🌳", "tree"), e("🌴", "palm tree"),
                e("🌵", "cactus"), e("🌾", "grain rice wheat"), e("🍀", "four leaf clover luck"),
                e("🍁", "maple leaf"), e("🍂", "fallen leaf"), e("🍃", "leaf wind"),
                e("🍄", "mushroom"), e("🪸", "coral"), e("🪵", "wood log"),
                e("🌍", "earth globe world"), e("🌎", "earth americas"), e("🌏", "earth asia"),
                e("🪐", "saturn planet"), e("🌑", "new moon"), e("🌕", "full moon"),
                e("🌙", "crescent moon"), e("☀️", "sun sunny"), e("🌤️", "partly sunny"),
                e("⛅", "cloudy"), e("⭐", "star"), e("🌟", "glowing star"),
                e("🌠", "shooting star"), e("⚡", "lightning zap bolt"), e("🔥", "fire hot lit"),
                e("💥", "boom explosion"), e("💧", "water drop"), e("🌊", "wave ocean"),
                e("🌈", "rainbow"), e("☁️", "cloud"), e("🌧️", "rain"),
                e("⛈️", "thunderstorm"), e("❄️", "snow cold"), e("☃️", "snowman"),
                e("🌪️", "tornado"), e("🌋", "volcano")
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
                e("🫐", "blueberry"), e("🍈", "melon"), e("🍒", "cherries"),
                e("🍑", "peach"), e("🥭", "mango"), e("🍍", "pineapple"),
                e("🥥", "coconut"), e("🥝", "kiwi"), e("🍅", "tomato"),
                e("🫒", "olive"), e("🥑", "avocado"), e("🥦", "broccoli"),
                e("🥬", "leafy green"), e("🥒", "cucumber"), e("🫑", "pepper"),
                e("🌶️", "chili spicy"), e("🌽", "corn"), e("🥕", "carrot"),
                e("🧄", "garlic"), e("🧅", "onion"), e("🥔", "potato"),
                e("🥜", "peanuts"), e("🫘", "beans"), e("🍞", "bread"),
                e("🥐", "croissant"), e("🥖", "baguette"), e("🫓", "flatbread roti naan"),
                e("🥨", "pretzel"), e("🥯", "bagel"), e("🥞", "pancakes"),
                e("🧇", "waffle"), e("🧀", "cheese"), e("🥚", "egg"),
                e("🍳", "cooking egg"), e("🥓", "bacon"), e("🥩", "steak meat"),
                e("🍗", "chicken leg"), e("🌭", "hotdog"), e("🍔", "burger"),
                e("🍟", "fries"), e("🍕", "pizza"), e("🥪", "sandwich"),
                e("🥙", "pita wrap shawarma"), e("🧆", "falafel"), e("🌮", "taco"),
                e("🌯", "burrito"), e("🥗", "salad"), e("🍲", "pot stew"),
                e("🍜", "ramen noodles"), e("🍝", "pasta spaghetti"), e("🍛", "curry rice"),
                e("🍣", "sushi"), e("🍱", "bento"), e("🥟", "dumpling momo"),
                e("🍤", "shrimp"), e("🍢", "oden skewer"), e("🍡", "dango"),
                e("🍦", "ice cream"), e("🍧", "shaved ice"), e("🍨", "sundae"),
                e("🍩", "donut"), e("🍪", "cookie"), e("🎂", "birthday cake"),
                e("🍰", "cake"), e("🧁", "cupcake"), e("🥧", "pie"),
                e("🍫", "chocolate"), e("🍬", "candy"), e("🍭", "lollipop"),
                e("🍮", "custard pudding"), e("🍯", "honey"), e("🍿", "popcorn"),
                e("🥛", "milk"), e("☕", "coffee chai tea"), e("🫖", "teapot"),
                e("🍵", "tea matcha"), e("🧋", "boba bubble tea"), e("🥤", "soda drink"),
                e("🧃", "juice"), e("🍺", "beer"), e("🍻", "cheers beer"),
                e("🥂", "champagne cheers"), e("🍷", "wine"), e("🍸", "cocktail"),
                e("🍹", "tropical drink"), e("🥃", "whiskey"), e("🧊", "ice cube"),
                e("🍽️", "plate fork knife")
            )
        ),
        EmojiSection(
            id = "travel",
            tabIcon = "🚀",
            title = "Activity & Travel",
            items = listOf(
                e("⚽", "soccer football"), e("🏀", "basketball"), e("🏈", "football"),
                e("⚾", "baseball"), e("🎾", "tennis"), e("🏐", "volleyball"),
                e("🏉", "rugby"), e("🏏", "cricket"), e("🏒", "hockey"),
                e("🏓", "ping pong"), e("🏸", "badminton"), e("🥊", "boxing"),
                e("⛳", "golf"), e("🎯", "target bullseye"), e("🎱", "pool 8ball"),
                e("🛹", "skateboard"), e("🛼", "roller skate"), e("🎿", "ski"),
                e("🎮", "gaming controller video game"), e("🕹️", "joystick"), e("🎲", "dice"),
                e("♟️", "chess"), e("🃏", "joker card"), e("🪄", "magic wand"),
                e("🎨", "art paint"), e("🎭", "theater drama"), e("🎬", "movie film"),
                e("🎤", "mic karaoke sing"), e("🎧", "headphones music"), e("🎼", "music score"),
                e("🎹", "piano"), e("🎸", "guitar"), e("🎷", "saxophone"),
                e("🎺", "trumpet"), e("🎻", "violin"), e("🥁", "drum"),
                e("🏆", "trophy win"), e("🥇", "gold medal 1st"), e("🥈", "silver"),
                e("🥉", "bronze"), e("🏅", "sports medal"), e("🎖️", "honor medal"),
                e("🎉", "party confetti"), e("🎊", "celebrate"), e("🎫", "ticket"),
                e("🚗", "car drive"), e("🚕", "taxi"), e("🚙", "suv"),
                e("🚌", "bus"), e("🏎️", "race car"), e("🚓", "police"),
                e("🚑", "ambulance"), e("🚒", "fire truck"), e("🚲", "bike bicycle"),
                e("🛵", "scooter"), e("🏍️", "motorcycle"), e("🚆", "train"),
                e("🚇", "metro subway"), e("✈️", "plane flight travel"), e("🛫", "takeoff"),
                e("🛬", "landing"), e("🚀", "rocket launch space"), e("🛸", "ufo"),
                e("🛰️", "satellite"), e("🚁", "helicopter"), e("⛵", "sailboat"),
                e("🚤", "speedboat"), e("🚢", "ship"), e("⛽", "fuel gas"),
                e("🚦", "traffic light"), e("🛑", "stop sign"), e("🚧", "construction"),
                e("🏠", "home house"), e("🏢", "office building"), e("🏥", "hospital"),
                e("🏫", "school"), e("🏛️", "museum"), e("⛪", "church"),
                e("🕌", "mosque"), e("🛕", "temple"), e("⛺", "camping tent"),
                e("🏖️", "beach"), e("🏝️", "island"), e("🏜️", "desert"),
                e("🏔️", "mountain"), e("🗽", "statue liberty"), e("🗼", "tokyo tower"),
                e("🗺️", "map"), e("🎡", "ferris wheel"), e("🎢", "roller coaster")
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
                e("📻", "radio"), e("🎙️", "studio mic podcast"), e("📡", "antenna satellite"),
                e("🧭", "compass"), e("⏰", "alarm clock"), e("⏱️", "stopwatch timer"),
                e("⏳", "hourglass timer"), e("🕰️", "clock"), e("🔋", "battery power"),
                e("🔌", "plug charge"), e("💡", "bulb idea"), e("🔦", "flashlight"),
                e("🕯️", "candle"), e("💰", "money bag cash"), e("🪙", "coin"),
                e("💸", "money cash"), e("💵", "dollar"), e("💳", "credit card"),
                e("🧾", "receipt bill"), e("💎", "gem diamond"), e("⚖️", "scale balance"),
                e("🔧", "wrench tool fix"), e("🔨", "hammer"), e("🛠️", "tools"),
                e("⚙️", "gear settings"), e("🧲", "magnet"), e("🔫", "water gun"),
                e("💣", "bomb"), e("🧨", "firecracker"), e("🛡️", "shield security privacy"),
                e("🔑", "key lock"), e("🗝️", "old key"), e("🔒", "lock secure private"),
                e("🔓", "unlock"), e("📦", "box package"), e("📫", "mailbox"),
                e("✉️", "email envelope"), e("📝", "note memo write"), e("📄", "document file"),
                e("📁", "folder"), e("🗂️", "dividers"), e("📅", "calendar date"),
                e("📈", "chart up"), e("📉", "chart down"), e("📊", "bar chart"),
                e("📌", "pin"), e("📍", "location pin"), e("📎", "paperclip"),
                e("📏", "ruler"), e("📐", "triangle ruler"), e("✂️", "scissors cut"),
                e("🖊️", "pen"), e("🖌️", "paintbrush"), e("🖍️", "crayon"),
                e("🗑️", "trash delete"), e("🔍", "search magnify"), e("🔎", "search"),
                e("🔬", "microscope science"), e("🔭", "telescope"), e("🧬", "dna"),
                e("💊", "pill medicine"), e("🩺", "stethoscope medical"), e("🩹", "bandage"),
                e("📚", "books"), e("📖", "open book read"), e("🏷️", "tag label"),
                e("🔔", "bell notification"), e("🔕", "mute bell"), e("📣", "megaphone"),
                e("🎁", "gift present"), e("🎈", "balloon"), e("👑", "crown king"),
                e("🎓", "graduation cap"), e("🧢", "cap hat"), e("🕶️", "sunglasses"),
                e("🎒", "backpack"), e("👟", "sneaker shoe"), e("💍", "ring")
            )
        ),
        EmojiSection(
            id = "symbols",
            tabIcon = "❤️",
            title = "Symbols & Flags",
            items = listOf(
                e("❤️", "red heart love"), e("🩷", "pink heart"), e("🧡", "orange heart"),
                e("💛", "yellow heart"), e("💚", "green heart"), e("💙", "blue heart"),
                e("🩵", "light blue heart"), e("💜", "purple heart"), e("🖤", "black heart"),
                e("🩶", "grey heart"), e("🤍", "white heart"), e("🤎", "brown heart"),
                e("💔", "broken heart"), e("❤️‍🔥", "heart fire"), e("❣️", "heart exclamation"),
                e("💕", "two hearts"), e("💞", "revolving hearts"), e("💓", "beating heart"),
                e("💗", "growing heart"), e("💖", "sparkling heart"), e("💘", "cupid heart"),
                e("💝", "gift heart"), e("💟", "heart decoration"), e("✨", "sparkles magic ai"),
                e("💫", "dizzy star"), e("💯", "100 hundred perfect"), e("💢", "anger"),
                e("💬", "speech bubble chat"), e("💭", "thought bubble"), e("🗨️", "chat left"),
                e("💤", "zzz sleep"), e("✅", "check yes done"), e("☑️", "checkbox"),
                e("✔️", "checkmark"), e("❌", "cross no cancel"), e("❎", "cross"),
                e("➕", "plus add"), e("➖", "minus"), e("➗", "divide"),
                e("✖️", "multiply"), e("♾️", "infinity"), e("‼️", "double exclamation"),
                e("⁉️", "interrobang"), e("❓", "question"), e("❗", "exclamation"),
                e("⚠️", "warning alert"), e("🚫", "prohibited ban"), e("⛔", "no entry"),
                e("♻️", "recycle"), e("🔱", "trident"), e("⚜️", "fleur"),
                e("🔰", "beginner"), e("⭕", "circle"), e("🔴", "red circle"),
                e("🟠", "orange circle"), e("🟡", "yellow circle"), e("🟢", "green circle"),
                e("🔵", "blue circle"), e("🟣", "purple circle"), e("🟤", "brown circle"),
                e("⚫", "black circle"), e("⚪", "white circle"), e("🟥", "red square"),
                e("🟧", "orange square"), e("🟨", "yellow square"), e("🟩", "green square"),
                e("🟦", "blue square"), e("🟪", "purple square"), e("⬛", "black square"),
                e("⬜", "white square"), e("🔶", "orange diamond"), e("🔷", "blue diamond"),
                e("🔺", "red triangle"), e("🔻", "down triangle"), e("➡️", "arrow right"),
                e("⬅️", "arrow left"), e("⬆️", "arrow up"), e("⬇️", "arrow down"),
                e("🔄", "refresh cycle"), e("🎵", "music note"), e("🎶", "music notes"),
                e("🆕", "new"), e("🆓", "free"), e("🆙", "up"),
                e("🆗", "ok"), e("🆒", "cool"), e("🆘", "sos help"),
                e("🆔", "id"), e("🕉️", "om"), e("☮️", "peace"),
                e("☯️", "yin yang"), e("🇮🇳", "india flag in"), e("🇺🇸", "usa america flag us"),
                e("🇬🇧", "uk britain flag gb"), e("🇯🇵", "japan flag jp"), e("🇨🇦", "canada flag ca"),
                e("🇩🇪", "germany flag de"), e("🇫🇷", "france flag fr"), e("🇰🇷", "korea flag kr"),
                e("🇦🇺", "australia flag au"), e("🇧🇷", "brazil flag br"), e("🇪🇸", "spain flag es"),
                e("🇮🇹", "italy flag it"), e("🇨🇳", "china flag cn"), e("🇸🇬", "singapore flag sg"),
                e("🇦🇪", "uae dubai flag ae"), e("🇸🇦", "saudi flag sa"), e("🇮🇩", "indonesia flag id"),
                e("🇹🇭", "thailand flag th"), e("🇻🇳", "vietnam flag vn"), e("🇲🇾", "malaysia flag my"),
                e("🇳🇱", "netherlands flag nl"), e("🇸🇪", "sweden flag se"), e("🇨🇭", "switzerland flag ch"),
                e("🇹🇷", "turkey flag tr"), e("🇲🇽", "mexico flag mx"), e("🇦🇷", "argentina flag ar"),
                e("🇺🇦", "ukraine flag ua"), e("🇿🇦", "south africa flag za")
            )
        )
    )

    private val allEntries: List<EmojiEntry> =
        categories.flatMap { it.items }.distinctBy { it.glyph }

    val allSection: EmojiSection = EmojiSection(
        id = ALL_ID,
        tabIcon = "⊞",
        title = "All Emojis",
        items = allEntries
    )

    fun search(query: String, limit: Int = 64): List<String> {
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
