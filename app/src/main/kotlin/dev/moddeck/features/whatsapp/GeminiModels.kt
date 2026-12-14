package dev.moddeck.features.whatsapp

import android.content.Context
import android.os.SystemClock
import androidx.core.content.edit
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Which Gemini API models to try, in what order, and which to skip for now.
 *
 * Free keys get a small daily allowance per model (20 requests for the Flash models, 500 for
 * Flash-Lite, 14,400 for Gemma, none for Pro), so a summary goes down a chain: the chosen
 * model, then Flash models newest first, Flash-Lite newest first, Gemma largest first. A
 * model whose day is used up is skipped until Google's reset at midnight Pacific time; one
 * that's busy or over its per-minute limit is skipped for a minute.
 */
object GeminiModels {
    private const val PREFS = "whatsapp_gemini_models"
    private const val KEY_LIST = "models"
    private const val KEY_LIST_DAY = "models_day"
    private const val OUT_PREFIX = "out:"
    private const val BUSY_MS = 60_000L

    /** Google's quota day. */
    private val RESET_ZONE: ZoneId = ZoneId.of("America/Los_Angeles")

    private val FLASH = Regex("""^gemini-(\d+(?:\.\d+)?)-flash(?:-preview.*)?$""")
    private val FLASH_LITE = Regex("""^gemini-(\d+(?:\.\d+)?)-flash-lite(?:-preview.*)?$""")
    private val GEMMA = Regex("""^gemma-(\d+)[a-z]?-(?:e)?(\d+)b""")

    /** Models skipped for a short while, by id, until [SystemClock.uptimeMillis] reaches the value. */
    private val busyUntil = mutableMapOf<String, Long>()

    /**
     * Where [id] goes in the chain, lower first, or null if it doesn't belong there (Pro,
     * "-latest" names, other kinds of model). Newer versions and bigger Gemmas come first,
     * and a stable release before its preview.
     */
    fun order(id: String): Double? {
        val preview = if ("preview" in id || "exp" in id) 0.5 else 0.0
        FLASH.find(id)?.let { return 100 - it.groupValues[1].toDouble() + preview }
        FLASH_LITE.find(id)?.let { return 200 - it.groupValues[1].toDouble() + preview }
        GEMMA.find(id)?.let { m ->
            if (Regex("""-e\d+b""").containsMatchIn(id)) return null // the small phone-sized ones
            return 300 - m.groupValues[1].toDouble() - m.groupValues[2].toDouble() / 100 + preview
        }
        return null
    }

    /** The models to try, in order: [chosen] first, then the others in [available] by [order]. */
    fun chain(chosen: String?, available: List<String>): List<String> =
        (listOfNotNull(chosen) + available.filter { order(it) != null }.sortedBy { order(it) }).distinct()

    /** "gemini-3.6-flash" → "Gemini 3.6 Flash", "gemma-4-31b-it" → "Gemma 4 31B". */
    fun name(id: String): String = id
        .removeSuffix("-it")
        .replace(Regex("""-preview.*$"""), " preview")
        .split('-', ' ')
        .filter { it.isNotEmpty() }
        .joinToString(" ") { part ->
            when {
                part.matches(Regex("""\d+b""")) -> part.uppercase(Locale.ROOT)
                part.matches(Regex("""a\d+b""")) -> part.uppercase(Locale.ROOT)
                else -> part.replaceFirstChar { it.titlecase(Locale.ROOT) }
            }
        }
        .replace("Flash Lite", "Flash-Lite")

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun today() = LocalDate.now(RESET_ZONE).toString()

    /** The models this key can use, fetched at most once a quota day; [refresh] fetches now. */
    fun available(context: Context, client: GeminiClient, refresh: Boolean = false): List<String> {
        val prefs = prefs(context)
        val cached = prefs.getString(KEY_LIST, null)?.split('\n')?.filter { it.isNotBlank() }
        if (!refresh && cached != null && prefs.getString(KEY_LIST_DAY, null) == today()) return cached
        return runCatching { client.models() }.onSuccess { list ->
            prefs.edit { putString(KEY_LIST, list.joinToString("\n")); putString(KEY_LIST_DAY, today()) }
        }.getOrElse { cached ?: throw it }
    }

    /** Saves a list fetched elsewhere, e.g. by the settings' key check. */
    fun remember(context: Context, list: List<String>) =
        prefs(context).edit { putString(KEY_LIST, list.joinToString("\n")); putString(KEY_LIST_DAY, today()) }

    /** Whether [id] should be skipped now: its day is used up, or it was busy a moment ago. */
    fun isOut(context: Context, id: String): Boolean {
        if (prefs(context).getString(OUT_PREFIX + id, null) == today()) return true
        return (busyUntil[id] ?: 0L) > SystemClock.uptimeMillis()
    }

    /**
     * Notes what an error from [id] means for the rest of the day: out of daily requests
     * (or none at all on this key) until the reset; anything else, skipped for a minute.
     */
    fun noteFailure(context: Context, id: String, e: GeminiClient.ApiException) {
        val detail = e.detail.orEmpty()
        val daily = e.code == 429 && ("per day" in detail || "PerDay" in detail || "limit: 0" in detail)
        if (daily) prefs(context).edit { putString(OUT_PREFIX + id, today()) }
        else busyUntil[id] = SystemClock.uptimeMillis() + BUSY_MS
    }

    /** When used-up models come back, in the phone's own time, e.g. "1:30 pm". */
    fun resetTime(): String {
        val next = ZonedDateTime.now(RESET_ZONE).toLocalDate().plusDays(1).atStartOfDay(RESET_ZONE)
        return next.withZoneSameInstant(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)).lowercase()
    }

    /** Whether [e] means the model is busy for now ("high demand"), worth asking again shortly. */
    fun isBusy(e: GeminiClient.ApiException) = e.code == 503 || e.code == 500

    /** Whether the chain stops at [e] rather than moving on: errors another model wouldn't fix. */
    fun isFinal(e: GeminiClient.ApiException) = e.code != 429 && e.code != 503 && e.code != 500 && e.code != 404
}
