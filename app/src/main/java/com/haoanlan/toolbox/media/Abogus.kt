package com.haoanlan.toolbox.media

import java.nio.charset.StandardCharsets
import java.security.SecureRandom

/**
 * Pure-Kotlin a_bogus signer for Douyin web (bdms 1.0.1.20).
 * Ported from Abogus.java (Amor5207/douyin-tv, GPL-3.0).
 */
object Abogus {
    private const val S3 = "ckdp1h4ZKsUB80/Mfvw36XIgR25+WQAlEi7NLboqYTOPuzmFjJnryx9HVGDaStCe"
    private const val S4 = "Dkdpgh2ZmsQB80/MfvV36XI1R45-WUAlEixNLwoqYTOPuzKFjJnry79HbGcaStCe"
    private const val SALT = "dhzx"
    private const val AID = 6383
    private const val PAGE_ID = 41079
    private const val SDK_VERSION = "1.0.1.20"
    private const val ENV = "1536|747|1536|864|1536|834|1536|864|Win32"

    private val TLIST = intArrayOf(
        34, 44, 56, 61, 73, 29, 70, 45, 35, 49,
        38, 66, 51, 68, 28, 48, 64, 47, 30, 71,
        26, 55, 31, 69, 59, 40, 62, 63, 27, 72,
        41, 74, 57, 52, 42, 39, 33, 67, 53, 43,
        65, 46, 36, 24, 60, 32, 79, 80, 84, 85,
    )

    private val RNG = SecureRandom()

    private fun rc4(key: ByteArray, text: ByteArray): ByteArray {
        val s = IntArray(256)
        val k = IntArray(256)
        for (i in 0 until 256) {
            s[i] = 255 - i
            k[i] = key[i % key.size].toInt() and 0xff
        }
        var j = 0
        for (i in 0 until 256) {
            j = (j * s[i] + j + k[i]) % 256
            val t = s[i]
            s[i] = s[j]
            s[j] = t
        }
        val out = ByteArray(text.size)
        var i = 0
        j = 0
        for (n in text.indices) {
            i = (i + 1) % 256
            j = (j + s[i]) % 256
            val t = s[i]
            s[i] = s[j]
            s[j] = t
            out[n] = (text[n].toInt() xor s[(s[i] + s[j]) % 256]).toByte()
        }
        return out
    }

    private fun base64(data: ByteArray, table: String): String {
        val sb = StringBuilder(data.size * 4 / 3 + 4)
        var i = 0
        while (i < data.size) {
            val c1 = data[i++].toInt() and 0xff
            val c2 = if (i < data.size) (data[i++].toInt() and 0xff) else -1
            val c3 = if (i < data.size) (data[i++].toInt() and 0xff) else -1
            var cc = c1 shl 16
            if (c2 >= 0) cc = cc or (c2 shl 8)
            if (c3 >= 0) cc = cc or c3
            sb.append(table[(cc and 16515072) shr 18])
            sb.append(table[(cc and 258048) shr 12])
            if (c2 >= 0) sb.append(table[(cc and 4032) shr 6])
            if (c3 >= 0) sb.append(table[cc and 63])
            if (c2 < 0) sb.append('=')
            if (c3 < 0) sb.append('=')
        }
        return sb.toString()
    }

    private fun u88Transform(u88: IntArray, x: IntArray): ByteArray {
        val out = ByteArray(((u88.size + 2) / 3) * 4)
        var oi = 0
        var xi = 0
        var i = 0
        while (i < u88.size) {
            if (i + 2 < u88.size) {
                val r = x[xi++].toInt() and 0xff
                out[oi++] = ((r and 145) or (u88[i] and 110)).toByte()
                out[oi++] = ((r and 66) or (u88[i + 1] and 189)).toByte()
                out[oi++] = ((r and 44) or (u88[i + 2] and 211)).toByte()
                out[oi++] = ((u88[i] and 145) or (u88[i + 1] and 66) or (u88[i + 2] and 44)).toByte()
            } else {
                out[oi++] = u88[i].toByte()
                if (i + 1 < u88.size) out[oi++] = u88[i + 1].toByte()
            }
            i += 3
        }
        if (oi == out.size) return out
        return out.copyOf(oi)
    }

    private fun buildU88(
        query: String,
        form: String,
        userAgent: String,
        now: Long,
        enterPageTs: Long,
        env: String,
        u86: IntArray,
    ): IntArray {
        val salted = query.endsWith(SALT)
        val u18 = Sm3.twice((if (salted) query else query + SALT).toByteArray(StandardCharsets.UTF_8))
        val u19 = Sm3.twice((form + SALT).toByteArray(StandardCharsets.UTF_8))

        val uaKey = byteArrayOf(0, 129.toByte(), 14)
        val rc = rc4(uaKey, userAgent.trim().toByteArray(StandardCharsets.UTF_8))
        val uaEncode = base64(rc, S3)
        val u21 = Sm3.hash(uaEncode.toByteArray(StandardCharsets.UTF_8))

        val u16 = 129
        val ink = now - 1

        val u = IntArray(88)
        u[8] = PAGE_ID
        u[9] = AID
        u[12] = 3
        u[14] = now.toInt()
        u[16] = u16
        u[17] = 14
        u[22] = ink.toInt()
        u[24] = 41
        u[26] = ((now - 1721836800000L) / 1000L / 60L / 60L / 24L / 14L).toInt()
        u[27] = 6
        u[28] = ((now - enterPageTs + 3) and 255L).toInt()
        u[29] = (now and 255L).toInt()
        u[30] = ((now shr 8) and 255L).toInt()
        u[31] = ((now shr 16) and 255L).toInt()
        u[32] = ((now shr 24) and 255L).toInt()
        u[33] = ((now shr 32) and 255L).toInt()
        u[34] = ((now shr 40) and 255L).toInt()
        u[35] = u16 and 255
        u[36] = (u16 shr 8) and 255
        u[38] = 75
        u[39] = 0
        u[44] = u[17] and 255
        u[45] = (u[17] shr 8) and 255
        u[46] = (u[17] shr 16) and 255
        u[47] = (u[17] shr 24) and 255
        u[48] = u18[9].toInt() and 0xff
        u[49] = u18[18].toInt() and 0xff
        u[51] = 11
        u[52] = u19[10].toInt() and 0xff
        u[53] = u19[19].toInt() and 0xff
        u[55] = u19[4].toInt() and 0xff
        u[56] = u21[11].toInt() and 0xff
        u[57] = u21[21].toInt() and 0xff
        u[59] = 12
        u[60] = (ink and 255L).toInt()
        u[61] = ((ink shr 8) and 255L).toInt()
        u[62] = ((ink shr 16) and 255L).toInt()
        u[63] = ((ink shr 24) and 255L).toInt()
        u[64] = ((ink shr 32) and 255L).toInt()
        u[65] = ((ink shr 40) and 255L).toInt()
        u[66] = u[12]
        u[67] = PAGE_ID and 255
        u[68] = (PAGE_ID shr 8) and 255
        u[69] = (PAGE_ID shr 16) and 255
        u[70] = (PAGE_ID shr 24) and 255
        u[71] = AID and 255
        u[72] = (AID shr 8) and 255
        u[73] = (AID shr 16) and 255
        u[74] = (AID shr 24) and 255

        val envCodes = IntArray(env.length) { env[it].code and 0xff }
        u[78] = envCodes.size
        u[79] = u[78] and 255
        u[80] = (u[78] shr 8) and 255
        val tail = ((now + 3) and 255L).toString() + ","
        val tailCodes = IntArray(tail.length) { tail[it].code and 0xff }
        u[83] = tailCodes.size
        u[84] = u[83] and 255
        u[85] = (u[83] shr 8) and 255

        var x = u86[0]
        for (i in 1 until 8) x = x xor u86[i]
        x = x xor u[24] xor u[26] xor u[27] xor u[28] xor u[29] xor u[30] xor u[31] xor u[32] xor u[33] xor u[34]
        x = x xor u[35] xor u[36] xor u[38] xor u[39] xor u[40] xor u[41] xor u[42] xor u[43] xor u[44] xor u[45]
        x = x xor u[46] xor u[47] xor u[48] xor u[49] xor u[51] xor u[52] xor u[53] xor u[55] xor u[56] xor u[57]
        x = x xor u[59] xor u[60] xor u[61] xor u[62] xor u[63] xor u[64] xor u[65] xor u[66] xor u[67] xor u[68]
        x = x xor u[69] xor u[70] xor u[71] xor u[72] xor u[73] xor u[74] xor u[79] xor u[80] xor u[84] xor u[85]
        u[87] = x and 255

        val out = IntArray(96)
        var oi = 0
        for (idx in TLIST) out[oi++] = u[idx]
        for (i in envCodes) out[oi++] = i
        for (i in tailCodes) out[oi++] = i
        out[oi] = u[87]
        return out
    }

    private fun generate(
        query: String,
        form: String,
        userAgent: String,
        now: Long,
        enterPageTs: Long,
        env: String,
        u86: IntArray,
        head: IntArray,
        x: IntArray,
    ): String {
        val u88 = buildU88(query, form, userAgent, now, enterPageTs, env, u86)
        val body = u88Transform(u88, x)
        val plain = ByteArray(8 + body.size)
        for (i in 0 until 8) plain[i] = u86[i].toByte()
        System.arraycopy(body, 0, plain, 8, body.size)
        val crypt = rc4(byteArrayOf(211.toByte()), plain)
        val framed = ByteArray(4 + crypt.size)
        for (i in 0 until 4) framed[i] = head[i].toByte()
        System.arraycopy(crypt, 0, framed, 4, crypt.size)
        return base64(framed, S4)
    }

    fun sign(query: String, userAgent: String): String {
        val u86 = IntArray(8) { RNG.nextInt(256) }
        val head = IntArray(4)
        head[0] = 0x01 or (RNG.nextInt(256) and 0xaa)
        head[1] = 0x02 or (RNG.nextInt(256) and 0x55)
        head[2] = 0x50 or (RNG.nextInt(256) and 0x2a)
        head[3] = 0x02 or (RNG.nextInt(256) and 0x15)
        val x = IntArray(32) { RNG.nextInt(256) }
        val now = System.currentTimeMillis()
        return generate(query, "", userAgent, now, now, ENV, u86, head, x)
    }
}
