package dev.moddeck.features.whatsapp

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * The Gemini API, over plain HTTPS: listing the models a key can use, and streaming an answer.
 * Calls block, so run them off the main thread. [cancel] stops a stream from any thread.
 */
class GeminiClient(private val key: String) {
    companion object {
        private const val BASE = "https://generativelanguage.googleapis.com/v1beta"

        /** Kinds of model that can't write a chat summary. */
        private val NOT_FOR_TEXT = listOf("image", "tts", "audio", "live", "embedding", "vision", "robotics", "computer-use", "learnlm", "nano", "customtools", "omni")
        private val VERSION = Regex("""^gemini-(\d+(?:\.\d+)?)-(pro|flash-lite|flash)""")

        /** Google's name for its newest Pro model, whatever version that is. */
        const val NEWEST_PRO = "gemini-pro-latest"

        /**
         * How good a model is likely to be, higher is better: [NEWEST_PRO] first, then the
         * newest version, then Pro over Flash over Flash-Lite, then a stable release over a
         * preview or experiment. Other names (like "gemini-flash-latest") come last.
         */
        fun rank(id: String): Double {
            if (id == NEWEST_PRO) return 1_000_000.0
            val m = VERSION.find(id) ?: return if (id.endsWith("-latest")) 0.0 else -1.0
            val version = m.groupValues[1].toDouble()
            val tier = when (m.groupValues[2]) { "pro" -> 3; "flash" -> 2; else -> 1 }
            val stable = if ("preview" in id || "exp" in id) 0 else 1
            return version * 100 + tier * 10 + stable
        }

        /** The best of [ids] by [rank], if any is a Gemini text model. */
        fun best(ids: List<String>): String? = ids.filter { rank(it) > 0 }.maxByOrNull { rank(it) }
    }

    /** An error from the API, with its HTTP [code] and Google's own [detail], if any. */
    class ApiException(message: String, val code: Int = 0, val detail: String? = null) : IOException(message)

    @Volatile private var connection: HttpURLConnection? = null
    @Volatile private var cancelled = false

    /** The ids of the Gemini and Gemma text models this key can use, best Gemini first. */
    fun models(): List<String> {
        val ids = mutableListOf<String>()
        var page: String? = null
        do {
            val url = "$BASE/models?pageSize=1000" + (page?.let { "&pageToken=$it" } ?: "")
            val json = JSONObject(request(url, null).readText())
            val list = json.optJSONArray("models") ?: JSONArray()
            for (i in 0 until list.length()) {
                val model = list.getJSONObject(i)
                val id = model.optString("name").removePrefix("models/")
                val methods = model.optJSONArray("supportedGenerationMethods")?.toString().orEmpty()
                if ((id.startsWith("gemini-") || id.startsWith("gemma-")) && "generateContent" in methods && NOT_FOR_TEXT.none { it in id }) ids += id
            }
            page = json.optString("nextPageToken").takeIf { it.isNotEmpty() }
        } while (page != null)
        return ids.sortedByDescending { rank(it) }
    }

    /**
     * Ways to ask [model] for [reasoning], tried in order until one is accepted: models differ
     * in what they take (Gemini 3 has thinking levels, but not every model has "minimal";
     * 2.5 has a token budget, and Pro can't go below 128). Empty leaves it to the model.
     */
    private fun thinkingConfigs(model: String, reasoning: SummarySettings.Reasoning): List<JSONObject> {
        fun level(v: String) = JSONObject().put("thinkingLevel", v)
        fun budget(v: Int) = JSONObject().put("thinkingBudget", v)
        if (model.startsWith("gemma-")) return emptyList() // Gemma has no thinking settings
        val version = VERSION.find(model)?.groupValues?.get(1)?.toDoubleOrNull()
        val old = version != null && version < 3
        return when (reasoning) {
            SummarySettings.Reasoning.Full -> emptyList()
            SummarySettings.Reasoning.Light -> if (old) listOf(budget(1024)) else listOf(level("low"), budget(1024))
            SummarySettings.Reasoning.Off -> if (old) listOf(budget(if ("pro" in model) 128 else 0))
                else listOf(level("minimal"), budget(0), level("low"))
        }
    }

    /** The thinking setting the last [generate] used, for logs: "default" when none was sent. */
    @Volatile var lastThinking: String = "default"
        private set

    /**
     * Sends [prompt] to [model] and returns the whole answer, calling [onPartial] with the
     * answer so far as it streams in. The model's thinking isn't included. If the model
     * won't take a way of asking for [reasoning], the next is tried, then none.
     */
    fun generate(model: String, prompt: String, reasoning: SummarySettings.Reasoning, onPartial: (String) -> Unit): String {
        cancelled = false
        fun body(thinking: JSONObject?) = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", prompt)))))
            .apply { if (thinking != null) put("generationConfig", JSONObject().put("thinkingConfig", thinking)) }
        val url = "$BASE/models/$model:streamGenerateContent?alt=sse"
        var stream: java.io.InputStream? = null
        for (thinking in thinkingConfigs(model, reasoning) + listOf<JSONObject?>(null)) {
            try {
                lastThinking = thinking?.toString() ?: "default"
                stream = request(url, body(thinking).toString())
                break
            } catch (e: ApiException) {
                if (thinking == null || e.code != 400) throw e
                android.util.Log.w("ModdeckWhatsApp", "$model won't take $thinking")
            }
        }
        val response = stream!!
        val text = StringBuilder()
        var blocked: String? = null
        try {
            response.bufferedReader().useLines { lines ->
                for (line in lines) {
                    if (cancelled) break
                    if (!line.startsWith("data:")) continue
                    val chunk = JSONObject(line.removePrefix("data:").trim())
                    chunk.optJSONObject("promptFeedback")?.optString("blockReason")?.takeIf { it.isNotEmpty() }?.let { blocked = it }
                    val candidate = chunk.optJSONArray("candidates")?.optJSONObject(0) ?: continue
                    val parts = candidate.optJSONObject("content")?.optJSONArray("parts") ?: JSONArray()
                    var grew = false
                    for (i in 0 until parts.length()) {
                        val part = parts.getJSONObject(i)
                        if (part.optBoolean("thought")) continue
                        val piece = part.optString("text")
                        if (piece.isNotEmpty()) { text.append(piece); grew = true }
                    }
                    if (grew) onPartial(text.toString())
                    val reason = candidate.optString("finishReason")
                    if (reason == "SAFETY" || reason == "PROHIBITED_CONTENT" || reason == "BLOCKLIST") blocked = reason
                }
            }
        } catch (e: IOException) {
            if (!cancelled) throw e
        } finally {
            connection?.disconnect()
            connection = null
        }
        if (text.isEmpty() && blocked != null) throw ApiException("Gemini wouldn't answer ($blocked)")
        if (text.isEmpty() && !cancelled) throw ApiException("Gemini sent an empty answer")
        return text.toString()
    }

    fun cancel() {
        cancelled = true
        connection?.let { runCatching { it.disconnect() } }
    }

    /** GETs [url], or POSTs [body] as JSON, and returns the response stream; errors become [ApiException]. */
    private fun request(url: String, body: String?): java.io.InputStream {
        val c = URL(url).openConnection() as HttpURLConnection
        connection = c
        c.connectTimeout = 20_000
        // Thinking models can be quiet for a while before the first words.
        c.readTimeout = 180_000
        c.setRequestProperty("x-goog-api-key", key)
        if (body != null) {
            c.requestMethod = "POST"
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            c.outputStream.use { it.write(body.toByteArray()) }
        }
        val code = c.responseCode
        if (code !in 200..299) {
            val detail = runCatching {
                JSONObject(c.errorStream.bufferedReader().readText()).getJSONObject("error").getString("message")
            }.getOrNull()
            c.disconnect()
            android.util.Log.w("ModdeckWhatsApp", "Gemini $code: $detail")
            throw ApiException(
                when (code) {
                    400 -> detail?.let { if ("API key" in it) "The Gemini API key isn't valid" else it } ?: "Gemini refused the request"
                    401, 403 -> "The Gemini API key isn't valid or isn't allowed to use this"
                    404 -> "Gemini doesn't know that model. Pick another in Moddeck."
                    429 -> "Gemini's limit for this key is used up. Try again later or pick a Flash model."
                    else -> "Gemini error $code" + (detail?.let { ": $it" } ?: "")
                },
                code,
                detail,
            )
        }
        return c.inputStream
    }

    private fun java.io.InputStream.readText() = bufferedReader().use { it.readText() }
}
