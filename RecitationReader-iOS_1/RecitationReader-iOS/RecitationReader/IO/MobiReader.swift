import Foundation

/// Reads MOBI / AZW / PRC files (PalmDOC container, MOBI6 text).
/// Supports uncompressed and PalmDOC (LZ77) compression. DRM-protected files,
/// HUFF/CDIC compression and KF8-only (pure AZW3) files are not supported.
enum MobiReader {
    struct MobiError: LocalizedError {
        let errorDescription: String?
    }

    static func read(_ url: URL) throws -> String {
        let d = [UInt8](try Data(contentsOf: url))
        if d.count < 80 { throw MobiError(errorDescription: "Not a valid MOBI file.") }
        let numRecords = u16(d, 76)
        var off = [Int](repeating: 0, count: numRecords + 1)
        for i in 0..<numRecords {
            off[i] = u32(d, 78 + i * 8)
        }
        off[numRecords] = d.count

        let r0 = off[0]
        if r0 + 16 > d.count { throw MobiError(errorDescription: "Not a valid MOBI file.") }
        let compression = u16(d, r0)
        let textRecords = u16(d, r0 + 8)
        let encryption = u16(d, r0 + 12)
        if encryption != 0 { throw MobiError(errorDescription: "This book is DRM-protected and cannot be read.") }
        if compression != 1 && compression != 2 {
            throw MobiError(errorDescription: "Unsupported MOBI compression (HUFF/CDIC). Convert the book to EPUB first.")
        }

        var codepage = 1252
        var extraFlags = 0
        if r0 + 32 <= d.count && String(decoding: d[(r0 + 16)..<(r0 + 20)], as: UTF8.self) == "MOBI" {
            let headerLen = u32(d, r0 + 20)
            codepage = u32(d, r0 + 28)
            if headerLen >= 228 && r0 + 0xF4 <= d.count {
                extraFlags = u16(d, r0 + 0xF2)
            }
        }

        var out: [UInt8] = []
        var i = 1
        while i <= textRecords && i < numRecords {
            let start = off[i]
            let end = off[i + 1]
            if start < 0 || end > d.count || start >= end {
                i += 1
                continue
            }
            let rec = Array(d[start..<end])
            let len = trimTrailing(rec, extraFlags)
            if compression == 2 {
                out.append(contentsOf: decompress(rec, len))
            } else {
                out.append(contentsOf: rec[0..<len])
            }
            i += 1
        }
        let data = Data(out)
        let text = codepage == 65001
            ? String(decoding: data, as: UTF8.self)
            : (String(data: data, encoding: .windowsCP1252) ?? String(decoding: data, as: UTF8.self))
        return MarkupText.stripHtml(text)
    }

    /// Length of the record's text after removing trailing-entry data.
    private static func trimTrailing(_ rec: [UInt8], _ flags: Int) -> Int {
        var end = rec.count
        for bit in 1..<16 {
            if (flags & (1 << bit)) != 0 && end > 0 {
                end -= backwardVarint(rec, end)
            }
        }
        if (flags & 1) != 0 && end > 0 {
            end -= Int(rec[end - 1] & 3) + 1
        }
        return max(end, 0)
    }

    private static func backwardVarint(_ data: [UInt8], _ end: Int) -> Int {
        var result = 0
        var shift = 0
        var p = end
        while p > 0 {
            p -= 1
            let v = Int(data[p])
            result |= (v & 0x7F) << shift
            shift += 7
            if (v & 0x80) != 0 || shift >= 28 { break }
        }
        return result
    }

    /// PalmDOC LZ77 decompression.
    private static func decompress(_ input: [UInt8], _ len: Int) -> [UInt8] {
        var out: [UInt8] = []
        out.reserveCapacity(len * 3)
        var i = 0
        while i < len {
            let c = Int(input[i])
            i += 1
            if c >= 1 && c <= 8 {
                var k = 0
                while k < c && i < len {
                    out.append(input[i])
                    i += 1
                    k += 1
                }
            } else if c <= 0x7F {
                out.append(UInt8(c))
            } else if c >= 0xC0 {
                out.append(0x20)
                out.append(UInt8(c ^ 0x80))
            } else {
                if i >= len { break }
                let pair = (c << 8) | Int(input[i])
                i += 1
                let dist = (pair >> 3) & 0x7FF
                let count = (pair & 7) + 3
                if dist == 0 || dist > out.count { continue }
                for _ in 0..<count {
                    out.append(out[out.count - dist])
                }
            }
        }
        return out
    }

    private static func u16(_ d: [UInt8], _ p: Int) -> Int { (Int(d[p]) << 8) | Int(d[p + 1]) }

    private static func u32(_ d: [UInt8], _ p: Int) -> Int {
        (Int(d[p]) << 24) | (Int(d[p + 1]) << 16) | (Int(d[p + 2]) << 8) | Int(d[p + 3])
    }
}
