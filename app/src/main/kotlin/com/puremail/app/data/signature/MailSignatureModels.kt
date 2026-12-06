package com.puremail.app.data.signature

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

/**
 * 邮件签名实体（支持 HTML 富文本名片与纯文本降级，支持按发件账号绑定或全局默认）。
 */
@Serializable
data class MailSignature(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val isHtml: Boolean = true,
    val plainText: String = "",
    val htmlContent: String = "",
    val presetId: String? = null,
    val boundAccountId: Long? = null,
) {
    fun resolvedPlainText(): String {
        return plainText.ifBlank { SignatureTemplates.htmlToPlainFallback(htmlContent) }
    }
}

/**
 * 6 套跨客户端兼容的内联样式 HTML 签名预设。
 */
enum class SignaturePreset(
    val id: String,
    val titleZh: String,
    val titleEn: String,
    val titleJa: String,
    val titleKo: String,
    val descriptionZh: String,
    val accentHex: String,
) {
    MINIMAL_BLUE(
        id = "minimal_blue",
        titleZh = "极简商务蓝",
        titleEn = "Minimal Blue",
        titleJa = "ミニマルブルー",
        titleKo = "미니멀 블루",
        descriptionZh = "蓝色左竖线 + 清晰排版，职场通用",
        accentHex = "#1677FF",
    ),
    MODERN_CARD(
        id = "modern_card",
        titleZh = "现代名片卡片",
        titleEn = "Modern Card",
        titleJa = "モダンカード",
        titleKo = "모던 카드",
        descriptionZh = "柔和圆角浅底名片，层次分明",
        accentHex = "#0E7AE6",
    ),
    EDITORIAL_LINE(
        id = "editorial_line",
        titleZh = "文艺分割线",
        titleEn = "Editorial Line",
        titleJa = "エディトリアル",
        titleKo = "에디토리얼 라인",
        descriptionZh = "细横线与优雅衬线手写感，克制高级",
        accentHex = "#475467",
    ),
    DARK_GOLD(
        id = "dark_gold",
        titleZh = "暗金专业名片",
        titleEn = "Dark Gold",
        titleJa = "ダークゴールド",
        titleKo = "다크 골드",
        descriptionZh = "深炭黑底配鎏金点缀，适合高管与顾问",
        accentHex = "#C9A24D",
    ),
    TECH_BADGE(
        id = "tech_badge",
        titleZh = "科技极客风",
        titleEn = "Tech Badge",
        titleJa = "テックバッジ",
        titleKo = "테크 배지",
        descriptionZh = "状态徽标与等宽副标，研发与产品首选",
        accentHex = "#0EA5E9",
    ),
    BILINGUAL_PRO(
        id = "bilingual_pro",
        titleZh = "双语职场名片",
        titleEn = "Bilingual Pro",
        titleJa = "バイリンガル",
        titleKo = "이중언어 명함",
        descriptionZh = "标准落款致意 + 完整联络方式卡片",
        accentHex = "#1E8E5A",
    ),
}

object SignatureTemplates {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun decodeList(raw: String): List<MailSignature> {
        if (raw.isBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<MailSignature>>(raw) }.getOrDefault(emptyList())
    }

    fun encodeList(list: List<MailSignature>): String {
        return runCatching { json.encodeToString(list) }.getOrDefault("")
    }

    fun htmlToPlainFallback(html: String): String {
        if (html.isBlank()) return ""
        return com.puremail.core.mailengine.HtmlSanitizer.sanitize(html, blockRemoteImages = false)
            .plainTextPreview
            .ifBlank {
                html.replace(Regex("(?i)<br\\s*/?>"), "\n")
                    .replace(Regex("(?i)</(div|p|tr|li)>"), "\n")
                    .replace(Regex("<[^>]+>"), " ")
                    .lines()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .joinToString("\n")
            }
    }

    private fun esc(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")

    fun renderPreset(
        preset: SignaturePreset,
        name: String,
        title: String = "",
        company: String = "",
        email: String = "",
        phone: String = "",
        website: String = "",
        tagline: String = "",
    ): String {
        val safeName = esc(name.ifBlank { "PureMail User" })
        val safeTitle = esc(title)
        val safeCompany = esc(company)
        val safeEmail = esc(email)
        val safePhone = esc(phone)
        val safeWebsite = esc(website)
        val safeTagline = esc(tagline)

        val roleLine = listOf(safeTitle, safeCompany).filter { it.isNotBlank() }.joinToString(" · ")
        val contactParts = buildList {
            if (safeEmail.isNotBlank()) add("<a href=\"mailto:$safeEmail\" style=\"color:#1677FF;text-decoration:none;\">$safeEmail</a>")
            if (safePhone.isNotBlank()) add("Tel: $safePhone")
            if (safeWebsite.isNotBlank()) {
                val href = if (safeWebsite.startsWith("http", ignoreCase = true)) safeWebsite else "https://$safeWebsite"
                add("<a href=\"$href\" style=\"color:#1677FF;text-decoration:none;\">$safeWebsite</a>")
            }
        }
        val contactHtml = contactParts.joinToString(" &nbsp;|&nbsp; ")

        return when (preset) {
            SignaturePreset.MINIMAL_BLUE -> buildString {
                append("""<table cellpadding="0" cellspacing="0" border="0" style="font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;font-size:13px;line-height:1.5;color:#1A1C1E;">""")
                append("""<tr><td style="border-left:3px solid #1677FF;padding-left:12px;">""")
                append("""<div style="font-size:15px;font-weight:700;color:#1A1C1E;">$safeName</div>""")
                if (roleLine.isNotBlank()) {
                    append("""<div style="font-size:12px;color:#5F6368;margin-top:2px;">$roleLine</div>""")
                }
                if (contactHtml.isNotBlank()) {
                    append("""<div style="font-size:12px;color:#5F6368;margin-top:6px;">$contactHtml</div>""")
                }
                if (safeTagline.isNotBlank()) {
                    append("""<div style="font-size:11px;color:#8E9299;margin-top:4px;font-style:italic;">$safeTagline</div>""")
                }
                append("""</td></tr></table>""")
            }

            SignaturePreset.MODERN_CARD -> buildString {
                append("""<table cellpadding="0" cellspacing="0" border="0" style="font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;background-color:#F5F7FA;border:1px solid #E5E9F0;border-radius:10px;padding:12px 16px;">""")
                append("""<tr><td>""")
                append("""<div style="font-size:15px;font-weight:700;color:#1A1C1E;">$safeName</div>""")
                if (roleLine.isNotBlank()) {
                    append("""<div style="font-size:12px;font-weight:600;color:#0E7AE6;margin-top:2px;">$roleLine</div>""")
                }
                if (contactHtml.isNotBlank()) {
                    append("""<div style="font-size:12px;color:#475467;margin-top:8px;padding-top:8px;border-top:1px solid #E5E9F0;">$contactHtml</div>""")
                }
                if (safeTagline.isNotBlank()) {
                    append("""<div style="font-size:11px;color:#8E9299;margin-top:4px;">$safeTagline</div>""")
                }
                append("""</td></tr></table>""")
            }

            SignaturePreset.EDITORIAL_LINE -> buildString {
                append("""<table cellpadding="0" cellspacing="0" border="0" style="font-family:Georgia,'Times New Roman',serif;font-size:13px;line-height:1.55;color:#1F2937;">""")
                append("""<tr><td style="padding-top:8px;border-top:1px solid #D0D5DD;">""")
                append("""<div style="font-size:16px;font-weight:700;letter-spacing:0.3px;color:#111827;">$safeName</div>""")
                if (roleLine.isNotBlank()) {
                    append("""<div style="font-family:-apple-system,sans-serif;font-size:12px;color:#6B7280;margin-top:2px;">$roleLine</div>""")
                }
                if (contactHtml.isNotBlank()) {
                    append("""<div style="font-family:-apple-system,sans-serif;font-size:12px;color:#4B5563;margin-top:6px;">$contactHtml</div>""")
                }
                if (safeTagline.isNotBlank()) {
                    append("""<div style="font-size:12px;color:#9CA3AF;margin-top:6px;font-style:italic;">“$safeTagline”</div>""")
                }
                append("""</td></tr></table>""")
            }

            SignaturePreset.DARK_GOLD -> buildString {
                append("""<table cellpadding="0" cellspacing="0" border="0" style="font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;background-color:#181B20;border-left:4px solid #C9A24D;border-radius:8px;padding:14px 18px;color:#F3F4F6;">""")
                append("""<tr><td>""")
                append("""<div style="font-size:15px;font-weight:700;color:#FFFFFF;letter-spacing:0.4px;">$safeName</div>""")
                if (roleLine.isNotBlank()) {
                    append("""<div style="font-size:12px;color:#E2C175;margin-top:2px;">$roleLine</div>""")
                }
                val darkContacts = buildList {
                    if (safeEmail.isNotBlank()) add("""<a href="mailto:$safeEmail" style="color:#E5E7EB;text-decoration:none;">$safeEmail</a>""")
                    if (safePhone.isNotBlank()) add(safePhone)
                    if (safeWebsite.isNotBlank()) add(safeWebsite)
                }.joinToString(" &nbsp;·&nbsp; ")
                if (darkContacts.isNotBlank()) {
                    append("""<div style="font-size:12px;color:#D1D5DB;margin-top:8px;">$darkContacts</div>""")
                }
                if (safeTagline.isNotBlank()) {
                    append("""<div style="font-size:11px;color:#9CA3AF;margin-top:5px;">$safeTagline</div>""")
                }
                append("""</td></tr></table>""")
            }

            SignaturePreset.TECH_BADGE -> buildString {
                val badgeText = esc(company.ifBlank { title.ifBlank { "DEV" } })
                append("""<table cellpadding="0" cellspacing="0" border="0" style="font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;font-size:13px;color:#0F172A;">""")
                append("""<tr><td>""")
                append("""<div><span style="font-size:15px;font-weight:700;color:#0F172A;">$safeName</span> &nbsp;<span style="display:inline-block;background-color:#E0F2FE;color:#0369A1;font-size:11px;font-weight:600;padding:2px 8px;border-radius:999px;">$badgeText</span></div>""")
                if (safeTitle.isNotBlank()) {
                    append("""<div style="font-family:'SFMono-Regular',Consolas,monospace;font-size:11px;color:#64748B;margin-top:4px;">$safeTitle</div>""")
                }
                if (contactHtml.isNotBlank()) {
                    append("""<div style="font-size:12px;color:#334155;margin-top:6px;">$contactHtml</div>""")
                }
                if (safeTagline.isNotBlank()) {
                    append("""<div style="font-size:11px;color:#0EA5E9;margin-top:4px;">// $safeTagline</div>""")
                }
                append("""</td></tr></table>""")
            }

            SignaturePreset.BILINGUAL_PRO -> buildString {
                append("""<table cellpadding="0" cellspacing="0" border="0" style="font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;font-size:13px;line-height:1.5;color:#1F2937;">""")
                append("""<tr><td>""")
                append("""<div style="font-size:12px;color:#6B7280;margin-bottom:6px;">Best regards / 此致敬礼</div>""")
                append("""<div style="font-size:15px;font-weight:700;color:#111827;border-bottom:2px solid #1E8E5A;display:inline-block;padding-bottom:2px;">$safeName</div>""")
                if (roleLine.isNotBlank()) {
                    append("""<div style="font-size:12px;color:#374151;margin-top:5px;">$roleLine</div>""")
                }
                if (contactHtml.isNotBlank()) {
                    append("""<div style="font-size:12px;color:#4B5563;margin-top:4px;">$contactHtml</div>""")
                }
                if (safeTagline.isNotBlank()) {
                    append("""<div style="font-size:11px;color:#1E8E5A;margin-top:4px;">$safeTagline</div>""")
                }
                append("""</td></tr></table>""")
            }
        }
    }
}
