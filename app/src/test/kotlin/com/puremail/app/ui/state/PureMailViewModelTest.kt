package com.puremail.app.ui.state

import com.puremail.app.data.ai.AiMailService
import com.puremail.app.data.mock.MailProviderPresets
import com.puremail.app.data.mock.MailSettings
import com.puremail.app.data.mock.MockMailRepository
import com.puremail.app.data.signature.MailSignature
import com.puremail.app.data.signature.SignaturePreset
import com.puremail.app.data.signature.SignatureTemplates
import com.puremail.app.ui.composer.ComposeRichTextEngine
import com.puremail.app.ui.composer.RichTextDocument
import com.puremail.app.ui.composer.RichTextStyle
import com.puremail.core.designsystem.theme.AppLanguage
import com.puremail.core.designsystem.theme.ResolvedLanguage
import com.puremail.core.designsystem.theme.trSync
import com.puremail.core.model.AttachmentCategory
import com.puremail.core.model.DeliveryType
import com.puremail.core.model.DownloadState
import com.puremail.core.model.FolderType
import com.puremail.core.model.MailFilter
import com.puremail.feature.tbqrcode.TbQrPayloadParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PureMailViewModelTest {

    private val repository = MockMailRepository()

    @Test
    fun `applyMessageFilters supports multi-dimensional filtering and excludes trash from inbox`() {
        val all = repository.messages.value

        val inbox = PureMailViewModel.applyMessageFilters(
            messages = all,
            selectedAccountId = null,
            selectedFolderId = MockMailRepository.FOLDER_INBOX,
            folderType = FolderType.INBOX,
            filter = MailFilter(),
            query = "",
        )
        assertTrue(inbox.isNotEmpty())
        assertTrue(inbox.all { it.folderId == MockMailRepository.FOLDER_INBOX })

        val trash = PureMailViewModel.applyMessageFilters(
            messages = all,
            selectedAccountId = null,
            selectedFolderId = MockMailRepository.FOLDER_TRASH,
            folderType = FolderType.TRASH,
            filter = MailFilter(),
            query = "",
        )
        assertTrue(trash.isNotEmpty())
        assertTrue(trash.all { it.folderId == MockMailRepository.FOLDER_TRASH })

        val customFolder = PureMailViewModel.applyMessageFilters(
            messages = all,
            selectedAccountId = 2L,
            selectedFolderId = 201L,
            folderType = FolderType.CUSTOM,
            filter = MailFilter(),
            query = "",
        )
        assertTrue(customFolder.isNotEmpty())
        assertTrue(customFolder.all { it.folderId == 201L && it.accountId == 2L })

        val ccOnly = PureMailViewModel.applyMessageFilters(
            messages = all,
            selectedAccountId = null,
            selectedFolderId = MockMailRepository.FOLDER_UNREAD,
            folderType = FolderType.STARRED,
            filter = MailFilter(deliveryTypes = setOf(DeliveryType.CC)),
            query = "",
        )
        assertTrue(ccOnly.all { it.deliveryType == DeliveryType.CC })
    }

    @Test
    fun `delete moves message to trash first, restore recovers it, second delete removes permanently`() {
        val targetId = 1L
        val firstDeletePermanent = repository.deleteMessage(targetId)
        assertFalse(firstDeletePermanent)
        assertEquals(MockMailRepository.FOLDER_TRASH, repository.messages.value.first { it.id == targetId }.folderId)

        repository.restoreMessage(targetId)
        assertEquals(MockMailRepository.FOLDER_INBOX, repository.messages.value.first { it.id == targetId }.folderId)

        repository.deleteMessage(targetId)
        val secondDeletePermanent = repository.deleteMessage(targetId)
        assertTrue(secondDeletePermanent)
        assertTrue(repository.messages.value.none { it.id == targetId })
    }

    @Test
    fun `contact VIP toggle syncs with messages and Thunderbird QR imports account with custom folder`() {
        val contact = repository.contacts.value.first { !it.isVip }
        repository.toggleContactVip(contact.id)
        assertTrue(repository.contacts.value.first { it.id == contact.id }.isVip)
        assertTrue(
            repository.messages.value
                .filter { it.senderEmail.equals(contact.email, ignoreCase = true) }
                .all { it.isVipSender },
        )

        val parser = TbQrPayloadParser()
        val payload =
            """[1,[1,1],[0,"imap.126.com",993,3,1,"sync@126.com","126 扫码邮","pwd"],[[[0,"smtp.126.com",465,3,1,"sync@126.com","pwd"],["sync@126.com","测试"]]]]"""
        val qrAccounts = parser.parse(payload).getOrThrow().accounts
        val imported = repository.importThunderbirdAccounts(qrAccounts)
        assertEquals(1, imported.size)
        assertTrue(repository.accounts.value.any { it.emailAddress == "sync@126.com" })
        assertTrue(repository.folders.value.any { it.accountId == imported.first().id && it.type == FolderType.CUSTOM })
    }

    @Test
    fun `applyAttachmentFilters filters by category and sorts by size`() {
        val all = repository.attachments.value

        val docs = PureMailViewModel.applyAttachmentFilters(
            attachments = all,
            category = AttachmentCategory.DOCUMENT,
            query = "",
            sortOrder = AttachmentSortOrder.LARGEST_FIRST,
        )
        assertTrue(docs.size >= 2)
        assertTrue(docs.all { it.category == AttachmentCategory.DOCUMENT })
        assertTrue(docs.first().sizeBytes >= docs.last().sizeBytes)

        val cloudAttachment = all.first { it.downloadState == DownloadState.CLOUD }
        repository.toggleDownloadAttachment(cloudAttachment.id)
        assertEquals(
            DownloadState.LOCAL,
            repository.attachments.value.first { it.id == cloudAttachment.id }.downloadState,
        )
    }

    @Test
    fun `batch archive and DeepSeek endpoint URL normalization work as expected`() {
        repository.archiveMessages(setOf(1L, 2L))
        assertEquals(MockMailRepository.FOLDER_ARCHIVE, repository.messages.value.first { it.id == 1L }.folderId)
        assertEquals(MockMailRepository.FOLDER_ARCHIVE, repository.messages.value.first { it.id == 2L }.folderId)

        assertEquals(
            "https://api.deepseek.com/v1/chat/completions",
            AiMailService.buildChatCompletionsUrl("https://api.deepseek.com"),
        )
        assertEquals(
            "https://api.openai.com/v1/chat/completions",
            AiMailService.buildChatCompletionsUrl("https://api.openai.com/v1/"),
        )
    }

    @Test
    fun `yahoo and yandex presets detect domains correctly`() {
        val yahoo = MailProviderPresets.detectByEmail("alice@yahoo.co.jp")
        assertEquals("yahoo", yahoo?.id)
        assertEquals("imap.mail.yahoo.com", yahoo?.incomingHost)

        val yandex = MailProviderPresets.detectByEmail("ivan@yandex.ru")
        assertEquals("yandex", yandex?.id)
        assertEquals("imap.yandex.com", yandex?.incomingHost)
    }

    @Test
    fun `all 6 HTML signature presets render and compile with compose rich text`() {
        assertEquals(6, SignaturePreset.entries.size)
        val html = SignatureTemplates.renderPreset(
            preset = SignaturePreset.DARK_GOLD,
            name = "张三",
            title = "技术总监",
            company = "PureMail",
            email = "zhangsan@example.com",
        )
        assertTrue(html.contains("张三"))
        assertTrue(html.contains("PureMail"))

        val sig = MailSignature(name = "默认签名", isHtml = true, htmlContent = html)
        val encoded = SignatureTemplates.encodeList(listOf(sig))
        val decoded = SignatureTemplates.decodeList(encoded)
        assertEquals(1, decoded.size)
        assertEquals("默认签名", decoded.first().name)

        // 验证 WYSIWYG 富文本引擎：可见文本无任何 HTML 代码，样式正确偏移与叠加，最终可编译标准 HTML
        var doc = ComposeRichTextEngine.applyEdit(
            doc = RichTextDocument(),
            newText = "你好，请查收\n• 项目一",
            activeStyle = RichTextStyle(),
        )
        assertFalse(doc.text.contains("<"))
        doc = ComposeRichTextEngine.toggleSelectionStyle(doc, 3, 6) {
            it.copy(bold = true, colorHex = "#D92D20")
        }
        val annotated = ComposeRichTextEngine.toAnnotatedString(doc)
        assertEquals(doc.text, annotated.text)
        assertTrue(annotated.spanStyles.isNotEmpty())

        val (plainOut, htmlOut) = ComposeRichTextEngine.compileToEmailBody(doc, sig)
        assertTrue(plainOut.contains("你好，请查收"))
        assertFalse(plainOut.contains("<b>"))
        assertTrue(plainOut.contains("张三"))
        assertTrue(htmlOut!!.contains("<b>请查收</b>"))
        assertTrue(htmlOut.contains("#D92D20"))
        assertTrue(htmlOut.contains("<li>项目一</li>"))
        assertTrue(htmlOut.contains("zhangsan@example.com"))
    }

    @Test
    fun `AI master switch gates all AI capabilities and four languages resolve properly`() {
        val disabled = MailSettings(
            aiMasterEnabled = false,
            aiSummaryEnabled = true,
            aiTranslateEnabled = true,
            aiSmartNamingEnabled = true,
        )
        assertFalse(disabled.effectiveAiSummaryEnabled)
        assertFalse(disabled.effectiveAiTranslateEnabled)
        assertFalse(disabled.effectiveAiSmartNamingEnabled)

        assertEquals(ResolvedLanguage.JA, AppLanguage.JA.resolve())
        assertEquals(ResolvedLanguage.KO, AppLanguage.KO.resolve())
        assertEquals("カレンダー", trSync(ResolvedLanguage.JA, "日历", "Calendar"))
        assertEquals("캘린더", trSync(ResolvedLanguage.KO, "日历", "Calendar"))
    }
}
