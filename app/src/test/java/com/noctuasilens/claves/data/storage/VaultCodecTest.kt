package com.noctuasilens.claves.data.storage

import com.noctuasilens.claves.domain.model.GarrasVaultSnapshot
import com.noctuasilens.claves.domain.model.VaultEntry
import com.noctuasilens.claves.domain.model.VaultEntryType
import com.noctuasilens.core.crypto.Argon2idKeyDerivation
import com.noctuasilens.core.crypto.PassphraseKeyDerivation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.AEADBadTagException

class VaultCodecTest {

    @Test
    fun `encrypted backup roundtrip restores exact snapshot`() {
        val snapshot = GarrasVaultSnapshot(
            entries = listOf(
                VaultEntry(
                    id = "entry-1",
                    type = VaultEntryType.LOGIN,
                    title = "GitHub",
                    username = "rene",
                    password = "Str0ng!Password#2026",
                    url = "https://github.com",
                    isFavorite = true
                ),
                VaultEntry(
                    id = "entry-2",
                    type = VaultEntryType.NOTE,
                    title = "Recovery Memo",
                    notes = "Offline backup test"
                )
            )
        )

        val encrypted = VaultCodec.encryptBackup(
            snapshot = snapshot,
            passphrase = "MiFraseSegura#2026".toCharArray(),
            memoryKiB = Argon2idKeyDerivation.MIN_MEMORY_KIB,
            iterations = Argon2idKeyDerivation.MIN_ITERATIONS
        )
        assertEquals(Argon2idKeyDerivation.BACKUP_VERSION_2, encrypted[0])
        val restored = VaultCodec.decryptBackup(
            encryptedBytes = encrypted,
            passphrase = "MiFraseSegura#2026".toCharArray()
        )
        assertEquals(snapshot, restored)

        // Verify legacy v1 PBKDF2 backup backwards compatibility
        val legacyBytes = PassphraseKeyDerivation.encryptWithPassphrase(
            plaintext = VaultCodec.encodeSnapshotJson(snapshot),
            passphrase = "LegacyPass#2025".toCharArray(),
            aad = VaultCodec.BACKUP_AAD,
            iterations = PassphraseKeyDerivation.DEFAULT_ITERATIONS
        )
        val legacyRestored = VaultCodec.decryptBackup(legacyBytes, "LegacyPass#2025".toCharArray())
        assertEquals(snapshot, legacyRestored)
    }

    @Test(expected = AEADBadTagException::class)
    fun `decryptBackup rejects wrong passphrase`() {
        val snapshot = GarrasVaultSnapshot(
            entries = listOf(
                VaultEntry(id = "1", type = VaultEntryType.LOGIN, title = "Site", password = "secret")
            )
        )
        val encrypted = VaultCodec.encryptBackup(
            snapshot = snapshot,
            passphrase = "correct-passphrase".toCharArray(),
            memoryKiB = Argon2idKeyDerivation.MIN_MEMORY_KIB,
            iterations = Argon2idKeyDerivation.MIN_ITERATIONS
        )
        VaultCodec.decryptBackup(
            encryptedBytes = encrypted,
            passphrase = "wrong-passphrase".toCharArray()
        )
    }

    @Test
    fun `importCsv parses Chrome and Bitwarden rows with quoted commas`() {
        val csv = """
            name,url,username,password,note
            "Mail, Personal",https://mail.example.com,rene@example.com,"p@ss,word""1","Keep safe"
            GitHub,https://github.com,racosta,Gh!Pass99,
        """.trimIndent().toByteArray(Charsets.UTF_8)

        val imported = VaultCodec.importCsv(csv, nowMs = 1234L)
        assertEquals(2, imported.size)
        assertEquals("Mail, Personal", imported[0].title)
        assertEquals("""p@ss,word"1""", imported[0].password)
        assertEquals("GitHub", imported[1].title)
        assertTrue(imported.all { it.type == VaultEntryType.LOGIN })
    }

    @Test(expected = IllegalArgumentException::class)
    fun `importCsv enforces 5MB size cap aligned with UniversalPasswordImporter`() {
        assertEquals(UniversalPasswordImporter.MAX_IMPORT_BYTES, VaultCodec.MAX_CSV_BYTES)
        val oversized = ByteArray(VaultCodec.MAX_CSV_BYTES + 1) { 'a'.code.toByte() }
        VaultCodec.importCsv(oversized)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `importCsv enforces MAX_ENTRIES limit`() {
        val sb = StringBuilder("name,url,username,password\n")
        for (i in 0..VaultCodec.MAX_ENTRIES) {
            sb.append("Site$i,https://site$i.example,u$i,p$i\n")
        }
        VaultCodec.importCsv(sb.toString().toByteArray(Charsets.UTF_8))
    }
}
