package com.puremail.core.mailengine

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import org.jsoup.select.NodeTraversor
import org.jsoup.select.NodeVisitor

/**
 * 保留 HTML 原始排版结构的 DOM 文本节点原位翻译辅助工具：
 * - 仅提取可见文本节点（跳过 style / script / code / pre / svg），
 * - 将大模型返回的编号译文精准写回对应 TextNode，完整保留所有图片、表格、按钮与配色样式。
 */
object HtmlTranslationHelper {

    private val skippedTags = setOf("style", "script", "noscript", "title", "code", "pre", "svg")
    private val meaningfulCharRegex = Regex("[\\p{L}\\u4E00-\\u9FFF]")

    data class ExtractedHtmlNodes(
        val document: Document,
        val nodes: List<TextNode>,
        val segments: List<String>,
    )

    fun extractTranslatableNodes(rawHtml: String, maxSegments: Int = 120): ExtractedHtmlNodes {
        val doc = Jsoup.parse(rawHtml)
        val nodes = mutableListOf<TextNode>()
        val segments = mutableListOf<String>()

        val body = doc.body() ?: return ExtractedHtmlNodes(doc, emptyList(), emptyList())
        NodeTraversor.traverse(
            object : NodeVisitor {
                override fun head(node: Node, depth: Int) {
                    if (nodes.size >= maxSegments) return
                    if (node is TextNode) {
                        val parentTag = node.parentNode()?.nodeName()?.lowercase()
                        if (parentTag in skippedTags) return
                        val trimmed = node.wholeText.replace(Regex("\\s+"), " ").trim()
                        if (trimmed.length >= 2 && meaningfulCharRegex.containsMatchIn(trimmed)) {
                            nodes += node
                            segments += trimmed
                        }
                    }
                }

                override fun tail(node: Node, depth: Int) = Unit
            },
            body,
        )

        return ExtractedHtmlNodes(doc, nodes, segments)
    }

    fun applyTranslations(
        extracted: ExtractedHtmlNodes,
        translatedByIndex: Map<Int, String>,
    ): String {
        extracted.nodes.forEachIndexed { index, textNode ->
            val translated = translatedByIndex[index]?.trim()
            if (!translated.isNullOrEmpty()) {
                val original = textNode.wholeText
                val leadingSpace = if (original.firstOrNull()?.isWhitespace() == true) " " else ""
                val trailingSpace = if (original.lastOrNull()?.isWhitespace() == true) " " else ""
                textNode.text("$leadingSpace$translated$trailingSpace")
            }
        }
        return extracted.document.outerHtml()
    }

    fun parseNumberedTranslations(
        rawOutput: String,
        fallbackSubject: String,
    ): Pair<String, Map<Int, String>> {
        val subjectRegex = Regex("^SUBJECT:\\s*(.+)$", setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE))
        val parsedSubject = subjectRegex.find(rawOutput)?.groupValues?.getOrNull(1)?.trim()
            ?.takeIf { it.isNotEmpty() } ?: fallbackSubject

        val lineRegex = Regex("^\\[(\\d+)]\\s*:?\\s*(.+)$")
        val map = linkedMapOf<Int, String>()
        rawOutput.lineSequence().forEach { line ->
            val trimmed = line.trim()
            val match = lineRegex.matchEntire(trimmed)
            if (match != null) {
                val idx = match.groupValues[1].toIntOrNull()
                val text = match.groupValues[2].trim()
                if (idx != null && text.isNotEmpty()) {
                    map[idx] = text
                }
            }
        }
        return parsedSubject to map
    }
}
