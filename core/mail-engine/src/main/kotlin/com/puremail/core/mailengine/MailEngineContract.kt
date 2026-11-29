package com.puremail.core.mailengine

import com.puremail.core.model.MailAccount

/**
 * 邮件协议引擎契约（M0 骨架占位），M3 将提供基于 Angus Mail 的 IMAP/SMTP/IDLE 实现。
 */
interface MailEngineContract {
    suspend fun verifyConnection(account: MailAccount): Result<Unit>
}
