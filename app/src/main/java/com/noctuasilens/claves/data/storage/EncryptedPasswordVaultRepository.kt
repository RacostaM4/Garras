package com.noctuasilens.claves.data.storage

import android.content.Context
import com.noctuasilens.claves.domain.model.GarrasVaultSnapshot
import com.noctuasilens.core.crypto.AesGcmCipher
import com.noctuasilens.core.crypto.AndroidKeyStoreProvider
import com.noctuasilens.core.crypto.CryptoWipe
import java.io.File
import java.io.FileOutputStream

/**
 * Hardware/OS-backed encrypted local password vault using AndroidKeyStore AES-256-GCM
 * and atomic temp-file swap writes. Zero plaintext written to disk.
 */
class EncryptedPasswordVaultRepository(context: Context) {

    private val vaultDir = File(context.noBackupFilesDir, "garras_vault").apply { mkdirs() }
    private val vaultFile = File(vaultDir, "vault.enc")

    @Synchronized
    fun loadSnapshot(): GarrasVaultSnapshot {
        if (!vaultFile.exists() || vaultFile.length() == 0L) {
            return GarrasVaultSnapshot()
        }
        val key = AndroidKeyStoreProvider.getOrCreateAesKey(KEY_ALIAS)
        val envelope = vaultFile.readBytes()
        val plaintext = AesGcmCipher.decrypt(envelope, key, VaultCodec.VAULT_AAD)
        return CryptoWipe.useAndWipe(plaintext) { bytes ->
            VaultCodec.decodeSnapshotJson(bytes)
        }
    }

    @Synchronized
    fun saveSnapshot(snapshot: GarrasVaultSnapshot) {
        val key = AndroidKeyStoreProvider.getOrCreateAesKey(KEY_ALIAS)
        val plaintext = VaultCodec.encodeSnapshotJson(snapshot)
        val envelope = CryptoWipe.useAndWipe(plaintext) { bytes ->
            AesGcmCipher.encrypt(bytes, key, VaultCodec.VAULT_AAD)
        }

        val tmpFile = File(vaultDir, "vault.enc.tmp")
        FileOutputStream(tmpFile).use { fos ->
            fos.write(envelope)
            fos.fd.sync()
        }

        if (!tmpFile.renameTo(vaultFile)) {
            vaultFile.writeBytes(envelope)
            tmpFile.delete()
        }
    }

    companion object {
        const val KEY_ALIAS = "garras_vault_master_v1"
    }
}
