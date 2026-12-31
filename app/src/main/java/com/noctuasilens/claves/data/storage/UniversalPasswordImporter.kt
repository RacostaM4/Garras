package com.noctuasilens.claves.data.storage

import com.noctuasilens.claves.domain.model.VaultEntry
import com.noctuasilens.claves.domain.model.VaultEntryType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.StringReader
import java.util.Locale
import java.util.UUID
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import org.xml.sax.InputSource
import org.xml.sax.SAXException
import org.w3c.dom.Element

enum class ImportFormat {
    CHROME_CSV,
    KEEPASS_CSV,
    BITWARDEN_JSON,
    KEEPASS_XML,
    UNKNOWN
}

data class UniversalImportResult(
    val format: ImportFormat,
    val entries: List<VaultEntry>
)

/**
 * Pure JVM universal offline password importer.
 * Auto-detects and parses:
 * - Chrome / Google Passwords / Firefox / Bitwarden CSV
 * - KeePass CSV
 * - Bitwarden JSON export
 * - KeePass 2 XML export (with XXE protections disabled)
 */
object UniversalPasswordImporter {

    const val MAX_IMPORT_BYTES: Int = 5 * 1024 * 1024 // 5 MB safety limit
    const val MAX_ENTRIES: Int = 2_000

    private fun enforceTextByteLimit(text: String) {
        require(text.length <= MAX_IMPORT_BYTES && text.toByteArray(Charsets.UTF_8).size <= MAX_IMPORT_BYTES) {
            "Import file exceeds maximum allowed size ($MAX_IMPORT_BYTES bytes)"
        }
    }

    private val json = Json {
        ignoreUnknownKeys = true
    }

    fun detectAndImport(
        bytes: ByteArray,
        fileName: String? = null,
        nowMs: Long = System.currentTimeMillis()
    ): UniversalImportResult {
        require(bytes.size <= MAX_IMPORT_BYTES) {
            "Import file exceeds maximum allowed size ($MAX_IMPORT_BYTES bytes)"
        }
        val text = String(bytes, Charsets.UTF_8).removePrefix("\uFEFF").trim()
        if (text.isEmpty()) {
            return UniversalImportResult(ImportFormat.UNKNOWN, emptyList())
        }

        val lowerName = fileName?.lowercase(Locale.US).orEmpty()
        val format = when {
            text.startsWith("{") || lowerName.endsWith(".json") -> ImportFormat.BITWARDEN_JSON
            text.startsWith("<") || lowerName.endsWith(".xml") -> ImportFormat.KEEPASS_XML
            isKeePassCsv(text) -> ImportFormat.KEEPASS_CSV
            else -> ImportFormat.CHROME_CSV
        }

        val entries = when (format) {
            ImportFormat.BITWARDEN_JSON -> importBitwardenJson(text, nowMs)
            ImportFormat.KEEPASS_XML -> importKeePassXml(text, nowMs)
            ImportFormat.KEEPASS_CSV -> importKeePassCsv(text, nowMs)
            ImportFormat.CHROME_CSV -> VaultCodec.importCsv(bytes, nowMs)
            ImportFormat.UNKNOWN -> emptyList()
        }

        return UniversalImportResult(format, entries)
    }

    fun importBitwardenJson(text: String, nowMs: Long = System.currentTimeMillis()): List<VaultEntry> {
        enforceTextByteLimit(text)
        val root = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
            ?: return emptyList()

        val foldersMap = buildMap<String, String> {
            val folders = root["folders"] as? JsonArray ?: return@buildMap
            for (elem in folders) {
                val obj = elem as? JsonObject ?: continue
                val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: continue
                val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: continue
                put(id, name)
            }
        }

        val items = root["items"] as? JsonArray ?: return emptyList()
        val results = mutableListOf<VaultEntry>()

        for (itemElem in items) {
            val obj = itemElem as? JsonObject ?: continue
            val itemType = obj["type"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 1
            val name = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
            val notes = obj["notes"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
            val favorite = obj["favorite"]?.jsonPrimitive?.booleanOrNull ?: false
            val folderId = obj["folderId"]?.jsonPrimitive?.contentOrNull
            val category = folderId?.let { foldersMap[it] }.orEmpty()

            when (itemType) {
                1 -> { // Login
                    require(results.size < MAX_ENTRIES) {
                        "Import exceeds maximum allowed entries ($MAX_ENTRIES)"
                    }
                    val login = obj["login"]?.jsonObject
                    val username = login?.get("username")?.jsonPrimitive?.contentOrNull.orEmpty().trim()
                    val password = login?.get("password")?.jsonPrimitive?.contentOrNull.orEmpty()
                    val totp = login?.get("totp")?.jsonPrimitive?.contentOrNull.orEmpty().trim()
                    val firstUri = (login?.get("uris") as? JsonArray)
                        ?.firstOrNull()
                        ?.let { (it as? JsonObject)?.get("uri")?.jsonPrimitive?.contentOrNull }
                        .orEmpty()
                        .trim()

                    results += VaultEntry(
                        id = UUID.randomUUID().toString(),
                        type = VaultEntryType.LOGIN,
                        title = name.ifBlank { firstUri.ifBlank { username.ifBlank { "Login ${results.size + 1}" } } },
                        username = username,
                        password = password,
                        url = firstUri,
                        notes = notes,
                        totpSecret = totp,
                        category = category,
                        isFavorite = favorite,
                        createdAtMs = nowMs,
                        updatedAtMs = nowMs
                    )
                }

                2 -> { // Secure note
                    require(results.size < MAX_ENTRIES) {
                        "Import exceeds maximum allowed entries ($MAX_ENTRIES)"
                    }
                    results += VaultEntry(
                        id = UUID.randomUUID().toString(),
                        type = VaultEntryType.NOTE,
                        title = name.ifBlank { "Note ${results.size + 1}" },
                        notes = notes,
                        category = category,
                        isFavorite = favorite,
                        createdAtMs = nowMs,
                        updatedAtMs = nowMs
                    )
                }

                3 -> { // Card
                    require(results.size < MAX_ENTRIES) {
                        "Import exceeds maximum allowed entries ($MAX_ENTRIES)"
                    }
                    val card = obj["card"]?.jsonObject
                    val holder = card?.get("cardholderName")?.jsonPrimitive?.contentOrNull.orEmpty().trim()
                    val number = card?.get("number")?.jsonPrimitive?.contentOrNull.orEmpty().trim()
                    val expMonth = card?.get("expMonth")?.jsonPrimitive?.contentOrNull.orEmpty().trim()
                    val expYear = card?.get("expYear")?.jsonPrimitive?.contentOrNull.orEmpty().trim()
                    val expiry = if (expMonth.isNotBlank() && expYear.isNotBlank()) {
                        "${expMonth.padStart(2, '0')}/${expYear.takeLast(2)}"
                    } else {
                        ""
                    }
                    val cvv = card?.get("code")?.jsonPrimitive?.contentOrNull.orEmpty().trim()

                    results += VaultEntry(
                        id = UUID.randomUUID().toString(),
                        type = VaultEntryType.CARD,
                        title = name.ifBlank { holder.ifBlank { "Card ${results.size + 1}" } },
                        cardHolder = holder,
                        cardNumber = number,
                        cardExpiry = expiry,
                        cardCvv = cvv,
                        notes = notes,
                        category = category,
                        isFavorite = favorite,
                        createdAtMs = nowMs,
                        updatedAtMs = nowMs
                    )
                }
            }
        }

        return results
    }

    fun importKeePassCsv(text: String, nowMs: Long = System.currentTimeMillis()): List<VaultEntry> {
        enforceTextByteLimit(text)
        val rows = parseCsvRows(text)
        if (rows.size < 2) return emptyList()

        val header = rows.first().map { it.trim().lowercase(Locale.US) }
        fun col(vararg names: String): Int = header.indexOfFirst { h -> names.any { it == h } }

        val groupIdx = col("group", "grupo")
        val titleIdx = col("title", "account", "título", "name")
        val userIdx = col("username", "login name", "user", "usuario")
        val passIdx = col("password", "contraseña")
        val urlIdx = col("url", "web site", "website")
        val notesIdx = col("notes", "comments", "comment", "notas")
        val totpIdx = col("totp", "otp")

        val results = mutableListOf<VaultEntry>()
        for (i in 1 until rows.size) {
            val row = rows[i]
            if (row.all { it.isBlank() }) continue
            fun get(idx: Int): String = if (idx in row.indices) row[idx].trim() else ""

            val title = get(titleIdx)
            val username = get(userIdx)
            val password = get(passIdx)
            val url = get(urlIdx)
            val notes = get(notesIdx)
            val group = get(groupIdx)
            val totp = get(totpIdx)

            if (title.isBlank() && username.isBlank() && password.isBlank()) continue

            require(results.size < MAX_ENTRIES) {
                "Import exceeds maximum allowed entries ($MAX_ENTRIES)"
            }

            results += VaultEntry(
                id = UUID.randomUUID().toString(),
                type = VaultEntryType.LOGIN,
                title = title.ifBlank { url.ifBlank { username.ifBlank { "KeePass ${results.size + 1}" } } },
                username = username,
                password = password,
                url = url,
                notes = notes,
                totpSecret = totp,
                category = group,
                createdAtMs = nowMs,
                updatedAtMs = nowMs
            )
        }
        return results
    }

    fun importKeePassXml(text: String, nowMs: Long = System.currentTimeMillis()): List<VaultEntry> {
        enforceTextByteLimit(text)
        val upper = text.uppercase(Locale.US)
        if (upper.contains("<!DOCTYPE") || upper.contains("<!ENTITY")) {
            throw IllegalArgumentException("XML DTD/ENTITY declarations are not allowed")
        }

        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = false
        factory.isExpandEntityReferences = false
        factory.isXIncludeAware = false
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false)
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false)
        factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false)
        runCatching { factory.setAttribute("http://javax.xml.XMLConstants/property/accessExternalDTD", "") }
        runCatching { factory.setAttribute("http://javax.xml.XMLConstants/property/accessExternalSchema", "") }

        val builder = factory.newDocumentBuilder()
        builder.setEntityResolver { _, _ ->
            throw SAXException("External XML entities are disabled")
        }

        val doc = runCatching {
            builder.parse(InputSource(StringReader(text)))
        }.getOrNull() ?: return emptyList()

        val entryNodes = doc.getElementsByTagName("Entry")
        val results = mutableListOf<VaultEntry>()

        for (i in 0 until entryNodes.length) {
            val entryEl = entryNodes.item(i) as? Element ?: continue
            // Skip Recycle Bin entries when parent Group is named "Recycle Bin"
            val parentGroupName = (entryEl.parentNode as? Element)
                ?.takeIf { it.tagName == "Group" }
                ?.let { directChildText(it, "Name") }
                .orEmpty()
            if (parentGroupName.equals("Recycle Bin", ignoreCase = true)) continue

            // Skip History sub-entries inside an Entry
            val parentTag = (entryEl.parentNode as? Element)?.tagName
            if (parentTag.equals("History", ignoreCase = true)) continue

            val fields = mutableMapOf<String, String>()
            val childNodes = entryEl.childNodes
            for (j in 0 until childNodes.length) {
                val child = childNodes.item(j) as? Element ?: continue
                if (child.tagName == "String") {
                    val key = directChildText(child, "Key").trim()
                    val value = directChildText(child, "Value")
                    if (key.isNotEmpty()) {
                        fields[key.lowercase(Locale.US)] = value
                    }
                }
            }

            val title = fields["title"].orEmpty().trim()
            val username = fields["username"].orEmpty().trim()
            val password = fields["password"].orEmpty()
            val url = fields["url"].orEmpty().trim()
            val notes = fields["notes"].orEmpty().trim()
            val totp = fields["otp"].orEmpty().ifBlank { fields["totp"].orEmpty() }.trim()

            if (title.isBlank() && username.isBlank() && password.isBlank()) continue

            require(results.size < MAX_ENTRIES) {
                "Import exceeds maximum allowed entries ($MAX_ENTRIES)"
            }

            results += VaultEntry(
                id = UUID.randomUUID().toString(),
                type = VaultEntryType.LOGIN,
                title = title.ifBlank { url.ifBlank { username.ifBlank { "KeePass ${results.size + 1}" } } },
                username = username,
                password = password,
                url = url,
                notes = notes,
                totpSecret = totp,
                category = parentGroupName.takeUnless { it.equals("Root", ignoreCase = true) }.orEmpty(),
                createdAtMs = nowMs,
                updatedAtMs = nowMs
            )
        }

        return results
    }

    private fun directChildText(parent: Element, tagName: String): String {
        val children = parent.childNodes
        for (i in 0 until children.length) {
            val child = children.item(i) as? Element ?: continue
            if (child.tagName == tagName) {
                return child.textContent.orEmpty()
            }
        }
        return ""
    }

    private fun isKeePassCsv(text: String): Boolean {
        val firstLine = text.lineSequence().firstOrNull().orEmpty().lowercase(Locale.US)
        return (firstLine.contains("\"group\"") || firstLine.startsWith("group,")) &&
            firstLine.contains("title") &&
            firstLine.contains("password")
    }

    private fun parseCsvRows(input: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0

        while (i < input.length) {
            val ch = input[i]
            when {
                inQuotes -> {
                    if (ch == '"') {
                        if (i + 1 < input.length && input[i + 1] == '"') {
                            field.append('"')
                            i++
                        } else {
                            inQuotes = false
                        }
                    } else {
                        field.append(ch)
                    }
                }
                ch == '"' -> inQuotes = true
                ch == ',' -> {
                    currentRow += field.toString()
                    field.setLength(0)
                }
                ch == '\r' -> {
                    if (i + 1 < input.length && input[i + 1] == '\n') i++
                    currentRow += field.toString()
                    field.setLength(0)
                    rows += currentRow.toList()
                    require(rows.size <= MAX_ENTRIES + 1) {
                        "Import exceeds maximum allowed entries ($MAX_ENTRIES)"
                    }
                    currentRow.clear()
                }
                ch == '\n' -> {
                    currentRow += field.toString()
                    field.setLength(0)
                    rows += currentRow.toList()
                    require(rows.size <= MAX_ENTRIES + 1) {
                        "Import exceeds maximum allowed entries ($MAX_ENTRIES)"
                    }
                    currentRow.clear()
                }
                else -> field.append(ch)
            }
            i++
        }

        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow += field.toString()
            rows += currentRow.toList()
            require(rows.size <= MAX_ENTRIES + 1) {
                "Import exceeds maximum allowed entries ($MAX_ENTRIES)"
            }
        }

        return rows
    }
}
