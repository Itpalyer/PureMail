package com.puremail.app.ui.composer

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import com.puremail.app.data.signature.MailSignature

/**
 * 所见即所得富文本样式属性。
 */
data class RichTextStyle(
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val colorHex: String? = null,
) {
    val isPlain: Boolean
        get() = !bold && !italic && !underline && colorHex.isNullOrBlank()
}

data class RichTextSpan(
    val start: Int,
    val end: Int,
    val style: RichTextStyle,
)

data class RichTextDocument(
    val text: String = "",
    val spans: List<RichTextSpan> = emptyList(),
)

/**
 * 纯 Kotlin 所见即所得富文本引擎（WYSIWYG）：
 * - 输入框内部 text 永远只存纯净可见字符，绝不混入 HTML 代码；
 * - 通过 Compose VisualTransformation + OffsetMapping.Identity 实时渲染粗体/斜体/下划线/颜色，输入法与光标零错位；
 * - 发送邮件时再将富文本样式与签名编译为标准 HTML 与干净纯文本双格式。
 */
object ComposeRichTextEngine {

    fun applyEdit(
        doc: RichTextDocument,
        newText: String,
        activeStyle: RichTextStyle,
    ): RichTextDocument {
        val oldText = doc.text
        if (oldText == newText) return doc

        var prefixLen = 0
        val minLen = minOf(oldText.length, newText.length)
        while (prefixLen < minLen && oldText[prefixLen] == newText[prefixLen]) {
            prefixLen++
        }

        var oldEnd = oldText.length
        var newEnd = newText.length
        while (oldEnd > prefixLen && newEnd > prefixLen && oldText[oldEnd - 1] == newText[newEnd - 1]) {
            oldEnd--
            newEnd--
        }

        val removedLen = oldEnd - prefixLen
        val insertedLen = newEnd - prefixLen
        val delta = insertedLen - removedLen

        val nextSpans = mutableListOf<RichTextSpan>()
        for (span in doc.spans) {
            when {
                span.end <= prefixLen -> {
                    nextSpans.add(span)
                }
                span.start >= oldEnd -> {
                    nextSpans.add(span.copy(start = span.start + delta, end = span.end + delta))
                }
                else -> {
                    // 编辑区间与当前 span 重叠：拆分为前后保留部分
                    if (span.start < prefixLen) {
                        nextSpans.add(RichTextSpan(span.start, prefixLen, span.style))
                    }
                    if (span.end > oldEnd) {
                        nextSpans.add(RichTextSpan(prefixLen + insertedLen, span.end + delta, span.style))
                    }
                }
            }
        }

        if (insertedLen > 0 && !activeStyle.isPlain) {
            nextSpans.add(RichTextSpan(prefixLen, prefixLen + insertedLen, activeStyle))
        }

        return RichTextDocument(
            text = newText,
            spans = normalizeSpans(nextSpans, newText.length),
        )
    }

    fun toggleSelectionStyle(
        doc: RichTextDocument,
        selStart: Int,
        selEnd: Int,
        transform: (RichTextStyle) -> RichTextStyle,
    ): RichTextDocument {
        val start = minOf(selStart, selEnd).coerceIn(0, doc.text.length)
        val end = maxOf(selStart, selEnd).coerceIn(0, doc.text.length)
        if (start >= end) return doc

        val charStyles = Array(doc.text.length) { RichTextStyle() }
        for (span in doc.spans) {
            val s = span.start.coerceIn(0, doc.text.length)
            val e = span.end.coerceIn(0, doc.text.length)
            for (i in s until e) {
                charStyles[i] = span.style
            }
        }
        for (i in start until end) {
            charStyles[i] = transform(charStyles[i])
        }
        return RichTextDocument(
            text = doc.text,
            spans = spansFromCharStyles(charStyles),
        )
    }

    fun styleAt(doc: RichTextDocument, selStart: Int, selEnd: Int): RichTextStyle {
        if (doc.text.isEmpty()) return RichTextStyle()
        val start = minOf(selStart, selEnd).coerceIn(0, doc.text.length)
        val end = maxOf(selStart, selEnd).coerceIn(0, doc.text.length)
        val probeIdx = if (start < end) {
            start
        } else {
            (start - 1).coerceIn(0, doc.text.length - 1)
        }
        return doc.spans.firstOrNull { probeIdx in it.start until it.end }?.style ?: RichTextStyle()
    }

    fun toAnnotatedString(doc: RichTextDocument): AnnotatedString {
        return buildAnnotatedString {
            append(doc.text)
            for (span in doc.spans) {
                val s = span.start.coerceIn(0, doc.text.length)
                val e = span.end.coerceIn(0, doc.text.length)
                if (s >= e || span.style.isPlain) continue
                val parsedColor = span.style.colorHex
                    ?.let { hex -> parseHexColorOrNull(hex) }
                    ?: Color.Unspecified
                addStyle(
                    style = SpanStyle(
                        fontWeight = if (span.style.bold) FontWeight.Bold else null,
                        fontStyle = if (span.style.italic) FontStyle.Italic else null,
                        textDecoration = if (span.style.underline) TextDecoration.Underline else null,
                        color = parsedColor,
                    ),
                    start = s,
                    end = e,
                )
            }
        }
    }

    fun compileToEmailBody(
        doc: RichTextDocument,
        signature: MailSignature?,
    ): Pair<String, String?> {
        val plainBody = doc.text.trimEnd().ifBlank { "(无正文)" }
        val sigPlain = signature?.resolvedPlainText()?.takeIf { it.isNotBlank() }
        val fullPlain = if (sigPlain != null) {
            "$plainBody\n\n-- \n$sigPlain"
        } else {
            plainBody
        }

        val hasRichSpans = doc.spans.any { !it.style.isPlain && it.start < it.end }
        val hasBullets = doc.text.lines().any { it.trimStart().startsWith("• ") }
        val hasHtmlSig = signature != null && signature.isHtml && signature.htmlContent.isNotBlank()

        if (!hasRichSpans && !hasBullets && !hasHtmlSig) {
            return fullPlain to null
        }

        val htmlParagraphs = buildHtmlFromDocument(doc)
        val fullHtml = buildString {
            append("""<div style="font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;font-size:14px;line-height:1.6;color:#1A1C1E;">""")
            append(htmlParagraphs)
            if (signature != null) {
                append("""<div style="margin-top:20px;padding-top:12px;border-top:1px solid #ECEEF2;">""")
                if (signature.isHtml && signature.htmlContent.isNotBlank()) {
                    append(signature.htmlContent)
                } else if (sigPlain != null) {
                    append(escapeHtml(sigPlain).replace("\n", "<br/>"))
                }
                append("""</div>""")
            }
            append("""</div>""")
        }
        return fullPlain to fullHtml
    }

    private fun buildHtmlFromDocument(doc: RichTextDocument): String {
        val text = doc.text.replace("\r\n", "\n")
        val charStyles = Array(doc.text.length) { RichTextStyle() }
        for (span in doc.spans) {
            val s = span.start.coerceIn(0, doc.text.length)
            val e = span.end.coerceIn(0, doc.text.length)
            for (i in s until e) {
                charStyles[i] = span.style
            }
        }

        val sb = StringBuilder()
        var inList = false
        var cursor = 0
        val lines = text.split("\n")
        for ((lineIdx, line) in lines.withIndex()) {
            val lineStart = cursor
            val lineEnd = lineStart + line.length
            val trimmedStartOffset = line.indexOfFirst { !it.isWhitespace() }.let { if (it < 0) line.length else it }
            val trimmed = line.substring(trimmedStartOffset)

            if (trimmed.startsWith("• ")) {
                if (!inList) {
                    sb.append("""<ul style="margin:8px 0;padding-left:20px;">""")
                    inList = true
                }
                val contentStart = lineStart + trimmedStartOffset + 2
                sb.append("<li>").append(renderSliceHtml(doc.text, charStyles, contentStart, lineEnd)).append("</li>")
            } else {
                if (inList) {
                    sb.append("</ul>")
                    inList = false
                }
                if (line.isBlank()) {
                    sb.append("<br/>")
                } else {
                    sb.append("""<div style="margin:2px 0;">""")
                    sb.append(renderSliceHtml(doc.text, charStyles, lineStart, lineEnd))
                    sb.append("</div>")
                }
            }
            cursor = lineEnd + if (lineIdx < lines.lastIndex) 1 else 0
        }
        if (inList) sb.append("</ul>")
        return sb.toString()
    }

    private fun renderSliceHtml(
        fullText: String,
        charStyles: Array<RichTextStyle>,
        start: Int,
        end: Int,
    ): String {
        if (start >= end) return ""
        val sb = StringBuilder()
        var runStart = start
        var currentStyle = charStyles[start]
        for (i in (start + 1)..end) {
            val nextStyle = if (i < end) charStyles[i] else null
            if (nextStyle != currentStyle) {
                val segment = escapeHtml(fullText.substring(runStart, i))
                sb.append(wrapWithHtmlTags(segment, currentStyle))
                if (nextStyle != null) {
                    runStart = i
                    currentStyle = nextStyle
                }
            }
        }
        return sb.toString()
    }

    private fun wrapWithHtmlTags(escapedSegment: String, style: RichTextStyle): String {
        if (style.isPlain) return escapedSegment
        var out = escapedSegment
        if (style.underline) out = "<u>$out</u>"
        if (style.italic) out = "<i>$out</i>"
        if (style.bold) out = "<b>$out</b>"
        if (!style.colorHex.isNullOrBlank()) {
            out = """<span style="color:${style.colorHex};">$out</span>"""
        }
        return out
    }

    private fun spansFromCharStyles(charStyles: Array<RichTextStyle>): List<RichTextSpan> {
        if (charStyles.isEmpty()) return emptyList()
        val result = mutableListOf<RichTextSpan>()
        var runStart = -1
        var runStyle = RichTextStyle()
        for (i in charStyles.indices) {
            val st = charStyles[i]
            if (st != runStyle) {
                if (runStart >= 0 && !runStyle.isPlain) {
                    result.add(RichTextSpan(runStart, i, runStyle))
                }
                runStart = if (st.isPlain) -1 else i
                runStyle = st
            }
        }
        if (runStart >= 0 && !runStyle.isPlain) {
            result.add(RichTextSpan(runStart, charStyles.size, runStyle))
        }
        return result
    }

    private fun normalizeSpans(raw: List<RichTextSpan>, textLen: Int): List<RichTextSpan> {
        if (raw.isEmpty() || textLen == 0) return emptyList()
        val charStyles = Array(textLen) { RichTextStyle() }
        for (span in raw) {
            val s = span.start.coerceIn(0, textLen)
            val e = span.end.coerceIn(0, textLen)
            for (i in s until e) {
                charStyles[i] = span.style
            }
        }
        return spansFromCharStyles(charStyles)
    }

    private fun parseHexColorOrNull(hex: String): Color? {
        val clean = hex.trim().removePrefix("#")
        if (clean.length != 6 && clean.length != 8) return null
        val value = clean.toLongOrNull(16) ?: return null
        val argb = if (clean.length == 6) (0xFF000000L or value) else value
        return Color(argb.toInt())
    }

    private fun escapeHtml(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
}
