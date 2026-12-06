package com.puremail.app.ui.detail

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Forward
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.ReplyAll
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.puremail.app.data.ai.TranslatedEmail
import com.puremail.app.data.mock.MessageDetailExtra
import com.puremail.core.designsystem.component.FloatingCapsuleBar
import com.puremail.core.designsystem.component.FloatingCircleButton
import com.puremail.core.designsystem.component.LetterAvatar
import com.puremail.core.designsystem.component.PureMailCard
import com.puremail.core.designsystem.component.PureMailCardDivider
import com.puremail.core.designsystem.component.ThreadCountBadge
import com.puremail.core.designsystem.theme.PureMailColors
import com.puremail.core.designsystem.theme.tr
import com.puremail.core.model.DownloadState
import com.puremail.core.model.MailAttachment
import com.puremail.core.model.MailMessage
import kotlinx.coroutines.launch
import java.net.IDN
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * 邮件详情页：支持在线 DeepSeek AI 摘要/翻译、隐私图片拦截与删除二次确认。
 */
@Composable
fun MessageDetailScreen(
    message: MailMessage?,
    detailExtra: MessageDetailExtra?,
    attachments: List<MailAttachment>,
    downloadingAttachmentIds: Set<Long> = emptySet(),
    isInTrash: Boolean,
    isImageOriginTrusted: Boolean = false,
    aiSummaryEnabled: Boolean,
    aiTranslateEnabled: Boolean,
    aiTranslateTargetLanguage: String,
    onRequestAiSummary: suspend (subject: String, body: String) -> Result<String>,
    onRequestAiTranslate: suspend (subject: String, body: String, rawHtml: String?) -> Result<TranslatedEmail>,
    onBack: () -> Unit,
    onToggleStar: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
    onReply: (MailMessage) -> Unit,
    onDownloadAttachment: (Long) -> Unit,
    onTrustImageOrigin: (senderEmail: String) -> Unit = {},
    onResolveCidResource: ((contentId: String) -> Pair<java.io.File, String>?)? = null,
    modifier: Modifier = Modifier,
) {
    if (message == null || detailExtra == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(PureMailColors.CanvasBg),
            contentAlignment = Alignment.Center,
        ) {
            Text("邮件不存在或已被删除", color = PureMailColors.TextTertiary)
        }
        return
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val fullBodyText = remember(detailExtra) { detailExtra.bodyParagraphs.joinToString("\n\n") }

    var remoteImagesLoaded by remember(message.id, isImageOriginTrusted) {
        mutableStateOf(!detailExtra.hasBlockedRemoteImages || isImageOriginTrusted)
    }
    var darkReadingMode by remember(message.id, PureMailColors.IsDark) {
        mutableStateOf(PureMailColors.IsDark)
    }
    var expandRecipients by remember(message.id) { mutableStateOf(false) }
    var pendingExternalUrl by remember { mutableStateOf<String?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    var aiSummaryText by remember(message.id) { mutableStateOf(detailExtra.aiSummary) }
    var isSummarizing by remember(message.id) { mutableStateOf(false) }

    var translatedEmail by remember(message.id) { mutableStateOf<TranslatedEmail?>(null) }
    var showTranslatedInPlace by remember(message.id) { mutableStateOf(false) }
    var isTranslating by remember(message.id) { mutableStateOf(false) }
    var aiErrorText by remember(message.id) { mutableStateOf<String?>(null) }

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
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "返回",
                onClick = onBack,
            )
            Spacer(modifier = Modifier.weight(1f))
            FloatingCapsuleBar {
                if (isInTrash) {
                    IconButton(onClick = onRestore) {
                        Icon(
                            imageVector = Icons.Rounded.RestoreFromTrash,
                            contentDescription = "恢复至收件箱",
                            tint = PureMailColors.PrimaryBlue,
                        )
                    }
                }
                if (aiTranslateEnabled) {
                    IconButton(
                        enabled = !isTranslating,
                        onClick = {
                            if (translatedEmail != null) {
                                showTranslatedInPlace = !showTranslatedInPlace
                            } else {
                                scope.launch {
                                    isTranslating = true
                                    aiErrorText = null
                                    onRequestAiTranslate(message.subject, fullBodyText, detailExtra.bodyHtml)
                                        .onSuccess {
                                            translatedEmail = it
                                            showTranslatedInPlace = true
                                        }
                                        .onFailure { aiErrorText = it.message }
                                    isTranslating = false
                                }
                            }
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Translate,
                            contentDescription = if (showTranslatedInPlace) "切换回原文" else "原位翻译邮件",
                            tint = if (showTranslatedInPlace) PureMailColors.PrimaryBlue else PureMailColors.TextPrimary,
                        )
                    }
                }
                IconButton(onClick = { darkReadingMode = !darkReadingMode }) {
                    Icon(
                        imageVector = if (darkReadingMode) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                        contentDescription = if (darkReadingMode) "切换为浅色阅读" else "切换为深色护眼阅读",
                        tint = if (darkReadingMode) Color(0xFFF5A623) else PureMailColors.TextPrimary,
                    )
                }
                IconButton(onClick = onToggleStar) {
                    Icon(
                        imageVector = if (message.isStarred) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                        contentDescription = "星标",
                        tint = if (message.isStarred) Color(0xFFF5A623) else PureMailColors.TextPrimary,
                    )
                }
                IconButton(onClick = { showDeleteConfirm = true }) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = if (isInTrash) "彻底删除" else "移至已删除邮件",
                        tint = PureMailColors.TextPrimary,
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 主题与发件人卡片
            item {
                PureMailCard {
                    Column(modifier = Modifier.padding(18.dp)) {
                        val displayedSubject = if (showTranslatedInPlace && translatedEmail != null) {
                            translatedEmail!!.subject
                        } else {
                            message.subject
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = displayedSubject,
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.titleLarge,
                                color = PureMailColors.TextPrimary,
                            )
                            if (message.threadCount > 1) {
                                Spacer(modifier = Modifier.width(8.dp))
                                ThreadCountBadge(count = message.threadCount)
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            LetterAvatar(
                                name = message.senderName,
                                seedKey = message.senderEmail,
                                size = 40.dp,
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = message.senderName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = PureMailColors.TextPrimary,
                                )
                                Text(
                                    text = message.senderEmail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PureMailColors.TextTertiary,
                                )
                            }
                            val nowYear = Calendar.getInstance().get(Calendar.YEAR)
                            val msgYear = Calendar.getInstance().apply { timeInMillis = message.timestampMillis }.get(Calendar.YEAR)
                            val detailPattern = if (msgYear != nowYear) "yyyy/MM/dd HH:mm" else "MM/dd HH:mm"
                            Text(
                                text = SimpleDateFormat(detailPattern, Locale.getDefault())
                                    .format(Date(message.timestampMillis)),
                                style = MaterialTheme.typography.bodySmall,
                                color = PureMailColors.TextTertiary,
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "收件人：${detailExtra.toAddresses.joinToString(", ")}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PureMailColors.TextSecondary,
                                    maxLines = if (expandRecipients) Int.MAX_VALUE else 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (expandRecipients && detailExtra.ccAddresses.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "抄送：${detailExtra.ccAddresses.joinToString(", ")}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = PureMailColors.TextTertiary,
                                    )
                                }
                            }
                            if (detailExtra.toAddresses.size > 1 || detailExtra.ccAddresses.isNotEmpty()) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (expandRecipients) "收起" else "详情",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = PureMailColors.PrimaryBlue,
                                    modifier = Modifier.clickable { expandRecipients = !expandRecipients },
                                )
                            }
                        }
                    }
                }
            }

            // 在线 AI 摘要卡片
            if (aiSummaryEnabled) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = PureMailColors.PrimaryBlueSoft,
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = PureMailColors.PrimaryBlue,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "AI 邮件总结",
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = PureMailColors.PrimaryBlue,
                                )
                                if (isSummarizing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = PureMailColors.PrimaryBlue,
                                    )
                                } else {
                                    Text(
                                        text = "实时生成",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = PureMailColors.PrimaryBlue,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.clickable {
                                            scope.launch {
                                                isSummarizing = true
                                                aiErrorText = null
                                                onRequestAiSummary(message.subject, fullBodyText)
                                                    .onSuccess { aiSummaryText = it }
                                                    .onFailure { aiErrorText = it.message }
                                                isSummarizing = false
                                            }
                                        },
                                    )
                                }
                            }
                            if (!aiSummaryText.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = aiSummaryText.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PureMailColors.TextPrimary,
                                )
                            }
                        }
                    }
                }
            }

            // AI 错误提示条（如未配置 DeepSeek API Key）
            aiErrorText?.let { err ->
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFFFFF1F2),
                    ) {
                        Text(
                            text = err,
                            modifier = Modifier.padding(12.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFD92D20),
                        )
                    }
                }
            }

            // 翻译中提示条（不再生成单独的译文卡片，翻译完成后直接原位替换邮件主题与正文）
            if (isTranslating) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = PureMailColors.PrimaryBlueSoft,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = PureMailColors.PrimaryBlue,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "正在原位翻译为 $aiTranslateTargetLanguage…",
                                style = MaterialTheme.typography.bodySmall,
                                color = PureMailColors.PrimaryBlue,
                            )
                        }
                    }
                }
            }

            // 隐私防追踪图片拦截横幅（支持本次加载 + 始终加载同源发件人图像）
            if (!remoteImagesLoaded) {
                item {
                    val originDomain = message.senderEmail.substringAfter("@", "").ifBlank { message.senderEmail }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = PureMailColors.CardSurface,
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Outlined.Shield,
                                    contentDescription = null,
                                    tint = PureMailColors.PrimaryBlue,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "已拦截外部追踪图片以保护隐私",
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PureMailColors.TextSecondary,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "仅本次加载",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = PureMailColors.PrimaryBlue,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .clickable { remoteImagesLoaded = true }
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "以后都加载 @$originDomain 图像",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = PureMailColors.PrimaryBlue,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .clickable {
                                            onTrustImageOrigin(message.senderEmail)
                                            remoteImagesLoaded = true
                                        }
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }
            }

            // 正文卡片（支持原位替换译文 / 切换原文，以及 SafeHtmlWebView 安全渲染）
            item {
                val bodyCardBg = if (darkReadingMode) Color(0xFF16181D) else PureMailColors.CardSurface
                val bodyTextColor = if (darkReadingMode) Color(0xFFE6E8EC) else PureMailColors.TextPrimary
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = bodyCardBg,
                ) {
                    Column {
                        if (translatedEmail != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(PureMailColors.PrimaryBlueSoft.copy(alpha = 0.65f))
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Translate,
                                    contentDescription = null,
                                    tint = PureMailColors.PrimaryBlue,
                                    modifier = Modifier.size(15.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (showTranslatedInPlace) "已原位翻译为 $aiTranslateTargetLanguage" else "当前显示原文",
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PureMailColors.PrimaryBlue,
                                )
                                Text(
                                    text = if (showTranslatedInPlace) "查看原文" else "查看译文",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = PureMailColors.PrimaryBlue,
                                    modifier = Modifier.clickable { showTranslatedInPlace = !showTranslatedInPlace },
                                )
                            }
                        }

                        if (!detailExtra.isBodyLoaded) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.2.dp,
                                    color = PureMailColors.PrimaryBlue,
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = tr("正在加载邮件正文…", "Loading email body…"),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = PureMailColors.TextSecondary,
                                )
                            }
                        } else if (showTranslatedInPlace && translatedEmail != null) {
                            val translatedHtml = translatedEmail!!.translatedHtml
                            if (!translatedHtml.isNullOrBlank()) {
                                SafeHtmlWebView(
                                    rawHtml = translatedHtml,
                                    allowRemoteImages = remoteImagesLoaded,
                                    darkReadingMode = darkReadingMode,
                                    onResolveCidResource = onResolveCidResource,
                                    onExternalLinkClick = { url -> pendingExternalUrl = url },
                                    modifier = Modifier.padding(12.dp),
                                )
                            } else {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    translatedEmail!!.body
                                        .split(Regex("\\n\\s*\\n"))
                                        .filter { it.isNotBlank() }
                                        .ifEmpty { listOf(translatedEmail!!.body) }
                                        .forEach { paragraph ->
                                            Text(
                                                text = paragraph.trim(),
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = bodyTextColor,
                                            )
                                        }
                                }
                            }
                        } else if (!detailExtra.bodyHtml.isNullOrBlank()) {
                            SafeHtmlWebView(
                                rawHtml = detailExtra.bodyHtml,
                                allowRemoteImages = remoteImagesLoaded,
                                darkReadingMode = darkReadingMode,
                                onResolveCidResource = onResolveCidResource,
                                onExternalLinkClick = { url -> pendingExternalUrl = url },
                                modifier = Modifier.padding(12.dp),
                            )
                        } else {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                detailExtra.bodyParagraphs.forEach { paragraph ->
                                    Text(
                                        text = paragraph,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = bodyTextColor,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 附件卡片
            if (attachments.isNotEmpty()) {
                item {
                    PureMailCard {
                        Column(modifier = Modifier.padding(vertical = 8.dp)) {
                            Text(
                                text = "附件 (${attachments.size})",
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                                style = MaterialTheme.typography.labelMedium,
                                color = PureMailColors.TextTertiary,
                            )
                            attachments.forEachIndexed { idx, att ->
                                val isDownloading = att.id in downloadingAttachmentIds
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = !isDownloading) { onDownloadAttachment(att.id) }
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = att.fileName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = PureMailColors.TextPrimary,
                                        )
                                        Text(
                                            text = when {
                                                isDownloading -> "下载中…"
                                                att.downloadState == DownloadState.LOCAL -> "已缓存至本地，点击打开"
                                                else -> "点击下载"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (isDownloading) PureMailColors.PrimaryBlue else PureMailColors.TextTertiary,
                                        )
                                    }
                                    if (isDownloading) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            strokeWidth = 2.dp,
                                            color = PureMailColors.PrimaryBlue,
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.Download,
                                            contentDescription = "下载",
                                            tint = PureMailColors.PrimaryBlue,
                                        )
                                    }
                                }
                                if (idx < attachments.lastIndex) {
                                    PureMailCardDivider(modifier = Modifier.padding(horizontal = 16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        // 底部回复/转发栏
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = PureMailColors.CardSurface,
            shadowElevation = 8.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                DetailActionButton(Icons.AutoMirrored.Rounded.Reply, "回复") { onReply(message) }
                DetailActionButton(Icons.AutoMirrored.Rounded.ReplyAll, "全部回复") { onReply(message) }
                DetailActionButton(Icons.AutoMirrored.Rounded.Forward, "转发") { onReply(message) }
            }
        }
    }

    pendingExternalUrl?.let { rawUrl ->
        val safeHost = remember(rawUrl) {
            runCatching {
                val host = Uri.parse(rawUrl).host.orEmpty()
                if (host.isNotBlank()) IDN.toASCII(host) else rawUrl
            }.getOrDefault(rawUrl)
        }
        AlertDialog(
            onDismissRequest = { pendingExternalUrl = null },
            title = { Text("确认打开外部链接") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "目标域名：$safeHost",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = PureMailColors.TextPrimary,
                    )
                    Text(
                        text = rawUrl,
                        style = MaterialTheme.typography.bodySmall,
                        color = PureMailColors.TextSecondary,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingExternalUrl = null
                        runCatching {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(rawUrl)).apply {
                                addCategory(Intent.CATEGORY_BROWSABLE)
                                addFlags(Intent.FLAG_ACTIVITY_NEW_DOCUMENT)
                            }
                            context.startActivity(intent)
                        }
                    },
                ) {
                    Text("在浏览器中打开", color = PureMailColors.PrimaryBlue, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingExternalUrl = null }) {
                    Text("取消", color = PureMailColors.TextSecondary)
                }
            },
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(if (isInTrash) "确认彻底删除" else "确认删除邮件") },
            text = {
                Text(
                    if (isInTrash) {
                        "彻底删除后该邮件将无法恢复，确定继续吗？"
                    } else {
                        "确定将此邮件移至「已删除邮件」吗？"
                    },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                    },
                ) {
                    Text("确认删除", color = Color(0xFFD92D20), fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("取消", color = PureMailColors.TextSecondary)
                }
            },
        )
    }
}

@Composable
private fun DetailActionButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = PureMailColors.TextPrimary,
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = PureMailColors.TextSecondary,
        )
    }
}
