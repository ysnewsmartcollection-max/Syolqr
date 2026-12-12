package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.core.export.CodeTechnology
import com.example.core.export.StudioRenderConfig
import com.example.core.export.SyqrRendererAndExporter
import com.example.core.qr.QrCodeType
import com.example.core.qr.QrPayloadBuilder
import com.example.core.qr.StandardQrEngine
import com.example.core.security.AttemptRateLimiter
import com.example.core.security.SecurityEngine
import com.example.core.security.ThreatLevel
import com.example.core.syqr.SyqrDecodeResult
import com.example.core.syqr.SyqrDecoder
import com.example.core.syqr.SyqrEncoder
import com.example.core.syqr.SyqrSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SyqrBitmapAndQrRobolectricTest {

    @Test
    fun `syqr bitmap encode and decode round trip`() {
        val payload = "https://syqr.io/dynamic/starmoon-01"
        val matrix = SyqrEncoder.encodeText(payload, SyqrSpec.EccLevel.MEDIUM, contentTypeCode = QrCodeType.WEBSITE.code)
        val bmp = SyqrRendererAndExporter.renderSyqrBitmap(
            matrix,
            StudioRenderConfig(
                technology = CodeTechnology.SYQR_STARMOON,
                resolutionPx = 580,
                marginModules = 4
            )
        )
        val decoded = SyqrDecoder.decodeBitmap(bmp)
        assertTrue("Expected SYQR bitmap decode success, got $decoded", decoded is SyqrDecodeResult.Success)
        val ok = decoded as SyqrDecodeResult.Success
        assertEquals(payload, ok.packet.payloadText())
        assertEquals(QrCodeType.WEBSITE.code, ok.packet.contentTypeCode)
    }

    @Test
    fun `standard qr bitmap encode and decode round trip`() {
        val payload = "WIFI:T:WPA;S:SYQR_LABS;P:StarMoon2026;H:false;;"
        val matrix = StandardQrEngine.encodeMatrix(payload)
        val bmp = SyqrRendererAndExporter.renderStandardQrBitmap(
            matrix,
            StudioRenderConfig(
                technology = CodeTechnology.STANDARD_QR,
                fgColor = 0xFF000000.toInt(),
                bgColor = 0xFFFFFFFF.toInt(),
                resolutionPx = 512,
                marginModules = 4
            )
        )
        val decoded = StandardQrEngine.decodeBitmap(bmp)
        assertEquals(1, decoded.size)
        assertEquals(payload, decoded.first().text)
    }

    @Test
    fun `all 25 universal qr payload builders validate and build non-empty payloads`() {
        val sampleInputs = mapOf(
            "text" to "Hello SYQR",
            "name" to "Alex Rivera",
            "firstName" to "Jordan",
            "phone" to "+15550123456",
            "to" to "hello@syqr.io",
            "url" to "syqr.io",
            "platform" to "GitHub",
            "handle" to "syqr",
            "vpa" to "merchant@upi",
            "paymentUrl" to "https://pay.example.com/123",
            "ssid" to "SYQR_Net",
            "security" to "WPA",
            "lat" to "37.4220",
            "lng" to "-122.0841",
            "query" to "37.4220,-122.0841",
            "businessName" to "SYQR Studio",
            "sku" to "SYQR-01",
            "brand" to "SYQR",
            "serviceName" to "Audit",
            "provider" to "SYQR Labs",
            "title" to "My Links",
            "link1" to "https://syqr.io",
            "appName" to "SYQR",
            "storeUrl" to "https://play.google.com/store/apps/details?id=com.aistudio.syqr.kzmpxq",
            "summary" to "Launch",
            "location" to "Hall A",
            "start" to "20261220T100000Z",
            "fullName" to "Sam Taylor",
            "bloodGroup" to "O+",
            "iceName" to "Chris",
            "icePhone" to "+15550191"
        )
        assertEquals(25, QrCodeType.entries.size)
        for (type in QrCodeType.entries) {
            val res = QrPayloadBuilder.buildPayload(type, sampleInputs)
            assertTrue("Builder failed for ${type.name}: ${res.exceptionOrNull()}", res.isSuccess)
            assertTrue("Empty payload for ${type.name}", res.getOrThrow().isNotBlank())
        }
    }

    @Test
    fun `security engine encrypts decrypts signs verifies and detects phishing`() {
        val secret = "Starmoon#2026"
        val message = "Confidential SYQR Payload"
        val enc = SecurityEngine.encryptPayload(message, secret)
        assertTrue(enc.startsWith("SYQR-ENC1:"))
        assertEquals(message, SecurityEngine.decryptPayload(enc, secret).getOrThrow())
        assertTrue(SecurityEngine.decryptPayload(enc, "wrong-pass").isFailure)

        val signingKey = "issuer-secret-key"
        val signed = SecurityEngine.signPayload("https://syqr.io", "SYQR-CA", signingKey)
        val (valid, extracted) = SecurityEngine.verifySignedEnvelope(signed, signingKey)
        assertTrue(valid)
        assertEquals("https://syqr.io", extracted)

        val tampered = signed.replace("syqr.io", "evil.tk")
        val (tamperedValid, _) = SecurityEngine.verifySignedEnvelope(tampered, signingKey)
        assertFalse(tamperedValid)

        val phishReport = SecurityEngine.analyzePayload("http://user:pass@192.168.1.5/login.tk")
        assertEquals(ThreatLevel.DANGEROUS, phishReport.threatLevel)

        val safeReport = SecurityEngine.analyzePayload("https://syqr.io/docs", isSigned = true, signatureValid = true)
        assertEquals(ThreatLevel.VERIFIED_SAFE, safeReport.threatLevel)
    }

    @Test
    fun `rate limiter and svg pdf exporters work cleanly`() {
        val limiter = AttemptRateLimiter(maxAttempts = 3, windowMs = 10_000L)
        assertTrue(limiter.allowAttempt("qr1", 1000))
        assertTrue(limiter.allowAttempt("qr1", 2000))
        assertTrue(limiter.allowAttempt("qr1", 3000))
        assertFalse(limiter.allowAttempt("qr1", 4000))
        assertTrue(limiter.allowAttempt("qr1", 15_000))

        val context = ApplicationProvider.getApplicationContext<Context>()
        val matrix = SyqrEncoder.encodeText("EXPORT-CHECK")
        val svg = SyqrRendererAndExporter.generateSvgString(matrix.modules, StudioRenderConfig(), isSyqr = true)
        assertTrue(svg.contains("<svg"))
        val svgFile = SyqrRendererAndExporter.exportSvgFile(context, svg, "test_export")
        assertTrue(svgFile.exists() && svgFile.length() > 100)

        val bmp = SyqrRendererAndExporter.renderSyqrBitmap(matrix, StudioRenderConfig(resolutionPx = 256))
        val pdfFile = SyqrRendererAndExporter.exportPdfFile(context, bmp, "Title", "Sub", "EXPORT-CHECK", "test_pdf")
        assertTrue(pdfFile.exists() && pdfFile.length() > 100)
    }
}
