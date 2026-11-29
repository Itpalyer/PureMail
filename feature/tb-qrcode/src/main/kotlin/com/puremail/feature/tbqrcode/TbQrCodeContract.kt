package com.puremail.feature.tbqrcode

/**
 * Thunderbird Windows 扫码同步模块契约（M0 骨架占位），M2 实现 Version 1 紧凑数组协议解析。
 */
interface TbQrCodeContract {
    fun isSupportedPayload(rawPayload: String): Boolean
}
