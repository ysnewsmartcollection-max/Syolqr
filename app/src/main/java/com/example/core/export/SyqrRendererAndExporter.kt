package com.example.core.export

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.core.content.FileProvider
import com.example.core.qr.StandardQrMatrix
import com.example.core.syqr.SyqrMatrix
import java.io.File
import java.io.FileOutputStream
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

enum class CodeTechnology {
    STANDARD_QR,
    SYQR_STARMOON
}

data class StudioRenderConfig(
    val technology: CodeTechnology = CodeTechnology.SYQR_STARMOON,
    val fgColor: Int = 0xFF00F0FF.toInt(),
    val accentColor: Int = 0xFF8B5CF6.toInt(),
    val starColor: Int = 0xFFF5C542.toInt(),
    val bgColor: Int = 0xFF04060F.toInt(),
    val marginModules: Int = 4,
    val resolutionPx: Int = 1024,
    val includeStarmoonFrame: Boolean = true,
    val embedCenterBadgeOnQr: Boolean = false
)

data class ContrastCompatibility(
    val contrastRatio: Double,
    val isScannable: Boolean,
    val statusLabel: String
)

object SyqrRendererAndExporter {

    fun evaluateCompatibility(fgColor: Int, bgColor: Int, embedCenterBadgeOnQr: Boolean, qrEccHigh: Boolean): ContrastCompatibility {
        val l1 = relativeLuminance(fgColor)
        val l2 = relativeLuminance(bgColor)
        val ratio = (max(l1, l2) + 0.05) / (min(l1, l2) + 0.05)
        val badgeWarning = embedCenterBadgeOnQr && !qrEccHigh
        val scannable = ratio >= 3.0 && !badgeWarning
        val label = when {
            ratio < 3.0 -> "Low Contrast (${"%.1f".format(ratio)}:1) — Scanning may fail"
            badgeWarning -> "Center emblem requires Q/H ECC to protect data cells"
            ratio >= 7.0 -> "Optimal (${"%.1f".format(ratio)}:1) — High Scannability"
            else -> "Good (${"%.1f".format(ratio)}:1) — Compatible"
        }
        return ContrastCompatibility(ratio, scannable, label)
    }

    private fun relativeLuminance(argb: Int): Double {
        fun ch(v: Int): Double {
            val s = v / 255.0
            return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        val r = ch((argb shr 16) and 0xFF)
        val g = ch((argb shr 8) and 0xFF)
        val b = ch(argb and 0xFF)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    fun renderSyqrBitmap(matrix: SyqrMatrix, config: StudioRenderConfig): Bitmap {
        val sizePx = config.resolutionPx.coerceIn(256, 2048)
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(config.bgColor)

        val totalModules = matrix.size + config.marginModules * 2
        val cell = sizePx.toFloat() / totalModules.toFloat()
        val offset = config.marginModules * cell
        val mid = matrix.size / 2

        val fgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = config.fgColor
            style = Paint.Style.FILL
        }
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = config.accentColor
            style = Paint.Style.FILL
        }
        val starPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = config.starColor
            style = Paint.Style.FILL
        }

        for (r in 0 until matrix.size) {
            for (c in 0 until matrix.size) {
                if (!matrix.get(r, c)) continue
                val left = offset + c * cell
                val top = offset + r * cell
                val inCornerMoon = (r < 7 && c < 7) ||
                    (r < 7 && c >= matrix.size - 7) ||
                    (r >= matrix.size - 7 && c < 7) ||
                    (r >= matrix.size - 7 && c >= matrix.size - 7)
                val inCentralStar = r in (mid - 3)..(mid + 3) && c in (mid - 3)..(mid + 3)

                val paint = when {
                    inCentralStar -> starPaint
                    inCornerMoon -> accentPaint
                    else -> fgPaint
                }
                val rect = RectF(left, top, left + cell, top + cell)
                canvas.drawRoundRect(rect, cell * 0.18f, cell * 0.18f, paint)
            }
        }
        return bmp
    }

    fun renderStandardQrBitmap(matrix: StandardQrMatrix, config: StudioRenderConfig): Bitmap {
        val sizePx = config.resolutionPx.coerceIn(256, 2048)
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(config.bgColor)

        val totalModules = matrix.size + config.marginModules * 2
        val cell = sizePx.toFloat() / totalModules.toFloat()
        val offset = config.marginModules * cell

        val fgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = config.fgColor
            style = Paint.Style.FILL
        }

        for (r in 0 until matrix.size) {
            for (c in 0 until matrix.size) {
                if (matrix.modules[r][c]) {
                    canvas.drawRect(
                        offset + c * cell,
                        offset + r * cell,
                        offset + (c + 1) * cell,
                        offset + (r + 1) * cell,
                        fgPaint
                    )
                }
            }
        }

        // Safe Starmoon Branding: only add center star badge if explicitly enabled and keep it small (<16% area)
        if (config.embedCenterBadgeOnQr) {
            val cx = sizePx / 2f
            val cy = sizePx / 2f
            val badgeR = sizePx * 0.08f
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = config.bgColor
                style = Paint.Style.FILL
            }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = config.accentColor
                style = Paint.Style.STROKE
                strokeWidth = max(2f, cell * 0.4f)
            }
            canvas.drawCircle(cx, cy, badgeR, bgPaint)
            canvas.drawCircle(cx, cy, badgeR, borderPaint)
            val starPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = config.starColor
                style = Paint.Style.FILL
            }
            drawStarPath(canvas, cx, cy, badgeR * 0.72f, badgeR * 0.25f, starPaint)
        }
        return bmp
    }

    private fun drawStarPath(canvas: Canvas, cx: Float, cy: Float, outerR: Float, innerR: Float, paint: Paint) {
        val path = Path()
        for (i in 0 until 8) {
            val angle = Math.toRadians((i * 45 - 90).toDouble())
            val r = if (i % 2 == 0) outerR else innerR
            val x = cx + (cos(angle) * r).toFloat()
            val y = cy + (sin(angle) * r).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        canvas.drawPath(path, paint)
    }

    fun generateSvgString(
        modules: Array<BooleanArray>,
        config: StudioRenderConfig,
        isSyqr: Boolean
    ): String {
        val n = modules.size
        val total = n + config.marginModules * 2
        val fgHex = "#%06X".format(0xFFFFFF and config.fgColor)
        val accentHex = "#%06X".format(0xFFFFFF and config.accentColor)
        val starHex = "#%06X".format(0xFFFFFF and config.starColor)
        val bgHex = "#%06X".format(0xFFFFFF and config.bgColor)
        val mid = n / 2

        return buildString {
            appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
            appendLine("""<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 $total $total" width="${config.resolutionPx}" height="${config.resolutionPx}">""")
            appendLine("""  <rect width="$total" height="$total" fill="$bgHex" />""")
            for (r in 0 until n) {
                for (c in 0 until n) {
                    if (!modules[r][c]) continue
                    val fill = if (isSyqr) {
                        val inCorner = (r < 7 && c < 7) || (r < 7 && c >= n - 7) || (r >= n - 7 && c < 7) || (r >= n - 7 && c >= n - 7)
                        val inStar = r in (mid - 3)..(mid + 3) && c in (mid - 3)..(mid + 3)
                        when {
                            inStar -> starHex
                            inCorner -> accentHex
                            else -> fgHex
                        }
                    } else fgHex
                    val rx = if (isSyqr) """ rx="0.18"""" else ""
                    appendLine("""  <rect x="${c + config.marginModules}" y="${r + config.marginModules}" width="1" height="1"$rx fill="$fill" />""")
                }
            }
            appendLine("</svg>")
        }
    }

    fun exportPngFile(context: Context, bitmap: Bitmap, baseName: String): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "${sanitizeFileName(baseName)}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        return file
    }

    fun exportSvgFile(context: Context, svgContent: String, baseName: String): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "${sanitizeFileName(baseName)}.svg")
        file.writeText(svgContent, Charsets.UTF_8)
        return file
    }

    fun exportPdfFile(
        context: Context,
        bitmap: Bitmap,
        title: String,
        subtitle: String,
        payloadPreview: String,
        baseName: String
    ): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "${sanitizeFileName(baseName)}.pdf")

        // Downscale to max 512x512 for fast, compact PDF embedding while preserving crisp modules
        val targetDim = min(bitmap.width, 512)
        val scaled = if (bitmap.width != targetDim || bitmap.height != targetDim) {
            Bitmap.createScaledBitmap(bitmap, targetDim, targetDim, false)
        } else bitmap
        val w = scaled.width
        val h = scaled.height
        val pixels = IntArray(w * h)
        scaled.getPixels(pixels, 0, w, 0, 0, w, h)
        val rgbBytes = ByteArray(w * h * 3)
        for (i in pixels.indices) {
            val c = pixels[i]
            rgbBytes[i * 3] = ((c shr 16) and 0xFF).toByte()
            rgbBytes[i * 3 + 1] = ((c shr 8) and 0xFF).toByte()
            rgbBytes[i * 3 + 2] = (c and 0xFF).toByte()
        }
        val deflater = java.util.zip.Deflater()
        deflater.setInput(rgbBytes)
        deflater.finish()
        val compressedOut = java.io.ByteArrayOutputStream()
        val buf = ByteArray(4096)
        while (!deflater.finished()) {
            val count = deflater.deflate(buf)
            compressedOut.write(buf, 0, count)
        }
        deflater.end()
        val compressedRgb = compressedOut.toByteArray()

        fun pdfEsc(s: String): String = s
            .replace("\\", "\\\\")
            .replace("(", "\\(")
            .replace(")", "\\)")
            .filter { it.code in 32..126 }

        val previewLines = payloadPreview.take(240).chunked(64)
        val contentStream = buildString {
            append("0.016 0.024 0.059 rg 0 0 595 842 re f\n")
            append("BT /F1 20 Tf 0 0.941 1 rg 48 775 Td (${pdfEsc("SYQR - SMART YOUR QR")}) Tj ET\n")
            append("BT /F1 13 Tf 0.97 0.98 0.99 rg 48 748 Td (${pdfEsc(title)}) Tj ET\n")
            append("BT /F1 10 Tf 0.58 0.64 0.72 rg 48 730 Td (${pdfEsc(subtitle)}) Tj ET\n")
            append("q 360 0 0 360 117.5 320 cm /Im1 Do Q\n")
            append("BT /F1 11 Tf 0.97 0.98 0.99 rg 48 275 Td (Encoded Payload:) Tj ET\n")
            var y = 255
            for (line in previewLines) {
                append("BT /F1 9 Tf 0.58 0.64 0.72 rg 48 $y Td (${pdfEsc(line)}) Tj ET\n")
                y -= 14
            }
            append("BT /F1 9 Tf 0.96 0.77 0.26 rg 48 56 Td (ONE CODE - ALL POSSIBILITIES | SYQR Universal Smart Code) Tj ET\n")
        }.toByteArray(Charsets.US_ASCII)

        val out = java.io.ByteArrayOutputStream()
        val offsets = mutableListOf<Int>()
        fun writeAscii(s: String) = out.write(s.toByteArray(Charsets.US_ASCII))
        fun startObj(id: Int) {
            offsets.add(out.size())
            writeAscii("$id 0 obj\n")
        }

        writeAscii("%PDF-1.4\n")
        startObj(1)
        writeAscii("<< /Type /Catalog /Pages 2 0 R >>\nendobj\n")

        startObj(2)
        writeAscii("<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n")

        startObj(3)
        writeAscii("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /Font << /F1 4 0 R >> /XObject << /Im1 5 0 R >> >> /Contents 6 0 R >>\nendobj\n")

        startObj(4)
        writeAscii("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>\nendobj\n")

        startObj(5)
        writeAscii("<< /Type /XObject /Subtype /Image /Width $w /Height $h /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /FlateDecode /Length ${compressedRgb.size} >>\nstream\n")
        out.write(compressedRgb)
        writeAscii("\nendstream\nendobj\n")

        startObj(6)
        writeAscii("<< /Length ${contentStream.size} >>\nstream\n")
        out.write(contentStream)
        writeAscii("\nendstream\nendobj\n")

        val xrefPos = out.size()
        writeAscii("xref\n0 ${offsets.size + 1}\n")
        writeAscii("0000000000 65535 f \n")
        for (off in offsets) {
            writeAscii("%010d 00000 n \n".format(off))
        }
        writeAscii("trailer\n<< /Size ${offsets.size + 1} /Root 1 0 R >>\nstartxref\n$xrefPos\n%%EOF\n")

        file.writeBytes(out.toByteArray())
        return file
    }

    fun shareFile(context: Context, file: File, mimeType: String, chooserTitle: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }

    private fun sanitizeFileName(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(40).ifBlank { "syqr_code" }
}
