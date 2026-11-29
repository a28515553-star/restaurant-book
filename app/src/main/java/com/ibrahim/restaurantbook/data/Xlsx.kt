package com.ibrahim.restaurantbook.data

import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * A minimal .xlsx writer (no library): each sheet is a list of rows, cells are text or numbers.
 * Sheets are right-to-left so Arabic reads naturally in Excel.
 */
class Xlsx {
    private val sheets = mutableListOf<Pair<String, List<List<Any?>>>>()

    fun sheet(name: String, rows: List<List<Any?>>) = apply { sheets += name to rows }

    fun write(out: OutputStream) {
        ZipOutputStream(out).use { zip ->
            fun file(path: String, body: String) {
                zip.putNextEntry(ZipEntry(path))
                zip.write(body.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            file(
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
                    """<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""" +
                    """<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""" +
                    """<Default Extension="xml" ContentType="application/xml"/>""" +
                    """<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""" +
                    """<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""" +
                    sheets.indices.joinToString("") {
                        """<Override PartName="/xl/worksheets/sheet${it + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>"""
                    } +
                    "</Types>",
            )
            file(
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
                    """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
                    """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>""" +
                    "</Relationships>",
            )
            file(
                "xl/workbook.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
                    """<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets>""" +
                    sheets.withIndex().joinToString("") { (i, s) ->
                        """<sheet name="${esc(s.first.take(31))}" sheetId="${i + 1}" r:id="rId${i + 1}"/>"""
                    } +
                    "</sheets></workbook>",
            )
            file(
                "xl/_rels/workbook.xml.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
                    """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
                    sheets.indices.joinToString("") {
                        """<Relationship Id="rId${it + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet${it + 1}.xml"/>"""
                    } +
                    """<Relationship Id="rId${sheets.size + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""" +
                    "</Relationships>",
            )
            // Style 1 = bold, used for each sheet's header row.
            file(
                "xl/styles.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
                    """<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""" +
                    """<fonts count="2"><font><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="11"/><name val="Calibri"/></font></fonts>""" +
                    """<fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill></fills>""" +
                    """<borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>""" +
                    """<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>""" +
                    """<cellXfs count="2"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>""" +
                    """<xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/></cellXfs>""" +
                    """<cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles>""" +
                    "</styleSheet>",
            )
            sheets.forEachIndexed { i, (_, rows) ->
                val body = StringBuilder()
                body.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
                body.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
                body.append("""<sheetViews><sheetView rightToLeft="1" workbookViewId="0"/></sheetViews>""")
                body.append("""<cols><col min="1" max="12" width="18" customWidth="1"/></cols><sheetData>""")
                rows.forEachIndexed { r, row ->
                    body.append("""<row r="${r + 1}">""")
                    row.forEachIndexed { c, v ->
                        val ref = column(c) + (r + 1)
                        val style = if (r == 0) """ s="1"""" else ""
                        when (v) {
                            null -> Unit
                            is Number -> body.append("""<c r="$ref"$style><v>$v</v></c>""")
                            else -> body.append("""<c r="$ref"$style t="inlineStr"><is><t>${esc(v.toString())}</t></is></c>""")
                        }
                    }
                    body.append("</row>")
                }
                body.append("</sheetData></worksheet>")
                file("xl/worksheets/sheet${i + 1}.xml", body.toString())
            }
        }
    }

    private fun column(index: Int): String {
        var n = index + 1
        val sb = StringBuilder()
        while (n > 0) {
            val rem = (n - 1) % 26
            sb.append('A' + rem)
            n = (n - 1) / 26
        }
        return sb.reverse().toString()
    }

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
}
