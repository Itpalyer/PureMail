package com.puremail.core.mailengine

import com.puremail.core.database.entity.AccountEntity
import jakarta.activation.CommandMap
import jakarta.activation.MailcapCommandMap
import jakarta.mail.Session
import java.util.Properties
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 构建 Eclipse Angus Mail 的 IMAP / SMTP Session 配置（深度参考 FairEmail/EmailService.java）：
 * - 显式注册 Android Mailcap 防止 multipart 解析抛 UnsupportedDataTypeException；
 * - 宽松 MIME 解析容忍 QQ/163/139 等国内邮箱常见非标准邮件头；
 * - 关闭 partialfetch 并开启 ignorebodystructuresize 与 peek，根治 QQ 邮箱拉取截断与误标已读。
 */
object MailSessionFactory {

    private const val TIMEOUT_MS = "20000"
    private val mailcapInitialized = AtomicBoolean(false)

    val imapIdClientInfo: Map<String, String> = mapOf(
        "name" to "PureMail",
        "version" to "1.0.0",
        "vendor" to "PureMail",
        "support-email" to "support@puremail.app",
    )

    fun ensureAndroidMailEnvironment() {
        // 确保当前线程拥有可加载 Angus Mail Provider 的 ClassLoader
        if (Thread.currentThread().contextClassLoader == null) {
            Thread.currentThread().contextClassLoader = MailSessionFactory::class.java.classLoader
        }

        // 全局 MIME 容错系统属性（参考 FairEmail）
        System.setProperty("mail.mime.address.strict", "false")
        System.setProperty("mail.mime.decodetext.strict", "false")
        System.setProperty("mail.mime.decodeparameters", "true")
        System.setProperty("mail.mime.parameters.strict", "false")
        System.setProperty("mail.mime.base64.ignoreerrors", "true")
        System.setProperty("mail.mime.ignoreunknownencoding", "true")
        System.setProperty("mail.mime.multipart.ignoremissingendboundary", "true")
        System.setProperty("mail.mime.multipart.ignoremissingboundaryparameter", "true")
        System.setProperty("mail.mime.multipart.ignoreexistingboundaryparameter", "true")

        if (mailcapInitialized.compareAndSet(false, true)) {
            runCatching {
                val mc = (CommandMap.getDefaultCommandMap() as? MailcapCommandMap) ?: MailcapCommandMap()
                mc.addMailcap("text/html;; x-java-content-handler=org.eclipse.angus.mail.handlers.text_html")
                mc.addMailcap("text/xml;; x-java-content-handler=org.eclipse.angus.mail.handlers.text_xml")
                mc.addMailcap("text/plain;; x-java-content-handler=org.eclipse.angus.mail.handlers.text_plain")
                mc.addMailcap("multipart/*;; x-java-content-handler=org.eclipse.angus.mail.handlers.multipart_mixed")
                mc.addMailcap("message/rfc822;; x-java-content-handler=org.eclipse.angus.mail.handlers.message_rfc822")
                CommandMap.setDefaultCommandMap(mc)
            }
        }
    }

    fun createImapProperties(account: AccountEntity): Properties {
        val useSsl = account.incomingSecurity.equals("TLS", ignoreCase = true) || account.incomingPort == 993
        val useStartTls = account.incomingSecurity.equals("STARTTLS", ignoreCase = true) && !useSsl
        val proto = if (useSsl) "imaps" else "imap"

        return Properties().apply {
            put("mail.store.protocol", proto)
            put("mail.$proto.host", account.incomingHost.trim())
            put("mail.$proto.port", account.incomingPort.toString())
            put("mail.$proto.connectiontimeout", TIMEOUT_MS)
            put("mail.$proto.timeout", TIMEOUT_MS)
            put("mail.$proto.writetimeout", TIMEOUT_MS)
            // FairEmail 核心兼容项：不自动标记已读、关闭易触发 QQ 截断的 partialfetch、忽略错误大小声明
            put("mail.$proto.peek", "true")
            put("mail.$proto.partialfetch", "false")
            put("mail.$proto.ignorebodystructuresize", "true")
            put("mail.$proto.fetchsize", "131072")
            put("mail.$proto.ssl.protocols", "TLSv1.2 TLSv1.3")
            put("mail.$proto.auth.plain.disable", "false")
            put("mail.$proto.auth.login.disable", "false")

            if (useSsl) {
                put("mail.$proto.ssl.enable", "true")
                put("mail.$proto.starttls.enable", "false")
            } else if (useStartTls) {
                put("mail.$proto.starttls.enable", "true")
                put("mail.$proto.starttls.required", "true")
            }

            put("mail.mime.address.strict", "false")
            put("mail.mime.decodetext.strict", "false")
            put("mail.mime.ignoreunknownencoding", "true")
            put("mail.mime.charset", "UTF-8")
        }
    }

    fun createSmtpProperties(account: AccountEntity): Properties {
        val useSsl = account.outgoingSecurity.equals("TLS", ignoreCase = true) || account.outgoingPort == 465
        val useStartTls = account.outgoingSecurity.equals("STARTTLS", ignoreCase = true) && !useSsl
        val proto = if (useSsl) "smtps" else "smtp"

        return Properties().apply {
            put("mail.transport.protocol", proto)
            put("mail.$proto.host", account.outgoingHost.trim())
            put("mail.$proto.port", account.outgoingPort.toString())
            put("mail.$proto.auth", "true")
            put("mail.$proto.connectiontimeout", TIMEOUT_MS)
            put("mail.$proto.timeout", TIMEOUT_MS)
            put("mail.$proto.writetimeout", TIMEOUT_MS)
            put("mail.$proto.ssl.protocols", "TLSv1.2 TLSv1.3")
            if (useSsl) {
                put("mail.$proto.ssl.enable", "true")
                put("mail.$proto.starttls.enable", "false")
            } else if (useStartTls) {
                put("mail.$proto.starttls.enable", "true")
                put("mail.$proto.starttls.required", "true")
            }
        }
    }

    fun createImapSession(account: AccountEntity): Session {
        ensureAndroidMailEnvironment()
        return Session.getInstance(createImapProperties(account))
    }

    fun createSmtpSession(account: AccountEntity): Session {
        ensureAndroidMailEnvironment()
        return Session.getInstance(createSmtpProperties(account))
    }
}
