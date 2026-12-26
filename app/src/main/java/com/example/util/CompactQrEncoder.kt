package com.example.util

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Canvas

/**
 * Pure Kotlin ISO/IEC 18004 QR Code encoder (Byte mode, EC Level L, Versions 1..8 -> 21..49 modules).
 * Zero external library or network requirement — encodes UPI payment URIs and document verification payloads.
 */
data class CompactQrMatrix(
    val size: Int,
    val modules: BooleanArray
) {
    fun get(row: Int, col: Int): Boolean = modules[row * size + col]

    override fun equals(other: Any?): Boolean =
        this === other || (other is CompactQrMatrix && size == other.size && modules.contentEquals(other.modules))

    override fun hashCode(): Int = 31 * size + modules.contentHashCode()
}

object CompactQrEncoder {

    private data class VersionSpec(
        val version: Int,
        val size: Int,
        val dataBytes: Int,
        val ecPerBlock: Int,
        val blocks: Int,
        val remainderBits: Int,
        val alignCenters: IntArray
    )

    private val VERSIONS = arrayOf(
        VersionSpec(1, 21, 19, 7, 1, 0, intArrayOf()),
        VersionSpec(2, 25, 34, 10, 1, 7, intArrayOf(6, 18)),
        VersionSpec(3, 29, 55, 15, 1, 7, intArrayOf(6, 22)),
        VersionSpec(4, 33, 80, 20, 1, 7, intArrayOf(6, 26)),
        VersionSpec(5, 37, 108, 26, 1, 7, intArrayOf(6, 30)),
        VersionSpec(6, 41, 136, 18, 2, 7, intArrayOf(6, 34)),
        VersionSpec(7, 45, 156, 20, 2, 0, intArrayOf(6, 22, 38)),
        VersionSpec(8, 49, 194, 24, 2, 0, intArrayOf(6, 24, 42))
    )

    private val EXP = IntArray(512)
    private val LOG = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            EXP[i] = x
            LOG[x] = i
            x = x shl 1
            if (x >= 256) x = x xor 0x11D
        }
        for (i in 255 until 512) {
            EXP[i] = EXP[i - 255]
        }
    }

    private fun gfMul(a: Int, b: Int): Int =
        if (a == 0 || b == 0) 0 else EXP[LOG[a] + LOG[b]]

    private fun rsRemainder(data: ByteArray, offset: Int, len: Int, ecCount: Int): ByteArray {
        val gen = IntArray(ecCount + 1)
        gen[0] = 1
        var deg = 0
        for (i in 0 until ecCount) {
            val root = EXP[i]
            for (j in deg downTo 0) {
                val cur = gen[j]
                gen[j + 1] = gen[j + 1] xor gfMul(cur, 1)
                gen[j] = gfMul(cur, root)
            }
            deg++
        }
        // Reverse gen so gen[0] is highest power coefficient (always 1)
        val divisor = IntArray(ecCount + 1) { idx -> gen[ecCount - idx] }
        val rem = IntArray(ecCount)
        for (i in 0 until len) {
            val factor = (data[offset + i].toInt() and 0xFF) xor rem[0]
            System.arraycopy(rem, 1, rem, 0, ecCount - 1)
            rem[ecCount - 1] = 0
            if (factor != 0) {
                for (j in 0 until ecCount) {
                    rem[j] = rem[j] xor gfMul(divisor[j + 1], factor)
                }
            }
        }
        return ByteArray(ecCount) { rem[it].toByte() }
    }

    fun encodeText(content: String): CompactQrMatrix? {
        if (content.isEmpty()) return null
        val payload = content.toByteArray(Charsets.UTF_8)
        // Byte mode header for v1..v8 = 4 bits mode + 8 bits len = 12 bits (+ 4 bits terminator <= 16 bits)
        val spec = VERSIONS.firstOrNull { payload.size + 2 <= it.dataBytes } ?: return null

        val totalDataBits = spec.dataBytes * 8
        val bits = BitBuffer()
        bits.appendBits(0b0100, 4)
        bits.appendBits(payload.size, 8)
        for (b in payload) {
            bits.appendBits(b.toInt() and 0xFF, 8)
        }
        val terminatorBits = (totalDataBits - bits.length).coerceIn(0, 4)
        bits.appendBits(0, terminatorBits)
        while (bits.length % 8 != 0) {
            bits.appendBit(0)
        }
        val dataBytes = ByteArray(spec.dataBytes)
        val filledBytes = bits.length / 8
        for (i in 0 until filledBytes) {
            dataBytes[i] = bits.byteAt(i)
        }
        for (i in filledBytes until spec.dataBytes) {
            dataBytes[i] = (if ((i - filledBytes) % 2 == 0) 0xEC else 0x11).toByte()
        }

        // Split into spec.blocks equal blocks, compute EC and interleave
        val blockLen = spec.dataBytes / spec.blocks
        val blockEc = Array(spec.blocks) { b ->
            rsRemainder(dataBytes, b * blockLen, blockLen, spec.ecPerBlock)
        }
        val finalBits = BitBuffer()
        for (j in 0 until blockLen) {
            for (b in 0 until spec.blocks) {
                finalBits.appendBits(dataBytes[b * blockLen + j].toInt() and 0xFF, 8)
            }
        }
        for (j in 0 until spec.ecPerBlock) {
            for (b in 0 until spec.blocks) {
                finalBits.appendBits(blockEc[b][j].toInt() and 0xFF, 8)
            }
        }
        for (i in 0 until spec.remainderBits) {
            finalBits.appendBit(0)
        }

        val size = spec.size
        val isFn = BooleanArray(size * size)
        val fnVals = BooleanArray(size * size)
        placeFunctionPatterns(spec, isFn, fnVals)

        val baseModules = fnVals.copyOf()
        placeDataBits(size, isFn, baseModules, finalBits)

        var bestMask = 0
        var bestScore = Int.MAX_VALUE
        var bestModules = BooleanArray(size * size)
        for (mask in 0..7) {
            val candidate = baseModules.copyOf()
            applyMask(size, isFn, candidate, mask)
            writeFormatBits(size, candidate, mask)
            if (spec.version >= 7) {
                writeVersionBits(spec.version, size, candidate)
            }
            val score = penaltyScore(size, candidate)
            if (score < bestScore) {
                bestScore = score
                bestMask = mask
                bestModules = candidate
            }
        }
        if (bestScore == Int.MAX_VALUE) {
            applyMask(size, isFn, baseModules, bestMask)
            writeFormatBits(size, baseModules, bestMask)
            bestModules = baseModules
        }
        return CompactQrMatrix(size = size, modules = bestModules)
    }

    fun toBitmap(matrix: CompactQrMatrix, pixelSize: Int, quietModules: Int = 2): Bitmap {
        val out = Bitmap.createBitmap(pixelSize, pixelSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        drawOnCanvas(canvas, matrix, 0f, 0f, pixelSize.toFloat(), quietModules)
        return out
    }

    fun drawOnCanvas(
        canvas: Canvas,
        matrix: CompactQrMatrix,
        left: Float,
        top: Float,
        squareSize: Float,
        quietModules: Int = 2,
        darkColor: Int = Color.BLACK,
        lightColor: Int = Color.WHITE
    ) {
        val bgPaint = Paint().apply { color = lightColor; style = Paint.Style.FILL; isAntiAlias = false }
        val fgPaint = Paint().apply { color = darkColor; style = Paint.Style.FILL; isAntiAlias = false }
        canvas.drawRect(left, top, left + squareSize, top + squareSize, bgPaint)
        val totalModules = matrix.size + 2 * quietModules
        val step = squareSize / totalModules.toFloat()
        for (r in 0 until matrix.size) {
            for (c in 0 until matrix.size) {
                if (matrix.get(r, c)) {
                    val x = left + (c + quietModules) * step
                    val y = top + (r + quietModules) * step
                    canvas.drawRect(x, y, x + step + 0.05f, y + step + 0.05f, fgPaint)
                }
            }
        }
    }

    private fun placeFunctionPatterns(spec: VersionSpec, isFn: BooleanArray, vals: BooleanArray) {
        val size = spec.size
        fun setFn(r: Int, c: Int, dark: Boolean) {
            if (r in 0 until size && c in 0 until size) {
                isFn[r * size + c] = true
                vals[r * size + c] = dark
            }
        }
        fun drawFinderWithSep(r0: Int, c0: Int) {
            for (dr in -1..7) {
                for (dc in -1..7) {
                    val r = r0 + dr
                    val c = c0 + dc
                    if (r !in 0 until size || c !in 0 until size) continue
                    val inFinder = dr in 0..6 && dc in 0..6
                    val dark = inFinder && (
                        dr == 0 || dr == 6 || dc == 0 || dc == 6 || (dr in 2..4 && dc in 2..4)
                        )
                    setFn(r, c, dark)
                }
            }
        }
        drawFinderWithSep(0, 0)
        drawFinderWithSep(0, size - 7)
        drawFinderWithSep(size - 7, 0)

        // Alignment patterns
        val centers = spec.alignCenters
        for (cy in centers) {
            for (cx in centers) {
                if (isFn[cy * size + cx]) continue
                for (dr in -2..2) {
                    for (dc in -2..2) {
                        val dark = dr == -2 || dr == 2 || dc == -2 || dc == 2 || (dr == 0 && dc == 0)
                        setFn(cy + dr, cx + dc, dark)
                    }
                }
            }
        }

        // Timing patterns
        for (i in 8 until size - 8) {
            val dark = i % 2 == 0
            if (!isFn[6 * size + i]) setFn(6, i, dark)
            if (!isFn[i * size + 6]) setFn(i, 6, dark)
        }

        // Dark module + reserve format info strips
        setFn(size - 8, 8, true)
        for (i in 0..8) {
            if (i != 6) {
                if (!isFn[8 * size + i]) setFn(8, i, false)
                if (!isFn[i * size + 8]) setFn(i, 8, false)
            }
        }
        for (i in size - 8 until size) {
            if (!isFn[8 * size + i]) setFn(8, i, false)
            if (!isFn[i * size + 8]) setFn(i, 8, false)
        }

        // Version info reserve for version >= 7
        if (spec.version >= 7) {
            for (i in 0 until 6) {
                for (j in 0 until 3) {
                    setFn(i, size - 11 + j, false)
                    setFn(size - 11 + j, i, false)
                }
            }
        }
    }

    private fun placeDataBits(size: Int, isFn: BooleanArray, modules: BooleanArray, bits: BitBuffer) {
        var bitIndex = 0
        var col = size - 1
        var upward = true
        while (col > 0) {
            if (col == 6) col--
            for (step in 0 until size) {
                val r = if (upward) size - 1 - step else step
                for (dx in 0..1) {
                    val c = col - dx
                    if (!isFn[r * size + c]) {
                        modules[r * size + c] = if (bitIndex < bits.length) bits.bitAt(bitIndex) == 1 else false
                        bitIndex++
                    }
                }
            }
            upward = !upward
            col -= 2
        }
    }

    private fun applyMask(size: Int, isFn: BooleanArray, modules: BooleanArray, mask: Int) {
        for (r in 0 until size) {
            for (c in 0 until size) {
                if (isFn[r * size + c]) continue
                val invert = when (mask) {
                    0 -> (r + c) % 2 == 0
                    1 -> r % 2 == 0
                    2 -> c % 3 == 0
                    3 -> (r + c) % 3 == 0
                    4 -> (r / 2 + c / 3) % 2 == 0
                    5 -> (r * c) % 2 + (r * c) % 3 == 0
                    6 -> ((r * c) % 2 + (r * c) % 3) % 2 == 0
                    else -> ((r + c) % 2 + (r * c) % 3) % 2 == 0
                }
                if (invert) {
                    modules[r * size + c] = !modules[r * size + c]
                }
            }
        }
    }

    private fun bchRemainder(value: Int, poly: Int, polyBits: Int): Int {
        var rem = value shl (polyBits - 1)
        val topBit = 1 shl (polyBits - 1)
        while (Integer.SIZE - Integer.numberOfLeadingZeros(rem) >= polyBits) {
            val shift = (Integer.SIZE - Integer.numberOfLeadingZeros(rem)) - polyBits
            rem = rem xor (poly shl shift)
        }
        return rem and (topBit - 1)
    }

    private fun writeFormatBits(size: Int, modules: BooleanArray, mask: Int) {
        // EC Level L = 01
        val data = (0b01 shl 3) or (mask and 0b111)
        val rem = bchRemainder(data, 0x537, 11)
        val bits = ((data shl 10) or rem) xor 0x5412

        for (i in 0 until 15) {
            val mod = ((bits ushr i) and 1) == 1
            // Strip 1: top-left
            when {
                i < 6 -> modules[i * size + 8] = mod
                i < 8 -> modules[(i + 1) * size + 8] = mod
                else -> modules[(size - 15 + i) * size + 8] = mod
            }
            // Strip 2: horizontal
            when {
                i < 8 -> modules[8 * size + (size - 1 - i)] = mod
                i < 9 -> modules[8 * size + 15 - i] = mod
                else -> modules[8 * size + (14 - i)] = mod
            }
        }
    }

    private fun writeVersionBits(version: Int, size: Int, modules: BooleanArray) {
        val rem = bchRemainder(version, 0x1F25, 13)
        val bits = (version shl 12) or rem
        var idx = 0
        for (i in 0 until 6) {
            for (j in 0 until 3) {
                val mod = ((bits ushr idx) and 1) == 1
                modules[i * size + (size - 11 + j)] = mod
                modules[(size - 11 + j) * size + i] = mod
                idx++
            }
        }
    }

    private fun penaltyScore(size: Int, m: BooleanArray): Int {
        var score = 0
        // N1 horizontal and vertical runs >= 5
        for (r in 0 until size) {
            var runColor = m[r * size]
            var runLen = 1
            for (c in 1 until size) {
                val v = m[r * size + c]
                if (v == runColor) {
                    runLen++
                } else {
                    if (runLen >= 5) score += 3 + (runLen - 5)
                    runColor = v
                    runLen = 1
                }
            }
            if (runLen >= 5) score += 3 + (runLen - 5)
        }
        for (c in 0 until size) {
            var runColor = m[c]
            var runLen = 1
            for (r in 1 until size) {
                val v = m[r * size + c]
                if (v == runColor) {
                    runLen++
                } else {
                    if (runLen >= 5) score += 3 + (runLen - 5)
                    runColor = v
                    runLen = 1
                }
            }
            if (runLen >= 5) score += 3 + (runLen - 5)
        }
        // N2 2x2 uniform blocks
        for (r in 0 until size - 1) {
            for (c in 0 until size - 1) {
                val v = m[r * size + c]
                if (v == m[r * size + c + 1] && v == m[(r + 1) * size + c] && v == m[(r + 1) * size + c + 1]) {
                    score += 3
                }
            }
        }
        // N4 balance penalty
        var darkCount = 0
        for (v in m) if (v) darkCount++
        val pct5 = Math.abs((darkCount * 200 / m.size) - 100) / 10
        score += pct5 * 10
        return score
    }

    private class BitBuffer {
        private var bytes = ByteArray(64)
        var length = 0
            private set

        fun appendBit(bit: Int) {
            val byteIdx = length ushr 3
            if (byteIdx >= bytes.size) {
                bytes = bytes.copyOf(bytes.size * 2)
            }
            if ((bit and 1) == 1) {
                bytes[byteIdx] = (bytes[byteIdx].toInt() or (1 shl (7 - (length and 7)))).toByte()
            }
            length++
        }

        fun appendBits(value: Int, numBits: Int) {
            for (i in (numBits - 1) downTo 0) {
                appendBit((value ushr i) and 1)
            }
        }

        fun bitAt(index: Int): Int =
            (bytes[index ushr 3].toInt() ushr (7 - (index and 7))) and 1

        fun byteAt(index: Int): Byte = bytes[index]
    }
}
