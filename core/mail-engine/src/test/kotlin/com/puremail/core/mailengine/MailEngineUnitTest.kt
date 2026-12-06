package com.puremail.core.mailengine

import com.puremail.core.database.entity.AccountEntity
import com.puremail.core.model.AttachmentCategory
import com.puremail.core.model.FolderType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MailEngineUnitTest {

    @Test
    fun `HtmlSanitizer strips scripts, event handlers, tracking pixels and blocks remote images`() {
        val dirtyHtml = """
            <html>
              <body>
                <script>alert('xss')</script>
                <p onclick="steal()">您好，请查看账单</p>
                <a href="javascript:evil()">恶意链接</a>
                <img src="https://tracker.example/pixel.gif" width="1" height="1" />
                <img src="https://cdn.example/banner.png" width="600" height="200" />
              </body>
            </html>
        """.trimIndent()

        val blocked = HtmlSanitizer.sanitize(dirtyHtml, blockRemoteImages = true)
        assertFalse(blocked.safeHtml.contains("<script"))
        assertFalse(blocked.safeHtml.contains("onclick"))
        assertFalse(blocked.safeHtml.contains("javascript:"))
        assertFalse(blocked.safeHtml.contains("tracker.example"))
        assertTrue(blocked.hasBlockedRemoteImages)
        assertTrue(blocked.safeHtml.contains("data-blocked-src=\"https://cdn.example/banner.png\""))
        assertTrue(blocked.plainTextPreview.contains("您好，请查看账单"))

        val allowed = HtmlSanitizer.sanitize(dirtyHtml, blockRemoteImages = false)
        assertTrue(allowed.safeHtml.contains("src=\"https://cdn.example/banner.png\""))
        assertFalse(allowed.safeHtml.contains("tracker.example"))

        // 验证已入库拦截态 HTML 二次放行时能把 data-blocked-src 正确还原为 src
        val restored = HtmlSanitizer.sanitize(blocked.safeHtml, blockRemoteImages = false)
        assertTrue(restored.safeHtml.contains("src=\"https://cdn.example/banner.png\""))
        assertFalse(restored.safeHtml.contains("data-blocked-src"))
    }

    @Test
    fun `MimeMessageExtractor classifies attachments and upgrades GB2312 to GB18030`() {
        assertEquals(AttachmentCategory.IMAGE, MimeMessageExtractor.classifyAttachment("photo.HEIC", "application/octet-stream"))
        assertEquals(AttachmentCategory.ARCHIVE, MimeMessageExtractor.classifyAttachment("invoices.7z", "application/octet-stream"))
        assertEquals(AttachmentCategory.AUDIO, MimeMessageExtractor.classifyAttachment("memo.m4a", "audio/mp4"))
        assertEquals(AttachmentCategory.DOCUMENT, MimeMessageExtractor.classifyAttachment("report.pdf", "application/pdf"))

        val charset = MimeMessageExtractor.resolveSafeCharset("text/plain; charset=\"gb2312\"")
        assertEquals("GB18030", charset.name())
    }

    @Test
    fun `MailSessionFactory configures IMAP SSL properties and NetEase IMAP ID`() {
        val account = AccountEntity(
            emailAddress = "demo@163.com",
            displayName = "演示账号",
            accountName = "163 邮箱",
            providerTag = "163",
            incomingHost = "imap.163.com",
            incomingPort = 993,
            incomingSecurity = "TLS",
        )
        val props = MailSessionFactory.createImapProperties(account)
        assertEquals("imaps", props.getProperty("mail.store.protocol"))
        assertEquals("imap.163.com", props.getProperty("mail.imaps.host"))
        assertEquals("true", props.getProperty("mail.imaps.ssl.enable"))
        assertEquals("true", props.getProperty("mail.imaps.peek"))
        assertEquals("false", props.getProperty("mail.imaps.partialfetch"))
        assertEquals("true", props.getProperty("mail.imaps.ignorebodystructuresize"))
        assertEquals("PureMail", MailSessionFactory.imapIdClientInfo["name"])
    }

    @Test
    fun `MimeMessageExtractor decodes RFC 2231 filenames and adjacent RFC 2047 chunks`() {
        val rfc2231 = "utf-8''%E8%B4%A6%E5%8D%95+2026%E5%B9%B4.pdf"
        assertEquals("账单+2026年.pdf", MimeMessageExtractor.decodeFileName(rfc2231))

        val splitUtf8 = "=?UTF-8?B?5rWL6K+V?= =?UTF-8?B?6YKu5Lu2?="
        assertEquals("测试邮件", MimeMessageExtractor.decodeMimeHeader(splitUtf8))
    }

    @Test
    fun `AngusMailEngine classifies SPECIAL-USE and Chinese folders accurately`() {
        assertEquals(
            FolderType.SENT,
            AngusMailEngine.classifyRemoteFolderType("Sent Messages", arrayOf("\\Sent")),
        )
        assertEquals(
            FolderType.TRASH,
            AngusMailEngine.classifyRemoteFolderType("Deleted Messages", null),
        )
        assertEquals(
            FolderType.SPAM,
            AngusMailEngine.classifyRemoteFolderType("垃圾邮件", null),
        )
        assertNull(
            AngusMailEngine.classifyRemoteFolderType("[Gmail]/All Mail", arrayOf("\\All")),
        )
        // 已有 Sent 时，第二个 Sent 降级为 CUSTOM 避免重复
        assertEquals(
            FolderType.CUSTOM,
            AngusMailEngine.classifyRemoteFolderType("已发送备份", arrayOf("\\Sent"), setOf(FolderType.SENT)),
        )
    }

    @Test
    fun `HtmlSanitizer preserves protocol-relative logo URLs`() {
        val eaHtml = """
            <div>
              <img src="//image.e.ea.com/lib/logo.png" alt="EA logo" width="120" />
              <img src="http://static.ubisoft.com/footer_club.png" alt="Footer_Club" />
            </div>
        """.trimIndent()

        val allowed = HtmlSanitizer.sanitize(eaHtml, blockRemoteImages = false)
        assertTrue(allowed.safeHtml.contains("https://image.e.ea.com/lib/logo.png"))
        assertTrue(allowed.safeHtml.contains("http://static.ubisoft.com/footer_club.png"))
    }

    @Test
    fun `HtmlTranslationHelper translates text nodes while preserving images and tables`() {
        val nasaHtml = """
            <table>
              <tr><td><img src="https://nasa.gov/artemis.jpg" alt="Artemis" /></td></tr>
              <tr><td><h1>A New Era</h1><p>Meet the Artemis II Crew.</p></td></tr>
            </table>
        """.trimIndent()

        val extracted = HtmlTranslationHelper.extractTranslatableNodes(nasaHtml)
        assertEquals(listOf("A New Era", "Meet the Artemis II Crew."), extracted.segments)

        val llmRaw = """
            SUBJECT: 新时代：阿耳忒弥斯二号
            [0] 新时代
            [1] 认识阿耳忒弥斯二号乘组。
        """.trimIndent()
        val (subject, map) = HtmlTranslationHelper.parseNumberedTranslations(llmRaw, "Fallback")
        assertEquals("新时代：阿耳忒弥斯二号", subject)

        val translatedHtml = HtmlTranslationHelper.applyTranslations(extracted, map)
        assertTrue(translatedHtml.contains("https://nasa.gov/artemis.jpg"))
        assertTrue(translatedHtml.contains("<table>"))
        assertTrue(translatedHtml.contains("新时代"))
        assertTrue(translatedHtml.contains("认识阿耳忒弥斯二号乘组。"))
    }

    @Test
    fun `ExchangeAndDavSyncEngine parses ICS calendar events and vCard contacts cleanly`() {
        assertEquals(
            "https://mail.corp.com/EWS/Exchange.asmx",
            ExchangeAndDavSyncEngine.normalizeEwsEndpoint("https://mail.corp.com/"),
        )

        val icsSample = """
            BEGIN:VCALENDAR
            VERSION:2.0
            BEGIN:VEVENT
            UID:evt-2026-001
            DTSTART:20261208T093000Z
            DTEND:20261208T103000Z
            SUMMARY:项目评审会
            LOCATION:3号会议室
            DESCRIPTION:讨论 PureMail 2.0 进度
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()
        val parsedEvents = ExchangeAndDavSyncEngine.parseIcsEvents(icsSample, "公司CalDAV")
        assertEquals(1, parsedEvents.size)
        assertEquals("项目评审会", parsedEvents.first().title)
        assertEquals("3号会议室", parsedEvents.first().location)
        assertEquals("evt-2026-001", parsedEvents.first().remoteUid)

        val vcardSample = """
            BEGIN:VCARD
            VERSION:3.0
            FN:李四
            EMAIL;TYPE=WORK:lisi@corp.com
            ORG:研发中心
            NOTE:后端负责人
            END:VCARD
        """.trimIndent()
        val parsedContacts = ExchangeAndDavSyncEngine.parseVCards(vcardSample)
        assertEquals(1, parsedContacts.size)
        assertEquals("李四", parsedContacts.first().name)
        assertEquals("lisi@corp.com", parsedContacts.first().email)
        assertTrue(parsedContacts.first().note.contains("研发中心"))
    }
}
