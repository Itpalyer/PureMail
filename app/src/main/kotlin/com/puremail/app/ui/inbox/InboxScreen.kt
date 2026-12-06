package com.puremail.app.ui.inbox

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.verticalDrag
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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Drafts
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.puremail.app.ui.state.PureMailUiState
import com.puremail.core.designsystem.component.DateSectionHeader
import com.puremail.core.designsystem.component.FilterFunnelButton
import com.puremail.core.designsystem.component.FilterPillChip
import com.puremail.core.designsystem.component.FloatingCapsuleBar
import com.puremail.core.designsystem.component.FloatingCircleButton
import com.puremail.core.designsystem.component.LetterAvatar
import com.puremail.core.designsystem.component.PureMailCardDivider
import com.puremail.core.designsystem.component.PureMailComposeFab
import com.puremail.core.designsystem.component.ThreadCountBadge
import com.puremail.core.designsystem.theme.LocalAppLanguage
import com.puremail.core.designsystem.theme.PureMailColors
import com.puremail.core.designsystem.theme.PureMailShapes
import com.puremail.core.designsystem.theme.tr
import com.puremail.core.designsystem.theme.trSync
import com.puremail.core.model.FolderType
import com.puremail.core.model.MailFilter
import com.puremail.core.model.MailMessage
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private enum class BatchRiskAction {
    ARCHIVE,
    DELETE,
    PERMANENT_DELETE,
}

/**
 * 主收件箱页面：
 * - 顶部悬浮半透明渐隐层，向下滑动时呈现毛玻璃透出层次；
 * - 右上角菜单仅保留「附件」「编辑」「设置」三项；
 * - 长按不松手直接上下滑动即可连续多选，编辑态左侧勾选区也支持连续滑选；
 * - 编辑态/搜索态下系统侧滑返回优先退出编辑或收起搜索，不直接退出应用。
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun InboxScreen(
    uiState: PureMailUiState,
    isSyncing: Boolean,
    isLoadingOlder: Boolean = false,
    onRefresh: () -> Unit,
    onLoadOlderMessages: () -> Unit = {},
    onOpenDrawer: () -> Unit,
    onToggleSearch: (Boolean) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onToggleUnread: () -> Unit,
    onToggleStarred: () -> Unit,
    onToggleAttachment: () -> Unit,
    onOpenFilterSheet: () -> Unit,
    onMessageClick: (Long) -> Unit,
    onToggleMessageStar: (Long) -> Unit,
    onSwipeToggleRead: (Long, Boolean) -> Unit = { _, _ -> },
    onSwipeDelete: (Long) -> Unit = {},
    onBatchMarkRead: (Set<Long>, Boolean) -> Unit,
    onBatchStar: (Set<Long>, Boolean) -> Unit,
    onBatchMove: (Set<Long>, Long, String) -> Unit = { _, _, _ -> },
    onBatchArchive: (Set<Long>) -> Unit,
    onBatchRestore: (Set<Long>) -> Unit = {},
    onBatchDelete: (Set<Long>) -> Unit,
    onBatchPermanentDelete: (Set<Long>) -> Unit = {},
    onComposeClick: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAttachments: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var moreMenuExpanded by remember { mutableStateOf(false) }
    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var pendingRiskAction by remember { mutableStateOf<BatchRiskAction?>(null) }
    var showMoveFolderDialog by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val pullToRefreshState = rememberPullToRefreshState()
    val haptic = LocalHapticFeedback.current
    var headerHeightPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val headerHeightDp = with(density) { headerHeightPx.toDp() }
    val bottomPullThresholdPx = with(density) { 48.dp.toPx() }

    val isInboxView = uiState.selectedFolderType == FolderType.INBOX
    val isSummaryView = uiState.selectedFolderType in setOf(
        FolderType.VIP,
        FolderType.STARRED,
        FolderType.UNREAD,
        FolderType.HAS_ATTACHMENT,
    )

    var pullUpDistancePx by remember { mutableFloatStateOf(0f) }

    // 仅收件箱允许最下方上滑滑出悬浮小圆圈，收回去就取消，悬空释放就加载更早的老邮件
    val bottomLoadMoreConnection = remember(isInboxView, isLoadingOlder, isSyncing, isSelectionMode) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                // 手指往下拉回去时，先优先收回底部悬浮小圆圈，避免误触发加载
                if (isInboxView && source == NestedScrollSource.UserInput && pullUpDistancePx > 0f && available.y > 0f) {
                    val consumedY = available.y.coerceAtMost(pullUpDistancePx)
                    pullUpDistancePx = (pullUpDistancePx - consumedY).coerceAtLeast(0f)
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (isInboxView && source == NestedScrollSource.UserInput && !isSelectionMode && !isLoadingOlder && !isSyncing) {
                    if (!listState.canScrollForward && available.y < 0f) {
                        pullUpDistancePx = (pullUpDistancePx + (-available.y)).coerceAtMost(bottomPullThresholdPx * 1.8f)
                    }
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (isInboxView && !isSelectionMode && !isLoadingOlder && !isSyncing && pullUpDistancePx >= bottomPullThresholdPx) {
                    pullUpDistancePx = 0f
                    onLoadOlderMessages()
                } else {
                    pullUpDistancePx = 0f
                }
                return Velocity.Zero
            }
        }
    }

    val isScrolled by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 10
        }
    }

    val appLang = LocalAppLanguage.current
    val groupedMessages = remember(uiState.visibleMessages, appLang) {
        groupMessagesByDateSection(uiState.visibleMessages).map { (rawSection, list) ->
            trSync(appLang, rawSection, rawSection) to list
        }
    }

    val activeFilterCount = remember(uiState.filter) { countActiveFilters(uiState.filter) }

    fun exitSelectionMode() {
        isSelectionMode = false
        selectedIds = emptySet()
    }

    fun toggleSelect(messageId: Long) {
        selectedIds = if (messageId in selectedIds) selectedIds - messageId else selectedIds + messageId
        if (selectedIds.isEmpty()) isSelectionMode = false
    }

    // 关键修复：编辑态下系统返回/侧滑返回退出编辑模式，不直接退出应用
    BackHandler(enabled = isSelectionMode) {
        exitSelectionMode()
    }

    // 搜索展开态下系统返回优先收起搜索栏
    BackHandler(enabled = !isSelectionMode && uiState.isSearchActive) {
        onToggleSearch(false)
    }

    var dragSelecting by remember { mutableStateOf(true) }
    var lastDraggedId by remember { mutableStateOf<Long?>(null) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(PureMailColors.CardSurface),
    ) {
        // 仅真实邮箱文件夹支持顶部下滑悬空刷新；VIP/星标/未读/含附件等汇总视图不触发服务器刷新
        PullToRefreshBox(
            state = pullToRefreshState,
            isRefreshing = !isSummaryView && isSyncing,
            onRefresh = { if (!isSummaryView) onRefresh() },
            modifier = Modifier.fillMaxSize(),
            indicator = {
                if (!isSummaryView) {
                    PullToRefreshDefaults.Indicator(
                        state = pullToRefreshState,
                        isRefreshing = isSyncing,
                        color = PureMailColors.PrimaryBlue,
                        containerColor = PureMailColors.CardSurface,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = if (headerHeightPx > 0) headerHeightDp + 6.dp else 132.dp),
                    )
                }
            },
        ) {
            if (groupedMessages.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(top = headerHeightDp, bottom = 32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (isSyncing) {
                            tr("正在同步邮箱邮件…", "Syncing emails…")
                        } else {
                            tr("当前文件夹暂无邮件，向下拉动可悬空刷新", "No emails here. Pull down to refresh.")
                        },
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
                            .nestedScroll(bottomLoadMoreConnection)
                            // 支持长按任意邮件后不松手直接上下拖动连续多选
                            .pointerInput(uiState.visibleMessages) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { startOffset ->
                                        val hitId = findHitLongKey(listState, startOffset.y)
                                        if (hitId != null) {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            isSelectionMode = true
                                            dragSelecting = hitId !in selectedIds
                                            lastDraggedId = hitId
                                            selectedIds = if (dragSelecting) {
                                                selectedIds + hitId
                                            } else {
                                                selectedIds - hitId
                                            }
                                        }
                                    },
                                    onDragEnd = { lastDraggedId = null },
                                    onDragCancel = { lastDraggedId = null },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        val hitId = findHitLongKey(listState, change.position.y)
                                        if (hitId != null && hitId != lastDraggedId) {
                                            lastDraggedId = hitId
                                            selectedIds = if (dragSelecting) {
                                                selectedIds + hitId
                                            } else {
                                                selectedIds - hitId
                                            }
                                        }
                                    },
                                )
                            },
                        contentPadding = PaddingValues(
                            top = if (headerHeightPx > 0) headerHeightDp else 128.dp,
                            bottom = if (isSelectionMode) 104.dp else 96.dp,
                        ),
                    ) {
                        groupedMessages.forEach { (sectionTitle, sectionMessages) ->
                            item(key = "header_$sectionTitle") {
                                DateSectionHeader(title = sectionTitle)
                            }
                            itemsIndexed(
                                items = sectionMessages,
                                key = { _, msg -> msg.id },
                            ) { index, message ->
                                val isSelected = message.id in selectedIds
                                val rowContent = @Composable {
                                    MessageListRow(
                                        message = message,
                                        showAvatar = uiState.settings.showAvatarInList,
                                        previewLines = uiState.settings.previewLines,
                                        showThreadBadge = uiState.settings.autoThreadMessages,
                                        isSelectionMode = isSelectionMode,
                                        isSelected = isSelected,
                                        onClick = {
                                            if (isSelectionMode) {
                                                toggleSelect(message.id)
                                            } else {
                                                onMessageClick(message.id)
                                            }
                                        },
                                        onToggleStar = { onToggleMessageStar(message.id) },
                                    )
                                }

                                if (isSelectionMode) {
                                    rowContent()
                                } else {
                                    PureMailSwipeActionRow(
                                        isRead = message.isRead,
                                        onToggleRead = { onSwipeToggleRead(message.id, !message.isRead) },
                                        onDelete = { onSwipeDelete(message.id) },
                                        content = rowContent,
                                    )
                                }
                                if (index < sectionMessages.lastIndex) {
                                    PureMailCardDivider(
                                        modifier = Modifier.padding(
                                            start = if (uiState.settings.showAvatarInList || isSelectionMode) 74.dp else 20.dp,
                                            end = 16.dp,
                                        ),
                                    )
                                }
                            }
                        }
                    }

                    // 编辑态下：左侧勾选列（64dp 宽）合并单击勾选 + 按住上下滑动连续多选，不再吞掉单击事件
                    if (isSelectionMode) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(top = headerHeightDp, bottom = 92.dp)
                                .width(64.dp)
                                .fillMaxHeight()
                                .pointerInput(uiState.visibleMessages, headerHeightPx) {
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        val startHitId = findHitLongKey(listState, down.position.y + headerHeightPx)
                                        var didDrag = false
                                        val targetSelectState = if (startHitId != null) startHitId !in selectedIds else true
                                        var lastHit = startHitId

                                        val completed = verticalDrag(down.id) { change ->
                                            if (!didDrag) {
                                                didDrag = true
                                                if (startHitId != null) {
                                                    selectedIds = if (targetSelectState) {
                                                        selectedIds + startHitId
                                                    } else {
                                                        selectedIds - startHitId
                                                    }
                                                }
                                            }
                                            change.consume()
                                            val hitId = findHitLongKey(listState, change.position.y + headerHeightPx)
                                            if (hitId != null && hitId != lastHit) {
                                                lastHit = hitId
                                                selectedIds = if (targetSelectState) {
                                                    selectedIds + hitId
                                                } else {
                                                    selectedIds - hitId
                                                }
                                            }
                                        }
                                        // 未触发拖动（即单击圆点）直接切换当前项勾选状态
                                        if (!didDrag && completed && startHitId != null) {
                                            toggleSelect(startHitId)
                                        }
                                    }
                                },
                        )
                    }
                }
            }
        }

        // 顶部悬浮半透明渐隐雾化栏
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
                .padding(bottom = 10.dp),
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
                            text = "已选 ${selectedIds.size} 项",
                            style = MaterialTheme.typography.titleLarge,
                            color = PureMailColors.TextPrimary,
                        )
                        Text(
                            text = tr("按住左侧勾选区上下滑动可连续多选", "Drag along left checkboxes to multi-select"),
                            style = MaterialTheme.typography.bodySmall,
                            color = PureMailColors.TextTertiary,
                        )
                    }
                    val allSelected = selectedIds.size == uiState.visibleMessages.size && uiState.visibleMessages.isNotEmpty()
                    TextButton(
                        onClick = {
                            selectedIds = if (allSelected) {
                                emptySet()
                            } else {
                                uiState.visibleMessages.map { it.id }.toSet()
                            }
                        },
                    ) {
                        Text(
                            text = if (allSelected) tr("取消全选", "Deselect All") else tr("全选", "Select All"),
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
                        icon = Icons.Rounded.Menu,
                        contentDescription = "打开抽屉",
                        onClick = onOpenDrawer,
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    val localizedFolderTitle = if (uiState.selectedFolderType == FolderType.CUSTOM) {
                        uiState.currentFolderTitle
                    } else {
                        trSync(appLang, uiState.currentFolderTitle, uiState.currentFolderTitle)
                    }
                    val localizedAccountTitle = if (uiState.selectedAccountId == null) {
                        tr("全部邮箱", "All Mailboxes")
                    } else {
                        uiState.currentAccountTitle
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = localizedFolderTitle,
                            style = MaterialTheme.typography.titleLarge,
                            color = PureMailColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = localizedAccountTitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = PureMailColors.TextTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Box {
                        FloatingCapsuleBar {
                            IconButton(onClick = { onToggleSearch(!uiState.isSearchActive) }) {
                                Icon(
                                    imageVector = if (uiState.isSearchActive) Icons.Rounded.Close else Icons.Rounded.Search,
                                    contentDescription = tr("搜索", "Search"),
                                    tint = PureMailColors.TextPrimary,
                                )
                            }
                            IconButton(onClick = { moreMenuExpanded = true }) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = tr("更多", "More"),
                                    tint = PureMailColors.TextPrimary,
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = moreMenuExpanded,
                            onDismissRequest = { moreMenuExpanded = false },
                            shape = RoundedCornerShape(16.dp),
                            containerColor = PureMailColors.CardSurface,
                        ) {
                            DropdownMenuItem(
                                text = { Text(tr("附件", "Attachments"), style = MaterialTheme.typography.bodyLarge) },
                                onClick = {
                                    moreMenuExpanded = false
                                    onOpenAttachments()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(tr("编辑", "Edit"), style = MaterialTheme.typography.bodyLarge) },
                                onClick = {
                                    moreMenuExpanded = false
                                    isSelectionMode = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(tr("设置", "Settings"), style = MaterialTheme.typography.bodyLarge) },
                                onClick = {
                                    moreMenuExpanded = false
                                    onOpenSettings()
                                },
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = uiState.isSearchActive) {
                    OutlinedTextField(
                        value = uiState.searchQuery,
                        onValueChange = onSearchQueryChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        placeholder = { Text(tr("搜索发件人、主题或正文摘要", "Search sender, subject or preview")) },
                        singleLine = true,
                        shape = PureMailShapes.PillCorner,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = PureMailColors.CanvasBg,
                            unfocusedContainerColor = PureMailColors.CanvasBg,
                            focusedBorderColor = PureMailColors.PrimaryBlue,
                            unfocusedBorderColor = Color.Transparent,
                        ),
                        trailingIcon = {
                            if (uiState.searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onSearchQueryChange("") }) {
                                    Icon(Icons.Rounded.Close, contentDescription = tr("清空", "Clear"))
                                }
                            }
                        },
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterPillChip(
                        label = tr("未读", "Unread"),
                        selected = uiState.filter.onlyUnread,
                        onClick = onToggleUnread,
                        unselectedColor = PureMailColors.CanvasBg.copy(alpha = 0.9f),
                        modifier = Modifier.weight(1f),
                    )
                    FilterPillChip(
                        label = tr("星标", "Starred"),
                        selected = uiState.filter.onlyStarred,
                        onClick = onToggleStarred,
                        unselectedColor = PureMailColors.CanvasBg.copy(alpha = 0.9f),
                        modifier = Modifier.weight(1f),
                    )
                    FilterPillChip(
                        label = tr("附件", "Attachments"),
                        selected = uiState.filter.onlyHasAttachment,
                        onClick = onToggleAttachment,
                        unselectedColor = PureMailColors.CanvasBg.copy(alpha = 0.9f),
                        modifier = Modifier.weight(1f),
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable(onClick = onOpenFilterSheet),
                    ) {
                        FilterFunnelButton(
                            hasActiveFilters = activeFilterCount > 0,
                            onClick = onOpenFilterSheet,
                        )
                        if (activeFilterCount > 0) {
                            Text(
                                text = activeFilterCount.toString(),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = PureMailColors.PrimaryBlue,
                            )
                        }
                    }
                }
            }
        }

        // 底部上滑悬浮小圆圈（与顶部下拉刷新球完全对称：滑出悬空释放即刷新，收回去即取消）
        if (isInboxView && !isSelectionMode && (isLoadingOlder || pullUpDistancePx > 2f)) {
            val progress = if (isLoadingOlder) {
                1f
            } else {
                (pullUpDistancePx / bottomPullThresholdPx).coerceIn(0f, 1.25f)
            }
            val liftDp = (progress.coerceAtMost(1.1f) * 32f).dp
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 16.dp + liftDp)
                    .size(40.dp)
                    .graphicsLayer {
                        val s = (0.55f + 0.45f * progress.coerceAtMost(1f))
                        scaleX = s
                        scaleY = s
                        alpha = progress.coerceIn(0f, 1f)
                    },
                shape = CircleShape,
                color = PureMailColors.CardSurface,
                shadowElevation = 6.dp,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isLoadingOlder) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.4.dp,
                            color = PureMailColors.PrimaryBlue,
                        )
                    } else {
                        // 对标图二顶部刷新球：纤细蓝色动态弧形进度圈
                        val arcColor = PureMailColors.PrimaryBlue.copy(alpha = (0.35f + 0.65f * progress.coerceAtMost(1f)))
                        val sweepAngle = (35f + 245f * progress.coerceAtMost(1f))
                        val startAngle = -90f + progress * 240f
                        Canvas(modifier = Modifier.size(18.dp)) {
                            drawArc(
                                color = arcColor,
                                startAngle = startAngle,
                                sweepAngle = sweepAngle,
                                useCenter = false,
                                style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round),
                            )
                        }
                    }
                }
            }
        }

        if (isSelectionMode) {
            val selectedMessages = remember(uiState.visibleMessages, selectedIds) {
                uiState.visibleMessages.filter { it.id in selectedIds }
            }
            val allSelectedStarred = selectedMessages.isNotEmpty() && selectedMessages.all { it.isStarred }
            val allSelectedRead = selectedMessages.isNotEmpty() && selectedMessages.all { it.isRead }
            val isTrashFolder = uiState.selectedFolderType == FolderType.TRASH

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
                    if (isTrashFolder) {
                        BatchActionItem(
                            icon = Icons.Rounded.RestoreFromTrash,
                            label = tr("撤销删除", "Restore"),
                            enabled = selectedIds.isNotEmpty(),
                            tint = PureMailColors.PrimaryBlue,
                        ) {
                            onBatchRestore(selectedIds)
                            exitSelectionMode()
                        }
                        BatchActionItem(
                            icon = Icons.Outlined.DriveFileMove,
                            label = tr("移动", "Move"),
                            enabled = selectedIds.isNotEmpty(),
                        ) {
                            showMoveFolderDialog = true
                        }
                        BatchActionItem(
                            icon = Icons.Outlined.DeleteOutline,
                            label = tr("彻底删除", "Delete Forever"),
                            enabled = selectedIds.isNotEmpty(),
                            tint = Color(0xFFD92D20),
                        ) {
                            pendingRiskAction = BatchRiskAction.PERMANENT_DELETE
                        }
                    } else {
                        BatchActionItem(
                            icon = Icons.Outlined.Drafts,
                            label = if (allSelectedRead) tr("标未读", "Unread") else tr("标已读", "Read"),
                            enabled = selectedIds.isNotEmpty(),
                        ) {
                            onBatchMarkRead(selectedIds, !allSelectedRead)
                            exitSelectionMode()
                        }
                        BatchActionItem(
                            icon = if (allSelectedStarred) Icons.Rounded.Star else Icons.Outlined.StarOutline,
                            label = if (allSelectedStarred) tr("取消星标", "Unstar") else tr("星标", "Star"),
                            enabled = selectedIds.isNotEmpty(),
                            tint = if (allSelectedStarred) Color(0xFFF5A623) else PureMailColors.TextPrimary,
                        ) {
                            onBatchStar(selectedIds, !allSelectedStarred)
                            exitSelectionMode()
                        }
                        BatchActionItem(
                            icon = Icons.Outlined.DriveFileMove,
                            label = tr("移动", "Move"),
                            enabled = selectedIds.isNotEmpty(),
                        ) {
                            showMoveFolderDialog = true
                        }
                        BatchActionItem(
                            icon = Icons.Outlined.Archive,
                            label = tr("归档", "Archive"),
                            enabled = selectedIds.isNotEmpty(),
                        ) {
                            pendingRiskAction = BatchRiskAction.ARCHIVE
                        }
                        BatchActionItem(
                            icon = Icons.Outlined.DeleteOutline,
                            label = tr("删除", "Delete"),
                            enabled = selectedIds.isNotEmpty(),
                            tint = Color(0xFFD92D20),
                        ) {
                            pendingRiskAction = BatchRiskAction.DELETE
                        }
                    }
                }
            }
        } else {
            PureMailComposeFab(
                onClick = onComposeClick,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 22.dp, bottom = 26.dp),
            )
        }
    }

    if (showMoveFolderDialog) {
        val movableFolders = remember(uiState.folders, uiState.selectedAccountId) {
            val stdTargets = uiState.folders.filter {
                it.accountId == null && it.type in setOf(
                    FolderType.INBOX,
                    FolderType.ARCHIVE,
                    FolderType.SPAM,
                    FolderType.TRASH,
                )
            }
            val customTargets = uiState.customFoldersForSelection
            stdTargets + customTargets
        }
        AlertDialog(
            onDismissRequest = { showMoveFolderDialog = false },
            title = { Text("移动到文件夹") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    movableFolders.forEach { folder ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onBatchMove(selectedIds, folder.id, folder.name)
                                    showMoveFolderDialog = false
                                    exitSelectionMode()
                                }
                                .padding(horizontal = 8.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Folder,
                                contentDescription = null,
                                tint = PureMailColors.PrimaryBlue,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = folder.name,
                                style = MaterialTheme.typography.bodyLarge,
                                color = PureMailColors.TextPrimary,
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showMoveFolderDialog = false }) {
                    Text("取消", color = PureMailColors.TextSecondary)
                }
            },
        )
    }

    pendingRiskAction?.let { action ->
        val isTrash = uiState.selectedFolderType == FolderType.TRASH
        val title = when (action) {
            BatchRiskAction.ARCHIVE -> "确认归档邮件"
            BatchRiskAction.PERMANENT_DELETE -> "确认彻底删除"
            BatchRiskAction.DELETE -> if (isTrash) "确认彻底删除" else "确认删除邮件"
        }
        val desc = when (action) {
            BatchRiskAction.ARCHIVE -> "确定将所选的 ${selectedIds.size} 封邮件移至「归档邮件」吗？"
            BatchRiskAction.PERMANENT_DELETE -> "确定彻底删除所选的 ${selectedIds.size} 封邮件吗？彻底删除后将无法恢复。"
            BatchRiskAction.DELETE -> if (isTrash) {
                "确定彻底删除所选的 ${selectedIds.size} 封邮件吗？彻底删除后将无法恢复。"
            } else {
                "确定将所选的 ${selectedIds.size} 封邮件移至「已删除邮件」吗？"
            }
        }
        AlertDialog(
            onDismissRequest = { pendingRiskAction = null },
            title = { Text(title) },
            text = { Text(desc) },
            confirmButton = {
                TextButton(
                    onClick = {
                        when (action) {
                            BatchRiskAction.ARCHIVE -> onBatchArchive(selectedIds)
                            BatchRiskAction.DELETE -> onBatchDelete(selectedIds)
                            BatchRiskAction.PERMANENT_DELETE -> onBatchPermanentDelete(selectedIds)
                        }
                        pendingRiskAction = null
                        exitSelectionMode()
                    },
                ) {
                    val isDestructive = action == BatchRiskAction.DELETE || action == BatchRiskAction.PERMANENT_DELETE
                    Text(
                        text = if (action == BatchRiskAction.PERMANENT_DELETE) "彻底删除" else if (isDestructive) "确认删除" else "确认归档",
                        color = if (isDestructive) Color(0xFFD92D20) else PureMailColors.PrimaryBlue,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRiskAction = null }) {
                    Text("取消", color = PureMailColors.TextSecondary)
                }
            },
        )
    }
}

/**
 * 统一防抖跟手滑动组件：
 * - 越过阈值瞬间仅震动 1 次并切换为就绪状态，按住悬空绝不重复触发/震动；
 * - 拖回阈值内自动取消就绪；
 * - 仅在越过阈值后松手才真正执行标已读/未读或删除。
 */
@Composable
private fun PureMailSwipeActionRow(
    isRead: Boolean,
    onToggleRead: () -> Unit,
    onDelete: () -> Unit,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val thresholdPx = with(density) { 74.dp.toPx() }
    val cancelThresholdPx = thresholdPx * 0.80f
    val maxOffsetPx = with(density) { 112.dp.toPx() }

    val offsetX = remember { Animatable(0f) }
    var armedDir by remember { mutableIntStateOf(0) } // 0=未就绪, 1=右滑标已读/未读, -1=左滑删除

    val latestToggleRead by rememberUpdatedState(onToggleRead)
    val latestDelete by rememberUpdatedState(onDelete)

    val draggableState = rememberDraggableState { delta ->
        val rawNext = offsetX.value + delta
        // 超过阈值后施加阻尼，防止滑过头，同时保留跟手悬空感
        val damped = if (abs(rawNext) > thresholdPx) {
            val overflow = abs(rawNext) - thresholdPx
            val sign = if (rawNext >= 0f) 1f else -1f
            sign * (thresholdPx + overflow * 0.35f)
        } else {
            rawNext
        }.coerceIn(-maxOffsetPx, maxOffsetPx)

        scope.launch {
            offsetX.snapTo(damped)
        }

        if (damped >= thresholdPx && armedDir != 1) {
            armedDir = 1
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        } else if (damped <= -thresholdPx && armedDir != -1) {
            armedDir = -1
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        } else if (abs(damped) < cancelThresholdPx && armedDir != 0) {
            armedDir = 0
        }
    }

    val currentOffset = offsetX.value
    val isRight = currentOffset > 0f
    val isLeft = currentOffset < 0f
    val iconScale by animateFloatAsState(
        targetValue = if (armedDir != 0) 1.18f else 0.92f,
        label = "swipe_icon_scale",
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .draggable(
                state = draggableState,
                orientation = Orientation.Horizontal,
                onDragStopped = {
                    val trigger = armedDir
                    armedDir = 0
                    if (trigger == 1) {
                        latestToggleRead()
                    } else if (trigger == -1) {
                        latestDelete()
                    }
                    scope.launch {
                        offsetX.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        )
                    }
                },
            ),
    ) {
        if (isRight || isLeft) {
            val bgColor = when {
                isRight && armedDir == 1 -> PureMailColors.PrimaryBlue
                isRight -> PureMailColors.PrimaryBlue.copy(alpha = 0.72f)
                isLeft && armedDir == -1 -> Color(0xFFD92D20)
                else -> Color(0xFFD92D20).copy(alpha = 0.72f)
            }
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(bgColor)
                    .padding(horizontal = 24.dp),
                contentAlignment = if (isRight) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                if (isRight) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.graphicsLayer {
                            scaleX = iconScale
                            scaleY = iconScale
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Drafts,
                            contentDescription = null,
                            tint = Color.White,
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = when {
                                armedDir == 1 && isRead -> tr("松手标为未读", "Release to Unread")
                                armedDir == 1 -> tr("松手标为已读", "Release to Read")
                                isRead -> tr("标为未读", "Mark Unread")
                                else -> tr("标为已读", "Mark Read")
                            },
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.graphicsLayer {
                            scaleX = iconScale
                            scaleY = iconScale
                        },
                    ) {
                        Text(
                            text = if (armedDir == -1) tr("松手删除", "Release to Delete") else tr("删除", "Delete"),
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = null,
                            tint = Color.White,
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .offset { IntOffset(currentOffset.roundToInt(), 0) }
                .background(PureMailColors.CardSurface),
        ) {
            content()
        }
    }
}

/**
 * 修正带 contentPadding 的 LazyColumn 坐标命中计算：
 * touchY 为相对 LazyColumn 顶部偏移，叠加 viewportStartOffset 映射到 item.offset 坐标系。
 */
private fun findHitLongKey(listState: LazyListState, touchY: Float): Long? {
    val contentY = touchY.toInt() + listState.layoutInfo.viewportStartOffset
    return listState.layoutInfo.visibleItemsInfo
        .firstOrNull { item ->
            item.key is Long && contentY in item.offset..(item.offset + item.size)
        }?.key as? Long
}

@Composable
private fun BatchActionItem(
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
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = resolvedTint,
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = resolvedTint,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageListRow(
    message: MailMessage,
    showAvatar: Boolean,
    previewLines: Int,
    showThreadBadge: Boolean,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onToggleStar: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isSelected) PureMailColors.PrimaryBlueSoft.copy(alpha = 0.55f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        if (isSelectionMode) {
            Box(
                modifier = Modifier.size(44.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = if (isSelected) "已选中" else "未选中",
                    tint = if (isSelected) PureMailColors.PrimaryBlue else PureMailColors.TextTertiary,
                    modifier = Modifier.size(24.dp),
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
        } else if (showAvatar) {
            LetterAvatar(
                name = message.senderName,
                seedKey = message.senderEmail,
                size = 44.dp,
            )
            Spacer(modifier = Modifier.width(14.dp))
        }

        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = message.senderName,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (message.isRead) FontWeight.Medium else FontWeight.Bold,
                    color = PureMailColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = formatMessageTime(message.timestampMillis),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (message.isRead) PureMailColors.TextTertiary else PureMailColors.TextSecondary,
                )
                // 未读邮件右上角蓝点标记（无论是否开启头像均清晰可见）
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
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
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
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Rounded.AttachFile,
                        contentDescription = "含附件",
                        tint = PureMailColors.TextTertiary,
                        modifier = Modifier.size(15.dp),
                    )
                }
                if (message.isStarred) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Rounded.Star,
                        contentDescription = "已星标",
                        tint = Color(0xFFF5A623),
                        modifier = Modifier
                            .size(16.dp)
                            .clickable(onClick = onToggleStar),
                    )
                }
                if (showThreadBadge && message.threadCount > 1) {
                    Spacer(modifier = Modifier.width(6.dp))
                    ThreadCountBadge(count = message.threadCount)
                }
            }

            if (message.preview.isNotBlank()) {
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
    }
}

private fun countActiveFilters(filter: MailFilter): Int {
    var count = 0
    if (filter.onlyUnread) count++
    if (filter.onlyStarred) count++
    if (filter.onlyHasAttachment) count++
    count += filter.deliveryTypes.size
    if (filter.onlyVipSenders) count++
    if (filter.onlyCalendarInvites) count++
    count += filter.selectedAccountIds.size
    return count
}

private fun groupMessagesByDateSection(messages: List<MailMessage>): List<Pair<String, List<MailMessage>>> {
    val todayStart = startOfDayMillis(0)
    val yesterdayStart = startOfDayMillis(1)

    val buckets = linkedMapOf<String, MutableList<MailMessage>>()
    messages.forEach { msg ->
        val label = when {
            msg.timestampMillis >= todayStart -> "今天"
            msg.timestampMillis >= yesterdayStart -> "昨天"
            else -> "更早"
        }
        buckets.getOrPut(label) { mutableListOf() }.add(msg)
    }
    return buckets.entries.map { it.key to it.value }
}

private fun startOfDayMillis(daysAgo: Int): Long = Calendar.getInstance().apply {
    add(Calendar.DAY_OF_YEAR, -daysAgo)
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

private fun formatMessageTime(timestampMillis: Long): String {
    val todayStart = startOfDayMillis(0)
    val nowYear = Calendar.getInstance().get(Calendar.YEAR)
    val msgYear = Calendar.getInstance().apply { timeInMillis = timestampMillis }.get(Calendar.YEAR)
    val pattern = when {
        timestampMillis >= todayStart -> "HH:mm"
        msgYear != nowYear -> "yyyy/MM/dd"
        else -> "MM/dd"
    }
    return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(timestampMillis))
}
