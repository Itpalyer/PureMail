package com.puremail.app.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.puremail.app.data.ai.AiApiConfig
import com.puremail.app.data.ai.AiProvider
import com.puremail.app.data.mock.MessageThreadingMode
import com.puremail.app.data.update.UpdateCheckResult
import com.puremail.app.ui.state.PureMailUiState
import com.puremail.core.designsystem.component.FilterPillChip
import com.puremail.core.designsystem.component.FloatingCircleButton
import com.puremail.core.designsystem.component.LetterAvatar
import com.puremail.core.designsystem.component.PureMailBottomSheet
import com.puremail.core.designsystem.component.PureMailCardDivider
import com.puremail.core.designsystem.component.PureMailGroupedCard
import com.puremail.core.designsystem.component.PureMailSheetHeader
import com.puremail.core.designsystem.theme.AppLanguage
import com.puremail.core.designsystem.theme.LocalAppLanguage
import com.puremail.core.designsystem.theme.LocalIsEnglish
import com.puremail.core.designsystem.theme.PureMailColors
import com.puremail.core.designsystem.theme.PureMailShapes
import com.puremail.core.designsystem.theme.PureMailThemeMode
import com.puremail.core.designsystem.theme.tr
import kotlinx.coroutines.launch

/**
 * 设置页（对标参考图 4，重构智能邮件服务为在线 AI 翻译、AI 总结、智能命名与 API 接入）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    uiState: PureMailUiState,
    onClose: () -> Unit,
    onAccountClick: (Long) -> Unit,
    onAddAccountClick: () -> Unit,
    onCyclePreviewLines: () -> Unit,
    onCycleSyncBatchSize: () -> Unit = {},
    onNewMailNotifyChange: (Boolean) -> Unit = {},
    onSyncIntervalChange: (Int) -> Unit = {},
    onAddFilterRule: (keyword: String, action: String) -> Unit = { _, _ -> },
    onRemoveFilterRule: (String) -> Unit = {},
    onAddBlockedSender: (String) -> Unit = {},
    onRemoveBlockedSender: (String) -> Unit = {},
    onToggleThreadingRule: (MessageThreadingMode) -> Unit = {},
    onSelectThemeMode: (PureMailThemeMode) -> Unit = {},
    onSelectAppLanguage: (AppLanguage) -> Unit = {},
    onOpenSignatures: () -> Unit = {},
    onShowAvatarChange: (Boolean) -> Unit,
    onAiMasterChange: (Boolean) -> Unit = {},
    onAiSummaryChange: (Boolean) -> Unit,
    onAiTranslateChange: (Boolean) -> Unit,
    onCycleAiTranslateLanguage: () -> Unit,
    onAiSmartNamingChange: (Boolean) -> Unit,
    onSaveAiApiConfig: (AiApiConfig) -> Unit,
    onCheckUpdate: suspend () -> UpdateCheckResult = { UpdateCheckResult.UpToDate(com.puremail.app.BuildConfig.VERSION_NAME) },
    onOpenAbout: () -> Unit = {},
    onPlaceholderToast: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isEnglish = LocalIsEnglish.current
    val appLang = LocalAppLanguage.current
    var showAiApiSheet by remember { mutableStateOf(false) }
    var showNotifyDialog by remember { mutableStateOf(false) }
    var showFilterRulesDialog by remember { mutableStateOf(false) }
    var showBlacklistDialog by remember { mutableStateOf(false) }
    var showThreadingDialog by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var availableUpdate by remember { mutableStateOf<UpdateCheckResult.UpdateAvailable?>(null) }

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
            Text(
                text = tr("设置", "Settings"),
                style = MaterialTheme.typography.titleLarge,
                color = PureMailColors.TextPrimary,
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 1. 账号设置
            item {
                SettingsSectionLabel(tr("账号设置", "Accounts"))
                PureMailGroupedCard {
                    uiState.accounts.forEach { account ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onAccountClick(account.id) }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            LetterAvatar(
                                name = account.displayName,
                                seedKey = account.emailAddress,
                                size = 34.dp,
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = account.emailAddress,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = PureMailColors.TextPrimary,
                                )
                                if (account.aliases.size > 1) {
                                    Text(
                                        text = "已关联 ${account.aliases.size} 个子账号别名",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = PureMailColors.TextTertiary,
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = PureMailColors.TextTertiary,
                            )
                        }
                        PureMailCardDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onAddAccountClick)
                            .padding(horizontal = 16.dp, vertical = 15.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AddCircleOutline,
                            contentDescription = "添加邮箱账号",
                            tint = PureMailColors.TextPrimary,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = tr("添加邮箱账号", "Add Email Account"),
                            style = MaterialTheme.typography.bodyLarge,
                            color = PureMailColors.TextPrimary,
                        )
                    }
                }
            }

            // 2. 邮箱设置（精简去除已保存邮件、移动网络全文加载、发件密送自己）
            item {
                val notifyStatus = if (uiState.settings.newMailNotificationEnabled) {
                    tr("已开启 · 每 ${uiState.settings.syncIntervalMinutes} 分钟", "On · Every ${uiState.settings.syncIntervalMinutes} min")
                } else {
                    tr("已关闭", "Off")
                }

                SettingsSectionLabel(tr("邮箱设置", "Mail Settings"))
                PureMailGroupedCard {
                    SettingsNavRow(
                        title = tr("外观主题", "Appearance Theme"),
                        subtitle = uiState.settings.themeMode.displayName(appLang),
                        onClick = { showThemeDialog = true },
                    )
                    PureMailCardDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsNavRow(
                        title = tr("应用语言", "Language"),
                        subtitle = uiState.settings.appLanguage.displayName(appLang),
                        onClick = { showLanguageDialog = true },
                    )
                    PureMailCardDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsNavRow(
                        title = tr("邮件签名", "Email Signatures"),
                        subtitle = if (!uiState.settings.signatureEnabled) {
                            tr("已关闭", "Off")
                        } else if (uiState.settings.signatures.isEmpty()) {
                            "6 套精美 HTML 模板 / 支持上传"
                        } else {
                            "${uiState.settings.signatures.size} 个签名"
                        },
                        onClick = onOpenSignatures,
                    )
                    PureMailCardDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsNavRow(
                        title = tr("新邮件提醒", "New Mail Alerts"),
                        subtitle = notifyStatus,
                        onClick = { showNotifyDialog = true },
                    )
                    PureMailCardDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsNavRow(
                        title = tr("过滤规则", "Filter Rules"),
                        subtitle = if (uiState.settings.filterRules.isEmpty()) tr("未配置", "None") else tr("已启用 ${uiState.settings.filterRules.size} 条规则", "${uiState.settings.filterRules.size} active"),
                        onClick = { showFilterRulesDialog = true },
                    )
                    PureMailCardDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsNavRow(
                        title = tr("邮件黑名单", "Blocked Senders"),
                        subtitle = if (uiState.settings.blockedSenders.isEmpty()) tr("暂无拉黑", "None") else tr("已拉黑 ${uiState.settings.blockedSenders.size} 个发件人/域名", "${uiState.settings.blockedSenders.size} blocked"),
                        onClick = { showBlacklistDialog = true },
                    )
                    PureMailCardDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsPickerRow(
                        title = tr("摘要显示", "Preview Lines"),
                        value = if (isEnglish) {
                            if (uiState.settings.previewLines == 1) "1 line" else "${uiState.settings.previewLines} lines"
                        } else {
                            "${uiState.settings.previewLines}行"
                        },
                        onClick = onCyclePreviewLines,
                    )
                    PureMailCardDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsPickerRow(
                        title = tr("单次刷新拉取数量", "Sync Batch Size"),
                        value = tr("${uiState.settings.syncBatchSize}封", "${uiState.settings.syncBatchSize}"),
                        onClick = onCycleSyncBatchSize,
                    )
                    PureMailCardDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsSwitchRow(
                        title = tr("邮件列表显示头像", "Show Sender Avatars"),
                        checked = uiState.settings.showAvatarInList,
                        onCheckedChange = onShowAvatarChange,
                    )
                    PureMailCardDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsNavRow(
                        title = tr("邮件聚合模式", "Message Threading"),
                        subtitle = uiState.settings.threadingSummaryText(appLang),
                        onClick = { showThreadingDialog = true },
                    )
                }
            }

            // 3. 智能邮件服务（总开关控制 + 在线 API：AI 总结、AI 翻译、智能命名、API 接入）
            item {
                val apiConfig = uiState.settings.aiApiConfig
                val apiStatusText = if (apiConfig.isConfigured) {
                    "${apiConfig.provider.displayName} · ${tr("已配置", "Configured")}"
                } else {
                    "${apiConfig.provider.displayName} · ${tr("未配置", "Not set")}"
                }

                SettingsSectionLabel(tr("智能邮件服务", "AI Mail Assistant"))
                PureMailGroupedCard {
                    SettingsSwitchRow(
                        title = tr("启用 AI 智能服务", "Enable AI Features"),
                        subtitle = tr("开启后可使用 AI 总结、翻译与智能命名；关闭将隐藏全部 AI 入口", "Master switch for AI summary, translation, and subject naming."),
                        checked = uiState.settings.aiMasterEnabled,
                        onCheckedChange = onAiMasterChange,
                    )
                    AnimatedVisibility(visible = uiState.settings.aiMasterEnabled) {
                        Column {
                            PureMailCardDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            SettingsSwitchRow(
                                title = tr("AI 总结显示", "AI Email Summary"),
                                subtitle = tr("阅读邮件时通过在线 AI API 自动提炼核心要点与待办事项。", "Summarize key points and action items using online AI APIs."),
                                checked = uiState.settings.aiSummaryEnabled,
                                onCheckedChange = onAiSummaryChange,
                            )
                            PureMailCardDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            SettingsSwitchRow(
                                title = tr("AI 翻译", "AI Translation"),
                                subtitle = tr("在邮件详情页提供一键原位翻译，完整保留图片与排版。", "Translate emails in-place while preserving images and layout."),
                                checked = uiState.settings.aiTranslateEnabled,
                                onCheckedChange = onAiTranslateChange,
                            )
                            PureMailCardDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            SettingsPickerRow(
                                title = tr("AI 翻译目标语言", "Translation Target"),
                                value = uiState.settings.aiTranslateTargetLanguage,
                                onClick = onCycleAiTranslateLanguage,
                            )
                            PureMailCardDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            SettingsSwitchRow(
                                title = tr("智能命名", "Smart Subject Naming"),
                                subtitle = tr("写邮件时根据正文内容自动生成契合的邮件主题。", "Auto-generate an email subject from your draft body."),
                                checked = uiState.settings.aiSmartNamingEnabled,
                                onCheckedChange = onAiSmartNamingChange,
                            )
                            PureMailCardDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            SettingsNavRow(
                                title = tr("接入 AI API", "AI API Providers"),
                                subtitle = tr("DeepSeek / OpenAI / Claude / 自定义", "DeepSeek / OpenAI / Claude / Custom"),
                                trailingText = apiStatusText,
                            ) { showAiApiSheet = true }
                        }
                    }
                }
            }

            // 4. 更新与关于（已移除「帮助与反馈」，检查更新绑定 GitHub Releases）
            item {
                val versionLabel = "V${com.puremail.app.BuildConfig.VERSION_NAME}"
                PureMailGroupedCard {
                    SettingsNavRow(
                        title = tr("检查更新", "Check for Updates"),
                        trailingText = if (isCheckingUpdate) tr("检查中…", "Checking…") else versionLabel,
                    ) {
                        if (!isCheckingUpdate) {
                            scope.launch {
                                isCheckingUpdate = true
                                when (val result = onCheckUpdate()) {
                                    is UpdateCheckResult.UpToDate -> {
                                        onPlaceholderToast(
                                            if (isEnglish) "You are on the latest version ($versionLabel)"
                                            else "当前已是最新版本 $versionLabel",
                                        )
                                    }
                                    is UpdateCheckResult.UpdateAvailable -> {
                                        availableUpdate = result
                                    }
                                    is UpdateCheckResult.Error -> {
                                        onPlaceholderToast(
                                            if (isEnglish) "Update check failed: ${result.message}"
                                            else "检查更新失败：${result.message}",
                                        )
                                    }
                                }
                                isCheckingUpdate = false
                            }
                        }
                    }
                    PureMailCardDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsNavRow(tr("关于", "About")) { onOpenAbout() }
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    if (showLanguageDialog) {
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            title = { Text(tr("选择应用语言", "Select Language")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    AppLanguage.entries.forEach { lang ->
                        val selected = uiState.settings.appLanguage == lang
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectAppLanguage(lang)
                                    showLanguageDialog = false
                                }
                                .padding(vertical = 10.dp, horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = lang.displayName(appLang),
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) PureMailColors.PrimaryBlue else PureMailColors.TextPrimary,
                            )
                            if (selected) {
                                Text(
                                    text = tr("当前", "Current"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PureMailColors.PrimaryBlue,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLanguageDialog = false }) { Text(tr("完成", "Done")) }
            },
        )
    }

    availableUpdate?.let { update ->
        AlertDialog(
            onDismissRequest = { availableUpdate = null },
            title = { Text(tr("发现新版本 ${update.latestVersion}", "New Version ${update.latestVersion}")) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = update.releaseNotes,
                        style = MaterialTheme.typography.bodyMedium,
                        color = PureMailColors.TextPrimary,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        runCatching {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(update.downloadUrl)).apply {
                                addCategory(Intent.CATEGORY_BROWSABLE)
                            }
                            context.startActivity(intent)
                        }
                        availableUpdate = null
                    },
                ) {
                    Text(tr("前往 GitHub 下载", "Download on GitHub"))
                }
            },
            dismissButton = {
                TextButton(onClick = { availableUpdate = null }) { Text(tr("稍后", "Later")) }
            },
        )
    }

    if (showThemeDialog) {
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
            title = { Text(tr("选择外观主题", "Select Theme")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    PureMailThemeMode.entries.forEach { mode ->
                        val selected = uiState.settings.themeMode == mode
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectThemeMode(mode)
                                    showThemeDialog = false
                                }
                                .padding(vertical = 10.dp, horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = mode.displayName(appLang),
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) PureMailColors.PrimaryBlue else PureMailColors.TextPrimary,
                            )
                            if (selected) {
                                Text(
                                    text = tr("当前", "Current"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PureMailColors.PrimaryBlue,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showThemeDialog = false }) {
                    Text("关闭", color = PureMailColors.PrimaryBlue)
                }
            },
        )
    }

    if (showNotifyDialog) {
        AlertDialog(
            onDismissRequest = { showNotifyDialog = false },
            title = { Text("新邮件提醒") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "接收新邮件时发送通知",
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium,
                            color = PureMailColors.TextPrimary,
                        )
                        Switch(
                            checked = uiState.settings.newMailNotificationEnabled,
                            onCheckedChange = onNewMailNotifyChange,
                        )
                    }
                    Text(
                        text = "后台检查频率",
                        style = MaterialTheme.typography.labelMedium,
                        color = PureMailColors.TextSecondary,
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(5, 7, 10, 15, 30, 60).forEach { minutes ->
                            FilterPillChip(
                                label = "${minutes}分钟",
                                selected = uiState.settings.syncIntervalMinutes == minutes,
                                onClick = { onSyncIntervalChange(minutes) },
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showNotifyDialog = false }) {
                    Text("完成", color = PureMailColors.PrimaryBlue, fontWeight = FontWeight.SemiBold)
                }
            },
        )
    }

    if (showFilterRulesDialog) {
        var keywordInput by remember { mutableStateOf("") }
        var selectedAction by remember { mutableStateOf("ARCHIVE") }
        val actionOptions = listOf(
            "MARK_READ" to "自动标已读",
            "STAR" to "自动星标",
            "ARCHIVE" to "自动归档",
            "TRASH" to "自动删除",
        )
        AlertDialog(
            onDismissRequest = { showFilterRulesDialog = false },
            title = { Text("过滤规则管理") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = keywordInput,
                        onValueChange = { keywordInput = it },
                        label = { Text("发件人或主题关键词") },
                        placeholder = { Text("例如：发票、周报、推广") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        actionOptions.forEach { (code, label) ->
                            FilterPillChip(
                                label = label,
                                selected = selectedAction == code,
                                onClick = { selectedAction = code },
                            )
                        }
                    }
                    Button(
                        onClick = {
                            if (keywordInput.isNotBlank()) {
                                onAddFilterRule(keywordInput, selectedAction)
                                keywordInput = ""
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = PureMailColors.PrimaryBlue),
                    ) {
                        Text("添加规则")
                    }
                    if (uiState.settings.filterRules.isNotEmpty()) {
                        uiState.settings.filterRules.forEach { raw ->
                            val parts = raw.split("|", limit = 2)
                            val kw = parts.getOrNull(0).orEmpty()
                            val actLabel = actionOptions.firstOrNull { it.first == parts.getOrNull(1) }?.second ?: "执行规则"
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "包含「$kw」→ $actLabel",
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PureMailColors.TextPrimary,
                                )
                                IconButton(onClick = { onRemoveFilterRule(raw) }) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "删除规则",
                                        tint = PureMailColors.TextTertiary,
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showFilterRulesDialog = false }) {
                    Text("关闭", color = PureMailColors.PrimaryBlue)
                }
            },
        )
    }

    if (showBlacklistDialog) {
        var blockedInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showBlacklistDialog = false },
            title = { Text("邮件黑名单") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "来自黑名单邮箱或域名的邮件将自动归入「垃圾邮件」并标为已读。",
                        style = MaterialTheme.typography.bodySmall,
                        color = PureMailColors.TextSecondary,
                    )
                    OutlinedTextField(
                        value = blockedInput,
                        onValueChange = { blockedInput = it },
                        label = { Text("邮箱地址或 @域名") },
                        placeholder = { Text("例如：ads@spam.com 或 @promo.cn") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = {
                            if (blockedInput.isNotBlank()) {
                                onAddBlockedSender(blockedInput)
                                blockedInput = ""
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = PureMailColors.PrimaryBlue),
                    ) {
                        Text("加入黑名单")
                    }
                    uiState.settings.blockedSenders.forEach { sender ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = sender,
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodySmall,
                                color = PureMailColors.TextPrimary,
                            )
                            IconButton(onClick = { onRemoveBlockedSender(sender) }) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "移出黑名单",
                                    tint = PureMailColors.TextTertiary,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBlacklistDialog = false }) {
                    Text("关闭", color = PureMailColors.PrimaryBlue)
                }
            },
        )
    }

    if (showThreadingDialog) {
        val selectableRules = listOf(
            MessageThreadingMode.BY_CONVERSATION to "自动合并同一主题下的收发往来邮件",
            MessageThreadingMode.BY_SUBJECT to "忽略 Re:/Fwd: 前缀，合并相同主题邮件",
            MessageThreadingMode.BY_SENDER to "将同一发送者邮箱的邮件归为一组",
        )
        AlertDialog(
            onDismissRequest = { showThreadingDialog = false },
            title = { Text("邮件聚合规则（可多选）") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "可同时启用多项互不冲突的聚合规则，全部取消则关闭聚合。",
                        style = MaterialTheme.typography.bodySmall,
                        color = PureMailColors.TextSecondary,
                    )
                    selectableRules.forEach { (rule, desc) ->
                        val checked = rule in uiState.settings.enabledThreadingRules
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggleThreadingRule(rule) }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { onToggleThreadingRule(rule) },
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = rule.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = PureMailColors.TextPrimary,
                                )
                                Text(
                                    text = desc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PureMailColors.TextTertiary,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showThreadingDialog = false }) {
                    Text("完成", color = PureMailColors.PrimaryBlue, fontWeight = FontWeight.SemiBold)
                }
            },
        )
    }

    if (showAiApiSheet) {
        AiApiConfigBottomSheet(
            initialConfig = uiState.settings.aiApiConfig,
            resolveConfigForProvider = uiState.settings::configForProvider,
            onSave = { config ->
                onSaveAiApiConfig(config)
                showAiApiSheet = false
                onPlaceholderToast("已启用 ${config.provider.displayName} API")
            },
            onDismiss = { showAiApiSheet = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AiApiConfigBottomSheet(
    initialConfig: AiApiConfig,
    resolveConfigForProvider: (AiProvider) -> AiApiConfig,
    onSave: (AiApiConfig) -> Unit,
    onDismiss: () -> Unit,
) {
    var provider by remember { mutableStateOf(initialConfig.provider) }
    var apiKey by remember { mutableStateOf(initialConfig.apiKey) }
    var baseUrl by remember { mutableStateOf(initialConfig.baseUrl) }
    var model by remember { mutableStateOf(initialConfig.model) }

    PureMailBottomSheet(onDismissRequest = onDismiss) {
        PureMailSheetHeader(
            title = "接入 AI API",
            onClose = onDismiss,
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "1. 先选择 API 提供商（各提供商独立保存 Key）",
                style = MaterialTheme.typography.bodySmall,
                color = PureMailColors.TextTertiary,
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AiProvider.entries.forEach { item ->
                    val savedForItem = resolveConfigForProvider(item)
                    val chipLabel = if (savedForItem.apiKey.isNotBlank()) {
                        "${item.displayName} · 已配"
                    } else {
                        item.displayName
                    }
                    FilterPillChip(
                        label = chipLabel,
                        selected = provider == item,
                        onClick = {
                            provider = item
                            val target = resolveConfigForProvider(item)
                            apiKey = target.apiKey
                            baseUrl = target.baseUrl
                            model = target.model
                        },
                        unselectedColor = PureMailColors.ChipUnselectedBg,
                    )
                }
            }

            Text(
                text = "2. 配置 ${provider.displayName} 接口",
                style = MaterialTheme.typography.bodySmall,
                color = PureMailColors.TextTertiary,
            )

            OutlinedTextField(
                value = apiKey,
                onValueChange = { apiKey = it },
                label = { Text("${provider.displayName} API Key") },
                placeholder = { Text("请输入 ${provider.displayName} 的 API Key") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
            )

            OutlinedTextField(
                value = baseUrl,
                onValueChange = { baseUrl = it },
                label = { Text("接口地址 (Base URL)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
            )

            OutlinedTextField(
                value = model,
                onValueChange = { model = it },
                label = { Text("模型名称") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
            )

            Button(
                onClick = {
                    onSave(
                        AiApiConfig(
                            provider = provider,
                            apiKey = apiKey.trim(),
                            baseUrl = baseUrl.trim().ifBlank { provider.defaultBaseUrl },
                            model = model.trim().ifBlank { provider.defaultModel },
                        ),
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = PureMailShapes.PillCorner,
                colors = ButtonDefaults.buttonColors(containerColor = PureMailColors.PrimaryBlue),
            ) {
                Text("保存并启用 ${provider.displayName}", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun SettingsSectionLabel(title: String) {
    Text(
        text = title,
        modifier = Modifier.padding(start = 8.dp, bottom = 8.dp),
        style = MaterialTheme.typography.bodySmall,
        color = PureMailColors.TextTertiary,
    )
}

@Composable
private fun SettingsNavRow(
    title: String,
    subtitle: String? = null,
    trailingText: String? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = PureMailColors.TextPrimary,
            )
            if (subtitle != null) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = PureMailColors.TextTertiary,
                )
            }
        }
        if (trailingText != null) {
            Text(
                text = trailingText,
                style = MaterialTheme.typography.bodySmall,
                color = PureMailColors.TextTertiary,
            )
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

@Composable
private fun SettingsPickerRow(
    title: String,
    value: String,
    subtitle: String? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = PureMailColors.TextPrimary,
            )
            if (subtitle != null) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = PureMailColors.TextTertiary,
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = PureMailColors.TextTertiary,
        )
        Icon(
            imageVector = Icons.Rounded.UnfoldMore,
            contentDescription = null,
            tint = PureMailColors.TextTertiary,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = PureMailColors.TextPrimary,
            )
            if (subtitle != null) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = PureMailColors.TextTertiary,
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = PureMailColors.OnPrimary,
                checkedTrackColor = PureMailColors.PrimaryBlue,
            ),
        )
    }
}
