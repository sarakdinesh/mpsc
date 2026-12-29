package com.universalremote.core.hardware

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.universalremote.protocols.androidtv.TvIdentity
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.security.KeyFactory
import java.security.KeyStore
import java.security.spec.PKCS8EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Encrypts small secrets for storage on this phone. */
interface SecretBox {
    fun seal(secret: ByteArray): ByteArray

    fun open(sealed: ByteArray): ByteArray
}

/** Uses a key that never leaves the Android Keystore. */
class KeystoreSecretBox @Inject constructor() : SecretBox {
    override fun seal(secret: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key()) }
        return cipher.iv + cipher.doFinal(secret)
    }

    override fun open(sealed: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, sealed, 0, IV_BYTES))
        return cipher.doFinal(sealed, IV_BYTES, sealed.size - IV_BYTES)
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).run {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build(),
            )
            generateKey()
        }
    }

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val ALIAS = "tv_identity"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
    }
}

/** Keeps the identity TVs know this phone by. Its private key is encrypted and excluded from every backup. */
@Singleton
class TvIdentityStore internal constructor(private val directory: File, private val box: SecretBox) {
    @Inject
    constructor(@ApplicationContext context: Context, box: KeystoreSecretBox) : this(context.noBackupFilesDir, box)

    private val mutex = Mutex()
    private var cached: TvIdentity? = null

    suspend fun get(): TvIdentity = mutex.withLock {
        cached ?: withContext(Dispatchers.IO) {
            // An unreadable identity can't be recovered. TVs will ask to be paired with the new one.
            runCatching { load() }.getOrNull() ?: TvIdentity.create().also(::save)
        }.also { cached = it }
    }

    private val file get() = File(directory, "tv_identity")

    private fun load(): TvIdentity? {
        if (!file.exists()) return null
        return DataInputStream(file.inputStream().buffered()).use { input ->
            val certificate = TvIdentity.parseCertificate(ByteArray(input.readInt()).also(input::readFully))
            val key = box.open(input.readBytes())
            TvIdentity(KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(key)), certificate)
        }
    }

    private fun save(identity: TvIdentity) {
        val temporary = File(directory, "tv_identity.new")
        DataOutputStream(temporary.outputStream().buffered()).use { out ->
            val certificate = identity.certificate.encoded
            out.writeInt(certificate.size)
            out.write(certificate)
            out.write(box.seal(identity.privateKey.encoded))
        }
        check(temporary.renameTo(file)) { "Couldn't save the TV identity" }
    }
}
