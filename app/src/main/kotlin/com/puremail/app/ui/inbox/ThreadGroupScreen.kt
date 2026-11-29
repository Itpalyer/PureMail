package com.puremail.app.ui.inbox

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.puremail.core.designsystem.component.FloatingCircleButton
import com.puremail.core.designsystem.component.LetterAvatar
import com.puremail.core.designsystem.component.PureMailCardDivider
import com.puremail.core.designsystem.theme.PureMailColors
import com.puremail.core.model.MailMessage
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * 聚合邮件展开列表页：
 * 点击收件箱中的聚合邮件项后进入此页，一排排展示组内所有邮件并可上下滑动，
 * 再点击具体邮件进入详情页（详情页支持左滑切下一封、右滑退出）。
 */
@Composable
fun ThreadGroupScreen(
    title: String,
    messages: List<MailMessage>,
    showAvatar: Boolean,
    previewLines: Int,
    onBack: () -> Unit,
    onMessageClick: (Long) -> Unit,
    onToggleStar: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(PureMailColors.CardSurface),
    ) {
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
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title.ifBlank { "聚合邮件" },
                    style = MaterialTheme.typography.titleLarge,
                    color = PureMailColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "共 ${messages.size} 封邮件",
                    style = MaterialTheme.typography.bodySmall,
                    color = PureMailColors.TextTertiary,
                )
            }
        }

        if (messages.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text("暂无邮件", color = PureMailColors.TextTertiary)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 28.dp),
            ) {
                itemsIndexed(
                    items = messages,
                    key = { _, msg -> msg.id },
                ) { index, message ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onMessageClick(message.id) }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        if (showAvatar) {
                            LetterAvatar(
                                name = message.senderName,
                                seedKey = message.senderEmail,
                                size = 44.dp,
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = message.senderName,
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = if (message.isRead) FontWeight.Medium else FontWeight.SemiBold,
                                    color = PureMailColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                val nowYear = Calendar.getInstance().get(Calendar.YEAR)
                                val msgYear = Calendar.getInstance().apply { timeInMillis = message.timestampMillis }.get(Calendar.YEAR)
                                val timePattern = if (msgYear != nowYear) "yyyy/MM/dd HH:mm" else "MM/dd HH:mm"
                                Text(
                                    text = SimpleDateFormat(timePattern, Locale.getDefault())
                                        .format(Date(message.timestampMillis)),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PureMailColors.TextTertiary,
                                )
                                if (!message.isRead) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .background(PureMailColors.PrimaryBlue, CircleShape),
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = message.subject,
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (message.isRead) FontWeight.Normal else FontWeight.Medium,
                                    color = PureMailColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (message.hasAttachments) {
                                    Icon(
                                        imageVector = Icons.Rounded.AttachFile,
                                        contentDescription = "含附件",
                                        tint = PureMailColors.TextTertiary,
                                        modifier = Modifier.size(15.dp),
                                    )
                                }
                                IconButton(
                                    onClick = { onToggleStar(message.id) },
                                    modifier = Modifier.size(24.dp),
                                ) {
                                    Icon(
                                        imageVector = if (message.isStarred) Icons.Rounded.Star else Icons.Outlined.StarOutline,
                                        contentDescription = "星标",
                                        tint = if (message.isStarred) Color(0xFFF5A623) else PureMailColors.TextTertiary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = message.preview,
                                style = MaterialTheme.typography.bodySmall,
                                color = PureMailColors.TextTertiary,
                                maxLines = previewLines,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (index < messages.lastIndex) {
                        PureMailCardDivider(
                            modifier = Modifier.padding(start = if (showAvatar) 74.dp else 20.dp, end = 16.dp),
                        )
                    }
                }
            }
        }
    }
}
