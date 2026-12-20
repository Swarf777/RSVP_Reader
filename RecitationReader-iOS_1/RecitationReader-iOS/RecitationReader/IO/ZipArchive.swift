import Compression
import Foundation

/// A minimal read-only ZIP reader (stored and deflated entries), enough for EPUB, DOCX and ODT files.
/// Uses Apple's Compression framework for inflating, so there are no third-party dependencies.
final class ZipArchive {
    struct Entry {
        let name: String
        let method: Int
        let compressedSize: Int
        let size: Int
        let localOffset: Int
    }

    enum ZipError: Error, LocalizedError {
        case notAZip, unsupported, corrupt
        var errorDescription: String? {
            switch self {
            case .notAZip: return "This file is not a valid ZIP-based document."
            case .unsupported: return "This document uses a ZIP feature that is not supported."
            case .corrupt: return "This document appears to be damaged."
            }
        }
    }

    private let data: Data
    private(set) var entries: [String: Entry] = [:]
    private(set) var names: [String] = []

    init(url: URL) throws {
        data = try Data(contentsOf: url, options: .mappedIfSafe)
        try readDirectory()
    }

    private func byte(_ o: Int) -> Int { Int(data[data.startIndex + o]) }
    private func u16(_ o: Int) -> Int { byte(o) | (byte(o + 1) << 8) }
    private func u32(_ o: Int) -> Int { byte(o) | (byte(o + 1) << 8) | (byte(o + 2) << 16) | (byte(o + 3) << 24) }

    private func readDirectory() throws {
        let n = data.count
        if n < 22 { throw ZipError.notAZip }
        var p = n - 22
        let lowest = max(0, n - 22 - 65535)
        var found = -1
        while p >= lowest {
            if u32(p) == 0x0605_4b50 {
                found = p
                break
            }
            p -= 1
        }
        if found < 0 { throw ZipError.notAZip }
        let count = u16(found + 10)
        var o = u32(found + 16)
        if count == 0xFFFF || o == 0xFFFF_FFFF { throw ZipError.unsupported } // ZIP64
        for _ in 0..<count {
            if o + 46 > n || u32(o) != 0x0201_4b50 { throw ZipError.corrupt }
            let method = u16(o + 10)
            let csize = u32(o + 20)
            let size = u32(o + 24)
            let nameLen = u16(o + 28)
            let extraLen = u16(o + 30)
            let commentLen = u16(o + 32)
            let local = u32(o + 42)
            if o + 46 + nameLen > n { throw ZipError.corrupt }
            let nameData = data.subdata(in: (data.startIndex + o + 46)..<(data.startIndex + o + 46 + nameLen))
            let name = String(data: nameData, encoding: .utf8) ?? String(decoding: nameData, as: UTF8.self)
            entries[name] = Entry(name: name, method: method, compressedSize: csize, size: size, localOffset: local)
            names.append(name)
            o += 46 + nameLen + extraLen + commentLen
        }
    }

    /// The uncompressed bytes of an entry, or nil if there is no such entry.
    func read(_ name: String) throws -> Data? {
        guard let e = entries[name] else { return nil }
        let lo = e.localOffset
        if lo + 30 > data.count || u32(lo) != 0x0403_4b50 { throw ZipError.corrupt }
        let start = lo + 30 + u16(lo + 26) + u16(lo + 28)
        if start + e.compressedSize > data.count { throw ZipError.corrupt }
        let raw = data.subdata(in: (data.startIndex + start)..<(data.startIndex + start + e.compressedSize))
        switch e.method {
        case 0:
            return raw
        case 8:
            if e.size == 0 { return Data() }
            if e.size > 400_000_000 { throw ZipError.unsupported }
            var out = Data(count: e.size)
            let written: Int = out.withUnsafeMutableBytes { (dst: UnsafeMutableRawBufferPointer) -> Int in
                raw.withUnsafeBytes { (src: UnsafeRawBufferPointer) -> Int in
                    guard let d = dst.bindMemory(to: UInt8.self).baseAddress,
                          let s = src.bindMemory(to: UInt8.self).baseAddress else { return 0 }
                    return compression_decode_buffer(d, e.size, s, e.compressedSize, nil, COMPRESSION_ZLIB)
                }
            }
            if written != e.size { throw ZipError.corrupt }
            return out
        default:
            throw ZipError.unsupported
        }
    }

    func readString(_ name: String) throws -> String? {
        guard let d = try read(name) else { return nil }
        return String(data: d, encoding: .utf8) ?? String(decoding: d, as: UTF8.self)
    }
}
