package com.example.core.syqr

/**
 * Binary packet framing for SYQR payloads:
 * [0..1] Magic "SY" (0x53, 0x59)
 * [2]    Flags: version(4b) | ecc(2b) | encrypted(1b) | signed(1b)
 * [3]    ContentType (0..255)
 * [4..5] Payload length (big-endian uint16)
 * [6..6+N-1] Payload bytes (UTF-8 or encrypted AES-GCM blob)
 * [6+N..6+N+1] CRC-16/CCITT over bytes [0 .. 6+N-1]
 */
data class SyqrPacket(
    val formatVersion: Int = SyqrSpec.FORMAT_VERSION,
    val eccLevel: SyqrSpec.EccLevel = SyqrSpec.EccLevel.MEDIUM,
    val encrypted: Boolean = false,
    val signed: Boolean = false,
    val contentTypeCode: Int = 0,
    val payload: ByteArray
) {
    fun serialize(): ByteArray {
        val len = payload.size
        require(len <= 65535) { "Payload exceeds 64KB frame limit" }
        val out = ByteArray(6 + len + 2)
        out[0] = SyqrSpec.MAGIC_0
        out[1] = SyqrSpec.MAGIC_1
        val flags = ((formatVersion and 0x0F) shl 4) or
            ((eccLevel.code and 0x03) shl 2) or
            (if (encrypted) 0x02 else 0x00) or
            (if (signed) 0x01 else 0x00)
        out[2] = flags.toByte()
        out[3] = (contentTypeCode and 0xFF).toByte()
        out[4] = ((len shr 8) and 0xFF).toByte()
        out[5] = (len and 0xFF).toByte()
        System.arraycopy(payload, 0, out, 6, len)
        val crc = SyqrSpec.crc16Ccitt(out, 6 + len)
        out[6 + len] = ((crc shr 8) and 0xFF).toByte()
        out[6 + len + 1] = (crc and 0xFF).toByte()
        return out
    }

    fun payloadText(): String = payload.toString(Charsets.UTF_8)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SyqrPacket) return false
        return formatVersion == other.formatVersion &&
            eccLevel == other.eccLevel &&
            encrypted == other.encrypted &&
            signed == other.signed &&
            contentTypeCode == other.contentTypeCode &&
            payload.contentEquals(other.payload)
    }

    override fun hashCode(): Int {
        var result = formatVersion
        result = 31 * result + eccLevel.hashCode()
        result = 31 * result + encrypted.hashCode()
        result = 31 * result + signed.hashCode()
        result = 31 * result + contentTypeCode
        result = 31 * result + payload.contentHashCode()
        return result
    }

    companion object {
        sealed interface ParseResult {
            data class Valid(val packet: SyqrPacket) : ParseResult
            data class Invalid(val reason: String) : ParseResult
        }

        fun parse(bytes: ByteArray): ParseResult {
            if (bytes.size < 8) {
                return ParseResult.Invalid("SYQR packet too short (${bytes.size} bytes)")
            }
            if (bytes[0] != SyqrSpec.MAGIC_0 || bytes[1] != SyqrSpec.MAGIC_1) {
                return ParseResult.Invalid("Invalid SYQR magic header (expected 'SY')")
            }
            val flags = bytes[2].toInt() and 0xFF
            val fmtVersion = (flags shr 4) and 0x0F
            if (fmtVersion != SyqrSpec.FORMAT_VERSION) {
                return ParseResult.Invalid("Unsupported SYQR format version: $fmtVersion")
            }
            val ecc = SyqrSpec.EccLevel.fromCode((flags shr 2) and 0x03)
            val encrypted = (flags and 0x02) != 0
            val signed = (flags and 0x01) != 0
            val contentTypeCode = bytes[3].toInt() and 0xFF
            val len = ((bytes[4].toInt() and 0xFF) shl 8) or (bytes[5].toInt() and 0xFF)
            if (bytes.size < 6 + len + 2) {
                return ParseResult.Invalid("Truncated SYQR packet: expected ${6 + len + 2} bytes, got ${bytes.size}")
            }
            val expectedCrc = ((bytes[6 + len].toInt() and 0xFF) shl 8) or (bytes[6 + len + 1].toInt() and 0xFF)
            val actualCrc = SyqrSpec.crc16Ccitt(bytes, 6 + len)
            if (expectedCrc != actualCrc) {
                return ParseResult.Invalid("CRC-16 checksum mismatch (expected 0x${expectedCrc.toString(16)}, got 0x${actualCrc.toString(16)})")
            }
            val payload = bytes.copyOfRange(6, 6 + len)
            return ParseResult.Valid(
                SyqrPacket(
                    formatVersion = fmtVersion,
                    eccLevel = ecc,
                    encrypted = encrypted,
                    signed = signed,
                    contentTypeCode = contentTypeCode,
                    payload = payload
                )
            )
        }
    }
}
