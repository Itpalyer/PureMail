package com.puremail.feature.tbqrcode

import com.puremail.core.model.AuthType
import com.puremail.core.model.ConnectionSecurity
import com.puremail.core.model.ProtocolType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Thunderbird Windows 桌面版「导出到移动设备」Version 1 二维码解析器。
 *
 * 严格遵循 references/thunderbird-android 中的 QrCodePayloadAdapter 与 IntValueMapper：
 * [1, [seq, end], [inProto, host, port, sec, auth, user, accountName?, password?], [[[outProto, host, port, sec, auth, user, password?], [email, displayName], ...]], ...]
 */
@Singleton
class TbQrPayloadParser @Inject constructor() : TbQrCodeContract {

    private val json = Json { ignoreUnknownKeys = true }

    override fun isSupportedPayload(rawPayload: String): Boolean = parse(rawPayload).isSuccess

    fun parse(rawPayload: String): Result<TbQrPackage> = runCatching {
        val root = json.parseToJsonElement(rawPayload.trim()).jsonArray
        require(root.size >= 4) { "二维码格式不完整，至少需要版本号、分片信息与一组账号配置" }

        val version = root[0].jsonPrimitive.int
        require(version == 1) { "暂不支持的 Thunderbird 同步协议版本：$version（当前支持 Version 1）" }

        val misc = root[1].jsonArray
        require(misc.size >= 2) { "缺少分片序号信息" }
        val sequenceNumber = misc[0].jsonPrimitive.int
        val sequenceEnd = misc[1].jsonPrimitive.int
        require(sequenceNumber >= 1 && sequenceEnd >= sequenceNumber) {
            "分片序号非法：$sequenceNumber/$sequenceEnd"
        }

        // 从索引 2 开始，每两个元素组成一个账号：[incomingServer, outgoingServers]
        val remainingCount = root.size - 2
        require(remainingCount >= 2 && remainingCount % 2 == 0) {
            "账号数组结构异常：收件与发件配置未成对出现"
        }

        val accounts = buildList {
            var index = 2
            while (index + 1 < root.size) {
                val incomingArr = root[index].jsonArray
                val outgoingArr = root[index + 1].jsonArray
                add(parseAccount(incomingArr, outgoingArr))
                index += 2
            }
        }

        TbQrPackage(
            version = version,
            sequenceNumber = sequenceNumber,
            sequenceEnd = sequenceEnd,
            accounts = accounts,
        )
    }

    private fun parseAccount(incomingArr: JsonArray, outgoingArr: JsonArray): TbQrAccount {
        require(incomingArr.size >= 6) { "收件服务器配置字段不足" }
        val inProtocol = mapIncomingProtocol(incomingArr[0].jsonPrimitive.int)
        val inHost = incomingArr[1].jsonPrimitive.content.trim()
        val inPort = incomingArr[2].jsonPrimitive.int
        val inSecurity = mapConnectionSecurity(incomingArr[3].jsonPrimitive.int)
        val inAuth = mapAuthType(incomingArr[4].jsonPrimitive.int)
        val inUser = incomingArr[5].jsonPrimitive.content
        val rawAccountName = incomingArr.getOrNull(6)?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
        val inPassword = incomingArr.getOrNull(7)?.jsonPrimitive?.content?.takeIf { it.isNotEmpty() }

        require(inHost.isNotEmpty() && inPort in 1..65535) { "收件服务器地址或端口无效：$inHost:$inPort" }

        val incoming = TbQrServerConfig(
            protocol = inProtocol,
            hostname = inHost,
            port = inPort,
            security = inSecurity,
            authType = inAuth,
            username = inUser,
            password = inPassword,
        )

        require(outgoingArr.isNotEmpty()) { "至少需要一个发件服务器配置" }
        val outgoingGroups = outgoingArr.map { groupElement ->
            val groupArr = groupElement.jsonArray
            require(groupArr.size >= 2) { "发件服务器组缺少身份信息" }

            val outServerArr = groupArr[0].jsonArray
            require(outServerArr.size >= 6) { "发件服务器配置字段不足" }
            val outProtocol = mapOutgoingProtocol(outServerArr[0].jsonPrimitive.int)
            val outHost = outServerArr[1].jsonPrimitive.content.trim()
            val outPort = outServerArr[2].jsonPrimitive.int
            val outSecurity = mapConnectionSecurity(outServerArr[3].jsonPrimitive.int)
            val outAuth = mapAuthType(outServerArr[4].jsonPrimitive.int)
            val outUser = outServerArr[5].jsonPrimitive.content
            val outPassword = outServerArr.getOrNull(6)?.jsonPrimitive?.content?.takeIf { it.isNotEmpty() }

            require(outHost.isNotEmpty() && outPort in 1..65535) { "发件服务器地址或端口无效：$outHost:$outPort" }

            val identities = (1 until groupArr.size).map { idIdx ->
                val idArr = groupArr[idIdx].jsonArray
                require(idArr.size >= 2) { "发件身份字段不足" }
                TbQrIdentity(
                    emailAddress = idArr[0].jsonPrimitive.content.trim(),
                    displayName = idArr[1].jsonPrimitive.content.trim(),
                )
            }

            TbQrOutgoingGroup(
                outgoingServer = TbQrServerConfig(
                    protocol = outProtocol,
                    hostname = outHost,
                    port = outPort,
                    security = outSecurity,
                    authType = outAuth,
                    username = outUser,
                    password = outPassword,
                ),
                identities = identities,
            )
        }

        val fallbackName = outgoingGroups.first().identities.first().emailAddress
        return TbQrAccount(
            accountName = rawAccountName ?: fallbackName,
            incomingServer = incoming,
            outgoingGroups = outgoingGroups,
        )
    }

    private fun mapIncomingProtocol(code: Int): ProtocolType = when (code) {
        0 -> ProtocolType.IMAP
        1 -> ProtocolType.POP3
        else -> throw IllegalArgumentException("不支持的收件协议编码：$code")
    }

    private fun mapOutgoingProtocol(code: Int): ProtocolType = when (code) {
        0 -> ProtocolType.SMTP
        else -> throw IllegalArgumentException("不支持的发件协议编码：$code")
    }

    private fun mapConnectionSecurity(code: Int): ConnectionSecurity = when (code) {
        0 -> ConnectionSecurity.PLAIN
        1, 2 -> ConnectionSecurity.STARTTLS
        3 -> ConnectionSecurity.TLS
        else -> throw IllegalArgumentException("不支持的连接安全编码：$code")
    }

    private fun mapAuthType(code: Int): AuthType = when (code) {
        0 -> AuthType.NONE
        1 -> AuthType.PASSWORD_CLEARTEXT
        2 -> AuthType.PASSWORD_ENCRYPTED
        3 -> throw IllegalArgumentException("暂不支持 GSSAPI 认证方式")
        4 -> throw IllegalArgumentException("暂不支持 NTLM 认证方式")
        5 -> AuthType.TLS_CERTIFICATE
        6 -> AuthType.OAUTH2
        else -> throw IllegalArgumentException("不支持的认证类型编码：$code")
    }
}

/**
 * Thunderbird 多码分片扫描合并器（处理 sequenceNumber / sequenceEnd）。
 */
class TbQrSequenceMerger {
    private val collected = linkedMapOf<Int, TbQrPackage>()
    private var expectedTotal: Int? = null

    sealed interface MergeState {
        data class Progress(val scannedCount: Int, val totalCount: Int, val isDuplicate: Boolean) : MergeState
        data class Completed(val accounts: List<TbQrAccount>) : MergeState
        data class Error(val message: String) : MergeState
    }

    fun addPackage(pkg: TbQrPackage): MergeState {
        val currentTotal = expectedTotal
        if (currentTotal != null && currentTotal != pkg.sequenceEnd) {
            return MergeState.Error("检测到不同批次的二维码（预期共 $currentTotal 份，当前为 ${pkg.sequenceEnd} 份），请重置后重新扫描")
        }
        expectedTotal = pkg.sequenceEnd
        val isDuplicate = collected.containsKey(pkg.sequenceNumber)
        collected[pkg.sequenceNumber] = pkg

        return if (collected.size == pkg.sequenceEnd) {
            val mergedAccounts = (1..pkg.sequenceEnd).flatMap { seq ->
                collected[seq]?.accounts.orEmpty()
            }
            MergeState.Completed(mergedAccounts)
        } else {
            MergeState.Progress(
                scannedCount = collected.size,
                totalCount = pkg.sequenceEnd,
                isDuplicate = isDuplicate,
            )
        }
    }

    fun reset() {
        collected.clear()
        expectedTotal = null
    }
}
