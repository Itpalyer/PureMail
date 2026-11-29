package com.puremail.app.ui.composer

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.puremail.core.designsystem.component.FloatingCircleButton
import com.puremail.core.designsystem.component.PureMailCard
import com.puremail.core.designsystem.component.PureMailCardDivider
import com.puremail.core.designsystem.theme.PureMailColors
import com.puremail.core.designsystem.theme.PureMailShapes
import com.puremail.core.model.MailAccount

private data class SenderOption(
    val accountId: Long,
    val label: String,
    val emailAddress: String,
)

/**
 * 写邮件页面（支持切换主账号及其多账户别名发件、联动“发件密送自己”设置项、回复预填）。
 */
@Composable
fun ComposeScreen(
    accounts: List<MailAccount>,
    defaultAccountId: Long?,
    bccSelfOnSend: Boolean,
    aiSmartNamingEnabled: Boolean,
    onSuggestSubject: suspend (body: String) -> Result<String>,
    onShowTip: (String) -> Unit,
    initialTo: String = "",
    initialSubject: String = "",
    onSaveDraft: (suspend (draftId: Long?, fromAccountId: Long, fromEmail: String, to: String, cc: String, subject: String, body: String) -> Long)? = null,
    onClose: () -> Unit,
    onSend: (fromAccountId: Long, fromEmailAddress: String, to: String, cc: String, subject: String, body: String, draftId: Long?) -> Unit,
    modifier: Modifier = Modifier,
) {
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
    var subjectText by remember(initialSubject) { mutableStateOf(initialSubject) }
    var bodyText by remember { mutableStateOf("") }
    var activeDraftId by remember { mutableStateOf<Long?>(null) }
    var draftSavedHint by remember { mutableStateOf(false) }

    // 1 秒防抖自动保存草稿至本地草稿箱（参照 Proton Mail）
    LaunchedEffect(selectedSender, toText, ccText, subjectText, bodyText) {
        val sender = selectedSender ?: return@LaunchedEffect
        val hasContent = toText.isNotBlank() || subjectText.isNotBlank() || bodyText.isNotBlank()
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
            bodyText,
        )
        draftSavedHint = true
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
                contentDescription = "关闭",
                onClick = onClose,
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "写邮件",
                    style = MaterialTheme.typography.titleLarge,
                    color = PureMailColors.TextPrimary,
                )
                if (draftSavedHint) {
                    Text(
                        text = "草稿已自动保存",
                        style = MaterialTheme.typography.labelSmall,
                        color = PureMailColors.TextTertiary,
                    )
                }
            }
            val canSend = toText.isNotBlank() && selectedSender != null
            Surface(
                modifier = Modifier
                    .clip(PureMailShapes.PillCorner)
                    .clickable(enabled = canSend) {
                        selectedSender?.let { sender ->
                            onSend(
                                sender.accountId,
                                sender.emailAddress,
                                toText.trim(),
                                ccText.trim(),
                                subjectText.trim(),
                                bodyText.trim(),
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
                        contentDescription = "发送",
                        tint = if (canSend) PureMailColors.OnPrimary else PureMailColors.TextTertiary,
                    )
                    Text(
                        text = "发送",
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
                            text = "发件人",
                            modifier = Modifier.width(64.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = PureMailColors.TextTertiary,
                        )
                        Text(
                            text = selectedSender?.let { "${it.emailAddress} (${it.label})" } ?: "未配置账号",
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium,
                            color = PureMailColors.TextPrimary,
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
                ComposeFieldRow(
                    label = "收件人",
                    value = toText,
                    placeholder = "输入收件人邮箱",
                    onValueChange = { toText = it },
                )
                PureMailCardDivider(modifier = Modifier.padding(horizontal = 16.dp))
                ComposeFieldRow(
                    label = "抄送",
                    value = ccText,
                    placeholder = "可选",
                    onValueChange = { ccText = it },
                )
                if (bccSelfOnSend || bccText.isNotEmpty()) {
                    PureMailCardDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    ComposeFieldRow(
                        label = "密送",
                        value = bccText,
                        placeholder = "已自动密送自己",
                        onValueChange = { bccText = it },
                    )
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
                            label = "主题",
                            value = subjectText,
                            placeholder = "输入邮件主题",
                            onValueChange = { subjectText = it },
                        )
                    }
                    if (aiSmartNamingEnabled) {
                        Surface(
                            modifier = Modifier
                                .clip(PureMailShapes.PillCorner)
                                .clickable(enabled = !isNamingSubject) {
                                    if (bodyText.isBlank()) {
                                        onShowTip("请先输入邮件正文，AI 将根据正文生成主题")
                                    } else {
                                        scope.launch {
                                            isNamingSubject = true
                                            onSuggestSubject(bodyText)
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
                                        contentDescription = "AI 智能命名",
                                        tint = PureMailColors.PrimaryBlue,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                                Text(
                                    text = "AI 命名",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PureMailColors.PrimaryBlue,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }

            PureMailCard {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp)
                        .padding(16.dp),
                ) {
                    if (bodyText.isEmpty()) {
                        Text(
                            text = "撰写邮件正文…",
                            style = MaterialTheme.typography.bodyLarge,
                            color = PureMailColors.TextTertiary,
                        )
                    }
                    BasicTextField(
                        value = bodyText,
                        onValueChange = { bodyText = it },
                        modifier = Modifier.fillMaxSize(),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = PureMailColors.TextPrimary),
                        cursorBrush = SolidColor(PureMailColors.PrimaryBlue),
                    )
                }
            }
        }
    }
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
