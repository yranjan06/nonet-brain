package io.bigmoeonedge.app.chat

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

/**
 * Asked of every answer: the 8B model writes about 2 tokens a second on a 6 GB phone, and left to
 * itself it wrote a Hindi answer of about 1,000 tokens (over ten minutes).
 */
private const val BRIEF = " Keep the answer short: a few sentences, unless the person asks for more."

/**
 * The languages NoNet Brain answers in, each with the plain system prompt that asks the model for it.
 * Tried on the phone (22 Dec) and dropped: one system prompt listing all three languages with the
 * language tagged on each message. With a Hindi question in Roman letters the model took the list for
 * a translation task and translated the question instead of answering it. So a conversation keeps one
 * language: switching starts a new conversation (ChatScreen), which also spares re-reading a long
 * history under a changed system prompt (minutes on a phone).
 */
enum class AnswerLanguage(val id: String, val label: String, val system: String, val placeholder: String) {
    HINDI("hi", "हिंदी", "Always answer in Hindi, written in the Devanagari script." + BRIEF, "कुछ भी पूछिए…"),
    HINGLISH(
        "hg", "Hinglish",
        // Kept plain. Tried on the phone (22 Dec) and dropped: "Roman letters only, never Devanagari" made
        // the model argue with itself in English before answering; an example sentence leaked its topic
        // into every answer. A question typed in Devanagari still gets a Devanagari answer (the model
        // follows the script it reads), so Hinglish suggests questions in Roman letters.
        "Always answer in Hinglish: Hindi written in the Roman (English) alphabet, mixed with English words, the way people text in India." + BRIEF,
        "Kuch bhi poochiye…",
    ),
    ENGLISH("en", "English", "Always answer in English." + BRIEF, "Ask anything…");

    companion object {
        fun of(id: String?): AnswerLanguage = values().firstOrNull { it.id == id } ?: HINDI

        /** The language whose system prompt this is, if it is one of NoNet Brain's. */
        fun ofSystem(system: String): AnswerLanguage? = values().firstOrNull { it.system == system }

        private val TAG = Regex("\\n*\\[Answer in (Hindi|Hinglish|English)\\]\\s*$")

        /** A message as the person wrote it: messages sent by one test build carried a language tag. */
        fun shown(text: String): String = TAG.replace(text, "")
    }
}

/** One finished answer's figures, from the engine's `done` summary and the answer's own text. */
data class AnswerFigures(val tokens: Int, val tokS: Double, val words: Int, val hitPct: Double, val firstTokenS: Double) {
    /** Seconds spent writing the answer: its tokens at its speed. */
    val writeS get() = if (tokS > 0) tokens / tokS else 0.0
    /** What a reader gets: words per second of writing. Hindi takes ~2.5 tokens a word, English ~1.4. */
    val wordsS get() = if (writeS > 0) words / writeS else 0.0

    companion object {
        /** Words as a reader counts them: runs of letters or digits, in any script. */
        fun words(text: String): Int = Regex("[\\p{L}\\p{M}\\p{N}]+").findAll(text).count()

        fun of(summary: JSONObject, text: String): AnswerFigures? {
            val tokS = summary.optDouble("tok_s", 0.0)
            val tokens = summary.optInt("tokens", 0)
            if (!(tokS > 0) || tokens <= 0) return null
            return AnswerFigures(tokens, tokS, words(text), summary.optDouble("cache_hit_pct", -1.0), summary.optDouble("ttft_s", 0.0))
        }
    }
}

/**
 * All the answers in one language with one model, as totals: speeds are total tokens (or words) over
 * total writing time, so a long answer weighs as much as its length and a short one does not swing it.
 */
data class LanguageFigures(
    val answers: Int = 0,
    val tokens: Int = 0,
    val words: Int = 0,
    val writeS: Double = 0.0,
    val hitSum: Double = 0.0,
    val hitAnswers: Int = 0,
    val firstSum: Double = 0.0,
) {
    val tokS get() = if (writeS > 0) tokens / writeS else 0.0
    val wordsS get() = if (writeS > 0) words / writeS else 0.0
    val tokensPerWord get() = if (words > 0) tokens.toDouble() / words else 0.0
    val hitPct get() = if (hitAnswers > 0) hitSum / hitAnswers else -1.0
    val firstTokenS get() = if (answers > 0) firstSum / answers else 0.0

    fun plus(a: AnswerFigures) = copy(
        answers = answers + 1,
        tokens = tokens + a.tokens,
        words = words + a.words,
        writeS = writeS + a.writeS,
        hitSum = hitSum + if (a.hitPct >= 0) a.hitPct else 0.0,
        hitAnswers = hitAnswers + if (a.hitPct >= 0) 1 else 0,
        firstSum = firstSum + a.firstTokenS,
    )

    fun json(): JSONObject = JSONObject().put("n", answers).put("tokens", tokens).put("words", words).put("write_s", writeS)
        .put("hit_sum", hitSum).put("hit_n", hitAnswers).put("first_sum", firstSum)

    companion object {
        fun of(o: JSONObject) = LanguageFigures(
            o.optInt("n"), o.optInt("tokens"), o.optInt("words"), o.optDouble("write_s", 0.0),
            o.optDouble("hit_sum", 0.0), o.optInt("hit_n"), o.optDouble("first_sum", 0.0),
        )
    }
}

/**
 * The figures of every finished answer, kept per model and language on the phone. The research behind
 * the app found they differ by language (Hindi finds more of its experts in memory than English, but
 * spends more tokens on each word), so every language keeps its own numbers.
 */
object LanguageStats {
    private const val FILE = "nonet_languages"
    private const val KEY = "stats_v2"
    private val _all = MutableStateFlow<Map<String, LanguageFigures>>(emptyMap())
    val all: StateFlow<Map<String, LanguageFigures>> = _all.asStateFlow()
    private var prefs: SharedPreferences? = null

    fun init(ctx: Context) {
        val p = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        prefs = p
        val o = runCatching { JSONObject(p.getString(KEY, null) ?: "{}") }.getOrDefault(JSONObject())
        _all.value = o.keys().asSequence().associateWith { k -> LanguageFigures.of(o.getJSONObject(k)) }
    }

    fun language(): AnswerLanguage = AnswerLanguage.of(prefs?.getString("lang", null))

    fun setLanguage(l: AnswerLanguage) {
        prefs?.edit()?.putString("lang", l.id)?.apply()
    }

    // Which answers are counted, and the language the newest question was asked in, live here and not in
    // the chat screen: an answer that finishes while the Engine screen is open was taken for history
    // when the chat came back, and never counted.
    private val counted = mutableSetOf<String>()
    private var historyMarked = false

    /** The language the newest question was asked in: its answer's figures count for it. */
    @Volatile var askedIn: AnswerLanguage = AnswerLanguage.HINDI

    /** The answers on screen the first time the chat shows: history, not new figures. Once per launch. */
    @Synchronized
    fun markHistory(ids: Collection<String>) {
        if (historyMarked) return
        historyMarked = true
        counted.addAll(ids)
    }

    /** True the first time [id] is seen: its figures are then to be added. */
    @Synchronized
    fun firstTime(id: String): Boolean = counted.add(id)

    fun of(model: String, l: AnswerLanguage): LanguageFigures? = _all.value["$model|${l.id}"]

    /** The models that have figures, in the order they were first measured. */
    fun models(): List<String> = _all.value.keys.map { it.substringBeforeLast('|') }.distinct()

    fun add(model: String, l: AnswerLanguage, a: AnswerFigures) {
        if (model.isEmpty()) return
        val key = "$model|${l.id}"
        _all.value = _all.value + (key to (_all.value[key] ?: LanguageFigures()).plus(a))
        save()
    }

    /** Starts every language's figures again, for a fresh comparison. */
    fun clear() {
        _all.value = emptyMap()
        save()
    }

    private fun save() {
        val o = JSONObject()
        for ((k, f) in _all.value) o.put(k, f.json())
        prefs?.edit()?.putString(KEY, o.toString())?.apply()
    }
}
