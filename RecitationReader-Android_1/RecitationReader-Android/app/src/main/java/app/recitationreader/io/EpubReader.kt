package app.recitationreader.io

import java.io.File
import java.io.IOException
import java.io.StringReader
import java.net.URI
import java.net.URISyntaxException
import java.util.Locale
import java.util.zip.ZipFile
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.xml.sax.InputSource

/** Reads EPUB files: follows the OPF spine, strips each XHTML chapter. */
object EpubReader {
    fun read(f: File): String {
        ZipFile(f).use { z ->
            val sb = StringBuilder()
            try {
                val container = parse(z, "META-INF/container.xml")
                val root = container.getElementsByTagName("rootfile").item(0) as Element
                val opfPath = root.getAttribute("full-path")
                val opf = parse(z, opfPath)
                val base = if (opfPath.contains("/")) opfPath.substring(0, opfPath.lastIndexOf('/') + 1) else ""

                val manifest = HashMap<String, String>()
                val items = opf.getElementsByTagName("item")
                for (i in 0 until items.length) {
                    val e = items.item(i) as Element
                    manifest[e.getAttribute("id")] = e.getAttribute("href")
                }
                val spine = opf.getElementsByTagName("itemref")
                for (i in 0 until spine.length) {
                    val href = manifest[(spine.item(i) as Element).getAttribute("idref")]
                    if (href != null) append(z, resolve(base, href), sb)
                }
            } catch (e: Exception) {
                sb.setLength(0) // fall through to the brute-force approach
            }
            if (sb.isEmpty()) {
                val en = z.entries()
                while (en.hasMoreElements()) {
                    val name = en.nextElement().name
                    val lower = name.lowercase(Locale.ROOT)
                    if (lower.endsWith(".xhtml") || lower.endsWith(".html") || lower.endsWith(".htm")) {
                        append(z, name, sb)
                    }
                }
            }
            return sb.toString()
        }
    }

    private fun append(z: ZipFile, name: String, sb: StringBuilder) {
        val e = z.getEntry(name) ?: return
        z.getInputStream(e).use { input ->
            val html = String(input.readBytes(), Charsets.UTF_8)
            sb.append(MarkupText.stripHtml(html)).append("\n\n")
        }
    }

    fun resolve(base: String, hrefIn: String): String {
        var href = hrefIn
        val hash = href.indexOf('#')
        if (hash >= 0) href = href.substring(0, hash)
        try {
            val decoded = URI(href).path
            if (decoded != null) href = decoded
        } catch (ignored: URISyntaxException) {
            // keep raw href
        }
        val parts = ArrayDeque<String>()
        for (s in (base + href).split("/")) {
            if (s.isEmpty() || s == ".") continue
            if (s == "..") {
                if (parts.isNotEmpty()) parts.removeLast()
            } else {
                parts.addLast(s)
            }
        }
        return parts.joinToString("/")
    }

    private fun parse(z: ZipFile, name: String): Document {
        val e = z.getEntry(name) ?: throw IOException("Missing $name")
        val f = DocumentBuilderFactory.newInstance()
        f.isValidating = false
        try {
            f.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false)
        } catch (ignored: Exception) {
            // parser does not support the feature; the entity resolver below still blocks DTD loads
        }
        val b = f.newDocumentBuilder()
        b.setEntityResolver { _, _ -> InputSource(StringReader("")) }
        z.getInputStream(e).use { return b.parse(it) }
    }
}
