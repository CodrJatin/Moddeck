package dev.toolkit.features.whatsapp

/**
 * A copy of part of the screen's node tree, made so parsing doesn't depend on live
 * accessibility nodes (and can be tested). Bounds are in screen pixels.
 */
data class UiNode(
    val id: String?,
    val className: String?,
    val text: String?,
    val desc: String?,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    val children: List<UiNode> = emptyList(),
) {
    /** The id without WhatsApp's package prefix, e.g. "message_text". */
    val shortId: String? get() = id?.substringAfter(":id/")

    fun walk(): Sequence<UiNode> = sequence {
        yield(this@UiNode)
        children.forEach { yieldAll(it.walk()) }
    }
}

/** The message a reply quotes, as WhatsApp shows it above the reply. */
data class Quote(
    /** "You" for the user's own messages. */
    val sender: String,
    val text: String,
) {
    /** WhatsApp cut the quoted text short; the whole message is only where it was sent. */
    val isCut get() = text.endsWith("…") || text.endsWith("...")
}

data class ChatMessage(
    /** Who sent it: a name or number for incoming messages in groups, null when not shown. */
    val sender: String?,
    val outgoing: Boolean,
    val text: String,
    /** As WhatsApp shows it, e.g. "1:28 pm". */
    val time: String?,
    /** The message this one replies to. */
    val quote: Quote? = null,
    /** "Today", "Yesterday", a date: set on the day's first message, and filled in by the reader for the rest. */
    val day: String? = null,
    val forwarded: Boolean = false,
    /** WhatsApp showed "Read more": the text is only the start of the message. */
    val cut: Boolean = false,
) {
    /** Identifies a message across screens; the day isn't part of it, since it's only shown on some rows. */
    val key get() = "$outgoing|$sender|$time|${quote?.sender}|${quote?.text}|$text"
}

/** One row of a chat's message list. */
sealed interface ChatRow {
    /** WhatsApp's "N unread messages" divider. */
    data class UnreadDivider(val count: Int) : ChatRow
    /** "Today", "Yesterday", a date, on a row of its own. */
    data class DateHeader(val text: String) : ChatRow
    /** "X added Y", "Messages are end-to-end encrypted" and similar. */
    data class System(val text: String) : ChatRow
    data class Message(val message: ChatMessage) : ChatRow
}

/**
 * Turns the rows of WhatsApp's message list into [ChatRow]s.
 *
 * Each row's view id says what it is: conversation_row_text, conversation_row_image,
 * conversation_row_single_emoji and so on. Inside a row: name_in_group_tv is the sender
 * (groups only, first of a run), message_text or caption the text, date the time, and a
 * status icon (the ticks) marks the user's own messages. A reply holds the quoted message in
 * quoted_message_holder: quoted_title is its sender and quoted_text its text. The first
 * message of a day carries the day in conversation_row_date_divider.
 */
object ChatParser {
    private val UNREAD = Regex("""^(\d[\d,.]*)\s+unread\s+messages?$""", RegexOption.IGNORE_CASE)
    private val TIME = Regex("""^\d{1,2}[:.]\d{2}(\s?[ap]\.?\s?m\.?)?$""", RegexOption.IGNORE_CASE)
    private val TEXT_IDS = setOf("message_text", "caption")
    private val READ_MORE = Regex("""\s*(\.\.\.|…)?\s*Read more$""")
    /** Labels on media cards that say nothing about the message. */
    private val NOISE = listOf(
        Regex("""^[•·|]$"""),
        Regex("""^\d+([.,]\d+)?\s?(B|KB|kB|MB|GB)$"""),
        Regex("""^\d+\s+pages?$""", RegexOption.IGNORE_CASE),
        Regex("""^[A-Z0-9]{2,5}$"""),
        Regex("""^\d{1,2}:\d{2}$"""),
        Regex("""^Forwarded( many times)?$""", RegexOption.IGNORE_CASE),
    )
    /** Parts of a bubble that aren't the message: the quoted message of a reply, reactions, link previews, role pills, the day. */
    private val SKIP_PREFIXES = listOf(
        "quoted_", "bubble_quoted", "reaction", "link_preview", "web_page_preview", "forwarded",
        "pushname", "about_group_pill", "name_in_group", "conversation_row_date_divider",
    )
    /** What to write for media, by the row's id; checked in order. */
    private val MEDIA = listOf(
        "sticker" to "[sticker]",
        "voice" to "[voice message]",
        "audio" to "[voice message]",
        "ptt" to "[voice message]",
        "gif" to "[GIF]",
        "video" to "[video]",
        "image" to "[photo]",
        "album" to "[photos]",
        "document" to "[document]",
        "location" to "[location]",
        "contact" to "[contact]",
        "vcard" to "[contact]",
        "poll" to "[poll]",
        "call" to "[call]",
    )

    fun unreadCount(text: String?): Int? =
        text?.trim()?.let { UNREAD.matchEntire(it) }?.groupValues?.get(1)?.filter { it.isDigit() }?.toIntOrNull()

    /** Removes zero-width marks WhatsApp puts around names and media labels. */
    fun clean(text: String): String = text.replace(Regex("[\\u200B-\\u200F\\u2060-\\u2069\\uFEFF]"), "").trim()

    /** Parses the list's rows, top to bottom. Rows that can't be read are left out. */
    fun parseRows(list: UiNode, screenWidth: Int): List<ChatRow> =
        list.children.sortedBy { it.top }.flatMap { parseRow(it, screenWidth) }

    /** A row is usually one [ChatRow]; the first message of a day comes with its [ChatRow.DateHeader] too. */
    fun parseRow(row: UiNode, screenWidth: Int): List<ChatRow> {
        val nodes = row.walk().toList()
        nodes.firstNotNullOfOrNull { unreadCount(it.text) ?: unreadCount(it.desc) }?.let { return listOf(ChatRow.UnreadDivider(it)) }

        val kind = row.shortId?.removePrefix("conversation_row_") ?: ""
        val day = nodes.firstOrNull { it.shortId?.contains("date_divider") == true && !it.text.isNullOrBlank() }?.text?.let(::clean)

        val sender = nodes.firstOrNull { it.shortId == "name_in_group_tv" }?.text?.let(::clean)?.ifEmpty { null }
        val time = nodes.firstOrNull { it.shortId == "date" && it.text != null && TIME.matches(it.text.trim()) }?.text?.trim()
        val outgoing = nodes.any { it.shortId == "status" } || sender == null && isRightBubble(row, screenWidth)
        val quote = nodes.firstOrNull { it.shortId == "quoted_title" }?.text?.let(::clean)?.ifEmpty { null }?.let { from ->
            val quoted = nodes.firstOrNull { it.shortId == "quoted_text" }?.text?.let(::clean)
                ?: nodes.firstNotNullOfOrNull { n -> n.desc?.takeIf { n.shortId?.startsWith("quoted_") == true && n.shortId != "quoted_title" } }?.let(::clean)
            Quote(from, quoted?.ifEmpty { null } ?: "[media]")
        }

        val texts = textNodes(row)
        val written = texts.filter { it.first.shortId in TEXT_IDS }.map { it.second }
        // Without a text or caption, a media card's first label is what it is (a file name);
        // the rest is page counts, sizes and the like.
        val labels = texts.map { it.second }.filterNot { TIME.matches(it) || NOISE.any { re -> re.matches(it) } }
        var body = written.ifEmpty { if (kind == "text" || labels.isEmpty()) labels else labels.take(1) }.joinToString("\n")
        val cut = READ_MORE.containsMatchIn(body)
        if (cut) body = body.replace(READ_MORE, "").trimEnd()
        val media = when (kind) {
            "single_emoji", "text" -> null
            else -> MEDIA.firstOrNull { kind.contains(it.first) }?.second
        }
        // A single big emoji is drawn, not written; its description is the emoji.
        val emoji = if (kind == "single_emoji") nodes.firstNotNullOfOrNull { n -> n.desc?.trim()?.takeIf { it.isNotEmpty() && it != sender } } else null

        val text = listOfNotNull(media, emoji, body.ifBlank { null }).joinToString(" ")
        val header = day?.let { ChatRow.DateHeader(it) }
        if (text.isBlank()) return listOfNotNull(header)
        // Rows without a time or sender that aren't messages: "X added Y", encryption notices.
        if (time == null && sender == null && !outgoing && (kind.contains("system") || kind.contains("e2e") || kind.isEmpty() || nodes.none { it.shortId == "date" })) {
            return listOfNotNull(header, ChatRow.System(text))
        }
        val message = ChatMessage(
            sender = if (outgoing) null else sender,
            outgoing = outgoing,
            text = text,
            time = time,
            quote = quote,
            day = day,
            forwarded = nodes.any { it.shortId?.startsWith("forwarded") == true },
            cut = cut,
        )
        return listOfNotNull(header, ChatRow.Message(message))
    }

    /** Pairs of (node, trimmed text) that belong to the message itself, in tree order. */
    private fun textNodes(row: UiNode): List<Pair<UiNode, String>> {
        val out = mutableListOf<Pair<UiNode, String>>()
        fun walk(node: UiNode) {
            val id = node.shortId
            if (id != null && SKIP_PREFIXES.any { id.startsWith(it) }) return
            if (id != "date") node.text?.trim()?.takeIf { it.isNotEmpty() }?.let { out += node to it }
            node.children.forEach(::walk)
        }
        walk(row)
        return out
    }

    /** The user's own bubbles hug the right edge; others' never reach it. */
    private fun isRightBubble(row: UiNode, screenWidth: Int): Boolean {
        val bubble = row.walk().firstOrNull { it.shortId == "main_layout" } ?: return false
        return bubble.right > screenWidth * 0.94 && bubble.left > screenWidth * 0.15
    }
}

/** Merges what's read on successive screens of a scrolling list. */
class MessageCollector {
    private val collected = mutableListOf<ChatMessage>()
    val messages: List<ChatMessage> get() = collected

    /**
     * Adds the messages of a newly read screen. The screen usually starts with messages
     * already collected; only those after the overlap are new. Returns how many were added.
     */
    fun add(screen: List<ChatMessage>): Int {
        if (screen.isEmpty()) return 0
        // A message read cut off ("Read more") and since expanded replaces its cut copy.
        for (m in screen) {
            val i = collected.indexOfLast { c ->
                c.cut && !m.cut && c.outgoing == m.outgoing && c.sender == m.sender && c.time == m.time &&
                    c.quote == m.quote && m.text.startsWith(c.text)
            }
            if (i >= 0) collected[i] = m
        }
        val fresh = screen.drop(overlapEnd(screen))
        collected += fresh
        return fresh.size
    }

    /** Whether [screen] shows the last collected message, so reading can carry on from it. */
    fun reaches(screen: List<ChatMessage>): Boolean =
        collected.isEmpty() || screen.any { it.key == collected.last().key }

    /**
     * Where the screen's new messages start: just after the longest run of the screen that
     * matches the end of what's collected. The run may start anywhere on the screen, which
     * happens when coming back to a place already read.
     */
    private fun overlapEnd(screen: List<ChatMessage>): Int {
        var bestEnd = 0
        var bestLength = 0
        for (end in screen.indices) {
            var n = 0
            while (n <= end && n < collected.size && screen[end - n].key == collected[collected.size - 1 - n].key) n++
            // A run must reach back to the screen's top, or be long enough to trust.
            if (n > 0 && (n == end + 1 || n >= 2) && n >= bestLength) {
                bestLength = n
                bestEnd = end + 1
            }
        }
        return bestEnd
    }

    /** Applies [change] to every collected message, e.g. to fill in days. */
    fun update(change: (List<ChatMessage>) -> List<ChatMessage>) {
        val changed = change(collected.toList())
        collected.clear()
        collected += changed
    }
}

/** The chat as the model gets it. */
object ChatText {
    private const val MAX_MODEL_LINE = 400
    private const val MAX_QUOTE = 160
    private val CODE = Regex("""[{};]\s*$|^\s*(if|for|while|return|int|def|class|import)\b""", RegexOption.MULTILINE)

    /** Who sent each message: "You", the name shown, or the sender of the message above when WhatsApp leaves it out. */
    fun senders(messages: List<ChatMessage>): List<String?> {
        var last: String? = null
        return messages.map { m ->
            val who = when {
                m.outgoing -> "You"
                m.sender != null -> m.sender
                else -> last
            }
            last = if (m.outgoing) null else who
            who
        }
    }

    /**
     * One numbered line per message, with a [day] line wherever the day changes, and the
     * time only where the chat picks up after a gap:
     * ```
     * [Today]
     * 1. 1:28 pm Kabir EE: 2 tickets for the 7 pm show back row please
     * 2. Neha EE (reply to 1): Yes
     * 4. 3:52 pm Arjun (reply to Priya: "Lab practical moved to Monday"): what time?
     * ```
     * Filler ([isFiller]) is left out, keeping the others' numbers.
     * A reply points to the number of the message it quotes when that was read too, and
     * otherwise carries the quote. Code is replaced by a note and long messages are shortened,
     * since small models copy long input back instead of summarising it.
     */
    fun forModel(messages: List<ChatMessage>): String {
        val who = senders(messages)
        var day: String? = null
        var lastShown: Int? = null
        return buildString {
            messages.forEachIndexed { i, m ->
                if (m.day != null && m.day != day) {
                    day = m.day
                    lastShown = null
                    append('[').append(m.day).append("]\n")
                }
                if (isFiller(m)) return@forEachIndexed
                append(i + 1).append(". ")
                // A time only where the chat picks up again; most messages follow on quickly.
                val minutes = ChatStats.minutes(m.time)
                if (m.time != null && (lastShown == null || minutes == null || minutes - lastShown!! >= GAP_MINUTES || minutes < lastShown!!)) {
                    append(m.time).append(' ')
                    lastShown = minutes
                }
                append(who[i] ?: "Someone")
                if (m.forwarded) append(" (forwarded)")
                m.quote?.let { q ->
                    val target = quoted(messages, who, i, q)
                    if (target != null && !isFiller(messages[target])) append(" (reply to ").append(target + 1).append(')')
                    else append(" (reply to ").append(q.sender).append(": \"").append(shorten(oneLine(q.text), MAX_QUOTE)).append("\")")
                }
                append(": ").append(body(m)).append('\n')
            }
        }.trimEnd()
    }

    private const val GAP_MINUTES = 30
    private val FILLER = setOf(
        "ok", "okay", "okk", "okkk", "k", "kk", "haha", "hahaha", "hahahaha", "hehe", "lol", "lmao", "lmfao",
        "hmm", "hmmm", "hm", "oh", "ohh", "ohk", "acha", "accha", "achha", "thik", "theek", "nice", "yay", "xd",
    )

    /**
     * Messages that say nothing a summary needs: stickers, GIFs, emoji on their own, and
     * "ok", "haha" and the like unless they answer something. Leaving them out makes the
     * chat quicker for the model to read.
     */
    fun isFiller(m: ChatMessage): Boolean {
        val text = m.text.trim()
        if (text == "[sticker]" || text == "[GIF]") return true
        if (text.none { it.isLetterOrDigit() }) return true
        if (m.quote != null) return false
        return text.lowercase().filter { it.isLetter() } in FILLER
    }

    /** The index of the message, before [index], that [quote] quotes, if it was read. */
    fun quoted(messages: List<ChatMessage>, who: List<String?>, index: Int, quote: Quote): Int? {
        val wanted = comparable(quote.text.removeSuffix("…").removeSuffix("..."))
        if (wanted.isEmpty()) return null
        for (j in index - 1 downTo 0) {
            if (who[j] != quote.sender) continue
            val text = comparable(messages[j].text)
            if (text == wanted || text.startsWith(wanted) || wanted.length >= 12 && wanted.startsWith(text.take(wanted.length))) return j
        }
        return null
    }

    /** Lowercase letters and digits only, so "[photo] notes" matches a quote of "Photo notes". */
    private fun comparable(text: String) = ChatParser.clean(text).lowercase().filter { it.isLetterOrDigit() }

    private fun body(m: ChatMessage): String {
        val lines = m.text.lines()
        val text = if (lines.size > 2 && lines.count { CODE.containsMatchIn(it) } >= 2) "[shared some code]"
        else shorten(oneLine(m.text), MAX_MODEL_LINE)
        return if (m.cut) "$text … (cut off)" else text
    }

    private fun oneLine(text: String) = text.lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" / ")

    private fun shorten(text: String, max: Int) = if (text.length > max) text.take(max).trimEnd() + "…" else text
}

/** A one-line description of what was read, for the panel. */
object ChatStats {
    private val TIME = Regex("""^(\d{1,2})[:.](\d{2})\s*([ap])?""", RegexOption.IGNORE_CASE)

    /** Minutes since midnight, for "1:28 pm" or "13:28". */
    fun minutes(time: String?): Int? {
        val m = TIME.find(time?.trim() ?: return null) ?: return null
        var h = m.groupValues[1].toInt() % 24
        val ampm = m.groupValues[3].lowercase()
        if (ampm == "p" && h < 12) h += 12
        if (ampm == "a" && h == 12) h = 0
        return h * 60 + m.groupValues[2].toInt()
    }

    fun people(messages: List<ChatMessage>) = ChatText.senders(messages).filterNotNull().distinct().size

    fun describe(messages: List<ChatMessage>): String = buildString {
        val n = messages.size
        append(n).append(if (n == 1) " message" else " messages")
        val people = people(messages)
        if (people > 1) append(" from ").append(people).append(" people")
    }
}
