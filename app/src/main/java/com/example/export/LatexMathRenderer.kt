package com.example.export

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.text.TextPaint
import kotlin.math.max
import kotlin.math.min

/**
 * 2D LaTeX-syntax mathematical typesetting engine for Android [Canvas].
 * Renders stacked fractions (`\frac`), square roots (`\sqrt`), subscripts/superscripts (`_`, `^`),
 * auto-sizing delimiters (`\left( ... \right)`), row matrices (`\begin{bmatrix}`), accents (`\dot`,
 * `\overline`), Greek letters, and Serif Italic variables alongside Roman units/operators.
 */
internal object LatexMathRenderer {

    enum class FontRole {
        MATH_ITALIC,
        ROMAN,
        BOLD,
        BOLD_ITALIC
    }

    sealed class MathBox {
        abstract val width: Float
        abstract val ascent: Float
        abstract val descent: Float
        abstract fun draw(c: Canvas, x: Float, baselineY: Float, color: Int)
    }

    private fun serifPaint(size: Float, color: Int, role: FontRole): TextPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
            val style = when (role) {
                FontRole.MATH_ITALIC -> Typeface.ITALIC
                FontRole.ROMAN -> Typeface.NORMAL
                FontRole.BOLD -> Typeface.BOLD
                FontRole.BOLD_ITALIC -> Typeface.BOLD_ITALIC
            }
            typeface = Typeface.create(Typeface.SERIF, style)
        }

    private fun strokePaint(color: Int, width: Float): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = width
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        this.color = color
    }

    private fun fillPaint(color: Int): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        this.color = color
    }

    private class TextAtomBox(
        private val text: String,
        size: Float,
        role: FontRole,
        italicRightPad: Float = 0f
    ) : MathBox() {
        private val paint = serifPaint(size, 0, role)
        private val fm = paint.fontMetrics
        override val width: Float = paint.measureText(text) + italicRightPad
        override val ascent: Float = (-fm.ascent * 0.86f).coerceAtLeast(size * 0.56f)
        override val descent: Float = (fm.descent * 0.84f).coerceAtLeast(size * 0.14f)

        override fun draw(c: Canvas, x: Float, baselineY: Float, color: Int) {
            paint.color = color
            c.drawText(text, x, baselineY, paint)
        }
    }

    private class SpaceBox(override val width: Float) : MathBox() {
        override val ascent: Float = 0f
        override val descent: Float = 0f
        override fun draw(c: Canvas, x: Float, baselineY: Float, color: Int) = Unit
    }

    private class HListBox(private val items: List<MathBox>) : MathBox() {
        override val width: Float = items.sumOf { it.width.toDouble() }.toFloat()
        override val ascent: Float = items.maxOfOrNull { it.ascent } ?: 0f
        override val descent: Float = items.maxOfOrNull { it.descent } ?: 0f

        override fun draw(c: Canvas, x: Float, baselineY: Float, color: Int) {
            var cx = x
            for (item in items) {
                item.draw(c, cx, baselineY, color)
                cx += item.width
            }
        }
    }

    private class FracBox(
        private val num: MathBox,
        private val den: MathBox,
        baseSize: Float
    ) : MathBox() {
        private val axis = baseSize * 0.27f
        private val ruleThick = (baseSize * 0.062f).coerceAtLeast(0.55f)
        private val gap = (baseSize * 0.20f).coerceAtLeast(1.5f)
        private val hPad = baseSize * 0.22f

        override val width: Float = max(num.width, den.width) + hPad * 2f
        override val ascent: Float = axis + ruleThick * 0.5f + gap + num.descent + num.ascent
        override val descent: Float = (gap + ruleThick * 0.5f + den.ascent + den.descent) - axis

        override fun draw(c: Canvas, x: Float, baselineY: Float, color: Int) {
            val yBar = baselineY - axis
            val yNumBase = yBar - ruleThick * 0.5f - gap - num.descent
            val yDenBase = yBar + ruleThick * 0.5f + gap + den.ascent

            c.drawLine(
                x + 0.6f,
                yBar,
                x + width - 0.6f,
                yBar,
                strokePaint(color, ruleThick)
            )
            num.draw(c, x + (width - num.width) * 0.5f, yNumBase, color)
            den.draw(c, x + (width - den.width) * 0.5f, yDenBase, color)
        }
    }

    private class ScriptBox(
        private val base: MathBox,
        private val sub: MathBox?,
        private val sup: MathBox?,
        baseSize: Float
    ) : MathBox() {
        private val subShift: Float = if (sub != null) {
            max(baseSize * 0.24f, base.descent * 0.55f + sub.ascent * 0.78f)
        } else 0f
        private val supShift: Float = if (sup != null) {
            max(baseSize * 0.41f, base.ascent * 0.58f + sup.descent * 0.22f)
        } else 0f
        private val scriptGap = if (sub != null || sup != null) baseSize * 0.05f else 0f
        private val scriptWidth = max(sub?.width ?: 0f, sup?.width ?: 0f)

        override val width: Float = base.width + scriptGap + scriptWidth
        override val ascent: Float = max(base.ascent, if (sup != null) supShift + sup.ascent else 0f)
        override val descent: Float = max(base.descent, if (sub != null) subShift + sub.descent else 0f)

        override fun draw(c: Canvas, x: Float, baselineY: Float, color: Int) {
            base.draw(c, x, baselineY, color)
            val sx = x + base.width + scriptGap
            sup?.draw(c, sx, baselineY - supShift, color)
            sub?.draw(c, sx, baselineY + subShift, color)
        }
    }

    private class SqrtBox(
        private val inner: MathBox,
        private val baseSize: Float
    ) : MathBox() {
        private val padTop = (baseSize * 0.20f).coerceAtLeast(1.7f)
        private val hookW = (baseSize * 0.72f).coerceAtLeast(5.8f)
        private val tailPad = baseSize * 0.14f
        private val strokeW = (baseSize * 0.068f).coerceAtLeast(0.6f)

        override val width: Float = hookW + inner.width + tailPad
        override val ascent: Float = inner.ascent + padTop + strokeW
        override val descent: Float = max(inner.descent, baseSize * 0.16f)

        override fun draw(c: Canvas, x: Float, baselineY: Float, color: Int) {
            val yTop = baselineY - inner.ascent - padTop
            val yBot = baselineY + descent * 0.78f
            val yMid = baselineY - inner.ascent * 0.20f
            val p = Path().apply {
                moveTo(x + strokeW * 0.6f, yMid)
                lineTo(x + hookW * 0.30f, yMid - baseSize * 0.08f)
                lineTo(x + hookW * 0.54f, yBot)
                lineTo(x + hookW * 0.94f, yTop)
                lineTo(x + width - 0.4f, yTop)
            }
            c.drawPath(p, strokePaint(color, strokeW))
            inner.draw(c, x + hookW, baselineY, color)
        }
    }

    private class AccentBox(
        private val inner: MathBox,
        private val kind: String,
        private val baseSize: Float
    ) : MathBox() {
        private val extraAsc = baseSize * 0.24f
        override val width: Float = inner.width
        override val ascent: Float = inner.ascent + extraAsc
        override val descent: Float = inner.descent

        override fun draw(c: Canvas, x: Float, baselineY: Float, color: Int) {
            inner.draw(c, x, baselineY, color)
            val yTop = baselineY - inner.ascent - extraAsc * 0.38f
            when (kind) {
                "dot" -> {
                    c.drawCircle(x + inner.width * 0.56f, yTop, (baseSize * 0.085f).coerceAtLeast(0.8f), fillPaint(color))
                }
                "bar" -> {
                    val sw = (baseSize * 0.065f).coerceAtLeast(0.55f)
                    c.drawLine(x + 0.5f, yTop, x + inner.width - 0.5f, yTop, strokePaint(color, sw))
                }
            }
        }
    }

    private class DelimBox(
        private val leftSym: String,
        private val rightSym: String,
        private val inner: MathBox,
        private val baseSize: Float
    ) : MathBox() {
        private val vPad = baseSize * 0.11f
        private val totalH = inner.ascent + inner.descent + vPad * 2f
        private val useVector = totalH > baseSize * 1.38f || leftSym == "‖" || rightSym == "‖"

        private val leftFallback = if (!useVector && leftSym != ".") TextAtomBox(leftSym, baseSize, FontRole.ROMAN) else null
        private val rightFallback = if (!useVector && rightSym != ".") TextAtomBox(rightSym, baseSize, FontRole.ROMAN) else null

        private fun vectorDelimWidth(sym: String): Float = when (sym) {
            "." -> 0f
            "|" -> baseSize * 0.26f
            "‖" -> baseSize * 0.42f
            "{", "}" -> baseSize * 0.48f
            else -> (baseSize * 0.36f + totalH * 0.065f).coerceAtMost(baseSize * 0.62f)
        }

        private val lw = if (useVector) vectorDelimWidth(leftSym) else (leftFallback?.width ?: 0f)
        private val rw = if (useVector) vectorDelimWidth(rightSym) else (rightFallback?.width ?: 0f)
        private val innerGap = baseSize * 0.08f

        override val width: Float = lw + (if (lw > 0f) innerGap else 0f) + inner.width + (if (rw > 0f) innerGap else 0f) + rw
        override val ascent: Float = inner.ascent + vPad
        override val descent: Float = inner.descent + vPad

        override fun draw(c: Canvas, x: Float, baselineY: Float, color: Int) {
            val yTop = baselineY - ascent
            val yBot = baselineY + descent
            if (useVector) {
                drawVectorDelim(c, leftSym, isLeft = true, x, yTop, yBot, lw, color)
                inner.draw(c, x + lw + (if (lw > 0f) innerGap else 0f), baselineY, color)
                val rx = x + width - rw
                drawVectorDelim(c, rightSym, isLeft = false, rx, yTop, yBot, rw, color)
            } else {
                leftFallback?.draw(c, x, baselineY, color)
                inner.draw(c, x + lw + (if (lw > 0f) innerGap else 0f), baselineY, color)
                rightFallback?.draw(c, x + width - rw, baselineY, color)
            }
        }

        private fun drawVectorDelim(
            c: Canvas,
            sym: String,
            isLeft: Boolean,
            dx: Float,
            yTop: Float,
            yBot: Float,
            dw: Float,
            color: Int
        ) {
            if (sym == "." || dw <= 0f) return
            val sw = (baseSize * 0.072f).coerceAtLeast(0.68f)
            val paint = strokePaint(color, sw)
            val h = yBot - yTop
            val yMid = (yTop + yBot) * 0.5f
            when (sym) {
                "(", ")" -> {
                    val p = Path()
                    if (isLeft) {
                        val xOut = dx + dw * 0.88f
                        val xCtrl = dx + dw * 0.10f
                        p.moveTo(xOut, yTop + 0.5f)
                        p.cubicTo(xCtrl, yTop + h * 0.24f, xCtrl, yBot - h * 0.24f, xOut, yBot - 0.5f)
                    } else {
                        val xOut = dx + dw * 0.12f
                        val xCtrl = dx + dw * 0.90f
                        p.moveTo(xOut, yTop + 0.5f)
                        p.cubicTo(xCtrl, yTop + h * 0.24f, xCtrl, yBot - h * 0.24f, xOut, yBot - 0.5f)
                    }
                    c.drawPath(p, paint)
                }
                "[", "]" -> {
                    val p = Path()
                    val arm = dw * 0.55f
                    if (isLeft) {
                        val xBar = dx + dw * 0.34f
                        p.moveTo(xBar + arm, yTop + 0.5f)
                        p.lineTo(xBar, yTop + 0.5f)
                        p.lineTo(xBar, yBot - 0.5f)
                        p.lineTo(xBar + arm, yBot - 0.5f)
                    } else {
                        val xBar = dx + dw * 0.66f
                        p.moveTo(xBar - arm, yTop + 0.5f)
                        p.lineTo(xBar, yTop + 0.5f)
                        p.lineTo(xBar, yBot - 0.5f)
                        p.lineTo(xBar - arm, yBot - 0.5f)
                    }
                    c.drawPath(p, paint)
                }
                "|" -> {
                    val cx = dx + dw * 0.5f
                    c.drawLine(cx, yTop + 0.5f, cx, yBot - 0.5f, paint)
                }
                "‖" -> {
                    val x1 = dx + dw * 0.32f
                    val x2 = dx + dw * 0.68f
                    c.drawLine(x1, yTop + 0.5f, x1, yBot - 0.5f, paint)
                    c.drawLine(x2, yTop + 0.5f, x2, yBot - 0.5f, paint)
                }
                "{", "}" -> {
                    val p = Path()
                    val xMid = dx + dw * 0.5f
                    if (isLeft) {
                        val xRight = dx + dw * 0.88f
                        val xLeft = dx + dw * 0.12f
                        p.moveTo(xRight, yTop + 0.5f)
                        p.cubicTo(xMid, yTop + 0.5f, xMid, yMid - h * 0.08f, xLeft, yMid)
                        p.cubicTo(xMid, yMid + h * 0.08f, xMid, yBot - 0.5f, xRight, yBot - 0.5f)
                    } else {
                        val xLeft = dx + dw * 0.12f
                        val xRight = dx + dw * 0.88f
                        p.moveTo(xLeft, yTop + 0.5f)
                        p.cubicTo(xMid, yTop + 0.5f, xMid, yMid - h * 0.08f, xRight, yMid)
                        p.cubicTo(xMid, yMid + h * 0.08f, xMid, yBot - 0.5f, xLeft, yBot - 0.5f)
                    }
                    c.drawPath(p, paint)
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Recursive-Descent TeX Parser
    // -------------------------------------------------------------------------

    private class Parser(val src: String) {
        var pos = 0

        fun hasMore(): Boolean = pos < src.length
        fun skipSpaces() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }
        fun peek(): Char? = if (pos < src.length) src[pos] else null
        fun startsWith(prefix: String): Boolean = src.startsWith(prefix, pos)

        fun readCommandName(): String {
            pos++ // skip '\'
            if (pos >= src.length) return ""
            val first = src[pos]
            if (!first.isLetter()) {
                pos++
                return first.toString()
            }
            val start = pos
            while (pos < src.length && src[pos].isLetter()) pos++
            return src.substring(start, pos)
        }

        fun readGroupText(): String {
            skipSpaces()
            if (peek() != '{') {
                val c = peek() ?: return ""
                pos++
                return c.toString()
            }
            pos++ // skip '{'
            var depth = 1
            val sb = StringBuilder()
            while (pos < src.length && depth > 0) {
                val ch = src[pos++]
                when {
                    ch == '\\' && pos < src.length -> {
                        val next = src[pos]
                        when (next) {
                            '{', '}', '%', '$', '&', '_', '-' -> {
                                pos++
                                sb.append(next)
                            }
                            else -> {
                                if (src.startsWith("text{-}", pos)) {
                                    pos += 7
                                    sb.append('-')
                                } else {
                                    sb.append(ch)
                                }
                            }
                        }
                    }
                    ch == '{' -> {
                        depth++
                        sb.append(ch)
                    }
                    ch == '}' -> {
                        depth--
                        if (depth > 0) sb.append(ch)
                    }
                    else -> sb.append(ch)
                }
            }
            return sb.toString()
        }

        fun readDelimiter(): String {
            skipSpaces()
            if (pos >= src.length) return "."
            return if (src[pos] == '\\') {
                when (val cmd = readCommandName()) {
                    "{" -> "{"
                    "}" -> "}"
                    "|" -> "‖"
                    "langle" -> "("
                    "rangle" -> ")"
                    "lfloor" -> "⌊"
                    "rfloor" -> "⌋"
                    else -> cmd
                }
            } else {
                src[pos++].toString()
            }
        }
    }

    private val GREEK_LOWER = mapOf(
        "alpha" to "α", "beta" to "β", "gamma" to "γ", "delta" to "δ",
        "epsilon" to "ε", "zeta" to "ζ", "eta" to "η", "theta" to "θ",
        "lambda" to "λ", "mu" to "μ", "nu" to "ν", "xi" to "ξ",
        "pi" to "π", "rho" to "ρ", "sigma" to "σ", "tau" to "τ",
        "varphi" to "φ", "phi" to "φ", "psi" to "ψ", "omega" to "ω"
    )

    private val GREEK_UPPER = mapOf(
        "Gamma" to "Γ", "Delta" to "Δ", "Theta" to "Θ", "Lambda" to "Λ",
        "Sigma" to "Σ", "Phi" to "Φ", "Psi" to "Ψ", "Omega" to "Ω"
    )

    private val ROMAN_FUNCTIONS = setOf(
        "sin", "cos", "tan", "arctan2", "atan2", "log", "ln", "exp",
        "min", "max", "clamp", "median", "if", "mod", "bmod", "sgn"
    )

    private val REL_BIN_COMMANDS = mapOf(
        "cdot" to "·", "times" to "×", "pm" to "±", "mp" to "∓",
        "le" to "≤", "leq" to "≤", "ge" to "≥", "geq" to "≥",
        "neq" to "≠", "approx" to "≈", "equiv" to "≡",
        "in" to "∈", "notin" to "∉", "cup" to "∪", "cap" to "∩",
        "land" to "∧", "lor" to "∨", "Rightarrow" to "⇒",
        "leftrightarrow" to "↔", "to" to "→", "gg" to "≫", "ll" to "≪"
    )

    fun parse(latex: String, fontSize: Float): MathBox {
        val p = Parser(latex)
        return parseSeq(p, fontSize, stopOnBrace = false, stopOnRight = false, stopOnEnd = false, stopOnCellSep = false, FontRole.MATH_ITALIC)
    }

    private fun parseSeq(
        p: Parser,
        size: Float,
        stopOnBrace: Boolean,
        stopOnRight: Boolean,
        stopOnEnd: Boolean,
        stopOnCellSep: Boolean,
        defaultRole: FontRole
    ): MathBox {
        val items = mutableListOf<MathBox>()
        var expectUnary = true
        while (true) {
            p.skipSpaces()
            if (!p.hasMore()) break
            val ch = p.peek()!!
            if (stopOnBrace && ch == '}') {
                p.pos++
                break
            }
            if (!stopOnBrace && ch == '}') break
            if (stopOnRight && p.startsWith("\\right")) break
            if (stopOnEnd && p.startsWith("\\end")) break
            if (stopOnCellSep && (ch == '&' || p.startsWith("\\\\"))) break

            val (atom, nextUnary) = parseAtom(p, size, defaultRole, expectUnary) ?: break
            val scripted = parseScripts(p, atom, size)
            items.add(scripted)
            expectUnary = nextUnary
        }
        return when (items.size) {
            0 -> SpaceBox(0f)
            1 -> items[0]
            else -> HListBox(items)
        }
    }

    private fun parseGroupOrAtom(p: Parser, size: Float, defaultRole: FontRole): MathBox {
        p.skipSpaces()
        if (!p.hasMore()) return SpaceBox(0f)
        return if (p.peek() == '{') {
            p.pos++
            parseSeq(p, size, stopOnBrace = true, stopOnRight = false, stopOnEnd = false, stopOnCellSep = false, defaultRole = defaultRole)
        } else {
            val pair = parseAtom(p, size, defaultRole, expectUnary = true) ?: return SpaceBox(0f)
            pair.first
        }
    }

    private fun parseScripts(p: Parser, base: MathBox, size: Float): MathBox {
        var sub: MathBox? = null
        var sup: MathBox? = null
        while (true) {
            p.skipSpaces()
            val ch = p.peek() ?: break
            if (ch == '_' && sub == null) {
                p.pos++
                val sSize = (size * 0.68f).coerceAtLeast(4.8f)
                sub = parseGroupOrAtom(p, sSize, FontRole.MATH_ITALIC)
            } else if (ch == '^' && sup == null) {
                p.pos++
                val sSize = (size * 0.68f).coerceAtLeast(4.8f)
                sup = parseGroupOrAtom(p, sSize, FontRole.MATH_ITALIC)
            } else {
                break
            }
        }
        return if (sub != null || sup != null) ScriptBox(base, sub, sup, size) else base
    }

    private fun parseBMatrix(p: Parser, size: Float, defaultRole: FontRole): MathBox {
        val cells = mutableListOf<MathBox>()
        while (p.hasMore()) {
            val cell = parseSeq(
                p,
                size,
                stopOnBrace = false,
                stopOnRight = false,
                stopOnEnd = true,
                stopOnCellSep = true,
                defaultRole = defaultRole
            )
            cells.add(cell)
            p.skipSpaces()
            if (p.peek() == '&') {
                p.pos++
            } else if (p.startsWith("\\end")) {
                p.readCommandName() // "end"
                p.readGroupText()   // "bmatrix"
                break
            } else {
                break
            }
        }
        val rowItems = mutableListOf<MathBox>()
        cells.forEachIndexed { idx, cell ->
            if (idx > 0) rowItems.add(SpaceBox(size * 0.95f))
            rowItems.add(cell)
        }
        return DelimBox("[", "]", HListBox(rowItems), size)
    }

    private fun parseAtom(
        p: Parser,
        size: Float,
        defaultRole: FontRole,
        expectUnary: Boolean
    ): Pair<MathBox, Boolean>? {
        p.skipSpaces()
        val ch = p.peek() ?: return null
        return when (ch) {
            '}' -> null
            '{' -> {
                p.pos++
                val inner = parseSeq(p, size, stopOnBrace = true, stopOnRight = false, stopOnEnd = false, stopOnCellSep = false, defaultRole = defaultRole)
                inner to false
            }
            '\\' -> {
                val savedPos = p.pos
                val cmd = p.readCommandName()
                when (cmd) {
                    "right", "end" -> {
                        p.pos = savedPos
                        null
                    }
                    "left" -> {
                        val open = p.readDelimiter()
                        val inner = parseSeq(p, size, stopOnBrace = false, stopOnRight = true, stopOnEnd = false, stopOnCellSep = false, defaultRole = defaultRole)
                        if (p.startsWith("\\right")) p.readCommandName()
                        val close = p.readDelimiter()
                        DelimBox(open, close, inner, size) to false
                    }
                    "frac" -> {
                        val subSize = (size * 0.85f).coerceAtLeast(5.4f)
                        val num = parseGroupOrAtom(p, subSize, defaultRole)
                        val den = parseGroupOrAtom(p, subSize, defaultRole)
                        FracBox(num, den, size) to false
                    }
                    "sqrt" -> {
                        val inner = parseGroupOrAtom(p, size, defaultRole)
                        SqrtBox(inner, size) to false
                    }
                    "dot" -> {
                        val inner = parseGroupOrAtom(p, size, defaultRole)
                        AccentBox(inner, "dot", size) to false
                    }
                    "overline", "bar" -> {
                        val inner = parseGroupOrAtom(p, size, defaultRole)
                        AccentBox(inner, "bar", size) to false
                    }
                    "mathrm", "text", "mathsf", "operatorname" -> {
                        val txt = p.readGroupText()
                        TextAtomBox(txt, size, FontRole.ROMAN) to false
                    }
                    "mathbf" -> {
                        val txt = p.readGroupText()
                        TextAtomBox(txt, size, FontRole.BOLD) to false
                    }
                    "boldsymbol" -> {
                        val box = parseGroupOrAtom(p, size, FontRole.BOLD_ITALIC)
                        box to false
                    }
                    "mathcal" -> {
                        val txt = p.readGroupText()
                        TextAtomBox(txt, size, FontRole.BOLD_ITALIC, italicRightPad = size * 0.06f) to false
                    }
                    "mathbin" -> parseGroupOrAtom(p, size, FontRole.ROMAN) to true
                    "begin" -> {
                        val env = p.readGroupText()
                        if (env == "bmatrix") parseBMatrix(p, size, defaultRole) to false
                        else SpaceBox(0f) to false
                    }
                    "sum" -> HListBox(listOf(TextAtomBox("∑", size * 1.18f, FontRole.ROMAN), SpaceBox(size * 0.08f))) to true
                    "int" -> HListBox(listOf(TextAtomBox("∫", size * 1.22f, FontRole.ROMAN), SpaceBox(size * 0.08f))) to true
                    "oplus" -> TextAtomBox("⊕", size * 0.84f, FontRole.ROMAN) to false
                    "lfloor" -> TextAtomBox("⌊", size, FontRole.ROMAN) to true
                    "rfloor" -> TextAtomBox("⌋", size, FontRole.ROMAN) to false
                    "ldots" -> TextAtomBox("…", size, FontRole.ROMAN) to false
                    "cdots" -> TextAtomBox("⋯", size, FontRole.ROMAN) to false
                    "bullet" -> HListBox(listOf(SpaceBox(size * 0.14f), TextAtomBox("•", size, FontRole.ROMAN), SpaceBox(size * 0.14f))) to true
                    "," -> SpaceBox(size * 0.16f) to expectUnary
                    "!" -> SpaceBox(0f) to expectUnary
                    ";" -> SpaceBox(size * 0.25f) to expectUnary
                    "quad" -> SpaceBox(size * 0.85f) to true
                    "qquad" -> SpaceBox(size * 1.50f) to true
                    "{", "}", "%", "&", "$", "_" -> TextAtomBox(cmd, size, FontRole.ROMAN) to (cmd == "&")
                    in GREEK_LOWER -> TextAtomBox(
                        GREEK_LOWER.getValue(cmd),
                        size,
                        if (defaultRole == FontRole.BOLD_ITALIC) FontRole.BOLD_ITALIC else FontRole.MATH_ITALIC,
                        italicRightPad = size * 0.04f
                    ) to false
                    in GREEK_UPPER -> TextAtomBox(GREEK_UPPER.getValue(cmd), size, FontRole.ROMAN) to false
                    in ROMAN_FUNCTIONS -> {
                        if (cmd == "if" || cmd == "bmod") {
                            val label = if (cmd == "bmod") " mod " else "if"
                            HListBox(listOf(TextAtomBox(label, size, FontRole.ROMAN), SpaceBox(size * 0.12f))) to true
                        } else {
                            TextAtomBox(cmd, size, FontRole.ROMAN) to false
                        }
                    }
                    in REL_BIN_COMMANDS -> {
                        val sym = REL_BIN_COMMANDS.getValue(cmd)
                        val pad = if (cmd in setOf("cdot", "times", "pm", "mp")) size * 0.13f else size * 0.22f
                        HListBox(listOf(SpaceBox(pad), TextAtomBox(sym, size, FontRole.ROMAN), SpaceBox(pad))) to true
                    }
                    else -> TextAtomBox(cmd, size, FontRole.ROMAN) to false
                }
            }
            '|' -> {
                p.pos++
                HListBox(listOf(SpaceBox(size * 0.20f), TextAtomBox("|", size, FontRole.ROMAN), SpaceBox(size * 0.20f))) to true
            }
            '=', '+', '-', '<', '>' -> {
                p.pos++
                val sym = if (ch == '-') "−" else ch.toString()
                if (expectUnary && (ch == '-' || ch == '+')) {
                    TextAtomBox(sym, size, FontRole.ROMAN) to false
                } else {
                    val pad = if (ch == '=') size * 0.22f else size * 0.16f
                    HListBox(listOf(SpaceBox(pad), TextAtomBox(sym, size, FontRole.ROMAN), SpaceBox(pad))) to true
                }
            }
            ',' -> {
                p.pos++
                HListBox(listOf(TextAtomBox(",", size, FontRole.ROMAN), SpaceBox(size * 0.17f))) to true
            }
            '(', '[', '{' -> {
                p.pos++
                TextAtomBox(ch.toString(), size, FontRole.ROMAN) to true
            }
            ')', ']', '/', '.', ':', ';', '!', '?' -> {
                p.pos++
                TextAtomBox(ch.toString(), size, FontRole.ROMAN) to false
            }
            in '0'..'9' -> {
                val start = p.pos
                while (p.hasMore()) {
                    val d = p.src[p.pos]
                    if (d in '0'..'9' || (d == '.' && p.pos + 1 < p.src.length && p.src[p.pos + 1] in '0'..'9')) {
                        p.pos++
                    } else break
                }
                TextAtomBox(p.src.substring(start, p.pos), size, FontRole.ROMAN) to false
            }
            else -> {
                p.pos++
                val isVar = ch in 'a'..'z' || ch in 'A'..'Z'
                val role = if (isVar) defaultRole else FontRole.ROMAN
                val pad = if (role == FontRole.MATH_ITALIC || role == FontRole.BOLD_ITALIC) size * 0.045f else 0f
                TextAtomBox(ch.toString(), size, role, italicRightPad = pad) to false
            }
        }
    }

    /**
     * Measures and renders one equation row centered or left-aligned inside [availWidth],
     * automatically scaling down slightly only if an equation would otherwise overflow.
     */
    fun drawEquationRow(
        c: Canvas,
        latex: String,
        xLeft: Float,
        xRightLimit: Float,
        topY: Float,
        eqNum: String?,
        note: String?,
        fontSize: Float,
        mathColor: Int,
        mutedColor: Int,
        centerHorizontally: Boolean = false
    ): Float {
        val eqNumPaint = serifPaint(fontSize * 0.84f, mutedColor, FontRole.ROMAN)
        val eqTag = eqNum?.let { "($it)" }
        val tagW = eqTag?.let { eqNumPaint.measureText(it) + 8f } ?: 0f

        val notePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = (fontSize * 0.72f).coerceAtLeast(6.7f)
            color = mutedColor
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val noteW = note?.let { notePaint.measureText(it) + 12f } ?: 0f

        val box = parse(latex, fontSize)
        val maxMathW = (xRightLimit - xLeft - tagW).coerceAtLeast(60f)
        val fitsWithInlineNote = note != null && (box.width + noteW <= maxMathW)

        val availForMath = if (fitsWithInlineNote) maxMathW - noteW else maxMathW
        val scale = if (box.width > availForMath && box.width > 0f) min(1f, availForMath / box.width) else 1f

        val scaledAsc = box.ascent * scale
        val scaledDesc = box.descent * scale
        val scaledW = box.width * scale
        val baselineY = topY + scaledAsc

        val mathX = if (centerHorizontally && !fitsWithInlineNote) {
            xLeft + (availForMath - scaledW) * 0.5f
        } else {
            xLeft
        }

        c.save()
        c.translate(mathX, baselineY)
        c.scale(scale, scale)
        box.draw(c, 0f, 0f, mathColor)
        c.restore()

        val mathAxisY = baselineY - fontSize * 0.25f * scale

        if (fitsWithInlineNote && note != null) {
            val nx = xRightLimit - tagW - notePaint.measureText(note) - 4f
            c.drawText(note, max(mathX + scaledW + 10f, nx), baselineY, notePaint)
        }

        if (eqTag != null) {
            c.drawText(eqTag, xRightLimit - eqNumPaint.measureText(eqTag), mathAxisY + eqNumPaint.textSize * 0.34f, eqNumPaint)
        }

        var bottomY = topY + scaledAsc + scaledDesc
        if (note != null && !fitsWithInlineNote) {
            bottomY += 2.5f
            c.drawText(note, xLeft, bottomY + notePaint.textSize * 0.85f, notePaint)
            bottomY += notePaint.textSize * 1.15f
        }
        return bottomY
    }
}
