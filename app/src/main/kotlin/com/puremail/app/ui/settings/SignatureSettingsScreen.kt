package com.puremail.app.ui.settings

import android.content.Intent
import android.net.Uri
import android.webkit.WebView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.puremail.app.data.signature.MailSignature
import com.puremail.app.data.signature.SignaturePreset
import com.puremail.app.data.signature.SignatureTemplates
import com.puremail.core.designsystem.component.FilterPillChip
import com.puremail.core.designsystem.component.FloatingCircleButton
import com.puremail.core.designsystem.component.PureMailCard
import com.puremail.core.designsystem.component.PureMailCardDivider
import com.puremail.core.designsystem.component.PureMailGroupedCard
import com.puremail.core.designsystem.theme.PureMailColors
import com.puremail.core.designsystem.theme.PureMailShapes
import com.puremail.core.designsystem.theme.tr
import com.puremail.core.mailengine.HtmlSanitizer
import com.puremail.core.model.MailAccount
import java.util.UUID

/**
 * 邮件签名管理与 HTML 样式设置页：
 * - 总开关控制是否自动附带签名；
 * - 支持管理多个签名（可设默认或绑定特定账号）；
 * - 支持 6 套精美内置 HTML 模板生成、上传本地 `.html` 文件导入、或直接编辑 HTML/纯文本源码并实时预览。
 */
@Composable
fun SignatureSettingsScreen(
    signatureEnabled: Boolean,
    signatures: List<MailSignature>,
    defaultSignatureId: String,
    accounts: List<MailAccount>,
    onClose: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onSaveSignature: (MailSignature, setAsDefault: Boolean) -> Unit,
    onSetDefaultSignature: (String) -> Unit,
    onDeleteSignature: (String) -> Unit,
    onShowTip: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var editingSignature by remember { mutableStateOf<MailSignature?>(null) }
    var showEditor by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(PureMailColors.CanvasBg),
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
                text = tr("邮件签名", "Email Signatures"),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge,
                color = PureMailColors.TextPrimary,
            )
            Surface(
                modifier = Modifier
                    .clip(PureMailShapes.PillCorner)
                    .clickable {
                        editingSignature = null
                        showEditor = true
                    },
                shape = PureMailShapes.PillCorner,
                color = PureMailColors.PrimaryBlue,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = PureMailColors.OnPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "新建签名",
                        style = MaterialTheme.typography.labelMedium,
                        color = PureMailColors.OnPrimary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                PureMailCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tr("启用签名", "Enable Signature"),
                                style = MaterialTheme.typography.bodyLarge,
                                color = PureMailColors.TextPrimary,
                            )
                            Text(
                                text = "写邮件与回复时自动附带默认或账号专属签名",
                                style = MaterialTheme.typography.bodySmall,
                                color = PureMailColors.TextTertiary,
                            )
                        }
                        Switch(
                            checked = signatureEnabled,
                            onCheckedChange = onToggleEnabled,
                        )
                    }
                }
            }

            if (signatures.isEmpty()) {
                item {
                    PureMailCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "暂未配置个性化签名",
                                style = MaterialTheme.typography.titleMedium,
                                color = PureMailColors.TextPrimary,
                            )
                            Text(
                                text = "内置 6 套精美 HTML 名片模板，也支持上传本地 .html 文件或自定义源码",
                                style = MaterialTheme.typography.bodySmall,
                                color = PureMailColors.TextTertiary,
                            )
                            Button(
                                onClick = {
                                    editingSignature = null
                                    showEditor = true
                                },
                                shape = PureMailShapes.PillCorner,
                            ) {
                                Text("立即创建 HTML 签名")
                            }
                        }
                    }
                }
            } else {
                item {
                    PureMailGroupedCard {
                        signatures.forEachIndexed { idx, sig ->
                            val isDefault = sig.id == defaultSignatureId || (defaultSignatureId.isBlank() && idx == 0)
                            val boundAcc = accounts.firstOrNull { it.id == sig.boundAccountId }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { onSetDefaultSignature(sig.id) },
                                        modifier = Modifier.size(28.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (isDefault) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                            contentDescription = "设为默认",
                                            tint = if (isDefault) PureMailColors.PrimaryBlue else PureMailColors.TextTertiary,
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(
                                                text = sig.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = PureMailColors.TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(4.dp),
                                                color = PureMailColors.PrimaryBlueSoft,
                                            ) {
                                                Text(
                                                    text = if (sig.isHtml) "HTML" else "纯文本",
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = PureMailColors.PrimaryBlue,
                                                )
                                            }
                                            if (isDefault) {
                                                Surface(
                                                    shape = RoundedCornerShape(4.dp),
                                                    color = PureMailColors.ChipUnselectedBg,
                                                ) {
                                                    Text(
                                                        text = "默认",
                                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = PureMailColors.TextSecondary,
                                                    )
                                                }
                                            }
                                        }
                                        if (boundAcc != null) {
                                            Text(
                                                text = "绑定账号：${boundAcc.emailAddress}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = PureMailColors.TextTertiary,
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            editingSignature = sig
                                            showEditor = true
                                        },
                                    ) {
                                        Icon(Icons.Outlined.Edit, contentDescription = "编辑", tint = PureMailColors.PrimaryBlue)
                                    }
                                    IconButton(onClick = { onDeleteSignature(sig.id) }) {
                                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "删除", tint = PureMailColors.TextTertiary)
                                    }
                                }

                                if (sig.isHtml && sig.htmlContent.isNotBlank()) {
                                    SignatureHtmlPreviewBox(html = sig.htmlContent)
                                } else {
                                    Text(
                                        text = sig.resolvedPlainText(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = PureMailColors.TextSecondary,
                                    )
                                }
                            }
                            if (idx < signatures.lastIndex) {
                                PureMailCardDivider(modifier = Modifier.padding(horizontal = 14.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditor) {
        SignatureEditorDialog(
            initial = editingSignature,
            accounts = accounts,
            onDismiss = { showEditor = false },
            onShowTip = onShowTip,
            onSave = { sig, setDefault ->
                onSaveSignature(sig, setDefault)
                showEditor = false
            },
        )
    }
}

@Composable
fun SignatureHtmlPreviewBox(
    html: String,
    modifier: Modifier = Modifier,
) {
    val sanitized = remember(html) {
        HtmlSanitizer.sanitize(html, blockRemoteImages = false).safeHtml
    }
    val wrapped = remember(sanitized) {
        """
        <!DOCTYPE html>
        <html>
        <head>
        <meta name="viewport" content="width=device-width, initial-scale=1.0" />
        <style>
          body { margin: 8px; padding: 0; background: #FFFFFF; color: #1A1C1E; font-family: sans-serif; }
          img { max-width: 100%; height: auto; }
        </style>
        </head>
        <body>$sanitized</body>
        </html>
        """.trimIndent()
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = Color.White,
        border = BorderStroke(1.dp, PureMailColors.DividerHairline),
    ) {
        AndroidView(
            modifier = Modifier
                .fillMaxWidth()
                .height(126.dp),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = false
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    isVerticalScrollBarEnabled = false
                    isHorizontalScrollBarEnabled = false
                    setOnTouchListener { _, _ -> true }
                }
            },
            update = { webView ->
                webView.loadDataWithBaseURL("https://puremail.local/", wrapped, "text/html", "UTF-8", null)
            },
        )
    }
}

@Composable
private fun SignatureEditorDialog(
    initial: MailSignature?,
    accounts: List<MailAccount>,
    onDismiss: () -> Unit,
    onShowTip: (String) -> Unit,
    onSave: (MailSignature, setAsDefault: Boolean) -> Unit,
) {
    val context = LocalContext.current
    var modeTab by remember {
        mutableIntStateOf(
            when {
                initial == null -> 0
                initial.presetId != null -> 0
                else -> 2
            },
        )
    }
    var sigName by remember { mutableStateOf(initial?.name ?: "我的商务签名") }
    var selectedPreset by remember {
        mutableStateOf(
            SignaturePreset.entries.firstOrNull { it.id == initial?.presetId } ?: SignaturePreset.MINIMAL_BLUE,
        )
    }
    var personName by remember { mutableStateOf(accounts.firstOrNull()?.displayName ?: "Alex Chen") }
    var personTitle by remember { mutableStateOf("产品架构师") }
    var personCompany by remember { mutableStateOf("PureMail Studio") }
    var personEmail by remember { mutableStateOf(accounts.firstOrNull()?.emailAddress ?: "") }
    var personPhone by remember { mutableStateOf("") }
    var personWebsite by remember { mutableStateOf("") }
    var personTagline by remember { mutableStateOf("Sent from PureMail") }

    var isHtmlMode by remember { mutableStateOf(initial?.isHtml ?: true) }
    var rawHtmlInput by remember {
        mutableStateOf(
            initial?.htmlContent?.takeIf { it.isNotBlank() }
                ?: SignatureTemplates.renderPreset(
                    preset = selectedPreset,
                    name = personName,
                    title = personTitle,
                    company = personCompany,
                    email = personEmail,
                ),
        )
    }
    var rawPlainInput by remember { mutableStateOf(initial?.plainText.orEmpty()) }
    var boundAccountId by remember { mutableStateOf(initial?.boundAccountId) }
    var setAsDefault by remember { mutableStateOf(initial == null) }

    val openHtmlLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    ?: error("无法读取文件内容")
            }.onSuccess { content ->
                rawHtmlInput = content
                isHtmlMode = true
                modeTab = 2
                onShowTip("已导入 HTML 签名文件")
            }.onFailure { err ->
                onShowTip("导入失败：${err.message}")
            }
        }
    }

    val previewHtml = if (modeTab == 0) {
        SignatureTemplates.renderPreset(
            preset = selectedPreset,
            name = personName,
            title = personTitle,
            company = personCompany,
            email = personEmail,
            phone = personPhone,
            website = personWebsite,
            tagline = personTagline,
        )
    } else {
        rawHtmlInput
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "创建邮件签名" else "编辑邮件签名") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = sigName,
                    onValueChange = { sigName = it },
                    label = { Text("签名名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterPillChip(
                        label = tr("预设模板", "Presets"),
                        selected = modeTab == 0,
                        onClick = {
                            modeTab = 0
                            isHtmlMode = true
                        },
                        modifier = Modifier.weight(1f),
                    )
                    FilterPillChip(
                        label = tr("上传 HTML", "Upload HTML"),
                        selected = modeTab == 1,
                        onClick = {
                            modeTab = 1
                            isHtmlMode = true
                        },
                        modifier = Modifier.weight(1f),
                    )
                    FilterPillChip(
                        label = tr("源码 / 文本", "HTML / Text"),
                        selected = modeTab == 2,
                        onClick = { modeTab = 2 },
                        modifier = Modifier.weight(1f),
                    )
                }

                when (modeTab) {
                    0 -> {
                        Text("选择内置预设样式（共 ${SignaturePreset.entries.size} 套）", style = MaterialTheme.typography.labelMedium, color = PureMailColors.TextSecondary)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SignaturePreset.entries.forEach { preset ->
                                FilterPillChip(
                                    label = preset.titleZh,
                                    selected = selectedPreset == preset,
                                    onClick = { selectedPreset = preset },
                                )
                            }
                        }
                        OutlinedTextField(value = personName, onValueChange = { personName = it }, label = { Text("署名姓名") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = personTitle, onValueChange = { personTitle = it }, label = { Text("职位头衔") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = personCompany, onValueChange = { personCompany = it }, label = { Text("公司 / 团队") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = personEmail, onValueChange = { personEmail = it }, label = { Text("联系邮箱") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = personPhone, onValueChange = { personPhone = it }, label = { Text("电话（可选）") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = personWebsite, onValueChange = { personWebsite = it }, label = { Text("网址（可选）") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = personTagline, onValueChange = { personTagline = it }, label = { Text("签名寄语（可选）") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                    1 -> {
                        OutlinedButton(
                            onClick = { openHtmlLauncher.launch(arrayOf("text/html", "text/plain", "*/*")) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = PureMailShapes.PillCorner,
                        ) {
                            Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("选择本地 .html / .htm 签名文件")
                        }
                        Text(
                            text = "导入后将自动过滤危险脚本并实时渲染在下方预览区，您也可在「源码 / 文本」页签继续微调。",
                            style = MaterialTheme.typography.bodySmall,
                            color = PureMailColors.TextTertiary,
                        )
                    }
                    else -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("HTML 富文本模式", style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = isHtmlMode, onCheckedChange = { isHtmlMode = it })
                        }
                        if (isHtmlMode) {
                            OutlinedTextField(
                                value = rawHtmlInput,
                                onValueChange = { rawHtmlInput = it },
                                label = { Text("HTML 签名代码") },
                                minLines = 4,
                                maxLines = 8,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            OutlinedTextField(
                                value = rawPlainInput,
                                onValueChange = { rawPlainInput = it },
                                label = { Text("纯文本签名") },
                                minLines = 3,
                                maxLines = 6,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }

                if (accounts.isNotEmpty()) {
                    Text("绑定发件账号（可选）", style = MaterialTheme.typography.labelMedium, color = PureMailColors.TextSecondary)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FilterPillChip(
                            label = "全局通用",
                            selected = boundAccountId == null,
                            onClick = { boundAccountId = null },
                        )
                        accounts.forEach { acc ->
                            FilterPillChip(
                                label = acc.emailAddress.substringBefore("@"),
                                selected = boundAccountId == acc.id,
                                onClick = { boundAccountId = acc.id },
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("设为默认签名", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = setAsDefault, onCheckedChange = { setAsDefault = it })
                }

                if (isHtmlMode && previewHtml.isNotBlank()) {
                    Text(tr("实时预览", "Live Preview"), style = MaterialTheme.typography.labelMedium, color = PureMailColors.TextSecondary)
                    SignatureHtmlPreviewBox(html = previewHtml)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = sigName.isNotBlank(),
                onClick = {
                    val finalHtml = if (isHtmlMode) previewHtml else ""
                    val finalPlain = if (isHtmlMode) {
                        SignatureTemplates.htmlToPlainFallback(finalHtml)
                    } else {
                        rawPlainInput
                    }
                    val sig = MailSignature(
                        id = initial?.id ?: UUID.randomUUID().toString(),
                        name = sigName.trim(),
                        isHtml = isHtmlMode,
                        plainText = finalPlain,
                        htmlContent = finalHtml,
                        presetId = if (modeTab == 0) selectedPreset.id else null,
                        boundAccountId = boundAccountId,
                    )
                    onSave(sig, setAsDefault)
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
