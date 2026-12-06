package com.puremail.app.ui.inbox

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Drafts
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.MarkEmailUnread
import androidx.compose.material.icons.outlined.ReportGmailerrorred
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.puremail.core.designsystem.component.PureMailCard
import com.puremail.core.designsystem.component.PureMailCardDivider
import com.puremail.core.designsystem.component.PureMailGroupedCard
import com.puremail.core.designsystem.theme.LocalAppLanguage
import com.puremail.core.designsystem.theme.LocalIsEnglish
import com.puremail.core.designsystem.theme.PureMailColors
import com.puremail.core.designsystem.theme.PureMailShapes
import com.puremail.core.designsystem.theme.ResolvedLanguage
import com.puremail.core.designsystem.theme.tr
import com.puremail.core.designsystem.theme.trSync
import com.puremail.core.model.FolderType
import com.puremail.core.model.MailAccount
import com.puremail.core.model.MailFolder

/**
 * 双栏侧边抽屉（对标参考图 1 并补齐标准/已删除邮件及各邮箱自建文件夹）：
 * 左侧固定 68dp 账号竖栏 + 底部快捷入口（联系人、附件中心、设置）；
 * 右侧可滚动展示：常用文件夹、系统标准文件夹（含已删除邮件）、各邮箱自建文件夹。
 */
@Composable
fun DualPaneDrawerContent(
    accounts: List<MailAccount>,
    selectedAccountId: Long?,
    quickFolders: List<MailFolder>,
    systemFolders: List<MailFolder>,
    customFolders: List<MailFolder>,
    selectedFolderId: Long,
    onSelectAccount: (Long?) -> Unit,
    onSelectFolder: (MailFolder) -> Unit,
    onAddAccountClick: () -> Unit,
    onOpenContacts: () -> Unit,
    onOpenCalendar: () -> Unit = {},
    onOpenAttachments: () -> Unit,
    onOpenSettings: () -> Unit,
    onEditFoldersClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ModalDrawerSheet(
        modifier = modifier.width(336.dp),
        drawerContainerColor = PureMailColors.CanvasBg,
        drawerShape = RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp),
    ) {
        Row(modifier = Modifier.fillMaxHeight()) {
            // 左侧 68dp 账号竖栏
            Column(
                modifier = Modifier
                    .width(68.dp)
                    .fillMaxHeight()
                    .background(PureMailColors.DrawerRailBg)
                    .padding(vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // 全部邮箱 Home 蓝圆标
                val allSelected = selectedAccountId == null
                Surface(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .clickable { onSelectAccount(null) },
                    shape = CircleShape,
                    color = if (allSelected) PureMailColors.PrimaryBlue else PureMailColors.CardSurface,
                    border = if (allSelected) BorderStroke(3.dp, PureMailColors.PrimaryBlue.copy(alpha = 0.28f)) else null,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Home,
                            contentDescription = "全部邮箱",
                            tint = if (allSelected) PureMailColors.OnPrimary else PureMailColors.TextSecondary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // 各已绑定账号圆形徽标
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    accounts.forEach { account ->
                        AccountRailAvatar(
                            account = account,
                            selected = selectedAccountId == account.id,
                            onClick = { onSelectAccount(account.id) },
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    // 添加账号 + 按钮
                    Surface(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onAddAccountClick),
                        shape = CircleShape,
                        color = PureMailColors.CardSurface,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "添加邮箱账号",
                                tint = PureMailColors.TextSecondary,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }

                // 底部 4 个固定快捷入口：联系人、日历、附件中心、设置
                IconButton(onClick = onOpenContacts) {
                    Icon(
                        imageVector = Icons.Outlined.Group,
                        contentDescription = tr("联系人", "Contacts"),
                        tint = PureMailColors.TextPrimary,
                    )
                }
                IconButton(onClick = onOpenCalendar) {
                    Icon(
                        imageVector = Icons.Outlined.CalendarMonth,
                        contentDescription = tr("日历", "Calendar"),
                        tint = PureMailColors.TextPrimary,
                    )
                }
                IconButton(onClick = onOpenAttachments) {
                    Icon(
                        imageVector = Icons.Outlined.AttachFile,
                        contentDescription = tr("附件中心", "Attachments"),
                        tint = PureMailColors.TextPrimary,
                    )
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = tr("设置", "Settings"),
                        tint = PureMailColors.TextPrimary,
                    )
                }
            }

            // 右侧可滚动文件夹卡片区
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(PureMailColors.CanvasBg)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 16.dp),
            ) {
                // 右上角“编辑”悬浮胶囊按钮
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    Surface(
                        modifier = Modifier
                            .clip(PureMailShapes.PillCorner)
                            .clickable(onClick = onEditFoldersClick),
                        shape = PureMailShapes.PillCorner,
                        color = PureMailColors.CardSurface,
                        shadowElevation = 3.dp,
                    ) {
                        Text(
                            text = tr("编辑", "Edit"),
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                            style = MaterialTheme.typography.labelMedium,
                            color = PureMailColors.TextPrimary,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // 当前邮箱范围标题卡片
                val lang = LocalAppLanguage.current
                val currentAccount = accounts.firstOrNull { it.id == selectedAccountId }
                val headerTitle = currentAccount?.accountName ?: tr("全部邮箱", "All Mailboxes")
                val headerSub = currentAccount?.emailAddress
                PureMailCard(cornerRadius = 16.dp) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 15.dp),
                    ) {
                        Text(
                            text = headerTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = PureMailColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (headerSub != null) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = headerSub,
                                style = MaterialTheme.typography.bodySmall,
                                color = PureMailColors.TextTertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // 第一组：常用文件夹
                PureMailGroupedCard {
                    quickFolders.forEachIndexed { index, folder ->
                        DrawerFolderRow(
                            icon = iconForFolder(folder.type),
                            title = localizedFolderName(folder, lang),
                            badgeTag = null,
                            selected = folder.id == selectedFolderId,
                            onClick = { onSelectFolder(folder) },
                        )
                        if (index < quickFolders.lastIndex) {
                            PureMailCardDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // 第二组：系统标准文件夹（已发送、草稿箱、归档、垃圾邮件、已删除邮件）
                DrawerGroupTitle(tr("邮件文件夹", "Folders"))
                PureMailGroupedCard {
                    systemFolders.forEachIndexed { index, folder ->
                        DrawerFolderRow(
                            icon = iconForFolder(folder.type),
                            title = localizedFolderName(folder, lang),
                            badgeTag = null,
                            selected = folder.id == selectedFolderId,
                            onClick = { onSelectFolder(folder) },
                        )
                        if (index < systemFolders.lastIndex) {
                            PureMailCardDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        }
                    }
                }

                // 第三组：各邮箱自建文件夹
                if (customFolders.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    DrawerGroupTitle(
                        if (selectedAccountId == null) tr("自建文件夹（全部邮箱）", "Custom Folders (All)")
                        else tr("自建文件夹", "Custom Folders"),
                    )
                    PureMailGroupedCard {
                        customFolders.forEachIndexed { index, folder ->
                            val ownerTag = if (selectedAccountId == null) {
                                accounts.firstOrNull { it.id == folder.accountId }?.providerTag
                            } else {
                                null
                            }
                            DrawerFolderRow(
                                icon = Icons.Outlined.Folder,
                                title = folder.name,
                                badgeTag = ownerTag,
                                selected = folder.id == selectedFolderId,
                                onClick = { onSelectFolder(folder) },
                            )
                            if (index < customFolders.lastIndex) {
                                PureMailCardDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun DrawerGroupTitle(title: String) {
    Text(
        text = title,
        modifier = Modifier.padding(start = 8.dp, bottom = 6.dp),
        style = MaterialTheme.typography.bodySmall,
        color = PureMailColors.TextTertiary,
    )
}

@Composable
private fun AccountRailAvatar(
    account: MailAccount,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val brandTextColor = when (account.providerTag.uppercase()) {
        "163", "126" -> Color(0xFFD92D20)
        "139" -> Color(0xFF1677FF)
        "QQ" -> Color(0xFF0E7AE6)
        "GM" -> Color(0xFFEA4335)
        "YH" -> Color(0xFF6001D2)
        "YA" -> Color(0xFFFC3F1D)
        else -> PureMailColors.TextPrimary
    }
    val label = account.providerTag.ifBlank { account.displayName.take(2) }

    Surface(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = PureMailColors.CardSurface,
        border = if (selected) BorderStroke(2.5.dp, PureMailColors.PrimaryBlue) else null,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                color = brandTextColor,
                fontSize = if (label.length >= 3) 12.sp else 13.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun DrawerFolderRow(
    icon: ImageVector,
    title: String,
    badgeTag: String?,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (selected) PureMailColors.CardSelected else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = PureMailColors.TextPrimary,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = PureMailColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (!badgeTag.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = PureMailColors.ChipUnselectedBg,
            ) {
                Text(
                    text = badgeTag,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = PureMailColors.TextSecondary,
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = PureMailColors.TextTertiary,
            modifier = Modifier.size(18.dp),
        )
    }
}

private fun iconForFolder(type: FolderType): ImageVector = when (type) {
    FolderType.INBOX -> Icons.Outlined.Inbox
    FolderType.VIP -> Icons.Outlined.WorkspacePremium
    FolderType.STARRED -> Icons.Outlined.StarOutline
    FolderType.UNREAD -> Icons.Outlined.MarkEmailUnread
    FolderType.HAS_ATTACHMENT -> Icons.Outlined.AttachFile
    FolderType.SENT -> Icons.AutoMirrored.Outlined.Send
    FolderType.DRAFTS -> Icons.Outlined.Drafts
    FolderType.ARCHIVE -> Icons.Outlined.Archive
    FolderType.SPAM -> Icons.Outlined.ReportGmailerrorred
    FolderType.TRASH -> Icons.Outlined.DeleteOutline
    FolderType.CUSTOM -> Icons.Outlined.Folder
}

private fun localizedFolderName(folder: MailFolder, lang: ResolvedLanguage): String {
    if (lang == ResolvedLanguage.ZH) return folder.name
    return when (folder.type) {
        FolderType.INBOX -> trSync(lang, "收件箱", "Inbox")
        FolderType.VIP -> trSync(lang, "VIP 收件箱", "VIP Inbox")
        FolderType.STARRED -> trSync(lang, "星标邮件", "Starred")
        FolderType.UNREAD -> trSync(lang, "未读邮件", "Unread")
        FolderType.HAS_ATTACHMENT -> trSync(lang, "含附件邮件", "Attachments")
        FolderType.SENT -> trSync(lang, "已发送", "Sent")
        FolderType.DRAFTS -> trSync(lang, "草稿箱", "Drafts")
        FolderType.ARCHIVE -> trSync(lang, "归档邮件", "Archive")
        FolderType.SPAM -> trSync(lang, "垃圾邮件", "Spam")
        FolderType.TRASH -> trSync(lang, "已删除邮件", "Trash")
        FolderType.CUSTOM -> folder.name
    }
}
