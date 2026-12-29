package com.inkyi.markdown.parser

import com.inkyi.markdown.core.*
import kotlin.test.*

class FenceActionsTest {
    @Test fun onlyChangeLanguage() {
        val raw = "~~~ kotlin linenos\n  val x = 1\n\n~~~\n"
        val doc = DocumentSnapshot("f", 1, raw)
        val syntax = parseMarkdown(doc)
        val block = syntax.spans.first()
        assertEquals("  val x = 1\n\n", syntax.codeText(block))
        val ctx = EditContext(Any(), doc, EditorSelection(raw.indexOf("x")))
        val edit = ctx.changeLanguage(syntax, block, "sql")!!
        assertEquals(raw.replace("kotlin", "sql"), edit.resolve(ctx))
        assertEquals(ctx.selection.start - 3, edit.after.start)
        assertNull(ctx.changeLanguage(syntax, block, "sql\n"))
        assertNull(ctx.changeLanguage(syntax.copy(source = doc.edit("")), block, "java"))
    }
}
