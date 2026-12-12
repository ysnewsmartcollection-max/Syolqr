package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.export.CodeTechnology
import com.example.core.export.StudioRenderConfig
import com.example.core.export.SyqrRendererAndExporter
import com.example.core.qr.QrCodeType
import com.example.core.security.SecurityEngine
import com.example.core.syqr.SyqrDecodeResult
import com.example.core.syqr.SyqrDecoder
import com.example.core.syqr.SyqrEncoder
import com.example.core.syqr.SyqrSpec
import com.example.data.local.LocalSavedCodeEntity
import com.example.data.local.LocalScanHistoryEntity
import com.example.data.local.SyqrLocalDatabase
import com.example.ui.screens.AuthScreen
import com.example.ui.theme.SyqrTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SyqrUiAndIntegrationRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `auth screen renders starmoon identity and google sign in button`() {
        composeRule.setContent {
            SyqrTheme {
                AuthScreen(onAuthSuccess = {})
            }
        }
        composeRule.onNodeWithText("SYQR").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("ONE CODE – ALL POSSIBILITIES").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("google_sign_in_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `encrypted signed syqr starmoon bitmap full round trip succeeds`() {
        val original = "https://syqr.io/verified/order-9921"
        val signingKey = "syqr-org-hmac-key"
        val passphrase = "Moonlight#2026"

        val signed = SecurityEngine.signPayload(original, "issuer@syqr.io", signingKey)
        val encrypted = SecurityEngine.encryptPayload(signed, passphrase)

        val matrix = SyqrEncoder.encodeText(
            text = encrypted,
            eccLevel = SyqrSpec.EccLevel.HIGH,
            encrypted = true,
            signed = true,
            contentTypeCode = QrCodeType.WEBSITE.code
        )
        val bitmap = SyqrRendererAndExporter.renderSyqrBitmap(
            matrix = matrix,
            config = StudioRenderConfig(
                technology = CodeTechnology.SYQR_STARMOON,
                resolutionPx = 720,
                marginModules = 4
            )
        )

        val decoded = SyqrDecoder.decodeBitmap(bitmap)
        assertTrue("Expected Success decode, got $decoded", decoded is SyqrDecodeResult.Success)
        val ok = decoded as SyqrDecodeResult.Success
        assertTrue(ok.packet.encrypted)
        assertTrue(ok.packet.signed)

        val decrypted = SecurityEngine.decryptPayload(ok.packet.payloadText(), passphrase)
        assertTrue(decrypted.isSuccess)
        val (sigValid, extracted) = SecurityEngine.verifySignedEnvelope(decrypted.getOrThrow(), signingKey)
        assertTrue(sigValid)
        assertEquals(original, extracted)
    }

    @Test
    fun `room offline vault and scan history persistence works`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, SyqrLocalDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val codeDao = db.savedCodeDao()
            val scanDao = db.scanHistoryDao()

            val code = LocalSavedCodeEntity(
                id = "code_001",
                userId = "uid_1",
                title = "Studio Wifi",
                qrType = "WIFI",
                codeFormat = "SYQR_STARMOON",
                payload = "WIFI:T:WPA;S:SYQR;P:Moon2026;H:false;;",
                fgColorHex = "#00F0FF",
                bgColorHex = "#04060F",
                eccLevel = "MEDIUM",
                favorite = false,
                encrypted = false,
                signed = false,
                syncedToCloud = false,
                updatedAtMs = 1000L
            )
            codeDao.upsert(code)
            assertEquals(1, codeDao.getUnsynced("uid_1").size)
            codeDao.updateFavorite("code_001", true, 2000L)
            val savedList = codeDao.observeSavedCodes("uid_1").first()
            assertTrue(savedList.first().favorite)

            val scan = LocalScanHistoryEntity(
                id = "scan_001",
                userId = "uid_1",
                codeFormat = "SYQR Starmoon V1",
                qrType = "WEBSITE",
                rawPayload = "https://syqr.io",
                securitySummary = "HTTPS Verified",
                threatLevel = "INFO_SAFE",
                favorite = false,
                syncedToCloud = false,
                scannedAtMs = 3000L
            )
            scanDao.upsert(scan)
            assertEquals(1, scanDao.getUnsynced("uid_1").size)
            scanDao.updateFavorite("scan_001", true)
            assertTrue(scanDao.observeScanHistory("uid_1").first().first().favorite)
        } finally {
            db.close()
        }
    }
}
