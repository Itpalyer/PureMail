package com.puremail.app.ui.calendar

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.puremail.core.database.entity.CalendarEventEntity
import com.puremail.core.database.entity.SyncProfileEntity
import com.puremail.core.designsystem.component.FilterPillChip
import com.puremail.core.designsystem.component.FloatingCapsuleBar
import com.puremail.core.designsystem.component.FloatingCircleButton
import com.puremail.core.designsystem.component.PureMailCard
import com.puremail.core.designsystem.component.PureMailCardDivider
import com.puremail.core.designsystem.component.PureMailGroupedCard
import com.puremail.core.designsystem.theme.PureMailColors
import com.puremail.core.designsystem.theme.PureMailShapes
import com.puremail.core.designsystem.theme.tr
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * PureMail 独立日历与任务页面：
 * - 完整月历视图 + 当日日程 / 全部任务切换；
 * - 支持自定义日程与待办任务（增删改、完成打勾）；
 * - 支持手机系统日历双向同步（读入手机日历 & 推送本地日程到手机）；
 * - 支持 Exchange EWS 与 CalDAV/CardDAV 账号配置与日程联系人同步。
 */
@Composable
fun CalendarScreen(
    events: List<CalendarEventEntity>,
    syncProfiles: List<SyncProfileEntity>,
    hasCalendarPermission: Boolean,
    onClose: () -> Unit,
    onSaveEvent: (CalendarEventEntity, syncToPhone: Boolean) -> Unit,
    onToggleTaskCompleted: (Long, Boolean) -> Unit,
    onDeleteEvent: (Long) -> Unit,
    onExportEventToPhone: (CalendarEventEntity) -> Unit,
    onImportFromPhoneCalendar: () -> Unit,
    onExportToPhoneCalendar: () -> Unit,
    onSyncPhoneCalendarBidirectional: () -> Unit,
    onAddSyncProfile: (name: String, protocol: String, serverUrl: String, username: String, password: String, syncCalendar: Boolean, syncContacts: Boolean) -> Unit,
    onSyncProfileNow: (Long) -> Unit,
    onDeleteSyncProfile: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val todayCal = remember { Calendar.getInstance() }
    var displayYear by remember { mutableIntStateOf(todayCal.get(Calendar.YEAR)) }
    var displayMonth by remember { mutableIntStateOf(todayCal.get(Calendar.MONTH)) }
    var selectedDateMillis by remember { mutableStateOf(startOfDay(todayCal.timeInMillis)) }
    var activeTab by remember { mutableIntStateOf(0) } // 0 = 当日日程, 1 = 全部任务

    var editingEvent by remember { mutableStateOf<CalendarEventEntity?>(null) }
    var showEventDialog by remember { mutableStateOf(false) }
    var showSyncProfileDialog by remember { mutableStateOf(false) }
    var showPhoneSyncDirectionDialog by remember { mutableStateOf(false) }

    var pendingPhoneSyncAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        val ok = grants[Manifest.permission.READ_CALENDAR] == true &&
            grants[Manifest.permission.WRITE_CALENDAR] == true
        if (ok) {
            pendingPhoneSyncAction?.invoke()
        }
        pendingPhoneSyncAction = null
    }

    fun runWithCalendarPermission(action: () -> Unit) {
        if (hasCalendarPermission) {
            action()
        } else {
            pendingPhoneSyncAction = action
            permissionLauncher.launch(
                arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR),
            )
        }
    }

    val dayStart = selectedDateMillis
    val dayEnd = dayStart + 24L * 3600L * 1000L - 1L
    val dayEvents = remember(events, dayStart, dayEnd) {
        events.filter { ev ->
            ev.startMillis <= dayEnd && ev.endMillis >= dayStart
        }.sortedBy { it.startMillis }
    }
    val allTasks = remember(events) {
        events.filter { it.isTask }.sortedWith(compareBy<CalendarEventEntity> { it.isCompleted }.thenBy { it.startMillis })
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(PureMailColors.CanvasBg),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 顶部悬浮栏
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
                Text(
                    text = tr("日历", "Calendar"),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,
                    color = PureMailColors.TextPrimary,
                )
                FloatingCapsuleBar {
                    IconButton(
                        onClick = {
                            val now = Calendar.getInstance()
                            displayYear = now.get(Calendar.YEAR)
                            displayMonth = now.get(Calendar.MONTH)
                            selectedDateMillis = startOfDay(now.timeInMillis)
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Today,
                            contentDescription = tr("今天", "Today"),
                            tint = PureMailColors.TextPrimary,
                        )
                    }
                    IconButton(onClick = { showPhoneSyncDirectionDialog = true }) {
                        Icon(
                            imageVector = Icons.Outlined.PhoneAndroid,
                            contentDescription = tr("同步手机日历", "Sync Phone Calendar"),
                            tint = PureMailColors.PrimaryBlue,
                        )
                    }
                    IconButton(onClick = { showSyncProfileDialog = true }) {
                        Icon(
                            imageVector = Icons.Outlined.CloudSync,
                            contentDescription = tr("Exchange / CalDAV 同步", "Exchange / CalDAV Sync"),
                            tint = PureMailColors.TextPrimary,
                        )
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // 月历卡片
                item {
                    MonthCalendarCard(
                        year = displayYear,
                        month = displayMonth,
                        selectedDayStart = selectedDateMillis,
                        events = events,
                        onPrevMonth = {
                            if (displayMonth == 0) {
                                displayMonth = 11
                                displayYear--
                            } else {
                                displayMonth--
                            }
                        },
                        onNextMonth = {
                            if (displayMonth == 11) {
                                displayMonth = 0
                                displayYear++
                            } else {
                                displayMonth++
                            }
                        },
                        onSelectDay = { millis ->
                            selectedDateMillis = millis
                        },
                    )
                }

                // 视图切换胶囊
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        FilterPillChip(
                            label = "${tr("当日日程", "Day Schedule")} (${dayEvents.size})",
                            selected = activeTab == 0,
                            onClick = { activeTab = 0 },
                            modifier = Modifier.weight(1f),
                        )
                        FilterPillChip(
                            label = "${tr("全部任务", "All Tasks")} (${allTasks.size})",
                            selected = activeTab == 1,
                            onClick = { activeTab = 1 },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                val listItems = if (activeTab == 0) dayEvents else allTasks
                if (listItems.isEmpty()) {
                    item {
                        PureMailCard {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 36.dp, horizontal = 20.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = if (activeTab == 0) {
                                        tr("当天暂无日程安排，点击右下角 + 添加任务或同步手机日历", "No events today. Tap + to add or sync phone calendar.")
                                    } else {
                                        tr("暂无自定义任务，点击右下角 + 创建任务", "No tasks yet. Tap + to create one.")
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = PureMailColors.TextTertiary,
                                )
                            }
                        }
                    }
                } else {
                    items(listItems, key = { it.id }) { ev ->
                        CalendarEventRowCard(
                            event = ev,
                            onClick = {
                                editingEvent = ev
                                showEventDialog = true
                            },
                            onToggleComplete = { checked ->
                                onToggleTaskCompleted(ev.id, checked)
                            },
                            onSyncToPhone = {
                                runWithCalendarPermission { onExportEventToPhone(ev) }
                            },
                            onDelete = { onDeleteEvent(ev.id) },
                        )
                    }
                }
            }
        }

        // 右下角新建蓝圆 FAB
        Surface(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 22.dp, bottom = 26.dp)
                .size(56.dp)
                .clip(CircleShape)
                .clickable {
                    editingEvent = null
                    showEventDialog = true
                },
            shape = CircleShape,
            color = PureMailColors.PrimaryBlue,
            shadowElevation = 6.dp,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = tr("新建日程 / 任务", "New Event / Task"),
                    tint = PureMailColors.OnPrimary,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
    }

    if (showEventDialog) {
        EventEditorDialog(
            initial = editingEvent,
            defaultDayStart = selectedDateMillis,
            onDismiss = { showEventDialog = false },
            onConfirm = { entity, syncToPhone ->
                if (syncToPhone) {
                    runWithCalendarPermission { onSaveEvent(entity, true) }
                } else {
                    onSaveEvent(entity, false)
                }
                showEventDialog = false
            },
        )
    }

    if (showSyncProfileDialog) {
        ExternalSyncProfilesDialog(
            profiles = syncProfiles,
            onDismiss = { showSyncProfileDialog = false },
            onAddProfile = onAddSyncProfile,
            onSyncProfileNow = onSyncProfileNow,
            onDeleteProfile = onDeleteSyncProfile,
        )
    }

    if (showPhoneSyncDirectionDialog) {
        PhoneCalendarSyncDirectionDialog(
            onDismiss = { showPhoneSyncDirectionDialog = false },
            onImportFromPhone = {
                showPhoneSyncDirectionDialog = false
                runWithCalendarPermission { onImportFromPhoneCalendar() }
            },
            onExportToPhone = {
                showPhoneSyncDirectionDialog = false
                runWithCalendarPermission { onExportToPhoneCalendar() }
            },
            onBidirectionalSync = {
                showPhoneSyncDirectionDialog = false
                runWithCalendarPermission { onSyncPhoneCalendarBidirectional() }
            },
        )
    }
}

@Composable
private fun PhoneCalendarSyncDirectionDialog(
    onDismiss: () -> Unit,
    onImportFromPhone: () -> Unit,
    onExportToPhone: () -> Unit,
    onBidirectionalSync: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("同步手机日历", "Sync Phone Calendar")) },
        text = {
            PureMailGroupedCard {
                PhoneSyncOptionRow(
                    icon = Icons.Outlined.FileDownload,
                    title = "从手机日历同步到 PureMail",
                    subtitle = "读取手机系统日历中的日程并导入本地",
                    onClick = onImportFromPhone,
                )
                PureMailCardDivider(modifier = Modifier.padding(horizontal = 14.dp))
                PhoneSyncOptionRow(
                    icon = Icons.Outlined.FileUpload,
                    title = "从 PureMail 同步到手机日历",
                    subtitle = "将本地未同步的日程与任务推送到手机系统日历",
                    onClick = onExportToPhone,
                )
                PureMailCardDivider(modifier = Modifier.padding(horizontal = 14.dp))
                PhoneSyncOptionRow(
                    icon = Icons.Rounded.Sync,
                    title = "双向同步",
                    subtitle = "同时从手机日历导入并推送本地日程",
                    onClick = onBidirectionalSync,
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("取消", "Cancel")) }
        },
    )
}

@Composable
private fun PhoneSyncOptionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = PureMailColors.PrimaryBlue,
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = PureMailColors.TextPrimary,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = PureMailColors.TextTertiary,
            )
        }
    }
}

@Composable
private fun MonthCalendarCard(
    year: Int,
    month: Int,
    selectedDayStart: Long,
    events: List<CalendarEventEntity>,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectDay: (Long) -> Unit,
) {
    val monthHeader = remember(year, month) {
        val cal = Calendar.getInstance().apply { set(year, month, 1) }
        SimpleDateFormat("yyyy年 MM月", Locale.getDefault()).format(cal.time)
    }
    val todayStart = remember { startOfDay(System.currentTimeMillis()) }

    val gridCells = remember(year, month) {
        val cal = Calendar.getInstance().apply {
            set(year, month, 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val firstDayOfWeek = cal.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY
        val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val cells = mutableListOf<Long?>()
        repeat(firstDayOfWeek) { cells.add(null) }
        for (d in 1..daysInMonth) {
            cal.set(Calendar.DAY_OF_MONTH, d)
            cells.add(startOfDay(cal.timeInMillis))
        }
        while (cells.size % 7 != 0) cells.add(null)
        cells
    }

    val eventDays = remember(events, year, month) {
        events.map { startOfDay(it.startMillis) }.toHashSet()
    }

    PureMailCard {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onPrevMonth) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = null)
                }
                Text(
                    text = monthHeader,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = PureMailColors.TextPrimary,
                )
                IconButton(onClick = onNextMonth) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null)
                }
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                val weekLabels = listOf("日", "一", "二", "三", "四", "五", "六")
                weekLabels.forEach { label ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = PureMailColors.TextTertiary,
                        )
                    }
                }
            }

            gridCells.chunked(7).forEach { week ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    week.forEach { dayMillis ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1.08f)
                                .padding(2.dp)
                                .clip(CircleShape)
                                .then(
                                    if (dayMillis != null) {
                                        Modifier.clickable { onSelectDay(dayMillis) }
                                    } else {
                                        Modifier
                                    },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (dayMillis != null) {
                                val isSelected = dayMillis == selectedDayStart
                                val isToday = dayMillis == todayStart
                                val hasEvents = dayMillis in eventDays
                                val dayNum = Calendar.getInstance().apply { timeInMillis = dayMillis }.get(Calendar.DAY_OF_MONTH)

                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .background(
                                                when {
                                                    isSelected -> PureMailColors.PrimaryBlue
                                                    isToday -> PureMailColors.PrimaryBlueSoft
                                                    else -> Color.Transparent
                                                },
                                            )
                                            .then(
                                                if (isToday && !isSelected) {
                                                    Modifier.border(1.dp, PureMailColors.PrimaryBlue, CircleShape)
                                                } else {
                                                    Modifier
                                                },
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = dayNum.toString(),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal,
                                            color = when {
                                                isSelected -> PureMailColors.OnPrimary
                                                isToday -> PureMailColors.PrimaryBlue
                                                else -> PureMailColors.TextPrimary
                                            },
                                        )
                                    }
                                    if (hasEvents) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Box(
                                            modifier = Modifier
                                                .size(4.dp)
                                                .background(PureMailColors.PrimaryBlue, CircleShape),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarEventRowCard(
    event: CalendarEventEntity,
    onClick: () -> Unit,
    onToggleComplete: (Boolean) -> Unit,
    onSyncToPhone: () -> Unit,
    onDelete: () -> Unit,
) {
    val timeText = remember(event.startMillis, event.endMillis, event.isAllDay) {
        if (event.isAllDay) {
            "全天"
        } else {
            val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
            "${fmt.format(Date(event.startMillis))} - ${fmt.format(Date(event.endMillis))}"
        }
    }
    val sourceBadge = when (event.sourceType.uppercase()) {
        "PHONE" -> "手机日历"
        "EXCHANGE" -> "Exchange"
        "CALDAV" -> "CalDAV"
        else -> if (event.isTask) "任务" else "本地日程"
    }
    val accent = runCatching { Color(android.graphics.Color.parseColor(event.colorHex)) }
        .getOrDefault(PureMailColors.PrimaryBlue)

    PureMailCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (event.isTask) {
                IconButton(
                    onClick = { onToggleComplete(!event.isCompleted) },
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = if (event.isCompleted) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = null,
                        tint = if (event.isCompleted) PureMailColors.PrimaryBlue else PureMailColors.TextTertiary,
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
            } else {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(38.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(accent),
                )
                Spacer(modifier = Modifier.width(12.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = event.title,
                        modifier = Modifier.weight(1f, fill = false),
                        style = MaterialTheme.typography.titleMedium,
                        color = if (event.isCompleted) PureMailColors.TextTertiary else PureMailColors.TextPrimary,
                        textDecoration = if (event.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = PureMailColors.ChipUnselectedBg,
                    ) {
                        Text(
                            text = sourceBadge,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = PureMailColors.TextSecondary,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = buildString {
                        append(timeText)
                        if (event.location.isNotBlank()) append(" · ").append(event.location)
                        if (event.systemEventId != null) append(" · 已同步手机")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = PureMailColors.TextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (event.description.isNotBlank()) {
                    Text(
                        text = event.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = PureMailColors.TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (event.systemEventId == null) {
                IconButton(onClick = onSyncToPhone) {
                    Icon(
                        imageVector = Icons.Outlined.EventAvailable,
                        contentDescription = "推送至手机日历",
                        tint = PureMailColors.PrimaryBlue,
                    )
                }
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "删除",
                    tint = PureMailColors.TextTertiary,
                )
            }
        }
    }
}

@Composable
private fun EventEditorDialog(
    initial: CalendarEventEntity?,
    defaultDayStart: Long,
    onDismiss: () -> Unit,
    onConfirm: (CalendarEventEntity, syncToPhone: Boolean) -> Unit,
) {
    var title by remember { mutableStateOf(initial?.title.orEmpty()) }
    var description by remember { mutableStateOf(initial?.description.orEmpty()) }
    var location by remember { mutableStateOf(initial?.location.orEmpty()) }
    var isTask by remember { mutableStateOf(initial?.isTask ?: false) }
    var isAllDay by remember { mutableStateOf(initial?.isAllDay ?: false) }
    var startHourText by remember {
        val h = if (initial != null) {
            Calendar.getInstance().apply { timeInMillis = initial.startMillis }.get(Calendar.HOUR_OF_DAY)
        } else {
            9
        }
        mutableStateOf(h.toString().padStart(2, '0'))
    }
    var startMinText by remember {
        val m = if (initial != null) {
            Calendar.getInstance().apply { timeInMillis = initial.startMillis }.get(Calendar.MINUTE)
        } else {
            0
        }
        mutableStateOf(m.toString().padStart(2, '0'))
    }
    var durationHoursText by remember {
        val dur = if (initial != null && initial.endMillis > initial.startMillis) {
            ((initial.endMillis - initial.startMillis) / 3600_000L).coerceAtLeast(1L)
        } else {
            1L
        }
        mutableStateOf(dur.toString())
    }
    var syncToPhone by remember { mutableStateOf(initial?.systemEventId != null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) tr("新建日程 / 任务", "New Event / Task") else "编辑日程 / 任务") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterPillChip(
                        label = "日程",
                        selected = !isTask,
                        onClick = { isTask = false },
                        modifier = Modifier.weight(1f),
                    )
                    FilterPillChip(
                        label = "待办任务",
                        selected = isTask,
                        onClick = { isTask = true },
                        modifier = Modifier.weight(1f),
                    )
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("标题") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("全天", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = isAllDay, onCheckedChange = { isAllDay = it })
                }
                if (!isAllDay) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = startHourText,
                            onValueChange = { startHourText = it.filter { c -> c.isDigit() }.take(2) },
                            label = { Text("时") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = startMinText,
                            onValueChange = { startMinText = it.filter { c -> c.isDigit() }.take(2) },
                            label = { Text("分") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = durationHoursText,
                            onValueChange = { durationHoursText = it.filter { c -> c.isDigit() }.take(2) },
                            label = { Text("时长(h)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = { Text("地点（可选）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("备注（可选）") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("同步到手机系统日历", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = syncToPhone, onCheckedChange = { syncToPhone = it })
                }
            }
        },
        confirmButton = {
            Button(
                enabled = title.isNotBlank(),
                onClick = {
                    val baseDay = initial?.let { startOfDay(it.startMillis) } ?: defaultDayStart
                    val cal = Calendar.getInstance().apply {
                        timeInMillis = baseDay
                        if (!isAllDay) {
                            set(Calendar.HOUR_OF_DAY, (startHourText.toIntOrNull() ?: 9).coerceIn(0, 23))
                            set(Calendar.MINUTE, (startMinText.toIntOrNull() ?: 0).coerceIn(0, 59))
                        }
                    }
                    val startMs = cal.timeInMillis
                    val endMs = if (isAllDay) {
                        baseDay + 24L * 3600L * 1000L - 1000L
                    } else {
                        val hours = (durationHoursText.toIntOrNull() ?: 1).coerceIn(1, 24)
                        startMs + hours * 3600_000L
                    }
                    val entity = (initial ?: CalendarEventEntity(
                        title = title.trim(),
                        startMillis = startMs,
                        endMillis = endMs,
                    )).copy(
                        title = title.trim(),
                        description = description.trim(),
                        location = location.trim(),
                        startMillis = startMs,
                        endMillis = endMs,
                        isAllDay = isAllDay,
                        isTask = isTask,
                        colorHex = if (isTask) "#7C3AED" else "#1677FF",
                        updatedAtMillis = System.currentTimeMillis(),
                    )
                    onConfirm(entity, syncToPhone)
                },
            ) {
                Text(tr("保存", "Save"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("取消", "Cancel")) }
        },
    )
}

@Composable
fun ExternalSyncProfilesDialog(
    profiles: List<SyncProfileEntity>,
    onDismiss: () -> Unit,
    onAddProfile: (name: String, protocol: String, serverUrl: String, username: String, password: String, syncCalendar: Boolean, syncContacts: Boolean) -> Unit,
    onSyncProfileNow: (Long) -> Unit,
    onDeleteProfile: (Long) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var protocol by remember { mutableStateOf("EXCHANGE_EWS") }
    var serverUrl by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var syncCal by remember { mutableStateOf(true) }
    var syncContacts by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Exchange / CalDAV / CardDAV 同步") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (profiles.isNotEmpty()) {
                    Text("已配置同步源", style = MaterialTheme.typography.labelLarge, color = PureMailColors.TextSecondary)
                    PureMailGroupedCard {
                        profiles.forEachIndexed { idx, profile ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(profile.name, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "${profile.protocol} · ${profile.username}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = PureMailColors.TextTertiary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (!profile.lastError.isNullOrBlank()) {
                                        Text(
                                            text = profile.lastError.orEmpty(),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFFD92D20),
                                            maxLines = 2,
                                        )
                                    } else if (profile.lastSyncedMillis > 0L) {
                                        val timeStr = SimpleDateFormat("MM/dd HH:mm", Locale.getDefault())
                                            .format(Date(profile.lastSyncedMillis))
                                        Text(
                                            text = "上次同步：$timeStr",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFF1E8E5A),
                                        )
                                    }
                                }
                                IconButton(onClick = { onSyncProfileNow(profile.id) }) {
                                    Icon(Icons.Rounded.Sync, contentDescription = "立即同步", tint = PureMailColors.PrimaryBlue)
                                }
                                IconButton(onClick = { onDeleteProfile(profile.id) }) {
                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "删除", tint = PureMailColors.TextTertiary)
                                }
                            }
                            if (idx < profiles.lastIndex) {
                                PureMailCardDivider(modifier = Modifier.padding(horizontal = 12.dp))
                            }
                        }
                    }
                }

                Text("添加新同步服务器", style = MaterialTheme.typography.labelLarge, color = PureMailColors.TextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterPillChip(
                        label = "Exchange",
                        selected = protocol == "EXCHANGE_EWS",
                        onClick = { protocol = "EXCHANGE_EWS" },
                        modifier = Modifier.weight(1f),
                    )
                    FilterPillChip(
                        label = "CalDAV",
                        selected = protocol == "CALDAV",
                        onClick = { protocol = "CALDAV" },
                        modifier = Modifier.weight(1f),
                    )
                    FilterPillChip(
                        label = "CardDAV",
                        selected = protocol == "CARDDAV",
                        onClick = { protocol = "CARDDAV" },
                        modifier = Modifier.weight(1f),
                    )
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("备注名称（如：公司 Exchange）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = serverUrl,
                    onValueChange = { serverUrl = it },
                    label = {
                        Text(
                            when (protocol) {
                                "EXCHANGE_EWS" -> "EWS 地址（如 https://mail.company.com）"
                                "CALDAV" -> "CalDAV 日历集合 URL"
                                else -> "CardDAV 通讯录集合 URL"
                            },
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("账号 / 域用户名") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("密码 / 授权码") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (protocol == "EXCHANGE_EWS") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("同步日历", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = syncCal, onCheckedChange = { syncCal = it })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("同步企业联系人", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = syncContacts, onCheckedChange = { syncContacts = it })
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = serverUrl.isNotBlank() && username.isNotBlank() && password.isNotBlank(),
                onClick = {
                    val effectiveCal = if (protocol == "CALDAV") true else if (protocol == "CARDDAV") false else syncCal
                    val effectiveContacts = if (protocol == "CARDDAV") true else if (protocol == "CALDAV") false else syncContacts
                    onAddProfile(
                        name.ifBlank { protocol },
                        protocol,
                        serverUrl.trim(),
                        username.trim(),
                        password,
                        effectiveCal,
                        effectiveContacts,
                    )
                    name = ""
                    serverUrl = ""
                    username = ""
                    password = ""
                },
            ) {
                Text("保存并同步")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("关闭", "Close")) }
        },
    )
}

private fun startOfDay(millis: Long): Long = Calendar.getInstance().apply {
    timeInMillis = millis
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis
