package com.myquest.protocol.crypto

internal object NaCl {

    private val SIGMA = byteArrayOf(101, 120, 112, 97, 110, 100, 32, 51, 50, 45, 98, 121, 116, 101, 32, 107)
    private val NINE = ByteArray(32).also { it[0] = 9 }
    private val MINUSP = intArrayOf(5, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 252)

    private fun gf(): LongArray = LongArray(16)

    private fun gf(init: IntArray): LongArray {
        val r = LongArray(16)
        for (i in init.indices) r[i] = init[i].toLong()
        return r
    }

    private val F121665 = gf(intArrayOf(0xDB41, 1))

    private fun car25519(o: LongArray) {
        for (i in 0 until 16) {
            o[i] += (1L shl 16)
            val c = o[i] shr 16
            o[(i + 1) * (if (i < 15) 1 else 0)] += c - 1 + 37 * (c - 1) * (if (i == 15) 1 else 0)
            o[i] -= c shl 16
        }
    }

    private fun sel25519(p: LongArray, q: LongArray, b: Int) {
        val c = (b - 1).inv().toLong()
        for (i in 0 until 16) {
            val t = c and (p[i] xor q[i])
            p[i] = p[i] xor t
            q[i] = q[i] xor t
        }
    }

    private fun pack25519(o: ByteArray, n: LongArray) {
        val m = gf()
        val t = gf()
        for (i in 0 until 16) t[i] = n[i]
        car25519(t); car25519(t); car25519(t)
        for (j in 0 until 2) {
            m[0] = t[0] - 0xffed
            for (i in 1 until 15) {
                m[i] = t[i] - 0xffff - ((m[i - 1] shr 16) and 1)
                m[i - 1] = m[i - 1] and 0xffff
            }
            m[15] = t[15] - 0x7fff - ((m[14] shr 16) and 1)
            val b = (m[15] shr 16) and 1
            m[14] = m[14] and 0xffff
            sel25519(t, m, (1 - b).toInt())
        }
        for (i in 0 until 16) {
            o[2 * i] = (t[i] and 0xff).toByte()
            o[2 * i + 1] = (t[i] shr 8).toByte()
        }
    }

    private fun unpack25519(o: LongArray, n: ByteArray) {
        for (i in 0 until 16) o[i] = (n[2 * i].toLong() and 0xff) + ((n[2 * i + 1].toLong() and 0xff) shl 8)
        o[15] = o[15] and 0x7fff
    }

    private fun add(o: LongArray, a: LongArray, b: LongArray) {
        for (i in 0 until 16) o[i] = a[i] + b[i]
    }

    private fun sub(o: LongArray, a: LongArray, b: LongArray) {
        for (i in 0 until 16) o[i] = a[i] - b[i]
    }

    private fun mul(o: LongArray, a: LongArray, b: LongArray) {
        val t = LongArray(31)
        for (i in 0 until 16) for (j in 0 until 16) t[i + j] += a[i] * b[j]
        for (i in 0 until 15) t[i] += 38 * t[i + 16]
        for (i in 0 until 16) o[i] = t[i]
        car25519(o); car25519(o)
    }

    private fun sq(o: LongArray, a: LongArray) = mul(o, a, a)

    private fun inv25519(o: LongArray, i: LongArray) {
        val c = gf()
        for (a in 0 until 16) c[a] = i[a]
        for (a in 253 downTo 0) {
            sq(c, c)
            if (a != 2 && a != 4) mul(c, c, i)
        }
        for (a in 0 until 16) o[a] = c[a]
    }

    fun scalarMult(q: ByteArray, n: ByteArray, p: ByteArray) {
        val z = ByteArray(32)
        val x = gf()
        val a = gf(); val b = gf(); val c = gf(); val d = gf(); val e = gf(); val f = gf()
        for (i in 0 until 31) z[i] = n[i]
        z[31] = ((n[31].toInt() and 127) or 64).toByte()
        z[0] = (z[0].toInt() and 248).toByte()
        unpack25519(x, p)
        for (i in 0 until 16) {
            b[i] = x[i]; a[i] = 0; c[i] = 0; d[i] = 0
        }
        a[0] = 1; d[0] = 1
        for (i in 254 downTo 0) {
            val r = (z[i ushr 3].toInt() ushr (i and 7)) and 1
            sel25519(a, b, r); sel25519(c, d, r)
            add(e, a, c); sub(a, a, c); add(c, b, d); sub(b, b, d)
            sq(d, e); sq(f, a); mul(a, c, a); mul(c, b, e); add(e, a, c); sub(a, a, c)
            sq(b, a); sub(c, d, f); mul(a, c, F121665); add(a, a, d); mul(c, c, a)
            mul(a, d, f); mul(d, b, x); sq(b, e)
            sel25519(a, b, r); sel25519(c, d, r)
        }
        inv25519(c, c)
        mul(a, a, c)
        pack25519(q, a)
    }

    fun scalarMultBase(q: ByteArray, n: ByteArray) = scalarMult(q, n, NINE)

    private fun ld32(x: ByteArray, off: Int): Int {
        var u = x[off + 3].toInt() and 0xff
        u = (u shl 8) or (x[off + 2].toInt() and 0xff)
        u = (u shl 8) or (x[off + 1].toInt() and 0xff)
        return (u shl 8) or (x[off].toInt() and 0xff)
    }

    private fun st32(x: ByteArray, off: Int, u0: Int) {
        var u = u0
        for (i in 0 until 4) {
            x[off + i] = (u and 0xff).toByte()
            u = u ushr 8
        }
    }

    private fun rol(x: Int, c: Int): Int = (x shl c) or (x ushr (32 - c))

    private fun core(out: ByteArray, inp: ByteArray, k: ByteArray, c: ByteArray, h: Boolean) {
        val w = IntArray(16); val x = IntArray(16); val y = IntArray(16); val t = IntArray(4)
        for (i in 0 until 4) {
            x[5 * i] = ld32(c, 4 * i)
            x[1 + i] = ld32(k, 4 * i)
            x[6 + i] = ld32(inp, 4 * i)
            x[11 + i] = ld32(k, 16 + 4 * i)
        }
        for (i in 0 until 16) y[i] = x[i]
        for (i in 0 until 20) {
            for (j in 0 until 4) {
                for (m in 0 until 4) t[m] = x[(5 * j + 4 * m) % 16]
                t[1] = t[1] xor rol(t[0] + t[3], 7)
                t[2] = t[2] xor rol(t[1] + t[0], 9)
                t[3] = t[3] xor rol(t[2] + t[1], 13)
                t[0] = t[0] xor rol(t[3] + t[2], 18)
                for (m in 0 until 4) w[4 * j + (j + m) % 4] = t[m]
            }
            for (m in 0 until 16) x[m] = w[m]
        }
        if (h) {
            for (i in 0 until 16) x[i] = x[i] + y[i]
            for (i in 0 until 4) {
                x[5 * i] = x[5 * i] - ld32(c, 4 * i)
                x[6 + i] = x[6 + i] - ld32(inp, 4 * i)
            }
            for (i in 0 until 4) {
                st32(out, 4 * i, x[5 * i])
                st32(out, 16 + 4 * i, x[6 + i])
            }
        } else {
            for (i in 0 until 16) st32(out, 4 * i, x[i] + y[i])
        }
    }

    fun coreSalsa20(out: ByteArray, inp: ByteArray, k: ByteArray, c: ByteArray) = core(out, inp, k, c, false)

    fun coreHSalsa20(out: ByteArray, inp: ByteArray, k: ByteArray, c: ByteArray) = core(out, inp, k, c, true)

    private fun streamSalsa20Xor(c: ByteArray, cOff0: Int, m: ByteArray?, mOff0: Int, len: Long, n: ByteArray, nOff: Int, k: ByteArray) {
        if (len == 0L) return
        val z = ByteArray(16); val x = ByteArray(64)
        for (i in 0 until 8) z[i] = n[nOff + i]
        var b = len; var cOff = cOff0; var mOff = mOff0
        while (b >= 64) {
            coreSalsa20(x, z, k, SIGMA)
            for (i in 0 until 64) c[cOff + i] = (((m?.get(mOff + i)?.toInt() ?: 0)) xor x[i].toInt()).toByte()
            var u = 1
            for (i in 8 until 16) {
                u += z[i].toInt() and 0xff
                z[i] = (u and 0xff).toByte()
                u = u ushr 8
            }
            b -= 64; cOff += 64; if (m != null) mOff += 64
        }
        if (b > 0) {
            coreSalsa20(x, z, k, SIGMA)
            for (i in 0 until b.toInt()) c[cOff + i] = (((m?.get(mOff + i)?.toInt() ?: 0)) xor x[i].toInt()).toByte()
        }
    }

    private fun streamXSalsa20Xor(c: ByteArray, cOff: Int, m: ByteArray?, mOff: Int, d: Long, n: ByteArray, k: ByteArray) {
        val s = ByteArray(32)
        coreHSalsa20(s, n, k, SIGMA)
        streamSalsa20Xor(c, cOff, m, mOff, d, n, 16, s)
    }

    private fun add1305(h: IntArray, c: IntArray) {
        var u = 0
        for (j in 0 until 17) {
            u += h[j] + c[j]
            h[j] = u and 255
            u = u ushr 8
        }
    }

    private fun oneTimeAuth(out: ByteArray, outOff: Int, m: ByteArray, mOff0: Int, len: Long, k: ByteArray, kOff: Int) {
        val x = IntArray(17); val r = IntArray(17); val h = IntArray(17); val c = IntArray(17); val g = IntArray(17)
        for (j in 0 until 16) r[j] = k[kOff + j].toInt() and 0xff
        r[3] = r[3] and 15; r[4] = r[4] and 252; r[7] = r[7] and 15; r[8] = r[8] and 252
        r[11] = r[11] and 15; r[12] = r[12] and 252; r[15] = r[15] and 15
        var n = len; var mOff = mOff0
        while (n > 0) {
            for (j in 0 until 17) c[j] = 0
            var j = 0
            while (j < 16 && j < n) {
                c[j] = m[mOff + j].toInt() and 0xff
                j++
            }
            c[j] = 1
            mOff += j; n -= j.toLong()
            add1305(h, c)
            for (i in 0 until 17) {
                x[i] = 0
                for (jj in 0 until 17) x[i] += h[jj] * (if (jj <= i) r[i - jj] else 320 * r[i + 17 - jj])
            }
            for (i in 0 until 17) h[i] = x[i]
            var u = 0
            for (jj in 0 until 16) {
                u += h[jj]; h[jj] = u and 255; u = u ushr 8
            }
            u += h[16]; h[16] = u and 3; u = 5 * (u ushr 2)
            for (jj in 0 until 16) {
                u += h[jj]; h[jj] = u and 255; u = u ushr 8
            }
            u += h[16]; h[16] = u
        }
        for (j in 0 until 17) g[j] = h[j]
        add1305(h, MINUSP)
        val s = -(h[16] ushr 7)
        for (j in 0 until 17) h[j] = h[j] xor (s and (g[j] xor h[j]))
        for (j in 0 until 16) c[j] = k[kOff + 16 + j].toInt() and 0xff
        c[16] = 0
        add1305(h, c)
        for (j in 0 until 16) out[outOff + j] = (h[j] and 0xff).toByte()
    }

    private fun verify16(x: ByteArray, xo: Int, y: ByteArray, yo: Int): Int {
        var d = 0
        for (i in 0 until 16) d = d or ((x[xo + i].toInt() and 0xff) xor (y[yo + i].toInt() and 0xff))
        return (1 and ((d - 1) ushr 8)) - 1
    }

    fun secretBox(c: ByteArray, m: ByteArray, d: Int, n: ByteArray, k: ByteArray): Int {
        if (d < 32) return -1
        streamXSalsa20Xor(c, 0, m, 0, d.toLong(), n, k)
        oneTimeAuth(c, 16, c, 32, (d - 32).toLong(), c, 0)
        for (i in 0 until 16) c[i] = 0
        return 0
    }

    fun secretBoxOpen(m: ByteArray, c: ByteArray, d: Int, n: ByteArray, k: ByteArray): Int {
        if (d < 32) return -1
        val x = ByteArray(32)
        streamXSalsa20Xor(x, 0, null, 0, 32, n, k)
        if (verify16(c, 16, buildAuth(c, d, x)) != 0) return -1
        streamXSalsa20Xor(m, 0, c, 0, d.toLong(), n, k)
        for (i in 0 until 32) m[i] = 0
        return 0
    }

    private fun buildAuth(c: ByteArray, d: Int, key: ByteArray): ByteArray {
        val tag = ByteArray(16)
        oneTimeAuth(tag, 0, c, 32, (d - 32).toLong(), key, 0)
        return tag
    }

    private fun verify16(h: ByteArray, ho: Int, tag: ByteArray): Int = verify16(h, ho, tag, 0)

    fun boxBeforeNm(k: ByteArray, publicKey: ByteArray, privateKey: ByteArray) {
        val s = ByteArray(32)
        scalarMult(s, privateKey, publicKey)
        coreHSalsa20(k, ByteArray(16), s, SIGMA)
    }
}
