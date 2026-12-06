package com.puremail.app.ui.composer

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatClear
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.FormatUnderlined
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.puremail.app.data.mock.MailContact
import com.puremail.app.data.signature.MailSignature
import com.puremail.app.ui.settings.SignatureHtmlPreviewBox
import com.puremail.core.designsystem.component.FilterPillChip
import com.puremail.core.designsystem.component.FloatingCircleButton
import com.puremail.core.designsystem.component.PureMailCard
import com.puremail.core.designsystem.component.PureMailCardDivider
import com.puremail.core.designsystem.theme.PureMailColors
import com.puremail.core.designsystem.theme.PureMailShapes
import com.puremail.core.designsystem.theme.tr
import com.puremail.core.model.MailAccount
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import java.util.UUID

data class ComposeAttachmentDraft(
    val id: String = UUID.randomUUID().toString(),
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val localPath: String,
)

private data class SenderOption(
    val accountId: Long,
    val label: String,
    val emailAddress: String,
)

/**
 * 写邮件页面（全面升级版）：
 * - 支持多账号/别名发件、通讯录快捷选择与联想补全、抄送/密送折叠展开；
 * - 支持本地添加多个附件；
 * - 内置基础富文本格式工具栏（加粗、斜体、下划线、项目列表、文字颜色、实时预览）；
 * - 支持挂载默认/账号绑定签名（HTML 与纯文本双格式发出）与单封临时切换/关闭签名。
 */
@Composable
fun ComposeScreen(
    accounts: List<MailAccount>,
    contacts: List<MailContact> = emptyList(),
    signatures: List<MailSignature> = emptyList(),
    defaultSignatureId: String = "",
    signatureEnabled: Boolean = true,
    defaultAccountId: Long?,
    bccSelfOnSend: Boolean,
    aiSmartNamingEnabled: Boolean,
    onSuggestSubject: suspend (body: String) -> Result<String>,
    onShowTip: (String) -> Unit,
    initialTo: String = "",
    initialSubject: String = "",
    onSaveDraft: (suspend (draftId: Long?, fromAccountId: Long, fromEmail: String, to: String, cc: String, subject: String, body: String) -> Long)? = null,
    onClose: () -> Unit,
    onSend: (
        fromAccountId: Long,
        fromEmailAddress: String,
        to: String,
        cc: String,
        subject: String,
        bodyText: String,
        bodyHtml: String?,
        attachments: List<ComposeAttachmentDraft>,
        draftId: Long?,
    ) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isNamingSubject by remember { mutableStateOf(false) }

    val senderOptions = remember(accounts) {
        accounts.flatMap { acc ->
            if (acc.aliases.isNotEmpty()) {
                acc.aliases.map { alias ->
                    SenderOption(acc.id, "${acc.accountName} · ${alias.label}", alias.emailAddress)
                }
            } else {
                listOf(SenderOption(acc.id, acc.accountName, acc.emailAddress))
            }
        }
    }
    val defaultOption = senderOptions.firstOrNull { it.accountId == defaultAccountId } ?: senderOptions.firstOrNull()
    var selectedSender by remember(senderOptions) { mutableStateOf(defaultOption) }
    var accountMenuExpanded by remember { mutableStateOf(false) }

    var toText by remember(initialTo) { mutableStateOf(initialTo) }
    var ccText by remember { mutableStateOf("") }
    var bccText by remember(bccSelfOnSend, selectedSender) {
        mutableStateOf(if (bccSelfOnSend) selectedSender?.emailAddress.orEmpty() else "")
    }
    var showCcBcc by remember { mutableStateOf(bccSelfOnSend) }
    var subjectText by remember(initialSubject) { mutableStateOf(initialSubject) }
    var richDoc by remember { mutableStateOf(RichTextDocument()) }
    var bodyField by remember { mutableStateOf(TextFieldValue("")) }
    var activeStyle by remember { mutableStateOf(RichTextStyle()) }
    var colorMenuExpanded by remember { mutableStateOf(false) }

    var attachedFiles by remember { mutableStateOf<List<ComposeAttachmentDraft>>(emptyList()) }
    var showContactPicker by remember { mutableStateOf(false) }

    // 解析当前发件账号匹配的签名，并支持单封邮件切换或临时关闭
    val resolvedDefaultSig = remember(selectedSender, signatures, defaultSignatureId, signatureEnabled) {
        if (!signatureEnabled || signatures.isEmpty()) {
            null
        } else {
            val accId = selectedSender?.accountId
            signatures.firstOrNull { it.boundAccountId == accId }
                ?: signatures.firstOrNull { it.id == defaultSignatureId }
                ?: signatures.firstOrNull { it.boundAccountId == null }
                ?: signatures.firstOrNull()
        }
    }
    var activeSignature by remember(resolvedDefaultSig) { mutableStateOf(resolvedDefaultSig) }
    var sigPickerExpanded by remember { mutableStateOf(false) }

    var activeDraftId by remember { mutableStateOf<Long?>(null) }
    var draftSavedHint by remember { mutableStateOf(false) }

    val attachLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            val added = uris.mapNotNull { copyUriToComposeCache(context, it) }
            if (added.isNotEmpty()) {
                attachedFiles = attachedFiles + added
                onShowTip("已添加 ${added.size} 个附件")
            }
        }
    }

    // 1 秒防抖自动保存草稿
    LaunchedEffect(selectedSender, toText, ccText, subjectText, bodyField.text) {
        val sender = selectedSender ?: return@LaunchedEffect
        val hasContent = toText.isNotBlank() || subjectText.isNotBlank() || bodyField.text.isNotBlank()
        if (!hasContent || onSaveDraft == null) return@LaunchedEffect
        draftSavedHint = false
        delay(1000L)
        activeDraftId = onSaveDraft(
            activeDraftId,
            sender.accountId,
            sender.emailAddress,
            toText.trim(),
            ccText.trim(),
            subjectText.trim(),
            ComposeRichTextEngine.compileToEmailBody(richDoc, null).first,
        )
        draftSavedHint = true
    }

    val contactSuggestions = remember(toText, contacts) {
        val token = toText.substringAfterLast(",").substringAfterLast(";").trim().lowercase()
        if (token.isEmpty()) {
            emptyList()
        } else {
            contacts.filter {
                it.name.lowercase().contains(token) || it.email.lowercase().contains(token)
            }.take(5)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(PureMailColors.CanvasBg),
    ) {
        // 顶部栏
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FloatingCircleButton(
                icon = Icons.Rounded.Close,
                contentDescription = tr("关闭", "Close"),
                onClick = onClose,
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tr("写邮件", "Compose"),
                    style = MaterialTheme.typography.titleLarge,
                    color = PureMailColors.TextPrimary,
                )
                if (draftSavedHint) {
                    Text(
                        text = tr("草稿已自动保存", "Draft saved"),
                        style = MaterialTheme.typography.labelSmall,
                        color = PureMailColors.TextTertiary,
                    )
                }
            }
            IconButton(onClick = { attachLauncher.launch(arrayOf("*/*")) }) {
                Icon(
                    imageVector = Icons.Outlined.AttachFile,
                    contentDescription = tr("添加附件", "Attach"),
                    tint = PureMailColors.TextPrimary,
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            val canSend = toText.isNotBlank() && selectedSender != null
            Surface(
                modifier = Modifier
                    .clip(PureMailShapes.PillCorner)
                    .clickable(enabled = canSend) {
                        selectedSender?.let { sender ->
                            val (finalText, finalHtml) = ComposeRichTextEngine.compileToEmailBody(
                                doc = richDoc,
                                signature = activeSignature,
                            )
                            onSend(
                                sender.accountId,
                                sender.emailAddress,
                                toText.trim(),
                                ccText.trim(),
                                subjectText.trim(),
                                finalText,
                                finalHtml,
                                attachedFiles,
                                activeDraftId,
                            )
                        }
                    },
                shape = PureMailShapes.PillCorner,
                color = if (canSend) PureMailColors.PrimaryBlue else PureMailColors.ChipUnselectedBg,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = tr("发送", "Send"),
                        tint = if (canSend) PureMailColors.OnPrimary else PureMailColors.TextTertiary,
                    )
                    Text(
                        text = tr("发送", "Send"),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (canSend) PureMailColors.OnPrimary else PureMailColors.TextTertiary,
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PureMailCard {
                // 发件账号选择
                Box {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { accountMenuExpanded = true }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = tr("发件人", "From"),
                            modifier = Modifier.width(64.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = PureMailColors.TextTertiary,
                        )
                        Text(
                            text = selectedSender?.let { "${it.emailAddress} (${it.label})" } ?: "未配置账号",
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium,
                            color = PureMailColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Icon(
                            imageVector = Icons.Rounded.ArrowDropDown,
                            contentDescription = null,
                            tint = PureMailColors.TextTertiary,
                        )
                    }
                    DropdownMenu(
                        expanded = accountMenuExpanded,
                        onDismissRequest = { accountMenuExpanded = false },
                    ) {
                        senderOptions.forEach { option ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(option.emailAddress, style = MaterialTheme.typography.bodyMedium)
                                        Text(option.label, style = MaterialTheme.typography.bodySmall, color = PureMailColors.TextTertiary)
                                    }
                                },
                                onClick = {
                                    selectedSender = option
                                    accountMenuExpanded = false
                                },
                            )
                        }
                    }
                }
                PureMailCardDivider(modifier = Modifier.padding(horizontal = 16.dp))

                // 收件人 + 通讯录选择 + 抄送展开开关
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        ComposeFieldRow(
                            label = tr("收件人", "To"),
                            value = toText,
                            placeholder = tr("输入收件人邮箱", "Enter recipient email"),
                            onValueChange = { toText = it },
                        )
                    }
                    if (contacts.isNotEmpty()) {
                        IconButton(onClick = { showContactPicker = true }) {
                            Icon(
                                imageVector = Icons.Outlined.Contacts,
                                contentDescription = tr("通讯录", "Contacts"),
                                tint = PureMailColors.PrimaryBlue,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    IconButton(onClick = { showCcBcc = !showCcBcc }) {
                        Icon(
                            imageVector = if (showCcBcc) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = "展开抄送/密送",
                            tint = PureMailColors.TextTertiary,
                        )
                    }
                }

                // 收件人快速联想胶囊
                AnimatedVisibility(visible = contactSuggestions.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        contactSuggestions.forEach { c ->
                            FilterPillChip(
                                label = "${c.name} <${c.email}>",
                                selected = false,
                                onClick = {
                                    val prefix = if (toText.contains(",")) {
                                        toText.substringBeforeLast(",") + ", "
                                    } else {
                                        ""
                                    }
                                    toText = "$prefix${c.email}, "
                                },
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = showCcBcc) {
                    Column {
                        PureMailCardDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        ComposeFieldRow(
                            label = tr("抄送", "CC"),
                            value = ccText,
                            placeholder = "可选，多个邮箱用逗号分隔",
                            onValueChange = { ccText = it },
                        )
                        PureMailCardDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        ComposeFieldRow(
                            label = tr("密送", "BCC"),
                            value = bccText,
                            placeholder = if (bccSelfOnSend) "已自动密送自己" else "可选",
                            onValueChange = { bccText = it },
                        )
                    }
                }

                PureMailCardDivider(modifier = Modifier.padding(horizontal = 16.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        ComposeFieldRow(
                            label = tr("主题", "Subject"),
                            value = subjectText,
                            placeholder = tr("输入邮件主题", "Enter email subject"),
                            onValueChange = { subjectText = it },
                        )
                    }
                    if (aiSmartNamingEnabled) {
                        Surface(
                            modifier = Modifier
                                .clip(PureMailShapes.PillCorner)
                                .clickable(enabled = !isNamingSubject) {
                                    val plain = richDoc.text.trim()
                                    if (plain.isBlank()) {
                                        onShowTip("请先输入邮件正文，AI 将根据正文生成主题")
                                    } else {
                                        scope.launch {
                                            isNamingSubject = true
                                            onSuggestSubject(plain)
                                                .onSuccess { generated -> subjectText = generated }
                                                .onFailure { err -> onShowTip(err.message ?: "AI 命名失败") }
                                            isNamingSubject = false
                                        }
                                    }
                                },
                            shape = PureMailShapes.PillCorner,
                            color = PureMailColors.PrimaryBlueSoft,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                if (isNamingSubject) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(13.dp),
                                        strokeWidth = 1.8.dp,
                                        color = PureMailColors.PrimaryBlue,
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = tr("AI 命名", "AI Subject"),
                                        tint = PureMailColors.PrimaryBlue,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                                Text(
                                    text = tr("AI 命名", "AI Subject"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PureMailColors.PrimaryBlue,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }

            // 已添加附件展示区
            if (attachedFiles.isNotEmpty()) {
                PureMailCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "已添加附件 (${attachedFiles.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = PureMailColors.TextSecondary,
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            attachedFiles.forEach { draft ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = PureMailColors.ChipUnselectedBg,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(Icons.Outlined.AttachFile, contentDescription = null, modifier = Modifier.size(15.dp), tint = PureMailColors.PrimaryBlue)
                                        Text(
                                            text = "${draft.fileName} (${formatBytes(draft.sizeBytes)})",
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "移除附件",
                                            tint = PureMailColors.TextTertiary,
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clickable {
                                                    attachedFiles = attachedFiles.filterNot { it.id == draft.id }
                                                },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 富文本所见即所得编辑器卡片（WYSIWYG：绝不显示任何 HTML 代码标签）
            PureMailCard {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // 富文本格式工具栏（支持点击高亮激活态 & 选区即时着色/加粗/斜体/下划线）
                    fun applyOrToggleStyle(transform: (RichTextStyle) -> RichTextStyle) {
                        if (!bodyField.selection.collapsed) {
                            richDoc = ComposeRichTextEngine.toggleSelectionStyle(
                                doc = richDoc,
                                selStart = bodyField.selection.min,
                                selEnd = bodyField.selection.max,
                                transform = transform,
                            )
                            activeStyle = ComposeRichTextEngine.styleAt(
                                doc = richDoc,
                                selStart = bodyField.selection.min,
                                selEnd = bodyField.selection.max,
                            )
                        } else {
                            activeStyle = transform(activeStyle)
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        FormatToolbarToggleIcon(
                            icon = Icons.Rounded.FormatBold,
                            contentDescription = "加粗",
                            active = activeStyle.bold,
                            onClick = { applyOrToggleStyle { it.copy(bold = !it.bold) } },
                        )
                        FormatToolbarToggleIcon(
                            icon = Icons.Rounded.FormatItalic,
                            contentDescription = "斜体",
                            active = activeStyle.italic,
                            onClick = { applyOrToggleStyle { it.copy(italic = !it.italic) } },
                        )
                        FormatToolbarToggleIcon(
                            icon = Icons.Rounded.FormatUnderlined,
                            contentDescription = "下划线",
                            active = activeStyle.underline,
                            onClick = { applyOrToggleStyle { it.copy(underline = !it.underline) } },
                        )
                        IconButton(
                            onClick = {
                                val nextField = insertBulletLine(bodyField)
                                richDoc = ComposeRichTextEngine.applyEdit(richDoc, nextField.text, RichTextStyle())
                                bodyField = nextField
                            },
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.FormatListBulleted,
                                contentDescription = "项目符号",
                                tint = PureMailColors.TextPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Box {
                            val activeColor = activeStyle.colorHex?.let {
                                runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull()
                            } ?: PureMailColors.PrimaryBlue
                            FormatToolbarToggleIcon(
                                icon = Icons.Rounded.Palette,
                                contentDescription = "文字颜色",
                                active = !activeStyle.colorHex.isNullOrBlank(),
                                activeTint = activeColor,
                                onClick = { colorMenuExpanded = true },
                            )
                            DropdownMenu(
                                expanded = colorMenuExpanded,
                                onDismissRequest = { colorMenuExpanded = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text("恢复默认颜色") },
                                    onClick = {
                                        applyOrToggleStyle { it.copy(colorHex = null) }
                                        colorMenuExpanded = false
                                    },
                                )
                                listOf(
                                    "商务蓝" to "#1677FF",
                                    "警示红" to "#D92D20",
                                    "生态绿" to "#1E8E5A",
                                    "深炭黑" to "#1A1C1E",
                                    "优雅灰" to "#5F6368",
                                ).forEach { (label, hex) ->
                                    DropdownMenuItem(
                                        text = {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(12.dp)
                                                        .background(Color(android.graphics.Color.parseColor(hex)), CircleShape),
                                                )
                                                Text(label)
                                            }
                                        },
                                        onClick = {
                                            applyOrToggleStyle { it.copy(colorHex = hex) }
                                            colorMenuExpanded = false
                                        },
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = {
                                if (!bodyField.selection.collapsed) {
                                    richDoc = ComposeRichTextEngine.toggleSelectionStyle(
                                        doc = richDoc,
                                        selStart = bodyField.selection.min,
                                        selEnd = bodyField.selection.max,
                                        transform = { RichTextStyle() },
                                    )
                                }
                                activeStyle = RichTextStyle()
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FormatClear,
                                contentDescription = "清除格式",
                                tint = PureMailColors.TextSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    PureMailCardDivider(modifier = Modifier.padding(horizontal = 12.dp))

                    val visualTransformation = remember(richDoc) {
                        VisualTransformation {
                            TransformedText(
                                text = ComposeRichTextEngine.toAnnotatedString(richDoc),
                                offsetMapping = OffsetMapping.Identity,
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(250.dp)
                            .padding(16.dp),
                    ) {
                        if (bodyField.text.isEmpty()) {
                            Text(
                                text = tr("撰写邮件正文…", "Write your email…"),
                                style = MaterialTheme.typography.bodyLarge,
                                color = PureMailColors.TextTertiary,
                            )
                        }
                        BasicTextField(
                            value = bodyField,
                            onValueChange = { incoming ->
                                val textChanged = incoming.text != bodyField.text
                                if (textChanged) {
                                    richDoc = ComposeRichTextEngine.applyEdit(
                                        doc = richDoc,
                                        newText = incoming.text,
                                        activeStyle = activeStyle,
                                    )
                                    bodyField = incoming
                                } else {
                                    bodyField = incoming
                                    activeStyle = ComposeRichTextEngine.styleAt(
                                        doc = richDoc,
                                        selStart = incoming.selection.min,
                                        selEnd = incoming.selection.max,
                                    )
                                }
                            },
                            visualTransformation = visualTransformation,
                            modifier = Modifier.fillMaxSize(),
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = PureMailColors.TextPrimary),
                            cursorBrush = SolidColor(PureMailColors.PrimaryBlue),
                        )
                    }
                }
            }

            // 邮件签名预览与单封快速切换卡
            if (signatures.isNotEmpty() || activeSignature != null) {
                PureMailCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = tr("邮件签名", "Email Signatures"),
                                style = MaterialTheme.typography.labelLarge,
                                color = PureMailColors.TextSecondary,
                                modifier = Modifier.weight(1f),
                            )
                            Box {
                                Surface(
                                    modifier = Modifier
                                        .clip(PureMailShapes.PillCorner)
                                        .clickable { sigPickerExpanded = true },
                                    shape = PureMailShapes.PillCorner,
                                    color = PureMailColors.ChipUnselectedBg,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = activeSignature?.name ?: tr("不使用签名", "No Signature"),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = PureMailColors.TextPrimary,
                                        )
                                        Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, modifier = Modifier.size(16.dp))
                                    }
                                }
                                DropdownMenu(
                                    expanded = sigPickerExpanded,
                                    onDismissRequest = { sigPickerExpanded = false },
                                ) {
                                    DropdownMenuItem(
                                        text = { Text(tr("不使用签名", "No Signature")) },
                                        onClick = {
                                            activeSignature = null
                                            sigPickerExpanded = false
                                        },
                                    )
                                    signatures.forEach { sig ->
                                        DropdownMenuItem(
                                            text = { Text(sig.name) },
                                            onClick = {
                                                activeSignature = sig
                                                sigPickerExpanded = false
                                            },
                                        )
                                    }
                                }
                            }
                        }
                        val sig = activeSignature
                        if (sig != null) {
                            if (sig.isHtml && sig.htmlContent.isNotBlank()) {
                                SignatureHtmlPreviewBox(html = sig.htmlContent)
                            } else {
                                Text(
                                    text = sig.resolvedPlainText(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PureMailColors.TextSecondary,
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showContactPicker) {
        ContactPickerDialog(
            contacts = contacts,
            onDismiss = { showContactPicker = false },
            onConfirm = { pickedEmails ->
                val existing = toText.split(",", ";").map { it.trim() }.filter { it.isNotEmpty() }
                val merged = (existing + pickedEmails).distinct()
                toText = merged.joinToString(", ")
                showContactPicker = false
            },
        )
    }
}

@Composable
private fun ContactPickerDialog(
    contacts: List<MailContact>,
    onDismiss: () -> Unit,
    onConfirm: (List<String>) -> Unit,
) {
    var selectedEmails by remember { mutableStateOf<Set<String>>(emptySet()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("从通讯录选择收件人") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                contacts.forEach { c ->
                    val checked = c.email in selectedEmails
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selectedEmails = if (checked) selectedEmails - c.email else selectedEmails + c.email
                            }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { isChecked ->
                                selectedEmails = if (isChecked) selectedEmails + c.email else selectedEmails - c.email
                            },
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(c.name, style = MaterialTheme.typography.bodyMedium)
                            Text(c.email, style = MaterialTheme.typography.bodySmall, color = PureMailColors.TextTertiary)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(selectedEmails.toList()) }) {
                Text(tr("确认", "Confirm"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(tr("取消", "Cancel"))
            }
        },
    )
}

@Composable
private fun ComposeFieldRow(
    label: String,
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            modifier = Modifier.width(64.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = PureMailColors.TextTertiary,
        )
        Box(modifier = Modifier.weight(1f)) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodyMedium,
                    color = PureMailColors.TextTertiary.copy(alpha = 0.7f),
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = PureMailColors.TextPrimary),
                cursorBrush = SolidColor(PureMailColors.PrimaryBlue),
            )
        }
    }
}

@Composable
private fun FormatToolbarToggleIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    active: Boolean,
    activeTint: Color = PureMailColors.PrimaryBlue,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = if (active) PureMailColors.PrimaryBlueSoft else Color.Transparent,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (active) activeTint else PureMailColors.TextPrimary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

private fun insertBulletLine(field: TextFieldValue): TextFieldValue {
    val text = field.text
    val pos = field.selection.start.coerceIn(0, text.length)
    val prefix = if (pos == 0 || text[pos - 1] == '\n') "• " else "\n• "
    val nextText = text.substring(0, pos) + prefix + text.substring(pos)
    val cursor = pos + prefix.length
    return TextFieldValue(nextText, TextRange(cursor, cursor))
}

private fun copyUriToComposeCache(context: Context, uri: Uri): ComposeAttachmentDraft? {
    return runCatching {
        var displayName = "attachment"
        var size = 0L
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) displayName = cursor.getString(nameIdx) ?: displayName
                if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
            }
        }
        val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
        val dir = File(context.filesDir, "compose_attachments").apply { mkdirs() }
        val safeName = displayName.replace(Regex("[^a-zA-Z0-9._\\-\\u4e00-\\u9fa5]"), "_")
        val dest = File(dir, "${System.currentTimeMillis()}_$safeName")
        context.contentResolver.openInputStream(uri)?.use { input ->
            dest.outputStream().use { output -> input.copyTo(output) }
        } ?: return null
        ComposeAttachmentDraft(
            fileName = displayName,
            mimeType = mime,
            sizeBytes = if (size > 0L) size else dest.length(),
            localPath = dest.absolutePath,
        )
    }.getOrNull()
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "${bytes}B"
    if (bytes < 1024L * 1024L) return "${bytes / 1024L}KB"
    return String.format(Locale.US, "%.1fMB", bytes / (1024.0 * 1024.0))
}
