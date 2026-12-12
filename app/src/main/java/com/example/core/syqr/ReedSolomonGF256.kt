package com.example.core.syqr

/**
 * Genuine Reed-Solomon error correction codec over GF(2^8)
 * Primitive polynomial: x^8 + x^4 + x^3 + x^2 + 1 (0x11D).
 * Generator polynomial: prod_{i=0}^{nsym-1} (x - alpha^i).
 *
 * Supports encoding parity symbols and decoding/repairing up to floor(nsym / 2)
 * corrupted bytes per block using Berlekamp-Massey, Chien search, and Forney algorithm.
 */
object ReedSolomonGF256 {

    private const val PRIMITIVE_POLY = 0x11D
    private val expTable = IntArray(512)
    private val logTable = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            expTable[i] = x
            logTable[x] = i
            x = x shl 1
            if (x and 0x100 != 0) {
                x = x xor PRIMITIVE_POLY
            }
        }
        for (i in 255 until 512) {
            expTable[i] = expTable[i - 255]
        }
    }

    fun add(a: Int, b: Int): Int = a xor b

    fun mul(a: Int, b: Int): Int {
        if (a == 0 || b == 0) return 0
        return expTable[logTable[a] + logTable[b]]
    }

    fun div(a: Int, b: Int): Int {
        require(b != 0) { "Division by zero in GF(256)" }
        if (a == 0) return 0
        return expTable[(logTable[a] + 255 - logTable[b]) % 255]
    }

    fun pow(x: Int, power: Int): Int {
        if (power == 0) return 1
        if (x == 0) return 0
        val idx = (logTable[x] * power) % 255
        return expTable[if (idx < 0) idx + 255 else idx]
    }

    fun inv(x: Int): Int {
        require(x != 0) { "Inverse of zero in GF(256)" }
        return expTable[255 - logTable[x]]
    }

    private fun polyAdd(p: IntArray, q: IntArray): IntArray {
        val len = maxOf(p.size, q.size)
        val r = IntArray(len)
        for (i in p.indices) r[i + len - p.size] = r[i + len - p.size] xor p[i]
        for (i in q.indices) r[i + len - q.size] = r[i + len - q.size] xor q[i]
        return r
    }

    private fun polyScale(p: IntArray, x: Int): IntArray {
        return IntArray(p.size) { i -> mul(p[i], x) }
    }

    private fun polyMul(p: IntArray, q: IntArray): IntArray {
        val r = IntArray(p.size + q.size - 1)
        for (j in q.indices) {
            for (i in p.indices) {
                r[i + j] = r[i + j] xor mul(p[i], q[j])
            }
        }
        return r
    }

    private fun polyEval(p: IntArray, x: Int): Int {
        var y = p[0]
        for (i in 1 until p.size) {
            y = mul(y, x) xor p[i]
        }
        return y
    }

    private fun generatorPoly(nsym: Int): IntArray {
        var g = intArrayOf(1)
        for (i in 0 until nsym) {
            g = polyMul(g, intArrayOf(1, pow(2, i)))
        }
        return g
    }

    /**
     * Appends [nsym] Reed-Solomon parity bytes to [data].
     */
    fun encode(data: ByteArray, nsym: Int): ByteArray {
        require(data.size + nsym <= 255) { "RS codeword length (${data.size + nsym}) exceeds GF(256) limit 255" }
        val gen = generatorPoly(nsym)
        val msgOut = IntArray(data.size + nsym)
        for (i in data.indices) msgOut[i] = data[i].toInt() and 0xFF

        for (i in data.indices) {
            val coef = msgOut[i]
            if (coef != 0) {
                for (j in 1 until gen.size) {
                    msgOut[i + j] = msgOut[i + j] xor mul(gen[j], coef)
                }
            }
        }
        // Restore original data prefix and keep computed remainder in parity tail
        val out = ByteArray(data.size + nsym)
        System.arraycopy(data, 0, out, 0, data.size)
        for (i in 0 until nsym) {
            out[data.size + i] = msgOut[data.size + i].toByte()
        }
        return out
    }

    sealed interface DecodeResult {
        data class Repaired(val data: ByteArray, val correctedBytes: Int) : DecodeResult
        data class Uncorrectable(val reason: String) : DecodeResult
    }

    /**
     * Decodes a codeword of length (dataLen + nsym), repairing up to nsym / 2 byte errors.
     */
    fun decode(received: ByteArray, nsym: Int): DecodeResult {
        if (received.size <= nsym || received.size > 255) {
            return DecodeResult.Uncorrectable("Invalid RS codeword length: ${received.size}")
        }
        val msg = IntArray(received.size) { i -> received[i].toInt() and 0xFF }

        // 1. Compute syndromes S_0 .. S_{nsym-1}
        val syndromes = IntArray(nsym)
        var maxSyndrome = 0
        for (i in 0 until nsym) {
            val s = polyEval(msg, pow(2, i))
            syndromes[i] = s
            if (s != 0) maxSyndrome = s
        }
        if (maxSyndrome == 0) {
            return DecodeResult.Repaired(received.copyOfRange(0, received.size - nsym), 0)
        }

        // 2. Berlekamp-Massey to find error locator polynomial (high-to-low degree order)
        // Standard BM uses low-to-high indexing, so we build errLocReversed where index 0 = constant term 1.
        var errLoc = intArrayOf(1)
        var oldLoc = intArrayOf(1)
        for (i in 0 until nsym) {
            var delta = syndromes[i]
            for (j in 1 until errLoc.size) {
                delta = delta xor mul(errLoc[errLoc.size - 1 - j], syndromes[i - j])
            }
            oldLoc = oldLoc + intArrayOf(0)
            if (delta != 0) {
                if (oldLoc.size > errLoc.size) {
                    val newLoc = polyScale(oldLoc, delta)
                    oldLoc = polyScale(errLoc, inv(delta))
                    errLoc = newLoc
                }
                errLoc = polyAdd(errLoc, polyScale(oldLoc, delta))
            }
        }

        // Trim leading zeros
        val firstNonZero = errLoc.indexOfFirst { it != 0 }
        if (firstNonZero < 0) {
            return DecodeResult.Uncorrectable("Empty error locator polynomial")
        }
        errLoc = errLoc.copyOfRange(firstNonZero, errLoc.size)
        val numErrors = errLoc.size - 1
        if (numErrors > nsym / 2) {
            return DecodeResult.Uncorrectable("Errors ($numErrors) exceed ECC capacity (${nsym / 2})")
        }

        // 3. Chien search for error positions
        val errPos = mutableListOf<Int>()
        for (i in msg.indices) {
            // Position i corresponds to x = 2^(msg.size - 1 - i); test root alpha^{-(msg.size-1-i)}
            val xInv = pow(2, (255 - (msg.size - 1 - i) % 255) % 255)
            // errLoc is in highest-power-first order; evaluate errLoc(xInv) where constant term is last:
            // Wait: BM stored constant term at index (size-1) and x^k at index (size-1-k)!
            // Evaluating polyEval(errLoc, xInv) gives sum errLoc[size-1-k] * xInv^k -> 0 at root!
            if (polyEval(errLoc, xInv) == 0) {
                errPos.add(i)
            }
        }
        if (errPos.size != numErrors) {
            return DecodeResult.Uncorrectable("Chien search found ${errPos.size} roots for degree $numErrors")
        }

        // 4. Forney algorithm to compute error magnitudes
        // Syndrome polynomial S(x) = sum S_k x^k (written highest-to-lowest: S_{nsym-1} .. S_0)
        val syndDesc = IntArray(nsym) { idx -> syndromes[nsym - 1 - idx] }
        val prod = polyMul(syndDesc, errLoc)
        // Error evaluator omega(x) = prod mod x^nsym (keep lowest nsym terms, i.e., last nsym elements)
        val omega = prod.copyOfRange(prod.size - nsym, prod.size)

        // Formal derivative of errLoc (in reverse degree order: index size-1 is x^0, size-1-k is x^k)
        // Derivative keeps odd k terms shifted down by 1.
        for (pos in errPos) {
            val power = msg.size - 1 - pos
            val x = pow(2, power % 255)
            val xInv = inv(x)

            // Evaluate formal derivative Lambda'(xInv)
            var deriv = 0
            for (k in 1 until errLoc.size step 2) {
                val coef = errLoc[errLoc.size - 1 - k]
                deriv = deriv xor mul(coef, pow(xInv, k - 1))
            }
            if (deriv == 0) {
                return DecodeResult.Uncorrectable("Zero derivative in Forney algorithm")
            }
            val omegaVal = polyEval(omega, xInv)
            val magnitude = mul(x, div(omegaVal, deriv))
            msg[pos] = msg[pos] xor magnitude
        }

        // 5. Verify all syndromes are now zero
        for (i in 0 until nsym) {
            if (polyEval(msg, pow(2, i)) != 0) {
                return DecodeResult.Uncorrectable("Post-repair syndrome verification failed")
            }
        }

        val repairedData = ByteArray(received.size - nsym) { i -> msg[i].toByte() }
        return DecodeResult.Repaired(repairedData, errPos.size)
    }
}
