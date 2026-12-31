package com.noctuasilens.claves.data.storage

import android.content.Context
import androidx.core.util.AtomicFile
import com.noctuasilens.claves.domain.model.GarrasVaultSnapshot
import com.noctuasilens.core.crypto.AesGcmCipher
import com.noctuasilens.core.crypto.AndroidKeyStoreProvider
import com.noctuasilens.core.crypto.CryptoWipe
import java.io.File

/**
 * Hardware/OS-backed encrypted local password vault using AndroidKeyStore AES-256-GCM
 * and AndroidX [AtomicFile] fail-closed atomic writes. Zero plaintext written to disk.
 */
class EncryptedPasswordVaultRepository(context: Context) {

    private val vaultDir = File(context.noBackupFilesDir, "garras_vault").apply { mkdirs() }
    private val vaultFile = File(vaultDir, "vault.enc")
    private val backupFile = File(vaultDir, "vault.enc.bak")
    private val atomicFile = AtomicFile(vaultFile)

    @Synchronized
    fun loadSnapshot(): GarrasVaultSnapshot {
        if (!vaultFile.exists() && !backupFile.exists()) {
            return GarrasVaultSnapshot()
        }
        val key = AndroidKeyStoreProvider.getOrCreateAesKey(KEY_ALIAS)
        val envelope = atomicFile.readFully()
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

        val fos = atomicFile.startWrite()
        try {
            fos.write(envelope)
            atomicFile.finishWrite(fos)
        } catch (e: Exception) {
            atomicFile.failWrite(fos)
            throw e
        }
    }

    companion object {
        const val KEY_ALIAS = "garras_vault_master_v1"
    }
}
