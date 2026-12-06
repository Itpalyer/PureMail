package com.puremail.app.ui.contacts

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.puremail.app.data.mock.MailContact
import com.puremail.app.ui.calendar.ExternalSyncProfilesDialog
import com.puremail.core.database.entity.SyncProfileEntity
import com.puremail.core.designsystem.component.FilterPillChip
import com.puremail.core.designsystem.component.FloatingCapsuleBar
import com.puremail.core.designsystem.component.FloatingCircleButton
import com.puremail.core.designsystem.component.LetterAvatar
import com.puremail.core.designsystem.component.PureMailCardDivider
import com.puremail.core.designsystem.component.PureMailGroupedCard
import com.puremail.core.designsystem.theme.PureMailColors
import com.puremail.core.designsystem.theme.PureMailShapes
import com.puremail.core.designsystem.theme.tr

/**
 * 独立联系人页面：
 * - 不再无脑收录所有来信营销/系统号，仅保存用户发信往来或手动添加的好友联系人；
 * - 支持手动新增、设为 VIP、一键写信与删除联系人。
 */
@Composable
fun ContactsScreen(
    contacts: List<MailContact>,
    syncProfiles: List<SyncProfileEntity> = emptyList(),
    onClose: () -> Unit,
    onToggleVip: (Long) -> Unit,
    onComposeToContact: (MailContact) -> Unit,
    onAddContact: (name: String, email: String, note: String) -> Unit = { _, _, _ -> },
    onDeleteContact: (Long) -> Unit = {},
    onAddSyncProfile: (name: String, protocol: String, serverUrl: String, username: String, password: String, syncCalendar: Boolean, syncContacts: Boolean) -> Unit = { _, _, _, _, _, _, _ -> },
    onSyncProfileNow: (Long) -> Unit = {},
    onDeleteSyncProfile: (Long) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var onlyVip by remember { mutableStateOf(false) }
    var searchExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }
    var showSyncDialog by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    var headerHeightPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val headerHeightDp = with(density) { headerHeightPx.toDp() }

    val isScrolled by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 10
        }
    }

    BackHandler(enabled = searchExpanded) {
        searchExpanded = false
        searchQuery = ""
    }

    val filtered = remember(contacts, onlyVip, searchQuery) {
        val q = searchQuery.trim().lowercase()
        contacts.filter { contact ->
            val matchVip = !onlyVip || contact.isVip
            val matchQuery = q.isEmpty() ||
                contact.name.lowercase().contains(q) ||
                contact.email.lowercase().contains(q) ||
                contact.note.lowercase().contains(q)
            matchVip && matchQuery
        }.sortedWith(compareByDescending<MailContact> { it.isVip }.thenByDescending { it.messageCount })
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(PureMailColors.CanvasBg),
    ) {
        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = headerHeightDp, start = 24.dp, end = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = tr(
                        "暂无联系人，主动发信往来或点击右上角 + 添加好友",
                        "No contacts yet. Recipients you email or contacts you add will appear here.",
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                    color = PureMailColors.TextTertiary,
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = if (headerHeightPx > 0) headerHeightDp else 128.dp,
                    bottom = 24.dp,
                ),
            ) {
                item {
                    PureMailGroupedCard {
                        filtered.forEachIndexed { index, contact ->
                            ContactRow(
                                contact = contact,
                                onToggleVip = { onToggleVip(contact.id) },
                                onCompose = { onComposeToContact(contact) },
                                onDelete = { onDeleteContact(contact.id) },
                            )
                            if (index < filtered.lastIndex) {
                                PureMailCardDivider(modifier = Modifier.padding(start = 70.dp, end = 16.dp))
                            }
                        }
                    }
                }
            }
        }

        val headerBrush = if (isScrolled) {
            Brush.verticalGradient(
                0.0f to PureMailColors.CanvasBg.copy(alpha = 0.94f),
                0.72f to PureMailColors.CanvasBg.copy(alpha = 0.84f),
                1.0f to PureMailColors.CanvasBg.copy(alpha = 0.0f),
            )
        } else {
            Brush.verticalGradient(
                0.0f to PureMailColors.CanvasBg,
                0.88f to PureMailColors.CanvasBg,
                1.0f to PureMailColors.CanvasBg.copy(alpha = 0.0f),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .background(headerBrush)
                .onSizeChanged { headerHeightPx = it.height }
                .padding(bottom = 10.dp),
        ) {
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
                Spacer(modifier = Modifier.width(14.dp))
                Text(
                    text = tr("联系人", "Contacts"),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,
                    color = PureMailColors.TextPrimary,
                )
                FloatingCapsuleBar {
                    IconButton(onClick = { showSyncDialog = true }) {
                        Icon(
                            imageVector = Icons.Outlined.CloudSync,
                            contentDescription = tr("Exchange / CardDAV 同步", "Exchange / CardDAV Sync"),
                            tint = PureMailColors.TextPrimary,
                        )
                    }
                    IconButton(onClick = { showAddDialog = true }) {
                        Icon(
                            imageVector = Icons.Rounded.PersonAdd,
                            contentDescription = tr("添加联系人", "Add Contact"),
                            tint = PureMailColors.TextPrimary,
                        )
                    }
                    IconButton(
                        onClick = {
                            searchExpanded = !searchExpanded
                            if (!searchExpanded) searchQuery = ""
                        },
                    ) {
                        Icon(
                            imageVector = if (searchExpanded) Icons.Rounded.Close else Icons.Rounded.Search,
                            contentDescription = tr("搜索联系人", "Search Contacts"),
                            tint = PureMailColors.TextPrimary,
                        )
                    }
                }
            }

            AnimatedVisibility(visible = searchExpanded) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    placeholder = { Text(tr("搜索联系人姓名、邮箱或备注", "Search name, email, or note")) },
                    singleLine = true,
                    shape = PureMailShapes.PillCorner,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = PureMailColors.CardSurface,
                        unfocusedContainerColor = PureMailColors.CardSurface,
                        focusedBorderColor = PureMailColors.PrimaryBlue,
                        unfocusedBorderColor = Color.Transparent,
                    ),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FilterPillChip(
                    label = "${tr("全部联系人", "All Contacts")} (${contacts.size})",
                    selected = !onlyVip,
                    onClick = { onlyVip = false },
                    unselectedColor = PureMailColors.CardSurface,
                )
                FilterPillChip(
                    label = "${tr("VIP 联系人", "VIP")} (${contacts.count { it.isVip }})",
                    selected = onlyVip,
                    onClick = { onlyVip = true },
                    unselectedColor = PureMailColors.CardSurface,
                )
            }
        }
    }

    if (showAddDialog) {
        var nameInput by remember { mutableStateOf("") }
        var emailInput by remember { mutableStateOf("") }
        var noteInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text(tr("添加联系人", "Add Contact")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text(tr("姓名 / 昵称", "Name")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = emailInput,
                        onValueChange = { emailInput = it },
                        label = { Text(tr("邮箱地址", "Email Address")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = noteInput,
                        onValueChange = { noteInput = it },
                        label = { Text(tr("备注（选填）", "Note (Optional)")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = emailInput.contains("@"),
                    onClick = {
                        onAddContact(nameInput, emailInput, noteInput)
                        showAddDialog = false
                    },
                ) {
                    Text(tr("保存", "Save"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text(tr("取消", "Cancel"))
                }
            },
        )
    }

    if (showSyncDialog) {
        ExternalSyncProfilesDialog(
            profiles = syncProfiles,
            onDismiss = { showSyncDialog = false },
            onAddProfile = onAddSyncProfile,
            onSyncProfileNow = onSyncProfileNow,
            onDeleteProfile = onDeleteSyncProfile,
        )
    }
}

@Composable
private fun ContactRow(
    contact: MailContact,
    onToggleVip: () -> Unit,
    onCompose: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onCompose)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LetterAvatar(
            name = contact.name,
            seedKey = contact.email,
            size = 42.dp,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = contact.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = PureMailColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (contact.isVip) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = PureMailColors.PrimaryBlueSoft,
                    ) {
                        Text(
                            text = "VIP",
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = PureMailColors.PrimaryBlue,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = contact.email,
                style = MaterialTheme.typography.bodySmall,
                color = PureMailColors.TextTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (contact.note.isNotBlank()) {
                Text(
                    text = contact.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = PureMailColors.TextTertiary,
                )
            }
        }
        IconButton(onClick = onToggleVip) {
            Icon(
                imageVector = if (contact.isVip) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                contentDescription = if (contact.isVip) tr("取消 VIP", "Remove VIP") else tr("设为 VIP", "Set VIP"),
                tint = if (contact.isVip) Color(0xFFF5A623) else PureMailColors.TextTertiary,
                modifier = Modifier.size(22.dp),
            )
        }
        IconButton(onClick = onCompose) {
            Icon(
                imageVector = Icons.Outlined.Edit,
                contentDescription = tr("写信给联系人", "Compose"),
                tint = PureMailColors.PrimaryBlue,
                modifier = Modifier.size(20.dp),
            )
        }
        IconButton(onClick = onDelete) {
            Icon(
                imageVector = Icons.Outlined.DeleteOutline,
                contentDescription = tr("删除联系人", "Delete Contact"),
                tint = PureMailColors.TextTertiary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
