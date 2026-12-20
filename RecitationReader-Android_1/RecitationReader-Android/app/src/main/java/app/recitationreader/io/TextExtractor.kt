package app.recitationreader.io

import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.Locale
import java.util.zip.ZipFile

/** Turns a non-PDF file into plain text, choosing a parser by file extension. PDFs are handled by PdfReader. */
object TextExtractor {
    val SUPPORTED = listOf(
        "pdf", "txt", "md", "text", "docx", "odt", "epub", "mobi", "azw", "azw3", "prc",
        "html", "htm", "xhtml", "xml", "fb2", "rtf"
    )

    fun extension(name: String): String {
        val n = name.lowercase(Locale.ROOT)
        val dot = n.lastIndexOf('.')
        return if (dot < 0) "" else n.substring(dot + 1)
    }

    fun extract(f: File, ext: String = extension(f.name)): String = when (ext) {
        "docx" -> readZipXml(f, "word/document.xml", "/w:p|w:br|w:tab")
        "odt" -> readZipXml(f, "content.xml", "/text:p|/text:h|text:line-break|text:tab|text:s")
        "epub" -> EpubReader.read(f)
        "mobi", "azw", "azw3", "prc" -> MobiReader.read(f)
        "html", "htm", "xhtml", "xml", "fb2" -> MarkupText.stripHtml(readPlain(f))
        "rtf" -> rtfToText(readPlain(f))
        "doc" -> throw IOException("Legacy .doc files are not supported. Save the file as .docx, .odt or .rtf.")
        "pdf" -> throw IOException("PDF files are read by PdfReader.")
        else -> readPlain(f)
    }

    fun readPlain(f: File): String {
        val bytes = f.readBytes()
        val s = try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes)).toString()
        } catch (e: CharacterCodingException) {
            String(bytes, Charset.forName("windows-1252"))
        }
        return if (s.startsWith("﻿")) s.substring(1) else s
    }

    private fun readZipXml(f: File, entryName: String, blockTags: String): String {
        ZipFile(f).use { z ->
            val e = z.getEntry(entryName) ?: throw IOException("Not a valid document (missing $entryName).")
            z.getInputStream(e).use { input ->
                return MarkupText.strip(String(input.readBytes(), Charsets.UTF_8), blockTags)
            }
        }
    }

    /** Very small RTF reader: handles paragraphs, escapes, \uN and skips header groups. */
    fun rtfToText(s: String): String {
        val out = StringBuilder()
        val stack = ArrayDeque<Boolean>()
        var skipping = false
        var groupStart = false
        val cp1252 = Charset.forName("windows-1252")
        var i = 0
        val n = s.length
        while (i < n) {
            val c = s[i]
            if (c == '{') {
                stack.addLast(skipping)
                groupStart = true
                i++
            } else if (c == '}') {
                if (stack.isNotEmpty()) skipping = stack.removeLast()
                groupStart = false
                i++
            } else if (c == '\\') {
                i++
                if (i >= n) break
                val d = s[i]
                if (d == '\\' || d == '{' || d == '}') {
                    if (!skipping) out.append(d)
                    i++
                } else if (d == '\'') {
                    if (i + 2 < n) {
                        val v = s.substring(i + 1, i + 3).toIntOrNull(16)
                        if (v != null && !skipping) {
                            out.append(String(byteArrayOf(v.toByte()), cp1252))
                        }
                        i += 3
                    } else {
                        i = n
                    }
                } else if (d == '*') {
                    if (groupStart) skipping = true
                    i++
                } else if (d.isLetter()) {
                    val st = i
                    while (i < n && s[i].isLetter()) i++
                    val word = s.substring(st, i)
                    val ps = i
                    if (i < n && s[i] == '-') i++
                    while (i < n && s[i].isDigit()) i++
                    val param = s.substring(ps, i)
                    if (i < n && s[i] == ' ') i++
                    if (groupStart && isSkippedDestination(word)) skipping = true
                    if (!skipping) {
                        if (word == "par" || word == "line" || word == "sect" || word == "page") {
                            out.append('\n')
                        } else if (word == "tab") {
                            out.append(' ')
                        } else if (word == "u" && param.isNotEmpty()) {
                            val cp = param.toIntOrNull()
                            if (cp != null) out.append((if (cp < 0) cp + 65536 else cp).toChar())
                            if (i < n) i++ // skip the ANSI fallback character
                        }
                    }
                    groupStart = false
                } else {
                    i++ // other control symbol
                    groupStart = false
                }
            } else if (c == '\r' || c == '\n') {
                i++
            } else {
                if (!skipping) out.append(c)
                groupStart = false
                i++
            }
        }
        return out.toString()
    }

    private fun isSkippedDestination(w: String): Boolean = when (w) {
        "fonttbl", "colortbl", "stylesheet", "info", "pict", "header", "footer", "themedata", "datastore" -> true
        else -> false
    }
}
