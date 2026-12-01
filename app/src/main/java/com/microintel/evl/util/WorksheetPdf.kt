package com.microintel.evl.util

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.microintel.evl.data.Word
import java.io.File

class WsDay(val day: Int, val words: List<Word>)

/** Printable worksheet: per day, numbered words with N tick boxes (attendance-sheet style). A4 landscape. */
object WorksheetPdf {
    const val ROWS_PER_PAGE = 25

    fun pagesFor(days: List<WsDay>) = days.sumOf { Math.ceil(it.words.size / ROWS_PER_PAGE.toDouble()).toInt() }

    fun make(days: List<WsDay>, boxes: Int, out: File, onProgress: (Float) -> Unit) {
        val total = pagesFor(days)
        val W = 842; val H = 595; val M = 28f
        val snW = 30f; val wordW = 120f; val rowH = 18f; val headH = 22f
        val boxW = (W - 2 * M - snW - wordW) / boxes
        val doc = PdfDocument()
        var pageNo = 0

        fun paint(size: Float, bold: Boolean = false, gray: Float = 0f, align: Paint.Align = Paint.Align.LEFT) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size; typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT; textAlign = align
            val g = (gray * 255).toInt(); color = Color.rgb(g, g, g)
        }
        fun linePaint(width: Float, gray: Float) = Paint().apply { strokeWidth = width; val g = (gray * 255).toInt(); color = Color.rgb(g, g, g) }

        for (d in days) {
            val parts = Math.ceil(d.words.size / ROWS_PER_PAGE.toDouble()).toInt()
            var i = 0
            while (i < d.words.size) {
                val chunk = d.words.subList(i, minOf(i + ROWS_PER_PAGE, d.words.size))
                pageNo++
                val page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, pageNo).create())
                val c = page.canvas
                c.drawText("Day ${d.day}", M, M + 16, paint(20f, true))
                c.drawText("EVL Vocabulary Worksheet - ${d.words.size} words" + (if (parts > 1) " (page ${i / ROWS_PER_PAGE + 1} of $parts)" else ""), M, M + 30, paint(9f, gray = 0.4f))
                c.drawText("Name: ______________________", W - M - 330, M + 14, paint(10f))
                c.drawText("Month: ______________", W - M - 120, M + 14, paint(10f))
                val top = M + 44; val left = M; val right = W - M
                val bottom = top + headH + chunk.size * rowH
                c.drawRect(left, top, right, top + headH, Paint().apply { color = Color.rgb(230, 230, 230) })
                c.drawText("No.", left + snW / 2, top + 14, paint(9f, true, align = Paint.Align.CENTER))
                c.drawText("Word", left + snW + 8, top + 14, paint(9f, true))
                for (b in 0 until boxes) c.drawText("${b + 1}", left + snW + wordW + boxW * (b + 0.5f), top + 14, paint(if (boxes > 31) 6f else 7.5f, true, align = Paint.Align.CENTER))
                val lp = linePaint(0.5f, 0.55f)
                for (r in 0..chunk.size) c.drawLine(left, top + headH + r * rowH, right, top + headH + r * rowH, lp)
                c.drawLine(left, top, right, top, lp); c.drawLine(left, top, left, bottom, lp); c.drawLine(right, top, right, bottom, lp)
                c.drawLine(left + snW, top, left + snW, bottom, lp); c.drawLine(left + snW + wordW, top, left + snW + wordW, bottom, lp)
                val lp2 = linePaint(0.4f, 0.7f)
                for (b in 1 until boxes) c.drawLine(left + snW + wordW + b * boxW, top, left + snW + wordW + b * boxW, bottom, lp2)
                chunk.forEachIndexed { r, w ->
                    val y = top + headH + r * rowH + 13
                    c.drawText("${i + r + 1}", left + snW / 2, y, paint(9.5f, align = Paint.Align.CENTER))
                    c.drawText(w.word, left + snW + 8, y, paint(10.5f, true))
                }
                c.drawText("Tick a box each day you practise the word.", M, H - M + 6, paint(8f, gray = 0.45f))
                c.drawText("EVL - English Vocabulary Learning - Microintel", W - M, H - M + 6, paint(8f, gray = 0.45f, align = Paint.Align.RIGHT))
                doc.finishPage(page)
                onProgress(pageNo.toFloat() / total)
                i += ROWS_PER_PAGE
            }
        }
        out.parentFile?.mkdirs()
        out.outputStream().use { doc.writeTo(it) }
        doc.close()
    }
}
