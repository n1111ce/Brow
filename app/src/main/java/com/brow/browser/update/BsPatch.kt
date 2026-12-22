package com.brow.browser.update

import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.RandomAccessFile
import java.security.MessageDigest

/**
 * Streaming BSDIFF40 binary patcher for Android Delta OTA APK updates.
 * Reads the installed base.apk via RandomAccessFile (constant low RAM) and reconstructs
 * the exact byte-for-byte signed target APK preserving APK Signature Scheme v2/v3.
 */
object BsPatch {

    private val MAGIC = "BSDIFF40".toByteArray(Charsets.US_ASCII)

    fun applyPatch(
        oldFile: File,
        patchFile: File,
        outFile: File,
        onProgress: (Float) -> Unit = {}
    ) {
        val patchBytes = patchFile.readBytes()
        if (patchBytes.size < 32) {
            throw IllegalArgumentException("Patch file too small (${patchBytes.size} bytes)")
        }
        for (i in 0 until 8) {
            if (patchBytes[i] != MAGIC[i]) {
                throw IllegalArgumentException("Invalid BSDIFF40 magic header")
            }
        }

        val ctrlLen = readOfft(patchBytes, 8)
        val diffLen = readOfft(patchBytes, 16)
        val newSize = readOfft(patchBytes, 24)
        if (ctrlLen < 0 || diffLen < 0 || newSize < 0) {
            throw IllegalArgumentException("Corrupt BSDIFF40 header lengths")
        }

        val ctrlOffset = 32
        val diffOffset = (ctrlOffset + ctrlLen).toInt()
        val extraOffset = (diffOffset + diffLen).toInt()
        if (extraOffset > patchBytes.size) {
            throw IllegalArgumentException("Truncated BSDIFF40 patch file")
        }

        val ctrlIn = DataInputStream(
            BZip2CompressorInputStream(ByteArrayInputStream(patchBytes, ctrlOffset, ctrlLen.toInt()))
        )
        val diffIn = BZip2CompressorInputStream(
            ByteArrayInputStream(patchBytes, diffOffset, diffLen.toInt())
        )
        val extraIn = BZip2CompressorInputStream(
            ByteArrayInputStream(patchBytes, extraOffset, patchBytes.size - extraOffset)
        )

        val oldSize = oldFile.length()
        val ctrlBuf = ByteArray(24)
        val chunkBuf = ByteArray(64 * 1024)
        val oldBuf = ByteArray(64 * 1024)

        RandomAccessFile(oldFile, "r").use { oldRaf ->
            BufferedOutputStream(FileOutputStream(outFile), 64 * 1024).use { out ->
                var oldPos = 0L
                var newPos = 0L

                while (newPos < newSize) {
                    readFully(ctrlIn, ctrlBuf, 24)
                    val addLen = readOfft(ctrlBuf, 0)
                    val copyLen = readOfft(ctrlBuf, 8)
                    val seekDelta = readOfft(ctrlBuf, 16)

                    if (newPos + addLen > newSize) {
                        throw IllegalStateException("Corrupt patch: addLen overflow")
                    }

                    // 1. Add diff bytes to old file bytes at oldPos
                    var remaining = addLen
                    while (remaining > 0) {
                        val toRead = minOf(remaining, chunkBuf.size.toLong()).toInt()
                        readFully(diffIn, chunkBuf, toRead)

                        if (oldPos in 0 until oldSize) {
                            oldRaf.seek(oldPos)
                            val availOld = minOf(toRead.toLong(), oldSize - oldPos).toInt()
                            oldRaf.readFully(oldBuf, 0, availOld)
                            for (i in 0 until availOld) {
                                chunkBuf[i] = ((chunkBuf[i].toInt() + oldBuf[i].toInt()) and 0xFF).toByte()
                            }
                        }

                        out.write(chunkBuf, 0, toRead)
                        oldPos += toRead
                        newPos += toRead
                        remaining -= toRead
                    }

                    if (newPos + copyLen > newSize) {
                        throw IllegalStateException("Corrupt patch: copyLen overflow")
                    }

                    // 2. Copy literal extra bytes
                    remaining = copyLen
                    while (remaining > 0) {
                        val toRead = minOf(remaining, chunkBuf.size.toLong()).toInt()
                        readFully(extraIn, chunkBuf, toRead)
                        out.write(chunkBuf, 0, toRead)
                        newPos += toRead
                        remaining -= toRead
                    }

                    oldPos += seekDelta
                    if (newSize > 0) {
                        onProgress((newPos.toFloat() / newSize.toFloat()).coerceIn(0f, 1f))
                    }
                }
            }
        }
        onProgress(1f)
    }

    fun sha256Hex(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            var read: Int
            while (input.read(buf).also { read = it } != -1) {
                md.update(buf, 0, read)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun readFully(input: InputStream, buf: ByteArray, len: Int) {
        var offset = 0
        while (offset < len) {
            val r = input.read(buf, offset, len - offset)
            if (r < 0) throw IllegalStateException("Unexpected EOF in BSDIFF stream")
            offset += r
        }
    }

    private fun readOfft(buf: ByteArray, offset: Int): Long {
        var y = (buf[offset + 7].toInt() and 0x7F).toLong()
        for (i in 6 downTo 0) {
            y = (y shl 8) or (buf[offset + i].toInt() and 0xFF).toLong()
        }
        if ((buf[offset + 7].toInt() and 0x80) != 0) {
            y = -y
        }
        return y
    }
}
