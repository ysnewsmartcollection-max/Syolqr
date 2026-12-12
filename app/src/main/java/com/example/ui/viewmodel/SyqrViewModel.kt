package com.example.ui.viewmodel

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.export.CodeTechnology
import com.example.core.export.StudioRenderConfig
import com.example.core.export.SyqrRendererAndExporter
import com.example.core.qr.QrCodeType
import com.example.core.qr.QrPayloadBuilder
import com.example.core.qr.StandardQrEngine
import com.example.core.security.AttemptRateLimiter
import com.example.core.security.SecurityEngine
import com.example.core.security.SecurityReport
import com.example.core.syqr.SyqrDecodeResult
import com.example.core.syqr.SyqrDecoder
import com.example.core.syqr.SyqrEncoder
import com.example.core.syqr.SyqrMatrix
import com.example.core.syqr.SyqrSpec
import com.example.data.local.LocalSavedCodeEntity
import com.example.data.local.LocalScanHistoryEntity
import com.example.data.local.NetworkMonitor
import com.example.data.model.AdminSystemConfig
import com.example.data.model.AuditLogRecord
import com.example.data.model.DynamicQrRecord
import com.example.data.model.DynamicResolutionRecord
import com.example.data.model.ScanAnalyticsEvent
import com.example.data.model.SupportTicketRecord
import com.example.data.model.UserProfile
import com.example.data.remote.SyqrRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class GeneratedCodePreview(
    val title: String,
    val qrType: QrCodeType,
    val rawPayload: String,
    val encodedPayload: String,
    val technology: CodeTechnology,
    val eccLevel: SyqrSpec.EccLevel,
    val encrypted: Boolean,
    val signed: Boolean,
    val syqrMatrix: SyqrMatrix?,
    val bitmap: Bitmap,
    val svgModules: Array<BooleanArray>
)

data class ScanOutcome(
    val technologyLabel: String,
    val isSyqr: Boolean,
    val rawPayload: String,
    val securityReport: SecurityReport,
    val syqrVersion: String? = null,
    val syqrEcc: String? = null,
    val rotationDeg: Int = 0,
    val correctedBytes: Int = 0,
    val dynamicShortCode: String? = null,
    val dynamicResolution: DynamicResolutionRecord? = null,
    val multiCodesCount: Int = 1,
    val extraCodes: List<String> = emptyList(),
    val damagedMessage: String? = null
)

class SyqrViewModel(
    private val repository: SyqrRepository,
    networkMonitor: NetworkMonitor,
    private val currentUserId: String,
    private val currentUserEmail: String
) : ViewModel() {

    private val rateLimiter = AttemptRateLimiter(maxAttempts = 5, windowMs = 60_000L)

    val isOnline: StateFlow<Boolean> = networkMonitor.observeIsOnline()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

    val userProfile: StateFlow<UserProfile?> = repository.observeUserProfile(currentUserId)
        .catch { e ->
            if (e is CancellationException && unwrapFirestore(e) == null) throw e
            emit(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val savedCodes: StateFlow<List<LocalSavedCodeEntity>> = repository.observeLocalSavedCodes(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val scanHistory: StateFlow<List<LocalScanHistoryEntity>> = repository.observeLocalScanHistory(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val dynamicQrsState: StateFlow<UiState<List<DynamicQrRecord>>> = repository.observeOwnedDynamicQrs(currentUserId)
        .map<List<DynamicQrRecord>, UiState<List<DynamicQrRecord>>> { UiState.Success(it) }
        .catch { e ->
            val fs = unwrapFirestore(e)
            if (fs == null && e is CancellationException) throw e
            emit(UiState.Error((fs ?: e).message ?: "Failed to load dynamic QRs"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val sharedQrsState: StateFlow<UiState<List<DynamicQrRecord>>> = repository.observeSharedDynamicQrs(currentUserEmail)
        .map<List<DynamicQrRecord>, UiState<List<DynamicQrRecord>>> { UiState.Success(it) }
        .catch { e ->
            val fs = unwrapFirestore(e)
            if (fs == null && e is CancellationException) throw e
            emit(UiState.Error((fs ?: e).message ?: "Failed to load shared QRs"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val auditLogs: StateFlow<List<AuditLogRecord>> = repository.observeAuditLogs(currentUserId)
        .catch { e ->
            if (e is CancellationException && unwrapFirestore(e) == null) throw e
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val adminConfig: StateFlow<AdminSystemConfig> = repository.observeAdminConfig()
        .catch { e ->
            if (e is CancellationException && unwrapFirestore(e) == null) throw e
            emit(AdminSystemConfig())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), AdminSystemConfig())

    val isAdmin: Boolean
        get() = currentUserEmail.equals("ysnewsmartcollection@gmail.com", ignoreCase = true) ||
            userProfile.value?.role == "admin"

    val supportTickets: StateFlow<List<SupportTicketRecord>> =
        repository.observeSupportTickets(currentUserId, isAdmin)
            .catch { e ->
                if (e is CancellationException && unwrapFirestore(e) == null) throw e
                emit(emptyList())
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _studioConfig = MutableStateFlow(StudioRenderConfig())
    val studioConfig: StateFlow<StudioRenderConfig> = _studioConfig.asStateFlow()

    private val _currentPreview = MutableStateFlow<GeneratedCodePreview?>(null)
    val currentPreview: StateFlow<GeneratedCodePreview?> = _currentPreview.asStateFlow()

    private val _latestScan = MutableStateFlow<ScanOutcome?>(null)
    val latestScan: StateFlow<ScanOutcome?> = _latestScan.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _selectedAnalytics = MutableStateFlow<List<ScanAnalyticsEvent>>(emptyList())
    val selectedAnalytics: StateFlow<List<ScanAnalyticsEvent>> = _selectedAnalytics.asStateFlow()

    private val _adminUsers = MutableStateFlow<List<UserProfile>>(emptyList())
    val adminUsers: StateFlow<List<UserProfile>> = _adminUsers.asStateFlow()

    private val _adminAllQrs = MutableStateFlow<List<DynamicQrRecord>>(emptyList())
    val adminAllQrs: StateFlow<List<DynamicQrRecord>> = _adminAllQrs.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensureUserProfile()
        }
        isOnline
            .onEach { online ->
                if (online) {
                    repository.syncPendingOfflineRecords(currentUserId)
                }
            }
            .launchIn(viewModelScope)
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun clearLatestScan() {
        _latestScan.value = null
    }

    fun updateStudioConfig(newConfig: StudioRenderConfig) {
        _studioConfig.value = newConfig
        val existing = _currentPreview.value ?: return
        viewModelScope.launch {
            generateFromEncodedPayload(
                title = existing.title,
                qrType = existing.qrType,
                rawPayload = existing.rawPayload,
                encodedPayload = existing.encodedPayload,
                technology = newConfig.technology,
                eccLevel = existing.eccLevel,
                encrypted = existing.encrypted,
                signed = existing.signed,
                saveToLibrary = false
            )
        }
    }

    fun generateUniversalCode(
        title: String,
        qrType: QrCodeType,
        fieldValues: Map<String, String>,
        technology: CodeTechnology,
        eccLevel: SyqrSpec.EccLevel,
        encryptPassphrase: String,
        signWithIssuer: Boolean,
        signingSecret: String,
        saveToLibrary: Boolean = true
    ) {
        viewModelScope.launch {
            val built = QrPayloadBuilder.buildPayload(qrType, fieldValues)
            if (built.isFailure) {
                _statusBanner.value = built.exceptionOrNull()?.message ?: "Invalid input fields"
                return@launch
            }
            val raw = built.getOrThrow()
            var finalPayload = raw
            var signed = false
            var encrypted = false

            if (signWithIssuer && signingSecret.length >= 4) {
                finalPayload = SecurityEngine.signPayload(finalPayload, currentUserEmail.ifBlank { currentUserId }, signingSecret)
                signed = true
            }
            if (encryptPassphrase.length >= 4) {
                finalPayload = SecurityEngine.encryptPayload(finalPayload, encryptPassphrase)
                encrypted = true
            }

            _studioConfig.value = _studioConfig.value.copy(technology = technology)
            generateFromEncodedPayload(
                title = title.ifBlank { qrType.title },
                qrType = qrType,
                rawPayload = raw,
                encodedPayload = finalPayload,
                technology = technology,
                eccLevel = eccLevel,
                encrypted = encrypted,
                signed = signed,
                saveToLibrary = saveToLibrary
            )
        }
    }

    fun openSavedCodeInStudio(code: LocalSavedCodeEntity) {
        viewModelScope.launch {
            val tech = if (code.codeFormat == "STANDARD_QR") CodeTechnology.STANDARD_QR else CodeTechnology.SYQR_STARMOON
            val ecc = SyqrSpec.EccLevel.entries.firstOrNull { it.name == code.eccLevel } ?: SyqrSpec.EccLevel.MEDIUM
            val type = QrCodeType.entries.firstOrNull { it.name == code.qrType } ?: QrCodeType.TEXT
            _studioConfig.value = _studioConfig.value.copy(technology = tech)
            generateFromEncodedPayload(
                title = code.title,
                qrType = type,
                rawPayload = code.payload,
                encodedPayload = code.payload,
                technology = tech,
                eccLevel = ecc,
                encrypted = code.encrypted,
                signed = code.signed,
                saveToLibrary = false
            )
        }
    }

    fun generateDynamicCodePreview(qr: DynamicQrRecord) {
        viewModelScope.launch {
            val tech = if (qr.codeFormat == "STANDARD_QR") CodeTechnology.STANDARD_QR else CodeTechnology.SYQR_STARMOON
            val resolverPayload = "SYQR:DYN:${qr.shortCode}"
            _studioConfig.value = _studioConfig.value.copy(technology = tech)
            generateFromEncodedPayload(
                title = qr.title,
                qrType = QrCodeType.WEBSITE,
                rawPayload = resolverPayload,
                encodedPayload = resolverPayload,
                technology = tech,
                eccLevel = SyqrSpec.EccLevel.HIGH,
                encrypted = false,
                signed = qr.signatureHex.isNotEmpty(),
                saveToLibrary = false
            )
        }
    }

    private suspend fun generateFromEncodedPayload(
        title: String,
        qrType: QrCodeType,
        rawPayload: String,
        encodedPayload: String,
        technology: CodeTechnology,
        eccLevel: SyqrSpec.EccLevel,
        encrypted: Boolean,
        signed: Boolean,
        saveToLibrary: Boolean
    ) {
        try {
            val cfg = _studioConfig.value.copy(technology = technology)
            val result = withContext(Dispatchers.Default) {
                if (technology == CodeTechnology.SYQR_STARMOON) {
                    val matrix = SyqrEncoder.encodeText(
                        text = encodedPayload,
                        eccLevel = eccLevel,
                        encrypted = encrypted,
                        signed = signed,
                        contentTypeCode = qrType.code
                    )
                    val bmp = SyqrRendererAndExporter.renderSyqrBitmap(matrix, cfg)
                    Triple(matrix, bmp, matrix.modules)
                } else {
                    val zxingEcc = when (eccLevel) {
                        SyqrSpec.EccLevel.LOW -> ErrorCorrectionLevel.L
                        SyqrSpec.EccLevel.MEDIUM -> ErrorCorrectionLevel.M
                        SyqrSpec.EccLevel.QUARTILE -> ErrorCorrectionLevel.Q
                        SyqrSpec.EccLevel.HIGH -> ErrorCorrectionLevel.H
                    }
                    val std = StandardQrEngine.encodeMatrix(encodedPayload, zxingEcc)
                    val bmp = SyqrRendererAndExporter.renderStandardQrBitmap(std, cfg)
                    Triple(null, bmp, std.modules)
                }
            }
            _currentPreview.value = GeneratedCodePreview(
                title = title,
                qrType = qrType,
                rawPayload = rawPayload,
                encodedPayload = encodedPayload,
                technology = technology,
                eccLevel = eccLevel,
                encrypted = encrypted,
                signed = signed,
                syqrMatrix = result.first,
                bitmap = result.second,
                svgModules = result.third
            )
            if (saveToLibrary) {
                repository.saveStaticOrSyqrCode(
                    userId = currentUserId,
                    title = title,
                    qrType = qrType.name,
                    codeFormat = if (technology == CodeTechnology.STANDARD_QR) "STANDARD_QR" else "SYQR_STARMOON",
                    payload = encodedPayload,
                    fgColorHex = "#%06X".format(0xFFFFFF and cfg.fgColor),
                    bgColorHex = "#%06X".format(0xFFFFFF and cfg.bgColor),
                    eccLevel = eccLevel.name,
                    encrypted = encrypted,
                    signed = signed,
                    isOnline = isOnline.value
                )
                _statusBanner.value = "Generated & saved '$title'"
            }
        } catch (e: Exception) {
            _statusBanner.value = e.message ?: "Encoding failed"
        }
    }

    // --- SCANNING & DECODING ---

    fun decodeBitmapImage(bitmap: Bitmap) {
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.Default) {
                val qrResults = StandardQrEngine.decodeBitmap(bitmap)
                if (qrResults.isNotEmpty()) {
                    val primary = qrResults.first()
                    return@withContext buildScanOutcomeFromText(
                        rawText = primary.text,
                        techLabel = "Standard QR (ECC ${primary.eccLevel})",
                        isSyqr = false,
                        multiCount = qrResults.size,
                        extraCodes = qrResults.drop(1).map { it.text }
                    )
                }
                when (val syqrRes = SyqrDecoder.decodeBitmap(bitmap)) {
                    is SyqrDecodeResult.Success -> {
                        val pkt = syqrRes.packet
                        buildScanOutcomeFromText(
                            rawText = pkt.payloadText(),
                            techLabel = "SYQR Starmoon ${syqrRes.version.name}",
                            isSyqr = true,
                            syqrVer = syqrRes.version.name,
                            syqrEcc = syqrRes.eccLevel.label,
                            rotationDeg = syqrRes.rotationDegrees,
                            correctedBytes = syqrRes.correctedBytes,
                            isEncrypted = pkt.encrypted,
                            isSigned = pkt.signed
                        )
                    }
                    is SyqrDecodeResult.Damaged -> ScanOutcome(
                        technologyLabel = "SYQR Starmoon (Damaged)",
                        isSyqr = true,
                        rawPayload = "",
                        securityReport = SecurityEngine.analyzePayload(""),
                        syqrVersion = syqrRes.detectedVersion?.name,
                        rotationDeg = syqrRes.rotationDegrees,
                        damagedMessage = syqrRes.reason
                    )
                    is SyqrDecodeResult.Unsupported -> null
                }
            }
            if (outcome == null) {
                _statusBanner.value = "No readable QR or SYQR Starmoon code found in image."
            } else {
                processAndPublishScan(outcome)
            }
        }
    }

    fun onLiveFrameDecoded(yuvData: ByteArray, width: Int, height: Int) {
        if (_latestScan.value != null) return // Pause live overwrites while user inspects current scan
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.Default) {
                val qrResults = StandardQrEngine.decodeYuvFrame(yuvData, width, height)
                if (qrResults.isNotEmpty()) {
                    val primary = qrResults.first()
                    return@withContext buildScanOutcomeFromText(
                        rawText = primary.text,
                        techLabel = "Standard QR (ECC ${primary.eccLevel})",
                        isSyqr = false,
                        multiCount = qrResults.size,
                        extraCodes = qrResults.drop(1).map { it.text }
                    )
                }
                // Try center square luminance slice for SYQR Starmoon
                val side = minOf(width, height)
                val x0 = (width - side) / 2
                val y0 = (height - side) / 2
                val cropLum = IntArray(side * side)
                for (r in 0 until side) {
                    val srcOff = (y0 + r) * width + x0
                    val dstOff = r * side
                    for (c in 0 until side) {
                        cropLum[dstOff + c] = yuvData[srcOff + c].toInt() and 0xFF
                    }
                }
                when (val syqrRes = SyqrDecoder.decodeLuminance(cropLum, side, side)) {
                    is SyqrDecodeResult.Success -> {
                        val pkt = syqrRes.packet
                        buildScanOutcomeFromText(
                            rawText = pkt.payloadText(),
                            techLabel = "SYQR Starmoon ${syqrRes.version.name}",
                            isSyqr = true,
                            syqrVer = syqrRes.version.name,
                            syqrEcc = syqrRes.eccLevel.label,
                            rotationDeg = syqrRes.rotationDegrees,
                            correctedBytes = syqrRes.correctedBytes,
                            isEncrypted = pkt.encrypted,
                            isSigned = pkt.signed
                        )
                    }
                    else -> null
                }
            }
            if (outcome != null && _latestScan.value == null) {
                processAndPublishScan(outcome)
            }
        }
    }

    fun decodeManualPayloadText(rawText: String) {
        viewModelScope.launch {
            val outcome = buildScanOutcomeFromText(
                rawText = rawText.trim(),
                techLabel = if (rawText.startsWith("SYQR:DYN:")) "Dynamic SYQR Link" else "Decoded Payload",
                isSyqr = rawText.startsWith("SYQR:")
            )
            processAndPublishScan(outcome)
        }
    }

    private suspend fun processAndPublishScan(initial: ScanOutcome) {
        var resolvedOutcome = initial
        val shortCode = initial.dynamicShortCode
        if (shortCode != null && isOnline.value) {
            val consent = userProfile.value?.analyticsConsent ?: true
            val res = repository.resolveDynamicShortCode(shortCode, consent)
            if (res.isSuccess) {
                val dyn = res.getOrThrow()
                val expired = dyn.expiresAtEpochMs > 0L && dyn.expiresAtEpochMs < System.currentTimeMillis()
                val report = when {
                    !dyn.active -> SecurityEngine.analyzePayload(dyn.destinationUrl).copy(
                        summary = "Dynamic QR Deactivated",
                        findings = listOf("Owner has paused or deactivated this Dynamic QR code.")
                    )
                    expired -> SecurityEngine.analyzePayload(dyn.destinationUrl).copy(
                        summary = "Dynamic QR Expired",
                        findings = listOf("This Dynamic QR passed its configured expiration date.")
                    )
                    else -> SecurityEngine.analyzePayload(dyn.destinationUrl)
                }
                resolvedOutcome = initial.copy(
                    dynamicResolution = dyn,
                    rawPayload = if (!dyn.passwordProtected && dyn.active && !expired) dyn.destinationUrl else initial.rawPayload,
                    securityReport = report
                )
            }
        }

        _latestScan.value = resolvedOutcome
        if (resolvedOutcome.damagedMessage == null && resolvedOutcome.rawPayload.isNotBlank()) {
            repository.recordScan(
                userId = currentUserId,
                codeFormat = resolvedOutcome.technologyLabel,
                qrType = inferTypeName(resolvedOutcome.rawPayload),
                rawPayload = resolvedOutcome.rawPayload,
                securitySummary = resolvedOutcome.securityReport.summary,
                threatLevel = resolvedOutcome.securityReport.threatLevel.name,
                isOnline = isOnline.value
            )
        }
    }

    fun verifyDynamicPassword(shortCode: String, enteredPassword: String): Result<String> {
        if (!rateLimiter.allowAttempt(shortCode)) {
            return Result.failure(IllegalStateException("Too many attempts. Please wait 60 seconds before retrying."))
        }
        val dyn = _latestScan.value?.dynamicResolution
            ?: return Result.failure(IllegalStateException("No dynamic record loaded"))
        val enteredHash = SecurityEngine.sha256Hex(enteredPassword)
        return if (enteredHash == dyn.passwordHash) {
            _latestScan.value = _latestScan.value?.copy(
                rawPayload = dyn.destinationUrl,
                dynamicResolution = dyn.copy(passwordProtected = false),
                securityReport = SecurityEngine.analyzePayload(dyn.destinationUrl)
            )
            Result.success(dyn.destinationUrl)
        } else {
            val rem = rateLimiter.remainingAttempts(shortCode)
            Result.failure(IllegalArgumentException("Incorrect password ($rem attempts remaining)"))
        }
    }

    fun decryptScannedSyqr(passphrase: String): Result<String> {
        val current = _latestScan.value ?: return Result.failure(IllegalStateException("No active scan"))
        val decrypted = SecurityEngine.decryptPayload(current.rawPayload, passphrase)
        if (decrypted.isSuccess) {
            val plain = decrypted.getOrThrow()
            _latestScan.value = current.copy(
                rawPayload = plain,
                securityReport = SecurityEngine.analyzePayload(plain, isEncrypted = false)
            )
        }
        return decrypted
    }

    fun verifyScannedSignature(signingSecret: String): Boolean {
        val current = _latestScan.value ?: return false
        val (valid, inner) = SecurityEngine.verifySignedEnvelope(current.rawPayload, signingSecret)
        val payloadToUse = inner ?: current.rawPayload
        _latestScan.value = current.copy(
            rawPayload = payloadToUse,
            securityReport = SecurityEngine.analyzePayload(
                rawPayload = payloadToUse,
                isSigned = true,
                signatureValid = valid
            )
        )
        return valid
    }

    private fun buildScanOutcomeFromText(
        rawText: String,
        techLabel: String,
        isSyqr: Boolean,
        syqrVer: String? = null,
        syqrEcc: String? = null,
        rotationDeg: Int = 0,
        correctedBytes: Int = 0,
        isEncrypted: Boolean = rawText.startsWith("SYQR-ENC1:"),
        isSigned: Boolean = rawText.contains("\"syqr_sig\""),
        multiCount: Int = 1,
        extraCodes: List<String> = emptyList()
    ): ScanOutcome {
        val shortCode = if (rawText.startsWith("SYQR:DYN:")) {
            rawText.removePrefix("SYQR:DYN:").trim()
        } else null
        val report = SecurityEngine.analyzePayload(
            rawPayload = rawText,
            isSigned = isSigned,
            signatureValid = null,
            isEncrypted = isEncrypted
        )
        return ScanOutcome(
            technologyLabel = techLabel,
            isSyqr = isSyqr,
            rawPayload = rawText,
            securityReport = report,
            syqrVersion = syqrVer,
            syqrEcc = syqrEcc,
            rotationDeg = rotationDeg,
            correctedBytes = correctedBytes,
            dynamicShortCode = shortCode,
            multiCodesCount = multiCount,
            extraCodes = extraCodes
        )
    }

    private fun inferTypeName(payload: String): String {
        val p = payload.lowercase()
        return when {
            p.startsWith("syqr:dyn:") -> "DYNAMIC"
            p.startsWith("upi://") -> "UPI_PAYMENT"
            p.startsWith("wifi:") -> "WIFI"
            p.startsWith("begin:vcard") -> "CONTACT"
            p.startsWith("begin:vcalendar") -> "EVENT"
            p.startsWith("tel:") -> "MOBILE"
            p.startsWith("mailto:") -> "EMAIL"
            p.startsWith("geo:") -> "GPS_LOCATION"
            p.startsWith("https://wa.me") -> "WHATSAPP"
            p.startsWith("http://") || p.startsWith("https://") -> "WEBSITE"
            else -> "TEXT"
        }
    }

    // --- CLOUD DYNAMIC QR & LIBRARY ACTIONS ---

    fun createDynamicQr(
        title: String,
        category: String,
        codeFormat: String,
        destinationUrl: String,
        businessName: String,
        contactPhone: String,
        contactEmail: String,
        campaignName: String,
        expiresDays: Int,
        passwordPlain: String,
        sharedEmailsCsv: String
    ) {
        viewModelScope.launch {
            if (!isOnline.value) {
                _statusBanner.value = "Online connection required to register a Dynamic QR."
                return@launch
            }
            val expiresAt = if (expiresDays > 0) System.currentTimeMillis() + expiresDays * 86_400_000L else 0L
            val shared = sharedEmailsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            val res = repository.createDynamicQr(
                title, category, codeFormat, destinationUrl,
                businessName, contactPhone, contactEmail, campaignName,
                expiresAt, passwordPlain, shared
            )
            if (res.isSuccess) {
                val created = res.getOrThrow()
                generateDynamicCodePreview(created)
                _statusBanner.value = "Dynamic QR '${created.shortCode}' live!"
            } else {
                _statusBanner.value = res.exceptionOrNull()?.message ?: "Failed to create Dynamic QR"
            }
        }
    }

    fun updateDynamicQr(
        qr: DynamicQrRecord,
        newTitle: String,
        newDest: String,
        newBusiness: String,
        newPhone: String,
        newEmail: String,
        newCampaign: String,
        active: Boolean,
        expiresDays: Int,
        newPasswordPlain: String?,
        sharedCsv: String
    ) {
        viewModelScope.launch {
            val expiresAt = when {
                expiresDays == 0 -> 0L
                expiresDays > 0 -> System.currentTimeMillis() + expiresDays * 86_400_000L
                else -> qr.expiresAtEpochMs
            }
            val shared = sharedCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            val res = repository.updateDynamicQr(
                qr, newTitle, newDest, newBusiness, newPhone, newEmail,
                newCampaign, active, expiresAt, newPasswordPlain, shared
            )
            _statusBanner.value = if (res.isSuccess) "Dynamic QR updated remotely" else res.exceptionOrNull()?.message
        }
    }

    fun deleteDynamicQr(qr: DynamicQrRecord) {
        viewModelScope.launch {
            val res = repository.deleteDynamicQr(qr)
            _statusBanner.value = if (res.isSuccess) "Deleted '${qr.title}'" else res.exceptionOrNull()?.message
        }
    }

    fun loadAnalyticsForQr(qrId: String) {
        viewModelScope.launch {
            val res = repository.fetchAnalyticsForQr(qrId)
            if (res.isSuccess) {
                _selectedAnalytics.value = res.getOrThrow()
            } else {
                _statusBanner.value = res.exceptionOrNull()?.message ?: "Failed to load analytics"
            }
        }
    }

    fun toggleSavedFavorite(code: LocalSavedCodeEntity) {
        viewModelScope.launch {
            repository.toggleSavedFavorite(currentUserId, code.id, !code.favorite, isOnline.value)
        }
    }

    fun deleteSavedCode(code: LocalSavedCodeEntity) {
        viewModelScope.launch {
            repository.deleteSavedCode(currentUserId, code.id, isOnline.value)
        }
    }

    fun toggleScanFavorite(scan: LocalScanHistoryEntity) {
        viewModelScope.launch {
            repository.toggleScanFavorite(currentUserId, scan.id, !scan.favorite, isOnline.value)
        }
    }

    fun updateProfile(displayName: String, analyticsConsent: Boolean) {
        viewModelScope.launch {
            val res = repository.updateProfilePreferences(displayName, analyticsConsent)
            _statusBanner.value = if (res.isSuccess) "Profile updated" else res.exceptionOrNull()?.message
        }
    }

    fun submitSupportTicket(subject: String, message: String) {
        viewModelScope.launch {
            val res = repository.submitSupportTicket(subject, message)
            _statusBanner.value = if (res.isSuccess) "Support ticket submitted" else res.exceptionOrNull()?.message
        }
    }

    // --- ADMIN ACTIONS ---

    fun loadAdminDashboardData() {
        if (!isAdmin) return
        viewModelScope.launch {
            repository.adminFetchAllUsers().onSuccess { _adminUsers.value = it }
            repository.adminFetchAllDynamicQrs().onSuccess { _adminAllQrs.value = it }
        }
    }

    fun adminUpdateUserPlan(targetUid: String, plan: String) {
        viewModelScope.launch {
            val res = repository.adminUpdateUserPlan(targetUid, plan)
            if (res.isSuccess) {
                loadAdminDashboardData()
                _statusBanner.value = "Updated plan to $plan"
            } else {
                _statusBanner.value = res.exceptionOrNull()?.message
            }
        }
    }

    fun adminSaveSystemConfig(config: AdminSystemConfig) {
        viewModelScope.launch {
            val res = repository.adminSaveSystemConfig(config)
            _statusBanner.value = if (res.isSuccess) "System config published" else res.exceptionOrNull()?.message
        }
    }

    fun adminReplyTicket(ticketId: String, status: String, reply: String) {
        viewModelScope.launch {
            val res = repository.adminReplySupportTicket(ticketId, status, reply)
            _statusBanner.value = if (res.isSuccess) "Ticket updated" else res.exceptionOrNull()?.message
        }
    }

    private fun unwrapFirestore(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
}
