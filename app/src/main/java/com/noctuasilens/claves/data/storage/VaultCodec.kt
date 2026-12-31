package com.noctuasilens.claves.data.storage

import com.noctuasilens.claves.domain.model.GarrasVaultSnapshot
import com.noctuasilens.claves.domain.model.VaultEntry
import com.noctuasilens.claves.domain.model.VaultEntryType
import com.noctuasilens.core.crypto.Argon2idKeyDerivation
import com.noctuasilens.core.crypto.CryptoWipe
import com.noctuasilens.core.crypto.PassphraseKeyDerivation
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Locale
import java.util.UUID

/**
 * Pure JVM serializer, Chrome/Firefox/Bitwarden CSV importer, and encrypted
 * `.noctuavault` backup encoder/decoder.
 *
 * Exports use RFC 9106 Argon2id (v2 envelope, 64 MiB) + AES-256-GCM.
 * Imports auto-dispatch both v2 (Argon2id) and legacy v1 (PBKDF2-HMAC-SHA256)
 * via [PassphraseKeyDerivation.decryptWithPassphrase].
 */
object VaultCodec {

    val VAULT_AAD: ByteArray = "com.noctuasilens.claves:vault:v1".toByteArray(Charsets.UTF_8)
    val BACKUP_AAD: ByteArray = "com.noctuasilens.claves:backup:v1".toByteArray(Charsets.UTF_8)

    const val MAX_CSV_BYTES: Int = 5 * 1024 * 1024 // 5 MB cap (aligned with UniversalPasswordImporter)
    const val MAX_BACKUP_BYTES: Int = 10 * 1024 * 1024 // 10 MB cap
    const val MAX_ENTRIES: Int = 2_000

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encodeSnapshotJson(snapshot: GarrasVaultSnapshot): ByteArray {
        return json.encodeToString(snapshot).toByteArray(Charsets.UTF_8)
    }

    fun decodeSnapshotJson(bytes: ByteArray): GarrasVaultSnapshot {
        val raw = String(bytes, Charsets.UTF_8)
        val snapshot = json.decodeFromString<GarrasVaultSnapshot>(raw)
        require(snapshot.entries.size <= MAX_ENTRIES) {
            "Vault exceeds maximum allowed entries ($MAX_ENTRIES)"
        }
        return snapshot
    }

    fun encryptBackup(
        snapshot: GarrasVaultSnapshot,
        passphrase: CharArray,
        memoryKiB: Int = Argon2idKeyDerivation.DEFAULT_MEMORY_KIB,
        iterations: Int = Argon2idKeyDerivation.DEFAULT_ITERATIONS,
        parallelism: Int = Argon2idKeyDerivation.DEFAULT_PARALLELISM
    ): ByteArray {
        require(passphrase.isNotEmpty()) { "Passphrase must not be empty" }
        val plaintext = encodeSnapshotJson(snapshot)
        return CryptoWipe.useAndWipe(plaintext) { bytes ->
            Argon2idKeyDerivation.encryptWithArgon2id(
                plaintext = bytes,
                passphrase = passphrase,
                aad = BACKUP_AAD,
                memoryKiB = memoryKiB,
                iterations = iterations,
                parallelism = parallelism
            )
        }
    }

    fun decryptBackup(
        encryptedBytes: ByteArray,
        passphrase: CharArray
    ): GarrasVaultSnapshot {
        require(passphrase.isNotEmpty()) { "Passphrase must not be empty" }
        require(encryptedBytes.size <= MAX_BACKUP_BYTES) {
            "Backup exceeds maximum allowed size ($MAX_BACKUP_BYTES bytes)"
        }
        val plaintext = PassphraseKeyDerivation.decryptWithPassphrase(
            backup = encryptedBytes,
            passphrase = passphrase,
            aad = BACKUP_AAD
        )
        return CryptoWipe.useAndWipe(plaintext) { bytes ->
            decodeSnapshotJson(bytes)
        }
    }

    /**
     * Parses CSV exports from Chrome, Firefox, or Bitwarden with safe RFC-4180 quoting.
     * Enforces [MAX_CSV_BYTES] to avoid OOM from maliciously large imports.
     */
    fun importCsv(csvBytes: ByteArray, nowMs: Long = System.currentTimeMillis()): List<VaultEntry> {
        require(csvBytes.size <= MAX_CSV_BYTES) {
            "CSV exceeds maximum allowed size ($MAX_CSV_BYTES bytes)"
        }
        val text = String(csvBytes, Charsets.UTF_8).removePrefix("\uFEFF")
        val rows = parseCsvRows(text)
        if (rows.size < 2) return emptyList()

        val header = rows.first().map { it.trim().lowercase(Locale.US) }
        fun colIndex(vararg names: String): Int =
            header.indexOfFirst { h -> names.any { it == h } }

        val titleIdx = colIndex("name", "title", "nombre")
        val urlIdx = colIndex("url", "login_uri", "website", "uri", "sitio")
        val userIdx = colIndex("username", "login_username", "user", "usuario", "email")
        val passIdx = colIndex("password", "login_password", "pass", "contraseña")
        val noteIdx = colIndex("note", "notes", "notas", "comment")
        val totpIdx = colIndex("login_totp", "totp", "otpauth")
        val folderIdx = colIndex("folder", "category", "carpeta", "categoría")
        val favIdx = colIndex("favorite", "favorito")

        if (passIdx < 0 && userIdx < 0 && urlIdx < 0) {
            return emptyList()
        }

        val entries = mutableListOf<VaultEntry>()
        for (i in 1 until rows.size) {
            val row = rows[i]
            if (row.all { it.isBlank() }) continue

            fun get(idx: Int): String = if (idx in row.indices) row[idx].trim() else ""

            val url = get(urlIdx)
            val username = get(userIdx)
            val password = get(passIdx)
            val notes = get(noteIdx)
            val totp = get(totpIdx)
            val category = get(folderIdx)
            val isFavorite = get(favIdx).let { it == "1" || it.equals("true", ignoreCase = true) }

            val rawTitle = get(titleIdx)
            val title = rawTitle.ifBlank {
                url.removePrefix("https://").removePrefix("http://").substringBefore('/')
                    .ifBlank { username.ifBlank { "Entrada ${entries.size + 1}" } }
            }

            if (title.isBlank() && username.isBlank() && password.isBlank()) continue

            require(entries.size < MAX_ENTRIES) {
                "CSV exceeds maximum allowed entries ($MAX_ENTRIES)"
            }

            entries += VaultEntry(
                id = UUID.randomUUID().toString(),
                type = VaultEntryType.LOGIN,
                title = title,
                username = username,
                password = password,
                url = url,
                notes = notes,
                totpSecret = totp,
                category = category,
                isFavorite = isFavorite,
                createdAtMs = nowMs,
                updatedAtMs = nowMs
            )
        }
        return entries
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
                    if (i + 1 < input.length && input[i + 1] == '\n') {
                        i++
                    }
                    currentRow += field.toString()
                    field.setLength(0)
                    rows += currentRow.toList()
                    require(rows.size <= MAX_ENTRIES + 1) {
                        "CSV exceeds maximum allowed entries ($MAX_ENTRIES)"
                    }
                    currentRow.clear()
                }
                ch == '\n' -> {
                    currentRow += field.toString()
                    field.setLength(0)
                    rows += currentRow.toList()
                    require(rows.size <= MAX_ENTRIES + 1) {
                        "CSV exceeds maximum allowed entries ($MAX_ENTRIES)"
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
                "CSV exceeds maximum allowed entries ($MAX_ENTRIES)"
            }
        }

        return rows
    }
}
