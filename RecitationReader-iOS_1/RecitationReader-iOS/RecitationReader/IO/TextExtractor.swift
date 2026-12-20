import Foundation
import UIKit

/// Turns a non-PDF file into plain text, choosing a parser by file extension. PDFs are read by `PdfLoader`.
enum TextExtractor {
    static let supportedExtensions = [
        "pdf", "txt", "md", "text", "docx", "odt", "epub", "mobi", "azw", "azw3", "prc",
        "html", "htm", "xhtml", "xml", "fb2", "rtf",
    ]

    struct ExtractError: LocalizedError {
        let errorDescription: String?
    }

    static func extract(_ url: URL, ext: String) throws -> String {
        switch ext {
        case "docx":
            return try readZipXml(url, entry: "word/document.xml", blockTags: "/w:p|w:br|w:tab")
        case "odt":
            return try readZipXml(url, entry: "content.xml", blockTags: "/text:p|/text:h|text:line-break|text:tab|text:s")
        case "epub":
            return try EpubReader.read(url)
        case "mobi", "azw", "azw3", "prc":
            return try MobiReader.read(url)
        case "html", "htm", "xhtml", "xml", "fb2":
            return MarkupText.stripHtml(try readPlain(url))
        case "rtf":
            return try readRtf(url)
        case "doc":
            throw ExtractError(errorDescription: "Legacy .doc files are not supported. Save the file as .docx, .odt or .rtf.")
        case "pdf":
            throw ExtractError(errorDescription: "PDF files are read by PdfLoader.")
        default:
            return try readPlain(url)
        }
    }

    static func readPlain(_ url: URL) throws -> String {
        let data = try Data(contentsOf: url)
        var s = String(data: data, encoding: .utf8) ?? String(data: data, encoding: .windowsCP1252) ?? String(decoding: data, as: UTF8.self)
        if s.hasPrefix("\u{FEFF}") { s.removeFirst() }
        return s
    }

    private static func readZipXml(_ url: URL, entry: String, blockTags: String) throws -> String {
        let zip = try ZipArchive(url: url)
        guard let xml = try zip.readString(entry) else {
            throw ExtractError(errorDescription: "Not a valid document (missing \(entry)).")
        }
        return MarkupText.strip(xml, blockTags: blockTags)
    }

    private static func readRtf(_ url: URL) throws -> String {
        let data = try Data(contentsOf: url)
        let attributed = try NSAttributedString(
            data: data, options: [.documentType: NSAttributedString.DocumentType.rtf], documentAttributes: nil)
        return attributed.string
    }
}
