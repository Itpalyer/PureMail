package com.puremail.app.data.ai

import com.puremail.core.mailengine.HtmlTranslationHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 支持的在线 AI 服务商（全部已完整实装协议适配：DeepSeek / OpenAI / Claude / 自定义 OpenAI 兼容接口）。
 */
enum class AiProvider(
    val displayName: String,
    val defaultBaseUrl: String,
    val defaultModel: String,
    val isImplemented: Boolean = true,
) {
    DEEPSEEK(
        displayName = "DeepSeek",
        defaultBaseUrl = "https://api.deepseek.com",
        defaultModel = "deepseek-chat",
        isImplemented = true,
    ),
    OPENAI(
        displayName = "OpenAI",
        defaultBaseUrl = "https://api.openai.com/v1",
        defaultModel = "gpt-4o-mini",
        isImplemented = true,
    ),
    CLAUDE(
        displayName = "Claude",
        defaultBaseUrl = "https://api.anthropic.com/v1",
        defaultModel = "claude-3-5-haiku-latest",
        isImplemented = true,
    ),
    CUSTOM(
        displayName = "自定义 (OpenAI 兼容)",
        defaultBaseUrl = "https://api.deepseek.com",
        defaultModel = "deepseek-chat",
        isImplemented = true,
    ),
}

data class AiApiConfig(
    val provider: AiProvider = AiProvider.DEEPSEEK,
    val apiKey: String = "",
    val baseUrl: String = AiProvider.DEEPSEEK.defaultBaseUrl,
    val model: String = AiProvider.DEEPSEEK.defaultModel,
) {
    val isConfigured: Boolean
        get() = apiKey.isNotBlank() && baseUrl.isNotBlank() && model.isNotBlank()
}

/**
 * 原位替换翻译结果：分别替换邮件主题与正文（HTML 邮件保留原始 DOM 排版与图片）。
 */
data class TranslatedEmail(
    val subject: String,
    val body: String,
    val translatedHtml: String? = null,
)

@Serializable
private data class ChatCompletionRequest(
    val model: String,
    val messages: List<ChatMessage>,
    val temperature: Double = 0.3,
)

@Serializable
private data class ChatMessage(
    val role: String,
    val content: String,
)

@Serializable
private data class ChatCompletionResponse(
    val choices: List<ChatChoice> = emptyList(),
)

@Serializable
private data class ChatChoice(
    val message: ChatMessage? = null,
)

@Serializable
private data class ClaudeMessagesRequest(
    val model: String,
    @SerialName("max_tokens") val maxTokens: Int = 2048,
    val system: String,
    val messages: List<ChatMessage>,
    val temperature: Double = 0.3,
)

@Serializable
private data class ClaudeMessagesResponse(
    val content: List<ClaudeContentBlock> = emptyList(),
)

@Serializable
private data class ClaudeContentBlock(
    val type: String = "",
    val text: String = "",
)

/**
 * 轻量级多模型在线 AI 客户端：
 * - 完整支持 DeepSeek / OpenAI / 自定义 OpenAI 兼容 Chat Completions 协议；
 * - 完整支持 Anthropic Claude `/v1/messages` 原生协议（x-api-key + anthropic-version）。
 */
@Singleton
class AiMailService @Inject constructor() {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun summarizeEmail(config: AiApiConfig, subject: String, body: String): Result<String> {
        return chatCompletion(
            config = config,
            systemPrompt = "你是一个专业的中文邮件助手。请用简洁的一到两句话总结邮件核心内容和待办事项，直接输出摘要，不要多余前缀。",
            userPrompt = "主题：$subject\n\n正文：\n$body",
        )
    }

    suspend fun translateEmailInPlace(
        config: AiApiConfig,
        targetLanguage: String,
        subject: String,
        body: String,
        rawHtml: String? = null,
    ): Result<TranslatedEmail> {
        if (!rawHtml.isNullOrBlank()) {
            val extracted = HtmlTranslationHelper.extractTranslatableNodes(rawHtml)
            if (extracted.segments.isNotEmpty()) {
                val numberedText = buildString {
                    append("SUBJECT: ").append(subject).append('\n')
                    extracted.segments.forEachIndexed { idx, seg ->
                        append('[').append(idx).append("] ").append(seg).append('\n')
                    }
                }
                val rawResult = chatCompletion(
                    config = config,
                    systemPrompt = """
                        你是一个精准的邮件原位翻译助手。请将用户提供的主题与编号文本逐条自然翻译为${targetLanguage}。
                        严格规则：
                        1. 第一行必须输出：SUBJECT: <翻译后的主题>
                        2. 随后每条必须严格保持原编号格式：[编号] <译文>，每条占一行，不要合并、跳过或增删编号，不要输出任何额外说明。
                    """.trimIndent(),
                    userPrompt = numberedText,
                )
                return rawResult.map { raw ->
                    val (translatedSubject, map) = HtmlTranslationHelper.parseNumberedTranslations(
                        rawOutput = raw,
                        fallbackSubject = subject,
                    )
                    if (map.isNotEmpty()) {
                        val mergedHtml = HtmlTranslationHelper.applyTranslations(extracted, map)
                        TranslatedEmail(
                            subject = translatedSubject,
                            body = map.values.joinToString("\n\n"),
                            translatedHtml = mergedHtml,
                        )
                    } else {
                        parseTranslatedEmail(raw, fallbackSubject = subject)
                    }
                }
            }
        }

        val rawResult = chatCompletion(
            config = config,
            systemPrompt = """
                你是一个精准的邮件翻译助手。请将用户提供的邮件主题与正文自然、完整地翻译为${targetLanguage}，保持段落结构与原有换行，不要截断。
                请严格按以下格式输出，不要添加任何额外说明：
                SUBJECT: <翻译后的主题>
                BODY:
                <翻译后的完整正文>
            """.trimIndent(),
            userPrompt = "SUBJECT: $subject\nBODY:\n$body",
        )
        return rawResult.map { raw -> parseTranslatedEmail(raw, fallbackSubject = subject) }
    }

    suspend fun suggestSubject(config: AiApiConfig, body: String): Result<String> {
        return chatCompletion(
            config = config,
            systemPrompt = "请根据以下邮件正文生成一个简洁、得体的邮件主题（不超过20字），只输出主题文本本身。",
            userPrompt = body,
        )
    }

    private suspend fun chatCompletion(
        config: AiApiConfig,
        systemPrompt: String,
        userPrompt: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(config.apiKey.isNotBlank()) { "请先在「设置 -> 智能邮件服务 -> AI 服务接入」中填写 API Key" }
            if (config.provider == AiProvider.CLAUDE) {
                callClaudeApi(config, systemPrompt, userPrompt)
            } else {
                callOpenAiCompatibleApi(config, systemPrompt, userPrompt)
            }
        }
    }

    private fun callOpenAiCompatibleApi(
        config: AiApiConfig,
        systemPrompt: String,
        userPrompt: String,
    ): String {
        val endpoint = buildChatCompletionsUrl(config.baseUrl)
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 45_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("Authorization", "Bearer ${config.apiKey.trim()}")
        }

        val payload = json.encodeToString(
            ChatCompletionRequest.serializer(),
            ChatCompletionRequest(
                model = config.model.trim(),
                messages = listOf(
                    ChatMessage(role = "system", content = systemPrompt),
                    ChatMessage(role = "user", content = userPrompt.take(8000)),
                ),
            ),
        )

        OutputStreamWriter(connection.outputStream, Charsets.UTF_8).use { writer ->
            writer.write(payload)
        }

        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val responseText = stream?.use { input ->
            BufferedReader(InputStreamReader(input, Charsets.UTF_8)).readText()
        }.orEmpty()

        if (code !in 200..299) {
            throw IllegalStateException("${config.provider.displayName} 接口返回错误 ($code)：${responseText.take(180)}")
        }

        val parsed = json.decodeFromString(ChatCompletionResponse.serializer(), responseText)
        return parsed.choices.firstOrNull()?.message?.content?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: throw IllegalStateException("${config.provider.displayName} 返回内容为空")
    }

    private fun callClaudeApi(
        config: AiApiConfig,
        systemPrompt: String,
        userPrompt: String,
    ): String {
        val endpoint = buildClaudeMessagesUrl(config.baseUrl)
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 45_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("x-api-key", config.apiKey.trim())
            setRequestProperty("anthropic-version", "2023-06-01")
        }

        val payload = json.encodeToString(
            ClaudeMessagesRequest.serializer(),
            ClaudeMessagesRequest(
                model = config.model.trim(),
                system = systemPrompt,
                messages = listOf(
                    ChatMessage(role = "user", content = userPrompt.take(8000)),
                ),
            ),
        )

        OutputStreamWriter(connection.outputStream, Charsets.UTF_8).use { writer ->
            writer.write(payload)
        }

        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val responseText = stream?.use { input ->
            BufferedReader(InputStreamReader(input, Charsets.UTF_8)).readText()
        }.orEmpty()

        if (code !in 200..299) {
            throw IllegalStateException("Claude 接口返回错误 ($code)：${responseText.take(180)}")
        }

        val parsed = json.decodeFromString(ClaudeMessagesResponse.serializer(), responseText)
        return parsed.content
            .filter { it.type == "text" && it.text.isNotBlank() }
            .joinToString("\n") { it.text.trim() }
            .trim()
            .takeIf { it.isNotEmpty() }
            ?: throw IllegalStateException("Claude 返回内容为空")
    }

    companion object {
        internal fun buildChatCompletionsUrl(rawBaseUrl: String): String {
            val trimmed = rawBaseUrl.trim().trimEnd('/')
            return when {
                trimmed.endsWith("/chat/completions") -> trimmed
                trimmed.endsWith("/v1") -> "$trimmed/chat/completions"
                else -> "$trimmed/v1/chat/completions"
            }
        }

        internal fun buildClaudeMessagesUrl(rawBaseUrl: String): String {
            val trimmed = rawBaseUrl.trim().trimEnd('/')
            return when {
                trimmed.endsWith("/messages") -> trimmed
                trimmed.endsWith("/v1") -> "$trimmed/messages"
                else -> "$trimmed/v1/messages"
            }
        }

        internal fun parseTranslatedEmail(raw: String, fallbackSubject: String): TranslatedEmail {
            val subjectRegex = Regex("^SUBJECT:\\s*(.+)$", setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE))
            val bodyRegex = Regex("BODY:\\s*\\r?\\n?([\\s\\S]*)$", RegexOption.IGNORE_CASE)
            val parsedSubject = subjectRegex.find(raw)?.groupValues?.getOrNull(1)?.trim()
                ?.takeIf { it.isNotEmpty() } ?: fallbackSubject
            val parsedBody = bodyRegex.find(raw)?.groupValues?.getOrNull(1)?.trim()
                ?.takeIf { it.isNotEmpty() } ?: raw.trim()
            return TranslatedEmail(subject = parsedSubject, body = parsedBody)
        }
    }
}
