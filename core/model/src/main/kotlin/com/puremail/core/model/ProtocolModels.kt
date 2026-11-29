package com.puremail.core.model

/**
 * 收发邮件协议类型。
 */
enum class ProtocolType {
    IMAP,
    POP3,
    SMTP,
}

/**
 * 服务器连接传输安全模式。
 */
enum class ConnectionSecurity {
    PLAIN,
    STARTTLS,
    TLS,
}

/**
 * 邮件服务器认证方式，兼容 Thunderbird 桌面端导出的认证类型。
 */
enum class AuthType {
    NONE,
    PASSWORD_CLEARTEXT,
    PASSWORD_ENCRYPTED,
    TLS_CERTIFICATE,
    OAUTH2,
}
