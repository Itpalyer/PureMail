package com.puremail.core.designsystem.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import java.util.Locale

/**
 * PureMail 应用界面语言设置：
 * - SYSTEM：首次安装及默认状态下自动跟随本机系统语言（中文环境显示简体中文，其他语言显示 English）
 * - ZH：强制简体中文
 * - EN：强制 English
 */
enum class AppLanguage(val labelZh: String, val labelEn: String) {
    SYSTEM("跟随系统", "Follow System"),
    ZH("简体中文", "简体中文"),
    EN("English", "English"),
    ;

    fun resolveIsEnglish(): Boolean = when (this) {
        SYSTEM -> !Locale.getDefault().language.startsWith("zh", ignoreCase = true)
        ZH -> false
        EN -> true
    }

    fun displayName(isEnglish: Boolean): String = if (isEnglish) labelEn else labelZh
}

val LocalIsEnglish = compositionLocalOf { false }

@Composable
fun tr(zh: String, en: String): String = if (LocalIsEnglish.current) en else zh
