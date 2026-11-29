package com.puremail.feature.tbqrcode

import com.puremail.core.model.AuthType
import com.puremail.core.model.ConnectionSecurity
import com.puremail.core.model.ProtocolType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TbQrPayloadParserTest {

    private val parser = TbQrPayloadParser()

    @Test
    fun `parses valid Thunderbird Version 1 single QR payload with password`() {
        val payload = """
            [
              1,
              [1, 1],
              [0, "imap.163.com", 993, 3, 1, "demo@163.com", "网易工作邮箱", "AUTH_CODE_123"],
              [
                [
                  [0, "smtp.163.com", 465, 3, 1, "demo@163.com", "AUTH_CODE_123"],
                  ["demo@163.com", "张三"]
                ]
              ]
            ]
        """.trimIndent()

        val result = parser.parse(payload).getOrThrow()
        assertEquals(1, result.version)
        assertEquals(1, result.sequenceNumber)
        assertEquals(1, result.sequenceEnd)
        assertEquals(1, result.accounts.size)

        val account = result.accounts.first()
        assertEquals("网易工作邮箱", account.accountName)
        assertEquals("demo@163.com", account.primaryEmail)
        assertEquals("张三", account.primaryDisplayName)
        assertEquals(ProtocolType.IMAP, account.incomingServer.protocol)
        assertEquals(ConnectionSecurity.TLS, account.incomingServer.security)
        assertEquals(AuthType.PASSWORD_CLEARTEXT, account.incomingServer.authType)
        assertFalse(account.needsCredentials)
    }

    @Test
    fun `falls back accountName to first identity email and flags missing password or OAuth2`() {
        val payload = """
            [
              1,
              [1, 1],
              [0, "imap.gmail.com", 993, 3, 6, "alice@gmail.com", ""],
              [
                [
                  [0, "smtp.gmail.com", 465, 3, 6, "alice@gmail.com"],
                  ["alice@gmail.com", "Alice"]
                ]
              ]
            ]
        """.trimIndent()

        val account = parser.parse(payload).getOrThrow().accounts.first()
        assertEquals("alice@gmail.com", account.accountName)
        assertNull(account.incomingServer.password)
        assertEquals(AuthType.OAUTH2, account.incomingServer.authType)
        assertTrue(account.needsCredentials)
    }

    @Test
    fun `merges multi-part QR sequence and rejects unsupported version`() {
        val part1 = """
            [1,[1,2],[0,"imap.qq.com",993,3,1,"a@qq.com","QQ邮箱","pwd1"],[[[0,"smtp.qq.com",465,3,1,"a@qq.com","pwd1"],["a@qq.com","用户A"]]]]
        """.trimIndent()
        val part2 = """
            [1,[2,2],[0,"imap.139.com",993,3,1,"b@139.com","139邮箱","pwd2"],[[[0,"smtp.139.com",465,3,1,"b@139.com","pwd2"],["b@139.com","用户B"]]]]
        """.trimIndent()

        val merger = TbQrSequenceMerger()
        val state1 = merger.addPackage(parser.parse(part1).getOrThrow())
        assertTrue(state1 is TbQrSequenceMerger.MergeState.Progress)
        assertEquals(1, (state1 as TbQrSequenceMerger.MergeState.Progress).scannedCount)

        val state2 = merger.addPackage(parser.parse(part2).getOrThrow())
        assertTrue(state2 is TbQrSequenceMerger.MergeState.Completed)
        val merged = (state2 as TbQrSequenceMerger.MergeState.Completed).accounts
        assertEquals(2, merged.size)
        assertEquals("a@qq.com", merged[0].primaryEmail)
        assertEquals("b@139.com", merged[1].primaryEmail)

        val badVersion = """[2,[1,1],[0,"imap.qq.com",993,3,1,"a@qq.com"],[[[0,"smtp.qq.com",465,3,1,"a@qq.com"],["a@qq.com","A"]]]]"""
        assertTrue(parser.parse(badVersion).isFailure)
    }
}
