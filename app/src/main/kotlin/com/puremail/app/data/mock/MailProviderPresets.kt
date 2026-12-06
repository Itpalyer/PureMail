package com.puremail.app.data.mock

import com.puremail.core.model.AuthType
import com.puremail.core.model.ConnectionSecurity
import com.puremail.core.model.ProtocolType

/**
 * 国内及海外主流邮箱自动配置预设（参考 FairEmail & Thunderbird AutoConfig）。
 */
data class MailProviderPreset(
    val id: String,
    val displayName: String,
    val tag: String,
    val domainHints: List<String>,
    val incomingProtocol: ProtocolType = ProtocolType.IMAP,
    val incomingHost: String,
    val incomingPort: Int,
    val incomingSecurity: ConnectionSecurity = ConnectionSecurity.TLS,
    val outgoingHost: String,
    val outgoingPort: Int,
    val outgoingSecurity: ConnectionSecurity = ConnectionSecurity.TLS,
    val authType: AuthType = AuthType.PASSWORD_CLEARTEXT,
    val helperTip: String,
)

object MailProviderPresets {
    val all: List<MailProviderPreset> = listOf(
        MailProviderPreset(
            id = "qq",
            displayName = "QQ 邮箱",
            tag = "QQ",
            domainHints = listOf("qq.com", "foxmail.com"),
            incomingHost = "imap.qq.com",
            incomingPort = 993,
            outgoingHost = "smtp.qq.com",
            outgoingPort = 465,
            helperTip = "需在 QQ 邮箱网页版「设置 -> 账户」开启 IMAP 并使用 16 位授权码登录。",
        ),
        MailProviderPreset(
            id = "163",
            displayName = "网易 163 邮箱",
            tag = "163",
            domainHints = listOf("163.com", "yeah.net"),
            incomingHost = "imap.163.com",
            incomingPort = 993,
            outgoingHost = "smtp.163.com",
            outgoingPort = 465,
            helperTip = "PureMail 已内置 RFC 2971 IMAP ID 协商，避免网易 Unsafe Login 拦截；请使用客户端授权密码。",
        ),
        MailProviderPreset(
            id = "126",
            displayName = "网易 126 邮箱",
            tag = "126",
            domainHints = listOf("126.com"),
            incomingHost = "imap.126.com",
            incomingPort = 993,
            outgoingHost = "smtp.126.com",
            outgoingPort = 465,
            helperTip = "请使用网易邮箱客户端授权密码登录。",
        ),
        MailProviderPreset(
            id = "139",
            displayName = "中国移动 139 邮箱",
            tag = "139",
            domainHints = listOf("139.com"),
            incomingHost = "imap.139.com",
            incomingPort = 993,
            outgoingHost = "smtp.139.com",
            outgoingPort = 465,
            helperTip = "请在 139 邮箱客户端设置中开启 IMAP/SMTP 并生成授权码。",
        ),
        MailProviderPreset(
            id = "gmail",
            displayName = "Gmail",
            tag = "GM",
            domainHints = listOf("gmail.com", "googlemail.com"),
            incomingHost = "imap.gmail.com",
            incomingPort = 993,
            outgoingHost = "smtp.gmail.com",
            outgoingPort = 465,
            authType = AuthType.OAUTH2,
            helperTip = "推荐使用 OAuth2 授权登录，或使用 Google 应用专用密码。",
        ),
        MailProviderPreset(
            id = "outlook",
            displayName = "Outlook / Hotmail",
            tag = "OL",
            domainHints = listOf("outlook.com", "hotmail.com", "live.com"),
            incomingHost = "outlook.office365.com",
            incomingPort = 993,
            outgoingHost = "smtp.office365.com",
            outgoingPort = 587,
            outgoingSecurity = ConnectionSecurity.STARTTLS,
            authType = AuthType.OAUTH2,
            helperTip = "微软个人/企业邮箱需使用 OAuth2 现代身份验证。",
        ),
        MailProviderPreset(
            id = "yahoo",
            displayName = "Yahoo Mail",
            tag = "YH",
            domainHints = listOf("yahoo.com", "yahoo.co.jp", "yahoo.co.uk", "yahoo.com.tw", "ymail.com"),
            incomingHost = "imap.mail.yahoo.com",
            incomingPort = 993,
            outgoingHost = "smtp.mail.yahoo.com",
            outgoingPort = 465,
            helperTip = "请在 Yahoo 账号安全设置中开启「生成应用专用密码（App Password）」后填写。",
        ),
        MailProviderPreset(
            id = "yandex",
            displayName = "Yandex Mail",
            tag = "YA",
            domainHints = listOf("yandex.com", "yandex.ru", "ya.ru"),
            incomingHost = "imap.yandex.com",
            incomingPort = 993,
            outgoingHost = "smtp.yandex.com",
            outgoingPort = 465,
            helperTip = "请在 Yandex Mail 设置中勾选启用 IMAP 协议，并使用 Yandex 应用密码登录。",
        ),
    )

    fun detectByEmail(email: String): MailProviderPreset? {
        val domain = email.substringAfter("@", "").trim().lowercase()
        if (domain.isEmpty()) return null
        return all.firstOrNull { preset -> preset.domainHints.any { it == domain } }
    }
}
