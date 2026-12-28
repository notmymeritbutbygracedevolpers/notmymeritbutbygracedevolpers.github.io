package app.printnest.core.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps logins, so that they are typed only once. Every value is locked with a key that lies in the safe part of the phone
 * and never leaves it. The file is no use on another phone, and it is not part of any backup.
 */
@Singleton
class Vault @Inject constructor(@ApplicationContext context: Context) {
    private val file = File(context.noBackupFilesDir, "vault.json")
    private val door = Mutex()

    /** Null when nothing is kept under this [name], or when the phone has lost its key. */
    suspend fun get(name: String): String? = door.withLock { withContext(Dispatchers.IO) { open(read().optString(name)) } }

    suspend fun put(name: String, value: String) = door.withLock { withContext(Dispatchers.IO) { write(read().put(name, lock(value))) } }

    /** Forgets everything whose name begins with [start]. */
    suspend fun forget(start: String) = door.withLock {
        withContext(Dispatchers.IO) {
            val all = read()
            all.keys().asSequence().toList().filter { it.startsWith(start) }.forEach { all.remove(it) }
            write(all)
        }
    }

    suspend fun names(): Set<String> = door.withLock { withContext(Dispatchers.IO) { read().keys().asSequence().toSet() } }

    private fun read(): JSONObject = try {
        if (file.exists()) JSONObject(file.readText()) else JSONObject()
    } catch (_: IOException) {
        JSONObject()
    } catch (_: JSONException) {
        // The phone was switched off while the file was written. The logins are typed once more.
        JSONObject()
    }

    /** Throws [IOException] when the phone is full, because the user has to know that nothing was kept. */
    private fun write(all: JSONObject) {
        val fresh = File(file.path + ".new")
        fresh.writeText(all.toString())
        if (!fresh.renameTo(file)) throw IOException("The logins could not be kept")
    }

    private fun lock(value: String): String = try {
        val cipher = Cipher.getInstance(WAY).apply { init(Cipher.ENCRYPT_MODE, key()) }
        Base64.encodeToString(cipher.iv + cipher.doFinal(value.toByteArray()), Base64.NO_WRAP)
    } catch (e: GeneralSecurityException) {
        throw IOException("The safe of this phone does not open", e)
    }

    private fun open(locked: String): String? {
        if (locked.isEmpty()) return null
        return try {
            val bytes = Base64.decode(locked, Base64.NO_WRAP)
            if (bytes.size <= NONCE) return null
            val cipher = Cipher.getInstance(WAY).apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, bytes, 0, NONCE)) }
            String(cipher.doFinal(bytes, NONCE, bytes.size - NONCE))
        } catch (_: GeneralSecurityException) {
            // Some phones throw their keys away when the lock of the screen is changed. Then the login is typed once more.
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance(STORE).apply { load(null) }
        (store.getKey(KEY, null) as? SecretKey)?.let { return it }
        val made = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE)
        made.init(KeyGenParameterSpec.Builder(KEY, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(KEY_BITS).build())
        return made.generateKey()
    }

    private companion object {
        const val STORE = "AndroidKeyStore"
        const val KEY = "printnest.vault"
        const val WAY = "AES/GCM/NoPadding"
        const val NONCE = 12
        const val TAG_BITS = 128
        const val KEY_BITS = 256
    }
}
