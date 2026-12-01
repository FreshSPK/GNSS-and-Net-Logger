package com.example.export

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

internal object ManualPdfStyle {
    const val PAGE_WIDTH = 595
    const val PAGE_HEIGHT = 842
    const val MARGIN = 34f
    const val CONTENT_WIDTH = PAGE_WIDTH - 2 * MARGIN // 527 pt
    const val BODY_TOP_Y = 48f
    const val FOOTER_SAFE_Y = PAGE_HEIGHT - 36f // 806 pt max content Y

    val DARK_NAVY = Color.parseColor("#0F172A")
    val SLATE = Color.parseColor("#1E293B")
    val BODY = Color.parseColor("#1F2937")
    val MUTED = Color.parseColor("#475569")
    val LIGHT_BG = Color.parseColor("#F8FAFC")
    val CARD_BORDER = Color.parseColor("#CBD5E1")
    val CYAN = Color.parseColor("#0284C7")
    val CYAN_BG = Color.parseColor("#E0F2FE")
    val EMERALD = Color.parseColor("#059669")
    val EMERALD_BG = Color.parseColor("#DCFCE7")
    val AMBER = Color.parseColor("#D97706")
    val AMBER_BG = Color.parseColor("#FEF3C7")
    val CRIMSON = Color.parseColor("#DC2626")
    val CRIMSON_BG = Color.parseColor("#FEE2E2")
    val PURPLE = Color.parseColor("#7C3AED")
    val PURPLE_BG = Color.parseColor("#EDE9FE")
    val VUT_RED = Color.parseColor("#E4002B")
    val TEAL = Color.parseColor("#0D9488")

    fun fillPaint(color: Int): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        this.color = color
    }

    fun strokePaint(color: Int, width: Float): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = width
        this.color = color
    }

    fun textPaint(
        size: Float,
        color: Int,
        bold: Boolean = false,
        mono: Boolean = false
    ): TextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        val family = if (mono) Typeface.MONOSPACE else Typeface.SANS_SERIF
        typeface = Typeface.create(family, if (bold) Typeface.BOLD else Typeface.NORMAL)
    }

    fun Int.withAlpha(alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(this), Color.green(this), Color.blue(this))

    fun drawRunningHeader(c: Canvas, chapterLabel: String) {
        c.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 32f, fillPaint(DARK_NAVY))
        c.drawRect(0f, 32f, PAGE_WIDTH.toFloat(), 34.5f, fillPaint(CYAN))
        c.drawText(chapterLabel, MARGIN, 21f, textPaint(8.6f, Color.WHITE, bold = true))
        c.drawText("v1.10", PAGE_WIDTH - MARGIN - 25f, 21f, textPaint(8.6f, Color.parseColor("#38BDF8"), bold = true))
    }

    fun drawPageFooter(c: Canvas, pageNum: Int, totalPages: Int, isCs: Boolean) {
        val y = PAGE_HEIGHT - 24f
        c.drawLine(MARGIN, y - 8f, PAGE_WIDTH - MARGIN, y - 8f, strokePaint(CARD_BORDER, 0.8f))
        val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        c.drawText(
            "GNSS & Net Logger v1.10 • Ing. Jan Kufa, Ph.D. (VUT FEKT UREL) • $dateStr",
            MARGIN, y + 4f, textPaint(7.4f, MUTED)
        )
        val pageLabel = if (isCs) "Strana $pageNum / $totalPages" else "Page $pageNum / $totalPages"
        val pTp = textPaint(7.6f, SLATE, bold = true)
        c.drawText(pageLabel, PAGE_WIDTH - MARGIN - pTp.measureText(pageLabel), y + 4f, pTp)
    }

    fun drawSectionHeading(c: Canvas, startY: Float, title: String, accentColor: Int): Float {
        c.drawRect(MARGIN, startY + 2f, MARGIN + 4f, startY + 15.5f, fillPaint(accentColor))
        c.drawText(title, MARGIN + 10f, startY + 13f, textPaint(11.3f, DARK_NAVY, bold = true))
        return startY + 21f
    }

    fun drawSubHeading(c: Canvas, startY: Float, title: String, color: Int = SLATE): Float {
        c.drawText(title, MARGIN, startY + 10.5f, textPaint(9.4f, color, bold = true))
        return startY + 15f
    }

    fun drawParagraph(
        c: Canvas,
        startY: Float,
        text: String,
        fontSize: Float = 8.6f,
        color: Int = BODY
    ): Float = drawParagraphInBox(c, MARGIN, startY, CONTENT_WIDTH, text, fontSize, color)

    fun drawParagraphInBox(
        c: Canvas,
        x: Float,
        y: Float,
        width: Float,
        text: String,
        fontSize: Float,
        color: Int,
        bold: Boolean = false,
        mono: Boolean = false
    ): Float {
        val tp = textPaint(fontSize, color, bold = bold, mono = mono)
        val w = width.toInt().coerceAtLeast(10)
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, tp, w)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(1.3f, 1.10f)
            .setIncludePad(false)
            .build()
        c.save()
        c.translate(x, y)
        layout.draw(c)
        c.restore()
        return y + layout.height
    }

    data class LatexEq(
        val latex: String,
        val number: String? = null,
        val note: String? = null
    )

    fun drawLatexFormulaBox(
        c: Canvas,
        startY: Float,
        label: String,
        equations: List<LatexEq>,
        accentColor: Int = CYAN,
        eqFontSize: Float = 9.4f,
        footerLegend: String? = null
    ): Float {
        val padX = 9f
        val padY = 7f
        val xLeft = MARGIN + padX + 4f
        val xRight = PAGE_WIDTH - MARGIN - padX
        val innerW = (xRight - xLeft).toInt().coerceAtLeast(10)
        val lblTp = textPaint(8.2f, accentColor, bold = true)
        val lblLayout = StaticLayout.Builder.obtain(label, 0, label.length, lblTp, innerW)
            .setIncludePad(false).build()

        val legendTp = textPaint(7.1f, MUTED)
        val legendLayout = footerLegend?.let {
            StaticLayout.Builder.obtain(it, 0, it.length, legendTp, innerW)
                .setLineSpacing(1.0f, 1.08f).setIncludePad(false).build()
        }

        val eqRowGap = 5.5f
        val noteSize = (eqFontSize * 0.72f).coerceAtLeast(6.7f)
        val rowHeights = equations.map { eq ->
            val box = LatexMathRenderer.parse(eq.latex, eqFontSize)
            val eqNumPaint = textPaint(eqFontSize * 0.84f, MUTED)
            val tagW = eq.number?.let { eqNumPaint.measureText("($it)") + 8f } ?: 0f
            val notePaint = textPaint(noteSize, MUTED)
            val noteW = eq.note?.let { notePaint.measureText(it) + 12f } ?: 0f
            val maxMathW = (xRight - xLeft - tagW).coerceAtLeast(60f)
            val fitsInline = eq.note != null && (box.width + noteW <= maxMathW)
            val availW = if (fitsInline) maxMathW - noteW else maxMathW
            val scale = if (box.width > availW && box.width > 0f) (availW / box.width).coerceAtMost(1f) else 1f
            val h = (box.ascent + box.descent) * scale +
                if (eq.note != null && !fitsInline) (2.5f + noteSize * 1.15f) else 0f
            h
        }

        val eqBlockH = rowHeights.sum() + (equations.size - 1).coerceAtLeast(0) * eqRowGap
        val legendH = legendLayout?.let { it.height + 5f } ?: 0f
        val boxH = padY * 2 + lblLayout.height + 5f + eqBlockH + legendH

        val rect = RectF(MARGIN, startY, PAGE_WIDTH - MARGIN, startY + boxH)
        c.drawRoundRect(rect, 5.5f, 5.5f, fillPaint(LIGHT_BG))
        c.drawRoundRect(rect, 5.5f, 5.5f, strokePaint(accentColor.withAlpha(115), 0.9f))
        c.drawRect(MARGIN, startY + 2f, MARGIN + 3.2f, startY + boxH - 2f, fillPaint(accentColor))

        c.save()
        c.translate(xLeft, startY + padY)
        lblLayout.draw(c)
        c.restore()

        var cy = startY + padY + lblLayout.height + 5f
        equations.forEachIndexed { idx, eq ->
            if (idx > 0) {
                val sepY = cy - eqRowGap * 0.5f
                c.drawLine(xLeft, sepY, xRight, sepY, strokePaint(CARD_BORDER.withAlpha(135), 0.45f))
            }
            cy = LatexMathRenderer.drawEquationRow(
                c = c,
                latex = eq.latex,
                xLeft = xLeft,
                xRightLimit = xRight,
                topY = cy,
                eqNum = eq.number,
                note = eq.note,
                fontSize = eqFontSize,
                mathColor = DARK_NAVY,
                mutedColor = MUTED,
                centerHorizontally = false
            )
            if (idx < equations.lastIndex) cy += eqRowGap
        }

        if (legendLayout != null) {
            cy += 4.5f
            c.save()
            c.translate(xLeft, cy)
            legendLayout.draw(c)
            c.restore()
        }

        return startY + boxH
    }

    fun drawKeyValueRowBox(
        c: Canvas,
        startY: Float,
        title: String,
        body: String,
        bgColor: Int = LIGHT_BG,
        accentColor: Int = CYAN,
        titleSize: Float = 8.7f,
        bodySize: Float = 8.0f
    ): Float {
        val pad = 6.5f
        val innerW = (CONTENT_WIDTH - pad * 2 - 6f).toInt().coerceAtLeast(10)
        val titleTp = textPaint(titleSize, accentColor, bold = true)
        val bodyTp = textPaint(bodySize, BODY)
        val titleLayout = StaticLayout.Builder.obtain(title, 0, title.length, titleTp, innerW)
            .setIncludePad(false).build()
        val bodyLayout = StaticLayout.Builder.obtain(body, 0, body.length, bodyTp, innerW)
            .setLineSpacing(1.1f, 1.08f).setIncludePad(false).build()

        val boxH = pad * 2 + titleLayout.height + 2f + bodyLayout.height
        val rect = RectF(MARGIN, startY, PAGE_WIDTH - MARGIN, startY + boxH)
        c.drawRoundRect(rect, 5.5f, 5.5f, fillPaint(bgColor))
        c.drawRoundRect(rect, 5.5f, 5.5f, strokePaint(CARD_BORDER, 0.75f))
        c.drawRect(MARGIN, startY + 2.5f, MARGIN + 3.5f, startY + boxH - 2.5f, fillPaint(accentColor))

        c.save()
        c.translate(MARGIN + pad + 4f, startY + pad)
        titleLayout.draw(c)
        c.translate(0f, titleLayout.height + 2f)
        bodyLayout.draw(c)
        c.restore()
        return startY + boxH
    }

    fun drawCalloutCard(
        c: Canvas,
        startY: Float,
        title: String,
        body: String,
        bgColor: Int,
        borderColor: Int,
        titleColor: Int = borderColor,
        bodyColor: Int = BODY,
        titleSize: Float = 9.1f,
        bodySize: Float = 8.1f
    ): Float {
        val pad = 8f
        val innerW = (CONTENT_WIDTH - pad * 2).toInt().coerceAtLeast(10)
        val titleTp = textPaint(titleSize, titleColor, bold = true)
        val bodyTp = textPaint(bodySize, bodyColor)
        val titleLayout = StaticLayout.Builder.obtain(title, 0, title.length, titleTp, innerW)
            .setIncludePad(false).build()
        val bodyLayout = StaticLayout.Builder.obtain(body, 0, body.length, bodyTp, innerW)
            .setLineSpacing(1.2f, 1.10f).setIncludePad(false).build()

        val boxH = pad * 2 + titleLayout.height + 3f + bodyLayout.height
        val rect = RectF(MARGIN, startY, PAGE_WIDTH - MARGIN, startY + boxH)
        c.drawRoundRect(rect, 7f, 7f, fillPaint(bgColor))
        c.drawRoundRect(rect, 7f, 7f, strokePaint(borderColor, 1.1f))

        c.save()
        c.translate(MARGIN + pad, startY + pad)
        titleLayout.draw(c)
        c.translate(0f, titleLayout.height + 3f)
        bodyLayout.draw(c)
        c.restore()
        return startY + boxH
    }

    fun drawTwoColumnCards(
        c: Canvas,
        startY: Float,
        leftTitle: String,
        leftBody: String,
        leftAccent: Int,
        rightTitle: String,
        rightBody: String,
        rightAccent: Int,
        bgColor: Int = LIGHT_BG
    ): Float {
        val gap = 10f
        val colW = (CONTENT_WIDTH - gap) / 2f
        val pad = 7f
        val innerW = (colW - pad * 2 - 4f).toInt().coerceAtLeast(10)

        fun buildLayouts(t: String, b: String, accent: Int): Triple<StaticLayout, StaticLayout, Float> {
            val tl = StaticLayout.Builder.obtain(t, 0, t.length, textPaint(8.5f, accent, bold = true), innerW)
                .setIncludePad(false).build()
            val bl = StaticLayout.Builder.obtain(b, 0, b.length, textPaint(7.8f, BODY), innerW)
                .setLineSpacing(1.1f, 1.07f).setIncludePad(false).build()
            return Triple(tl, bl, pad * 2 + tl.height + 2.5f + bl.height)
        }

        val (lt, lb, lh) = buildLayouts(leftTitle, leftBody, leftAccent)
        val (rt, rb, rh) = buildLayouts(rightTitle, rightBody, rightAccent)
        val h = maxOf(lh, rh)

        val lRect = RectF(MARGIN, startY, MARGIN + colW, startY + h)
        c.drawRoundRect(lRect, 5.5f, 5.5f, fillPaint(bgColor))
        c.drawRoundRect(lRect, 5.5f, 5.5f, strokePaint(CARD_BORDER, 0.75f))
        c.drawRect(MARGIN, startY + 2f, MARGIN + 3f, startY + h - 2f, fillPaint(leftAccent))
        c.save()
        c.translate(MARGIN + pad + 3f, startY + pad)
        lt.draw(c)
        c.translate(0f, lt.height + 2.5f)
        lb.draw(c)
        c.restore()

        val rx = MARGIN + colW + gap
        val rRect = RectF(rx, startY, rx + colW, startY + h)
        c.drawRoundRect(rRect, 5.5f, 5.5f, fillPaint(bgColor))
        c.drawRoundRect(rRect, 5.5f, 5.5f, strokePaint(CARD_BORDER, 0.75f))
        c.drawRect(rx, startY + 2f, rx + 3f, startY + h - 2f, fillPaint(rightAccent))
        c.save()
        c.translate(rx + pad + 3f, startY + pad)
        rt.draw(c)
        c.translate(0f, rt.height + 2.5f)
        rb.draw(c)
        c.restore()

        return startY + h
    }

    /**
     * Compact table with proportional column widths summing to ~1.0f.
     */
    fun drawTable(
        c: Canvas,
        startY: Float,
        headers: List<String>,
        rows: List<List<String>>,
        colFractions: List<Float>,
        headerBg: Int = DARK_NAVY,
        fontSize: Float = 7.4f,
        cellPadV: Float = 3.2f
    ): Float {
        val colWidths = colFractions.map { it * CONTENT_WIDTH }
        val hPad = 4.5f

        var y = startY
        // Header row
        val headerLayouts = headers.mapIndexed { idx, txt ->
            val w = (colWidths[idx] - hPad * 2).toInt().coerceAtLeast(10)
            StaticLayout.Builder.obtain(txt, 0, txt.length, textPaint(fontSize, Color.WHITE, bold = true), w)
                .setIncludePad(false).build()
        }
        val headerH = (headerLayouts.maxOfOrNull { it.height } ?: 10) + cellPadV * 2 + 1f
        c.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + headerH, fillPaint(headerBg))
        var cx = MARGIN
        headerLayouts.forEachIndexed { idx, layout ->
            c.save()
            c.translate(cx + hPad, y + cellPadV + 0.5f)
            layout.draw(c)
            c.restore()
            cx += colWidths[idx]
        }
        y += headerH

        // Data rows
        rows.forEachIndexed { rIdx, row ->
            val layouts = row.mapIndexed { idx, cell ->
                val w = (colWidths[idx] - hPad * 2).toInt().coerceAtLeast(10)
                val isFirst = idx == 0
                StaticLayout.Builder.obtain(
                    cell, 0, cell.length,
                    textPaint(fontSize, if (isFirst) DARK_NAVY else BODY, bold = isFirst),
                    w
                ).setLineSpacing(0.8f, 1.05f).setIncludePad(false).build()
            }
            val rowH = (layouts.maxOfOrNull { it.height } ?: 9) + cellPadV * 2
            val bg = if (rIdx % 2 == 0) Color.WHITE else LIGHT_BG
            c.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + rowH, fillPaint(bg))
            c.drawLine(MARGIN, y + rowH, PAGE_WIDTH - MARGIN, y + rowH, strokePaint(CARD_BORDER, 0.45f))
            var xCol = MARGIN
            layouts.forEachIndexed { idx, layout ->
                c.save()
                c.translate(xCol + hPad, y + cellPadV)
                layout.draw(c)
                c.restore()
                xCol += colWidths[idx]
            }
            y += rowH
        }
        c.drawRect(MARGIN, startY, PAGE_WIDTH - MARGIN, y, strokePaint(CARD_BORDER, 0.7f))
        return y
    }

    fun drawDiagramBox(
        c: Canvas,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        bgColor: Int,
        borderColor: Int,
        text: String,
        textColor: Int = DARK_NAVY
    ) {
        val rect = RectF(x, y, x + w, y + h)
        c.drawRoundRect(rect, 5f, 5f, fillPaint(bgColor))
        c.drawRoundRect(rect, 5f, 5f, strokePaint(borderColor, 1.1f))
        val tp = textPaint(7.0f, textColor, bold = true)
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, tp, (w - 8f).toInt().coerceAtLeast(10))
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setIncludePad(false)
            .build()
        val dy = ((h - layout.height) / 2f).coerceAtLeast(2f)
        c.save()
        c.translate(x + 4f, y + dy)
        layout.draw(c)
        c.restore()
    }

    fun drawArrow(c: Canvas, x1: Float, y1: Float, x2: Float, y2: Float, color: Int) {
        val p = strokePaint(color, 1.3f)
        c.drawLine(x1, y1, x2, y2, p)
        val angle = atan2((y2 - y1).toDouble(), (x2 - x1).toDouble())
        val len = 5.0
        val a1 = angle - 0.5
        val a2 = angle + 0.5
        c.drawLine(x2, y2, (x2 - len * cos(a1)).toFloat(), (y2 - len * sin(a1)).toFloat(), p)
        c.drawLine(x2, y2, (x2 - len * cos(a2)).toFloat(), (y2 - len * sin(a2)).toFloat(), p)
    }

    fun drawNodePill(c: Canvas, cx: Float, cy: Float, label: String, bg: Int, border: Int) {
        val w = 70f
        val h = 19f
        val rect = RectF(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f)
        c.drawRoundRect(rect, 9.5f, 9.5f, fillPaint(bg))
        c.drawRoundRect(rect, 9.5f, 9.5f, strokePaint(border, 1.25f))
        val tp = textPaint(7.1f, DARK_NAVY, bold = true)
        val textW = tp.measureText(label)
        c.drawText(label, cx - textW / 2f, cy + 2.5f, tp)
    }

    // -------------------------------------------------------------------------
    // Vector Diagrams (Figures 1–6)
    // -------------------------------------------------------------------------
    fun drawArchitectureDiagram(c: Canvas, startY: Float, isCs: Boolean): Float {
        val boxH = 122f
        val rect = RectF(MARGIN, startY, PAGE_WIDTH - MARGIN, startY + boxH)
        c.drawRoundRect(rect, 8f, 8f, fillPaint(LIGHT_BG))
        c.drawRoundRect(rect, 8f, 8f, strokePaint(CARD_BORDER, 1f))
        c.drawText(
            if (isCs) "Obr. 1: Datový tok měřicích enginů, analýzy hrozeb a šifrovaného úložiště"
            else "Fig. 1: Hardware Acquisition, 31-Check Security Engine & Persistence Pipeline",
            MARGIN + 10f, startY + 15f, textPaint(8.1f, SLATE, bold = true)
        )

        val colW = 148f
        val col1X = MARGIN + 12f
        val col2X = col1X + colW + 26f
        val col3X = col2X + colW + 26f
        val topY = startY + 25f

        drawDiagramBox(c, col1X, topY, colW, 25f, CYAN_BG, CYAN,
            if (isCs) "GNSS + Raw HAL + BT NMEA" else "GNSS + Raw HAL + BT NMEA")
        drawDiagramBox(c, col1X, topY + 30f, colW, 25f, EMERALD_BG, EMERALD,
            if (isCs) "Dual-SIM DSDS Telephony" else "Dual-SIM DSDS Telephony")
        drawDiagramBox(c, col1X, topY + 60f, colW, 25f, PURPLE_BG, PURPLE,
            if (isCs) "IMU, Gyro, Kroky, Tlak, NTP" else "IMU, Gyro, Steps, Baro, NTP")

        drawDiagramBox(c, col2X, topY + 12f, colW, 30f, AMBER_BG, AMBER,
            if (isCs) "Telemetrie & BTS ČR + MOCN\n50m grid • Auto-TA • Snapshots" else "Telemetry & BTS DB + MOCN\n50m Grid • Auto-TA • Snapshots")
        drawDiagramBox(c, col2X, topY + 48f, colW, 30f, CRIMSON_BG, CRIMSON,
            if (isCs) "SecurityAnalyzer (31 testů)\nProfily, Geohash & Risk Index" else "SecurityAnalyzer (31 checks)\nProfiles, Geohash & Risk Index")

        drawDiagramBox(c, col3X, topY + 12f, colW, 30f, Color.parseColor("#E2E8F0"), DARK_NAVY,
            if (isCs) "Compose M3 (7 záložek)\nOSM / Offline • Widget / Tile" else "Compose M3 (7 Tabs)\nOSM / Offline • Widget / Tile")
        drawDiagramBox(c, col3X, topY + 48f, colW, 30f, EMERALD_BG, EMERALD,
            if (isCs) "Room v9 (+SQLCipher) & Export\nCSV, KML, GPX, GeoJSON, RINEX" else "Room v9 (+SQLCipher) & Exports\nCSV, KML, GPX, GeoJSON, RINEX")

        drawArrow(c, col1X + colW, topY + 12f, col2X, topY + 25f, CYAN)
        drawArrow(c, col1X + colW, topY + 42f, col2X, topY + 33f, EMERALD)
        drawArrow(c, col1X + colW, topY + 72f, col2X, topY + 63f, PURPLE)
        drawArrow(c, col2X + colW, topY + 27f, col3X, topY + 27f, AMBER)
        drawArrow(c, col2X + colW, topY + 63f, col3X, topY + 63f, CRIMSON)
        return startY + boxH
    }

    fun drawBtsTaGeometryDiagram(c: Canvas, startY: Float, isCs: Boolean): Float {
        val h = 114f
        val rect = RectF(MARGIN, startY, PAGE_WIDTH - MARGIN, startY + h)
        c.drawRoundRect(rect, 8f, 8f, fillPaint(LIGHT_BG))
        c.drawRoundRect(rect, 8f, 8f, strokePaint(CARD_BORDER, 1f))
        c.drawText(
            if (isCs) "Obr. 2: Geometrie BTS sektoru, okružnice Timing Advance (ΔTA) a výpočet FSPL"
            else "Fig. 2: BTS Sector Azimuth, Timing Advance Ring (ΔTA) & Free-Space Loss Geometry",
            MARGIN + 10f, startY + 14f, textPaint(8.1f, SLATE, bold = true)
        )

        val towerX = MARGIN + 76f
        val towerY = startY + 62f
        val ueX = MARGIN + 278f
        val ueY = startY + 60f

        c.save()
        c.clipRect(RectF(MARGIN + 1f, startY + 20f, PAGE_WIDTH - MARGIN - 1f, startY + h - 1f))

        val sectorR = 178f
        val sectorArc = RectF(towerX - sectorR, towerY - sectorR, towerX + sectorR, towerY + sectorR)
        val sectorPath = Path().apply {
            moveTo(towerX, towerY)
            arcTo(sectorArc, -14f, 28f, false)
            close()
        }
        c.drawPath(sectorPath, fillPaint(EMERALD.withAlpha(24)))
        c.drawPath(sectorPath, strokePaint(EMERALD.withAlpha(110), 1.0f))

        val taCircle = strokePaint(CYAN.withAlpha(140), 1.4f).apply {
            pathEffect = DashPathEffect(floatArrayOf(5f, 4f), 0f)
        }
        c.drawCircle(towerX, towerY, 35f, taCircle)

        c.drawLine(towerX, towerY - 13f, towerX - 8f, towerY + 11f, strokePaint(CRIMSON, 2f))
        c.drawLine(towerX, towerY - 13f, towerX + 8f, towerY + 11f, strokePaint(CRIMSON, 2f))
        c.drawLine(towerX - 5f, towerY + 4f, towerX + 5f, towerY + 4f, strokePaint(CRIMSON, 1.5f))
        c.drawCircle(towerX, towerY - 15f, 3.8f, fillPaint(CRIMSON))
        c.drawText("BTS (RÚIAN/OSM)", towerX - 34f, towerY + 46f, textPaint(7.0f, DARK_NAVY, bold = true))

        c.drawLine(towerX + 6f, towerY - 12f, ueX - 8f, ueY - 2f, strokePaint(EMERALD, 1.8f))
        LatexMathRenderer.drawEquationRow(
            c,
            if (isCs) "d_{\\mathrm{BTS}}\\;(\\mathrm{Haversine})\\;\\bullet\\;\\mathrm{Azimut}"
            else "d_{\\mathrm{BTS}}\\;(\\mathrm{Haversine})\\;\\bullet\\;\\mathrm{Azimuth}",
            MARGIN + 124f, MARGIN + 320f, startY + 25f, null, null, 7.3f, EMERALD, MUTED
        )

        c.drawCircle(ueX, ueY, 5.8f, fillPaint(CYAN))
        c.drawText(if (isCs) "UE (Telefon)" else "UE (Phone)", ueX - 24f, ueY + 16f, textPaint(7.1f, DARK_NAVY, bold = true))

        val rx = MARGIN + 340f
        val boxRect = RectF(rx, startY + 24f, rx + 175f, startY + 102f)
        c.drawRoundRect(boxRect, 5f, 5f, fillPaint(Color.WHITE))
        c.drawRoundRect(boxRect, 5f, 5f, strokePaint(AMBER, 1.1f))
        LatexMathRenderer.drawEquationRow(
            c,
            if (isCs) "\\Delta d_{\\mathrm{TA}} = 78.12\\;\\mathrm{m}\\;(1\\times)\\;/\\;156.24\\;\\mathrm{m}\\;(2\\times)"
            else "\\Delta d_{\\mathrm{TA}} = 78.12\\;\\mathrm{m}\\;(1\\times)\\;/\\;156.24\\;\\mathrm{m}\\;(2\\times)",
            rx + 7f, rx + 169f, startY + 30f, null, null, 7.2f, DARK_NAVY, MUTED
        )
        LatexMathRenderer.drawEquationRow(
            c,
            "\\Delta\\mathrm{TA} = d_{\\mathrm{TA}} - d_{\\mathrm{BTS}}",
            rx + 7f, rx + 169f, startY + 46f, null, null, 7.4f, AMBER, MUTED
        )
        c.drawText(
            if (isCs) "Přesný pin: > 1,5 / 3,5 km" else "Exact pin: > 1.5 / 3.5 km",
            rx + 8f, startY + 74f, textPaint(6.9f, DARK_NAVY, bold = true)
        )
        c.drawText(
            if (isCs) "Hrubý centroid: > 4,5 km" else "Coarse centroid: > 4.5 km",
            rx + 8f, startY + 89f, textPaint(6.9f, MUTED)
        )
        c.restore()
        return startY + h
    }

    fun drawSkyPlotAndCn0Diagram(c: Canvas, startY: Float, isCs: Boolean): Float {
        val h = 148f
        val rect = RectF(MARGIN, startY, PAGE_WIDTH - MARGIN, startY + h)
        c.drawRoundRect(rect, 8f, 8f, fillPaint(LIGHT_BG))
        c.drawRoundRect(rect, 8f, 8f, strokePaint(CARD_BORDER, 1f))
        c.drawText(
            if (isCs) "Obr. 3: Princip polárního SkyPlotu (vlevo) a profilu C/N0 podle elevace družice (vpravo)"
            else "Fig. 3: Polar SkyPlot Projection (Left) & Authentic C/N0 Elevation Curve (Right)",
            MARGIN + 10f, startY + 14f, textPaint(8.1f, SLATE, bold = true)
        )

        val cx = MARGIN + 88f
        val cy = startY + 84f
        val r = 52f
        c.drawCircle(cx, cy, r, fillPaint(Color.WHITE))
        c.drawCircle(cx, cy, r, strokePaint(SLATE, 1.2f))
        c.drawCircle(cx, cy, r * 2f / 3f, strokePaint(CARD_BORDER, 0.8f))
        c.drawCircle(cx, cy, r / 3f, strokePaint(CARD_BORDER, 0.8f))
        c.drawLine(cx - r, cy, cx + r, cy, strokePaint(CARD_BORDER, 0.7f))
        c.drawLine(cx, cy - r, cx, cy + r, strokePaint(CARD_BORDER, 0.7f))
        c.drawText("N", cx - 3f, cy - r - 4f, textPaint(7.2f, DARK_NAVY, bold = true))
        c.drawText("E", cx + r + 3f, cy + 3f, textPaint(7.2f, MUTED))

        val sats = listOf(
            Triple(0.28f, 35f, CYAN to true),
            Triple(0.55f, 125f, EMERALD to true),
            Triple(0.45f, 215f, CYAN to true),
            Triple(0.75f, 305f, AMBER to true),
            Triple(0.84f, 68f, CRIMSON to false)
        )
        for ((distFrac, azDeg, style) in sats) {
            val rad = Math.toRadians(azDeg.toDouble())
            val sx = cx + (r * distFrac * sin(rad)).toFloat()
            val sy = cy - (r * distFrac * cos(rad)).toFloat()
            if (style.second && distFrac < 0.6f) {
                c.drawCircle(sx, sy, 6.2f, strokePaint(EMERALD, 1.3f))
            }
            if (style.second) {
                c.drawCircle(sx, sy, 4f, fillPaint(style.first))
            } else {
                c.drawCircle(sx, sy, 4f, strokePaint(style.first, 1.4f))
            }
        }
        c.drawText(
            if (isCs) "● Ve fixu  ○ Mimo  ◎ L1+L5" else "● Used  ○ Visible  ◎ L1+L5",
            MARGIN + 22f, startY + 143f, textPaint(6.8f, MUTED)
        )

        val gx = MARGIN + 204f
        val gy = startY + 28f
        val gw = 304f
        val gh = 92f
        c.drawRect(gx, gy, gx + gw, gy + gh, fillPaint(Color.WHITE))
        c.drawRect(gx, gy, gx + gw, gy + gh, strokePaint(CARD_BORDER, 0.9f))
        val bars = listOf(
            Triple("G05 L1+L5", 45f, EMERALD),
            Triple("E12 E1+E5a", 43f, EMERALD),
            Triple("G19 L1", 38f, CYAN),
            Triple("R08 G1", 31f, Color.parseColor("#3B82F6")),
            Triple("C27 B1", 23f, AMBER)
        )
        val barH = 12f
        bars.forEachIndexed { idx, (lbl, cn0, col) ->
            val by = gy + 10f + idx * 16f
            c.drawText(lbl, gx + 6f, by + 9.5f, textPaint(6.9f, DARK_NAVY, bold = true))
            val bw = ((cn0 / 50f) * 182f).coerceAtLeast(8f)
            c.drawRoundRect(RectF(gx + 70f, by + 1f, gx + 70f + bw, by + barH), 3f, 3f, fillPaint(col))
            c.drawText("${cn0.toInt()} dB-Hz", gx + 76f + bw, by + 9.5f, textPaint(6.9f, SLATE))
        }
        c.drawText(
            if (isCs) "Zenit > 35 dB-Hz, nízká elevace < 28 dB-Hz" else "Zenith > 35 dB-Hz vs low-elevation < 28 dB-Hz",
            gx + 6f, startY + 139f, textPaint(7.1f, MUTED)
        )
        return startY + h
    }

    fun drawSpoofingCn0DopplerChart(c: Canvas, startY: Float, isCs: Boolean): Float {
        val h = 114f
        val rect = RectF(MARGIN, startY, PAGE_WIDTH - MARGIN, startY + h)
        c.drawRoundRect(rect, 8f, 8f, fillPaint(LIGHT_BG))
        c.drawRoundRect(rect, 8f, 8f, strokePaint(CARD_BORDER, 1f))
        c.drawText(
            if (isCs) "Obr. 4: Podpis autentického nebe (zelená) vs. pozemního SDR spooferu (červená)"
            else "Fig. 4: Authentic Multi-Constellation Sky (Green) vs. Ground SDR Spoofer (Red)",
            MARGIN + 10f, startY + 14f, textPaint(8.1f, SLATE, bold = true)
        )

        val gx = MARGIN + 20f
        val gy = startY + 26f
        val gw = 228f
        val gh = 72f
        c.drawRect(gx, gy, gx + gw, gy + gh, fillPaint(Color.WHITE))
        c.drawRect(gx, gy, gx + gw, gy + gh, strokePaint(CARD_BORDER, 0.8f))
        val pAuth = Path().apply {
            moveTo(gx + 10f, gy + 58f)
            lineTo(gx + 65f, gy + 44f)
            lineTo(gx + 135f, gy + 26f)
            lineTo(gx + 215f, gy + 14f)
        }
        c.drawPath(pAuth, strokePaint(EMERALD, 2.0f))
        val pSpoof = Path().apply {
            moveTo(gx + 10f, gy + 12f)
            lineTo(gx + 110f, gy + 15f)
            lineTo(gx + 215f, gy + 18f)
        }
        c.drawPath(pSpoof, strokePaint(CRIMSON, 2.0f))
        c.drawText("10°            Elevace družice            85°", gx + 20f, gy + gh + 10f, textPaint(6.7f, MUTED))
        c.drawText(if (isCs) "Spoofer: σ < 2,3 dB-Hz" else "Spoofer: σ < 2.3 dB-Hz", gx + 75f, gy + 10f, textPaint(6.7f, CRIMSON, bold = true))
        c.drawText(if (isCs) "Reálné nebe" else "Authentic", gx + 145f, gy + 48f, textPaint(6.7f, EMERALD, bold = true))

        val dx = MARGIN + 275f
        val dw = 236f
        c.drawRect(dx, gy, dx + dw, gy + gh, fillPaint(Color.WHITE))
        c.drawRect(dx, gy, dx + dw, gy + gh, strokePaint(CARD_BORDER, 0.8f))
        val midY = gy + gh / 2f
        c.drawLine(dx + 10f, midY, dx + dw - 10f, midY, strokePaint(CARD_BORDER, 0.9f))
        val offsets = listOf(-26f, -14f, 8f, 24f, -20f, 19f)
        offsets.forEachIndexed { i, off ->
            val bx = dx + 22f + i * 33f
            val top = if (off < 0) midY + off else midY
            val bot = if (off < 0) midY else midY + off
            c.drawRect(bx, top, bx + 11f, bot, fillPaint(CYAN))
            c.drawRect(bx + 13f, midY - 2f, bx + 22f, midY + 2f, fillPaint(CRIMSON))
        }
        c.drawText(
            if (isCs) "Modrá: reálný Doppler (σ=150–650 m/s)  |  Červená: spoofer"
            else "Blue: real Doppler (σ=150–650 m/s)  |  Red: flat spoofer",
            dx + 4f, gy + gh + 10f, textPaint(6.6f, MUTED)
        )
        return startY + h
    }

    fun drawClockVerificationDiagram(c: Canvas, startY: Float, isCs: Boolean): Float {
        val h = 112f
        val rect = RectF(MARGIN, startY, PAGE_WIDTH - MARGIN, startY + h)
        c.drawRoundRect(rect, 8f, 8f, fillPaint(LIGHT_BG))
        c.drawRoundRect(rect, 8f, 8f, strokePaint(CARD_BORDER, 1f))
        c.drawText(
            if (isCs) "Obr. 5: Trojúhelník časové kontroly (GNSS vs. OS/NITZ vs. SNTP UDP:123)"
            else "Fig. 5: Three-Clock UTC Consistency Triangle (GNSS vs. OS/NITZ vs. SNTP UDP:123)",
            MARGIN + 10f, startY + 14f, textPaint(8.1f, SLATE, bold = true)
        )

        val topX = MARGIN + 150f
        val topY = startY + 34f
        val leftX = MARGIN + 64f
        val rightX = MARGIN + 236f
        val botY = startY + 86f

        c.drawLine(topX, topY + 9f, leftX + 20f, botY - 9f, strokePaint(CYAN, 1.5f))
        c.drawLine(topX, topY + 9f, rightX - 20f, botY - 9f, strokePaint(CRIMSON, 1.5f))
        c.drawLine(leftX + 35f, botY, rightX - 35f, botY, strokePaint(AMBER, 1.5f))

        drawNodePill(c, topX, topY, "NTP UTC", EMERALD_BG, EMERALD)
        drawNodePill(c, leftX, botY, "OS / NITZ", AMBER_BG, AMBER)
        drawNodePill(c, rightX, botY, "GNSS UTC", CYAN_BG, CYAN)

        c.drawText("Δ ≤ 3.5 s", MARGIN + 60f, startY + 58f, textPaint(7.0f, SLATE, bold = true))
        c.drawText("Δ ≤ 2.0 s", MARGIN + 202f, startY + 58f, textPaint(7.0f, CRIMSON, bold = true))
        c.drawText("Δ ≤ 2.5 s", MARGIN + 132f, startY + 104f, textPaint(7.0f, AMBER, bold = true))

        val rx = MARGIN + 292f
        drawDiagramBox(
            c, rx, startY + 23f, 224f, 81f, Color.WHITE, DARK_NAVY,
            if (isCs) {
                "Interpretace rozdílu hodin:\n• GNSS ≠ NTP & OS ≈ NTP → Spoofer / Replay\n• OS ≠ NTP & GNSS ≈ NTP → Falešný NITZ\n• Skoky GnssClock / |drift| > 50k ns/s → HW zásah"
            } else {
                "Clock Skew Forensics:\n• GNSS ≠ NTP & OS ≈ NTP → GNSS Replay\n• OS ≠ NTP & GNSS ≈ NTP → Rogue NITZ\n• GnssClock jumps / |drift| > 50k ns/s → Tamper"
            }
        )
        return startY + h
    }

    fun drawTaVsRsrpChart(c: Canvas, startY: Float, isCs: Boolean): Float {
        val h = 114f
        val rect = RectF(MARGIN, startY, PAGE_WIDTH - MARGIN, startY + h)
        c.drawRoundRect(rect, 8f, 8f, fillPaint(LIGHT_BG))
        c.drawRoundRect(rect, 8f, 8f, strokePaint(CARD_BORDER, 1f))
        c.drawText(
            if (isCs) "Obr. 6: Fyzikální koridor RSRP vs. Timing Advance (Empirický model & FSPL strop)"
            else "Fig. 6: RSRP vs. Timing Advance Physical Corridor (Empirical Macro & FSPL Ceiling)",
            MARGIN + 10f, startY + 14f, textPaint(8.1f, SLATE, bold = true)
        )

        val gx = MARGIN + 24f
        val gy = startY + 24f
        val gw = 266f
        val gh = 72f
        c.drawRect(gx, gy, gx + gw, gy + gh, fillPaint(Color.WHITE))
        c.drawRect(gx, gy, gx + gw, gy + gh, strokePaint(CARD_BORDER, 0.8f))

        val warnPoly = Path().apply {
            moveTo(gx, gy)
            lineTo(gx + gw, gy)
            lineTo(gx + gw, gy + 26f)
            lineTo(gx, gy + 8f)
            close()
        }
        c.drawPath(warnPoly, fillPaint(CRIMSON_BG.withAlpha(185)))

        val fsplLine = Path().apply {
            moveTo(gx + 5f, gy + 8f)
            lineTo(gx + 80f, gy + 16f)
            lineTo(gx + 170f, gy + 22f)
            lineTo(gx + gw - 4f, gy + 27f)
        }
        c.drawPath(fsplLine, strokePaint(CRIMSON, 1.5f))

        val okLine = Path().apply {
            moveTo(gx + 5f, gy + 20f)
            lineTo(gx + 70f, gy + 36f)
            lineTo(gx + 165f, gy + 50f)
            lineTo(gx + gw - 4f, gy + 61f)
        }
        c.drawPath(okLine, strokePaint(EMERALD, 2.0f))

        c.drawCircle(gx + 188f, gy + 11f, 4.5f, fillPaint(CRIMSON))
        c.drawText(if (isCs) "Spoof / Stingray" else "Spoof / Rogue", gx + 195f, gy + 14f, textPaint(6.8f, CRIMSON, bold = true))
        c.drawCircle(gx + 115f, gy + 43f, 4f, fillPaint(EMERALD))
        c.drawText("Real BTS", gx + 122f, gy + 36f, textPaint(6.8f, EMERALD, bold = true))
        c.drawText(
            if (isCs) "TA=0 (78 m)              Vzdálenost TA              TA=40 (~3,1 km)"
            else "TA=0 (78 m)               TA Distance                TA=40 (~3.1 km)",
            gx + 8f, gy + gh + 10f, textPaint(6.6f, MUTED)
        )

        val bx = MARGIN + 306f
        val bw = 208f
        val boxRect = RectF(bx, gy + 1f, bx + bw, gy + 71f)
        c.drawRoundRect(boxRect, 5f, 5f, fillPaint(Color.WHITE))
        c.drawRoundRect(boxRect, 5f, 5f, strokePaint(DARK_NAVY, 1.0f))
        LatexMathRenderer.drawEquationRow(
            c, "\\mathrm{RSRP}_{\\max} = 40\\;\\mathrm{dBm} - \\mathrm{FSPL}(f, d_{\\min})",
            bx + 7f, bx + bw - 6f, gy + 7f, null, null, 7.2f, CRIMSON, MUTED
        )
        LatexMathRenderer.drawEquationRow(
            c, "\\mathrm{FSPL} = 32.45 + 20\\,\\log_{10}(f) + 20\\,\\log_{10}(d)",
            bx + 7f, bx + bw - 6f, gy + 24f, null, null, 7.1f, DARK_NAVY, MUTED
        )
        LatexMathRenderer.drawEquationRow(
            c, "\\mathrm{RSRP}_{\\mathrm{emp}} = -72 - 34\\,\\log_{10}\\!\\left(\\frac{d}{150}\\right) - \\cdots",
            bx + 7f, bx + bw - 6f, gy + 41f, null, null, 6.9f, EMERALD, MUTED
        )
        c.drawText(
            if (isCs) "Překročení stropu po ≥ 5 s → CRITICAL" else "Sustained ceiling breach ≥ 5s → CRITICAL",
            bx + 7f, gy + 66f, textPaint(6.6f, CRIMSON, bold = true)
        )
        return startY + h
    }
}
