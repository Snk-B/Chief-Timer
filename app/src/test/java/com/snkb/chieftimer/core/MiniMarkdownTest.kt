package com.snkb.chieftimer.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MiniMarkdownTest {
    @Test fun spansKeepTheirLook() {
        assertEquals(
            listOf(
                MdSpan("a "), MdSpan("b", bold = true), MdSpan(" "), MdSpan("c", code = true), MdSpan(" "),
                MdSpan("d", link = "https://x.y"), MdSpan(" e"),
            ),
            MiniMarkdown.spans("a **b** `c` [d](https://x.y) e"),
        )
    }

    @Test fun anUnclosedMarkerStaysPlainText() {
        assertEquals(listOf(MdSpan("**oops")), MiniMarkdown.spans("**oops"))
    }

    @Test fun onlyWebLinksAreLinks() {
        assertEquals(listOf(MdSpan("[x](javascript:alert(1))")), MiniMarkdown.spans("[x](javascript:alert(1))"))
    }

    @Test fun blocks() {
        val blocks = MiniMarkdown.parse("## Title\n\n- one\n- **two**\n\n1. first\n\nSome text\nmore text\n\n---\n")
        assertEquals(
            listOf(
                MdBlock.Heading(2, listOf(MdSpan("Title"))),
                MdBlock.Bullet(0, listOf(MdSpan("one"))),
                MdBlock.Bullet(0, listOf(MdSpan("two", bold = true))),
                MdBlock.Numbered("1", listOf(MdSpan("first"))),
                MdBlock.Paragraph(listOf(MdSpan("Some text more text"))),
                MdBlock.Rule,
            ),
            blocks,
        )
    }

    @Test fun nothingMakesItThrow() {
        val nasty = listOf("", "```", "[x](", "![i](", "**", "*", "- ", "#", "\u0000\r\n```\n[", "a".repeat(50_000))
        nasty.forEach { assertTrue(MiniMarkdown.parse(it).size >= 0) }
    }
}
