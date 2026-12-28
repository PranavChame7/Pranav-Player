package com.pranavplayer.app.core.media

import android.content.Context
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.TransferListener
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Arrays
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.CipherOutputStream
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

data class WrappedVaultKey(
    val gcmIv: ByteArray,
    val wrappedKey: ByteArray,
)

data class VaultFileHeader(
    val version: Int,
    val gcmIv: ByteArray,
    val wrappedKey: ByteArray,
    val baseCtrIv: ByteArray,
    val payloadOffset: Long,
)

/**
 * Abstraction for wrapping/unwrapping per-file AES-256 Vault keys.
 * Production uses [AndroidKeystoreMasterKeyProvider]; unit tests use [InMemoryMasterKeyProvider].
 */
interface VaultMasterKeyProvider {
    fun wrapKey(rawFileKey: ByteArray): WrappedVaultKey
    fun unwrapKey(gcmIv: ByteArray, wrappedKey: ByteArray): ByteArray
}

class AndroidKeystoreMasterKeyProvider(
    private val keyAlias: String = DEFAULT_KEY_ALIAS,
) : VaultMasterKeyProvider {

    private fun getOrCreateMasterKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = ks.getKey(keyAlias, null) as? SecretKey
        if (existing != null) return existing
        synchronized(AndroidKeystoreMasterKeyProvider::class.java) {
            val recheck = ks.getKey(keyAlias, null) as? SecretKey
            if (recheck != null) return recheck
            val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            val spec = KeyGenParameterSpec.Builder(
                keyAlias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            keyGen.init(spec)
            return keyGen.generateKey()
        }
    }

    override fun wrapKey(rawFileKey: ByteArray): WrappedVaultKey {
        val cipher = Cipher.getInstance(GCM_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateMasterKey())
        val wrapped = cipher.doFinal(rawFileKey)
        return WrappedVaultKey(gcmIv = cipher.iv.copyOf(), wrappedKey = wrapped)
    }

    override fun unwrapKey(gcmIv: ByteArray, wrappedKey: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(GCM_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateMasterKey(), GCMParameterSpec(GCM_TAG_BITS, gcmIv))
        return cipher.doFinal(wrappedKey)
    }

    companion object {
        const val DEFAULT_KEY_ALIAS = "pranav_vault_master_v9"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val GCM_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
    }
}

/** Pure JVM in-memory master key provider for unit tests (never used in production). */
class InMemoryMasterKeyProvider(
    private val masterKey: SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey(),
) : VaultMasterKeyProvider {
    private val rng = SecureRandom()

    override fun wrapKey(rawFileKey: ByteArray): WrappedVaultKey {
        val iv = ByteArray(12).apply { rng.nextBytes(this) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, masterKey, GCMParameterSpec(128, iv))
        return WrappedVaultKey(gcmIv = iv, wrappedKey = cipher.doFinal(rawFileKey))
    }

    override fun unwrapKey(gcmIv: ByteArray, wrappedKey: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, masterKey, GCMParameterSpec(128, gcmIv))
        return cipher.doFinal(wrappedKey)
    }
}

/**
 * Per-file AES-256-CTR Vault encryption engine with Android Keystore AES-256-GCM key wrapping.
 *
 * File container layout (v1):
 * - `[0..7]`  8-byte magic `"PRNV9ENC"`
 * - `[8]`     1-byte version (`1`)
 * - `[9..20]` 12-byte GCM IV
 * - `[21..22]` 2-byte big-endian unsigned short `wrappedKeyLen`
 * - `[23 .. 23+wrappedKeyLen-1]` GCM-wrapped 32-byte per-file AES-256 key
 * - `[next 16 bytes]` base AES-CTR IV
 * - `[payloadOffset .. EOF]` AES-256/CTR/NoPadding ciphertext (1:1 seekable byte mapping)
 */
object VaultCryptoEngine {
    const val VAULT_URI_SCHEME = "pranavvault"
    const val VAULT_DIR_NAME = "stealth_vault"
    private val MAGIC = byteArrayOf('P'.code.toByte(), 'R'.code.toByte(), 'N'.code.toByte(), 'V'.code.toByte(), '9'.code.toByte(), 'E'.code.toByte(), 'N'.code.toByte(), 'C'.code.toByte())
    private const val FORMAT_VERSION = 1
    private const val GCM_IV_LEN = 12
    private const val CTR_IV_LEN = 16
    private const val FILE_KEY_LEN = 32
    private const val CTR_TRANSFORMATION = "AES/CTR/NoPadding"
    private const val MAX_WRAPPED_KEY_LEN = 256
    private val secureRandom = SecureRandom()

    fun buildVaultUri(fileName: String): Uri =
        Uri.Builder().scheme(VAULT_URI_SCHEME).authority("item").appendPath(fileName).build()

    fun isEncryptedFile(file: File): Boolean {
        if (!file.exists() || !file.isFile || file.length() < MAGIC.size + 1 + GCM_IV_LEN + 2 + CTR_IV_LEN) return false
        return runCatching {
            FileInputStream(file).use { fis ->
                val head = ByteArray(MAGIC.size)
                fis.read(head) == MAGIC.size && head.contentEquals(MAGIC)
            }
        }.getOrDefault(false)
    }

    fun readHeader(raf: RandomAccessFile): VaultFileHeader? {
        val fileLen = raf.length()
        val minHeader = MAGIC.size + 1 + GCM_IV_LEN + 2 + CTR_IV_LEN
        if (fileLen < minHeader) return null
        raf.seek(0L)
        val magic = ByteArray(MAGIC.size)
        raf.readFully(magic)
        if (!magic.contentEquals(MAGIC)) return null
        val version = raf.readUnsignedByte()
        if (version != FORMAT_VERSION) throw IOException("Unsupported vault format version: $version")
        val gcmIv = ByteArray(GCM_IV_LEN)
        raf.readFully(gcmIv)
        val wrappedLen = raf.readUnsignedShort()
        if (wrappedLen <= 0 || wrappedLen > MAX_WRAPPED_KEY_LEN || fileLen < minHeader + wrappedLen) {
            throw IOException("Corrupted vault header (wrappedKeyLen=$wrappedLen)")
        }
        val wrappedKey = ByteArray(wrappedLen)
        raf.readFully(wrappedKey)
        val baseCtrIv = ByteArray(CTR_IV_LEN)
        raf.readFully(baseCtrIv)
        val payloadOffset = raf.filePointer
        return VaultFileHeader(version, gcmIv, wrappedKey, baseCtrIv, payloadOffset)
    }

    fun decryptedLength(file: File): Long {
        if (!file.exists() || !file.isFile) return 0L
        return runCatching {
            RandomAccessFile(file, "r").use { raf ->
                val header = readHeader(raf)
                if (header != null) (file.length() - header.payloadOffset).coerceAtLeast(0L) else file.length()
            }
        }.getOrDefault(file.length())
    }

    /** Adds an unsigned 64-bit block index to a 16-byte big-endian AES-CTR IV. */
    fun computeCtrIvForBlock(baseIv: ByteArray, blockIndex: Long): ByteArray {
        require(baseIv.size == CTR_IV_LEN) { "CTR IV must be 16 bytes" }
        require(blockIndex >= 0L) { "blockIndex must be non-negative" }
        val result = baseIv.copyOf()
        var carry = blockIndex
        var idx = CTR_IV_LEN - 1
        while (idx >= 0 && carry != 0L) {
            val sum = (result[idx].toInt() and 0xFF).toLong() + (carry and 0xFFL)
            result[idx] = (sum and 0xFFL).toByte()
            carry = (carry ushr 8) + (sum ushr 8)
            idx--
        }
        return result
    }

    fun createCtrCipherAtOffset(rawFileKey: ByteArray, baseCtrIv: ByteArray, byteOffset: Long): Cipher {
        require(byteOffset >= 0L) { "byteOffset must be non-negative" }
        val blockIndex = byteOffset / 16L
        val skipInBlock = (byteOffset % 16L).toInt()
        val blockIv = computeCtrIvForBlock(baseCtrIv, blockIndex)
        val cipher = Cipher.getInstance(CTR_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(rawFileKey, "AES"), IvParameterSpec(blockIv))
        if (skipInBlock > 0) {
            cipher.update(ByteArray(skipInBlock))
        }
        return cipher
    }

    /**
     * Encrypts [input] into [destFile] atomically using a fresh random 256-bit AES key wrapped by [keyProvider].
     * Returns the exact plaintext byte count written.
     */
    fun encryptStreamToFile(
        input: InputStream,
        destFile: File,
        keyProvider: VaultMasterKeyProvider,
        onProgress: ((Long) -> Unit)? = null,
        isCancelled: (() -> Boolean)? = null,
    ): Long {
        val parent = destFile.parentFile ?: throw IOException("Missing destination parent directory")
        if (!parent.exists()) parent.mkdirs()
        val tempFile = File(parent, "${destFile.name}.enc.tmp")
        val rawFileKey = ByteArray(FILE_KEY_LEN).apply { secureRandom.nextBytes(this) }
        val baseCtrIv = ByteArray(CTR_IV_LEN).apply { secureRandom.nextBytes(this) }
        var plaintextBytes = 0L
        try {
            val wrapped = keyProvider.wrapKey(rawFileKey)
            require(wrapped.gcmIv.size == GCM_IV_LEN) { "Unexpected GCM IV size: ${wrapped.gcmIv.size}" }
            require(wrapped.wrappedKey.size in 1..MAX_WRAPPED_KEY_LEN) { "Unexpected wrapped key size: ${wrapped.wrappedKey.size}" }

            val ctrCipher = Cipher.getInstance(CTR_TRANSFORMATION).apply {
                init(Cipher.ENCRYPT_MODE, SecretKeySpec(rawFileKey, "AES"), IvParameterSpec(baseCtrIv))
            }

            tempFile.outputStream().use { fos ->
                fos.write(MAGIC)
                fos.write(FORMAT_VERSION)
                fos.write(wrapped.gcmIv)
                fos.write((wrapped.wrappedKey.size ushr 8) and 0xFF)
                fos.write(wrapped.wrappedKey.size and 0xFF)
                fos.write(wrapped.wrappedKey)
                fos.write(baseCtrIv)
                CipherOutputStream(fos, ctrCipher).use { cos ->
                    val buf = ByteArray(64 * 1024)
                    var lastReported = 0L
                    while (true) {
                        if (isCancelled?.invoke() == true) {
                            throw java.util.concurrent.CancellationException("Vault transfer cancelled")
                        }
                        val read = input.read(buf)
                        if (read < 0) break
                        if (read > 0) {
                            cos.write(buf, 0, read)
                            plaintextBytes += read
                            if (onProgress != null && plaintextBytes - lastReported >= 256 * 1024) {
                                lastReported = plaintextBytes
                                onProgress(plaintextBytes)
                            }
                        }
                    }
                    onProgress?.invoke(plaintextBytes)
                    cos.flush()
                }
            }

            if (destFile.exists() && !destFile.delete()) {
                throw IOException("Could not replace existing vault file ${destFile.name}")
            }
            if (!tempFile.renameTo(destFile)) {
                tempFile.copyTo(destFile, overwrite = true)
                tempFile.delete()
            }
            return plaintextBytes
        } catch (t: Throwable) {
            runCatching { tempFile.delete() }
            throw t
        } finally {
            Arrays.fill(rawFileKey, 0.toByte())
        }
    }

    /**
     * Opens a streaming decrypted [InputStream] for [file], transparently supporting both v9 encrypted
     * files and legacy v8 plaintext vault files.
     */
    fun openDecryptedInputStream(file: File, keyProvider: VaultMasterKeyProvider): InputStream {
        val header = RandomAccessFile(file, "r").use { readHeader(it) }
            ?: return FileInputStream(file)
        val rawFileKey = keyProvider.unwrapKey(header.gcmIv, header.wrappedKey)
        try {
            val cipher = createCtrCipherAtOffset(rawFileKey, header.baseCtrIv, 0L)
            val fis = FileInputStream(file)
            var skipped = 0L
            while (skipped < header.payloadOffset) {
                val n = fis.skip(header.payloadOffset - skipped)
                if (n <= 0L) {
                    fis.close()
                    throw IOException("Failed to seek past vault header")
                }
                skipped += n
            }
            return CipherInputStream(fis, cipher)
        } finally {
            Arrays.fill(rawFileKey, 0.toByte())
        }
    }

    /**
     * Safely migrates a legacy unencrypted v8 vault file in place using a backup file so a crash
     * never loses the user's media. Returns `true` if migrated, `false` if already encrypted or missing.
     */
    fun migrateLegacyFileIfNeeded(file: File, keyProvider: VaultMasterKeyProvider): Boolean {
        if (!file.exists() || !file.isFile || isEncryptedFile(file)) return false
        val originalLen = file.length()
        val parent = file.parentFile ?: return false
        val stagedEnc = File(parent, "${file.name}.migrate.tmp")
        val backupOld = File(parent, "${file.name}.migrate.bak")
        try {
            file.inputStream().use { inp ->
                encryptStreamToFile(inp, stagedEnc, keyProvider)
            }
            check(isEncryptedFile(stagedEnc) && decryptedLength(stagedEnc) == originalLen) {
                "Vault migration integrity verification failed"
            }
            if (backupOld.exists()) backupOld.delete()
            if (!file.renameTo(backupOld)) {
                throw IOException("Could not stage legacy vault backup")
            }
            if (!stagedEnc.renameTo(file)) {
                backupOld.renameTo(file)
                throw IOException("Could not commit encrypted vault file")
            }
            backupOld.delete()
            return true
        } catch (t: Throwable) {
            runCatching { stagedEnc.delete() }
            if (!file.exists() && backupOld.exists()) {
                runCatching { backupOld.renameTo(file) }
            }
            throw t
        }
    }
}

/**
 * Seekable Media3 [DataSource] for `pranavvault://item/<fileName>` URIs.
 * Decrypts AES-256-CTR on the fly in RAM at arbitrary byte offsets with zero plaintext temp files on disk.
 */
@OptIn(UnstableApi::class)
class EncryptedVaultDataSource(
    private val appContext: Context,
    private val keyProvider: VaultMasterKeyProvider = AndroidKeystoreMasterKeyProvider(),
) : BaseDataSource(/* isNetwork = */ false) {

    private var activeUri: Uri? = null
    private var raf: RandomAccessFile? = null
    private var cipher: Cipher? = null
    private var scratch: ByteArray? = null
    private var bytesRemaining: Long = 0L
    private var opened: Boolean = false

    override fun open(dataSpec: DataSpec): Long {
        val uri = dataSpec.uri
        activeUri = uri
        transferInitializing(dataSpec)

        val fileName = uri.lastPathSegment?.takeIf { it.isNotBlank() }
            ?: throw DataSourceException(PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND)
        val vaultDir = File(appContext.filesDir, VaultCryptoEngine.VAULT_DIR_NAME)
        val target = File(vaultDir, fileName)
        val canonicalVault = vaultDir.canonicalPath
        val canonicalTarget = target.canonicalPath
        if (!canonicalTarget.startsWith(canonicalVault + File.separator) || !target.exists() || !target.isFile) {
            throw DataSourceException(PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND)
        }

        val openedRaf = RandomAccessFile(target, "r")
        try {
            val header = VaultCryptoEngine.readHeader(openedRaf)
            val payloadOffset = header?.payloadOffset ?: 0L
            val plaintextLength = (target.length() - payloadOffset).coerceAtLeast(0L)
            val startPos = dataSpec.position
            if (startPos > plaintextLength) {
                throw DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
            }
            openedRaf.seek(payloadOffset + startPos)

            cipher = if (header != null) {
                val rawKey = keyProvider.unwrapKey(header.gcmIv, header.wrappedKey)
                try {
                    VaultCryptoEngine.createCtrCipherAtOffset(rawKey, header.baseCtrIv, startPos)
                } finally {
                    Arrays.fill(rawKey, 0.toByte())
                }
            } else {
                null
            }

            bytesRemaining = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
                minOf(dataSpec.length, plaintextLength - startPos)
            } else {
                plaintextLength - startPos
            }
            raf = openedRaf
            opened = true
            transferStarted(dataSpec)
            return bytesRemaining
        } catch (t: Throwable) {
            runCatching { openedRaf.close() }
            cipher = null
            if (t is IOException) throw t
            throw DataSourceException(t, PlaybackException.ERROR_CODE_IO_UNSPECIFIED)
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT
        val file = raf ?: return C.RESULT_END_OF_INPUT
        val toRead = minOf(bytesRemaining, length.toLong()).toInt()
        val activeCipher = cipher
        val written = if (activeCipher == null) {
            val n = file.read(buffer, offset, toRead)
            if (n < 0) return C.RESULT_END_OF_INPUT
            n
        } else {
            val buf = scratch?.takeIf { it.size >= toRead } ?: ByteArray(maxOf(toRead, 32 * 1024)).also { scratch = it }
            val n = file.read(buf, 0, toRead)
            if (n < 0) return C.RESULT_END_OF_INPUT
            activeCipher.update(buf, 0, n, buffer, offset)
        }
        if (written > 0) {
            bytesRemaining -= written.toLong()
            bytesTransferred(written)
        }
        return written
    }

    override fun getUri(): Uri? = activeUri

    override fun close() {
        activeUri = null
        cipher = null
        scratch = null
        try {
            raf?.close()
        } finally {
            raf = null
            if (opened) {
                opened = false
                transferEnded()
            }
        }
    }
}

/**
 * Media3 [DataSource.Factory] that routes `pranavvault://` URIs to [EncryptedVaultDataSource]
 * and delegates all standard `content://` / `file://` URIs to [DefaultDataSource].
 */
@OptIn(UnstableApi::class)
class VaultAwareDataSourceFactory(
    private val appContext: Context,
    private val keyProvider: VaultMasterKeyProvider = AndroidKeystoreMasterKeyProvider(),
) : DataSource.Factory {
    private val defaultFactory = DefaultDataSource.Factory(appContext)

    override fun createDataSource(): DataSource =
        VaultRoutingDataSource(
            defaultDataSource = defaultFactory.createDataSource(),
            vaultDataSource = EncryptedVaultDataSource(appContext, keyProvider),
        )
}

@OptIn(UnstableApi::class)
private class VaultRoutingDataSource(
    private val defaultDataSource: DataSource,
    private val vaultDataSource: EncryptedVaultDataSource,
) : DataSource {
    private var active: DataSource? = null

    override fun addTransferListener(transferListener: TransferListener) {
        defaultDataSource.addTransferListener(transferListener)
        vaultDataSource.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val target = if (dataSpec.uri.scheme == VaultCryptoEngine.VAULT_URI_SCHEME) vaultDataSource else defaultDataSource
        active = target
        return target.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        active?.read(buffer, offset, length) ?: C.RESULT_END_OF_INPUT

    override fun getUri(): Uri? = active?.uri

    override fun getResponseHeaders(): Map<String, List<String>> =
        active?.responseHeaders ?: emptyMap()

    override fun close() {
        val cur = active
        active = null
        cur?.close()
    }
}
