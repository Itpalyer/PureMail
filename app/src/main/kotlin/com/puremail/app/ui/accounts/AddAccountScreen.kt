package com.puremail.app.ui.accounts

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.puremail.app.data.mock.MailProviderPreset
import com.puremail.app.data.mock.MailProviderPresets
import com.puremail.core.designsystem.component.FilterPillChip
import com.puremail.core.designsystem.component.FloatingCircleButton
import com.puremail.core.designsystem.component.PureMailCard
import com.puremail.core.designsystem.component.PureMailCardDivider
import com.puremail.core.designsystem.component.PureMailGroupedCard
import com.puremail.core.designsystem.theme.LocalIsEnglish
import com.puremail.core.designsystem.theme.PureMailColors
import com.puremail.core.designsystem.theme.PureMailShapes
import com.puremail.core.designsystem.theme.tr
import com.puremail.core.model.ProtocolType
import com.puremail.feature.tbqrcode.QrCameraScannerView
import com.puremail.feature.tbqrcode.TbQrAccount
import com.puremail.feature.tbqrcode.TbQrPayloadParser
import com.puremail.feature.tbqrcode.TbQrSequenceMerger

data class ManualAccountInput(
    val email: String,
    val displayName: String,
    val providerTag: String,
    val incomingProtocol: String,
    val incomingHost: String,
    val incomingPort: Int,
    val outgoingHost: String,
    val outgoingPort: Int,
    val password: String?,
)

private sealed interface AddAccountStep {
    data object ProviderMenu : AddAccountStep
    data class ManualForm(val preset: MailProviderPreset?) : AddAccountStep
    data object ThunderbirdQr : AddAccountStep
}

/**
 * 添加账号页（1:1 复刻图一风格，无演示/测试数据）：
 * 顶部返回按钮（首次强制引导时隐藏）+ 居中品牌大圆角选择卡（QQ / 163 / 126 / Gmail / Outlook / 139 / Thunderbird 扫码 / 其他邮箱）。
 */
@Composable
fun AddAccountScreen(
    qrPayloadParser: TbQrPayloadParser,
    canNavigateBack: Boolean,
    onClose: () -> Unit,
    onManualAccountAdded: (ManualAccountInput) -> Unit,
    onThunderbirdAccountsImported: (List<TbQrAccount>) -> Unit,
    modifier: Modifier = Modifier,
) {
    var step by remember { mutableStateOf<AddAccountStep>(AddAccountStep.ProviderMenu) }

    // 子步骤按返回键回到品牌选择菜单
    BackHandler(enabled = step != AddAccountStep.ProviderMenu) {
        step = AddAccountStep.ProviderMenu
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
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (step != AddAccountStep.ProviderMenu || canNavigateBack) {
                FloatingCircleButton(
                    icon = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    contentDescription = tr("返回", "Back"),
                    onClick = {
                        if (step != AddAccountStep.ProviderMenu) {
                            step = AddAccountStep.ProviderMenu
                        } else {
                            onClose()
                        }
                    },
                )
                Spacer(modifier = Modifier.width(14.dp))
            }
            val isEnglish = LocalIsEnglish.current
            Text(
                text = when (val cur = step) {
                    AddAccountStep.ProviderMenu -> tr("添加账号", "Add Account")
                    is AddAccountStep.ManualForm -> localizedPresetName(cur.preset, isEnglish)
                    AddAccountStep.ThunderbirdQr -> tr("Thunderbird 扫码同步", "Thunderbird QR Sync")
                },
                style = MaterialTheme.typography.titleLarge,
                color = PureMailColors.TextPrimary,
            )
        }

        when (val current = step) {
            AddAccountStep.ProviderMenu -> {
                ProviderPickerMenu(
                    onSelectPreset = { preset -> step = AddAccountStep.ManualForm(preset) },
                    onSelectQr = { step = AddAccountStep.ThunderbirdQr },
                    onSelectOther = { step = AddAccountStep.ManualForm(null) },
                )
            }
            is AddAccountStep.ManualForm -> {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    ManualAddAccountForm(
                        initialPreset = current.preset,
                        onManualAccountAdded = onManualAccountAdded,
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
            AddAccountStep.ThunderbirdQr -> {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    ThunderbirdQrImportSection(
                        qrPayloadParser = qrPayloadParser,
                        onImported = onThunderbirdAccountsImported,
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    }
}

@Composable
private fun ProviderPickerMenu(
    onSelectPreset: (MailProviderPreset) -> Unit,
    onSelectQr: () -> Unit,
    onSelectOther: () -> Unit,
) {
    val presetsById = remember { MailProviderPresets.all.associateBy { it.id } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PureMailGroupedCard {
            presetsById["qq"]?.let { preset ->
                BrandProviderRow(
                    brandMark = "Mail",
                    brandColor = Color(0xFF1677FF),
                    title = tr("QQ 邮箱", "QQ Mail"),
                    subtitle = "mail.qq.com",
                    onClick = { onSelectPreset(preset) },
                )
                PureMailCardDivider(modifier = Modifier.padding(horizontal = 16.dp))
            }
            presetsById["163"]?.let { preset ->
                BrandProviderRow(
                    brandMark = "163",
                    brandColor = Color(0xFFD92D20),
                    title = tr("网易免费邮", "NetEase 163 Mail"),
                    subtitle = "mail.163.com",
                    onClick = { onSelectPreset(preset) },
                )
                PureMailCardDivider(modifier = Modifier.padding(horizontal = 16.dp))
            }
            presetsById["126"]?.let { preset ->
                BrandProviderRow(
                    brandMark = "126",
                    brandColor = Color(0xFF1E8E5A),
                    title = tr("网易免费邮", "NetEase 126 Mail"),
                    subtitle = "www.126.com",
                    onClick = { onSelectPreset(preset) },
                )
                PureMailCardDivider(modifier = Modifier.padding(horizontal = 16.dp))
            }
            presetsById["139"]?.let { preset ->
                BrandProviderRow(
                    brandMark = "139",
                    brandColor = Color(0xFF0E7AE6),
                    title = tr("中国移动 139 邮箱", "China Mobile 139 Mail"),
                    subtitle = "mail.10086.cn",
                    onClick = { onSelectPreset(preset) },
                )
                PureMailCardDivider(modifier = Modifier.padding(horizontal = 16.dp))
            }
            presetsById["gmail"]?.let { preset ->
                BrandProviderRow(
                    brandMark = "M",
                    brandColor = Color(0xFFEA4335),
                    title = "Gmail",
                    subtitle = "imap.gmail.com",
                    onClick = { onSelectPreset(preset) },
                )
                PureMailCardDivider(modifier = Modifier.padding(horizontal = 16.dp))
            }
            presetsById["outlook"]?.let { preset ->
                BrandProviderRow(
                    brandMark = "O",
                    brandColor = Color(0xFF0078D4),
                    title = "Outlook / Exchange",
                    subtitle = "outlook.office365.com",
                    onClick = { onSelectPreset(preset) },
                )
                PureMailCardDivider(modifier = Modifier.padding(horizontal = 16.dp))
            }
            presetsById["yahoo"]?.let { preset ->
                BrandProviderRow(
                    brandMark = "Y!",
                    brandColor = Color(0xFF6001D2),
                    title = tr("Yahoo 邮箱", "Yahoo Mail"),
                    subtitle = "imap.mail.yahoo.com",
                    onClick = { onSelectPreset(preset) },
                )
                PureMailCardDivider(modifier = Modifier.padding(horizontal = 16.dp))
            }
            presetsById["yandex"]?.let { preset ->
                BrandProviderRow(
                    brandMark = "Я",
                    brandColor = Color(0xFFFC3F1D),
                    title = tr("Yandex 邮箱", "Yandex Mail"),
                    subtitle = "imap.yandex.com",
                    onClick = { onSelectPreset(preset) },
                )
                PureMailCardDivider(modifier = Modifier.padding(horizontal = 16.dp))
            }

            // Thunderbird Windows 扫码同步选项
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onSelectQr)
                    .padding(vertical = 20.dp, horizontal = 16.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.QrCodeScanner,
                    contentDescription = tr("扫码同步", "QR Sync"),
                    tint = PureMailColors.PrimaryBlue,
                    modifier = Modifier.size(26.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = tr("Thunderbird 扫码同步", "Thunderbird QR Sync"),
                        style = MaterialTheme.typography.titleMedium,
                        color = PureMailColors.TextPrimary,
                    )
                    Text(
                        text = tr("扫描桌面端二维码快速导入账号", "Scan desktop QR code to import accounts"),
                        style = MaterialTheme.typography.bodySmall,
                        color = PureMailColors.TextTertiary,
                    )
                }
            }

            PureMailCardDivider(modifier = Modifier.padding(horizontal = 16.dp))

            // 其他邮箱（蓝色居中）
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onSelectOther)
                    .padding(vertical = 20.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = tr("其他邮箱", "Other Email"),
                    style = MaterialTheme.typography.titleMedium,
                    color = PureMailColors.PrimaryBlue,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        Spacer(modifier = Modifier.height(28.dp))
        Text(
            text = tr(
                "支持标准 IMAP / POP3 / SMTP 协议及 Thunderbird 桌面端同步",
                "Supports standard IMAP / POP3 / SMTP & Thunderbird Desktop QR sync",
            ),
            style = MaterialTheme.typography.bodySmall,
            color = PureMailColors.TextTertiary,
        )
        Spacer(modifier = Modifier.height(20.dp))
    }
}

@Composable
private fun BrandProviderRow(
    brandMark: String,
    brandColor: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 19.dp, horizontal = 20.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = brandMark,
            color = brandColor,
            fontSize = 26.sp,
            fontWeight = FontWeight.ExtraBold,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = PureMailColors.TextPrimary,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = PureMailColors.TextTertiary,
            )
        }
    }
}

@Composable
private fun ManualAddAccountForm(
    initialPreset: MailProviderPreset?,
    onManualAccountAdded: (ManualAccountInput) -> Unit,
) {
    var selectedPreset by remember(initialPreset) { mutableStateOf(initialPreset) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var showAdvanced by remember(initialPreset) { mutableStateOf(initialPreset == null) }

    var incomingProtocol by remember(initialPreset) {
        mutableStateOf(initialPreset?.incomingProtocol ?: ProtocolType.IMAP)
    }
    var incomingHost by remember(initialPreset) { mutableStateOf(initialPreset?.incomingHost.orEmpty()) }
    var incomingPort by remember(initialPreset) { mutableStateOf((initialPreset?.incomingPort ?: 993).toString()) }
    var outgoingHost by remember(initialPreset) { mutableStateOf(initialPreset?.outgoingHost.orEmpty()) }
    var outgoingPort by remember(initialPreset) { mutableStateOf((initialPreset?.outgoingPort ?: 465).toString()) }

    PureMailCard {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = email,
                onValueChange = { input ->
                    email = input
                    MailProviderPresets.detectByEmail(input)?.let { detected ->
                        if (selectedPreset?.id != detected.id) {
                            selectedPreset = detected
                            incomingProtocol = detected.incomingProtocol
                            incomingHost = detected.incomingHost
                            incomingPort = detected.incomingPort.toString()
                            outgoingHost = detected.outgoingHost
                            outgoingPort = detected.outgoingPort.toString()
                        }
                    }
                },
                label = { Text(tr("邮箱地址", "Email Address")) },
                placeholder = { Text(tr("请输入完整邮箱地址", "Enter your full email address")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
            )

            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text(tr("密码 / 客户端授权码", "Password / App Password")) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
            )

            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it },
                label = { Text(tr("发件显示名称（可选）", "Display Name (Optional)")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
            )

            val isEnglish = LocalIsEnglish.current
            selectedPreset?.let { preset ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = PureMailColors.PrimaryBlueSoft,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = if (isEnglish) {
                            "${localizedPresetName(preset, true)} (${preset.incomingHost}:${preset.incomingPort}): Use your account password or app-specific authorization code."
                        } else {
                            "${preset.displayName}（${preset.incomingHost}:${preset.incomingPort}）：${preset.helperTip}"
                        },
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = PureMailColors.PrimaryBlue,
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showAdvanced = !showAdvanced }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = tr("服务器设置（IMAP / POP3 / SMTP）", "Server Settings (IMAP / POP3 / SMTP)"),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium,
                    color = PureMailColors.TextSecondary,
                )
                Icon(
                    imageVector = if (showAdvanced) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = PureMailColors.TextTertiary,
                )
            }

            AnimatedVisibility(visible = showAdvanced) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterPillChip(
                            label = tr("IMAP（推荐）", "IMAP (Recommended)"),
                            selected = incomingProtocol == ProtocolType.IMAP,
                            onClick = {
                                incomingProtocol = ProtocolType.IMAP
                                if (incomingPort == "995") incomingPort = "993"
                            },
                            unselectedColor = PureMailColors.CanvasBg,
                        )
                        FilterPillChip(
                            label = "POP3",
                            selected = incomingProtocol == ProtocolType.POP3,
                            onClick = {
                                incomingProtocol = ProtocolType.POP3
                                if (incomingPort == "993") incomingPort = "995"
                            },
                            unselectedColor = PureMailColors.CanvasBg,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = incomingHost,
                            onValueChange = { incomingHost = it },
                            label = { Text(tr("收件服务器", "Incoming Host")) },
                            singleLine = true,
                            modifier = Modifier.weight(2f),
                            shape = RoundedCornerShape(12.dp),
                        )
                        OutlinedTextField(
                            value = incomingPort,
                            onValueChange = { incomingPort = it },
                            label = { Text(tr("端口", "Port")) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = outgoingHost,
                            onValueChange = { outgoingHost = it },
                            label = { Text(tr("发件 SMTP", "Outgoing SMTP")) },
                            singleLine = true,
                            modifier = Modifier.weight(2f),
                            shape = RoundedCornerShape(12.dp),
                        )
                        OutlinedTextField(
                            value = outgoingPort,
                            onValueChange = { outgoingPort = it },
                            label = { Text(tr("端口", "Port")) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                        )
                    }
                }
            }

            val canSubmit = email.contains("@") && email.substringAfter("@").contains(".") && password.isNotBlank()
            Button(
                onClick = {
                    val tag = selectedPreset?.tag ?: email.substringAfter("@").substringBefore(".").take(3).uppercase()
                    onManualAccountAdded(
                        ManualAccountInput(
                            email = email.trim(),
                            displayName = displayName.trim(),
                            providerTag = tag,
                            incomingProtocol = incomingProtocol.name,
                            incomingHost = incomingHost.trim(),
                            incomingPort = incomingPort.toIntOrNull() ?: 993,
                            outgoingHost = outgoingHost.trim(),
                            outgoingPort = outgoingPort.toIntOrNull() ?: 465,
                            password = password,
                        ),
                    )
                },
                enabled = canSubmit,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = PureMailShapes.PillCorner,
                colors = ButtonDefaults.buttonColors(containerColor = PureMailColors.PrimaryBlue),
            ) {
                Text(tr("登录并添加账号", "Sign In & Add Account"), fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun ThunderbirdQrImportSection(
    qrPayloadParser: TbQrPayloadParser,
    onImported: (List<TbQrAccount>) -> Unit,
) {
    val isEnglish = LocalIsEnglish.current
    val merger = remember { TbQrSequenceMerger() }
    var statusText by remember { mutableStateOf<String?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var parsedAccounts by remember { mutableStateOf<List<TbQrAccount>>(emptyList()) }

    fun handlePayload(input: String) {
        errorText = null
        qrPayloadParser.parse(input)
            .onSuccess { pkg ->
                when (val state = merger.addPackage(pkg)) {
                    is TbQrSequenceMerger.MergeState.Progress -> {
                        statusText = if (isEnglish) {
                            "Scanned chunk ${state.scannedCount}/${state.totalCount}. Please scan the next QR code."
                        } else {
                            "已扫描分片 ${state.scannedCount}/${state.totalCount}，请继续扫描下一张 Thunderbird 二维码"
                        }
                    }
                    is TbQrSequenceMerger.MergeState.Completed -> {
                        parsedAccounts = state.accounts
                        statusText = if (isEnglish) {
                            "Done! Found ${state.accounts.size} Thunderbird desktop account(s)."
                        } else {
                            "解析完成！共识别 ${state.accounts.size} 个 Thunderbird 桌面端账号"
                        }
                    }
                    is TbQrSequenceMerger.MergeState.Error -> {
                        errorText = state.message
                    }
                }
            }
            .onFailure { err ->
                errorText = err.message ?: if (isEnglish) "Unrecognized Thunderbird QR code" else "无法识别为 Thunderbird 同步二维码"
            }
    }

    PureMailCard {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = tr(
                    "在 Windows 版 Thunderbird 中打开「工具 -> 导出到移动设备」，勾选需要同步的账号并用下方取景框依次扫描屏幕上的二维码。",
                    "In Thunderbird Desktop, open Tools → Export for Mobile, select your accounts, and scan the QR code(s) below.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = PureMailColors.TextSecondary,
            )

            QrCameraScannerView(
                onQrScanned = { scanned -> handlePayload(scanned) },
            )

            statusText?.let { msg ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = PureMailColors.PrimaryBlueSoft,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = msg,
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = PureMailColors.PrimaryBlue,
                    )
                }
            }

            errorText?.let { err ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFFFF1F2),
                    modifier = Modifier.fillMaxWidth(),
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
    }

    if (parsedAccounts.isNotEmpty()) {
        PureMailGroupedCard {
            parsedAccounts.forEachIndexed { idx, acc ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = Color(0xFF1E8E5A),
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = acc.accountName,
                            style = MaterialTheme.typography.titleSmall,
                            color = PureMailColors.TextPrimary,
                        )
                        Text(
                            text = "${acc.primaryEmail} · ${acc.incomingServer.protocol} ${acc.incomingServer.hostname}:${acc.incomingServer.port}",
                            style = MaterialTheme.typography.bodySmall,
                            color = PureMailColors.TextTertiary,
                        )
                    }
                }
                if (idx < parsedAccounts.lastIndex) {
                    PureMailCardDivider(modifier = Modifier.padding(horizontal = 16.dp))
                }
            }
        }

        Button(
            onClick = { onImported(parsedAccounts) },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = PureMailShapes.PillCorner,
            colors = ButtonDefaults.buttonColors(containerColor = PureMailColors.PrimaryBlue),
        ) {
            Text(
                tr("一键导入全部 ${parsedAccounts.size} 个账号", "Import All ${parsedAccounts.size} Account(s)"),
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

private fun localizedPresetName(preset: MailProviderPreset?, isEnglish: Boolean): String {
    if (preset == null) return if (isEnglish) "Other Email" else "其他邮箱"
    if (!isEnglish) return preset.displayName
    return when (preset.id) {
        "qq" -> "QQ Mail"
        "163" -> "NetEase 163 Mail"
        "126" -> "NetEase 126 Mail"
        "139" -> "China Mobile 139 Mail"
        "gmail" -> "Gmail"
        "outlook" -> "Outlook / Exchange"
        "yahoo" -> "Yahoo Mail"
        "yandex" -> "Yandex Mail"
        else -> preset.displayName
    }
}
