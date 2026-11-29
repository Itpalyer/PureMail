package com.puremail.app.ui.settings

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.puremail.app.BuildConfig
import com.puremail.app.data.update.PureMailGithubConfig
import com.puremail.core.designsystem.component.FloatingCircleButton
import com.puremail.core.designsystem.component.PureMailCardDivider
import com.puremail.core.designsystem.component.PureMailGroupedCard
import com.puremail.core.designsystem.theme.PureMailColors
import com.puremail.core.designsystem.theme.tr

private data class OpenSourceLibraryItem(
    val name: String,
    val license: String,
    val url: String = "",
)

/**
 * 独立「关于 PureMail」页面（参考 Thunderbird 关于页结构：版本、作者、协议、项目链接、开源致谢与第三方依赖清单）。
 */
@Composable
fun AboutScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    fun openUrl(url: String) {
        if (url.isBlank()) return
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
            }
            context.startActivity(intent)
        }
    }

    val openSourceLibraries = listOf(
        OpenSourceLibraryItem("Android Jetpack Libraries", "Apache License, Version 2.0", "https://developer.android.com/jetpack"),
        OpenSourceLibraryItem("Jetpack Compose & Material 3", "Apache License, Version 2.0", "https://developer.android.com/jetpack/compose"),
        OpenSourceLibraryItem("AndroidX Room Persistence", "Apache License, Version 2.0", "https://developer.android.com/training/data-storage/room"),
        OpenSourceLibraryItem("AndroidX WorkManager & DataStore", "Apache License, Version 2.0", "https://developer.android.com/jetpack/androidx"),
        OpenSourceLibraryItem("AndroidX CameraX", "Apache License, Version 2.0", "https://developer.android.com/training/camerax"),
        OpenSourceLibraryItem("Dagger Hilt", "Apache License, Version 2.0", "https://dagger.dev/hilt/"),
        OpenSourceLibraryItem("Kotlin Standard Library", "Apache License, Version 2.0", "https://kotlinlang.org"),
        OpenSourceLibraryItem("KotlinX Coroutines", "Apache License, Version 2.0", "https://github.com/Kotlin/kotlinx.coroutines"),
        OpenSourceLibraryItem("KotlinX Serialization", "Apache License, Version 2.0", "https://github.com/Kotlin/kotlinx.serialization"),
        OpenSourceLibraryItem("Eclipse Angus Mail & Jakarta Mail", "EPL-2.0 / GPL-2.0 with Classpath Exception", "https://eclipse-ee4j.github.io/angus-mail/"),
        OpenSourceLibraryItem("Jsoup HTML Parser", "MIT License", "https://jsoup.org/"),
        OpenSourceLibraryItem("ZXing (Zebra Crossing)", "Apache License, Version 2.0", "https://github.com/zxing/zxing"),
        OpenSourceLibraryItem("Material Components for Android", "Apache License, Version 2.0", "https://github.com/material-components/material-components-android"),
        OpenSourceLibraryItem("JUnit 4", "Eclipse Public License 1.0", "https://junit.org/junit4/"),
    )

    val referenceProjects = listOf(
        OpenSourceLibraryItem(
            name = "Thunderbird for Android",
            license = tr("Apache License, Version 2.0 · 参考扫码迁移协议与 HTML 清洗规范", "Apache License, Version 2.0 · QR migration & HTML sanitization reference"),
            url = "https://github.com/thunderbird/thunderbird-android",
        ),
        OpenSourceLibraryItem(
            name = "FairEmail",
            license = tr("GPL-3.0 · 参考 Room SSOT 离线操作队列与国内邮箱兼容", "GPL-3.0 · Room SSOT offline queue & protocol compatibility reference"),
            url = "https://github.com/M66B/FairEmail",
        ),
        OpenSourceLibraryItem(
            name = "Proton Mail Android",
            license = tr("GPL-3.0 · 参考 Compose 架构与 WebView 渲染体验", "GPL-3.0 · Compose architecture & WebView rendering reference"),
            url = "https://github.com/ProtonMail/android-mail",
        ),
    )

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
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = tr("返回", "Back"),
                onClick = onBack,
            )
            Spacer(modifier = Modifier.width(14.dp))
            Text(
                text = tr("关于", "About"),
                style = MaterialTheme.typography.titleLarge,
                color = PureMailColors.TextPrimary,
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 顶部居中应用图标与简介
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Surface(
                        modifier = Modifier.size(72.dp),
                        shape = RoundedCornerShape(20.dp),
                        color = PureMailColors.PrimaryBlue,
                        shadowElevation = 4.dp,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Email,
                                contentDescription = "PureMail",
                                tint = Color.White,
                                modifier = Modifier.size(38.dp),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "PureMail",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = PureMailColors.TextPrimary,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = tr(
                            "纯净、现代、兼容 Thunderbird 扫码同步的原生 Android 邮箱客户端",
                            "A clean, modern native Android email client with Thunderbird QR sync",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = PureMailColors.TextSecondary,
                    )
                }
            }

            // 关于 PureMail
            item {
                AboutSectionTitle(tr("关于 PureMail", "About PureMail"))
                PureMailGroupedCard {
                    AboutInfoRow(
                        icon = Icons.Outlined.Info,
                        title = tr("版本", "Version"),
                        subtitle = "v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                    )
                    PureMailCardDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    AboutInfoRow(
                        icon = Icons.Outlined.Groups,
                        title = tr("作者", "Author"),
                        subtitle = "${PureMailGithubConfig.OWNER} & PureMail Contributors",
                        onClick = { openUrl("https://github.com/${PureMailGithubConfig.OWNER}") },
                    )
                    PureMailCardDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    AboutInfoRow(
                        icon = Icons.Outlined.Code,
                        title = tr("许可", "License"),
                        subtitle = "Apache License, Version 2.0",
                        onClick = { openUrl("${PureMailGithubConfig.REPO_URL}/blob/main/LICENSE") },
                    )
                }
            }

            // 项目与链接
            item {
                AboutSectionTitle(tr("项目链接", "Project Links"))
                PureMailGroupedCard {
                    AboutInfoRow(
                        icon = Icons.Outlined.Language,
                        title = tr("GitHub 开源仓库", "GitHub Repository"),
                        subtitle = PureMailGithubConfig.REPO_URL,
                        onClick = { openUrl(PureMailGithubConfig.REPO_URL) },
                    )
                    PureMailCardDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    AboutInfoRow(
                        icon = Icons.Outlined.SystemUpdate,
                        title = tr("版本发布与 APK 下载", "Releases & APK Downloads"),
                        subtitle = PureMailGithubConfig.RELEASES_URL,
                        onClick = { openUrl(PureMailGithubConfig.RELEASES_URL) },
                    )
                    PureMailCardDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    AboutInfoRow(
                        icon = Icons.Outlined.BugReport,
                        title = tr("问题反馈 (Issues)", "Issue Tracker"),
                        subtitle = PureMailGithubConfig.ISSUES_URL,
                        onClick = { openUrl(PureMailGithubConfig.ISSUES_URL) },
                    )
                }
            }

            // 开源致谢
            item {
                AboutSectionTitle(tr("致谢参考项目", "Acknowledgements"))
                PureMailGroupedCard {
                    referenceProjects.forEachIndexed { idx, item ->
                        AboutLibraryRow(
                            item = item,
                            onClick = { openUrl(item.url) },
                        )
                        if (idx < referenceProjects.lastIndex) {
                            PureMailCardDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        }
                    }
                }
            }

            // 开源库清单
            item {
                AboutSectionTitle(tr("开源库", "Libraries"))
                PureMailGroupedCard {
                    openSourceLibraries.forEachIndexed { idx, item ->
                        AboutLibraryRow(
                            item = item,
                            onClick = { openUrl(item.url) },
                        )
                        if (idx < openSourceLibraries.lastIndex) {
                            PureMailCardDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        }
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun AboutSectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = PureMailColors.PrimaryBlue,
        modifier = Modifier.padding(start = 6.dp, bottom = 6.dp),
    )
}

@Composable
private fun AboutInfoRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = PureMailColors.TextSecondary,
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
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
private fun AboutLibraryRow(
    item: OpenSourceLibraryItem,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = item.url.isNotBlank(), onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(
            text = item.name,
            style = MaterialTheme.typography.bodyLarge,
            color = PureMailColors.TextPrimary,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = item.license,
            style = MaterialTheme.typography.bodySmall,
            color = PureMailColors.TextTertiary,
        )
    }
}
