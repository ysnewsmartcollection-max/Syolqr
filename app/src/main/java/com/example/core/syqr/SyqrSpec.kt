package com.example.core.syqr

/**
 * Formal specification constants and geometric layout for the experimental SYQR format.
 * Version 1-6 matrices with 4 Starmoon C-shaped crescent corner anchors,
 * 1 central 4-point star anchor, redundant 12-bit format ring, and timing tracks.
 */
object SyqrSpec {
    const val MAGIC_0: Byte = 0x53 // 'S'
    const val MAGIC_1: Byte = 0x59 // 'Y'
    const val FORMAT_VERSION: Int = 1

    enum class EccLevel(val code: Int, val nsym: Int, val label: String) {
        LOW(0, 4, "L (4B ECC)"),
        MEDIUM(1, 8, "M (8B ECC)"),
        QUARTILE(2, 12, "Q (12B ECC)"),
        HIGH(3, 16, "H (16B ECC)");

        companion object {
            fun fromCode(code: Int): EccLevel = entries.firstOrNull { it.code == code } ?: MEDIUM
        }
    }

    enum class Version(val versionNumber: Int, val size: Int, val index: Int) {
        V1(1, 29, 0),
        V2(2, 37, 1),
        V3(3, 45, 2),
        V4(4, 53, 3),
        V5(5, 61, 4),
        V6(6, 69, 5);

        companion object {
            fun fromSize(size: Int): Version? = entries.firstOrNull { it.size == size }
            fun fromIndex(index: Int): Version? = entries.firstOrNull { it.index == index }
        }
    }

    const val RS_DATA_BLOCK_MAX = 32

    /**
     * 7x7 canonical C-shaped crescent moon opening RIGHT (0 deg).
     * 1 = foreground module, 0 = background module.
     */
    private val CRESCENT_RIGHT = arrayOf(
        intArrayOf(0, 1, 1, 1, 1, 0, 0),
        intArrayOf(1, 1, 1, 0, 1, 1, 0),
        intArrayOf(1, 1, 0, 0, 0, 0, 0),
        intArrayOf(1, 1, 0, 0, 0, 0, 0),
        intArrayOf(1, 1, 0, 0, 0, 0, 0),
        intArrayOf(1, 1, 1, 0, 1, 1, 0),
        intArrayOf(0, 1, 1, 1, 1, 0, 0)
    )

    /**
     * 7x7 canonical central 4-point star anchor.
     */
    val CENTRAL_STAR_7X7 = arrayOf(
        intArrayOf(0, 0, 0, 1, 0, 0, 0),
        intArrayOf(0, 0, 1, 1, 1, 0, 0),
        intArrayOf(0, 1, 1, 1, 1, 1, 0),
        intArrayOf(1, 1, 1, 1, 1, 1, 1),
        intArrayOf(0, 1, 1, 1, 1, 1, 0),
        intArrayOf(0, 0, 1, 1, 1, 0, 0),
        intArrayOf(0, 0, 0, 1, 0, 0, 0)
    )

    enum class CrescentDir(val stepsCwFromRight: Int) {
        RIGHT(0),
        DOWN(1),
        LEFT(2),
        UP(3)
    }

    /**
     * Canonical corner crescent orientations at 0 deg:
     * TL = RIGHT, TR = LEFT, BR = UP, BL = LEFT.
     * Every 90-degree rotation yields a distinct 4-corner tuple for unambiguous orientation detection.
     */
    val CANONICAL_CORNERS = listOf(
        CrescentDir.RIGHT, // Top-Left
        CrescentDir.LEFT,  // Top-Right
        CrescentDir.UP,    // Bottom-Right
        CrescentDir.LEFT   // Bottom-Left
    )

    fun crescentPattern(dir: CrescentDir): Array<IntArray> {
        var grid = CRESCENT_RIGHT
        repeat(dir.stepsCwFromRight) {
            grid = Array(7) { r -> IntArray(7) { c -> grid[6 - c][r] } }
        }
        return grid
    }

    /**
     * Format metadata coordinates: 3 redundant copies of a 12-bit format word (36 bits total)
     * placed along the 4 inner spokes right outside the central 9x9 star zone.
     */
    fun formatCoordinates(size: Int): List<Pair<Int, Int>> {
        val c = size / 2
        val coords = mutableListOf<Pair<Int, Int>>()
        // Top spoke above central 9x9 box: rows c-6..c-5, cols c-4..c+4 -> 18 cells (take 12)
        for (dc in -4..4) coords.add((c - 5) to (c + dc))
        for (dc in -1..1) coords.add((c - 6) to (c + dc))
        // Bottom spoke below central 9x9 box: 12 cells
        for (dc in -4..4) coords.add((c + 5) to (c + dc))
        for (dc in -1..1) coords.add((c + 6) to (c + dc))
        // Left & Right spokes: 6 + 6 = 12 cells
        for (dr in -2..3) coords.add((c + dr) to (c - 5))
        for (dr in -2..3) coords.add((c + dr) to (c + 5))
        return coords // 36 coordinates = 3 * 12 bits
    }

    fun isReserved(r: Int, c: Int, size: Int, formatCoordsSet: Set<Pair<Int, Int>>): Boolean {
        // 4 corner 8x8 zones (7x7 crescent + 1 module quiet border)
        if (r < 8 && c < 8) return true
        if (r < 8 && c >= size - 8) return true
        if (r >= size - 8 && c < 8) return true
        if (r >= size - 8 && c >= size - 8) return true

        // Central 9x9 star + separator zone
        val mid = size / 2
        if (r in (mid - 4)..(mid + 4) && c in (mid - 4)..(mid + 4)) return true

        // Timing tracks on row 7 and col 7 (between corner zones)
        if (r == 7 && c in 8 until (size - 8)) return true
        if (c == 7 && r in 8 until (size - 8)) return true

        // 36 format metadata cells
        if ((r to c) in formatCoordsSet) return true

        return false
    }

    fun dataCapacityBytes(version: Version, eccLevel: EccLevel): Int {
        val formatSet = formatCoordinates(version.size).toHashSet()
        var dataCells = 0
        for (r in 0 until version.size) {
            for (c in 0 until version.size) {
                if (!isReserved(r, c, version.size, formatSet)) {
                    dataCells++
                }
            }
        }
        val totalCodewordBytes = dataCells / 8
        // Compute usable raw frame bytes given RS blocks of max RS_DATA_BLOCK_MAX + eccLevel.nsym
        val maxBlockTotal = RS_DATA_BLOCK_MAX + eccLevel.nsym
        val fullBlocks = totalCodewordBytes / maxBlockTotal
        val rem = totalCodewordBytes % maxBlockTotal
        val remData = if (rem > eccLevel.nsym + 1) rem - eccLevel.nsym else 0
        return fullBlocks * RS_DATA_BLOCK_MAX + remData
    }

    fun encodeFormat12Bits(version: Version, eccLevel: EccLevel): Int {
        // 6 data bits: [v2 v1 v0 e1 e0 r0] + 6 parity bits
        val data6 = ((version.index and 0x07) shl 3) or ((eccLevel.code and 0x03) shl 1) or 1
        // Compute 6-bit parity check (BCH-like generator XOR mask 0x2B)
        var p = 0
        for (i in 0 until 6) {
            val bit = (data6 shr i) and 1
            if (bit == 1) {
                p = p xor ((0x2B + i * 7) and 0x3F)
            }
        }
        return ((data6 shl 6) or (p and 0x3F)) xor 0xA5A // mask so all-0 isn't blank
    }

    fun decodeFormat12Bits(rawWord: Int): Pair<Version, EccLevel>? {
        val word = rawWord xor 0xA5A
        val data6 = (word shr 6) and 0x3F
        val parity6 = word and 0x3F
        var expectedP = 0
        for (i in 0 until 6) {
            if (((data6 shr i) and 1) == 1) {
                expectedP = expectedP xor ((0x2B + i * 7) and 0x3F)
            }
        }
        if (parity6 != (expectedP and 0x3F)) return null
        val verIdx = (data6 shr 3) and 0x07
        val eccCode = (data6 shr 1) and 0x03
        val version = Version.fromIndex(verIdx) ?: return null
        return version to EccLevel.fromCode(eccCode)
    }

    fun dataMaskBit(r: Int, c: Int): Boolean = ((r * 3 + c * 5) and 1) == 0

    fun crc16Ccitt(bytes: ByteArray, length: Int = bytes.size): Int {
        var crc = 0xFFFF
        for (i in 0 until length) {
            crc = crc xor ((bytes[i].toInt() and 0xFF) shl 8)
            for (bit in 0 until 8) {
                crc = if ((crc and 0x8000) != 0) {
                    ((crc shl 1) xor 0x1021) and 0xFFFF
                } else {
                    (crc shl 1) and 0xFFFF
                }
            }
        }
        return crc
    }
}
