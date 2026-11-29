package com.puremail.app.ui.accounts

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.puremail.core.database.entity.AccountEntity
import com.puremail.core.designsystem.component.FilterPillChip
import com.puremail.core.designsystem.component.FloatingCircleButton
import com.puremail.core.designsystem.component.LetterAvatar
import com.puremail.core.designsystem.component.PureMailBottomSheet
import com.puremail.core.designsystem.component.PureMailCard
import com.puremail.core.designsystem.component.PureMailCardDivider
import com.puremail.core.designsystem.component.PureMailGroupedCard
import com.puremail.core.designsystem.component.PureMailSheetHeader
import com.puremail.core.designsystem.theme.PureMailColors
import com.puremail.core.designsystem.theme.PureMailShapes
import com.puremail.core.model.MailAccount
import com.puremail.core.model.MailAlias

/**
 * 账号详情页（M2 核心）：
 * 展示服务器配置，并支持用户自由添加/切换默认/删除多账户别名（默认账号、数字账号、字母账号等）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountDetailScreen(
    account: MailAccount?,
    loadServerEntity: suspend (Long) -> AccountEntity?,
    onBack: () -> Unit,
    onAddAlias: (accountId: Long, label: String, emailAddress: String) -> Unit,
    onSetDefaultAlias: (accountId: Long, aliasId: Long) -> Unit,
    onDeleteAlias: (aliasId: Long) -> Unit,
    onDeleteAccount: (accountId: Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (account == null) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(PureMailColors.CanvasBg),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("账号不存在", color = PureMailColors.TextTertiary)
        }
        return
    }

    var serverEntity by remember(account.id) { mutableStateOf<AccountEntity?>(null) }
    var showAddAliasSheet by remember { mutableStateOf(false) }
    var aliasPendingDelete by remember { mutableStateOf<MailAlias?>(null) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }

    LaunchedEffect(account.id) {
        serverEntity = loadServerEntity(account.id)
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
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "返回",
                onClick = onBack,
            )
            Spacer(modifier = Modifier.width(14.dp))
            Text(
                text = "账号详情",
                style = MaterialTheme.typography.titleLarge,
                color = PureMailColors.TextPrimary,
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 1. 账号头信息卡片
            item {
                PureMailCard {
                    Row(
                        modifier = Modifier.padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LetterAvatar(
                            name = account.displayName,
                            seedKey = account.emailAddress,
                            size = 48.dp,
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = account.accountName,
                                style = MaterialTheme.typography.titleMedium,
                                color = PureMailColors.TextPrimary,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = account.emailAddress,
                                style = MaterialTheme.typography.bodySmall,
                                color = PureMailColors.TextSecondary,
                            )
                        }
                    }
                }
            }

            // 2. 多账户 / 发件别名管理（用户自主添加默认账号、数字账号、字母账号等）
            item {
                Text(
                    text = "多账户 / 发件别名（写信时可自由切换发件身份）",
                    modifier = Modifier.padding(start = 8.dp, bottom = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = PureMailColors.TextTertiary,
                )
                PureMailGroupedCard {
                    account.aliases.forEachIndexed { index, alias ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSetDefaultAlias(account.id, alias.id) }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = alias.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = PureMailColors.TextPrimary,
                                    )
                                    if (alias.isDefault) {
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = PureMailColors.PrimaryBlueSoft,
                                        ) {
                                            Text(
                                                text = "默认发件",
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = PureMailColors.PrimaryBlue,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = alias.emailAddress,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PureMailColors.TextSecondary,
                                )
                            }
                            if (alias.isDefault) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "当前默认",
                                    tint = PureMailColors.PrimaryBlue,
                                    modifier = Modifier.size(20.dp),
                                )
                            } else {
                                TextButton(onClick = { onSetDefaultAlias(account.id, alias.id) }) {
                                    Text("设为默认", color = PureMailColors.PrimaryBlue)
                                }
                            }
                            if (account.aliases.size > 1) {
                                IconButton(onClick = { aliasPendingDelete = alias }) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "删除别名",
                                        tint = PureMailColors.TextTertiary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                        if (index < account.aliases.lastIndex) {
                            PureMailCardDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        }
                    }

                    PureMailCardDivider(modifier = Modifier.padding(horizontal = 16.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showAddAliasSheet = true }
                            .padding(horizontal = 16.dp, vertical = 15.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AddCircleOutline,
                            contentDescription = "添加子账号",
                            tint = PureMailColors.PrimaryBlue,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "添加多账户别名（如数字账号 / 字母账号）",
                            style = MaterialTheme.typography.bodyLarge,
                            color = PureMailColors.PrimaryBlue,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }

            // 3. 服务器配置概要
            item {
                Text(
                    text = "收发服务器配置",
                    modifier = Modifier.padding(start = 8.dp, bottom = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = PureMailColors.TextTertiary,
                )
                PureMailGroupedCard {
                    ServerInfoRow(
                        label = "收件协议",
                        value = serverEntity?.let {
                            "${it.incomingProtocol} · ${it.incomingHost.ifBlank { "待配置" }}:${it.incomingPort}"
                        } ?: "加载中…",
                    )
                    PureMailCardDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    ServerInfoRow(
                        label = "发件 SMTP",
                        value = serverEntity?.let {
                            "${it.outgoingHost.ifBlank { "待配置" }}:${it.outgoingPort} (${it.outgoingSecurity})"
                        } ?: "加载中…",
                    )
                }
            }

            // 4. 移除账号（带二次确认）
            item {
                PureMailCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showDeleteAccountDialog = true }
                            .padding(horizontal = 16.dp, vertical = 16.dp),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = "移除此邮箱账号",
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color(0xFFD92D20),
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    if (showAddAliasSheet) {
        AddAliasBottomSheet(
            onConfirm = { label, email ->
                onAddAlias(account.id, label, email)
                showAddAliasSheet = false
            },
            onDismiss = { showAddAliasSheet = false },
        )
    }

    aliasPendingDelete?.let { alias ->
        AlertDialog(
            onDismissRequest = { aliasPendingDelete = null },
            title = { Text("确认删除别名") },
            text = { Text("确定移除「${alias.label}（${alias.emailAddress}）」吗？") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteAlias(alias.id)
                        aliasPendingDelete = null
                    },
                ) {
                    Text("确认移除", color = Color(0xFFD92D20), fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { aliasPendingDelete = null }) {
                    Text("取消", color = PureMailColors.TextSecondary)
                }
            },
        )
    }

    if (showDeleteAccountDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteAccountDialog = false },
            title = { Text("确认移除邮箱账号") },
            text = { Text("移除「${account.emailAddress}」将同时清理该账号的本地缓存与自定义别名，不影响邮件服务器上的数据。是否继续？") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteAccountDialog = false
                        onDeleteAccount(account.id)
                    },
                ) {
                    Text("确认移除", color = Color(0xFFD92D20), fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAccountDialog = false }) {
                    Text("取消", color = PureMailColors.TextSecondary)
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddAliasBottomSheet(
    onConfirm: (label: String, emailAddress: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val presets = listOf("数字账号", "字母账号", "手机号别名", "工作别名", "默认账号")
    var label by remember { mutableStateOf("字母账号") }
    var email by remember { mutableStateOf("") }

    PureMailBottomSheet(onDismissRequest = onDismiss) {
        PureMailSheetHeader(
            title = "添加多账户别名",
            onClose = onDismiss,
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "快捷类型标签",
                style = MaterialTheme.typography.bodySmall,
                color = PureMailColors.TextTertiary,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                presets.forEach { preset ->
                    FilterPillChip(
                        label = preset,
                        selected = label == preset,
                        onClick = { label = preset },
                        unselectedColor = PureMailColors.ChipUnselectedBg,
                    )
                }
            }

            OutlinedTextField(
                value = label,
                onValueChange = { label = it },
                label = { Text("别名名称") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
            )

            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text("别名邮箱地址") },
                placeholder = { Text("例如 100860001@qq.com 或 name@foxmail.com") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
            )

            val canAdd = email.contains("@") && email.substringAfter("@").contains(".")
            Button(
                onClick = { onConfirm(label, email) },
                enabled = canAdd,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = PureMailShapes.PillCorner,
                colors = ButtonDefaults.buttonColors(containerColor = PureMailColors.PrimaryBlue),
            ) {
                Text("添加此别名", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun ServerInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = PureMailColors.TextSecondary,
            modifier = Modifier.width(88.dp),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = PureMailColors.TextPrimary,
        )
    }
}
