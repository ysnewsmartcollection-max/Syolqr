package com.example.core.qr

import android.graphics.Bitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.multi.qrcode.QRCodeMultiReader
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

data class StandardQrMatrix(
    val size: Int,
    val modules: Array<BooleanArray>
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is StandardQrMatrix) return false
        return size == other.size && modules.indices.all { modules[it].contentEquals(other.modules[it]) }
    }

    override fun hashCode(): Int = size * 31 + modules.contentDeepHashCode()
}

data class StandardQrDecoded(
    val text: String,
    val eccLevel: String
)

/**
 * Genuine Standard QR encoder & multi-code decoder powered by ZXing Core.
 */
object StandardQrEngine {

    fun encodeMatrix(
        payload: String,
        ecc: ErrorCorrectionLevel = ErrorCorrectionLevel.M
    ): StandardQrMatrix {
        val hints = mapOf(
            EncodeHintType.ERROR_CORRECTION to ecc,
            EncodeHintType.CHARACTER_SET to "UTF-8",
            EncodeHintType.MARGIN to 0
        )
        val bitMatrix = QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, 0, 0, hints)
        val size = bitMatrix.width
        val modules = Array(size) { r ->
            BooleanArray(size) { c -> bitMatrix.get(c, r) }
        }
        return StandardQrMatrix(size = size, modules = modules)
    }

    fun decodeBitmap(bitmap: Bitmap): List<StandardQrDecoded> {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        return decodeLuminanceSource(RGBLuminanceSource(w, h, pixels))
    }

    fun decodeYuvFrame(
        yuvData: ByteArray,
        width: Int,
        height: Int
    ): List<StandardQrDecoded> {
        val source = PlanarYUVLuminanceSource(
            yuvData, width, height, 0, 0, width, height, false
        )
        return decodeLuminanceSource(source)
    }

    private fun decodeLuminanceSource(source: LuminanceSource): List<StandardQrDecoded> {
        val hints = mapOf(
            DecodeHintType.TRY_HARDER to true,
            DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
            DecodeHintType.CHARACTER_SET to "UTF-8"
        )
        // Try multi-QR first, then single QR with GlobalHistogram fallback
        val results = mutableListOf<StandardQrDecoded>()
        try {
            val multiBitmap = BinaryBitmap(HybridBinarizer(source))
            val multi = QRCodeMultiReader().decodeMultiple(multiBitmap, hints)
            for (r in multi) {
                results.add(
                    StandardQrDecoded(
                        text = r.text.orEmpty(),
                        eccLevel = r.resultMetadata?.get(com.google.zxing.ResultMetadataType.ERROR_CORRECTION_LEVEL)?.toString() ?: "M"
                    )
                )
            }
            if (results.isNotEmpty()) return results.distinctBy { it.text }
        } catch (_: Exception) {
        }

        val reader = QRCodeReader()
        val binarizers = listOf(HybridBinarizer(source), GlobalHistogramBinarizer(source))
        for (bin in binarizers) {
            try {
                val res = reader.decode(BinaryBitmap(bin), hints)
                return listOf(
                    StandardQrDecoded(
                        text = res.text.orEmpty(),
                        eccLevel = res.resultMetadata?.get(com.google.zxing.ResultMetadataType.ERROR_CORRECTION_LEVEL)?.toString() ?: "M"
                    )
                )
            } catch (_: Exception) {
                reader.reset()
            }
        }
        return emptyList()
    }
}
