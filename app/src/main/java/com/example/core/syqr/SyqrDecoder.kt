package com.example.core.syqr

import android.graphics.Bitmap
import kotlin.math.abs

sealed interface SyqrDecodeResult {
    data class Success(
        val packet: SyqrPacket,
        val version: SyqrSpec.Version,
        val eccLevel: SyqrSpec.EccLevel,
        val rotationDegrees: Int,
        val correctedBytes: Int,
        val matrixSize: Int,
        val finderConfidence: Float
    ) : SyqrDecodeResult

    data class Damaged(
        val reason: String,
        val detectedVersion: SyqrSpec.Version? = null,
        val rotationDegrees: Int = 0,
        val finderConfidence: Float = 0f
    ) : SyqrDecodeResult

    data class Unsupported(val reason: String) : SyqrDecodeResult
}

/**
 * Independent SYQR Starmoon Decoder Engine:
 * - Decodes raw [SyqrMatrix] (at any 0/90/180/270 rotation)
 * - Decodes Android [Bitmap] (grayscale adaptive thresholding, bounding-box grid sampling,
 *   Starmoon crescent orientation detection, 3x format majority voting, RS error recovery, CRC-16).
 */
object SyqrDecoder {

    /**
     * Decodes an already-sampled [SyqrMatrix] (automatically detecting 0, 90, 180, or 270 deg orientation).
     */
    fun decodeMatrix(rawMatrix: SyqrMatrix): SyqrDecodeResult {
        val size = rawMatrix.size
        val sizeVersion = SyqrSpec.Version.fromSize(size)
            ?: return SyqrDecodeResult.Unsupported("Unsupported SYQR matrix dimension: ${size}x$size")

        val (bestRotSteps, bestScore) = detectOrientation(rawMatrix.modules, size)
        if (bestScore < 0.50f) {
            return SyqrDecodeResult.Damaged(
                reason = "Starmoon finder anchors too damaged or absent (confidence ${(bestScore * 100).toInt()}%)",
                detectedVersion = sizeVersion,
                finderConfidence = bestScore
            )
        }

        // Rotate matrix back to canonical 0 deg
        val unrotateSteps = (4 - bestRotSteps) % 4
        val canonical = rawMatrix.rotatedClockwise(unrotateSteps)
        val rotationDegrees = bestRotSteps * 90

        return decodeCanonicalGrid(
            grid = canonical.modules,
            size = size,
            sizeVersion = sizeVersion,
            rotationDegrees = rotationDegrees,
            finderConfidence = bestScore
        )
    }

    /**
     * Decodes a rendered or photographed Android [Bitmap] containing an SYQR code.
     */
    fun decodeBitmap(bitmap: Bitmap): SyqrDecodeResult {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 29 || h < 29) {
            return SyqrDecodeResult.Unsupported("Image too small for SYQR (${w}x$h)")
        }

        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        return decodeRgbPixels(pixels, w, h)
    }

    fun decodeRgbPixels(pixels: IntArray, width: Int, height: Int): SyqrDecodeResult {
        val lum = IntArray(width * height)
        for (i in pixels.indices) {
            val c = pixels[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            lum[i] = (r * 299 + g * 587 + b * 114) / 1000
        }
        return decodeLuminance(lum, width, height)
    }

    fun decodeLuminance(lum: IntArray, width: Int, height: Int): SyqrDecodeResult {
        // Compute Otsu threshold and determine polarity (dark-on-light vs light-on-dark)
        val threshold = otsuThreshold(lum)
        var darkCount = 0
        for (v in lum) if (v < threshold) darkCount++
        val invertPolarity = darkCount > lum.size * 0.55 // Neon cyan/white on black background!

        val binary = BooleanArray(width * height) { idx ->
            val isDark = lum[idx] < threshold
            if (invertPolarity) !isDark else isDark
        }

        val bounds = findCodeBoundingBox(binary, width, height)
            ?: return SyqrDecodeResult.Unsupported("No active SYQR module region found")

        val (minX, minY, maxX, maxY) = bounds
        val boxW = maxX - minX + 1
        val boxH = maxY - minY + 1
        if (boxW < 29 || boxH < 29) {
            return SyqrDecodeResult.Unsupported("Detected region too small (${boxW}x$boxH)")
        }

        // Try each supported SYQR version grid and choose the highest Starmoon anchor match
        var bestCandidate: Triple<SyqrSpec.Version, Array<BooleanArray>, Pair<Int, Float>>? = null
        var highestScore = 0f

        for (ver in SyqrSpec.Version.entries) {
            val n = ver.size
            val sampled = sampleGrid(binary, width, minX, minY, boxW, boxH, n)
            val (rotSteps, score) = detectOrientation(sampled, n)
            if (score > highestScore) {
                highestScore = score
                bestCandidate = Triple(ver, sampled, rotSteps to score)
            }
        }

        if (bestCandidate == null || highestScore < 0.72f) {
            return SyqrDecodeResult.Unsupported(
                "No valid SYQR Starmoon anchors detected (best score ${(highestScore * 100).toInt()}%)"
            )
        }

        val (ver, sampled, rotPair) = bestCandidate
        val (rotSteps, score) = rotPair
        val unrotateSteps = (4 - rotSteps) % 4
        val canonicalGrid = rotateGrid(sampled, ver.size, unrotateSteps)
        return decodeCanonicalGrid(
            grid = canonicalGrid,
            size = ver.size,
            sizeVersion = ver,
            rotationDegrees = rotSteps * 90,
            finderConfidence = score
        )
    }

    private fun decodeCanonicalGrid(
        grid: Array<BooleanArray>,
        size: Int,
        sizeVersion: SyqrSpec.Version,
        rotationDegrees: Int,
        finderConfidence: Float
    ): SyqrDecodeResult {
        // 1. Read 3x redundant 12-bit Format & Version word with bit-level majority voting
        val formatCoords = SyqrSpec.formatCoordinates(size)
        var majorityWord = 0
        for (bitIdx in 0 until 12) {
            var ones = 0
            for (copy in 0 until 3) {
                val (r, c) = formatCoords[copy * 12 + bitIdx]
                if (grid[r][c]) ones++
            }
            majorityWord = (majorityWord shl 1) or if (ones >= 2) 1 else 0
        }

        val decodedFormat = SyqrSpec.decodeFormat12Bits(majorityWord)
        // Fallback: try individual copies if majority word parity failed
        val (version, eccLevel) = decodedFormat ?: run {
            var fallback: Pair<SyqrSpec.Version, SyqrSpec.EccLevel>? = null
            for (copy in 0 until 3) {
                var w = 0
                for (bitIdx in 0 until 12) {
                    val (r, c) = formatCoords[copy * 12 + bitIdx]
                    w = (w shl 1) or if (grid[r][c]) 1 else 0
                }
                val parsed = SyqrSpec.decodeFormat12Bits(w)
                if (parsed != null) {
                    fallback = parsed
                    break
                }
            }
            fallback ?: return SyqrDecodeResult.Damaged(
                reason = "Corrupted SYQR format & version metadata ring",
                detectedVersion = sizeVersion,
                rotationDegrees = rotationDegrees,
                finderConfidence = finderConfidence
            )
        }

        if (version != sizeVersion) {
            return SyqrDecodeResult.Damaged(
                reason = "Version mismatch: metadata indicates ${version.name}, grid is ${sizeVersion.name}",
                detectedVersion = sizeVersion,
                rotationDegrees = rotationDegrees,
                finderConfidence = finderConfidence
            )
        }

        // 2. Extract masked data cells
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
        val interleaved = ByteArray(totalCodewordBytes)
        for (byteIdx in 0 until totalCodewordBytes) {
            var b = 0
            for (bit in 0 until 8) {
                val (r, c) = dataCoords[byteIdx * 8 + bit]
                val unmasked = grid[r][c] xor SyqrSpec.dataMaskBit(r, c)
                b = (b shl 1) or if (unmasked) 1 else 0
            }
            interleaved[byteIdx] = b.toByte()
        }

        // 3. Reconstruct Reed-Solomon blocks matching encoder partitioning
        val dataCap = SyqrSpec.dataCapacityBytes(version, eccLevel)
        val blockDataSizes = mutableListOf<Int>()
        var remData = dataCap
        while (remData > 0) {
            val s = minOf(SyqrSpec.RS_DATA_BLOCK_MAX, remData)
            blockDataSizes.add(s)
            remData -= s
        }
        val blockTotalSizes = blockDataSizes.map { it + eccLevel.nsym }
        val blocks = Array(blockTotalSizes.size) { idx -> ByteArray(blockTotalSizes[idx]) }

        val maxBlockLen = blockTotalSizes.maxOrNull() ?: 0
        var inIdx = 0
        for (pos in 0 until maxBlockLen) {
            for (bIdx in blocks.indices) {
                if (pos < blockTotalSizes[bIdx] && inIdx < totalCodewordBytes) {
                    blocks[bIdx][pos] = interleaved[inIdx++]
                }
            }
        }

        // 4. Decode & error-correct each RS block
        val recoveredStream = ByteArray(dataCap)
        var outPos = 0
        var totalCorrected = 0
        for (bIdx in blocks.indices) {
            when (val rsResult = ReedSolomonGF256.decode(blocks[bIdx], eccLevel.nsym)) {
                is ReedSolomonGF256.DecodeResult.Repaired -> {
                    System.arraycopy(rsResult.data, 0, recoveredStream, outPos, rsResult.data.size)
                    outPos += rsResult.data.size
                    totalCorrected += rsResult.correctedBytes
                }
                is ReedSolomonGF256.DecodeResult.Uncorrectable -> {
                    return SyqrDecodeResult.Damaged(
                        reason = "Block ${bIdx + 1}/${blocks.size} exceeded ECC recovery: ${rsResult.reason}",
                        detectedVersion = version,
                        rotationDegrees = rotationDegrees,
                        finderConfidence = finderConfidence
                    )
                }
            }
        }

        // 5. Parse & verify packet header + CRC-16/CCITT
        return when (val pktResult = SyqrPacket.parse(recoveredStream)) {
            is SyqrPacket.Companion.ParseResult.Valid -> {
                SyqrDecodeResult.Success(
                    packet = pktResult.packet,
                    version = version,
                    eccLevel = eccLevel,
                    rotationDegrees = rotationDegrees,
                    correctedBytes = totalCorrected,
                    matrixSize = size,
                    finderConfidence = finderConfidence
                )
            }
            is SyqrPacket.Companion.ParseResult.Invalid -> {
                SyqrDecodeResult.Damaged(
                    reason = pktResult.reason,
                    detectedVersion = version,
                    rotationDegrees = rotationDegrees,
                    finderConfidence = finderConfidence
                )
            }
        }
    }

    /**
     * Scores the 4 Starmoon corner crescents + central star across all 4 rotations (0, 90, 180, 270 deg).
     * Returns (bestRotationStepsCW, confidence 0..1).
     */
    fun detectOrientation(grid: Array<BooleanArray>, size: Int): Pair<Int, Float> {
        var bestSteps = 0
        var bestScore = -1f
        val cornerOffsets = listOf(
            0 to 0,               // TL
            0 to (size - 7),      // TR
            (size - 7) to (size - 7), // BR
            (size - 7) to 0       // BL
        )
        val mid = size / 2

        for (steps in 0 until 4) {
            val rotated = rotateGrid(grid, size, (4 - steps) % 4)
            var matched = 0
            var total = 0

            // Check 4 corner C-crescents
            for (cIdx in 0 until 4) {
                val (topR, leftC) = cornerOffsets[cIdx]
                val expected = SyqrSpec.crescentPattern(SyqrSpec.CANONICAL_CORNERS[cIdx])
                for (dr in 0 until 7) {
                    for (dc in 0 until 7) {
                        total++
                        if (rotated[topR + dr][leftC + dc] == (expected[dr][dc] == 1)) {
                            matched++
                        }
                    }
                }
            }

            // Check central 7x7 star
            for (dr in 0 until 7) {
                for (dc in 0 until 7) {
                    total++
                    if (rotated[mid - 3 + dr][mid - 3 + dc] == (SyqrSpec.CENTRAL_STAR_7X7[dr][dc] == 1)) {
                        matched++
                    }
                }
            }

            val score = matched.toFloat() / total.toFloat()
            if (score > bestScore) {
                bestScore = score
                bestSteps = steps
            }
        }
        return bestSteps to bestScore
    }

    private fun rotateGrid(grid: Array<BooleanArray>, size: Int, stepsCw: Int): Array<BooleanArray> {
        var curr = grid
        repeat(((stepsCw % 4) + 4) % 4) {
            val next = Array(size) { BooleanArray(size) }
            for (r in 0 until size) {
                for (c in 0 until size) {
                    next[c][size - 1 - r] = curr[r][c]
                }
            }
            curr = next
        }
        return curr
    }

    private fun otsuThreshold(lum: IntArray): Int {
        val hist = IntArray(256)
        for (v in lum) hist[v.coerceIn(0, 255)]++
        val total = lum.size
        var sum = 0L
        for (i in 0..255) sum += i * hist[i].toLong()

        var sumB = 0L
        var wB = 0
        var maxVar = -1.0
        var threshold = 128

        for (t in 0..255) {
            wB += hist[t]
            if (wB == 0) continue
            val wF = total - wB
            if (wF == 0) break
            sumB += t * hist[t].toLong()
            val mB = sumB.toDouble() / wB
            val mF = (sum - sumB).toDouble() / wF
            val between = wB.toDouble() * wF.toDouble() * (mB - mF) * (mB - mF)
            if (between > maxVar) {
                maxVar = between
                threshold = t
            }
        }
        return threshold
    }

    private fun findCodeBoundingBox(binary: BooleanArray, w: Int, h: Int): IntArray? {
        var minX = w
        var minY = h
        var maxX = -1
        var maxY = -1
        for (y in 0 until h) {
            val rowOff = y * w
            for (x in 0 until w) {
                if (binary[rowOff + x]) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        if (maxX <= minX || maxY <= minY) return null
        // Enforce square-ish refinement if minor margin noise exists
        val boxW = maxX - minX + 1
        val boxH = maxY - minY + 1
        if (abs(boxW - boxH) > maxOf(boxW, boxH) * 0.25f) {
            // Trim to centered square when aspect is skewed
            val side = minOf(boxW, boxH)
            val cx = (minX + maxX) / 2
            val cy = (minY + maxY) / 2
            return intArrayOf(
                (cx - side / 2).coerceAtLeast(0),
                (cy - side / 2).coerceAtLeast(0),
                (cx + side / 2).coerceAtMost(w - 1),
                (cy + side / 2).coerceAtMost(h - 1)
            )
        }
        return intArrayOf(minX, minY, maxX, maxY)
    }

    private fun sampleGrid(
        binary: BooleanArray,
        imgW: Int,
        minX: Int,
        minY: Int,
        boxW: Int,
        boxH: Int,
        n: Int
    ): Array<BooleanArray> {
        val modW = boxW.toFloat() / n.toFloat()
        val modH = boxH.toFloat() / n.toFloat()
        return Array(n) { r ->
            BooleanArray(n) { c ->
                val cx = (minX + (c + 0.5f) * modW).toInt().coerceIn(0, imgW - 1)
                val cy = (minY + (r + 0.5f) * modH).toInt().coerceAtLeast(0)
                // 3x3 center micro-sample majority vote for noise immunity
                var hits = 0
                var samples = 0
                for (dy in -1..1) {
                    val sy = (cy + dy).coerceIn(minY, minY + boxH - 1)
                    for (dx in -1..1) {
                        val sx = (cx + dx).coerceIn(minX, minX + boxW - 1)
                        samples++
                        if (binary[sy * imgW + sx]) hits++
                    }
                }
                hits * 2 >= samples
            }
        }
    }
}
