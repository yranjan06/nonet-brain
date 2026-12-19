package io.bigmoeonedge.app.chat

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

/** The languages NoNet Brain answers in, each with the system prompt that asks the model for it. */
enum class AnswerLanguage(val id: String, val label: String, val system: String, val placeholder: String) {
    HINDI("hi", "हिंदी", "Always answer in Hindi, written in the Devanagari script.", "कुछ भी पूछिए…"),
    HINGLISH(
        "hg", "Hinglish",
        "Always answer in Hinglish: Hindi written in the Roman (English) alphabet, mixed with English words, the way people text in India.",
        "Kuch bhi poochiye…",
    ),
    ENGLISH("en", "English", "Always answer in English.", "Ask anything…");

    companion object {
        fun of(id: String?): AnswerLanguage = values().firstOrNull { it.id == id } ?: HINDI
    }
}

/** The averages of the finished answers in one language with one model: what the language switch shows. */
data class LanguageFigures(val answers: Int, val tokS: Double, val hitPct: Double, val firstWordS: Double)

/**
 * The figures of every finished answer, kept per model and language on the phone: the speed, how much
 * of what a word needed was already in memory, and how long the first word took. The research behind
 * the app found these differ by language (Hindi finds more of its experts in memory than English), so
 * the switch shows each language's own numbers instead of one average.
 */
object LanguageStats {
    private const val FILE = "nonet_languages"
    private val _all = MutableStateFlow<Map<String, LanguageFigures>>(emptyMap())
    val all: StateFlow<Map<String, LanguageFigures>> = _all.asStateFlow()
    private var prefs: SharedPreferences? = null

    fun init(ctx: Context) {
        val p = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        prefs = p
        val o = runCatching { JSONObject(p.getString("stats", null) ?: "{}") }.getOrDefault(JSONObject())
        _all.value = o.keys().asSequence().associateWith { k ->
            val f = o.getJSONObject(k)
            LanguageFigures(f.optInt("n"), f.optDouble("tok_s", 0.0), f.optDouble("hit", -1.0), f.optDouble("first", 0.0))
        }
    }

    fun language(): AnswerLanguage = AnswerLanguage.of(prefs?.getString("lang", null))

    fun setLanguage(l: AnswerLanguage) {
        prefs?.edit()?.putString("lang", l.id)?.apply()
    }

    fun of(model: String, l: AnswerLanguage): LanguageFigures? = _all.value["$model|${l.id}"]

    /** Adds one finished answer (the engine's `done` summary) to [model]'s figures for [l]. */
    fun add(model: String, l: AnswerLanguage, summary: JSONObject) {
        val tokS = summary.optDouble("tok_s", 0.0)
        if (model.isEmpty() || !(tokS > 0)) return
        val hit = summary.optDouble("cache_hit_pct", -1.0)
        val first = summary.optDouble("prefill_s", 0.0)
        val key = "$model|${l.id}"
        val old = _all.value[key]
        val n = (old?.answers ?: 0) + 1
        // A running mean: each answer counts once, the first one is the mean.
        fun mean(prev: Double, v: Double) = if (old == null) v else prev + (v - prev) / n
        val now = LanguageFigures(
            answers = n,
            tokS = mean(old?.tokS ?: 0.0, tokS),
            hitPct = if (hit < 0) old?.hitPct ?: -1.0 else if (old == null || old.hitPct < 0) hit else mean(old.hitPct, hit),
            firstWordS = mean(old?.firstWordS ?: 0.0, first),
        )
        _all.value = _all.value + (key to now)
        val o = JSONObject()
        for ((k, f) in _all.value) {
            o.put(k, JSONObject().put("n", f.answers).put("tok_s", f.tokS).put("hit", f.hitPct).put("first", f.firstWordS))
        }
        prefs?.edit()?.putString("stats", o.toString())?.apply()
    }
}
