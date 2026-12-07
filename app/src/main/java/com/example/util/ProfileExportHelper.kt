package com.example.util

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.data.model.CustomerProfile
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object ProfileExportHelper {

  private const val A4_WIDTH = 595
  private const val A4_HEIGHT = 842
  private const val MARGIN_X = 34f
  private const val TOP_MARGIN = 36f
  private const val BOTTOM_SAFE_Y = 804f
  private const val CONTENT_WIDTH = A4_WIDTH - (MARGIN_X * 2f)

  fun writeLoginProfilesPdf(
    profiles: List<CustomerProfile>,
    outputStream: OutputStream,
    businessName: String = "Ads Pro",
    exportedByEmail: String? = null
  ) {
    val cleanBusinessName = businessName.trim().ifBlank { "Ads Pro" }
    val timestamp = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date())

    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.WHITE
      textSize = 16f
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.rgb(220, 238, 245)
      textSize = 9.5f
    }
    val headerBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.rgb(12, 74, 110)
      style = Paint.Style.FILL
    }
    val cardBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.rgb(248, 250, 252)
      style = Paint.Style.FILL
    }
    val cardBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.rgb(203, 213, 225)
      style = Paint.Style.STROKE
      strokeWidth = 1f
    }
    val cardTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.rgb(15, 23, 42)
      textSize = 11.5f
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val badgeVerifiedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.rgb(22, 101, 52)
      textSize = 8.5f
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      textAlign = Paint.Align.RIGHT
    }
    val badgeIncompletePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.rgb(180, 83, 9)
      textSize = 8.5f
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      textAlign = Paint.Align.RIGHT
    }
    val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.rgb(71, 85, 105)
      textSize = 9.2f
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.rgb(30, 41, 59)
      textSize = 9.2f
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
    }
    val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.rgb(100, 116, 139)
      textSize = 8.5f
    }

    val pdfDocument = try {
      PdfDocument()
    } catch (_: Throwable) {
      null
    }

    if (pdfDocument == null) {
      writeStandardPdfFallback(
        profiles = profiles,
        outputStream = outputStream,
        businessName = cleanBusinessName,
        exportedByEmail = exportedByEmail,
        timestamp = timestamp
      )
      return
    }

    var wroteWithAndroidPdf = false
    try {
      var pageNumber = 1
      var page = pdfDocument.startPage(
        PdfDocument.PageInfo.Builder(A4_WIDTH, A4_HEIGHT, pageNumber).create()
      )
      var canvas: Canvas = page.canvas

      fun drawHeaderBanner(pageNo: Int): Float {
        val headerRect = RectF(MARGIN_X, TOP_MARGIN, A4_WIDTH - MARGIN_X, TOP_MARGIN + 64f)
        canvas.drawRoundRect(headerRect, 8f, 8f, headerBgPaint)
        canvas.drawText(
          "$cleanBusinessName — Login Profile Details",
          MARGIN_X + 14f,
          TOP_MARGIN + 24f,
          titlePaint
        )
        val metaLine = buildString {
          append("Exported: $timestamp  •  Total Profiles: ${profiles.size}")
          if (!exportedByEmail.isNullOrBlank()) {
            append("  •  Admin: $exportedByEmail")
          }
        }
        val wrappedMeta = wrapText(metaLine, subtitlePaint, CONTENT_WIDTH - 28f)
        canvas.drawText(
          wrappedMeta.firstOrNull().orEmpty(),
          MARGIN_X + 14f,
          TOP_MARGIN + 42f,
          subtitlePaint
        )
        if (wrappedMeta.size > 1) {
          canvas.drawText(
            wrappedMeta[1],
            MARGIN_X + 14f,
            TOP_MARGIN + 54f,
            subtitlePaint
          )
        }
        drawPageFooter(canvas, pageNo, cleanBusinessName, footerPaint)
        return TOP_MARGIN + 78f
      }

      var cursorY = drawHeaderBanner(pageNumber)

      if (profiles.isEmpty()) {
        val emptyRect = RectF(MARGIN_X, cursorY, A4_WIDTH - MARGIN_X, cursorY + 54f)
        canvas.drawRoundRect(emptyRect, 6f, 6f, cardBgPaint)
        canvas.drawRoundRect(emptyRect, 6f, 6f, cardBorderPaint)
        canvas.drawText(
          "No registered login profiles available to export.",
          MARGIN_X + 14f,
          cursorY + 31f,
          valuePaint
        )
      } else {
        val labelColumnWidth = 92f
        val innerPadding = 12f
        val lineHeight = 13f
        val valueMaxWidth = CONTENT_WIDTH - (innerPadding * 2f) - labelColumnWidth

        profiles.forEachIndexed { index, profile ->
          val displayName = profile.name.trim().ifBlank { "Unnamed User" }
          val uidDisplay = profile.userId.ifBlank { profile.id }.ifBlank { "-" }
          val statusLabel = if (profile.isComplete) "Verified Profile" else "Registration Incomplete"

          val fields = listOf(
            "Email" to profile.email.ifBlank { "-" },
            "Mobile" to profile.mobileNumber.ifBlank { "-" },
            "WhatsApp" to profile.whatsappLink.ifBlank { "-" },
            "Address" to profile.address.ifBlank { "-" },
            "Location" to profile.location.ifBlank { "-" },
            "Google Maps" to profile.googleMapsLink.orEmpty().ifBlank { "-" },
            "User ID" to uidDisplay
          )

          val wrappedFields = fields.map { (label, rawVal) ->
            label to wrapText(rawVal, valuePaint, valueMaxWidth)
          }

          val totalValueLines = wrappedFields.sumOf { it.second.size.coerceAtLeast(1) }
          val cardHeight = 28f + (totalValueLines * lineHeight) + 12f

          if (cursorY + cardHeight > BOTTOM_SAFE_Y) {
            pdfDocument.finishPage(page)
            pageNumber += 1
            page = pdfDocument.startPage(
              PdfDocument.PageInfo.Builder(A4_WIDTH, A4_HEIGHT, pageNumber).create()
            )
            canvas = page.canvas
            cursorY = drawHeaderBanner(pageNumber)
          }

          val cardRect = RectF(MARGIN_X, cursorY, A4_WIDTH - MARGIN_X, cursorY + cardHeight)
          canvas.drawRoundRect(cardRect, 6f, 6f, cardBgPaint)
          canvas.drawRoundRect(cardRect, 6f, 6f, cardBorderPaint)

          val titleY = cursorY + 18f
          val headerName = "${index + 1}. $displayName"
          val truncatedName = wrapText(headerName, cardTitlePaint, CONTENT_WIDTH - 135f)
            .firstOrNull()
            .orEmpty()
          canvas.drawText(truncatedName, MARGIN_X + innerPadding, titleY, cardTitlePaint)
          canvas.drawText(
            statusLabel,
            A4_WIDTH - MARGIN_X - innerPadding,
            titleY,
            if (profile.isComplete) badgeVerifiedPaint else badgeIncompletePaint
          )

          var rowY = cursorY + 34f
          wrappedFields.forEach { (label, lines) ->
            canvas.drawText("$label:", MARGIN_X + innerPadding, rowY, labelPaint)
            val valueStartX = MARGIN_X + innerPadding + labelColumnWidth
            lines.forEachIndexed { lineIdx, lineText ->
              canvas.drawText(lineText, valueStartX, rowY + (lineIdx * lineHeight), valuePaint)
            }
            rowY += (lines.size.coerceAtLeast(1) * lineHeight)
          }

          cursorY += cardHeight + 10f
        }
      }

      pdfDocument.finishPage(page)
      pdfDocument.writeTo(outputStream)
      outputStream.flush()
      wroteWithAndroidPdf = true
    } catch (nativeErr: Throwable) {
      if (wroteWithAndroidPdf) throw nativeErr
      writeStandardPdfFallback(
        profiles = profiles,
        outputStream = outputStream,
        businessName = cleanBusinessName,
        exportedByEmail = exportedByEmail,
        timestamp = timestamp
      )
    } finally {
      try {
        pdfDocument.close()
      } catch (_: Throwable) {
        // Ignore close errors if native PDF handle was uninitialized
      }
    }
  }

  private fun writeStandardPdfFallback(
    profiles: List<CustomerProfile>,
    outputStream: OutputStream,
    businessName: String,
    exportedByEmail: String?,
    timestamp: String
  ) {
    val linesPerPage = 44
    val allLines = mutableListOf<String>()
    allLines.add("$businessName - Login Profile Details")
    allLines.add(
      buildString {
        append("Exported: $timestamp | Total Profiles: ${profiles.size}")
        if (!exportedByEmail.isNullOrBlank()) append(" | Admin: $exportedByEmail")
      }
    )
    allLines.add("----------------------------------------------------------------------")

    if (profiles.isEmpty()) {
      allLines.add("No registered login profiles available to export.")
    } else {
      profiles.forEachIndexed { idx, p ->
        val name = p.name.trim().ifBlank { "Unnamed User" }
        val status = if (p.isComplete) "Verified" else "Incomplete"
        val uid = p.userId.ifBlank { p.id }.ifBlank { "-" }
        allLines.add("${idx + 1}. $name [$status]")
        allLines.add("   Email: ${p.email.ifBlank { "-" }}")
        allLines.add("   Mobile: ${p.mobileNumber.ifBlank { "-" }} | WhatsApp: ${p.whatsappLink.ifBlank { "-" }}")
        allLines.add("   Address: ${p.address.ifBlank { "-" }}")
        allLines.add("   Location: ${p.location.ifBlank { "-" }}")
        allLines.add("   Maps: ${p.googleMapsLink.orEmpty().ifBlank { "-" }}")
        allLines.add("   UID: $uid")
        allLines.add("")
      }
    }

    val pages = allLines.chunked(linesPerPage).ifEmpty { listOf(listOf("")) }
    val objects = mutableListOf<String>()

    // 1: Catalog, 2: Pages, 3: Font
    val pageObjectIds = mutableListOf<Int>()
    val firstPageObjId = 4
    pages.forEachIndexed { index, _ ->
      pageObjectIds.add(firstPageObjId + (index * 2))
    }

    objects.add("<< /Type /Catalog /Pages 2 0 R >>")
    objects.add("<< /Type /Pages /Kids [${pageObjectIds.joinToString(" ") { "$it 0 R" }}] /Count ${pages.size} >>")
    objects.add("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>")

    pages.forEachIndexed { index, pageLines ->
      val pageId = firstPageObjId + (index * 2)
      val contentId = pageId + 1
      val streamContent = buildString {
        append("BT\n/F1 10 Tf\n36 806 Td\n14 TL\n")
        pageLines.forEach { rawLine ->
          val escaped = escapePdfLiteral(rawLine)
          append("($escaped) Tj\nT*\n")
        }
        append("ET\n")
      }
      objects.add(
        "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $A4_WIDTH $A4_HEIGHT] " +
          "/Resources << /Font << /F1 3 0 R >> >> /Contents $contentId 0 R >>"
      )
      objects.add("<< /Length ${streamContent.toByteArray(Charsets.US_ASCII).size} >>\nstream\n$streamContent\nendstream")
    }

    val pdfBuilder = StringBuilder()
    pdfBuilder.append("%PDF-1.4\n")
    val offsets = mutableListOf<Int>()
    offsets.add(0)
    objects.forEachIndexed { idx, body ->
      offsets.add(pdfBuilder.toString().toByteArray(Charsets.US_ASCII).size)
      pdfBuilder.append("${idx + 1} 0 obj\n$body\nendobj\n")
    }
    val xrefOffset = pdfBuilder.toString().toByteArray(Charsets.US_ASCII).size
    pdfBuilder.append("xref\n0 ${objects.size + 1}\n")
    pdfBuilder.append("0000000000 65535 f \n")
    for (i in 1..objects.size) {
      pdfBuilder.append(String.format(Locale.US, "%010d 00000 n \n", offsets[i]))
    }
    pdfBuilder.append("trailer\n<< /Size ${objects.size + 1} /Root 1 0 R >>\nstartxref\n$xrefOffset\n%%EOF\n")

    outputStream.write(pdfBuilder.toString().toByteArray(Charsets.US_ASCII))
    outputStream.flush()
  }

  private fun escapePdfLiteral(text: String): String = buildString(text.length) {
    for (ch in text) {
      when {
        ch == '\\' -> append("\\\\")
        ch == '(' -> append("\\(")
        ch == ')' -> append("\\)")
        ch.code in 32..126 -> append(ch)
        else -> append(' ')
      }
    }
  }

  private fun drawPageFooter(
    canvas: Canvas,
    pageNumber: Int,
    businessName: String,
    footerPaint: Paint
  ) {
    canvas.drawText(
      "$businessName • Login Profile Details Report • Page $pageNumber",
      MARGIN_X,
      A4_HEIGHT - 18f,
      footerPaint
    )
  }

  internal fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
    val clean = text.replace('\r', ' ').replace('\n', ' ').trim()
    if (clean.isEmpty()) return listOf("-")
    val words = clean.split(Regex("\\s+"))
    val lines = mutableListOf<String>()
    var current = StringBuilder()

    for (word in words) {
      val candidate = if (current.isEmpty()) word else "$current $word"
      if (paint.measureText(candidate) <= maxWidth) {
        current = StringBuilder(candidate)
      } else {
        if (current.isNotEmpty()) {
          lines.add(current.toString())
          current = StringBuilder()
        }
        if (paint.measureText(word) <= maxWidth) {
          current.append(word)
        } else {
          // Break very long URLs / UIDs cleanly across characters
          var chunk = StringBuilder()
          for (ch in word) {
            val nextChunk = "$chunk$ch"
            if (paint.measureText(nextChunk) <= maxWidth) {
              chunk.append(ch)
            } else {
              if (chunk.isNotEmpty()) lines.add(chunk.toString())
              chunk = StringBuilder().append(ch)
            }
          }
          current = chunk
        }
      }
    }
    if (current.isNotEmpty()) {
      lines.add(current.toString())
    }
    return if (lines.isEmpty()) listOf("-") else lines
  }

  /**
   * Writes a valid Office Open XML (.xlsx) Excel workbook containing columns:
   * Column A: Name
   * Column B: Mobile Number
   */
  fun writeMobileNumbersExcelXlsx(
    profiles: List<CustomerProfile>,
    outputStream: OutputStream
  ) {
    val entries = listOf(
      "[Content_Types].xml" to CONTENT_TYPES_XML,
      "_rels/.rels" to ROOT_RELS_XML,
      "xl/workbook.xml" to WORKBOOK_XML,
      "xl/_rels/workbook.xml.rels" to WORKBOOK_RELS_XML,
      "xl/styles.xml" to STYLES_XML,
      "xl/worksheets/sheet1.xml" to buildSheet1Xml(profiles)
    )

    ZipOutputStream(outputStream).use { zip ->
      entries.forEach { (name, xmlContent) ->
        zip.putNextEntry(ZipEntry(name))
        zip.write(xmlContent.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
      }
      zip.finish()
    }
    outputStream.flush()
  }

  internal fun buildSheet1Xml(profiles: List<CustomerProfile>): String = buildString {
    append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
    append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">")
    append("<cols>")
    append("<col min=\"1\" max=\"1\" width=\"34\" customWidth=\"1\"/>")
    append("<col min=\"2\" max=\"2\" width=\"24\" customWidth=\"1\"/>")
    append("</cols>")
    append("<sheetData>")

    // Row 1: Bold Styled Header Row
    append("<row r=\"1\">")
    appendInlineStringCell("A1", "Name", styleIndex = 1)
    appendInlineStringCell("B1", "Mobile Number", styleIndex = 1)
    append("</row>")

    // Data Rows
    profiles.forEachIndexed { index, profile ->
      val rowNum = index + 2
      val displayName = profile.name.trim().ifBlank { "Unnamed User" }
      val displayMobile = profile.mobileNumber.trim().ifBlank { "-" }
      append("<row r=\"$rowNum\">")
      appendInlineStringCell("A$rowNum", displayName, styleIndex = 0)
      appendInlineStringCell("B$rowNum", displayMobile, styleIndex = 0)
      append("</row>")
    }

    append("</sheetData>")
    append("</worksheet>")
  }

  private fun StringBuilder.appendInlineStringCell(
    cellRef: String,
    rawValue: String,
    styleIndex: Int
  ) {
    val safeValue = escapeXml(stripInvalidXmlChars(rawValue))
    append("<c r=\"$cellRef\" t=\"inlineStr\" s=\"$styleIndex\"><is><t>$safeValue</t></is></c>")
  }

  private fun stripInvalidXmlChars(input: String): String {
    if (input.isEmpty()) return ""
    val out = StringBuilder(input.length)
    for (ch in input) {
      val code = ch.code
      val valid = code == 0x9 || code == 0xA || code == 0xD || (code >= 0x20 && code <= 0xD7FF) ||
        (code >= 0xE000 && code <= 0xFFFD)
      if (valid) out.append(ch)
    }
    return out.toString()
  }

  private fun escapeXml(input: String): String = buildString(input.length) {
    for (ch in input) {
      when (ch) {
        '&' -> append("&amp;")
        '<' -> append("&lt;")
        '>' -> append("&gt;")
        '"' -> append("&quot;")
        '\'' -> append("&apos;")
        else -> append(ch)
      }
    }
  }

  private const val CONTENT_TYPES_XML =
    "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
      "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">" +
      "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
      "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
      "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>" +
      "<Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>" +
      "<Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>" +
      "</Types>"

  private const val ROOT_RELS_XML =
    "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
      "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
      "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>" +
      "</Relationships>"

  private const val WORKBOOK_XML =
    "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
      "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" " +
      "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">" +
      "<sheets><sheet name=\"Mobile Numbers\" sheetId=\"1\" r:id=\"rId1\"/></sheets>" +
      "</workbook>"

  private const val WORKBOOK_RELS_XML =
    "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
      "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
      "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/>" +
      "<Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>" +
      "</Relationships>"

  private const val STYLES_XML =
    "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
      "<styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">" +
      "<fonts count=\"2\">" +
      "<font><sz val=\"11\"/><name val=\"Calibri\"/></font>" +
      "<font><b/><sz val=\"11\"/><color rgb=\"FFFFFFFF\"/><name val=\"Calibri\"/></font>" +
      "</fonts>" +
      "<fills count=\"3\">" +
      "<fill><patternFill patternType=\"none\"/></fill>" +
      "<fill><patternFill patternType=\"gray125\"/></fill>" +
      "<fill><patternFill patternType=\"solid\"><fgColor rgb=\"FF0C4A6E\"/></patternFill></fill>" +
      "</fills>" +
      "<borders count=\"1\"><border><left/><right/><top/><bottom/><diagonal/></border></borders>" +
      "<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>" +
      "<cellXfs count=\"2\">" +
      "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/>" +
      "<xf numFmtId=\"0\" fontId=\"1\" fillId=\"2\" borderId=\"0\" xfId=\"0\" applyFont=\"1\" applyFill=\"1\"/>" +
      "</cellXfs>" +
      "</styleSheet>"
}
