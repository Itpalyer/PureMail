package com.puremail.app.ui.attachments

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.puremail.app.ui.state.AttachmentSortOrder
import com.puremail.app.ui.state.PureMailUiState
import com.puremail.core.designsystem.component.FloatingCapsuleBar
import com.puremail.core.designsystem.component.FloatingCircleButton
import com.puremail.core.designsystem.component.PureMailCardDivider
import com.puremail.core.designsystem.theme.PureMailColors
import com.puremail.core.designsystem.theme.PureMailShapes
import com.puremail.core.model.AttachmentCategory
import com.puremail.core.model.DownloadState
import com.puremail.core.model.MailAttachment
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 独立附件中心页面：
 * - 与收件箱一致的顶部悬浮半透明渐隐毛玻璃滚动效果；
 * - 独立「排序」下拉菜单（时间/大小/名称）与「更多」菜单（编辑 / 仅看已下载）；
 * - 完整编辑模式（长按/菜单进入、滑动连续多选、批量下载、二次确认删除与返回键退出编辑态）。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AttachmentsScreen(
    uiState: PureMailUiState,
    downloadingAttachmentIds: Set<Long> = emptySet(),
    onClose: () -> Unit,
    onSelectionModeChanged: (Boolean) -> Unit,
    onSelectCategory: (AttachmentCategory) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectSortOrder: (AttachmentSortOrder) -> Unit,
    onDownloadClick: (Long) -> Unit,
    onBatchDownload: (Set<Long>) -> Unit,
    onBatchDelete: (Set<Long>) -> Unit,
    onAttachmentClick: (MailAttachment) -> Unit,
    modifier: Modifier = Modifier,
) {
    var searchExpanded by remember { mutableStateOf(false) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var moreMenuExpanded by remember { mutableStateOf(false) }
    var onlyDownloaded by remember { mutableStateOf(false) }

    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val displayedAttachments = remember(uiState.visibleAttachments, onlyDownloaded) {
        if (onlyDownloaded) {
            uiState.visibleAttachments.filter { it.downloadState == DownloadState.LOCAL }
        } else {
            uiState.visibleAttachments
        }
    }

    val listState = rememberLazyListState()
    var headerHeightPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val headerHeightDp = with(density) { headerHeightPx.toDp() }

    val isScrolled by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 10
        }
    }

    LaunchedEffect(isSelectionMode) {
        onSelectionModeChanged(isSelectionMode)
    }

    fun exitSelectionMode() {
        isSelectionMode = false
        selectedIds = emptySet()
    }

    fun toggleSelect(attId: Long) {
        selectedIds = if (attId in selectedIds) selectedIds - attId else selectedIds + attId
        if (selectedIds.isEmpty()) isSelectionMode = false
    }

    BackHandler(enabled = isSelectionMode) {
        exitSelectionMode()
    }

    BackHandler(enabled = !isSelectionMode && searchExpanded) {
        searchExpanded = false
        onSearchQueryChange("")
    }

    var dragSelecting by remember { mutableStateOf(true) }
    var lastDraggedId by remember { mutableStateOf<Long?>(null) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(PureMailColors.CardSurface),
    ) {
        if (displayedAttachments.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = headerHeightDp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (onlyDownloaded) "暂无已下载的本地附件" else "该分类下暂无附件",
                    style = MaterialTheme.typography.bodyLarge,
                    color = PureMailColors.TextTertiary,
                )
            }
        } else {
            Box(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(displayedAttachments) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { startOffset ->
                                    val hitId = findHitAttachmentKey(listState, startOffset.y)
                                    if (hitId != null) {
                                        isSelectionMode = true
                                        dragSelecting = hitId !in selectedIds
                                        lastDraggedId = hitId
                                        selectedIds = if (dragSelecting) selectedIds + hitId else selectedIds - hitId
                                    }
                                },
                                onDragEnd = { lastDraggedId = null },
                                onDragCancel = { lastDraggedId = null },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val hitId = findHitAttachmentKey(listState, change.position.y)
                                    if (hitId != null && hitId != lastDraggedId) {
                                        lastDraggedId = hitId
                                        selectedIds = if (dragSelecting) selectedIds + hitId else selectedIds - hitId
                                    }
                                },
                            )
                        },
                    contentPadding = PaddingValues(
                        top = if (headerHeightPx > 0) headerHeightDp else 132.dp,
                        bottom = if (isSelectionMode) 104.dp else 24.dp,
                    ),
                ) {
                    itemsIndexed(
                        items = displayedAttachments,
                        key = { _, item -> item.id },
                    ) { index, attachment ->
                        val isSelected = attachment.id in selectedIds
                        AttachmentListRow(
                            attachment = attachment,
                            isDownloading = attachment.id in downloadingAttachmentIds,
                            isSelectionMode = isSelectionMode,
                            isSelected = isSelected,
                            onClick = {
                                if (isSelectionMode) {
                                    toggleSelect(attachment.id)
                                } else {
                                    onAttachmentClick(attachment)
                                }
                            },
                            onLongClick = {
                                if (!isSelectionMode) {
                                    isSelectionMode = true
                                    selectedIds = setOf(attachment.id)
                                } else {
                                    toggleSelect(attachment.id)
                                }
                            },
                            onDownloadClick = { onDownloadClick(attachment.id) },
                        )
                        if (index < displayedAttachments.lastIndex) {
                            PureMailCardDivider(modifier = Modifier.padding(start = 74.dp, end = 16.dp))
                        }
                    }
                }

                if (isSelectionMode) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(top = headerHeightDp, bottom = 92.dp)
                            .width(64.dp)
                            .fillMaxHeight()
                            .pointerInput(displayedAttachments, headerHeightPx) {
                                detectVerticalDragGestures(
                                    onDragStart = { offset ->
                                        val hitId = findHitAttachmentKey(listState, offset.y + headerHeightPx)
                                        if (hitId != null) {
                                            dragSelecting = hitId !in selectedIds
                                            lastDraggedId = hitId
                                            selectedIds = if (dragSelecting) selectedIds + hitId else selectedIds - hitId
                                        }
                                    },
                                    onDragEnd = { lastDraggedId = null },
                                    onDragCancel = { lastDraggedId = null },
                                    onVerticalDrag = { change, _ ->
                                        change.consume()
                                        val hitId = findHitAttachmentKey(listState, change.position.y + headerHeightPx)
                                        if (hitId != null && hitId != lastDraggedId) {
                                            lastDraggedId = hitId
                                            selectedIds = if (dragSelecting) selectedIds + hitId else selectedIds - hitId
                                        }
                                    },
                                )
                            },
                    )
                }
            }
        }

        // 顶部悬浮渐隐毛玻璃栏（与收件箱一致）
        val headerBrush = if (isScrolled) {
            Brush.verticalGradient(
                0.0f to PureMailColors.CardSurface.copy(alpha = 0.94f),
                0.72f to PureMailColors.CardSurface.copy(alpha = 0.84f),
                1.0f to PureMailColors.CardSurface.copy(alpha = 0.0f),
            )
        } else {
            Brush.verticalGradient(
                0.0f to PureMailColors.CardSurface,
                0.88f to PureMailColors.CardSurface,
                1.0f to PureMailColors.CardSurface.copy(alpha = 0.0f),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .background(headerBrush)
                .onSizeChanged { headerHeightPx = it.height }
                .padding(bottom = 8.dp),
        ) {
            if (isSelectionMode) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FloatingCircleButton(
                        icon = Icons.Rounded.Close,
                        contentDescription = "退出编辑",
                        onClick = ::exitSelectionMode,
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "已选 ${selectedIds.size} 个附件",
                            style = MaterialTheme.typography.titleLarge,
                            color = PureMailColors.TextPrimary,
                        )
                        Text(
                            text = "按住左侧勾选区上下滑动可连续多选",
                            style = MaterialTheme.typography.bodySmall,
                            color = PureMailColors.TextTertiary,
                        )
                    }
                    val allSelected = selectedIds.size == displayedAttachments.size && displayedAttachments.isNotEmpty()
                    TextButton(
                        onClick = {
                            selectedIds = if (allSelected) {
                                emptySet()
                            } else {
                                displayedAttachments.map { it.id }.toSet()
                            }
                        },
                    ) {
                        Text(
                            text = if (allSelected) "取消全选" else "全选",
                            color = PureMailColors.PrimaryBlue,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            } else {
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
                    Text(
                        text = "附件",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleLarge,
                        color = PureMailColors.TextPrimary,
                    )
                    Box {
                        FloatingCapsuleBar {
                            IconButton(
                                onClick = {
                                    searchExpanded = !searchExpanded
                                    if (!searchExpanded) onSearchQueryChange("")
                                },
                            ) {
                                Icon(
                                    imageVector = if (searchExpanded) Icons.Rounded.Close else Icons.Rounded.Search,
                                    contentDescription = "搜索附件",
                                    tint = PureMailColors.TextPrimary,
                                )
                            }
                            IconButton(onClick = { sortMenuExpanded = true }) {
                                Icon(
                                    imageVector = Icons.Rounded.SwapVert,
                                    contentDescription = "排序方式",
                                    tint = PureMailColors.TextPrimary,
                                )
                            }
                            IconButton(onClick = { moreMenuExpanded = true }) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = "更多操作",
                                    tint = PureMailColors.TextPrimary,
                                )
                            }
                        }

                        // 排序下拉菜单（独立于更多按钮）
                        DropdownMenu(
                            expanded = sortMenuExpanded,
                            onDismissRequest = { sortMenuExpanded = false },
                            shape = RoundedCornerShape(16.dp),
                            containerColor = PureMailColors.CardSurface,
                        ) {
                            AttachmentSortOrder.entries.forEach { order ->
                                val selected = uiState.attachmentSortOrder == order
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = sortOrderLabel(order),
                                            color = if (selected) PureMailColors.PrimaryBlue else PureMailColors.TextPrimary,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        )
                                    },
                                    trailingIcon = if (selected) {
                                        {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = null,
                                                tint = PureMailColors.PrimaryBlue,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    } else {
                                        null
                                    },
                                    onClick = {
                                        sortMenuExpanded = false
                                        onSelectSortOrder(order)
                                    },
                                )
                            }
                        }

                        // 更多下拉菜单（编辑 / 仅看已下载）
                        DropdownMenu(
                            expanded = moreMenuExpanded,
                            onDismissRequest = { moreMenuExpanded = false },
                            shape = RoundedCornerShape(16.dp),
                            containerColor = PureMailColors.CardSurface,
                        ) {
                            DropdownMenuItem(
                                text = { Text("编辑", style = MaterialTheme.typography.bodyLarge) },
                                onClick = {
                                    moreMenuExpanded = false
                                    isSelectionMode = true
                                },
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (onlyDownloaded) "显示全部附件" else "仅看已下载",
                                        style = MaterialTheme.typography.bodyLarge,
                                    )
                                },
                                onClick = {
                                    moreMenuExpanded = false
                                    onlyDownloaded = !onlyDownloaded
                                },
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = searchExpanded) {
                    OutlinedTextField(
                        value = uiState.attachmentSearchQuery,
                        onValueChange = onSearchQueryChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        placeholder = { Text("搜索附件名或发件人") },
                        singleLine = true,
                        shape = PureMailShapes.PillCorner,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = PureMailColors.CanvasBg,
                            unfocusedContainerColor = PureMailColors.CanvasBg,
                            focusedBorderColor = PureMailColors.PrimaryBlue,
                            unfocusedBorderColor = Color.Transparent,
                        ),
                    )
                }

                // 横向 6 分类 Tab
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(22.dp),
                ) {
                    AttachmentCategory.entries.forEach { category ->
                        val selected = uiState.selectedAttachmentCategory == category
                        Column(
                            modifier = Modifier
                                .clickable { onSelectCategory(category) }
                                .padding(vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = categoryLabel(category),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                color = if (selected) PureMailColors.TextPrimary else PureMailColors.TextSecondary,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Box(
                                modifier = Modifier
                                    .width(24.dp)
                                    .height(3.dp)
                                    .background(
                                        color = if (selected) PureMailColors.PrimaryBlue else Color.Transparent,
                                        shape = RoundedCornerShape(50),
                                    ),
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (onlyDownloaded) {
                            "已下载 ${displayedAttachments.size} 个附件"
                        } else {
                            "共 ${displayedAttachments.size} 个附件"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = PureMailColors.TextTertiary,
                    )
                    Text(
                        text = sortOrderLabel(uiState.attachmentSortOrder),
                        style = MaterialTheme.typography.bodySmall,
                        color = PureMailColors.PrimaryBlue,
                        modifier = Modifier.clickable { sortMenuExpanded = true },
                    )
                }
            }
        }

        // 编辑模式底部操作栏
        if (isSelectionMode) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                shape = RoundedCornerShape(22.dp),
                color = PureMailColors.CardSurface,
                shadowElevation = 10.dp,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    AttachmentBatchButton(
                        icon = Icons.Rounded.Download,
                        label = "批量下载",
                        enabled = selectedIds.isNotEmpty(),
                    ) {
                        onBatchDownload(selectedIds)
                        exitSelectionMode()
                    }
                    AttachmentBatchButton(
                        icon = Icons.Outlined.DeleteOutline,
                        label = "删除",
                        enabled = selectedIds.isNotEmpty(),
                        tint = Color(0xFFD92D20),
                    ) {
                        showDeleteConfirm = true
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("确认删除附件记录") },
            text = { Text("确定移除所选的 ${selectedIds.size} 个附件记录吗？") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onBatchDelete(selectedIds)
                        showDeleteConfirm = false
                        exitSelectionMode()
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

private fun findHitAttachmentKey(listState: LazyListState, touchY: Float): Long? {
    val contentY = touchY.toInt() + listState.layoutInfo.viewportStartOffset
    return listState.layoutInfo.visibleItemsInfo
        .firstOrNull { item ->
            item.key is Long && contentY in item.offset..(item.offset + item.size)
        }?.key as? Long
}

@Composable
private fun AttachmentBatchButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    tint: Color = PureMailColors.TextPrimary,
    onClick: () -> Unit,
) {
    val resolvedTint = if (enabled) tint else PureMailColors.TextTertiary.copy(alpha = 0.5f)
    Column(
        modifier = Modifier
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = resolvedTint,
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = resolvedTint)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AttachmentListRow(
    attachment: MailAttachment,
    isDownloading: Boolean = false,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onDownloadClick: () -> Unit,
) {
    val (icon, tint, bgColor) = fileTypeVisual(attachment)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isSelected) PureMailColors.PrimaryBlueSoft.copy(alpha = 0.55f) else Color.Transparent)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isSelectionMode) {
            Box(
                modifier = Modifier.size(46.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = if (isSelected) "已选中" else "未选中",
                    tint = if (isSelected) PureMailColors.PrimaryBlue else PureMailColors.TextTertiary,
                    modifier = Modifier.size(24.dp),
                )
            }
        } else {
            Box(modifier = Modifier.size(46.dp)) {
                Surface(
                    modifier = Modifier.size(42.dp),
                    shape = RoundedCornerShape(10.dp),
                    color = bgColor,
                    border = BorderStroke(1.dp, tint.copy(alpha = 0.25f)),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                Surface(
                    modifier = Modifier
                        .size(18.dp)
                        .align(Alignment.BottomEnd),
                    shape = CircleShape,
                    color = PureMailColors.CardSurface,
                    shadowElevation = 1.dp,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (attachment.downloadState == DownloadState.LOCAL) {
                                Icons.Rounded.CheckCircle
                            } else {
                                Icons.Outlined.CloudQueue
                            },
                            contentDescription = null,
                            tint = if (attachment.downloadState == DownloadState.LOCAL) {
                                Color(0xFF1E8E5A)
                            } else {
                                PureMailColors.TextTertiary
                            },
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = attachment.fileName,
                style = MaterialTheme.typography.titleMedium,
                color = PureMailColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "来自 ${attachment.senderName}",
                style = MaterialTheme.typography.bodySmall,
                color = PureMailColors.TextTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = if (isDownloading) {
                    "下载中…"
                } else {
                    "${formatFileSize(attachment.sizeBytes)}  ${formatDate(attachment.receivedAtMillis)}"
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (isDownloading) PureMailColors.PrimaryBlue else PureMailColors.TextTertiary,
            )
        }

        if (!isSelectionMode) {
            if (isDownloading) {
                Box(
                    modifier = Modifier.size(48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = PureMailColors.PrimaryBlue,
                    )
                }
            } else {
                IconButton(onClick = onDownloadClick) {
                    Icon(
                        imageVector = if (attachment.downloadState == DownloadState.LOCAL) {
                            Icons.Rounded.CheckCircle
                        } else {
                            Icons.Rounded.Download
                        },
                        contentDescription = if (attachment.downloadState == DownloadState.LOCAL) "已缓存本地" else "下载附件",
                        tint = if (attachment.downloadState == DownloadState.LOCAL) {
                            Color(0xFF1E8E5A)
                        } else {
                            PureMailColors.TextPrimary
                        },
                    )
                }
            }
        }
    }
}

private fun fileTypeVisual(attachment: MailAttachment): Triple<ImageVector, Color, Color> =
    when (attachment.category) {
        AttachmentCategory.DOCUMENT -> Triple(Icons.Outlined.Description, Color(0xFFD92D20), Color(0xFFFFF1F2))
        AttachmentCategory.IMAGE -> Triple(Icons.Outlined.Image, Color(0xFF5F6368), Color(0xFFF3F4F6))
        AttachmentCategory.VIDEO -> Triple(Icons.Outlined.VideoFile, Color(0xFF1677FF), Color(0xFFE8F2FF))
        AttachmentCategory.AUDIO -> Triple(Icons.Outlined.AudioFile, Color(0xFF7C3AED), Color(0xFFF3EBFF))
        AttachmentCategory.ARCHIVE -> Triple(Icons.Outlined.FolderZip, Color(0xFFD96B16), Color(0xFFFFF3E6))
        AttachmentCategory.ALL -> Triple(Icons.Outlined.Description, Color(0xFF5F6368), Color(0xFFF3F4F6))
    }

private fun categoryLabel(category: AttachmentCategory): String = when (category) {
    AttachmentCategory.ALL -> "全部"
    AttachmentCategory.IMAGE -> "图片"
    AttachmentCategory.VIDEO -> "视频"
    AttachmentCategory.AUDIO -> "音频"
    AttachmentCategory.DOCUMENT -> "文档"
    AttachmentCategory.ARCHIVE -> "压缩包"
}

private fun sortOrderLabel(order: AttachmentSortOrder): String = when (order) {
    AttachmentSortOrder.NEWEST_FIRST -> "按时间最新"
    AttachmentSortOrder.LARGEST_FIRST -> "按文件大小"
    AttachmentSortOrder.NAME_ASC -> "按名称 A-Z"
}

private fun formatFileSize(bytes: Long): String {
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    return when {
        mb >= 1.0 -> String.format(Locale.US, "%.2f MB", mb)
        kb >= 1.0 -> String.format(Locale.US, "%.2f KB", kb)
        else -> "$bytes B"
    }
}

private fun formatDate(millis: Long): String =
    SimpleDateFormat("yyyy/MM/dd", Locale.getDefault()).format(Date(millis))
