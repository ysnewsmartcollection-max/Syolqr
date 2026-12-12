# SYQR – Experimental Starmoon Format Specification (v1)

**Tagline:** ONE CODE – ALL POSSIBILITIES  
**Brand Identity:** Four C-shaped crescent moons around one central 4-point star.

---

## 1. Overview
SYQR (`SYQR_STARMOON`) is an experimental, machine-readable 2D matrix symbology engineered independently from ISO/IEC 18004 (Standard QR). Rather than recoloring standard square finder patterns, SYQR uses a deterministic Starmoon visual topology, explicit orientation asymmetry, 3x-redundant 12-bit format headers, CRC-16/CCITT integrity verification, and Reed-Solomon GF(256) forward error correction.

---

## 2. Matrix Versions & Capacity

| Version | Matrix Size | Total Modules | Reserved Function Modules | Data + ECC Codewords | ECC Modes |
|---------|-------------|---------------|---------------------------|----------------------|-----------|
| `V1` | `29 x 29` | 841 | 280 | 64 bytes | L (8), M (16), Q (24), H (32) |
| `V2` | `37 x 37` | 1,369 | 296 | 124 bytes | L (16), M (32), Q (48), H (60) |
| `V3` | `45 x 45` | 2,025 | 312 | 200 bytes | L (24), M (48), Q (72), H (96) |
| `V4` | `53 x 53` | 2,809 | 328 | 296 bytes | L (36), M (72), Q (108), H (140) |
| `V5` | `61 x 61` | 3,721 | 344 | 408 bytes | L (48), M (96), Q (144), H (188) |
| `V6` | `69 x 69` | 4,761 | 360 | 540 bytes | L (64), M (128), Q (192), H (252) |

---

## 3. Starmoon Structural Geometry & Orientation Detection

Every SYQR symbol places five `7 x 7` landmark glyphs surrounded by a 1-module clear separator ring (`8 x 8` corner exclusion boxes, `9 x 9` central exclusion box):

1. **Four C-Shaped Crescent Moons (Corners):**
   - **Top-Left:** Open crescent facing **RIGHT** (`CrescentDir.RIGHT`)
   - **Top-Right:** Open crescent facing **LEFT** (`CrescentDir.LEFT`)
   - **Bottom-Right:** Open crescent facing **UP** (`CrescentDir.UP`) — *unique rotational anchor*
   - **Bottom-Left:** Open crescent facing **LEFT** (`CrescentDir.LEFT`)
   - Because `Bottom-Right` faces `UP`, any `0°`, `90°`, `180°`, or `270°` rotation produces a distinct 4-corner signature, enabling unambiguous automatic de-rotation during decoding.
2. **Central Starmoon Star:**
   - A `7 x 7` 4-point star centered at `(size / 2, size / 2)` inside a `9 x 9` clear halo.
3. **Timing Strips:**
   - Alternating `1/0` modules along row `6` and column `6` between the corner rings (`8 .. size - 9`).
4. **Triple-Redundant Format Words (12 bits each):**
   - Written identically in 3 locations for damage resilience:
     - Row `8`, columns `0..11`
     - Column `8`, rows `0..11`
     - Row `size - 9`, columns `size - 12 .. size - 1`
   - Bit layout (`12 bits`):
     - Bits `11..9`: Version index (`0..5` -> `V1..V6`)
     - Bits `8..7`: ECC level (`0=L, 1=M, 2=Q, 3=H`)
     - Bits `6..4`: Deterministic checkerboard/stripe data mask ID (`0..7`)
     - Bits `3..0`: 4-bit Hamming/XOR parity nibble over bits `11..4`

---

## 4. Binary Packet Framing (`SyqrPacket`)

```
+--------+--------+---------+------------+------------------+----------+
| Magic  | Flags  | Type    | Length     | Payload          | CRC-16   |
| 2B     | 1B     | 1B      | 2B (BE)    | N bytes          | 2B (BE)  |
| "SY"   | E|S|V1 | 1..25   | 0..65535   | UTF-8 / Cipher   | CCITT    |
+--------+--------+---------+------------+------------------+----------+
```

- **Magic (`0x53, 0x59`):** ASCII `"SY"` identifies an authentic SYQR frame.
- **Flags (`1 byte`):**
  - Bit `0` (`0x01`): Payload encrypted (`AES-256-GCM`)
  - Bit `1` (`0x02`): Payload digitally signed (`HMAC-SHA256`)
  - Bits `7..4`: Protocol version (`0x1` = v1, forward-compatible)
- **Content Type (`1 byte`):** Maps to Universal QR Types `1..25`.
- **CRC-16/CCITT (`0x1021`, seed `0xFFFF`):** Computed over `Magic + Flags + Type + Length + Payload`.

---

## 5. Error Correction & Masking

- **Field:** Galois Field $GF(2^8)$ with primitive polynomial $x^8 + x^4 + x^3 + x^2 + 1$ (`0x11D`).
- **Reed-Solomon:** Generator polynomial $g(x) = \prod_{i=0}^{t-1}(x - \alpha^i)$ (`fcr = 0`). Supports single-block or multi-block interleaved encoding (V1/V2 single block; V3–V6 interleaved blocks with max 255 bytes per block).
- **Decoding:** Syndrome calculation -> Berlekamp-Massey error-locator polynomial -> Chien search -> Forney error magnitude (`x_i * Omega(x_i^-1) / Lambda'(x_i^-1)`) -> CRC-16 verification.
- **Mask Selection:** Masks `0..7` are evaluated after placement to minimize long run-lengths and balance 0/1 module density.

---

## 6. Cryptographic Security Envelope

- **Encryption (`SYQR-ENC1:...`):** PBKDF2-HMAC-SHA256 (30,000 iterations, random 16-byte salt) deriving a 256-bit AES key, encrypting with AES-256-GCM (random 12-byte IV, 128-bit authentication tag).
- **Digital Signature (`syqr_sig` JSON envelope):** Canonical envelope `{ "syqr_sig": 1, "iss": ..., "ts": ..., "data": ..., "hmac": ... }` using HMAC-SHA256 with constant-time verification.
- **Anti-Phishing Analysis:** Structural inspection of scanned URLs/URIs flagging plain HTTP, IP literals, userinfo `@` spoofing, lookalike Punycode (`xn--`), risky TLDs, and high-entropy query traps.
