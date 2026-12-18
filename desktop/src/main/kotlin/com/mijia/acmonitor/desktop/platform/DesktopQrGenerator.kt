package com.mijia.acmonitor.desktop.platform

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

/**
 * Generates crisp QR codes for direct display in the Windows window and optional PNG export.
 */
object DesktopQrGenerator {

    fun generateQrBufferedImage(content: String, sizePx: Int = 480): BufferedImage {
        val hints = mapOf(
            EncodeHintType.MARGIN to 3,
            EncodeHintType.CHARACTER_SET to "UTF-8",
        )
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val image = BufferedImage(sizePx, sizePx, BufferedImage.TYPE_INT_ARGB)
        val black = Color.BLACK.rgb
        val white = Color.WHITE.rgb
        for (y in 0 until sizePx) {
            for (x in 0 until sizePx) {
                image.setRGB(x, y, if (matrix[x, y]) black else white)
            }
        }
        return image
    }

    fun toImageBitmap(bufferedImage: BufferedImage): ImageBitmap {
        return bufferedImage.toComposeImageBitmap()
    }

    suspend fun saveQrToDesktop(image: BufferedImage): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val userHome = System.getProperty("user.home") ?: "."
            val desktop = File(userHome, "Desktop").takeIf { it.exists() } ?: File(userHome)
            val outFile = File(desktop, "mijia_login_qr.png")
            check(ImageIO.write(image, "PNG", outFile)) { "写入 PNG 失败" }
            outFile
        }
    }
}
