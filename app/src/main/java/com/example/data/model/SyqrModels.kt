package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val role: String = "user",
    val plan: String = "free",
    val analyticsConsent: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DynamicQrRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val shortCode: String = "",
    val title: String = "",
    val category: String = "WEBSITE",
    val codeFormat: String = "SYQR_STARMOON",
    val destinationUrl: String = "",
    val businessName: String = "",
    val contactPhone: String = "",
    val contactEmail: String = "",
    val campaignName: String = "",
    val active: Boolean = true,
    val expiresAtEpochMs: Long = 0L,
    val passwordProtected: Boolean = false,
    val passwordHash: String = "",
    val scanCount: Long = 0L,
    val sharedWithEmails: List<String> = emptyList(),
    val signatureHex: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DynamicResolutionRecord(
    @DocumentId val shortCode: String = "",
    val qrId: String = "",
    val ownerId: String = "",
    val title: String = "",
    val destinationUrl: String = "",
    val businessName: String = "",
    val contactPhone: String = "",
    val contactEmail: String = "",
    val campaignName: String = "",
    val active: Boolean = true,
    val expiresAtEpochMs: Long = 0L,
    val passwordProtected: Boolean = false,
    val passwordHash: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ScanAnalyticsEvent(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val scannerUid: String = "",
    val deviceModel: String = "",
    val osVersion: String = "",
    val regionLabel: String = "",
    val consentGranted: Boolean = false,
    @ServerTimestamp val scannedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SavedCodeRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val qrType: String = "TEXT",
    val codeFormat: String = "SYQR_STARMOON",
    val payload: String = "",
    val fgColorHex: String = "#00F0FF",
    val bgColorHex: String = "#04060F",
    val eccLevel: String = "MEDIUM",
    val favorite: Boolean = false,
    val encrypted: Boolean = false,
    val signed: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudScanRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val codeFormat: String = "STANDARD_QR",
    val qrType: String = "TEXT",
    val rawPayload: String = "",
    val securitySummary: String = "",
    val threatLevel: String = "VERIFIED_SAFE",
    val favorite: Boolean = false,
    @ServerTimestamp val scannedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AuditLogRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val action: String = "",
    val targetId: String = "",
    val details: String = "",
    val severity: String = "INFO",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SupportTicketRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val userEmail: String = "",
    val subject: String = "",
    val message: String = "",
    val status: String = "OPEN",
    val adminReply: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AdminSystemConfig(
    @DocumentId val id: String = "",
    val maxDynamicQrsFree: Long = 25L,
    val allowExperimentalSyqr: Boolean = true,
    val minAppVersion: String = "1.0",
    val maintenanceMode: Boolean = false,
    val announcement: String = "SYQR Universal Smart Code Platform Active",
    @ServerTimestamp val updatedAt: Timestamp? = null
)
