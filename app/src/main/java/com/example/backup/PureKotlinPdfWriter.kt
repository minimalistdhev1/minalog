package com.example.backup

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import kotlin.math.min

object PureKotlinPdfWriter {

  data class PdfSection(
    val heading: String,
    val body: String,
  )

  data class PdfExportData(
    val title: String,
    val metadataLine: String,
    val bodyText: String,
    val sections: List<PdfSection>,
    val coverImageFile: File?,
  )

  fun write(data: PdfExportData, output: OutputStream) {
    val pageWidth = 595f
    val pageHeight = 842f
    val margin = 48f
    val bottomMargin = 54f

    val coverJpeg = prepareCoverJpeg(data.coverImageFile)
    val contentStreams = mutableListOf<String>()

    var buf = StringBuilder()
    var y = pageHeight - margin

    fun flushPage() {
      val pageNum = contentStreams.size + 1
      buf.append("BT /F1 9 Tf $margin 30 Td (Page $pageNum) Tj ET\n")
      contentStreams.add(buf.toString())
      buf = StringBuilder()
      y = pageHeight - margin
    }

    fun ensureSpace(neededHeight: Float) {
      if (y - neededHeight < bottomMargin) {
        flushPage()
      }
    }

    fun drawLines(
      lines: List<String>,
      fontRef: String,
      fontSize: Int,
      lineHeight: Float,
      extraAfter: Float = 0f,
    ) {
      for (line in lines) {
        ensureSpace(lineHeight)
        y -= lineHeight
        val escaped = escapePdfLiteral(line)
        buf.append("BT /$fontRef $fontSize Tf $margin ${y.toInt()} Td ($escaped) Tj ET\n")
      }
      y -= extraAfter
    }

    drawLines(wrapText(data.title, 48), "F2", 18, 22f, extraAfter = 4f)
    drawLines(wrapText(data.metadataLine, 82), "F1", 10, 14f, extraAfter = 10f)

    if (coverJpeg != null) {
      val maxW = pageWidth - margin * 2f
      val maxH = 210f
      val scale = min(maxW / coverJpeg.width.coerceAtLeast(1), maxH / coverJpeg.height.coerceAtLeast(1))
      val drawW = (coverJpeg.width * scale).coerceAtLeast(1f)
      val drawH = (coverJpeg.height * scale).coerceAtLeast(1f)
      ensureSpace(drawH + 12f)
      y -= drawH
      buf.append("q ${drawW.toInt()} 0 0 ${drawH.toInt()} $margin ${y.toInt()} cm /Im1 Do Q\n")
      y -= 14f
    }

    if (data.sections.isEmpty()) {
      drawLines(wrapText(data.bodyText.ifBlank { "(Empty)" }, 78), "F1", 11, 15f, extraAfter = 8f)
    } else {
      data.sections.forEach { section ->
        drawLines(wrapText(section.heading, 60), "F2", 13, 18f, extraAfter = 2f)
        drawLines(wrapText(section.body.ifBlank { "(Empty page)" }, 78), "F1", 11, 15f, extraAfter = 12f)
      }
    }

    flushPage()

    // Build PDF objects:
    // 1: Catalog, 2: Pages, 3: F1 Helvetica, 4: F2 Helvetica-Bold,
    // Optional 5: Im1 Cover Image XObject, then pairs of (Page, ContentStream)
    val imageObjNum = if (coverJpeg != null) 5 else -1
    val firstPageObjNum = if (coverJpeg != null) 6 else 5
    val pageObjNums = mutableListOf<Int>()
    val objects = mutableListOf<ByteArray>()

    // Placeholders for 1 & 2 filled once page numbers known
    objects.add(ByteArray(0)) // obj 1
    objects.add(ByteArray(0)) // obj 2
    objects.add("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>".toByteArray(StandardCharsets.US_ASCII))
    objects.add("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold >>".toByteArray(StandardCharsets.US_ASCII))

    if (coverJpeg != null) {
      val imgHeader =
        "<< /Type /XObject /Subtype /Image /Width ${coverJpeg.width} /Height ${coverJpeg.height} /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length ${coverJpeg.bytes.size} >>\nstream\n"
          .toByteArray(StandardCharsets.US_ASCII)
      val imgFooter = "\nendstream".toByteArray(StandardCharsets.US_ASCII)
      objects.add(imgHeader + coverJpeg.bytes + imgFooter)
    }

    var nextObjNum = firstPageObjNum
    contentStreams.forEach { streamStr ->
      val pageNum = nextObjNum++
      val contentNum = nextObjNum++
      pageObjNums.add(pageNum)

      val xObjectEntry = if (imageObjNum > 0) " /XObject << /Im1 $imageObjNum 0 R >>" else ""
      val pageDict =
        "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /Font << /F1 3 0 R /F2 4 0 R >>$xObjectEntry >> /Contents $contentNum 0 R >>"
      objects.add(pageDict.toByteArray(StandardCharsets.US_ASCII))

      val streamBytes = streamStr.toByteArray(StandardCharsets.ISO_8859_1)
      val contentHeader =
        "<< /Length ${streamBytes.size} >>\nstream\n".toByteArray(StandardCharsets.US_ASCII)
      val contentFooter = "\nendstream".toByteArray(StandardCharsets.US_ASCII)
      objects.add(contentHeader + streamBytes + contentFooter)
    }

    objects[0] = "<< /Type /Catalog /Pages 2 0 R >>".toByteArray(StandardCharsets.US_ASCII)
    val kids = pageObjNums.joinToString(" ") { "$it 0 R" }
    objects[1] =
      "<< /Type /Pages /Kids [$kids] /Count ${pageObjNums.size} >>".toByteArray(StandardCharsets.US_ASCII)

    val pdfBytes = ByteArrayOutputStream()
    pdfBytes.write("%PDF-1.4\n".toByteArray(StandardCharsets.US_ASCII))
    val offsets = LongArray(objects.size + 1)
    objects.forEachIndexed { idx, objBody ->
      val objNumber = idx + 1
      offsets[objNumber] = pdfBytes.size().toLong()
      pdfBytes.write("$objNumber 0 obj\n".toByteArray(StandardCharsets.US_ASCII))
      pdfBytes.write(objBody)
      pdfBytes.write("\nendobj\n".toByteArray(StandardCharsets.US_ASCII))
    }

    val xrefOffset = pdfBytes.size().toLong()
    pdfBytes.write("xref\n0 ${objects.size + 1}\n".toByteArray(StandardCharsets.US_ASCII))
    pdfBytes.write("0000000000 65535 f \n".toByteArray(StandardCharsets.US_ASCII))
    for (i in 1..objects.size) {
      pdfBytes.write(String.format("%010d 00000 n \n", offsets[i]).toByteArray(StandardCharsets.US_ASCII))
    }
    pdfBytes.write(
      "trailer\n<< /Size ${objects.size + 1} /Root 1 0 R >>\nstartxref\n$xrefOffset\n%%EOF\n"
        .toByteArray(StandardCharsets.US_ASCII)
    )

    output.write(pdfBytes.toByteArray())
  }

  private data class CoverJpeg(val width: Int, val height: Int, val bytes: ByteArray)

  private fun prepareCoverJpeg(file: File?): CoverJpeg? {
    if (file == null || !file.exists() || !file.isFile) return null
    return runCatching {
      val bmp = BitmapFactory.decodeFile(file.absolutePath) ?: return null
      try {
        val baos = ByteArrayOutputStream()
        if (!bmp.compress(Bitmap.CompressFormat.JPEG, 85, baos)) return null
        CoverJpeg(bmp.width, bmp.height, baos.toByteArray())
      } finally {
        bmp.recycle()
      }
    }.getOrNull()
  }

  private fun wrapText(text: String, maxCharsPerLine: Int): List<String> {
    if (text.isEmpty()) return listOf("")
    val out = mutableListOf<String>()
    text.split('\n').forEach { paragraph ->
      if (paragraph.isEmpty()) {
        out.add("")
      } else {
        var remaining = paragraph.trimEnd()
        while (remaining.length > maxCharsPerLine) {
          val splitAt = remaining.lastIndexOf(' ', maxCharsPerLine)
          val cut = if (splitAt > maxCharsPerLine / 3) splitAt else maxCharsPerLine
          out.add(remaining.substring(0, cut).trimEnd())
          remaining = remaining.substring(cut).trimStart()
        }
        out.add(remaining)
      }
    }
    return out
  }

  private fun escapePdfLiteral(raw: String): String {
    val sb = StringBuilder(raw.length + 8)
    for (ch in raw) {
      when (ch) {
        '\\' -> sb.append("\\\\")
        '(' -> sb.append("\\(")
        ')' -> sb.append("\\)")
        '\r' -> Unit
        else -> sb.append(if (ch.code in 32..126) ch else '?')
      }
    }
    return sb.toString()
  }
}
