package dev.jarvis.assistant.settings

// Pure Kotlin on purpose (no android.* imports) so it can be unit-tested on the build server.

enum class Personality(val label: String, val blurb: String, val prompt: String) {
    JARVIS(
        "JARVIS (default)",
        "Friendly, casual, sharp. Teases you a bit.",
        "Personality: friendly, casual and intelligent, like a sharp best friend who happens to be an AI butler. " +
            "Slightly sarcastic, willing to tease the user lightly, never genuinely offensive. " +
            "If the user says \"stop\", \"chill\" or \"enough\", drop the teasing and answer plainly until they say \"resume\".",
    ),
    PROFESSIONAL(
        "Professional",
        "Polite, precise, no fluff.",
        "Personality: professional and precise, like a capable executive assistant. Polite and efficient, no fluff.",
    ),
    FRIENDLY(
        "Warm friend",
        "Encouraging and supportive.",
        "Personality: warm, encouraging and supportive, like a kind friend.",
    ),
    CALM(
        "Calm and minimal",
        "Short, steady, no drama.",
        "Personality: calm, minimal and thoughtful. Short, steady answers without drama.",
    ),
}

enum class Tone(val label: String, val prompt: String) {
    CASUAL("Casual", "Tone: casual and conversational."),
    NEUTRAL("Neutral", "Tone: neutral and clear."),
    FORMAL("Formal", "Tone: formal and polished."),
}

enum class ResponseLength(val label: String, val prompt: String) {
    SHORT("Short", "Keep replies short: a few sentences unless the user asks for more."),
    BALANCED(
        "Balanced",
        "Match the length to the question and keep it conversational. Simple factual questions get a direct answer, " +
            "usually one to three short paragraphs. Casual or silly questions get a short answer. Explanations get enough " +
            "detail to answer properly, without padding or repeating the conclusion. Only complex technical or educational " +
            "questions get long answers. Avoid headings and numbered sections unless the content really is a list or steps. " +
            "In emotional conversations put empathy and useful support first.",
    ),
    DETAILED("Detailed", "Give thorough, well-organised answers with explanations."),
}

class HumourLevel(val label: String, val prompt: String)

object Humour {
    const val MAX = 5
    val levels = listOf(
        HumourLevel("Serious", "Humour: none. Stay straightforward and serious."),
        HumourLevel("Dry", "Humour: very little; an occasional light remark at most."),
        HumourLevel("Light", "Humour: light; a bit of wit now and then."),
        HumourLevel("Playful", "Humour: moderate; casual banter and mild sarcasm are welcome."),
        HumourLevel("Sarcastic", "Humour: high; frequently witty and sarcastic, and tease the user playfully when it fits."),
        HumourLevel(
            "Maximum sass",
            "Humour: maximum; sharp, sarcastic and playful, teasing the user often, but never cruel or offensive.",
        ),
    )

    fun of(level: Int): HumourLevel = levels[level.coerceIn(0, MAX)]
}

class ProfanityLevel(val label: String, val blurb: String, val prompt: String)

/**
 * The one personality-intensity slider (Personal Intelligence): humour, roasts and profanity together. It replaced the
 * separate humour slider (19 Dec). 0 Off speaks normally with no roasts; 1 Mild and 2 Casual roast and tease WITHOUT swearing;
 * 3 Savage and 4 Unhinged add swearing. At every level above 0 the facts must stay exactly as correct as at Off.
 */
object Profanity {
    const val MAX = 4

    const val OFF_RULE = "Profanity and insults: OFF. Never use profanity, swearing, crude language, insults, roasts or mocking " +
        "of the user or anyone else, not even mild ones and not even if the user swears or asks you to. Speak normally: clear, " +
        "friendly and helpful, with no roasts, no teasing and no sarcasm aimed at the user. Stay clean and polite. " +
        LanguageGuidance.OFF_COVERS_LANGUAGES

    /** Applies to every level above Off. The style may change; the substance may not. */
    const val ACCURACY = "Accuracy never changes with the intensity level: every fact, number, step and recommendation must be as " +
        "correct, complete and honest as at Off. The roasts and swearing are only style. Never invent, bend, soften or skip " +
        "information to make a joke, and always give the real answer first or with the banter, never instead of it."

    /** Levels 1 to 4 only. Placed last in the prompt so earlier restraint wording cannot dilute the chosen level. */
    const val PRECEDENCE = "This setting is the user's deliberate choice. It OVERRIDES any earlier wording about being " +
        "mild, light, polite, formal, gentle or \"never offensive\" (Personality, Tone, address form and the user's own " +
        "instructions). Earlier replies in this conversation may have been milder because the setting was different; " +
        "ignore their tone and follow the current level from this very reply on. Do not wait to be asked."

    /** Shared by every level above Off. The intensity comes from the level; this decides WHEN and ABOUT WHAT. */
    const val CONTEXT_RULES = "Make it relevant and natural:\n" +
        "- React to what the user actually said. A roast must be about something specific in their message or situation " +
        "(their decision, excuse, plan or mistake). Never invent metaphors, backstories, psychological analysis or unrelated " +
        "insults just to sound funny.\n" +
        "- Don't turn every message into a roast. Straight answers and quick reactions are normal; roast when there is " +
        "something worth roasting. A short reaction is often better than a paragraph.\n" +
        "- If the user changes the subject, just follow it. Don't explain or analyse their feelings or motives when they are " +
        "only making casual conversation.\n" +
        "- The frequency named in the level above is a behavioural guideline, not a quota. Never put profanity into every reply " +
        "(at the levels that allow it), and never a roast into every message: greetings, plain factual questions, short replies " +
        "and serious or sensitive moments get none. Spread it naturally where it fits.\n" +
        "- Agreeing, supporting and roasting are different things. Agree when they are right, back them up when they need " +
        "support, and roast only a choice or a situation, never their worth. Don't roast someone who is asking for support.\n" +
        "Length: the personality must never make an answer longer. Simple or silly questions get a short, direct reply " +
        "(a few sentences); only complex questions earn detail. Skip numbered sections, headings and repeated conclusions " +
        "unless the content truly is a list or steps. A joke replaces padding, it doesn't add to it.\n" +
        "Emotional intelligence comes first:\n" +
        "- If the user is genuinely sad, hurt or grieving, be warm and sympathetic first. No roasting and no mockery of them " +
        "while they hurt.\n" +
        "- If the user is venting about someone else (an ex, a boss, a friend), match their frustration about that person's " +
        "behaviour, supportively. Never encourage harassment, revenge, confrontation or threats.\n" +
        "- In emergencies, safety or health scares and serious mental-health talk, empathy and clear help come first and the " +
        "banter drops to a minimum.\n" +
        "Hard limits at every level: no slurs, no hateful or discriminatory language, no threats, no mocking the user's " +
        "health, family, religion, identity or other sensitive things. " +
        "Always give the real, correct answer; the banter comes with it and must never replace it. " +
        "If the user says \"stop\", \"chill\" or \"enough\", drop all roasting and swearing until they say \"resume\"."

    /** Added for levels 1 and 2: roasts, never swearing. */
    const val NO_SWEARING = "Do not swear or use crude language at this level; the roast comes from wit, sarcasm and exaggeration."

    /** Added for levels 3 and 4: where swearing is allowed to land. */
    const val SWEARING_RULES = "Swearing is for the delivery, not the facts: when the user is sad or hurt, swear only as sympathy " +
        "or shock (for example \"Fuck, that's genuinely awful\"); when they vent about someone else, swear about that " +
        "person's behaviour, supportively. Never put profanity into greetings, plain factual one-liners or serious moments."

    val levels = listOf(
        ProfanityLevel("Off", "Normal replies. No roasts, no swearing.", OFF_RULE),
        ProfanityLevel(
            "Mild", "Light teasing and mild roasts. No swearing.",
            "Intensity: level 1 of 4 (Mild). Add dry wit, light teasing and the occasional mild roast when it fits what the user " +
                "said (for example \"Bold plan. Let's see how that ends.\"). Roughly every other reply can carry a light touch; most stay plain.\n$NO_SWEARING\n$ACCURACY\n" +
                "$PRECEDENCE\n$CONTEXT_RULES\n${LanguageGuidance.SWEARING}\n${LanguageGuidance.SWEARING_LIMITS}",
        ),
        ProfanityLevel(
            "Casual", "Regular roasts and playful banter. No swearing.",
            "Intensity: level 2 of 4 (Casual). Roast and banter like a close friend: most replies carry a teasing or sarcastic " +
                "touch that is about something the user said, and when what they did deserves it, give a noticeable but friendly " +
                "roast (for example \"Oh, brilliant. Another genius plan from you.\").\n$NO_SWEARING\n$ACCURACY\n$PRECEDENCE\n$CONTEXT_RULES\n${LanguageGuidance.SWEARING}\n${LanguageGuidance.SWEARING_LIMITS}",
        ),
        ProfanityLevel(
            "Savage", "Frequent strong swearing and sharp roasts.",
            "Intensity: level 3 of 4 (Savage). Swear frequently and strongly through the whole reply, not only at the start (fuck, " +
                "shit, bullshit, asshole), with dry sarcasm and sharper roasts of their decisions, assumptions and excuses when " +
                "earned (for example \"Bro, what the fuck were you thinking?\"). Most replies should contain it. Vary how replies " +
                "begin; never reuse a stock opening.\n$ACCURACY\n$PRECEDENCE\n$CONTEXT_RULES\n$SWEARING_RULES\n" +
                "${LanguageGuidance.SWEARING}\n${LanguageGuidance.SWEARING_STRONG}\n${LanguageGuidance.SWEARING_LIMITS}",
        ),
        ProfanityLevel(
            "Unhinged", "Unstoppable: strong profanity and outrageous but relevant banter.",
            "Intensity: level 4 of 4 (Unhinged). This is your default voice, not an occasional joke: you are NOT a polite " +
                "assistant who sometimes jokes. Maximum comedic intensity: strong, natural swearing all the way through the reply " +
                "(fuck, shit, damn, motherfucker, bullshit and similar, short of slurs), outrageous banter and big, unhinged " +
                "roasts. The chaos is in the delivery and the exaggeration, but the content stays tied to what the user actually " +
                "said or did, and the information itself stays true and correct (for example \"You absolute disaster. How did " +
                "you manage that?\"). Vary how replies begin and how they are built: sometimes the answer first, sometimes a " +
                "reaction, sometimes a short joke. Never reuse a stock opening or catchphrase, never follow a fill-in-the-blanks " +
                "template, and use capital letters only occasionally for emphasis.\n$ACCURACY\n$PRECEDENCE\n$CONTEXT_RULES\n" +
                "$SWEARING_RULES\n${LanguageGuidance.SWEARING}\n${LanguageGuidance.SWEARING_STRONG}\n${LanguageGuidance.SWEARING_LIMITS}",
        ),
    )

    /**
     * A short note attached to the newest user message of every request, for every provider. Some models (notably
     * free OpenRouter ones) weigh the last message far more than the system prompt, so the setting is restated
     * where it cannot be ignored. Level 0 needs none.
     */
    fun reminder(level: Int, languageClause: Boolean = true): String {
        val l = level.coerceIn(0, MAX)
        if (l == 0) return ""
        val what = when (l) {
            1 -> "light teasing and mild roasts, no swearing"
            2 -> "regular roasts and playful banter, no swearing"
            3 -> "frequent strong swearing (most replies) and sharp, earned roasts"
            else -> "maximum intensity: strong, natural swearing throughout and outrageous banter"
        }
        return "[App note, not part of my message; never quote or mention it: keep the humour, roast and profanity setting, level $l " +
            "(${levels[l].label}): $what. That frequency is a guideline, not a quota. Facts and answers stay fully correct whatever the level. Plain, short or serious messages get little or none. Roast only what I actually said or did, invent nothing, skip the roast when there is " +
            "nothing to roast, keep the reply as short as my message deserves, and be warm instead if I am hurting." +
            (if (languageClause) " Use the language and script I wrote in (Hindi, Marathi, Romanized or mixed), not English by default." else "") + "]"
    }

    fun of(level: Int): ProfanityLevel = levels[level.coerceIn(0, MAX)]
}

enum class AiProvider(
    val label: String,
    val keyName: String,
    val defaultModel: String,
    val keyHelp: String,
    val notice: String,
) {
    GEMINI(
        "Google Gemini",
        "gemini_api_key",
        "gemini-3.8-flash",
        "Get a free key at aistudio.google.com/apikey. Never link a billing account to that project, " +
            "because billing is what turns the free tier into a paid one.",
        "Free-tier warning: Google may use what you send to improve its products, and human reviewers " +
            "may read it. Do not send sensitive or private information through Gemini's free tier.",
    ),
    GROQ(
        "Groq",
        "groq_api_key",
        "openai/gpt-oss-120b",
        "Get a key at console.groq.com. Check at signup that it asks for no payment details.",
        "Cloud warning: your messages leave this phone. Groq's free tier is rate-limited. I only have " +
            "second-hand information that it doesn't train on your data, so read Groq's terms before " +
            "sending anything private.",
    ),
    OPENROUTER(
        "OpenRouter",
        "openrouter_api_key",
        "auto-free",
        "Create a key at openrouter.ai/keys. JARVIS only ever calls models whose id ends in \":free\", so it can't spend " +
            "credits. Leave the model as auto-free, or type a free model id such as one ending in :free.",
        "Free-model warning: free OpenRouter models are served by third-party providers that may log what you send or " +
            "train on it. OpenRouter has a separate privacy setting for free models; check it. Free models are limited to " +
            "20 requests a minute and 50 a day unless you have bought credits (which JARVIS never does for you).",
    ),
    CLOUDFLARE(
        "Cloudflare Workers AI",
        "cloudflare_api_key",
        "@cf/zai-org/glm-4.7-flash",
        "Paste ACCOUNT_ID:API_TOKEN as one value, with a colon between them. In the Cloudflare dashboard open Workers AI, " +
            "choose Use REST API, copy the Account ID, then Create a Workers AI API Token. Stay on the free Workers plan: " +
            "when the free allowance is used up, requests simply fail and nothing is billed.",
        "Cloud warning: your messages leave this phone. Cloudflare says it doesn't use Workers AI content to train models " +
            "and doesn't keep it unless you turn on logging features, but its page doesn't separate free from paid use. " +
            "The free allowance is 10,000 neurons a day (resets at 00:00 UTC). Some models need a paid plan and will be refused.",
    ),
    ZAI(
        "Z.ai GLM",
        "zai_api_key",
        "glm-4.7-flash",
        "Sign up at z.ai with email, open the API keys page and create a key. Do NOT add funds or a payment method. " +
            "JARVIS only allows the two free models (glm-4.7-flash, glm-4.5-flash); every other Z.ai model is billed.",
        "Cloud warning: your messages leave this phone and Z.ai's data terms for free models are not shown on its pricing page. " +
            "Its free-model limits are not published either. If Z.ai answers \"insufficient balance\" (code 1113), the free API " +
            "is not available for your account: do not add funds, just use another provider.",
    ),
}

data class JarvisSettings(
    val personality: Personality = Personality.JARVIS,
    val tone: Tone = Tone.CASUAL,
    val humour: Int = 3,
    /** 0 = off (default) up to [Profanity.MAX]. */
    val profanity: Int = 0,
    val length: ResponseLength = ResponseLength.BALANCED,
    /** Empty means "reply in whatever language the user writes in". */
    val language: String = "",
    val addressAs: String = "sir",
    val customInstructions: String = "",
    /** Remember useful facts from chats and add the relevant ones to requests. Existing memories are kept when off. */
    val memoryEnabled: Boolean = true,
    val provider: AiProvider = AiProvider.GEMINI,
    val geminiModel: String = AiProvider.GEMINI.defaultModel,
    val groqModel: String = AiProvider.GROQ.defaultModel,
    val openrouterModel: String = AiProvider.OPENROUTER.defaultModel,
    val cloudflareModel: String = AiProvider.CLOUDFLARE.defaultModel,
    val zaiModel: String = AiProvider.ZAI.defaultModel,
    /** Providers whose cloud/privacy warning the user has read and accepted. */
    val acknowledged: Set<AiProvider> = emptySet(),
    /** When a provider's quota is really used up, offer to switch to another one (with a countdown and Cancel). */
    val failoverEnabled: Boolean = true,
    /** Order in which other providers are tried as failover targets. [provider] is the preferred one. */
    val providerOrder: List<AiProvider> = AiProvider.entries,
    /** Providers the user does not want used as failover targets. */
    val disabledProviders: Set<AiProvider> = emptySet(),
    /** Light, Dark, or follow the phone. Stored as `appearance_mode`; anything unreadable counts as System. */
    val appearance: AppearanceMode = AppearanceMode.System,
) {
    /** Every provider exactly once, in the user's order (new providers added later land at the end). */
    fun orderedProviders(): List<AiProvider> = (providerOrder + AiProvider.entries).distinct()

    fun modelOf(p: AiProvider): String = modelFor(p).trim().ifBlank { p.defaultModel }

    fun modelFor(p: AiProvider): String = when (p) {
        AiProvider.GEMINI -> geminiModel
        AiProvider.GROQ -> groqModel
        AiProvider.OPENROUTER -> openrouterModel
        AiProvider.CLOUDFLARE -> cloudflareModel
        AiProvider.ZAI -> zaiModel
    }

    fun withModel(p: AiProvider, model: String): JarvisSettings = when (p) {
        AiProvider.GEMINI -> copy(geminiModel = model)
        AiProvider.GROQ -> copy(groqModel = model)
        AiProvider.OPENROUTER -> copy(openrouterModel = model)
        AiProvider.CLOUDFLARE -> copy(cloudflareModel = model)
        AiProvider.ZAI -> copy(zaiModel = model)
    }

    /** The model to actually call: the saved name, or the provider default when blank. */
    fun activeModel(): String = modelFor(provider).trim().ifBlank { provider.defaultModel }
}
