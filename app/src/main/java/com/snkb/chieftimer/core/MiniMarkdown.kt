package com.snkb.chieftimer.core

/** One run of text with its look: plain, **bold**, *italic*, `code` or a link. */
data class MdSpan(
    val text: String,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val code: Boolean = false,
    val link: String? = null,
)

sealed interface MdBlock {
    data class Heading(val level: Int, val spans: List<MdSpan>) : MdBlock
    data class Bullet(val depth: Int, val spans: List<MdSpan>) : MdBlock
    data class Numbered(val number: String, val spans: List<MdSpan>) : MdBlock
    data class Paragraph(val spans: List<MdSpan>) : MdBlock
    data object Rule : MdBlock
}

/**
 * A small, forgiving reader for release notes written in Markdown: headings, bullet and numbered lists, **bold**,
 * *italic*, `code`, [links](https://...) and rules. Anything else is shown as plain text, images are dropped and
 * nothing it is given can make it throw or run for long (the input is cut at [MAX_CHARS]).
 */
object MiniMarkdown {
    const val MAX_CHARS = 20_000

    private val heading = Regex("^#{1,6}\\s+.*")
    private val bullet = Regex("^[-*+]\\s+.*")
    private val numbered = Regex("^\\d{1,3}[.)]\\s+.*")
    private val rule = Regex("^(-{3,}|\\*{3,}|_{3,})$")

    fun parse(md: String): List<MdBlock> {
        val blocks = mutableListOf<MdBlock>()
        val para = StringBuilder()
        fun flush() {
            if (para.isNotBlank()) blocks += MdBlock.Paragraph(spans(para.toString().trim()))
            para.clear()
        }
        var inFence = false
        for (raw in md.take(MAX_CHARS).replace("\r\n", "\n").replace('\r', '\n').lines()) {
            val line = raw.trimEnd()
            val t = line.trim()
            if (t.startsWith("```")) { flush(); inFence = !inFence; continue }
            if (inFence) { if (t.isNotEmpty()) blocks += MdBlock.Paragraph(listOf(MdSpan(line, code = true))); continue }
            if (t.startsWith("<!--") && t.contains("-->")) continue
            when {
                t.isEmpty() -> flush()
                rule.matches(t) -> { flush(); blocks += MdBlock.Rule }
                heading.matches(t) -> {
                    flush()
                    val level = t.takeWhile { it == '#' }.length
                    blocks += MdBlock.Heading(level.coerceAtMost(3), spans(t.drop(level).trim()))
                }
                bullet.matches(t) -> {
                    flush()
                    val depth = ((line.length - line.trimStart().length) / 2).coerceIn(0, 3)
                    blocks += MdBlock.Bullet(depth, spans(t.drop(1).trim()))
                }
                numbered.matches(t) -> {
                    flush()
                    val digits = t.takeWhile { it.isDigit() }
                    blocks += MdBlock.Numbered(digits, spans(t.drop(digits.length + 1).trim()))
                }
                else -> { if (para.isNotEmpty()) para.append(' '); para.append(t) }
            }
        }
        flush()
        return blocks
    }

    fun spans(text: String): List<MdSpan> {
        val out = mutableListOf<MdSpan>()
        val plain = StringBuilder()
        fun flush() {
            if (plain.isNotEmpty()) { out += MdSpan(plain.toString()); plain.clear() }
        }
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c == '!' && text.startsWith("![", i)) {
                val close = text.indexOf("](", i + 2)
                val end = if (close > 0) text.indexOf(')', close + 2) else -1
                if (end > 0) { i = end + 1; continue }
            }
            if (c == '*' && text.startsWith("**", i)) {
                val end = text.indexOf("**", i + 2)
                if (end > i + 2) { flush(); out += MdSpan(text.substring(i + 2, end), bold = true); i = end + 2; continue }
            }
            if (c == '`') {
                val end = text.indexOf('`', i + 1)
                if (end > i + 1) { flush(); out += MdSpan(text.substring(i + 1, end), code = true); i = end + 1; continue }
            }
            if (c == '[') {
                val close = text.indexOf("](", i + 1)
                val end = if (close > i) text.indexOf(')', close + 2) else -1
                if (end > close + 2) {
                    val url = text.substring(close + 2, end).trim()
                    if (url.startsWith("https://") || url.startsWith("http://")) {
                        flush(); out += MdSpan(text.substring(i + 1, close), link = url); i = end + 1; continue
                    }
                }
            }
            if (c == '*' && i + 1 < text.length && text[i + 1] != ' ' && text[i + 1] != '*') {
                val end = text.indexOf('*', i + 1)
                if (end > i + 1 && text[end - 1] != ' ') { flush(); out += MdSpan(text.substring(i + 1, end), italic = true); i = end + 1; continue }
            }
            plain.append(c)
            i++
        }
        flush()
        return out
    }
}
