package com.haoanlan.toolbox.media

/**
 * SM3 256-bit hash, byte-compatible with the Douyin web signer.
 * Ported from Sm3.java (Amor5207/douyin-tv, GPL-3.0).
 */
object Sm3 {
    private val IV = intArrayOf(
        0x7380166f, 0x4914b2b9, 0x172442d7, 0xda8a0600.toInt(),
        0xa96f30bc.toInt(), 0x163138aa, 0xe38dee4d.toInt(), 0xb0fb0e4e.toInt(),
    )

    fun hash(data: ByteArray): ByteArray {
        val reg = IV.copyOf()
        val bitLen = data.size.toLong() * 8L
        val total = ((data.size + 8) / 64 + 1) * 64
        val buf = ByteArray(total)
        System.arraycopy(data, 0, buf, 0, data.size)
        buf[data.size] = 0x80.toByte()
        for (i in 0 until 8) {
            buf[total - 8 + i] = (bitLen ushr (56 - 8 * i)).toByte()
        }
        val w = IntArray(68)
        val w1 = IntArray(64)
        var off = 0
        while (off < total) {
            for (i in 0 until 16) {
                val p = off + i * 4
                w[i] = ((buf[p].toInt() and 0xff) shl 24) or
                    ((buf[p + 1].toInt() and 0xff) shl 16) or
                    ((buf[p + 2].toInt() and 0xff) shl 8) or
                    (buf[p + 3].toInt() and 0xff)
            }
            for (i in 16 until 68) {
                var a = w[i - 16] xor w[i - 9] xor Integer.rotateLeft(w[i - 3], 15)
                a = a xor Integer.rotateLeft(a, 15) xor Integer.rotateLeft(a, 23)
                w[i] = a xor Integer.rotateLeft(w[i - 13], 7) xor w[i - 6]
            }
            for (i in 0 until 64) w1[i] = w[i] xor w[i + 4]

            var a = reg[0]
            var b = reg[1]
            var c = reg[2]
            var d = reg[3]
            var e = reg[4]
            var f = reg[5]
            var g = reg[6]
            var h = reg[7]
            for (j in 0 until 64) {
                val t = if (j < 16) 0x79cc4519 else 0x7a879d8a
                val ss1 = Integer.rotateLeft(
                    Integer.rotateLeft(a, 12) + e + Integer.rotateLeft(t, j),
                    7,
                )
                val ss2 = ss1 xor Integer.rotateLeft(a, 12)
                val ff = if (j < 16) (a xor b xor c) else ((a and b) or (a and c) or (b and c))
                val gg = if (j < 16) (e xor f xor g) else ((e and f) or (e.inv() and g))
                val tt1 = ff + d + ss2 + w1[j]
                val tt2 = gg + h + ss1 + w[j]
                d = c
                c = Integer.rotateLeft(b, 9)
                b = a
                a = tt1
                h = g
                g = Integer.rotateLeft(f, 19)
                f = e
                e = tt2 xor Integer.rotateLeft(tt2, 9) xor Integer.rotateLeft(tt2, 17)
            }
            reg[0] = reg[0] xor a
            reg[1] = reg[1] xor b
            reg[2] = reg[2] xor c
            reg[3] = reg[3] xor d
            reg[4] = reg[4] xor e
            reg[5] = reg[5] xor f
            reg[6] = reg[6] xor g
            reg[7] = reg[7] xor h
            off += 64
        }
        val out = ByteArray(32)
        for (i in 0 until 8) {
            val v = reg[i]
            out[i * 4] = (v ushr 24).toByte()
            out[i * 4 + 1] = (v ushr 16).toByte()
            out[i * 4 + 2] = (v ushr 8).toByte()
            out[i * 4 + 3] = v.toByte()
        }
        return out
    }

    fun twice(data: ByteArray): ByteArray = hash(hash(data))
}
