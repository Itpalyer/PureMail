package com.puremail.core.database.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.pureMailDataStore: DataStore<Preferences> by preferencesDataStore(name = "puremail_settings")

data class StoredMailPreferences(
    val previewLines: Int = 1,
    val showAvatarInList: Boolean = true,
    val autoThreadMessages: Boolean = true,
    val bccSelfOnSend: Boolean = false,
    val loadFullBodyOnMobileData: Boolean = false,
    val aiSmartNamingEnabled: Boolean = true,
    val aiSummaryEnabled: Boolean = true,
    val aiTranslateEnabled: Boolean = true,
    val aiTranslateTargetLanguage: String = "简体中文",
    val aiProviderName: String = "DEEPSEEK",
    val aiApiKey: String = "",
    val aiBaseUrl: String = "https://api.deepseek.com",
    val aiModel: String = "deepseek-chat",
    val trustedImageOrigins: Set<String> = emptySet(),
    val syncBatchSize: Int = 20,
    val newMailNotificationEnabled: Boolean = true,
    val syncIntervalMinutes: Int = 15,
    val filterRules: Set<String> = emptySet(),
    val blockedSenders: Set<String> = emptySet(),
    val threadingModeName: String = "BY_CONVERSATION",
    val enabledThreadingRules: Set<String> = setOf("BY_CONVERSATION"),
    val aiProviderConfigsRaw: String = "",
    val themeModeName: String = "SYSTEM",
    val appLanguageName: String = "SYSTEM",
    val aiMasterEnabled: Boolean = true,
    val signatureEnabled: Boolean = true,
    val signaturesJson: String = "",
    val defaultSignatureId: String = "",
)

/**
 * 基于 Jetpack DataStore 的设置持久化仓库（含邮箱偏好与 DeepSeek/OpenAI/Claude API 配置）。
 */
@Singleton
class SettingsDataStore @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private object Keys {
        val PREVIEW_LINES = intPreferencesKey("preview_lines")
        val SHOW_AVATAR = booleanPreferencesKey("show_avatar")
        val AUTO_THREAD = booleanPreferencesKey("auto_thread")
        val BCC_SELF = booleanPreferencesKey("bcc_self")
        val LOAD_FULL_MOBILE = booleanPreferencesKey("load_full_mobile")
        val AI_SMART_NAMING = booleanPreferencesKey("ai_smart_naming")
        val AI_SUMMARY = booleanPreferencesKey("ai_summary")
        val AI_TRANSLATE = booleanPreferencesKey("ai_translate")
        val AI_TRANSLATE_LANG = stringPreferencesKey("ai_translate_lang")
        val AI_PROVIDER = stringPreferencesKey("ai_provider")
        val AI_API_KEY = stringPreferencesKey("ai_api_key")
        val AI_BASE_URL = stringPreferencesKey("ai_base_url")
        val AI_MODEL = stringPreferencesKey("ai_model")
        val TRUSTED_IMAGE_ORIGINS = stringSetPreferencesKey("trusted_image_origins")
        val SYNC_BATCH_SIZE = intPreferencesKey("sync_batch_size")
        val NEW_MAIL_NOTIFY = booleanPreferencesKey("new_mail_notify")
        val SYNC_INTERVAL_MINUTES = intPreferencesKey("sync_interval_minutes")
        val FILTER_RULES = stringSetPreferencesKey("filter_rules")
        val BLOCKED_SENDERS = stringSetPreferencesKey("blocked_senders")
        val THREADING_MODE = stringPreferencesKey("threading_mode")
        val ENABLED_THREADING_RULES = stringSetPreferencesKey("enabled_threading_rules")
        val AI_PROVIDER_CONFIGS_RAW = stringPreferencesKey("ai_provider_configs_raw")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val AI_MASTER_ENABLED = booleanPreferencesKey("ai_master_enabled")
        val SIGNATURE_ENABLED = booleanPreferencesKey("signature_enabled")
        val SIGNATURES_JSON = stringPreferencesKey("signatures_json")
        val DEFAULT_SIGNATURE_ID = stringPreferencesKey("default_signature_id")
    }

    val preferences: Flow<StoredMailPreferences> = context.pureMailDataStore.data.map { prefs ->
        val legacyMode = prefs[Keys.THREADING_MODE] ?: if (prefs[Keys.AUTO_THREAD] == false) "OFF" else "BY_CONVERSATION"
        val defaultRules = if (legacyMode == "OFF") emptySet() else setOf(legacyMode)
        StoredMailPreferences(
            previewLines = prefs[Keys.PREVIEW_LINES] ?: 1,
            showAvatarInList = prefs[Keys.SHOW_AVATAR] ?: true,
            autoThreadMessages = prefs[Keys.AUTO_THREAD] ?: true,
            bccSelfOnSend = prefs[Keys.BCC_SELF] ?: false,
            loadFullBodyOnMobileData = prefs[Keys.LOAD_FULL_MOBILE] ?: false,
            aiSmartNamingEnabled = prefs[Keys.AI_SMART_NAMING] ?: true,
            aiSummaryEnabled = prefs[Keys.AI_SUMMARY] ?: true,
            aiTranslateEnabled = prefs[Keys.AI_TRANSLATE] ?: true,
            aiTranslateTargetLanguage = prefs[Keys.AI_TRANSLATE_LANG] ?: "简体中文",
            aiProviderName = prefs[Keys.AI_PROVIDER] ?: "DEEPSEEK",
            aiApiKey = prefs[Keys.AI_API_KEY] ?: "",
            aiBaseUrl = prefs[Keys.AI_BASE_URL] ?: "https://api.deepseek.com",
            aiModel = prefs[Keys.AI_MODEL] ?: "deepseek-chat",
            trustedImageOrigins = prefs[Keys.TRUSTED_IMAGE_ORIGINS] ?: emptySet(),
            syncBatchSize = prefs[Keys.SYNC_BATCH_SIZE] ?: 20,
            newMailNotificationEnabled = prefs[Keys.NEW_MAIL_NOTIFY] ?: true,
            syncIntervalMinutes = prefs[Keys.SYNC_INTERVAL_MINUTES] ?: 15,
            filterRules = prefs[Keys.FILTER_RULES] ?: emptySet(),
            blockedSenders = prefs[Keys.BLOCKED_SENDERS] ?: emptySet(),
            threadingModeName = legacyMode,
            enabledThreadingRules = prefs[Keys.ENABLED_THREADING_RULES] ?: defaultRules,
            aiProviderConfigsRaw = prefs[Keys.AI_PROVIDER_CONFIGS_RAW] ?: "",
            themeModeName = prefs[Keys.THEME_MODE] ?: "SYSTEM",
            appLanguageName = prefs[Keys.APP_LANGUAGE] ?: "SYSTEM",
            aiMasterEnabled = prefs[Keys.AI_MASTER_ENABLED] ?: true,
            signatureEnabled = prefs[Keys.SIGNATURE_ENABLED] ?: true,
            signaturesJson = prefs[Keys.SIGNATURES_JSON] ?: "",
            defaultSignatureId = prefs[Keys.DEFAULT_SIGNATURE_ID] ?: "",
        )
    }

    suspend fun update(transform: (StoredMailPreferences) -> StoredMailPreferences) {
        context.pureMailDataStore.edit { prefs ->
            val legacyMode = prefs[Keys.THREADING_MODE] ?: if (prefs[Keys.AUTO_THREAD] == false) "OFF" else "BY_CONVERSATION"
            val defaultRules = if (legacyMode == "OFF") emptySet() else setOf(legacyMode)
            val current = StoredMailPreferences(
                previewLines = prefs[Keys.PREVIEW_LINES] ?: 1,
                showAvatarInList = prefs[Keys.SHOW_AVATAR] ?: true,
                autoThreadMessages = prefs[Keys.AUTO_THREAD] ?: true,
                bccSelfOnSend = prefs[Keys.BCC_SELF] ?: false,
                loadFullBodyOnMobileData = prefs[Keys.LOAD_FULL_MOBILE] ?: false,
                aiSmartNamingEnabled = prefs[Keys.AI_SMART_NAMING] ?: true,
                aiSummaryEnabled = prefs[Keys.AI_SUMMARY] ?: true,
                aiTranslateEnabled = prefs[Keys.AI_TRANSLATE] ?: true,
                aiTranslateTargetLanguage = prefs[Keys.AI_TRANSLATE_LANG] ?: "简体中文",
                aiProviderName = prefs[Keys.AI_PROVIDER] ?: "DEEPSEEK",
                aiApiKey = prefs[Keys.AI_API_KEY] ?: "",
                aiBaseUrl = prefs[Keys.AI_BASE_URL] ?: "https://api.deepseek.com",
                aiModel = prefs[Keys.AI_MODEL] ?: "deepseek-chat",
                trustedImageOrigins = prefs[Keys.TRUSTED_IMAGE_ORIGINS] ?: emptySet(),
                syncBatchSize = prefs[Keys.SYNC_BATCH_SIZE] ?: 20,
                newMailNotificationEnabled = prefs[Keys.NEW_MAIL_NOTIFY] ?: true,
                syncIntervalMinutes = prefs[Keys.SYNC_INTERVAL_MINUTES] ?: 15,
                filterRules = prefs[Keys.FILTER_RULES] ?: emptySet(),
                blockedSenders = prefs[Keys.BLOCKED_SENDERS] ?: emptySet(),
                threadingModeName = legacyMode,
                enabledThreadingRules = prefs[Keys.ENABLED_THREADING_RULES] ?: defaultRules,
                aiProviderConfigsRaw = prefs[Keys.AI_PROVIDER_CONFIGS_RAW] ?: "",
                themeModeName = prefs[Keys.THEME_MODE] ?: "SYSTEM",
                appLanguageName = prefs[Keys.APP_LANGUAGE] ?: "SYSTEM",
                aiMasterEnabled = prefs[Keys.AI_MASTER_ENABLED] ?: true,
                signatureEnabled = prefs[Keys.SIGNATURE_ENABLED] ?: true,
                signaturesJson = prefs[Keys.SIGNATURES_JSON] ?: "",
                defaultSignatureId = prefs[Keys.DEFAULT_SIGNATURE_ID] ?: "",
            )
            val updated = transform(current)
            prefs[Keys.PREVIEW_LINES] = updated.previewLines
            prefs[Keys.SHOW_AVATAR] = updated.showAvatarInList
            prefs[Keys.AUTO_THREAD] = updated.autoThreadMessages
            prefs[Keys.BCC_SELF] = updated.bccSelfOnSend
            prefs[Keys.LOAD_FULL_MOBILE] = updated.loadFullBodyOnMobileData
            prefs[Keys.AI_SMART_NAMING] = updated.aiSmartNamingEnabled
            prefs[Keys.AI_SUMMARY] = updated.aiSummaryEnabled
            prefs[Keys.AI_TRANSLATE] = updated.aiTranslateEnabled
            prefs[Keys.AI_TRANSLATE_LANG] = updated.aiTranslateTargetLanguage
            prefs[Keys.AI_PROVIDER] = updated.aiProviderName
            prefs[Keys.AI_API_KEY] = updated.aiApiKey
            prefs[Keys.AI_BASE_URL] = updated.aiBaseUrl
            prefs[Keys.AI_MODEL] = updated.aiModel
            prefs[Keys.TRUSTED_IMAGE_ORIGINS] = updated.trustedImageOrigins
            prefs[Keys.SYNC_BATCH_SIZE] = updated.syncBatchSize
            prefs[Keys.NEW_MAIL_NOTIFY] = updated.newMailNotificationEnabled
            prefs[Keys.SYNC_INTERVAL_MINUTES] = updated.syncIntervalMinutes
            prefs[Keys.FILTER_RULES] = updated.filterRules
            prefs[Keys.BLOCKED_SENDERS] = updated.blockedSenders
            prefs[Keys.THREADING_MODE] = updated.threadingModeName
            prefs[Keys.ENABLED_THREADING_RULES] = updated.enabledThreadingRules
            prefs[Keys.AI_PROVIDER_CONFIGS_RAW] = updated.aiProviderConfigsRaw
            prefs[Keys.THEME_MODE] = updated.themeModeName
            prefs[Keys.APP_LANGUAGE] = updated.appLanguageName
            prefs[Keys.AI_MASTER_ENABLED] = updated.aiMasterEnabled
            prefs[Keys.SIGNATURE_ENABLED] = updated.signatureEnabled
            prefs[Keys.SIGNATURES_JSON] = updated.signaturesJson
            prefs[Keys.DEFAULT_SIGNATURE_ID] = updated.defaultSignatureId
        }
    }
}
