package com.puremail.core.designsystem.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.puremail.core.designsystem.component.DateSectionHeader
import com.puremail.core.designsystem.component.FilterFunnelButton
import com.puremail.core.designsystem.component.FilterPillChip
import com.puremail.core.designsystem.component.FloatingCapsuleBar
import com.puremail.core.designsystem.component.FloatingCircleButton
import com.puremail.core.designsystem.component.LetterAvatar
import com.puremail.core.designsystem.component.PureMailCardDivider
import com.puremail.core.designsystem.component.PureMailComposeFab
import com.puremail.core.designsystem.component.PureMailGroupedCard
import com.puremail.core.designsystem.component.ThreadCountBadge
import com.puremail.core.designsystem.theme.PureMailTheme

/**
 * PureMail Design System 视觉组件画廊（对标 5 张设计参考图）。
 */
@Composable
fun DesignSystemGalleryContent(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 顶部悬浮栏
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FloatingCircleButton(
                    icon = Icons.Rounded.Menu,
                    contentDescription = "菜单",
                    onClick = {},
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "收件箱",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "全部邮箱",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                FloatingCapsuleBar {
                    IconButton(onClick = {}) {
                        Icon(Icons.Rounded.Search, contentDescription = "搜索")
                    }
                    IconButton(onClick = {}) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "更多")
                    }
                }
            }

            // 快捷筛选胶囊行
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterPillChip(label = "未读", selected = true, onClick = {})
                FilterPillChip(label = "星标", selected = false, onClick = {})
                FilterPillChip(label = "附件", selected = false, onClick = {})
                Spacer(modifier = Modifier.weight(1f))
                FilterFunnelButton(hasActiveFilters = false, onClick = {})
            }

            DateSectionHeader(title = "今天")

            // 邮件分组卡片示例
            PureMailGroupedCard {
                SampleMessageRow(
                    sender = "网易邮箱账号安全",
                    subject = "新设备登录提醒",
                    preview = "系统检测到你的 163 邮箱在新设备上登录，请确认是否为本人操作…",
                    time = "21:22",
                    threadCount = 2,
                )
                PureMailCardDivider(modifier = Modifier.padding(start = 72.dp))
                SampleMessageRow(
                    sender = "Mail Agent 团队",
                    subject = "欢迎使用 PureMail",
                    preview = "支持 Thunderbird Windows 扫码一键同步与多账号极速聚合。",
                    time = "08:38",
                    threadCount = 1,
                )
            }
        }

        PureMailComposeFab(
            onClick = {},
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp),
        )
    }
}

@Composable
private fun SampleMessageRow(
    sender: String,
    subject: String,
    preview: String,
    time: String,
    threadCount: Int,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        LetterAvatar(name = sender, size = 42.dp)
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = sender,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = time,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = subject,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.width(8.dp))
                ThreadCountBadge(count = threadCount)
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = preview,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF5F6F8, widthDp = 390, heightDp = 760)
@Composable
fun DesignSystemGalleryPreview() {
    PureMailTheme {
        DesignSystemGalleryContent()
    }
}
