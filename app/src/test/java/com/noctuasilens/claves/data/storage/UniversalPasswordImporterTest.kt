package com.noctuasilens.claves.data.storage

import com.noctuasilens.claves.domain.model.VaultEntryType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UniversalPasswordImporterTest {

    @Test
    fun `imports Chrome CSV export`() {
        val csv = """
            name,url,username,password,note
            GitHub,https://github.com,alice@example.com,S3cr3t!Pass,"work account"
            Bank,https://bank.example.com,alice,9988!Strong,
        """.trimIndent()

        val result = UniversalPasswordImporter.detectAndImport(csv.toByteArray(Charsets.UTF_8), "passwords.csv")
        assertEquals(ImportFormat.CHROME_CSV, result.format)
        assertEquals(2, result.entries.size)
        assertEquals("GitHub", result.entries[0].title)
        assertEquals("alice@example.com", result.entries[0].username)
        assertEquals("S3cr3t!Pass", result.entries[0].password)
        assertEquals("work account", result.entries[0].notes)
    }

    @Test
    fun `imports Bitwarden JSON with login note card and folders`() {
        val json = """
            {
              "folders": [
                { "id": "f1", "name": "Personal" }
              ],
              "items": [
                {
                  "type": 1,
                  "folderId": "f1",
                  "name": "Proton",
                  "favorite": true,
                  "notes": "primary mail",
                  "login": {
                    "username": "user@proton.me",
                    "password": "Strong!Password99",
                    "totp": "JBSWY3DPEHPK3PXP",
                    "uris": [{ "uri": "https://mail.proton.me" }]
                  }
                },
                {
                  "type": 2,
                  "name": "Safe Combo",
                  "notes": "42-17-88"
                },
                {
                  "type": 3,
                  "name": "Travel Card",
                  "card": {
                    "cardholderName": "Alice Doe",
                    "number": "4111111111111111",
                    "expMonth": "5",
                    "expYear": "2029",
                    "code": "123"
                  }
                }
              ]
            }
        """.trimIndent()

        val result = UniversalPasswordImporter.detectAndImport(json.toByteArray(Charsets.UTF_8), "bitwarden.json")
        assertEquals(ImportFormat.BITWARDEN_JSON, result.format)
        assertEquals(3, result.entries.size)

        val login = result.entries[0]
        assertEquals(VaultEntryType.LOGIN, login.type)
        assertEquals("Proton", login.title)
        assertEquals("Personal", login.category)
        assertEquals("JBSWY3DPEHPK3PXP", login.totpSecret)
        assertTrue(login.isFavorite)

        val note = result.entries[1]
        assertEquals(VaultEntryType.NOTE, note.type)
        assertEquals("42-17-88", note.notes)

        val card = result.entries[2]
        assertEquals(VaultEntryType.CARD, card.type)
        assertEquals("05/29", card.cardExpiry)
        assertEquals("123", card.cardCvv)
    }

    @Test
    fun `imports KeePass CSV`() {
        val csv = """
            "Group","Title","Username","Password","URL","Notes","TOTP"
            "Email","Fastmail","bob@fastmail.com","Pass!123456","https://fastmail.com","personal","JBSWY3DPEHPK3PXP"
        """.trimIndent()

        val result = UniversalPasswordImporter.detectAndImport(csv.toByteArray(Charsets.UTF_8), "keepass.csv")
        assertEquals(ImportFormat.KEEPASS_CSV, result.format)
        assertEquals(1, result.entries.size)
        assertEquals("Email", result.entries[0].category)
        assertEquals("Fastmail", result.entries[0].title)
        assertEquals("JBSWY3DPEHPK3PXP", result.entries[0].totpSecret)
    }

    @Test
    fun `imports KeePass XML skipping Recycle Bin and History`() {
        val xml = """
            <?xml version="1.0" encoding="utf-8"?>
            <KeePassFile>
              <Root>
                <Group>
                  <Name>Work</Name>
                  <Entry>
                    <String><Key>Title</Key><Value>GitLab</Value></String>
                    <String><Key>UserName</Key><Value>dev</Value></String>
                    <String><Key>Password</Key><Value>Ultra!Secret1</Value></String>
                    <String><Key>URL</Key><Value>https://gitlab.example.com</Value></String>
                    <String><Key>Notes</Key><Value>ci access</Value></String>
                    <History>
                      <Entry>
                        <String><Key>Title</Key><Value>GitLab Old</Value></String>
                        <String><Key>Password</Key><Value>OldPass</Value></String>
                      </Entry>
                    </History>
                  </Entry>
                </Group>
                <Group>
                  <Name>Recycle Bin</Name>
                  <Entry>
                    <String><Key>Title</Key><Value>Deleted Item</Value></String>
                    <String><Key>Password</Key><Value>DeletedPass</Value></String>
                  </Entry>
                </Group>
              </Root>
            </KeePassFile>
        """.trimIndent()

        val result = UniversalPasswordImporter.detectAndImport(xml.toByteArray(Charsets.UTF_8), "export.xml")
        assertEquals(ImportFormat.KEEPASS_XML, result.format)
        assertEquals(1, result.entries.size)
        assertEquals("GitLab", result.entries[0].title)
        assertEquals("Work", result.entries[0].category)
        assertEquals("Ultra!Secret1", result.entries[0].password)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects KeePass XML with DOCTYPE declaration`() {
        val maliciousXml = """
            <?xml version="1.0" encoding="utf-8"?>
            <!DOCTYPE foo [ <!ENTITY xxe SYSTEM "file:///etc/passwd"> ]>
            <KeePassFile><Root><Group><Name>X</Name><Entry>
              <String><Key>Title</Key><Value>&xxe;</Value></String>
              <String><Key>Password</Key><Value>pw</Value></String>
            </Entry></Group></Root></KeePassFile>
        """.trimIndent()
        UniversalPasswordImporter.importKeePassXml(maliciousXml)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects KeePass XML with ENTITY declaration`() {
        val maliciousXml = """
            <?xml version="1.0" encoding="utf-8"?>
            <!ENTITY xxe "boom">
            <KeePassFile><Root/></KeePassFile>
        """.trimIndent()
        UniversalPasswordImporter.importKeePassXml(maliciousXml)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects oversized import payload`() {
        val oversized = ByteArray(UniversalPasswordImporter.MAX_IMPORT_BYTES + 1) { 'a'.code.toByte() }
        UniversalPasswordImporter.detectAndImport(oversized, "big.csv")
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects Bitwarden JSON exceeding MAX_ENTRIES`() {
        val items = (0..UniversalPasswordImporter.MAX_ENTRIES).joinToString(",") { i ->
            """{"type":1,"name":"Item $i","login":{"username":"u$i","password":"p$i"}}"""
        }
        val json = """{"items":[$items]}"""
        UniversalPasswordImporter.importBitwardenJson(json)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects KeePass CSV exceeding MAX_ENTRIES`() {
        val sb = StringBuilder("\"Group\",\"Title\",\"Username\",\"Password\"\n")
        for (i in 0..UniversalPasswordImporter.MAX_ENTRIES) {
            sb.append("\"G\",\"T$i\",\"U$i\",\"P$i\"\n")
        }
        UniversalPasswordImporter.importKeePassCsv(sb.toString())
    }
}
