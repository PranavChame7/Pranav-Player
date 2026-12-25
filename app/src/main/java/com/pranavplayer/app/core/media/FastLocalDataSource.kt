package com.pranavplayer.app.core.media

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import java.io.FileInputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

/**
 * MX Player / VLC-inspired 256 KiB buffered local random-access DataSource.
 * Replaces Media3's tiny default 8 KB read buffer on both `file://` and `content://` URIs
 * so jumping into 2–4 GB MKV/MP4 movies (including MKV Cues & Clusters) is dramatically faster
 * with minimal Scoped Storage FUSE IPC overhead.
 */
@OptIn(UnstableApi::class)
class FastLocalDataSource(
    private val context: Context,
) : BaseDataSource(/* isNetwork = */ false) {

    private val contentResolver: ContentResolver = context.contentResolver
    private var currentUri: Uri? = null
    private var randomAccessFile: RandomAccessFile? = null
    private var pfd: ParcelFileDescriptor? = null
    private var fileInputStream: FileInputStream? = null
    private var channel: FileChannel? = null
    private var fallbackDataSource: DataSource? = null

    private val buffer = ByteArray(READ_BUFFER_BYTES)
    private val byteBuffer: ByteBuffer = ByteBuffer.wrap(buffer)
    private var bufPos: Int = 0
    private var bufLimit: Int = 0
    private var bytesRemaining: Long = C.LENGTH_UNSET.toLong()
    private var opened: Boolean = false

    override fun open(dataSpec: DataSpec): Long {
        transferInitializing(dataSpec)
        val uri = dataSpec.uri
        currentUri = uri
        val scheme = uri.scheme?.lowercase()

        val directChannel = openFileChannel(uri, scheme)
        if (directChannel == null) {
            val fb = DefaultDataSource.Factory(context).createDataSource()
            fallbackDataSource = fb
            opened = true
            val len = fb.open(dataSpec)
            transferStarted(dataSpec)
            return len
        }

        channel = directChannel
        val totalSize = runCatching { directChannel.size() }.getOrDefault(-1L)
        if (totalSize < 0L || (totalSize > 0L && dataSpec.position > totalSize)) {
            closeResources()
            throw IOException("Invalid position ${dataSpec.position} for file length $totalSize")
        }

        directChannel.position(dataSpec.position)
        bufPos = 0
        bufLimit = 0

        bytesRemaining = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
            dataSpec.length
        } else if (totalSize >= 0L) {
            (totalSize - dataSpec.position).coerceAtLeast(0L)
        } else {
            C.LENGTH_UNSET.toLong()
        }

        opened = true
        transferStarted(dataSpec)
        return bytesRemaining
    }

    private fun openFileChannel(uri: Uri, scheme: String?): FileChannel? {
        return when (scheme) {
            "file", null -> runCatching {
                val path = uri.path ?: return null
                val raf = RandomAccessFile(path, "r")
                randomAccessFile = raf
                raf.channel
            }.getOrNull()
            "content" -> runCatching {
                val descriptor = contentResolver.openFileDescriptor(uri, "r") ?: return null
                pfd = descriptor
                val fis = FileInputStream(descriptor.fileDescriptor)
                fileInputStream = fis
                val ch = fis.channel
                if (ch.size() >= 0L) ch else {
                    closeResources()
                    null
                }
            }.getOrNull()
            else -> null
        }
    }

    override fun read(target: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        fallbackDataSource?.let { return it.read(target, offset, length) }
        if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT

        val ch = channel ?: return C.RESULT_END_OF_INPUT
        val maxRead = if (bytesRemaining == C.LENGTH_UNSET.toLong()) {
            length
        } else {
            minOf(bytesRemaining, length.toLong()).toInt()
        }
        if (maxRead <= 0) return C.RESULT_END_OF_INPUT

        if (bufPos >= bufLimit) {
            if (maxRead >= READ_BUFFER_BYTES) {
                val directWrap = ByteBuffer.wrap(target, offset, maxRead)
                val n = ch.read(directWrap)
                if (n <= 0) return C.RESULT_END_OF_INPUT
                if (bytesRemaining != C.LENGTH_UNSET.toLong()) bytesRemaining -= n
                bytesTransferred(n)
                return n
            }
            byteBuffer.clear()
            val filled = ch.read(byteBuffer)
            if (filled <= 0) return C.RESULT_END_OF_INPUT
            bufPos = 0
            bufLimit = filled
        }

        val toCopy = minOf(maxRead, bufLimit - bufPos)
        System.arraycopy(buffer, bufPos, target, offset, toCopy)
        bufPos += toCopy
        if (bytesRemaining != C.LENGTH_UNSET.toLong()) bytesRemaining -= toCopy
        bytesTransferred(toCopy)
        return toCopy
    }

    override fun getUri(): Uri? = fallbackDataSource?.uri ?: currentUri

    override fun close() {
        currentUri = null
        try {
            fallbackDataSource?.close()
            fallbackDataSource = null
            closeResources()
        } finally {
            if (opened) {
                opened = false
                transferEnded()
            }
        }
    }

    private fun closeResources() {
        runCatching { channel?.close() }
        runCatching { fileInputStream?.close() }
        runCatching { pfd?.close() }
        runCatching { randomAccessFile?.close() }
        channel = null
        fileInputStream = null
        pfd = null
        randomAccessFile = null
        bufPos = 0
        bufLimit = 0
    }

    class Factory(private val context: Context) : DataSource.Factory {
        override fun createDataSource(): DataSource = FastLocalDataSource(context.applicationContext)
    }

    companion object {
        private const val READ_BUFFER_BYTES = 256 * 1024
    }
}
