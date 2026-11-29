package com.puremail.core.mailengine

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.safety.Safelist

/**
 * HTML 邮件清洗结果。
 */
data class SanitizedHtmlResult(
    val safeHtml: String,
    val plainTextPreview: String,
    val hasBlockedRemoteImages: Boolean,
)

/**
 * 邮件 HTML 安全清洗器（参考 references/thunderbird-android/library/html-cleaner 与 FairEmail）：
 * 1. 剥离 <script> / <iframe> / <object> / 事件属性与 javascript: 链接，防 XSS；
 * 2. 默认拦截外链图片与 1x1 追踪像素（blockRemoteImages = true）；
 * 3. 注入移动端自适应排版与浅色/深色可读性 CSS。
 */
object HtmlSanitizer {

    private val emailSafelist: Safelist = Safelist.relaxed()
        .addTags(
            "span", "div", "section", "article", "header", "footer", "hr", "center", "font", "style",
            "picture", "source",
        )
        .addAttributes(":all", "style", "class", "dir", "align", "bgcolor", "color", "background")
        .addAttributes("img", "src", "srcset", "alt", "width", "height", "data-blocked-src")
        .addAttributes("source", "srcset", "media", "type", "sizes")
        .addAttributes("a", "href", "title", "target")
        .addAttributes("td", "colspan", "rowspan", "width", "valign")
        .addAttributes("th", "colspan", "rowspan", "width", "valign")
        .addProtocols("img", "src", "http", "https", "cid", "data")
        .addProtocols("a", "href", "http", "https", "mailto", "tel")

    fun sanitize(rawHtml: String, blockRemoteImages: Boolean = true): SanitizedHtmlResult {
        val cleaned = Jsoup.clean(rawHtml, "https://puremail.local/", emailSafelist)
        val doc: Document = Jsoup.parse(cleaned)

        // 彻底移除残留脚本、表单与危险内联事件
        doc.select("script, iframe, object, embed, form, meta[http-equiv=refresh]").remove()
        doc.allElements.forEach { el ->
            el.attributes().asList()
                .filter { attr ->
                    val key = attr.key.lowercase()
                    key.startsWith("on") || attr.value.trim().lowercase().startsWith("javascript:")
                }
                .forEach { el.removeAttr(it.key) }
        }

        var blockedAnyRemote = false
        doc.select("img").forEach { img ->
            var src = img.attr("src").trim().replace(" ", "%20")
            val blockedSrc = img.attr("data-blocked-src").trim().replace(" ", "%20")

            // 支持 //cdn.example.com/a.png 协议相对链接自动补全 https:
            if (src.startsWith("//")) src = "https:$src"
            val effectiveBlocked = if (blockedSrc.startsWith("//")) "https:$blockedSrc" else blockedSrc

            val width = img.attr("width").trim().removeSuffix("px").toIntOrNull()
            val height = img.attr("height").trim().removeSuffix("px").toIntOrNull()
            val isTrackingPixel = (width != null && width <= 1 && (height == null || height <= 1)) ||
                (height != null && height <= 1 && (width == null || width <= 1)) ||
                (width != null && height != null && width <= 2 && height <= 2)
            val isRemote = src.startsWith("http://", ignoreCase = true) ||
                src.startsWith("https://", ignoreCase = true)

            if (isTrackingPixel) {
                img.remove()
                blockedAnyRemote = true
            } else if (blockRemoteImages) {
                if (isRemote) {
                    img.attr("data-blocked-src", src)
                    img.removeAttr("src")
                    blockedAnyRemote = true
                } else if (effectiveBlocked.isNotEmpty()) {
                    img.attr("data-blocked-src", effectiveBlocked)
                    blockedAnyRemote = true
                }
            } else {
                // 放行远程图片：将被拦截存储的 data-blocked-src 还原为 src
                if (effectiveBlocked.isNotEmpty() && src.isEmpty()) {
                    img.attr("src", effectiveBlocked)
                    img.removeAttr("data-blocked-src")
                } else if (src.startsWith("https://") && img.attr("src").startsWith("//")) {
                    img.attr("src", src)
                }
            }
        }

        val plainPreview = doc.body().text().replace(Regex("\\s+"), " ").trim().take(180)
        val wrappedHtml = wrapResponsiveDocument(doc.body().html())

        return SanitizedHtmlResult(
            safeHtml = wrappedHtml,
            plainTextPreview = plainPreview,
            hasBlockedRemoteImages = blockedAnyRemote,
        )
    }

    private fun wrapResponsiveDocument(bodyInnerHtml: String): String = """
        <!DOCTYPE html>
        <html>
        <head>
            <meta charset="utf-8" />
            <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=3.0" />
            <style>
                body {
                    margin: 0;
                    padding: 4px 2px;
                    font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
                    font-size: 15px;
                    line-height: 1.6;
                    color: #1A1C1E;
                    background-color: #FFFFFF;
                    word-wrap: break-word;
                    overflow-wrap: break-word;
                }
                img {
                    max-width: 100% !important;
                    height: auto !important;
                    border-radius: 8px;
                }
                table {
                    max-width: 100% !important;
                    border-collapse: collapse;
                }
                pre, code {
                    white-space: pre-wrap;
                    word-break: break-all;
                    background: #F5F6F8;
                    padding: 2px 4px;
                    border-radius: 4px;
                }
                blockquote {
                    margin: 8px 0;
                    padding-left: 12px;
                    border-left: 3px solid #D0D7DE;
                    color: #5F6368;
                }
                a {
                    color: #1677FF;
                    text-decoration: none;
                }
            </style>
        </head>
        <body>$bodyInnerHtml</body>
        </html>
    """.trimIndent()
}
