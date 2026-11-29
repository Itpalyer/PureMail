package com.puremail.feature.tbqrcode

import com.puremail.core.model.AuthType
import com.puremail.core.model.ConnectionSecurity
import com.puremail.core.model.ProtocolType

/**
 * Thunderbird 桌面端二维码导出的完整账号配置模型。
 * 对齐 references/thunderbird-android/feature/migration/qrcode/.../AccountData.kt
 */
data class TbQrPackage(
    val version: Int,
    val sequenceNumber: Int,
    val sequenceEnd: Int,
    val accounts: List<TbQrAccount>,
)

data class TbQrAccount(
    val accountName: String,
    val incomingServer: TbQrServerConfig,
    val outgoingGroups: List<TbQrOutgoingGroup>,
) {
    val primaryEmail: String
        get() = outgoingGroups.firstOrNull()?.identities?.firstOrNull()?.emailAddress
            ?: incomingServer.username

    val primaryDisplayName: String
        get() = outgoingGroups.firstOrNull()?.identities?.firstOrNull()?.displayName
            ?.takeIf { it.isNotBlank() }
            ?: accountName

    val needsCredentials: Boolean
        get() = incomingServer.authType == AuthType.OAUTH2 ||
            (incomingServer.authType != AuthType.NONE && incomingServer.password.isNullOrBlank())
}

data class TbQrServerConfig(
    val protocol: ProtocolType,
    val hostname: String,
    val port: Int,
    val security: ConnectionSecurity,
    val authType: AuthType,
    val username: String,
    val password: String?,
)

data class TbQrOutgoingGroup(
    val outgoingServer: TbQrServerConfig,
    val identities: List<TbQrIdentity>,
)

data class TbQrIdentity(
    val emailAddress: String,
    val displayName: String,
)
