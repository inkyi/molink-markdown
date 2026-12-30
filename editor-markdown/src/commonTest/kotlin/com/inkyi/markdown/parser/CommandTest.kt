package com.inkyi.markdown.parser

import com.inkyi.markdown.core.*
import kotlin.test.*

class CommandTest {
    private fun context(text: String, end: Int = text.length) =
        EditContext(Any(), DocumentSnapshot("A", 0, text), EditorSelection(end, 0))

    @Test
    fun inlineToggleKeepsSelectionDirection() {
        val base = context("中文🌿")
        val edit = base.format(MarkdownCommand.BOLD)!!
        assertEquals(EditorSelection(6, 2), edit.after)
        val next = EditContext(base.session, base.document.edit(edit.resolve(base)!!), edit.after)
        assertEquals("**中文🌿**", next.text)
        assertEquals(base.text, next.format(MarkdownCommand.BOLD)!!.resolve(next))
        assertEquals("***中文🌿***", next.format(MarkdownCommand.ITALIC)!!.resolve(next))
    }

    @Test
    fun emptyAndNestedFormattingRoundTrips() {
        for (command in listOf(MarkdownCommand.ITALIC, MarkdownCommand.BOLD, MarkdownCommand.CODE, MarkdownCommand.STRIKE)) {
            val empty = context("")
            val apply = empty.format(command)!!
            val pending = EditContext(empty.session, empty.document.edit(apply.resolve(empty)!!), apply.after)
            assertEquals("", pending.format(command)!!.resolve(pending))
        }
        val nested = context("a`b")
        val code = nested.format(MarkdownCommand.CODE)!!
        assertEquals("``a`b``", code.resolve(nested))
        val active = EditContext(nested.session, nested.document.edit(code.resolve(nested)!!), code.after)
        assertEquals(nested.text, active.format(MarkdownCommand.CODE)!!.resolve(active))
        val separate = context("*甲* 和 *乙*")
        assertTrue(separate.format(MarkdownCommand.ITALIC)!!.resolve(separate)!!.contains(separate.text))
    }

    @Test
    fun multiLineAndCrLf() {
        val base = context("一\r\n二\r\n三", 6)
        assertEquals("1. 一\r\n2. 二\r\n三", base.format(MarkdownCommand.NUMBER)!!.resolve(base))
        val mixed = context("- [x] 已完成\n新任务")
        assertEquals("- [x] 已完成\n- [ ] 新任务", mixed.format(MarkdownCommand.TASK)!!.resolve(mixed))
        val task = context("  - [x] 完成")
        assertEquals("  完成", task.format(MarkdownCommand.TASK)!!.resolve(task))
    }

    private fun enter(text: String, at: Int = text.length): String {
        val edit = continueList(text, at) ?: return text
        return text.replaceRange(edit.start, edit.end, edit.replacement)
    }

    @Test
    fun listsTasksAndQuotes() {
        assertEquals(">   09) [X] 完成\n>   10) [ ] ", enter(">   09) [X] 完成"))
        assertEquals("- 甲\n- 乙", enter("- 甲乙", 3))
        assertEquals("> ", enter("> - [ ] "))
        assertEquals("", enter("- "))
        assertEquals("> ", enter("> > "))
        assertEquals("1. 甲\r\n2. 乙\r\n3. ", enter("1. 甲\r\n2. 乙"))
    }

    @Test
    fun fencesAndPlainText() {
        assertNull(continueList("普通文字", 4))
        for (fence in listOf("```", "~~~")) {
            val prefix = "$fence\n- 示例"
            assertNull(continueList(prefix, prefix.length))
            assertTrue(enter("$prefix\n$fence\n- 正文").endsWith("\n- "))
        }
    }

    @Test fun separateNodesNeverLoseOuterMarkers() {
        for ((command, mark) in listOf(MarkdownCommand.BOLD to "**", MarkdownCommand.ITALIC to "*",
            MarkdownCommand.STRIKE to "~~", MarkdownCommand.CODE to "`")) {
            val raw = "${mark}甲$mark 和 ${mark}乙$mark"
            val base = EditContext(Any(), DocumentSnapshot("A", 0, raw), EditorSelection(raw.length - mark.length, mark.length))
            assertNull(base.format(command), raw)
        }
    }

    @Test fun codeWithBoundaryBackticks() {
        for (body in listOf("`abc", "abc`", "``", " a ")) {
            val base = context(body)
            val edit = assertNotNull(base.format(MarkdownCommand.CODE))
            val text = assertNotNull(edit.resolve(base))
            val marker = if (body == "``") "```" else if ('`' in body) "``" else "`"
            assertEquals("$marker $body $marker", text)
            val next = EditContext(base.session, base.document.edit(text), edit.after)
            assertEquals(base.selection, next.format(MarkdownCommand.CODE)!!.after)
            assertEquals(body, next.format(MarkdownCommand.CODE)!!.resolve(next))
        }
    }
    @Test fun cachedFenceTracksPrefixChanges() {
        val session = MarkdownAnalysisSession()
        for (text in listOf("~~~\n- a", "~~~\n- ab", "~~~\n- ab\n- c", "~~~\n- ab\n- c\n~~~\n- d", "abc\n- ab", "~~~\n~~~\n- a", "- abc")) {
            assertEquals(continueList(text, text.length), session.continueList(text, text.length))
        }
    }

    @Test fun nestedAndMultilineRoundTrips() {
        fun checkRoundTrip(text: String, outer: String, command: MarkdownCommand) {
            val base = EditContext(Any(), DocumentSnapshot("a", 0, text), EditorSelection(text.length - outer.length, outer.length))
            val first = assertNotNull(base.format(command))
            val next = EditContext(base.session, base.document.edit(first.resolve(base)!!), first.after)
            for (tree in listOf(null, parseMarkdown(next.document))) {
                val second = assertNotNull(next.format(command, tree))
                assertEquals(text, second.resolve(next), "$text / $command")
                assertEquals(base.selection, second.after)
            }
        }
        checkRoundTrip("**abc**", "**", MarkdownCommand.ITALIC)
        checkRoundTrip("*abc*", "*", MarkdownCommand.BOLD)
        for (command in listOf(MarkdownCommand.BOLD, MarkdownCommand.ITALIC, MarkdownCommand.CODE, MarkdownCommand.STRIKE)) {
            checkRoundTrip("abc\r\ndef", "", command)
            checkRoundTrip(" abc ", "", command)
        }
    }

    @Test fun spacesStayOutsideEmphasis() {
        val base = context(" abc ")
        assertEquals(" **abc** ", base.format(MarkdownCommand.BOLD)!!.resolve(base))
        val long = context("**abc**\n\n" + "word ".repeat(100000), 7)
        assertTrue(long.format(MarkdownCommand.BOLD)!!.resolve(long)!!.startsWith("abc\n"))
    }

    @Test fun combinationsKeepSelectionAndContent() {
        val commands = listOf(MarkdownCommand.BOLD, MarkdownCommand.ITALIC, MarkdownCommand.STRIKE, MarkdownCommand.CODE)
        fun EditContext.toggle(command: MarkdownCommand): EditContext {
            val edit = assertNotNull(format(command))
            return EditContext(session, document.edit(assertNotNull(edit.resolve(this))), edit.after)
        }
        for (first in commands) for (second in commands) {
            val base = context("汉字🌿").toggle(first)
            val result = base.toggle(second).toggle(second)
            assertEquals(base.text, result.text, "$first / $second")
            assertEquals(base.selection, result.selection)
        }
    }
}
