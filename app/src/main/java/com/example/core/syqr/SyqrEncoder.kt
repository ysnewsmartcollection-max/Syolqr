package com.example.core.syqr

/**
 * Raw 2D boolean matrix representing an encoded SYQR Starmoon code.
 */
data class SyqrMatrix(
    val size: Int,
    val version: SyqrSpec.Version,
    val eccLevel: SyqrSpec.EccLevel,
    val modules: Array<BooleanArray>
) {
    fun get(r: Int, c: Int): Boolean = modules[r][c]

    fun set(r: Int, c: Int, value: Boolean) {
        modules[r][c] = value
    }

    fun deepCopy(): SyqrMatrix = SyqrMatrix(
        size = size,
        version = version,
        eccLevel = eccLevel,
        modules = Array(size) { r -> modules[r].clone() }
    )

    fun rotatedClockwise(steps: Int): SyqrMatrix {
        var current = this.modules
        val normalized = ((steps % 4) + 4) % 4
        repeat(normalized) {
            val next = Array(size) { BooleanArray(size) }
            for (r in 0 until size) {
                for (c in 0 until size) {
                    next[c][size - 1 - r] = current[r][c]
                }
            }
            current = next
        }
        return SyqrMatrix(size, version, eccLevel, current)
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SyqrMatrix) return false
        if (size != other.size || version != other.version || eccLevel != other.eccLevel) return false
        return modules.indices.all { r -> modules[r].contentEquals(other.modules[r]) }
    }

    override fun hashCode(): Int = size * 31 + modules.contentDeepHashCode()
}

/**
 * Independent SYQR Starmoon Encoder:
 * 1. Frames text/bytes into SyqrPacket (Magic "SY", flags, length, CRC-16).
 * 2. Selects minimal Version (V1..V6) matching payload + ECC capacity.
 * 3. Splits frame into blocks and encodes Reed-Solomon GF(256) parity bytes.
 * 4. Interleaves codewords, places 4 C-shaped crescent corner anchors, central 4-point star,
 *    timing tracks, 3x redundant 12-bit format word, and masked data cells.
 */
object SyqrEncoder {

    fun encodeText(
        text: String,
        eccLevel: SyqrSpec.EccLevel = SyqrSpec.EccLevel.MEDIUM,
        encrypted: Boolean = false,
        signed: Boolean = false,
        contentTypeCode: Int = 0,
        preferredVersion: SyqrSpec.Version? = null
    ): SyqrMatrix {
        return encodeBytes(
            payload = text.toByteArray(Charsets.UTF_8),
            eccLevel = eccLevel,
            encrypted = encrypted,
            signed = signed,
            contentTypeCode = contentTypeCode,
            preferredVersion = preferredVersion
        )
    }

    fun encodeBytes(
        payload: ByteArray,
        eccLevel: SyqrSpec.EccLevel = SyqrSpec.EccLevel.MEDIUM,
        encrypted: Boolean = false,
        signed: Boolean = false,
        contentTypeCode: Int = 0,
        preferredVersion: SyqrSpec.Version? = null
    ): SyqrMatrix {
        val packet = SyqrPacket(
            eccLevel = eccLevel,
            encrypted = encrypted,
            signed = signed,
            contentTypeCode = contentTypeCode,
            payload = payload
        )
        val rawFrame = packet.serialize()

        val version = if (preferredVersion != null) {
            val cap = SyqrSpec.dataCapacityBytes(preferredVersion, eccLevel)
            require(rawFrame.size <= cap) {
                "Payload frame (${rawFrame.size}B) exceeds SYQR ${preferredVersion.name} capacity (${cap}B)"
            }
            preferredVersion
        } else {
            SyqrSpec.Version.entries.firstOrNull { v ->
                rawFrame.size <= SyqrSpec.dataCapacityBytes(v, eccLevel)
            } ?: throw IllegalArgumentException(
                "Payload frame (${rawFrame.size}B) exceeds maximum SYQR V6 capacity (${SyqrSpec.dataCapacityBytes(SyqrSpec.Version.V6, eccLevel)}B)"
            )
        }

        val size = version.size
        val matrix = SyqrMatrix(
            size = size,
            version = version,
            eccLevel = eccLevel,
            modules = Array(size) { BooleanArray(size) }
        )

        // 1. Place 4 C-shaped crescent moons at corners
        placeCrescent(matrix, 0, 0, SyqrSpec.CANONICAL_CORNERS[0])
        placeCrescent(matrix, 0, size - 7, SyqrSpec.CANONICAL_CORNERS[1])
        placeCrescent(matrix, size - 7, size - 7, SyqrSpec.CANONICAL_CORNERS[2])
        placeCrescent(matrix, size - 7, 0, SyqrSpec.CANONICAL_CORNERS[3])

        // 2. Place Central 7x7 4-point star
        val mid = size / 2
        for (dr in 0 until 7) {
            for (dc in 0 until 7) {
                matrix.set(mid - 3 + dr, mid - 3 + dc, SyqrSpec.CENTRAL_STAR_7X7[dr][dc] == 1)
            }
        }

        // 3. Place Timing Tracks on row 7 and col 7
        for (i in 8 until size - 8) {
            val bit = (i % 2) == 0
            matrix.set(7, i, bit)
            matrix.set(i, 7, bit)
        }

        // 4. Place 3x redundant 12-bit Format & Version word
        val formatWord = SyqrSpec.encodeFormat12Bits(version, eccLevel)
        val formatCoords = SyqrSpec.formatCoordinates(size)
        for (idx in formatCoords.indices) {
            val bitIndex = idx % 12
            val bitVal = ((formatWord shr (11 - bitIndex)) and 1) == 1
            val (r, c) = formatCoords[idx]
            matrix.set(r, c, bitVal)
        }

        // 5. Collect data cell coordinates
        val formatSet = formatCoords.toHashSet()
        val dataCoords = mutableListOf<Pair<Int, Int>>()
        for (r in 0 until size) {
            for (c in 0 until size) {
                if (!SyqrSpec.isReserved(r, c, size, formatSet)) {
                    dataCoords.add(r to c)
                }
            }
        }

        val totalCodewordBytes = dataCoords.size / 8
        val paddedDataCap = SyqrSpec.dataCapacityBytes(version, eccLevel)
        val paddedFrame = ByteArray(paddedDataCap) { i ->
            if (i < rawFrame.size) rawFrame[i] else 0xEC.toByte()
        }

        // 6. Encode Reed-Solomon blocks and interleave codewords across totalCodewordBytes
        val blocks = buildList {
            var offset = 0
            while (offset < paddedFrame.size) {
                val blockLen = minOf(SyqrSpec.RS_DATA_BLOCK_MAX, paddedFrame.size - offset)
                val slice = paddedFrame.copyOfRange(offset, offset + blockLen)
                add(ReedSolomonGF256.encode(slice, eccLevel.nsym))
                offset += blockLen
            }
        }

        val interleaved = ByteArray(totalCodewordBytes)
        val maxBlockLen = blocks.maxOfOrNull { it.size } ?: 0
        var outIdx = 0
        for (pos in 0 until maxBlockLen) {
            for (block in blocks) {
                if (pos < block.size && outIdx < totalCodewordBytes) {
                    interleaved[outIdx++] = block[pos]
                }
            }
        }

        // 7. Write interleaved bits + deterministic XOR data mask into data cells
        val totalBits = totalCodewordBytes * 8
        for (bitPos in 0 until dataCoords.size) {
            val (r, c) = dataCoords[bitPos]
            val rawBit = if (bitPos < totalBits) {
                val byteVal = interleaved[bitPos / 8].toInt() and 0xFF
                ((byteVal shr (7 - (bitPos % 8))) and 1) == 1
            } else {
                false
            }
            matrix.set(r, c, rawBit xor SyqrSpec.dataMaskBit(r, c))
        }

        return matrix
    }

    private fun placeCrescent(matrix: SyqrMatrix, topR: Int, leftC: Int, dir: SyqrSpec.CrescentDir) {
        val pattern = SyqrSpec.crescentPattern(dir)
        for (dr in 0 until 7) {
            for (dc in 0 until 7) {
                matrix.set(topR + dr, leftC + dc, pattern[dr][dc] == 1)
            }
        }
    }
}
