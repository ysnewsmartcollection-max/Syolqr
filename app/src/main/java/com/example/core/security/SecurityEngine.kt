package com.example.core.security

import android.util.Base64
import org.json.JSONObject
import java.net.URI
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

enum class ThreatLevel {
    VERIFIED_SAFE,
    CAUTION,
    DANGEROUS
}

data class SecurityReport(
    val threatLevel: ThreatLevel,
    val summary: String,
    val findings: List<String>,
    val isSigned: Boolean = false,
    val signatureValid: Boolean? = null,
    val isEncrypted: Boolean = false
)

/**
 * Smart Security Engine:
 * - AES-256-GCM encryption/decryption with PBKDF2-HMAC-SHA256 key derivation
 * - HMAC-SHA256 digital signature envelope & tamper verification
 * - Real structural Anti-Phishing & Malicious URL analyzer (never claims security from an icon)
 * - In-memory rate limiter for password attempts
 */
object SecurityEngine {

    private const val PBKDF2_ITERATIONS = 10_000
    private const val GCM_TAG_BITS = 128
    private val secureRandom = SecureRandom()

    private val shortenerHosts = setOf(
        "bit.ly", "tinyurl.com", "t.co", "goo.gl", "ow.ly", "is.gd", "buff.ly", "rb.gy", "cutt.ly"
    )
    private val highRiskTlds = setOf("zip", "mov", "tk", "ml", "ga", "cf", "gq", "top", "xyz", "click")

    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    /**
     * Encrypts plaintext into compact Base64 payload using AES-256-GCM + random 16B salt + 12B IV.
     */
    fun encryptPayload(plaintext: String, passphrase: String): String {
        require(passphrase.length >= 4) { "Passphrase must be at least 4 characters" }
        val salt = ByteArray(16).also { secureRandom.nextBytes(it) }
        val iv = ByteArray(12).also { secureRandom.nextBytes(it) }
        val key = deriveAesKey(passphrase, salt)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))

        val combined = ByteArray(1 + salt.size + iv.size + ciphertext.size)
        combined[0] = 1 // version 1 envelope
        System.arraycopy(salt, 0, combined, 1, salt.size)
        System.arraycopy(iv, 0, combined, 1 + salt.size, iv.size)
        System.arraycopy(ciphertext, 0, combined, 1 + salt.size + iv.size, ciphertext.size)
        return "SYQR-ENC1:" + Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    fun decryptPayload(encryptedEnvelope: String, passphrase: String): Result<String> {
        return runCatching {
            require(encryptedEnvelope.startsWith("SYQR-ENC1:")) { "Unsupported encrypted envelope" }
            val raw = Base64.decode(encryptedEnvelope.removePrefix("SYQR-ENC1:"), Base64.NO_WRAP)
            require(raw.size > 29 && raw[0].toInt() == 1) { "Corrupted encrypted header" }
            val salt = raw.copyOfRange(1, 17)
            val iv = raw.copyOfRange(17, 29)
            val ciphertext = raw.copyOfRange(29, raw.size)
            val key = deriveAesKey(passphrase, salt)

            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            val plainBytes = cipher.doFinal(ciphertext)
            String(plainBytes, Charsets.UTF_8)
        }
    }

    private fun deriveAesKey(passphrase: String, salt: ByteArray): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, PBKDF2_ITERATIONS, 256)
        val secret = factory.generateSecret(spec)
        return SecretKeySpec(secret.encoded, "AES")
    }

    /**
     * Wraps payload in a signed JSON envelope with HMAC-SHA256 using an issuer verification secret.
     */
    fun signPayload(payload: String, issuerId: String, signingKey: String): String {
        val ts = System.currentTimeMillis()
        val canonical = "$issuerId|$ts|$payload"
        val sig = hmacSha256Hex(canonical, signingKey)
        return JSONObject().apply {
            put("syqr_sig", 1)
            put("iss", issuerId)
            put("ts", ts)
            put("data", payload)
            put("hmac", sig)
        }.toString()
    }

    fun verifySignedEnvelope(raw: String, signingKey: String): Pair<Boolean, String?> {
        return try {
            val obj = JSONObject(raw)
            if (!obj.has("syqr_sig") || !obj.has("hmac")) return false to null
            val iss = obj.getString("iss")
            val ts = obj.getLong("ts")
            val data = obj.getString("data")
            val hmac = obj.getString("hmac")
            val expected = hmacSha256Hex("$iss|$ts|$data", signingKey)
            val valid = MessageDigest.isEqual(
                hmac.toByteArray(Charsets.UTF_8),
                expected.toByteArray(Charsets.UTF_8)
            )
            valid to data
        } catch (_: Exception) {
            false to null
        }
    }

    private fun hmacSha256Hex(data: String, secret: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        return mac.doFinal(data.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }

    /**
     * Performs structural anti-phishing, scheme, homograph, and credential-leak checks on decoded payloads.
     */
    fun analyzePayload(
        rawPayload: String,
        isSigned: Boolean = false,
        signatureValid: Boolean? = null,
        isEncrypted: Boolean = false
    ): SecurityReport {
        val trimmed = rawPayload.trim()
        val findings = mutableListOf<String>()
        var score = 0 // 0 = safe, 1 = caution, 2+ = dangerous

        if (isEncrypted) {
            findings.add("Payload encrypted with AES-256-GCM; passphrase required to inspect contents.")
        }
        if (isSigned) {
            when (signatureValid) {
                true -> findings.add("Cryptographic HMAC-SHA256 signature verified authentic.")
                false -> {
                    findings.add("Digital signature verification FAILED — payload may be tampered.")
                    score += 3
                }
                null -> findings.add("Signed envelope detected; verify with issuer key.")
            }
        }

        val lower = trimmed.lowercase()
        if (lower.startsWith("javascript:") || lower.startsWith("data:") || lower.startsWith("vbscript:")) {
            findings.add("Blocked executable URI scheme detected (${lower.substringBefore(":")}:).")
            score += 3
        }

        if (lower.startsWith("http://") || lower.startsWith("https://")) {
            try {
                val uri = URI(trimmed)
                val host = uri.host?.lowercase().orEmpty()
                if (lower.startsWith("http://")) {
                    findings.add("Unencrypted HTTP link — traffic is vulnerable to interception.")
                    score += 1
                } else {
                    findings.add("HTTPS transport scheme verified.")
                }
                if (uri.userInfo != null) {
                    findings.add("Embedded credentials (@userinfo) in URL — classic phishing deception pattern.")
                    score += 3
                }
                if (host.contains("xn--")) {
                    findings.add("Internationalized Punycode domain (xn--) detected — check for lookalike spoofing.")
                    score += 2
                }
                if (host.any { it.code > 127 }) {
                    findings.add("Non-ASCII homograph characters in domain host.")
                    score += 2
                }
                if (host.matches(Regex("^\\d{1,3}(\\.\\d{1,3}){3}$"))) {
                    findings.add("Raw IPv4 host instead of domain name — elevated phishing risk.")
                    score += 2
                }
                if (host in shortenerHosts) {
                    findings.add("URL shortener ($host) masks final destination.")
                    score += 1
                }
                val tld = host.substringAfterLast('.', "")
                if (tld in highRiskTlds) {
                    findings.add("High-abuse TLD (.$tld) detected — verify domain owner carefully.")
                    score += 1
                }
                if (host.split('.').size > 4) {
                    findings.add("Excessive subdomain nesting (${host.split('.').size} labels).")
                    score += 1
                }
            } catch (_: Exception) {
                findings.add("Malformed URL syntax — do not open automatically.")
                score += 2
            }
        } else if (lower.startsWith("upi://pay")) {
            findings.add("UPI payment URI detected. Verify payee VPA and amount in your banking app before approving.")
        } else if (lower.startsWith("wifi:")) {
            findings.add("Wi-Fi network configuration payload. Confirm SSID before joining.")
        } else if (findings.isEmpty()) {
            findings.add("Offline structured/text payload with no suspicious executable or phishing indicators.")
        }

        val level = when {
            score >= 2 -> ThreatLevel.DANGEROUS
            score == 1 -> ThreatLevel.CAUTION
            else -> ThreatLevel.VERIFIED_SAFE
        }
        val summary = when (level) {
            ThreatLevel.VERIFIED_SAFE -> "Verified Clean"
            ThreatLevel.CAUTION -> "Caution Advised"
            ThreatLevel.DANGEROUS -> "Security Warning"
        }
        return SecurityReport(
            threatLevel = level,
            summary = summary,
            findings = findings,
            isSigned = isSigned,
            signatureValid = signatureValid,
            isEncrypted = isEncrypted
        )
    }
}

/**
 * Simple in-memory sliding-window rate limiter for password-protected Dynamic QR attempts.
 */
class AttemptRateLimiter(
    private val maxAttempts: Int = 5,
    private val windowMs: Long = 60_000L
) {
    private val attempts = mutableMapOf<String, MutableList<Long>>()

    @Synchronized
    fun allowAttempt(key: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val list = attempts.getOrPut(key) { mutableListOf() }
        list.removeAll { nowMs - it > windowMs }
        if (list.size >= maxAttempts) return false
        list.add(nowMs)
        return true
    }

    @Synchronized
    fun remainingAttempts(key: String, nowMs: Long = System.currentTimeMillis()): Int {
        val list = attempts[key] ?: return maxAttempts
        list.removeAll { nowMs - it > windowMs }
        return (maxAttempts - list.size).coerceAtLeast(0)
    }
}
