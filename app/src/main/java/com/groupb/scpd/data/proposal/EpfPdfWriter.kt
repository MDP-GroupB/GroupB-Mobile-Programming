package com.groupb.scpd.data.proposal

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.groupb.scpd.domain.proposal.EpfBlock
import java.io.OutputStream

/**
 * Draws the EPF blocks from EpfDocument onto A4 pages with Android's built-in PdfDocument
 * (android.graphics.pdf, no extra library). It only draws: what the PDF says is decided
 * in EpfDocument, which has the unit tests.
 */
object EpfPdfWriter {
    // A4 in PDF points (1 point = 1/72 inch)
    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 40f
    private const val CONTENT_WIDTH = PAGE_WIDTH - 2 * MARGIN
    private const val LABEL_WIDTH = 160f   // left column of "label: value" lines
    private const val CELL_PADDING = 4f

    private fun paint(size: Float, bold: Boolean = false, italic: Boolean = false, color: Int = Color.BLACK) =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
            typeface = Typeface.create(
                Typeface.DEFAULT,
                when {
                    bold && italic -> Typeface.BOLD_ITALIC
                    bold -> Typeface.BOLD
                    italic -> Typeface.ITALIC
                    else -> Typeface.NORMAL
                },
            )
        }

    private val titlePaint = paint(18f, bold = true)
    private val subtitlePaint = paint(11f, color = Color.DKGRAY)
    private val headingPaint = paint(13f, bold = true)
    private val bodyPaint = paint(10f)
    private val boldPaint = paint(10f, bold = true)
    private val notePaint = paint(9f, italic = true, color = Color.DKGRAY)
    private val footerPaint = paint(8f, color = Color.GRAY)
    private val linePaint = Paint().apply { style = Paint.Style.STROKE; strokeWidth = 0.5f; color = Color.GRAY }
    private val headerFill = Paint().apply { style = Paint.Style.FILL; color = Color.rgb(230, 230, 230) }

    /** Writes every block to `out` as a PDF. The caller opens and closes the stream. */
    fun write(blocks: List<EpfBlock>, out: OutputStream) {
        val pdf = PdfDocument()
        try {
            val pages = Pages(pdf)
            blocks.forEach { pages.draw(it) }
            pages.finish()
            pdf.writeTo(out)
        } finally {
            pdf.close()   // frees the pages' memory even if writing fails
        }
    }

    /** Keeps track of the current page and how far down it we have drawn, and starts a new page when needed. */
    private class Pages(private val pdf: PdfDocument) {
        private var number = 0
        private lateinit var page: PdfDocument.Page
        private val canvas: Canvas get() = page.canvas
        private var y = 0f   // top of the next thing to draw

        init { newPage() }

        private fun newPage() {
            if (number > 0) finishPage()
            number++
            page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, number).create())
            y = MARGIN
        }

        private fun finishPage() {
            canvas.drawText("Page $number", MARGIN, PAGE_HEIGHT - MARGIN / 2, footerPaint)
            pdf.finishPage(page)
        }

        fun finish() = finishPage()

        /** Starts a new page if `height` does not fit on this one. Returns true if it did. */
        private fun makeRoom(height: Float): Boolean {
            if (y + height <= PAGE_HEIGHT - MARGIN) return false
            newPage()
            return true
        }

        /**
         * Draws lines one under the other, starting at `top` (the top edge of the first line).
         * drawText expects the baseline, not the top, so we move down by the font's ascent.
         */
        private fun drawLines(lines: List<String>, x: Float, top: Float, paint: Paint) {
            lines.forEachIndexed { i, line ->
                canvas.drawText(line, x, top + i * paint.fontSpacing - paint.ascent(), paint)
            }
        }

        fun draw(block: EpfBlock) {
            when (block) {
                is EpfBlock.Title -> {
                    // Wrapped, so a long club name goes onto a second line instead of past the margin
                    val title = wrap(block.text, titlePaint, CONTENT_WIDTH)
                    drawLines(title, MARGIN, y, titlePaint)
                    y += title.size * titlePaint.fontSpacing + 2
                    val subtitle = wrap(block.subtitle, subtitlePaint, CONTENT_WIDTH)
                    drawLines(subtitle, MARGIN, y, subtitlePaint)
                    y += subtitle.size * subtitlePaint.fontSpacing + 8
                }
                is EpfBlock.Heading -> {
                    // Keep a heading with at least two lines of what follows it
                    makeRoom(headingPaint.fontSpacing + 2 * bodyPaint.fontSpacing + 14)
                    y += 10
                    drawLines(listOf(block.text), MARGIN, y, headingPaint)
                    y += headingPaint.fontSpacing + 4
                }
                is EpfBlock.Field -> {
                    val label = wrap(block.label, boldPaint, LABEL_WIDTH - 8)
                    val value = wrap(block.value, bodyPaint, CONTENT_WIDTH - LABEL_WIDTH)
                    val height = maxOf(label.size, value.size) * bodyPaint.fontSpacing
                    makeRoom(height)
                    drawLines(label, MARGIN, y, boldPaint)
                    drawLines(value, MARGIN + LABEL_WIDTH, y, bodyPaint)
                    y += height + 3
                }
                is EpfBlock.Paragraph -> {
                    wrap(block.text, bodyPaint, CONTENT_WIDTH).forEach { line ->
                        makeRoom(bodyPaint.fontSpacing)
                        drawLines(listOf(line), MARGIN, y, bodyPaint)
                        y += bodyPaint.fontSpacing
                    }
                    y += 3
                }
                is EpfBlock.Note -> {
                    val lines = wrap(block.text, notePaint, CONTENT_WIDTH)
                    makeRoom(lines.size * notePaint.fontSpacing)
                    drawLines(lines, MARGIN, y, notePaint)
                    y += lines.size * notePaint.fontSpacing + 4
                }
                is EpfBlock.Table -> drawTable(block)
            }
        }

        private fun drawTable(table: EpfBlock.Table) {
            val total = table.weights.sum()
            val widths = table.weights.map { CONTENT_WIDTH * it / total }

            fun wrapRow(cells: List<String>, paint: Paint) =
                cells.mapIndexed { i, cell -> wrap(cell, paint, widths[i] - 2 * CELL_PADDING) }

            fun heightOf(wrapped: List<List<String>>, paint: Paint) =
                wrapped.maxOf { maxOf(it.size, 1) } * paint.fontSpacing + 2 * CELL_PADDING

            fun drawRow(cells: List<String>, paint: Paint, header: Boolean) {
                val wrapped = wrapRow(cells, paint)
                val height = heightOf(wrapped, paint)
                // A row never splits across pages; on a new page the header is repeated first
                if (makeRoom(height) && !header) drawRow(table.headers, boldPaint, header = true)
                var x = MARGIN
                wrapped.forEachIndexed { i, lines ->
                    if (header) canvas.drawRect(x, y, x + widths[i], y + height, headerFill)
                    canvas.drawRect(x, y, x + widths[i], y + height, linePaint)
                    drawLines(lines, x + CELL_PADDING, y + CELL_PADDING, paint)
                    x += widths[i]
                }
                y += height
            }

            // Keep the header with the first row, so a header is never left alone at the bottom of a page
            val headerHeight = heightOf(wrapRow(table.headers, boldPaint), boldPaint)
            val firstRowHeight = table.rows.firstOrNull()?.let { heightOf(wrapRow(it, bodyPaint), bodyPaint) } ?: 0f
            makeRoom(headerHeight + firstRowHeight)

            drawRow(table.headers, boldPaint, header = true)
            table.rows.forEach { drawRow(it, bodyPaint, header = false) }
            y += 6
        }
    }

    /** Splits text into lines that fit `width`, keeping the user's own line breaks. Very long words are cut. */
    internal fun wrap(text: String, paint: Paint, width: Float): List<String> {
        val lines = mutableListOf<String>()
        for (paragraph in text.split('\n')) {
            var line = ""
            for (word in paragraph.split(' ').filter { it.isNotEmpty() }) {
                val candidate = if (line.isEmpty()) word else "$line $word"
                when {
                    paint.measureText(candidate) <= width -> line = candidate
                    else -> {
                        if (line.isNotEmpty()) lines += line
                        // A word wider than the column is cut into pieces that fit
                        var rest = word
                        while (paint.measureText(rest) > width && rest.length > 1) {
                            val fit = paint.breakText(rest, true, width, null).coerceAtLeast(1)
                            lines += rest.take(fit)
                            rest = rest.drop(fit)
                        }
                        line = rest
                    }
                }
            }
            lines += line   // an empty paragraph keeps an empty line
        }
        return lines
    }
}