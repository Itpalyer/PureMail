package com.puremail.core.mailengine

import com.puremail.core.model.AttachmentCategory
import jakarta.mail.Multipart
import jakarta.mail.Part
import jakarta.mail.internet.MimeUtility
import java.io.ByteArrayOutputStream
import java.net.URLDecoder
import java.nio.charset.Charset

data class ExtractedAttachmentMeta(
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val category: AttachmentCategory,
    val partId: String,
    val contentId: String?,
    val isInline: Boolean = false,
)

data class ExtractedMimeContent(
    val plainText: String,
    val htmlBody: String?,
    val attachments: List<ExtractedAttachmentMeta>,
)

/**
 * 递归 MIME 内容提取器（参照 FairEmail 生产级解析规范）：
 * - 支持 multipart/alternative、multipart/mixed、multipart/related；
 * - 列表同步阶段仅索引附件元数据与 IMAP sectionId，绝不拉取附件字节流；
 * - 完整兼容国内邮箱 GBK/GB2312/CP936 -> GB18030、RFC 2231 中文文件名、跨块 RFC 2047 截断解码；
 * - 自动识别 multipart/related 下的 cid: 内嵌图片元数据。
 */
object MimeMessageExtractor {

    private val ENCODED_WORD_REGEX = Regex("=\\?([^?\\s]+)\\?([bBqQ])\\?([^?\\s]*)\\?=")
    private val RFC2231_VALUE_REGEX = Regex("^([^']*)'([^']*)'(.+)$")

    fun extract(part: Part): ExtractedMimeContent {
        val plainBuilder = StringBuilder()
        val htmlBuilder = StringBuilder()
        val attachments = mutableListOf<ExtractedAttachmentMeta>()

        walkPart(
            part = part,
            partPath = "1",
            inRelatedMultipart = false,
            plainOut = plainBuilder,
            htmlOut = htmlBuilder,
            attachmentsOut = attachments,
        )

        return ExtractedMimeContent(
            plainText = plainBuilder.toString().trim(),
            htmlBody = htmlBuilder.toString().trim().takeIf { it.isNotEmpty() },
            attachments = attachments,
        )
    }

    private fun walkPart(
        part: Part,
        partPath: String,
        inRelatedMultipart: Boolean,
        plainOut: StringBuilder,
        htmlOut: StringBuilder,
        attachmentsOut: MutableList<ExtractedAttachmentMeta>,
    ) {
        val disposition = runCatching { part.disposition }.getOrNull()
        val rawFileName = extractRawFileName(part)
        val decodedFileName = rawFileName?.let(::decodeFileName)?.takeIf { it.isNotBlank() }
        val contentId = runCatching { part.getHeader("Content-ID")?.firstOrNull() }
            .getOrNull()
            ?.trim()
            ?.trim('<', '>')
            ?.takeIf { it.isNotBlank() }

        val isMultipart = runCatching { part.isMimeType("multipart/*") }.getOrDefault(false)
        val isTextPart = runCatching {
            part.isMimeType("text/plain") || part.isMimeType("text/html")
        }.getOrDefault(false)

        val isInlineCidImage = !isMultipart && !isTextPart && contentId != null &&
            (inRelatedMultipart || Part.INLINE.equals(disposition, ignoreCase = true) ||
                runCatching { part.isMimeType("image/*") }.getOrDefault(false))

        val isAttachment = !isMultipart && (
            Part.ATTACHMENT.equals(disposition, ignoreCase = true) ||
                (decodedFileName != null && !isTextPart) ||
                isInlineCidImage
            )

        if (isAttachment) {
            val mimeType = runCatching { part.contentType.substringBefore(";").trim().lowercase() }
                .getOrDefault("application/octet-stream")
            val effectiveName = decodedFileName ?: buildInlineFallbackName(contentId, mimeType)

            attachmentsOut.add(
                ExtractedAttachmentMeta(
                    fileName = effectiveName,
                    mimeType = mimeType,
                    sizeBytes = runCatching { part.size }.getOrDefault(0).coerceAtLeast(0).toLong(),
                    category = classifyAttachment(effectiveName, mimeType),
                    partId = partPath,
                    contentId = contentId,
                    isInline = isInlineCidImage && !Part.ATTACHMENT.equals(disposition, ignoreCase = true),
                ),
            )
            return
        }

        when {
            runCatching { part.isMimeType("text/plain") }.getOrDefault(false) -> {
                val text = readPartTextSafely(part)
                if (text.isNotBlank()) {
                    if (plainOut.isNotEmpty()) plainOut.append("\n")
                    plainOut.append(text)
                }
            }
            runCatching { part.isMimeType("text/html") }.getOrDefault(false) -> {
                val html = readPartTextSafely(part)
                if (html.isNotBlank()) {
                    if (htmlOut.isNotEmpty()) htmlOut.append("\n")
                    htmlOut.append(html)
                }
            }
            isMultipart -> {
                val isRelated = inRelatedMultipart ||
                    runCatching { part.isMimeType("multipart/related") }.getOrDefault(false)
                val mp = runCatching { part.content as? Multipart }.getOrNull() ?: return
                for (i in 0 until mp.count) {
                    walkPart(
                        part = mp.getBodyPart(i),
                        partPath = "$partPath.${i + 1}",
                        inRelatedMultipart = isRelated,
                        plainOut = plainOut,
                        htmlOut = htmlOut,
                        attachmentsOut = attachmentsOut,
                    )
                }
            }
        }
    }

    private fun extractRawFileName(part: Part): String? {
        runCatching { part.fileName }.getOrNull()?.takeIf { it.isNotBlank() }?.let { return it }
        // 兜底提取 RFC 2231 filename* 或 Content-Type name*
        val dispositionHeader = runCatching { part.getHeader("Content-Disposition")?.firstOrNull() }.getOrNull()
        extractParamValue(dispositionHeader, "filename\\*")?.let { return it }
        extractParamValue(dispositionHeader, "filename")?.let { return it }
        val contentTypeHeader = runCatching { part.contentType }.getOrNull()
        extractParamValue(contentTypeHeader, "name\\*")?.let { return it }
        extractParamValue(contentTypeHeader, "name")?.let { return it }
        return null
    }

    private fun extractParamValue(header: String?, keyPattern: String): String? {
        if (header.isNullOrBlank()) return null
        val regex = Regex("$keyPattern\\s*=\\s*\"?([^\";]+)\"?", RegexOption.IGNORE_CASE)
        return regex.find(header)?.groupValues?.getOrNull(1)?.trim()
    }

    private fun buildInlineFallbackName(contentId: String?, mimeType: String): String {
        val ext = when {
            mimeType.contains("png") -> "png"
            mimeType.contains("jpeg") || mimeType.contains("jpg") -> "jpg"
            mimeType.contains("gif") -> "gif"
            mimeType.contains("webp") -> "webp"
            else -> "bin"
        }
        val base = contentId?.replace(Regex("[^a-zA-Z0-9._-]"), "_")?.take(24) ?: "inline"
        return "$base.$ext"
    }

    private fun readPartTextSafely(part: Part): String {
        return runCatching {
            val content = part.content
            if (content is String) return content
            part.inputStream.use { input ->
                val buffer = ByteArrayOutputStream()
                input.copyTo(buffer)
                val charset = resolveSafeCharset(part.contentType)
                buffer.toString(charset.name())
            }
        }.getOrDefault("")
    }

    /**
     * 国内邮箱乱码兜底：将 gb2312 / gbk / cp936 统一映射至超集 GB18030 解码。
     */
    fun resolveSafeCharset(contentType: String?): Charset {
        val declared = contentType
            ?.let { Regex("charset=[\"']?([^;\"'\\s]+)", RegexOption.IGNORE_CASE).find(it)?.groupValues?.get(1) }
            ?.lowercase()
        val normalized = when (declared) {
            "gb2312", "gbk", "x-gbk", "gb_2312-80", "cp936", "ms936", "windows-936" -> "GB18030"
            null, "" -> "UTF-8"
            else -> declared
        }
        return runCatching { Charset.forName(normalized) }.getOrElse { Charsets.UTF_8 }
    }

    /**
     * 增强 RFC 2047 邮件头解码（参照 FairEmail MessageHelper.decodeMime）：
     * - 合并相邻同字符集且同编码的 encoded-word，修复国内客户端把单个中文多字节字符劈成两段导致的乱码；
     * - 遵循 Mozilla Bug 1374149：ISO-2022-JP + B 编码禁止合并；
     * - 将 gb2312/gbk 声明升级为 GB18030。
     */
    fun decodeMimeHeader(raw: String): String {
        if (!raw.contains("=?")) return raw
        val merged = mergeAdjacentEncodedWords(raw)
        val normalizedCharset = merged.replace(
            Regex("=\\?(gb2312|gbk|x-gbk|cp936)\\?", RegexOption.IGNORE_CASE),
            "=?GB18030?",
        )
        return runCatching { MimeUtility.decodeText(normalizedCharset) }.getOrDefault(raw)
    }

    /**
     * 同时兼容 RFC 2231（charset'lang'url-encoded）与 RFC 2047 的附件文件名解码。
     */
    fun decodeFileName(raw: String): String {
        val trimmed = raw.trim().trim('"')
        val rfc2231 = RFC2231_VALUE_REGEX.matchEntire(trimmed)
        val decoded2231 = if (rfc2231 != null) {
            val charsetName = rfc2231.groupValues[1].ifBlank { "UTF-8" }
            val encodedPart = rfc2231.groupValues[3]
            val safeCharset = resolveSafeCharset("charset=$charsetName")
            // 参照 FairEmail：先将字面 '+' 替换为 '%2B'，防止 URLDecoder 将 '+' 误转为空格
            runCatching {
                URLDecoder.decode(encodedPart.replace("+", "%2B"), safeCharset.name())
            }.getOrDefault(trimmed)
        } else {
            trimmed
        }
        return decodeMimeHeader(decoded2231)
    }

    private fun mergeAdjacentEncodedWords(input: String): String {
        val matches = ENCODED_WORD_REGEX.findAll(input).toList()
        if (matches.size < 2) return input

        val sb = StringBuilder()
        var i = 0
        var lastEnd = 0
        while (i < matches.size) {
            val first = matches[i]
            sb.append(input, lastEnd, first.range.first)

            val charset = first.groupValues[1]
            val encoding = first.groupValues[2].uppercase()
            val payload = StringBuilder(first.groupValues[3])
            var endIdx = first.range.last + 1

            val allowMerge = !(charset.equals("ISO-2022-JP", ignoreCase = true) && encoding == "B")
            if (allowMerge) {
                while (i + 1 < matches.size) {
                    val next = matches[i + 1]
                    val between = input.substring(endIdx, next.range.first)
                    val sameCharset = next.groupValues[1].equals(charset, ignoreCase = true)
                    val sameEncoding = next.groupValues[2].equals(encoding, ignoreCase = true)
                    if (between.isBlank() && sameCharset && sameEncoding) {
                        payload.append(next.groupValues[3])
                        endIdx = next.range.last + 1
                        i++
                    } else {
                        break
                    }
                }
            }
            sb.append("=?").append(charset).append('?').append(encoding).append('?').append(payload).append("?=")
            lastEnd = endIdx
            i++
        }
        sb.append(input, lastEnd, input.length)
        return sb.toString()
    }

    fun classifyAttachment(fileName: String, mimeType: String): AttachmentCategory {
        val ext = fileName.substringAfterLast(".", "").lowercase()
        val mime = mimeType.lowercase()
        return when {
            mime.startsWith("image/") || ext in setOf("png", "jpg", "jpeg", "gif", "webp", "bmp", "heic") ->
                AttachmentCategory.IMAGE
            mime.startsWith("video/") || ext in setOf("mp4", "mkv", "mov", "avi", "webm") ->
                AttachmentCategory.VIDEO
            mime.startsWith("audio/") || ext in setOf("mp3", "m4a", "wav", "ogg", "flac", "aac") ->
                AttachmentCategory.AUDIO
            mime.contains("zip") || mime.contains("rar") || mime.contains("tar") || mime.contains("7z") ||
                ext in setOf("zip", "rar", "7z", "tar", "gz", "bz2") ->
                AttachmentCategory.ARCHIVE
            else -> AttachmentCategory.DOCUMENT
        }
    }
}
