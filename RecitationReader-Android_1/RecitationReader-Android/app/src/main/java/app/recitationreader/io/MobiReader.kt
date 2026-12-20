package app.recitationreader.io

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.charset.Charset

/**
 * Reads MOBI / AZW / PRC files (PalmDOC container, MOBI6 text).
 * Supports uncompressed and PalmDOC (LZ77) compression. DRM-protected files,
 * HUFF/CDIC compression and KF8-only (pure AZW3) files are not supported.
 */
object MobiReader {
    fun read(f: File): String {
        val d = f.readBytes()
        if (d.size < 80) throw IOException("Not a valid MOBI file.")
        val numRecords = u16(d, 76)
        val off = IntArray(numRecords + 1)
        for (i in 0 until numRecords) {
            off[i] = u32(d, 78 + i * 8).toInt()
        }
        off[numRecords] = d.size

        val r0 = off[0]
        val compression = u16(d, r0)
        val textRecords = u16(d, r0 + 8)
        val encryption = u16(d, r0 + 12)
        if (encryption != 0) throw IOException("This book is DRM-protected and cannot be read.")
        if (compression != 1 && compression != 2) {
            throw IOException("Unsupported MOBI compression (HUFF/CDIC). Convert the book to EPUB first.")
        }

        var codepage = 1252
        var extraFlags = 0
        if (r0 + 32 <= d.size && String(d, r0 + 16, 4, Charsets.ISO_8859_1) == "MOBI") {
            val headerLen = u32(d, r0 + 20)
            codepage = u32(d, r0 + 28).toInt()
            if (headerLen >= 228 && r0 + 0xF4 <= d.size) {
                extraFlags = u16(d, r0 + 0xF2)
            }
        }

        val out = ByteArrayOutputStream()
        var i = 1
        while (i <= textRecords && i < numRecords) {
            val start = off[i]
            val end = off[i + 1]
            if (start < 0 || end > d.size || start >= end) {
                i++
                continue
            }
            val rec = d.copyOfRange(start, end)
            val len = trimTrailing(rec, extraFlags)
            if (compression == 2) {
                val text = decompress(rec, len)
                out.write(text, 0, text.size)
            } else {
                out.write(rec, 0, len)
            }
            i++
        }
        val cs = if (codepage == 65001) Charsets.UTF_8 else Charset.forName("windows-1252")
        return MarkupText.stripHtml(String(out.toByteArray(), cs))
    }

    /** Length of the record's text after removing trailing-entry data. */
    private fun trimTrailing(rec: ByteArray, flags: Int): Int {
        var end = rec.size
        for (bit in 1 until 16) {
            if ((flags and (1 shl bit)) != 0 && end > 0) {
                end -= backwardVarint(rec, end)
            }
        }
        if ((flags and 1) != 0 && end > 0) {
            end -= (rec[end - 1].toInt() and 3) + 1
        }
        return maxOf(end, 0)
    }

    private fun backwardVarint(data: ByteArray, end: Int): Int {
        var result = 0
        var shift = 0
        var p = end
        while (p > 0) {
            val v = data[--p].toInt() and 0xFF
            result = result or ((v and 0x7F) shl shift)
            shift += 7
            if ((v and 0x80) != 0 || shift >= 28) break
        }
        return result
    }

    /** PalmDOC LZ77 decompression. */
    private fun decompress(input: ByteArray, len: Int): ByteArray {
        var out = ByteArray(maxOf(4096, len * 4))
        var o = 0
        var i = 0
        while (i < len) {
            if (o + 16 > out.size) out = out.copyOf(out.size * 2)
            val c = input[i++].toInt() and 0xFF
            if (c in 1..8) {
                var k = 0
                while (k < c && i < len) {
                    if (o >= out.size) out = out.copyOf(out.size * 2)
                    out[o++] = input[i++]
                    k++
                }
            } else if (c <= 0x7F) {
                out[o++] = c.toByte()
            } else if (c >= 0xC0) {
                out[o++] = ' '.code.toByte()
                out[o++] = (c xor 0x80).toByte()
            } else {
                if (i >= len) break
                val pair = (c shl 8) or (input[i++].toInt() and 0xFF)
                val dist = (pair shr 3) and 0x7FF
                val count = (pair and 7) + 3
                if (dist == 0 || dist > o) continue
                for (k in 0 until count) {
                    if (o >= out.size) out = out.copyOf(out.size * 2)
                    out[o] = out[o - dist]
                    o++
                }
            }
        }
        return out.copyOf(o)
    }

    private fun u16(d: ByteArray, p: Int): Int = ((d[p].toInt() and 0xFF) shl 8) or (d[p + 1].toInt() and 0xFF)

    private fun u32(d: ByteArray, p: Int): Long =
        ((d[p].toLong() and 0xFF) shl 24) or ((d[p + 1].toLong() and 0xFF) shl 16) or
            ((d[p + 2].toLong() and 0xFF) shl 8) or (d[p + 3].toLong() and 0xFF)
}
