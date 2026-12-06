package com.puremail.core.mailengine

import com.puremail.core.database.dao.CalendarEventDao
import com.puremail.core.database.dao.ContactDao
import com.puremail.core.database.dao.SyncProfileDao
import com.puremail.core.database.entity.CalendarEventEntity
import com.puremail.core.database.entity.ContactEntity
import com.puremail.core.database.entity.SyncProfileEntity
import com.puremail.core.database.security.CredentialCipher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class ExternalSyncResult(
    val importedEvents: Int = 0,
    val importedContacts: Int = 0,
)

/**
 * 生产级 Exchange EWS + CalDAV + CardDAV 同步引擎：
 * - Exchange EWS：通过标准 SOAP 1.1 请求同步日程（CalendarView）与企业联系人（DistinguishedFolderId="contacts"），支持推送本地新建日程至 Exchange；
 * - CalDAV：通过 REPORT calendar-query + VEVENT 解析同步通用日历，支持 PUT .ics；
 * - CardDAV：通过 REPORT addressbook-query + vCard 解析同步通用联系人。
 */
@Singleton
class ExchangeAndDavSyncEngine @Inject constructor(
    private val syncProfileDao: SyncProfileDao,
    private val calendarEventDao: CalendarEventDao,
    private val contactDao: ContactDao,
    private val credentialCipher: CredentialCipher,
) {

    suspend fun syncProfile(profileId: Long): Result<ExternalSyncResult> = withContext(Dispatchers.IO) {
        val profile = syncProfileDao.getById(profileId)
            ?: return@withContext Result.failure(IllegalArgumentException("同步配置不存在"))
        syncProfileEntity(profile)
    }

    suspend fun syncAllProfiles(): Map<Long, Result<ExternalSyncResult>> = withContext(Dispatchers.IO) {
        syncProfileDao.getAll().associate { profile ->
            profile.id to syncProfileEntity(profile)
        }
    }

    suspend fun syncProfileEntity(profile: SyncProfileEntity): Result<ExternalSyncResult> = withContext(Dispatchers.IO) {
        val result = runCatching {
            val password = credentialCipher.decrypt(profile.encryptedPassword).orEmpty()
            require(profile.serverUrl.isNotBlank()) { "服务器地址不能为空" }
            require(profile.username.isNotBlank()) { "用户名不能为空" }
            require(password.isNotBlank()) { "密码不能为空" }

            var importedEvents = 0
            var importedContacts = 0

            when (profile.protocol.uppercase()) {
                "EXCHANGE_EWS" -> {
                    val endpoint = normalizeEwsEndpoint(profile.serverUrl)
                    if (profile.syncCalendar) {
                        val events = fetchExchangeEvents(endpoint, profile.username, password, profile.name)
                        importedEvents = upsertRemoteEvents(events)
                    }
                    if (profile.syncContacts) {
                        val contacts = fetchExchangeContacts(endpoint, profile.username, password)
                        importedContacts = upsertRemoteContacts(contacts)
                    }
                }
                "CALDAV" -> {
                    if (profile.syncCalendar) {
                        val events = fetchCalDavEvents(profile.serverUrl.trim(), profile.username, password, profile.name)
                        importedEvents = upsertRemoteEvents(events)
                    }
                }
                "CARDDAV" -> {
                    if (profile.syncContacts) {
                        val contacts = fetchCardDavContacts(profile.serverUrl.trim(), profile.username, password)
                        importedContacts = upsertRemoteContacts(contacts)
                    }
                }
                else -> error("不支持的同步协议：${profile.protocol}")
            }
            ExternalSyncResult(importedEvents = importedEvents, importedContacts = importedContacts)
        }

        result.onSuccess {
            syncProfileDao.updateSyncStatus(profile.id, System.currentTimeMillis(), null)
        }.onFailure { err ->
            syncProfileDao.updateSyncStatus(profile.id, profile.lastSyncedMillis, err.message ?: "同步失败")
        }
        result
    }

    suspend fun pushEventToProfile(profileId: Long, event: CalendarEventEntity): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val profile = syncProfileDao.getById(profileId) ?: error("同步配置不存在")
            val password = credentialCipher.decrypt(profile.encryptedPassword).orEmpty()
            require(password.isNotBlank()) { "同步配置缺少密码" }

            when (profile.protocol.uppercase()) {
                "EXCHANGE_EWS" -> {
                    val endpoint = normalizeEwsEndpoint(profile.serverUrl)
                    val soap = buildEwsCreateCalendarItemSoap(event)
                    val response = executeHttp(
                        url = endpoint,
                        method = "POST",
                        username = profile.username,
                        password = password,
                        contentType = "text/xml; charset=utf-8",
                        body = soap,
                    )
                    if (!response.contains("ResponseCode>NoError<", ignoreCase = true)) {
                        error("Exchange 创建日程失败")
                    }
                    val remoteId = extractXmlTagText(response, "ItemId", "Id") ?: UUID.randomUUID().toString()
                    calendarEventDao.insert(
                        event.copy(
                            sourceType = "EXCHANGE",
                            remoteUid = remoteId,
                            calendarAccountName = profile.name,
                            updatedAtMillis = System.currentTimeMillis(),
                        ),
                    )
                    remoteId
                }
                "CALDAV" -> {
                    val uid = event.remoteUid ?: "${UUID.randomUUID()}@puremail.app"
                    val base = profile.serverUrl.trim().trimEnd('/')
                    val itemUrl = "$base/$uid.ics"
                    val ics = buildIcsEventPayload(uid, event)
                    executeHttp(
                        url = itemUrl,
                        method = "PUT",
                        username = profile.username,
                        password = password,
                        contentType = "text/calendar; charset=utf-8",
                        body = ics,
                    )
                    calendarEventDao.insert(
                        event.copy(
                            sourceType = "CALDAV",
                            remoteUid = uid,
                            calendarAccountName = profile.name,
                            updatedAtMillis = System.currentTimeMillis(),
                        ),
                    )
                    uid
                }
                else -> error("当前配置不支持回写日历事件")
            }
        }
    }

    private suspend fun upsertRemoteEvents(events: List<CalendarEventEntity>): Int {
        var count = 0
        for (ev in events) {
            val uid = ev.remoteUid ?: continue
            val existing = calendarEventDao.findByRemoteUid(uid, ev.sourceType)
            if (existing != null) {
                calendarEventDao.insert(
                    existing.copy(
                        title = ev.title,
                        description = ev.description,
                        location = ev.location,
                        startMillis = ev.startMillis,
                        endMillis = ev.endMillis,
                        isAllDay = ev.isAllDay,
                        updatedAtMillis = System.currentTimeMillis(),
                    ),
                )
            } else {
                calendarEventDao.insert(ev)
            }
            count++
        }
        return count
    }

    private suspend fun upsertRemoteContacts(contacts: List<ContactEntity>): Int {
        var count = 0
        for (c in contacts) {
            if (c.email.isBlank() || !c.email.contains("@")) continue
            val existing = contactDao.getByEmail(c.email)
            if (existing != null) {
                contactDao.insertAll(
                    listOf(
                        existing.copy(
                            name = c.name.ifBlank { existing.name },
                            note = c.note.ifBlank { existing.note },
                            messageCount = maxOf(existing.messageCount, 2),
                        ),
                    ),
                )
            } else {
                contactDao.insert(c.copy(messageCount = maxOf(c.messageCount, 2)))
            }
            count++
        }
        return count
    }

    private fun fetchExchangeEvents(
        endpoint: String,
        username: String,
        password: String,
        accountLabel: String,
    ): List<CalendarEventEntity> {
        val now = System.currentTimeMillis()
        val startIso = formatIsoUtc(now - 90L * 24L * 3600L * 1000L)
        val endIso = formatIsoUtc(now + 180L * 24L * 3600L * 1000L)
        val soap = buildEwsFindCalendarSoap(startIso, endIso)
        val xml = executeHttp(
            url = endpoint,
            method = "POST",
            username = username,
            password = password,
            contentType = "text/xml; charset=utf-8",
            body = soap,
        )
        return parseEwsCalendarXml(xml, accountLabel)
    }

    private fun fetchExchangeContacts(
        endpoint: String,
        username: String,
        password: String,
    ): List<ContactEntity> {
        val soap = buildEwsFindContactsSoap()
        val xml = executeHttp(
            url = endpoint,
            method = "POST",
            username = username,
            password = password,
            contentType = "text/xml; charset=utf-8",
            body = soap,
        )
        return parseEwsContactsXml(xml)
    }

    private fun fetchCalDavEvents(
        serverUrl: String,
        username: String,
        password: String,
        accountLabel: String,
    ): List<CalendarEventEntity> {
        val reportXml = """
            <?xml version="1.0" encoding="utf-8" ?>
            <C:calendar-query xmlns:D="DAV:" xmlns:C="urn:ietf:params:xml:ns:caldav">
              <D:prop>
                <D:getetag/>
                <C:calendar-data/>
              </D:prop>
              <C:filter>
                <C:comp-filter name="VCALENDAR">
                  <C:comp-filter name="VEVENT"/>
                </C:comp-filter>
              </C:filter>
            </C:calendar-query>
        """.trimIndent()
        val response = executeHttp(
            url = serverUrl,
            method = "REPORT",
            username = username,
            password = password,
            contentType = "application/xml; charset=utf-8",
            body = reportXml,
            extraHeaders = mapOf("Depth" to "1"),
        )
        return parseIcsEventsFromDavResponse(response, accountLabel)
    }

    private fun fetchCardDavContacts(
        serverUrl: String,
        username: String,
        password: String,
    ): List<ContactEntity> {
        val reportXml = """
            <?xml version="1.0" encoding="utf-8" ?>
            <C:addressbook-query xmlns:D="DAV:" xmlns:C="urn:ietf:params:xml:ns:carddav">
              <D:prop>
                <D:getetag/>
                <C:address-data/>
              </D:prop>
            </C:addressbook-query>
        """.trimIndent()
        val response = executeHttp(
            url = serverUrl,
            method = "REPORT",
            username = username,
            password = password,
            contentType = "application/xml; charset=utf-8",
            body = reportXml,
            extraHeaders = mapOf("Depth" to "1"),
        )
        return parseVCardsFromDavResponse(response)
    }

    private fun executeHttp(
        url: String,
        method: String,
        username: String,
        password: String,
        contentType: String,
        body: String,
        extraHeaders: Map<String, String> = emptyMap(),
    ): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 12_000
            readTimeout = 15_000
            doInput = true
            doOutput = true
            val token = Base64.getEncoder().encodeToString("$username:$password".toByteArray(StandardCharsets.UTF_8))
            setRequestProperty("Authorization", "Basic $token")
            setRequestProperty("Content-Type", contentType)
            setRequestProperty("User-Agent", "PureMail/2.0")
            extraHeaders.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        try {
            conn.outputStream.use { it.write(body.toByteArray(StandardCharsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                error("服务器返回 HTTP $code：${text.take(180)}")
            }
            return text
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        fun normalizeEwsEndpoint(rawUrl: String): String {
            val trimmed = rawUrl.trim().trimEnd('/')
            return if (trimmed.endsWith("exchange.asmx", ignoreCase = true)) {
                trimmed
            } else {
                "$trimmed/EWS/Exchange.asmx"
            }
        }

        private fun formatIsoUtc(millis: Long): String {
            val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            return sdf.format(Date(millis))
        }

        private fun parseIsoTimestamp(raw: String): Long {
            val clean = raw.trim()
            if (clean.isEmpty()) return 0L
            val patterns = listOf(
                "yyyy-MM-dd'T'HH:mm:ss'Z'",
                "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
                "yyyy-MM-dd'T'HH:mm:ssXXX",
                "yyyy-MM-dd'T'HH:mm:ss",
                "yyyy-MM-dd",
            )
            for (pattern in patterns) {
                val parsed = runCatching {
                    SimpleDateFormat(pattern, Locale.US).apply {
                        if (pattern.endsWith("'Z'")) timeZone = TimeZone.getTimeZone("UTC")
                    }.parse(clean)?.time
                }.getOrNull()
                if (parsed != null) return parsed
            }
            return 0L
        }

        fun buildEwsFindCalendarSoap(startIso: String, endIso: String): String = """
            <?xml version="1.0" encoding="utf-8"?>
            <soap:Envelope xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                           xmlns:m="http://schemas.microsoft.com/exchange/services/2006/messages"
                           xmlns:t="http://schemas.microsoft.com/exchange/services/2006/types"
                           xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/">
              <soap:Body>
                <m:FindItem Traversal="Shallow">
                  <m:ItemShape>
                    <t:BaseShape>Default</t:BaseShape>
                    <t:AdditionalProperties>
                      <t:FieldURI FieldURI="item:Subject"/>
                      <t:FieldURI FieldURI="calendar:Start"/>
                      <t:FieldURI FieldURI="calendar:End"/>
                      <t:FieldURI FieldURI="calendar:Location"/>
                      <t:FieldURI FieldURI="calendar:IsAllDayEvent"/>
                    </t:AdditionalProperties>
                  </m:ItemShape>
                  <m:CalendarView MaxEntriesReturned="200" StartDate="$startIso" EndDate="$endIso"/>
                  <m:ParentFolderIds>
                    <t:DistinguishedFolderId Id="calendar"/>
                  </m:ParentFolderIds>
                </m:FindItem>
              </soap:Body>
            </soap:Envelope>
        """.trimIndent()

        fun buildEwsFindContactsSoap(): String = """
            <?xml version="1.0" encoding="utf-8"?>
            <soap:Envelope xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                           xmlns:m="http://schemas.microsoft.com/exchange/services/2006/messages"
                           xmlns:t="http://schemas.microsoft.com/exchange/services/2006/types"
                           xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/">
              <soap:Body>
                <m:FindItem Traversal="Shallow">
                  <m:ItemShape>
                    <t:BaseShape>AllProperties</t:BaseShape>
                  </m:ItemShape>
                  <m:IndexedPageItemView MaxEntriesReturned="300" Offset="0" BasePoint="Beginning"/>
                  <m:ParentFolderIds>
                    <t:DistinguishedFolderId Id="contacts"/>
                  </m:ParentFolderIds>
                </m:FindItem>
              </soap:Body>
            </soap:Envelope>
        """.trimIndent()

        fun buildEwsCreateCalendarItemSoap(event: CalendarEventEntity): String {
            val escTitle = event.title.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
            val escDesc = event.description.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
            val escLoc = event.location.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
            return """
                <?xml version="1.0" encoding="utf-8"?>
                <soap:Envelope xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                               xmlns:m="http://schemas.microsoft.com/exchange/services/2006/messages"
                               xmlns:t="http://schemas.microsoft.com/exchange/services/2006/types"
                               xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/">
                  <soap:Body>
                    <m:CreateItem SendMeetingInvitations="SendToNone">
                      <m:Items>
                        <t:CalendarItem>
                          <t:Subject>$escTitle</t:Subject>
                          <t:Body BodyType="Text">$escDesc</t:Body>
                          <t:Start>${formatIsoUtc(event.startMillis)}</t:Start>
                          <t:End>${formatIsoUtc(event.endMillis)}</t:End>
                          <t:IsAllDayEvent>${event.isAllDay}</t:IsAllDayEvent>
                          <t:Location>$escLoc</t:Location>
                        </t:CalendarItem>
                      </m:Items>
                    </m:CreateItem>
                  </soap:Body>
                </soap:Envelope>
            """.trimIndent()
        }

        private fun buildIcsEventPayload(uid: String, event: CalendarEventEntity): String {
            val fmt = SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            return buildString {
                appendLine("BEGIN:VCALENDAR")
                appendLine("VERSION:2.0")
                appendLine("PRODID:-//PureMail//Calendar//EN")
                appendLine("BEGIN:VEVENT")
                appendLine("UID:$uid")
                appendLine("DTSTAMP:${fmt.format(Date())}")
                appendLine("DTSTART:${fmt.format(Date(event.startMillis))}")
                appendLine("DTEND:${fmt.format(Date(event.endMillis))}")
                appendLine("SUMMARY:${event.title.replace("\n", " ")}")
                if (event.location.isNotBlank()) appendLine("LOCATION:${event.location.replace("\n", " ")}")
                if (event.description.isNotBlank()) appendLine("DESCRIPTION:${event.description.replace("\n", "\\n")}")
                appendLine("END:VEVENT")
                appendLine("END:VCALENDAR")
            }
        }

        private fun extractXmlTagText(xml: String, tagName: String, attrName: String): String? {
            val regex = Regex("""<$tagName\b[^>]*\b$attrName="([^"]+)"""", RegexOption.IGNORE_CASE)
            return regex.find(xml)?.groupValues?.getOrNull(1)
        }

        /**
         * 纯函数解析 Exchange EWS CalendarItem XML 响应（支持命名空间前缀与单元测试）。
         */
        fun parseEwsCalendarXml(xml: String, accountLabel: String = "Exchange"): List<CalendarEventEntity> {
            if (xml.isBlank()) return emptyList()
            val items = mutableListOf<CalendarEventEntity>()
            val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }
            val parser = factory.newPullParser()
            parser.setInput(StringReader(xml))

            var inItem = false
            var itemId: String? = null
            var subject = ""
            var start = 0L
            var end = 0L
            var location = ""
            var isAllDay = false
            var currentTag = ""

            var eventType = parser.eventType
            while (eventType != XmlPullParser.END_DOCUMENT) {
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        val name = parser.name.orEmpty()
                        currentTag = name
                        if (name == "CalendarItem") {
                            inItem = true
                            itemId = null
                            subject = ""
                            start = 0L
                            end = 0L
                            location = ""
                            isAllDay = false
                        } else if (inItem && name == "ItemId") {
                            itemId = parser.getAttributeValue(null, "Id") ?: itemId
                        }
                    }
                    XmlPullParser.TEXT -> {
                        if (inItem) {
                            val txt = parser.text.orEmpty().trim()
                            if (txt.isNotEmpty()) {
                                when (currentTag) {
                                    "Subject" -> subject = txt
                                    "Start" -> start = parseIsoTimestamp(txt)
                                    "End" -> end = parseIsoTimestamp(txt)
                                    "Location" -> location = txt
                                    "IsAllDayEvent" -> isAllDay = txt.equals("true", ignoreCase = true)
                                }
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (parser.name == "CalendarItem" && inItem) {
                            if (subject.isNotBlank() && start > 0L) {
                                items.add(
                                    CalendarEventEntity(
                                        title = subject,
                                        location = location,
                                        startMillis = start,
                                        endMillis = if (end > start) end else start + 3600_000L,
                                        isAllDay = isAllDay,
                                        colorHex = "#0078D4",
                                        sourceType = "EXCHANGE",
                                        remoteUid = itemId ?: "$subject|$start",
                                        calendarAccountName = accountLabel,
                                    ),
                                )
                            }
                            inItem = false
                        }
                        currentTag = ""
                    }
                }
                eventType = parser.next()
            }
            return items
        }

        /**
         * 纯函数解析 Exchange EWS Contact XML 响应。
         */
        fun parseEwsContactsXml(xml: String): List<ContactEntity> {
            if (xml.isBlank()) return emptyList()
            val contacts = mutableListOf<ContactEntity>()
            val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }
            val parser = factory.newPullParser()
            parser.setInput(StringReader(xml))

            var inContact = false
            var displayName = ""
            var email = ""
            var company = ""
            var jobTitle = ""
            var currentTag = ""

            var eventType = parser.eventType
            while (eventType != XmlPullParser.END_DOCUMENT) {
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        val name = parser.name.orEmpty()
                        currentTag = name
                        if (name == "Contact") {
                            inContact = true
                            displayName = ""
                            email = ""
                            company = ""
                            jobTitle = ""
                        }
                    }
                    XmlPullParser.TEXT -> {
                        if (inContact) {
                            val txt = parser.text.orEmpty().trim()
                            if (txt.isNotEmpty()) {
                                when (currentTag) {
                                    "DisplayName" -> if (displayName.isBlank()) displayName = txt
                                    "Entry" -> if (email.isBlank() && txt.contains("@")) email = txt
                                    "CompanyName" -> company = txt
                                    "JobTitle" -> jobTitle = txt
                                }
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (parser.name == "Contact" && inContact) {
                            if (email.contains("@")) {
                                val note = listOf(company, jobTitle).filter { it.isNotBlank() }.joinToString(" · ")
                                contacts.add(
                                    ContactEntity(
                                        name = displayName.ifBlank { email.substringBefore("@") },
                                        email = email.trim(),
                                        note = note,
                                        messageCount = 2,
                                    ),
                                )
                            }
                            inContact = false
                        }
                        currentTag = ""
                    }
                }
                eventType = parser.next()
            }
            return contacts
        }

        fun parseIcsEventsFromDavResponse(xmlOrIcs: String, accountLabel: String = "CalDAV"): List<CalendarEventEntity> {
            val regex = Regex("BEGIN:VCALENDAR.*?END:VCALENDAR", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
            val blocks = regex.findAll(xmlOrIcs).map { it.value }.toList()
            val sourceBlocks = if (blocks.isEmpty()) listOf(xmlOrIcs) else blocks
            return sourceBlocks.flatMap { parseIcsEvents(it, accountLabel) }
        }

        fun parseIcsEvents(icsText: String, accountLabel: String = "CalDAV"): List<CalendarEventEntity> {
            val unfolded = icsText.replace("\r\n ", "").replace("\n ", "")
            val events = mutableListOf<CalendarEventEntity>()
            var inEvent = false
            var uid = ""
            var summary = ""
            var description = ""
            var location = ""
            var start = 0L
            var end = 0L
            var allDay = false

            for (rawLine in unfolded.lines()) {
                val line = rawLine.trim()
                if (line.equals("BEGIN:VEVENT", ignoreCase = true)) {
                    inEvent = true
                    uid = ""
                    summary = ""
                    description = ""
                    location = ""
                    start = 0L
                    end = 0L
                    allDay = false
                } else if (line.equals("END:VEVENT", ignoreCase = true) && inEvent) {
                    if (summary.isNotBlank() && start > 0L) {
                        events.add(
                            CalendarEventEntity(
                                title = summary,
                                description = description,
                                location = location,
                                startMillis = start,
                                endMillis = if (end > start) end else start + 3600_000L,
                                isAllDay = allDay,
                                colorHex = "#1E8E5A",
                                sourceType = "CALDAV",
                                remoteUid = uid.ifBlank { "$summary|$start" },
                                calendarAccountName = accountLabel,
                            ),
                        )
                    }
                    inEvent = false
                } else if (inEvent && line.contains(":")) {
                    val keyPart = line.substringBefore(":").uppercase()
                    val key = keyPart.substringBefore(";")
                    val value = line.substringAfter(":")
                    when (key) {
                        "UID" -> uid = value
                        "SUMMARY" -> summary = value.replace("\\n", "\n")
                        "DESCRIPTION" -> description = value.replace("\\n", "\n")
                        "LOCATION" -> location = value
                        "DTSTART" -> {
                            allDay = keyPart.contains("VALUE=DATE") || value.length == 8
                            start = parseIcsDateTime(value)
                        }
                        "DTEND" -> end = parseIcsDateTime(value)
                    }
                }
            }
            return events
        }

        private fun parseIcsDateTime(value: String): Long {
            val clean = value.trim()
            if (clean.length == 8) {
                return runCatching {
                    val sdf = SimpleDateFormat("yyyyMMdd", Locale.US)
                    sdf.parse(clean)?.time
                }.getOrNull() ?: 0L
            }
            val fmt = if (clean.endsWith("Z")) {
                SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
            } else {
                SimpleDateFormat("yyyyMMdd'T'HHmmss", Locale.US)
            }
            return runCatching { fmt.parse(clean)?.time }.getOrNull() ?: 0L
        }

        fun parseVCardsFromDavResponse(xmlOrVcf: String): List<ContactEntity> {
            val regex = Regex("BEGIN:VCARD.*?END:VCARD", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
            val blocks = regex.findAll(xmlOrVcf).map { it.value }.toList()
            val sourceBlocks = if (blocks.isEmpty()) listOf(xmlOrVcf) else blocks
            return sourceBlocks.flatMap { parseVCards(it) }
        }

        fun parseVCards(vCardText: String): List<ContactEntity> {
            val contacts = mutableListOf<ContactEntity>()
            var inCard = false
            var fn = ""
            var email = ""
            var org = ""
            var note = ""

            for (rawLine in vCardText.lines()) {
                val line = rawLine.trim()
                if (line.equals("BEGIN:VCARD", ignoreCase = true)) {
                    inCard = true
                    fn = ""
                    email = ""
                    org = ""
                    note = ""
                } else if (line.equals("END:VCARD", ignoreCase = true) && inCard) {
                    if (email.contains("@")) {
                        val mergedNote = listOf(org, note).filter { it.isNotBlank() }.joinToString(" · ")
                        contacts.add(
                            ContactEntity(
                                name = fn.ifBlank { email.substringBefore("@") },
                                email = email,
                                note = mergedNote,
                                messageCount = 2,
                            ),
                        )
                    }
                    inCard = false
                } else if (inCard && line.contains(":")) {
                    val key = line.substringBefore(":").substringBefore(";").uppercase()
                    val value = line.substringAfter(":").trim()
                    when (key) {
                        "FN" -> fn = value
                        "EMAIL" -> if (email.isBlank() && value.contains("@")) email = value
                        "ORG" -> org = value.replace(";", " ").trim()
                        "NOTE" -> note = value
                    }
                }
            }
            return contacts
        }
    }
}
