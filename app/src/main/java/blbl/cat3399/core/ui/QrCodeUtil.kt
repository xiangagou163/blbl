package blbl.cat3399.core.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.util.EnumMap

object QrCodeUtil {
    /** Always black-on-white so the QR code scans reliably on every theme. */
    fun highContrast(
        content: String,
        sizePx: Int,
    ): Bitmap? = toBitmap(content = content, sizePx = sizePx, onColor = Color.BLACK, offColor = Color.WHITE)

    fun toBitmap(
        content: String,
        sizePx: Int,
        onColor: Int,
        offColor: Int,
    ): Bitmap? {
        val text = content.trim()
        if (text.isBlank() || sizePx <= 0) return null
        val hints = EnumMap<EncodeHintType, Any>(EncodeHintType::class.java)
        hints[EncodeHintType.MARGIN] = 1
        hints[EncodeHintType.CHARACTER_SET] = "UTF-8"
        hints[EncodeHintType.ERROR_CORRECTION] = ErrorCorrectionLevel.M
        val matrix =
            runCatching {
                QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            }.getOrNull() ?: return null

        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(offColor)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = onColor }
        val cell = sizePx.toFloat() / matrix.width.toFloat()
        for (y in 0 until matrix.height) {
            for (x in 0 until matrix.width) {
                if (matrix.get(x, y)) {
                    canvas.drawRect(x * cell, y * cell, (x + 1) * cell, (y + 1) * cell, paint)
                }
            }
        }
        return bitmap
    }
}
