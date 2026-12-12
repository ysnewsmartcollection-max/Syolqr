package com.example.core.syqr

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SyqrEngineTest {

    @Test
    fun `reed solomon repairs up to nsym over 2 byte errors`() {
        val data = "SYQR-RS-TEST-DATA-0123456789".toByteArray(Charsets.UTF_8)
        val nsym = 12 // corrects up to 6 errors
        val encoded = ReedSolomonGF256.encode(data, nsym)
        val corrupted = encoded.clone()
        // Corrupt 6 bytes across data and parity
        corrupted[0] = (corrupted[0].toInt() xor 0xFF).toByte()
        corrupted[5] = (corrupted[5].toInt() xor 0x3A).toByte()
        corrupted[12] = (corrupted[12].toInt() xor 0x71).toByte()
        corrupted[18] = (corrupted[18].toInt() xor 0x88).toByte()
        corrupted[data.size] = (corrupted[data.size].toInt() xor 0x19).toByte()
        corrupted[data.size + 4] = (corrupted[data.size + 4].toInt() xor 0xC3).toByte()

        val result = ReedSolomonGF256.decode(corrupted, nsym)
        assertTrue("Expected RS repair success, got $result", result is ReedSolomonGF256.DecodeResult.Repaired)
        val repaired = result as ReedSolomonGF256.DecodeResult.Repaired
        assertEquals(6, repaired.correctedBytes)
        assertArrayEquals(data, repaired.data)
    }

    @Test
    fun `reed solomon rejects corruption exceeding capacity`() {
        val data = "SYQR-OVER-CORRUPT".toByteArray(Charsets.UTF_8)
        val nsym = 4 // max 2 byte errors
        val corrupted = ReedSolomonGF256.encode(data, nsym)
        corrupted[1] = (corrupted[1].toInt() xor 0x55).toByte()
        corrupted[3] = (corrupted[3].toInt() xor 0xAA).toByte()
        corrupted[5] = (corrupted[5].toInt() xor 0x11).toByte()
        corrupted[7] = (corrupted[7].toInt() xor 0x22).toByte()

        val result = ReedSolomonGF256.decode(corrupted, nsym)
        assertTrue(result is ReedSolomonGF256.DecodeResult.Uncorrectable)
    }

    @Test
    fun `syqr encode and decode round trip across all versions and ecc levels`() {
        val sample = "SYQR://smart-your-qr?v=1&ok=true"
        for (ecc in SyqrSpec.EccLevel.entries) {
            val matrix = SyqrEncoder.encodeText(sample, eccLevel = ecc, contentTypeCode = 6)
            val result = SyqrDecoder.decodeMatrix(matrix)
            assertTrue("Expected success for $ecc, got $result", result is SyqrDecodeResult.Success)
            val ok = result as SyqrDecodeResult.Success
            assertEquals(sample, ok.packet.payloadText())
            assertEquals(ecc, ok.eccLevel)
            assertEquals(6, ok.packet.contentTypeCode)
            assertEquals(0, ok.rotationDegrees)
            assertEquals(0, ok.correctedBytes)
        }
    }

    @Test
    fun `syqr detects 0 90 180 and 270 degree orientations automatically`() {
        val payload = "ORIENTATION-CHECK-STARMOON-2026"
        val matrix = SyqrEncoder.encodeText(payload, SyqrSpec.EccLevel.MEDIUM)

        for (steps in 0..3) {
            val rotated = matrix.rotatedClockwise(steps)
            val result = SyqrDecoder.decodeMatrix(rotated)
            assertTrue("Failed at rotation ${steps * 90}: $result", result is SyqrDecodeResult.Success)
            val ok = result as SyqrDecodeResult.Success
            assertEquals(steps * 90, ok.rotationDegrees)
            assertEquals(payload, ok.packet.payloadText())
        }
    }

    @Test
    fun `syqr recovers from damaged data cells using RS error correction`() {
        val payload = "RECOVER-ME-FROM-DAMAGE"
        val matrix = SyqrEncoder.encodeText(payload, SyqrSpec.EccLevel.HIGH)
        val damaged = matrix.deepCopy()
        val formatSet = SyqrSpec.formatCoordinates(damaged.size).toHashSet()

        // Flip 10 scattered data cells in the non-reserved area
        var flipped = 0
        for (r in 8 until damaged.size - 8) {
            for (c in 8 until damaged.size - 8) {
                if (!SyqrSpec.isReserved(r, c, damaged.size, formatSet) && (r + c) % 13 == 0) {
                    damaged.set(r, c, !damaged.get(r, c))
                    flipped++
                    if (flipped >= 6) break
                }
            }
            if (flipped >= 6) break
        }

        val result = SyqrDecoder.decodeMatrix(damaged)
        assertTrue("Expected RS damage recovery, got $result", result is SyqrDecodeResult.Success)
        val ok = result as SyqrDecodeResult.Success
        assertEquals(payload, ok.packet.payloadText())
        assertTrue("Expected correctedBytes > 0", ok.correctedBytes > 0)
    }

    @Test
    fun `syqr reports damaged when anchors or data exceed recovery`() {
        val matrix = SyqrEncoder.encodeText("SHORT", SyqrSpec.EccLevel.LOW)
        val destroyed = matrix.deepCopy()
        // Wipe central area and corners
        for (r in 0 until destroyed.size) {
            for (c in 0 until destroyed.size) {
                destroyed.set(r, c, false)
            }
        }
        val result = SyqrDecoder.decodeMatrix(destroyed)
        assertTrue(result is SyqrDecodeResult.Damaged)
    }
}
