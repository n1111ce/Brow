package com.brow.browser.sync

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter

data class ParsedPairingQr(
    val host: String,
    val port: Int,
    val code: String,
    val deviceName: String? = null
)

object WifiSyncQrHelper {

    fun buildPairingQrUri(
        host: String,
        port: Int,
        code: String,
        deviceName: String,
        deviceId: String
    ): String {
        return Uri.Builder()
            .scheme("browsync")
            .authority("pair")
            .appendQueryParameter("host", host)
            .appendQueryParameter("port", port.toString())
            .appendQueryParameter("code", code)
            .appendQueryParameter("name", deviceName)
            .appendQueryParameter("id", deviceId)
            .build()
            .toString()
    }

    fun parsePairingQrUri(raw: String): ParsedPairingQr? {
        return try {
            val trimmed = raw.trim()
            val uri = Uri.parse(trimmed)
            if (uri.scheme != "browsync" || uri.host != "pair") return null
            val host = uri.getQueryParameter("host")?.trim().orEmpty()
            val port = uri.getQueryParameter("port")?.toIntOrNull() ?: 0
            val code = uri.getQueryParameter("code")?.filter { it.isDigit() }.orEmpty()
            val name = uri.getQueryParameter("name")?.trim()?.ifBlank { null }
            if (host.isBlank() || port !in 1..65535 || code.length != 6) return null
            ParsedPairingQr(host = host, port = port, code = code, deviceName = name)
        } catch (_: Exception) {
            null
        }
    }

    fun generateQrBitmap(content: String, sizePx: Int = 512): Bitmap? {
        if (content.isBlank()) return null
        return try {
            val hints = mapOf(
                EncodeHintType.MARGIN to 1,
                EncodeHintType.CHARACTER_SET to "UTF-8"
            )
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val width = matrix.width
            val height = matrix.height
            val pixels = IntArray(width * height)
            for (y in 0 until height) {
                val offset = y * width
                for (x in 0 until width) {
                    pixels[offset + x] = if (matrix[x, y]) Color.BLACK else Color.WHITE
                }
            }
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, width, 0, 0, width, height)
            }
        } catch (_: Exception) {
            null
        }
    }
}
