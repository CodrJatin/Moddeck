package dev.toolkit.features.whatsapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Rows shaped like WhatsApp 2.26's message list (as dumped from a real chat), with made-up content. */
class ChatParserTest {
    private val width = 1080

    private fun n(id: String?, l: Int, t: Int, r: Int, b: Int, text: String? = null, desc: String? = null, vararg children: UiNode) =
        UiNode(id?.let { if (it.contains(':')) it else "com.whatsapp:id/$it" }, null, text, desc, l, t, r, b, children.toList())

    private fun incoming(top: Int, sender: String?, text: String, time: String, quoted: String? = null, quotedText: String = "the quoted message", day: String? = null) = n(
        "conversation_row_text", 0, top, 1080, top + 200, null, null,
        n("main_layout", 107, top, 872, top + 190, null, null, *listOfNotNull(
            day?.let { n("conversation_row_date_divider", 462, top, 617, top, it) },
            sender?.let {
                n("conversation_row_name_in_group_name_and_role_container", 107, top, 872, top + 80, null, null,
                    n("name_in_group", 127, top, 872, top + 80, null, null,
                        n("name_in_group_tv", 161, top, 403, top + 60, it, it),
                        n("about_group_pill_inline", 403, top, 508, top + 60, "Role", "Role")))
            },
            quoted?.let {
                n("quoted_message_holder", 107, top, 872, top + 100, null, null,
                    n("quoted_title", 172, top, 278, top + 40, it, it),
                    n("quoted_text", 172, top, 806, top + 90, quotedText))
            },
            n("conversation_text_row", 160, top, 838, top + 190, null, null,
                n("message_text", 160, top, 693, top + 180, text),
                n("date_wrapper", 693, top, 838, top + 190, null, null, n("date", 716, top, 838, top + 190, time))),
        ).toTypedArray()),
    )

    private fun outgoing(top: Int, text: String, time: String) = n(
        "conversation_row_text", 0, top, 1080, top + 200, null, null,
        n("main_layout", 282, top, 1066, top + 190, null, null,
            n("conversation_text_row", 316, top, 1024, top + 190, null, null,
                n("message_text", 316, top, 1024, top + 180, text),
                n("date_wrapper", 835, top, 1024, top + 190, null, null,
                    n("date", 846, top, 968, top + 190, time),
                    n("status", 968, top, 1024, top + 190, null, "Delivered")))),
    )

    private fun emoji(top: Int, emoji: String, time: String) = n(
        "conversation_row_single_emoji", 0, top, 1080, top + 250, null, null,
        n("sticker_root", 127, top, 305, top + 240, null, null,
            n("media_container", 127, top, 254, top + 120, null, emoji),
            n("date_wrapper", 127, top + 150, 305, top + 240, null, null, n("date", 155, top + 170, 277, top + 220, time))),
    )

    private fun divider(top: Int, text: String) = n(
        "conversation_row_unread", 0, top, 1080, top + 80, null, null, n("unread_divider_tv", 300, top, 780, top + 80, text),
    )

    private fun list(vararg rows: UiNode) = n("android:id/list", 0, 258, 1080, 2142, null, null, *rows)

    @Test
    fun readsSendersTextsRepliesAndOwnMessages() {
        val rows = ChatParser.parseRows(
            list(
                incoming(300, null, "older", "7:00 pm"),
                divider(500, "3 UNREAD MESSAGES"),
                incoming(600, "Asha", "hello all", "7:15 pm", day = "Today"),
                incoming(800, null, "anyone there?", "7:15 pm", quoted = "Ravi", quotedText = "\u200C Photo"),
                emoji(1000, "😭", "7:16 pm"),
                outgoing(1300, "yes", "7:17 pm"),
            ),
            width,
        )
        assertEquals(ChatRow.UnreadDivider(3), rows[1])
        assertEquals(ChatRow.DateHeader("Today"), rows[2])
        val messages = rows.filterIsInstance<ChatRow.Message>().map { it.message }
        assertEquals(
            listOf(
                ChatMessage(null, false, "older", "7:00 pm"),
                ChatMessage("Asha", false, "hello all", "7:15 pm", day = "Today"),
                ChatMessage(null, false, "anyone there?", "7:15 pm", quote = Quote("Ravi", "Photo")),
                ChatMessage(null, false, "😭", "7:16 pm"),
                ChatMessage(null, true, "yes", "7:17 pm"),
            ),
            messages,
        )
        assertEquals(listOf(null, "Asha", "Asha", "Asha", "You"), ChatText.senders(messages))
    }

    @Test
    fun keepsOnlyTheFileNameOfDocuments() {
        val row = n(
            "conversation_row_document", 0, 300, 1080, 600, null, null,
            n("main_layout", 282, 300, 1066, 590, null, null,
                n(null, 300, 300, 1000, 340, "Forwarded"),
                n(null, 300, 340, 1000, 400, "Report.pdf"),
                n(null, 300, 400, 400, 440, "23 pages"),
                n(null, 400, 400, 420, 440, "•"),
                n(null, 420, 400, 520, 440, "2.5 MB"),
                n(null, 520, 400, 540, 440, "•"),
                n(null, 540, 400, 600, 440, "PDF"),
                n("date", 846, 540, 968, 580, "7:17 pm"),
                n("status", 968, 540, 1024, 580, null, "Read")),
        )
        assertEquals(listOf(ChatRow.Message(ChatMessage(null, true, "[document] Report.pdf", "7:17 pm"))), ChatParser.parseRow(row, width))
    }

    @Test
    fun marksCutOffMessages() {
        val row = ChatParser.parseRow(incoming(300, "Asha", "a long message\nwith lines ... Read more", "7:00 pm"), width).single()
        val message = (row as ChatRow.Message).message
        assertEquals("a long message\nwith lines", message.text)
        assertTrue(message.cut)
    }

    @Test
    fun numbersMessagesAndLinksReplies() {
        val messages = listOf(
            ChatMessage("Kabir", false, "2 tickets for the 7 pm show\nback row please", "1:28 pm", day = "Yesterday"),
            ChatMessage(null, false, "[photo] seat map", "1:29 pm", day = "Yesterday"),
            ChatMessage("Neha", false, "Yes", "9:02 am", quote = Quote("Kabir", "2 tickets for the 7 pm show back"), day = "Today"),
            ChatMessage(null, true, "will check", "9:05 am", quote = Quote("Kabir", "Photo"), day = "Today"),
            ChatMessage("Arjun", false, "what time?", "9:10 am", quote = Quote("Priya", "Lab practical moved to Monday"), day = "Today", forwarded = true),
            ChatMessage("Arjun", false, "haha", "9:11 am", day = "Today"),
            ChatMessage(null, false, "[sticker]", "9:11 am", day = "Today"),
            ChatMessage("Ravi", false, "😂😂", "9:12 am", day = "Today"),
            ChatMessage("Ravi", false, "ok", "10:30 am", quote = Quote("Arjun", "what time?"), day = "Today"),
        )
        assertEquals(
            """
            [Yesterday]
            1. 1:28 pm Kabir: 2 tickets for the 7 pm show / back row please
            2. Kabir: [photo] seat map
            [Today]
            3. 9:02 am Neha (reply to 1): Yes
            4. You (reply to 2): will check
            5. Arjun (forwarded) (reply to Priya: "Lab practical moved to Monday"): what time?
            9. 10:30 am Ravi (reply to 5): ok
            """.trimIndent(),
            ChatText.forModel(messages),
        )
    }

    @Test
    fun shortensInputForTheModel() {
        val code = "class S {\npublic:\n  int f() {\n    return 1;\n  }\n};"
        val messages = listOf(
            ChatMessage("Asha", false, code, null),
            ChatMessage("Ravi", false, "x".repeat(500), null),
            ChatMessage("Ravi", false, "long one", null, cut = true),
        )
        val lines = ChatText.forModel(messages).lines()
        assertEquals("1. Asha: [shared some code]", lines[0])
        assertEquals("2. Ravi: " + "x".repeat(400) + "…", lines[1])
        assertEquals("3. Ravi: long one … (cut off)", lines[2])
    }

    @Test
    fun describesWhatWasRead() {
        fun m(sender: String?, time: String, day: String? = "Today") = ChatMessage(sender, sender == null, "hi", time, day = day)
        assertEquals("3 messages from 2 people", ChatStats.describe(listOf(m("A", "11:28 am"), m(null, "12:00 pm"), m("A", "1:49 pm"))))
        assertEquals("2 messages from 2 people", ChatStats.describe(listOf(m("A", "7:43 pm", "Yesterday"), m("B", "9:00 am"))))
        assertEquals("1 message", ChatStats.describe(listOf(m("A", "1:00 pm"))))
    }

    @Test
    fun readsUnreadCounts() {
        assertEquals(138, ChatParser.unreadCount("138 UNREAD MESSAGES"))
        assertEquals(1, ChatParser.unreadCount("1 unread message"))
        assertEquals(1204, ChatParser.unreadCount("1,204 unread messages"))
        assertEquals(null, ChatParser.unreadCount("3 unread messages in total"))
    }

    @Test
    fun collectorMergesOverlappingScreens() {
        fun m(text: String) = ChatMessage("A", false, text, "1:00 pm")
        val c = MessageCollector()
        assertEquals(3, c.add(listOf(m("1"), m("2"), m("3"))))
        assertEquals(2, c.add(listOf(m("2"), m("3"), m("4"), m("5"))))
        assertEquals(0, c.add(listOf(m("4"), m("5"))))
        // Repeated messages ("ok", "ok") right at the seam still merge by the longest overlap.
        assertEquals(1, c.add(listOf(m("5"), m("ok"))))
        assertEquals(1, c.add(listOf(m("5"), m("ok"), m("ok"))))
        assertEquals(listOf("1", "2", "3", "4", "5", "ok", "ok"), c.messages.map { it.text })
        assertTrue(c.add(emptyList()) == 0)
        // Coming back down to a screen that starts above the last message read.
        assertEquals(1, c.add(listOf(m("3"), m("4"), m("5"), m("ok"), m("ok"), m("6"))))
        assertEquals(listOf("1", "2", "3", "4", "5", "ok", "ok", "6"), c.messages.map { it.text })
        // A message first read cut off, then expanded, is kept once with its whole text.
        assertEquals(1, c.add(listOf(m("6"), m("long").copy(cut = true))))
        assertEquals(0, c.add(listOf(m("6"), m("long message in full"))))
        assertEquals(listOf("6", "long message in full"), c.messages.takeLast(2).map { it.text })
    }

    @Test
    fun turnsMarkdownIntoPlainText() {
        val md = "**Main topic:** exams\n\n\n*   **Ravi:** asked about notes\n    *   needs them by Friday\n## Other"
        assertEquals("Main topic: exams\n\n• Ravi: asked about notes\n    ◦ needs them by Friday\nOther", PlainText.from(md))
    }
}
