package com.example.data.remote

import android.os.Build
import com.example.core.security.SecurityEngine
import com.example.data.local.LocalSavedCodeDao
import com.example.data.local.LocalSavedCodeEntity
import com.example.data.local.LocalScanHistoryDao
import com.example.data.local.LocalScanHistoryEntity
import com.example.data.model.AdminSystemConfig
import com.example.data.model.AuditLogRecord
import com.example.data.model.CloudScanRecord
import com.example.data.model.DynamicQrRecord
import com.example.data.model.DynamicResolutionRecord
import com.example.data.model.SavedCodeRecord
import com.example.data.model.ScanAnalyticsEvent
import com.example.data.model.SupportTicketRecord
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Locale
import java.util.UUID

class SyqrRepository(
    private val db: FirebaseFirestore,
    private val savedCodeDao: LocalSavedCodeDao,
    private val scanHistoryDao: LocalScanHistoryDao,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing cloud records.")

    // --- USER PROFILE ---

    suspend fun ensureUserProfile(): Result<UserProfile> = runCatchingFirestore(OperationType.WRITE, "users") {
        val user = auth.currentUser ?: error("Not signed in")
        val uid = user.uid
        val ref = db.collection("users").document(uid)
        val snap = ref.get().await()
        if (snap.exists()) {
            snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: UserProfile(id = uid, userId = uid, displayName = user.displayName ?: "SYQR User", email = user.email ?: "user@syqr.io")
        } else {
            val display = (user.displayName?.takeIf { it.isNotBlank() } ?: "SYQR User").take(80)
            val email = (user.email?.takeIf { it.isNotBlank() } ?: "$uid@syqr.local").take(160)
            val payload = mapOf(
                "userId" to uid,
                "displayName" to display,
                "email" to email,
                "role" to "user",
                "plan" to "free",
                "analyticsConsent" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            UserProfile(id = uid, userId = uid, displayName = display, email = email, role = "user", plan = "free", analyticsConsent = true)
        }
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        require(uid == userId) { "UID mismatch" }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { it.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { e -> handleStreamError(e, OperationType.GET, path, uid) }
        )
    }

    suspend fun updateProfilePreferences(displayName: String, analyticsConsent: Boolean): Result<Unit> =
        runCatchingFirestore(OperationType.UPDATE, "users") {
            val uid = requireUserId()
            val cleanName = displayName.trim().take(80)
            require(cleanName.isNotEmpty()) { "Display name cannot be empty" }
            db.collection("users").document(uid).update(
                mapOf(
                    "displayName" to cleanName,
                    "analyticsConsent" to analyticsConsent,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

    // --- OFFLINE + CLOUD SAVED CODES ---

    fun observeLocalSavedCodes(userId: String): Flow<List<LocalSavedCodeEntity>> =
        savedCodeDao.observeSavedCodes(userId)

    fun observeCloudSavedCodes(userId: String): Flow<List<SavedCodeRecord>> = flow {
        val uid = requireUserId()
        require(uid == userId)
        val path = "users/$uid/saved_codes"
        emitAll(
            db.collection("users").document(uid).collection("saved_codes")
                .snapshots()
                .map { snap -> snap.toObjects(SavedCodeRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { e -> handleStreamError(e, OperationType.LIST, path, uid) }
        )
    }

    suspend fun saveStaticOrSyqrCode(
        userId: String,
        title: String,
        qrType: String,
        codeFormat: String,
        payload: String,
        fgColorHex: String,
        bgColorHex: String,
        eccLevel: String,
        encrypted: Boolean,
        signed: Boolean,
        isOnline: Boolean
    ): Result<String> {
        val cleanTitle = title.trim().ifEmpty { "$qrType Code" }.take(120)
        val id = "code_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val now = System.currentTimeMillis()
        val local = LocalSavedCodeEntity(
            id = id,
            userId = userId,
            title = cleanTitle,
            qrType = qrType.take(40),
            codeFormat = codeFormat,
            payload = payload.take(4000),
            fgColorHex = fgColorHex.take(12),
            bgColorHex = bgColorHex.take(12),
            eccLevel = eccLevel.take(20),
            favorite = false,
            encrypted = encrypted,
            signed = signed,
            syncedToCloud = false,
            updatedAtMs = now
        )
        savedCodeDao.upsert(local)

        if (isOnline && auth.currentUser?.uid == userId) {
            val cloudRes = pushSavedCodeToFirestore(local)
            if (cloudRes.isSuccess) {
                savedCodeDao.upsert(local.copy(syncedToCloud = true))
            }
        }
        return Result.success(id)
    }

    private suspend fun pushSavedCodeToFirestore(local: LocalSavedCodeEntity): Result<Unit> =
        runCatchingFirestore(OperationType.CREATE, "users/${local.userId}/saved_codes/${local.id}") {
            val uid = requireUserId()
            check(uid == local.userId)
            val data = mapOf(
                "userId" to uid,
                "title" to local.title,
                "qrType" to local.qrType,
                "codeFormat" to local.codeFormat,
                "payload" to local.payload,
                "fgColorHex" to local.fgColorHex,
                "bgColorHex" to local.bgColorHex,
                "eccLevel" to local.eccLevel,
                "favorite" to local.favorite,
                "encrypted" to local.encrypted,
                "signed" to local.signed,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("users").document(uid).collection("saved_codes").document(local.id)
                .set(data).await()
        }

    suspend fun toggleSavedFavorite(userId: String, codeId: String, favorite: Boolean, isOnline: Boolean) {
        savedCodeDao.updateFavorite(codeId, favorite, System.currentTimeMillis())
        if (isOnline && auth.currentUser?.uid == userId) {
            runCatchingFirestore(OperationType.UPDATE, "users/$userId/saved_codes/$codeId") {
                db.collection("users").document(userId).collection("saved_codes").document(codeId)
                    .update(mapOf("favorite" to favorite, "updatedAt" to FieldValue.serverTimestamp()))
                    .await()
            }
        }
    }

    suspend fun deleteSavedCode(userId: String, codeId: String, isOnline: Boolean) {
        savedCodeDao.deleteById(codeId)
        if (isOnline && auth.currentUser?.uid == userId) {
            runCatchingFirestore(OperationType.DELETE, "users/$userId/saved_codes/$codeId") {
                db.collection("users").document(userId).collection("saved_codes").document(codeId).delete().await()
            }
        }
    }

    // --- OFFLINE + CLOUD SCAN HISTORY ---

    fun observeLocalScanHistory(userId: String): Flow<List<LocalScanHistoryEntity>> =
        scanHistoryDao.observeScanHistory(userId)

    suspend fun recordScan(
        userId: String,
        codeFormat: String,
        qrType: String,
        rawPayload: String,
        securitySummary: String,
        threatLevel: String,
        isOnline: Boolean
    ): String {
        val id = "scan_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val entity = LocalScanHistoryEntity(
            id = id,
            userId = userId,
            codeFormat = codeFormat.take(40),
            qrType = qrType.take(40),
            rawPayload = rawPayload.take(4000),
            securitySummary = securitySummary.take(120),
            threatLevel = threatLevel.take(30),
            favorite = false,
            syncedToCloud = false,
            scannedAtMs = System.currentTimeMillis()
        )
        scanHistoryDao.upsert(entity)
        if (isOnline && auth.currentUser?.uid == userId) {
            val res = pushScanToFirestore(entity)
            if (res.isSuccess) {
                scanHistoryDao.upsert(entity.copy(syncedToCloud = true))
            }
        }
        return id
    }

    private suspend fun pushScanToFirestore(scan: LocalScanHistoryEntity): Result<Unit> =
        runCatchingFirestore(OperationType.CREATE, "users/${scan.userId}/scan_history/${scan.id}") {
            val uid = requireUserId()
            check(uid == scan.userId)
            val data = mapOf(
                "userId" to uid,
                "codeFormat" to scan.codeFormat,
                "qrType" to scan.qrType,
                "rawPayload" to scan.rawPayload,
                "securitySummary" to scan.securitySummary,
                "threatLevel" to scan.threatLevel,
                "favorite" to scan.favorite,
                "scannedAt" to FieldValue.serverTimestamp()
            )
            db.collection("users").document(uid).collection("scan_history").document(scan.id)
                .set(data).await()
        }

    suspend fun toggleScanFavorite(userId: String, scanId: String, favorite: Boolean, isOnline: Boolean) {
        scanHistoryDao.updateFavorite(scanId, favorite)
        if (isOnline && auth.currentUser?.uid == userId) {
            runCatchingFirestore(OperationType.UPDATE, "users/$userId/scan_history/$scanId") {
                db.collection("users").document(userId).collection("scan_history").document(scanId)
                    .update(mapOf("favorite" to favorite)).await()
            }
        }
    }

    suspend fun syncPendingOfflineRecords(userId: String) {
        if (auth.currentUser?.uid != userId) return
        val unsyncedCodes = savedCodeDao.getUnsynced(userId)
        for (code in unsyncedCodes) {
            if (pushSavedCodeToFirestore(code).isSuccess) {
                savedCodeDao.upsert(code.copy(syncedToCloud = true))
            }
        }
        val unsyncedScans = scanHistoryDao.getUnsynced(userId)
        for (scan in unsyncedScans) {
            if (pushScanToFirestore(scan).isSuccess) {
                scanHistoryDao.upsert(scan.copy(syncedToCloud = true))
            }
        }
    }

    // --- DYNAMIC QR MANAGEMENT & RESOLUTION ---

    fun observeOwnedDynamicQrs(userId: String): Flow<List<DynamicQrRecord>> = flow {
        val uid = requireUserId()
        require(uid == userId)
        val path = "dynamic_qrs"
        emitAll(
            db.collection("dynamic_qrs")
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snap -> snap.toObjects(DynamicQrRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { e -> handleStreamError(e, OperationType.LIST, path, uid) }
        )
    }

    fun observeSharedDynamicQrs(userEmail: String): Flow<List<DynamicQrRecord>> = flow {
        val uid = requireUserId()
        val user = auth.currentUser
        val tokenEmail = user?.email ?: userEmail
        if (tokenEmail.isBlank() || user?.isEmailVerified != true) {
            emit(emptyList())
            return@flow
        }
        val path = "dynamic_qrs"
        emitAll(
            db.collection("dynamic_qrs")
                .whereArrayContains("sharedWithEmails", tokenEmail)
                .snapshots()
                .map { snap -> snap.toObjects(DynamicQrRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { e -> handleStreamError(e, OperationType.LIST, path, uid) }
        )
    }

    suspend fun createDynamicQr(
        title: String,
        category: String,
        codeFormat: String,
        destinationUrl: String,
        businessName: String,
        contactPhone: String,
        contactEmail: String,
        campaignName: String,
        expiresAtEpochMs: Long,
        passwordPlain: String,
        sharedWithEmails: List<String>
    ): Result<DynamicQrRecord> = runCatchingFirestore(OperationType.CREATE, "dynamic_qrs") {
        val uid = requireUserId()
        val cleanTitle = title.trim().take(120)
        val cleanDest = destinationUrl.trim().take(1000)
        require(cleanTitle.isNotEmpty()) { "Title is required" }
        require(cleanDest.isNotEmpty()) { "Destination link or payload is required" }

        val qrId = "dqr_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        val shortCode = "syqr_${UUID.randomUUID().toString().replace("-", "").take(8)}"
        val passProtected = passwordPlain.isNotBlank()
        val passHash = if (passProtected) SecurityEngine.sha256Hex(passwordPlain) else ""
        val cleanShared = sharedWithEmails.map { it.trim().lowercase() }.filter { it.contains("@") }.distinct().take(10)
        val sigHex = SecurityEngine.sha256Hex("$uid|$shortCode|$cleanDest")

        val batch = db.batch()
        val qrRef = db.collection("dynamic_qrs").document(qrId)
        val resRef = db.collection("dynamic_resolutions").document(shortCode)

        val qrData = mapOf(
            "userId" to uid,
            "shortCode" to shortCode,
            "title" to cleanTitle,
            "category" to category.take(40),
            "codeFormat" to codeFormat,
            "destinationUrl" to cleanDest,
            "businessName" to businessName.trim().take(120),
            "contactPhone" to contactPhone.trim().take(40),
            "contactEmail" to contactEmail.trim().take(120),
            "campaignName" to campaignName.trim().take(80),
            "active" to true,
            "expiresAtEpochMs" to expiresAtEpochMs.coerceAtLeast(0L),
            "passwordProtected" to passProtected,
            "passwordHash" to passHash,
            "scanCount" to 0L,
            "sharedWithEmails" to cleanShared,
            "signatureHex" to sigHex,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        val resData = mapOf(
            "qrId" to qrId,
            "ownerId" to uid,
            "title" to cleanTitle,
            "destinationUrl" to cleanDest,
            "businessName" to businessName.trim().take(120),
            "contactPhone" to contactPhone.trim().take(40),
            "contactEmail" to contactEmail.trim().take(120),
            "campaignName" to campaignName.trim().take(80),
            "active" to true,
            "expiresAtEpochMs" to expiresAtEpochMs.coerceAtLeast(0L),
            "passwordProtected" to passProtected,
            "passwordHash" to passHash,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        batch.set(qrRef, qrData)
        batch.set(resRef, resData)
        batch.commit().await()

        logAudit("CREATE_DYNAMIC_QR", qrId, "Created $shortCode -> $cleanDest", "INFO")

        DynamicQrRecord(
            id = qrId,
            userId = uid,
            shortCode = shortCode,
            title = cleanTitle,
            category = category,
            codeFormat = codeFormat,
            destinationUrl = cleanDest,
            businessName = businessName,
            contactPhone = contactPhone,
            contactEmail = contactEmail,
            campaignName = campaignName,
            active = true,
            expiresAtEpochMs = expiresAtEpochMs,
            passwordProtected = passProtected,
            passwordHash = passHash,
            scanCount = 0L,
            sharedWithEmails = cleanShared,
            signatureHex = sigHex
        )
    }

    suspend fun updateDynamicQr(
        qr: DynamicQrRecord,
        newTitle: String,
        newDestination: String,
        newBusinessName: String,
        newContactPhone: String,
        newContactEmail: String,
        newCampaign: String,
        newActive: Boolean,
        newExpiresAtEpochMs: Long,
        newPasswordPlain: String?,
        newSharedEmails: List<String>
    ): Result<Unit> = runCatchingFirestore(OperationType.UPDATE, "dynamic_qrs/${qr.id}") {
        val uid = requireUserId()
        val cleanTitle = newTitle.trim().take(120)
        val cleanDest = newDestination.trim().take(1000)
        require(cleanTitle.isNotEmpty() && cleanDest.isNotEmpty()) { "Title and destination are required" }

        val passProtected = if (newPasswordPlain == null) qr.passwordProtected else newPasswordPlain.isNotBlank()
        val passHash = when {
            newPasswordPlain == null -> qr.passwordHash
            newPasswordPlain.isBlank() -> ""
            else -> SecurityEngine.sha256Hex(newPasswordPlain)
        }
        val cleanShared = newSharedEmails.map { it.trim().lowercase() }.filter { it.contains("@") }.distinct().take(10)
        val sigHex = SecurityEngine.sha256Hex("${qr.userId}|${qr.shortCode}|$cleanDest")

        val batch = db.batch()
        batch.update(
            db.collection("dynamic_qrs").document(qr.id),
            mapOf(
                "title" to cleanTitle,
                "destinationUrl" to cleanDest,
                "businessName" to newBusinessName.trim().take(120),
                "contactPhone" to newContactPhone.trim().take(40),
                "contactEmail" to newContactEmail.trim().take(120),
                "campaignName" to newCampaign.trim().take(80),
                "active" to newActive,
                "expiresAtEpochMs" to newExpiresAtEpochMs.coerceAtLeast(0L),
                "passwordProtected" to passProtected,
                "passwordHash" to passHash,
                "sharedWithEmails" to cleanShared,
                "signatureHex" to sigHex,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.update(
            db.collection("dynamic_resolutions").document(qr.shortCode),
            mapOf(
                "title" to cleanTitle,
                "destinationUrl" to cleanDest,
                "businessName" to newBusinessName.trim().take(120),
                "contactPhone" to newContactPhone.trim().take(40),
                "contactEmail" to newContactEmail.trim().take(120),
                "campaignName" to newCampaign.trim().take(80),
                "active" to newActive,
                "expiresAtEpochMs" to newExpiresAtEpochMs.coerceAtLeast(0L),
                "passwordProtected" to passProtected,
                "passwordHash" to passHash,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
        logAudit("UPDATE_DYNAMIC_QR", qr.id, "Updated ${qr.shortCode} (active=$newActive)", "INFO")
    }

    suspend fun deleteDynamicQr(qr: DynamicQrRecord): Result<Unit> =
        runCatchingFirestore(OperationType.DELETE, "dynamic_qrs/${qr.id}") {
            requireUserId()
            val batch = db.batch()
            batch.delete(db.collection("dynamic_qrs").document(qr.id))
            batch.delete(db.collection("dynamic_resolutions").document(qr.shortCode))
            batch.commit().await()
            logAudit("DELETE_DYNAMIC_QR", qr.id, "Deleted ${qr.shortCode}", "WARN")
        }

    suspend fun resolveDynamicShortCode(
        shortCode: String,
        analyticsConsent: Boolean
    ): Result<DynamicResolutionRecord> = runCatchingFirestore(OperationType.GET, "dynamic_resolutions/$shortCode") {
        val uid = requireUserId()
        val snap = db.collection("dynamic_resolutions").document(shortCode).get().await()
        val record = snap.toObject(DynamicResolutionRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?: throw NoSuchElementException("Dynamic QR '$shortCode' not found")

        // Record scan increment + consented telemetry asynchronously in a best-effort call
        if (record.active && (record.expiresAtEpochMs == 0L || record.expiresAtEpochMs > System.currentTimeMillis())) {
            try {
                db.collection("dynamic_qrs").document(record.qrId)
                    .update(
                        mapOf(
                            "scanCount" to FieldValue.increment(1),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                val eventId = "evt_${UUID.randomUUID().toString().replace("-", "").take(14)}"
                val eventData = mapOf(
                    "ownerId" to record.ownerId,
                    "scannerUid" to uid,
                    "deviceModel" to if (analyticsConsent) "${Build.MANUFACTURER} ${Build.MODEL}".take(80) else "Redacted",
                    "osVersion" to if (analyticsConsent) "Android ${Build.VERSION.RELEASE}".take(40) else "Redacted",
                    "regionLabel" to if (analyticsConsent) Locale.getDefault().displayCountry.ifBlank { "Global" }.take(80) else "Withheld",
                    "consentGranted" to analyticsConsent,
                    "scannedAt" to FieldValue.serverTimestamp()
                )
                db.collection("dynamic_qrs").document(record.qrId)
                    .collection("analytics").document(eventId)
                    .set(eventData).await()
            } catch (_: Exception) {
                // Non-fatal analytics write failure should never block resolution
            }
        }
        record
    }

    suspend fun fetchAnalyticsForQr(qrId: String): Result<List<ScanAnalyticsEvent>> =
        runCatchingFirestore(OperationType.LIST, "dynamic_qrs/$qrId/analytics") {
            val uid = requireUserId()
            val snap = db.collection("dynamic_qrs").document(qrId).collection("analytics")
                .whereEqualTo("ownerId", uid)
                .get()
                .await()
            snap.toObjects(ScanAnalyticsEvent::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }

    // --- AUDIT LOGS & SUPPORT ---

    fun observeAuditLogs(userId: String): Flow<List<AuditLogRecord>> = flow {
        val uid = requireUserId()
        require(uid == userId)
        val path = "audit_logs"
        emitAll(
            db.collection("audit_logs")
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snap -> snap.toObjects(AuditLogRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { e -> handleStreamError(e, OperationType.LIST, path, uid) }
        )
    }

    suspend fun logAudit(action: String, targetId: String, details: String, severity: String = "INFO") {
        val uid = auth.currentUser?.uid ?: return
        val id = "log_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        runCatchingFirestore(OperationType.CREATE, "audit_logs/$id") {
            db.collection("audit_logs").document(id).set(
                mapOf(
                    "userId" to uid,
                    "action" to action.take(80),
                    "targetId" to targetId.take(128),
                    "details" to details.take(400),
                    "severity" to severity,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    fun observeSupportTickets(userId: String, isAdminUser: Boolean): Flow<List<SupportTicketRecord>> = flow {
        val uid = requireUserId()
        require(uid == userId)
        val path = "support_tickets"
        val query: Query = if (isAdminUser) {
            db.collection("support_tickets")
        } else {
            db.collection("support_tickets").whereEqualTo("userId", uid)
        }
        emitAll(
            query.snapshots()
                .map { snap -> snap.toObjects(SupportTicketRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { e -> handleStreamError(e, OperationType.LIST, path, uid) }
        )
    }

    suspend fun submitSupportTicket(subject: String, message: String): Result<Unit> =
        runCatchingFirestore(OperationType.CREATE, "support_tickets") {
            val user = auth.currentUser ?: error("Must be signed in")
            val id = "tkt_${UUID.randomUUID().toString().replace("-", "").take(14)}"
            val cleanSub = subject.trim().take(140)
            val cleanMsg = message.trim().take(1500)
            require(cleanSub.length >= 2 && cleanMsg.length >= 2) { "Subject and message must be at least 2 characters" }
            db.collection("support_tickets").document(id).set(
                mapOf(
                    "userId" to user.uid,
                    "userEmail" to (user.email ?: "user@syqr.local").take(160),
                    "subject" to cleanSub,
                    "message" to cleanMsg,
                    "status" to "OPEN",
                    "adminReply" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

    // --- ADMIN OPERATIONS (RBAC ENFORCED BY FIRESTORE RULES) ---

    fun observeAdminConfig(): Flow<AdminSystemConfig> = flow {
        val uid = requireUserId()
        val path = "admin_config/global"
        emitAll(
            db.collection("admin_config").document("global")
                .snapshots()
                .map { snap ->
                    snap.toObject(AdminSystemConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: AdminSystemConfig()
                }
                .catch { e -> handleStreamError(e, OperationType.GET, path, uid) }
        )
    }

    suspend fun adminFetchAllUsers(): Result<List<UserProfile>> =
        runCatchingFirestore(OperationType.LIST, "users") {
            requireUserId()
            db.collection("users").get().await()
                .toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }

    suspend fun adminFetchAllDynamicQrs(): Result<List<DynamicQrRecord>> =
        runCatchingFirestore(OperationType.LIST, "dynamic_qrs") {
            requireUserId()
            db.collection("dynamic_qrs").get().await()
                .toObjects(DynamicQrRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }

    suspend fun adminUpdateUserPlan(targetUid: String, newPlan: String): Result<Unit> =
        runCatchingFirestore(OperationType.UPDATE, "users/$targetUid") {
            requireUserId()
            db.collection("users").document(targetUid).update(
                mapOf("plan" to newPlan, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
        }

    suspend fun adminSaveSystemConfig(config: AdminSystemConfig): Result<Unit> =
        runCatchingFirestore(OperationType.WRITE, "admin_config/global") {
            requireUserId()
            db.collection("admin_config").document("global").set(
                mapOf(
                    "maxDynamicQrsFree" to config.maxDynamicQrsFree.coerceIn(1L, 10000L),
                    "allowExperimentalSyqr" to config.allowExperimentalSyqr,
                    "minAppVersion" to config.minAppVersion.ifBlank { "1.0" }.take(20),
                    "maintenanceMode" to config.maintenanceMode,
                    "announcement" to config.announcement.take(300),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

    suspend fun adminReplySupportTicket(ticketId: String, status: String, reply: String): Result<Unit> =
        runCatchingFirestore(OperationType.UPDATE, "support_tickets/$ticketId") {
            requireUserId()
            db.collection("support_tickets").document(ticketId).update(
                mapOf(
                    "status" to status,
                    "adminReply" to reply.trim().take(1500),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

    private fun handleStreamError(error: Throwable, op: OperationType, path: String, uid: String): Nothing {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val toLog = firestoreError ?: (error as? Exception)
        if (toLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(toLog, op, path)
        }
        throw error
    }

    private inline fun <T> runCatchingFirestore(
        op: OperationType,
        path: String,
        block: () -> T
    ): Result<T> {
        return try {
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, op, path)
            Result.failure(e)
        }
    }
}
