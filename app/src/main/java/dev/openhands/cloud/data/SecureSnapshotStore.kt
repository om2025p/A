package dev.openhands.cloud.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Durable session metadata is encrypted with an Android Keystore key. Cookies
 * themselves live in WebView's app-private profile; they are never copied into
 * this file or sent to any third party.
 */
class SecureSnapshotStore(context: Context) {
    private val file = File(context.applicationContext.filesDir, "session_snapshot.bin")
    private val lock = Any()

    fun read(): String? = synchronized(lock) {
        if (!file.exists()) return null
        try {
            DataInputStream(file.inputStream().buffered()).use { input ->
                val magic = ByteArray(MAGIC.size)
                input.readFully(magic)
                if (!magic.contentEquals(MAGIC)) {
                    deleteFile()
                    return null
                }
                val version = input.readInt()
                if (version != VERSION) {
                    deleteFile()
                    return null
                }
                val ivLength = input.readInt()
                if (ivLength !in 12..32) {
                    deleteFile()
                    return null
                }
                val iv = ByteArray(ivLength)
                input.readFully(iv)
                val cipherLength = input.readInt()
                if (cipherLength <= 0 || cipherLength > MAX_CIPHERTEXT) {
                    deleteFile()
                    return null
                }
                val ciphertext = ByteArray(cipherLength)
                input.readFully(ciphertext)
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
                cipher.updateAAD(AAD)
                String(cipher.doFinal(ciphertext), Charsets.UTF_8)
            }
        } catch (error: Exception) {
            Log.w(TAG, "Unable to read encrypted session snapshot", error)
            deleteFile()
            null
        }
    }

    fun write(plainText: String): Boolean = synchronized(lock) {
        if (plainText.toByteArray(Charsets.UTF_8).size > MAX_PLAINTEXT) return false
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            cipher.updateAAD(AAD)
            val ciphertext = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            val iv = cipher.iv
            val temp = File(file.parentFile, "${file.name}.tmp")
            DataOutputStream(temp.outputStream().buffered()).use { output ->
                output.write(MAGIC)
                output.writeInt(VERSION)
                output.writeInt(iv.size)
                output.write(iv)
                output.writeInt(ciphertext.size)
                output.write(ciphertext)
            }
            if (!temp.renameTo(file)) {
                temp.copyTo(file, overwrite = true)
                temp.delete()
            }
            true
        } catch (error: Exception) {
            Log.w(TAG, "Unable to write encrypted session snapshot", error)
            false
        }
    }

    fun delete() = synchronized(lock) {
        deleteFile()
        try {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (keyStore.containsAlias(KEY_ALIAS)) keyStore.deleteEntry(KEY_ALIAS)
        } catch (error: Exception) {
            Log.w(TAG, "Unable to delete snapshot key", error)
        }
    }

    private fun deleteFile() {
        if (file.exists() && !file.delete()) {
            Log.w(TAG, "Unable to delete snapshot file")
        }
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val TAG = "SecureSnapshot"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "openhands_session_snapshot_v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val VERSION = 1
        const val MAX_PLAINTEXT = 64 * 1024
        const val MAX_CIPHERTEXT = 80 * 1024
        val MAGIC = byteArrayOf('O'.code.toByte(), 'H'.code.toByte(), 'C'.code.toByte(), 'S'.code.toByte())
        val AAD = "dev.openhands.cloud.session.v1".toByteArray(Charsets.UTF_8)
    }
}
