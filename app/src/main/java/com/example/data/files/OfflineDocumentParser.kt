package com.example.data.files

import android.content.Context
import android.net.Uri
import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.zip.ZipInputStream

/**
 * Pure offline, zip-bomb-safe document & archive parsers built with Android SDK XML/ZIP APIs.
 * Reads DOCX, ODT, RTF, XLSX, CSV, PPTX, TXT/code/HTML, and ZIP archives directly on device.
 */
object OfflineDocumentParser {

    private const val MAX_TEXT_BYTES = 2 * 1024 * 1024 // 2 MB cap
    private const val MAX_ZIP_ENTRIES = 250
    private const val MAX_SHEET_ROWS = 400
    private const val MAX_SHEET_COLS = 32

    data class DocBlock(
        val text: String,
        val isHeading: Boolean = false,
        val isListItem: Boolean = false
    )

    data class SpreadsheetSheet(
        val name: String,
        val rows: List<List<String>>
    )

    data class SlideData(
        val number: Int,
        val title: String,
        val lines: List<String>
    )

    data class ZipEntryInfo(
        val name: String,
        val isDirectory: Boolean,
        val uncompressedSize: Long,
        val compressedSize: Long
    )

    suspend fun readPlainText(context: Context, uri: Uri): Pair<String, Boolean> =
        withContext(Dispatchers.IO) {
            val bytes = readLimitedBytes(context, uri, MAX_TEXT_BYTES) ?: return@withContext ("" to false)
            val truncated = bytes.size >= MAX_TEXT_BYTES
            val text = try {
                bytes.toString(Charsets.UTF_8)
            } catch (_: Exception) {
                bytes.toString(Charsets.ISO_8859_1)
            }
            text to truncated
        }

    suspend fun parseDocx(context: Context, uri: Uri): List<DocBlock> =
        withContext(Dispatchers.IO) {
            val xmlBytes = readZipEntry(context, uri, "word/document.xml") ?: return@withContext emptyList()
            val blocks = mutableListOf<DocBlock>()
            try {
                val parser = Xml.newPullParser()
                parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")

                var inParagraph = false
                var inText = false
                var isHeading = false
                var isList = false
                val sb = StringBuilder()

                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    when (event) {
                        XmlPullParser.START_TAG -> {
                            val tag = parser.name.substringAfter(':')
                            when (tag) {
                                "p" -> {
                                    inParagraph = true
                                    isHeading = false
                                    isList = false
                                    sb.setLength(0)
                                }
                                "pStyle" -> if (inParagraph) {
                                    val styleVal = (0 until parser.attributeCount)
                                        .firstOrNull { parser.getAttributeName(it).substringAfter(':') == "val" }
                                        ?.let { parser.getAttributeValue(it) }
                                        .orEmpty()
                                        .lowercase(Locale.getDefault())
                                    if (styleVal.contains("heading") || styleVal.contains("title")) {
                                        isHeading = true
                                    }
                                }
                                "numPr" -> if (inParagraph) isList = true
                                "t" -> inText = true
                                "tab" -> if (inParagraph) sb.append("    ")
                                "br", "cr" -> if (inParagraph) sb.append("\n")
                            }
                        }
                        XmlPullParser.TEXT -> {
                            if (inText && inParagraph) {
                                sb.append(parser.text.orEmpty())
                            }
                        }
                        XmlPullParser.END_TAG -> {
                            val tag = parser.name.substringAfter(':')
                            if (tag == "t") inText = false
                            if (tag == "p" && inParagraph) {
                                val text = sb.toString().trimEnd()
                                if (text.isNotBlank()) {
                                    blocks.add(DocBlock(text, isHeading = isHeading, isListItem = isList))
                                }
                                inParagraph = false
                            }
                        }
                    }
                    event = parser.next()
                }
            } catch (_: Exception) {
                return@withContext emptyList()
            }
            blocks
        }

    suspend fun parseOdt(context: Context, uri: Uri): List<DocBlock> =
        withContext(Dispatchers.IO) {
            val xmlBytes = readZipEntry(context, uri, "content.xml") ?: return@withContext emptyList()
            val blocks = mutableListOf<DocBlock>()
            try {
                val parser = Xml.newPullParser()
                parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")

                var inParagraph = false
                var isHeading = false
                val sb = StringBuilder()

                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    when (event) {
                        XmlPullParser.START_TAG -> {
                            val tag = parser.name.substringAfter(':')
                            if (tag == "p" || tag == "h") {
                                inParagraph = true
                                isHeading = tag == "h"
                                sb.setLength(0)
                            } else if (tag == "tab" && inParagraph) {
                                sb.append("    ")
                            } else if (tag == "line-break" && inParagraph) {
                                sb.append("\n")
                            }
                        }
                        XmlPullParser.TEXT -> {
                            if (inParagraph) sb.append(parser.text.orEmpty())
                        }
                        XmlPullParser.END_TAG -> {
                            val tag = parser.name.substringAfter(':')
                            if ((tag == "p" || tag == "h") && inParagraph) {
                                val text = sb.toString().trim()
                                if (text.isNotBlank()) {
                                    blocks.add(DocBlock(text, isHeading = isHeading))
                                }
                                inParagraph = false
                            }
                        }
                    }
                    event = parser.next()
                }
            } catch (_: Exception) {
                return@withContext emptyList()
            }
            blocks
        }

    suspend fun parseRtfAsBlocks(context: Context, uri: Uri): List<DocBlock> =
        withContext(Dispatchers.IO) {
            val raw = readLimitedBytes(context, uri, MAX_TEXT_BYTES)?.toString(Charsets.UTF_8)
                ?: return@withContext emptyList()
            // Strip RTF control groups and commands cleanly for readable offline display
            val stripped = raw
                .replace(Regex("\\\\par\\b"), "\n")
                .replace(Regex("\\\\line\\b"), "\n")
                .replace(Regex("\\\\tab\\b"), "    ")
                .replace(Regex("\\{\\\\\\*[^{}]*}"), "")
                .replace(Regex("\\\\'[0-9a-fA-F]{2}")) { m ->
                    val code = m.value.substring(2).toIntOrNull(16) ?: 32
                    code.toChar().toString()
                }
                .replace(Regex("\\\\[a-zA-Z]+-?\\d* ?"), "")
                .replace("{", "")
                .replace("}", "")
            stripped.lines()
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .map { DocBlock(it) }
        }

    suspend fun parseLegacyDocText(context: Context, uri: Uri): List<DocBlock> =
        withContext(Dispatchers.IO) {
            val bytes = readLimitedBytes(context, uri, 512 * 1024) ?: return@withContext emptyList()
            // Extract contiguous printable ASCII/UTF-8 text runs safely from binary .doc
            val sb = StringBuilder()
            val runs = mutableListOf<String>()
            for (b in bytes) {
                val c = b.toInt() and 0xFF
                if (c in 32..126 || c == 9 || c == 10 || c == 13) {
                    sb.append(c.toChar())
                } else {
                    if (sb.length >= 16) runs.add(sb.toString().trim())
                    sb.setLength(0)
                }
            }
            if (sb.length >= 16) runs.add(sb.toString().trim())
            runs.filter { it.length >= 12 && !it.startsWith("Root Entry") && !it.contains("Microsoft Word") }
                .take(120)
                .map { DocBlock(it) }
        }

    suspend fun parseXlsx(context: Context, uri: Uri): List<SpreadsheetSheet> =
        withContext(Dispatchers.IO) {
            val entries = readZipEntriesMap(
                context = context,
                uri = uri,
                matcher = { name ->
                    name == "xl/sharedStrings.xml" ||
                        (name.startsWith("xl/worksheets/sheet") && name.endsWith(".xml"))
                }
            )
            val sharedStrings = entries["xl/sharedStrings.xml"]?.let { parseSharedStrings(it) } ?: emptyList()
            val sheetEntries = entries.entries
                .filter { it.key.startsWith("xl/worksheets/sheet") }
                .sortedBy { it.key }
                .take(8)

            sheetEntries.mapIndexed { idx, (_, xmlBytes) ->
                val rows = parseWorksheetXml(xmlBytes, sharedStrings)
                SpreadsheetSheet(name = "Sheet ${idx + 1}", rows = rows)
            }.filter { it.rows.isNotEmpty() }
        }

    suspend fun parseCsv(context: Context, uri: Uri, delimiter: Char = ','): List<SpreadsheetSheet> =
        withContext(Dispatchers.IO) {
            val raw = readLimitedBytes(context, uri, MAX_TEXT_BYTES)?.toString(Charsets.UTF_8)
                ?: return@withContext emptyList()
            val rows = mutableListOf<List<String>>()
            raw.lineSequence().take(MAX_SHEET_ROWS).forEach { line ->
                if (line.isBlank()) return@forEach
                val cells = mutableListOf<String>()
                val current = StringBuilder()
                var inQuotes = false
                var i = 0
                while (i < line.length) {
                    val ch = line[i]
                    when {
                        ch == '"' -> {
                            if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                                current.append('"')
                                i++
                            } else {
                                inQuotes = !inQuotes
                            }
                        }
                        ch == delimiter && !inQuotes -> {
                            cells.add(current.toString().trim())
                            current.setLength(0)
                        }
                        else -> current.append(ch)
                    }
                    i++
                }
                cells.add(current.toString().trim())
                rows.add(cells.take(MAX_SHEET_COLS))
            }
            if (rows.isEmpty()) emptyList() else listOf(SpreadsheetSheet("Table", rows))
        }

    suspend fun parsePptx(context: Context, uri: Uri): List<SlideData> =
        withContext(Dispatchers.IO) {
            val slideMap = readZipEntriesMap(
                context = context,
                uri = uri,
                matcher = { name ->
                    name.startsWith("ppt/slides/slide") && name.endsWith(".xml")
                }
            )
            slideMap.entries
                .sortedBy { entry ->
                    entry.key.substringAfter("slide").substringBefore(".xml").toIntOrNull() ?: 999
                }
                .take(80)
                .mapIndexed { idx, (_, bytes) ->
                    val lines = parsePptxSlideText(bytes)
                    val title = lines.firstOrNull() ?: "Slide ${idx + 1}"
                    val body = if (lines.size > 1) lines.drop(1) else emptyList()
                    SlideData(number = idx + 1, title = title, lines = body)
                }
        }

    suspend fun listZipEntries(context: Context, uri: Uri): List<ZipEntryInfo> =
        withContext(Dispatchers.IO) {
            val out = mutableListOf<ZipEntryInfo>()
            try {
                context.contentResolver.openInputStream(uri)?.use { inp ->
                    ZipInputStream(inp).use { zis ->
                        var entry = zis.nextEntry
                        while (entry != null && out.size < MAX_ZIP_ENTRIES) {
                            out.add(
                                ZipEntryInfo(
                                    name = entry.name,
                                    isDirectory = entry.isDirectory,
                                    uncompressedSize = entry.size.coerceAtLeast(0L),
                                    compressedSize = entry.compressedSize.coerceAtLeast(0L)
                                )
                            )
                            zis.closeEntry()
                            entry = zis.nextEntry
                        }
                    }
                }
            } catch (_: Exception) {
                return@withContext emptyList()
            }
            out.sortedWith(compareByDescending<ZipEntryInfo> { it.isDirectory }.thenBy { it.name.lowercase(Locale.getDefault()) })
        }

    suspend fun readZipEntryText(context: Context, uri: Uri, entryName: String): String? =
        withContext(Dispatchers.IO) {
            val bytes = readZipEntry(context, uri, entryName) ?: return@withContext null
            bytes.toString(Charsets.UTF_8)
        }

    private fun parseSharedStrings(xmlBytes: ByteArray): List<String> {
        val list = mutableListOf<String>()
        try {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")
            var inSi = false
            var inT = false
            val sb = StringBuilder()
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        val tag = parser.name.substringAfter(':')
                        if (tag == "si") {
                            inSi = true
                            sb.setLength(0)
                        } else if (tag == "t" && inSi) {
                            inT = true
                        }
                    }
                    XmlPullParser.TEXT -> if (inT) sb.append(parser.text.orEmpty())
                    XmlPullParser.END_TAG -> {
                        val tag = parser.name.substringAfter(':')
                        if (tag == "t") inT = false
                        if (tag == "si" && inSi) {
                            list.add(sb.toString())
                            inSi = false
                        }
                    }
                }
                event = parser.next()
            }
        } catch (_: Exception) { }
        return list
    }

    private fun parseWorksheetXml(xmlBytes: ByteArray, shared: List<String>): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        try {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")

            var currentRow = mutableListOf<String>()
            var cellType = ""
            var cellValue = StringBuilder()
            var inCell = false
            var inValue = false
            var cellRef = ""

            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT && rows.size < MAX_SHEET_ROWS) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        val tag = parser.name.substringAfter(':')
                        when (tag) {
                            "row" -> currentRow = mutableListOf()
                            "c" -> {
                                inCell = true
                                cellValue.setLength(0)
                                cellType = parser.getAttributeValue(null, "t").orEmpty()
                                cellRef = parser.getAttributeValue(null, "r").orEmpty()
                            }
                            "v", "t" -> if (inCell) inValue = true
                        }
                    }
                    XmlPullParser.TEXT -> if (inValue) cellValue.append(parser.text.orEmpty())
                    XmlPullParser.END_TAG -> {
                        val tag = parser.name.substringAfter(':')
                        if (tag == "v" || tag == "t") inValue = false
                        if (tag == "c" && inCell) {
                            val raw = cellValue.toString()
                            val display = when (cellType) {
                                "s" -> raw.toIntOrNull()?.let { shared.getOrNull(it) } ?: raw
                                "b" -> if (raw == "1") "TRUE" else "FALSE"
                                else -> raw
                            }
                            val colIdx = columnIndexFromRef(cellRef)
                            if (colIdx in 0 until MAX_SHEET_COLS) {
                                while (currentRow.size < colIdx) currentRow.add("")
                                currentRow.add(display)
                            } else if (currentRow.size < MAX_SHEET_COLS) {
                                currentRow.add(display)
                            }
                            inCell = false
                        }
                        if (tag == "row") {
                            if (currentRow.any { it.isNotBlank() }) rows.add(currentRow)
                        }
                    }
                }
                event = parser.next()
            }
        } catch (_: Exception) { }
        return rows
    }

    private fun columnIndexFromRef(ref: String): Int {
        val letters = ref.takeWhile { it.isLetter() }.uppercase(Locale.getDefault())
        if (letters.isEmpty()) return -1
        var idx = 0
        for (ch in letters) {
            idx = idx * 26 + (ch - 'A' + 1)
        }
        return idx - 1
    }

    private fun parsePptxSlideText(xmlBytes: ByteArray): List<String> {
        val lines = mutableListOf<String>()
        try {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")
            var inP = false
            var inT = false
            val sb = StringBuilder()
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        val tag = parser.name.substringAfter(':')
                        if (tag == "p") {
                            inP = true
                            sb.setLength(0)
                        } else if (tag == "t" && inP) {
                            inT = true
                        }
                    }
                    XmlPullParser.TEXT -> if (inT) sb.append(parser.text.orEmpty())
                    XmlPullParser.END_TAG -> {
                        val tag = parser.name.substringAfter(':')
                        if (tag == "t") inT = false
                        if (tag == "p" && inP) {
                            val text = sb.toString().trim()
                            if (text.isNotBlank()) lines.add(text)
                            inP = false
                        }
                    }
                }
                event = parser.next()
            }
        } catch (_: Exception) { }
        return lines
    }

    private fun readZipEntry(context: Context, uri: Uri, targetName: String): ByteArray? {
        return readZipEntriesMap(context, uri) { it == targetName }[targetName]
    }

    private fun readZipEntriesMap(
        context: Context,
        uri: Uri,
        matcher: (String) -> Boolean
    ): Map<String, ByteArray> {
        val map = mutableMapOf<String, ByteArray>()
        try {
            context.contentResolver.openInputStream(uri)?.use { inp ->
                ZipInputStream(inp).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory && matcher(entry.name)) {
                            map[entry.name] = readStreamLimited(zis, MAX_TEXT_BYTES)
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            }
        } catch (_: Exception) { }
        return map
    }

    private fun readLimitedBytes(context: Context, uri: Uri, maxBytes: Int): ByteArray? {
        return try {
            context.contentResolver.openInputStream(uri)?.use { inp ->
                readStreamLimited(inp, maxBytes)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun readStreamLimited(input: java.io.InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8 * 1024)
        var total = 0
        while (total < maxBytes) {
            val read = input.read(buf, 0, minOf(buf.size, maxBytes - total))
            if (read <= 0) break
            out.write(buf, 0, read)
            total += read
        }
        return out.toByteArray()
    }
}
