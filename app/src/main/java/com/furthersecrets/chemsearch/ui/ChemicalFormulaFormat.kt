package com.furthersecrets.chemsearch.ui

/**
 * Charge-aware chemical text formatting, shared by every place that renders a
 * formula: the balance result chips, the example rows, the compound header, and
 * the input fields (through a [androidx.compose.ui.text.input.VisualTransformation]).
 *
 * The reason this file exists: a formula carries two different kinds of number.
 * `H2O` and `Fe(OH)3` use *subscript* atom counts, while `Fe3+`, `OH-` and
 * `SO4^2-` use *superscript* charges. A plain "subscript every digit" rule
 * renders `Fe3+` as Fe₃+ and leaves the sign on the baseline, which is wrong.
 *
 * Rules, applied to each whitespace-separated token:
 *  - a leading coefficient (`3OH-`, `2H2`) stays on the baseline;
 *  - digits after an element symbol, a `)` or a `]` become subscripts;
 *  - a trailing charge becomes a superscript. Four shapes are recognised:
 *      `Fe3+` / `O2-`          digits then sign, when the head is a single element
 *      `SO4^2-` / `[Fe(CN)6]^3-` caret form, unambiguous for multi-digit charges
 *      `Fe+3` / `Fe-2`         sign then digits
 *      `OH-` / `Cl+`           sign only
 *  - a trailing state label (`(aq)`, `(s)`, `(l)`, `(g)`) is left untouched.
 *
 * The formatter returns an explicit offset mapping because the caret in the
 * `^2-` form is dropped from the display, so the transformed text can be
 * shorter than the source. Everything else is a 1:1 character substitution,
 * which keeps the cursor stable while typing.
 */

/** Marker for a source character that is not rendered (the `^` of `SO4^2-`). */
internal const val ChemicalDroppedChar: Char = '\u0000'

internal data class ChemicalFormattedText(
    val text: String,
    /** Source offset to display offset; non-decreasing, last entry = [text].length. */
    val originalToTransformed: IntArray,
    /** Display offset back to the source offset that starts it. */
    val transformedToOriginal: IntArray
)

internal object ChemicalFormulaFormat {

    private val subscriptDigits = mapOf(
        '0' to '₀', '1' to '₁', '2' to '₂', '3' to '₃', '4' to '₄',
        '5' to '₅', '6' to '₆', '7' to '₇', '8' to '₈', '9' to '₉'
    )

    private val superscriptChars = mapOf(
        '0' to '⁰', '1' to '¹', '2' to '²', '3' to '³', '4' to '⁴',
        '5' to '⁵', '6' to '⁶', '7' to '⁷', '8' to '⁸', '9' to '⁹',
        '+' to '⁺', '-' to '⁻'
    )

    private val stateSuffix = Regex("""\((?:aq|s|l|g)\)$""", RegexOption.IGNORE_CASE)
    private val caretCharge = Regex("""\^(\d*[+-]+|[+-]+\d*)$""")
    private val signThenDigits = Regex("""[+-]\d+$""")
    private val digitsThenSign = Regex("""\d+[+-]+$""")
    private val signOnly = Regex("""[+-]+$""")

    /** Head that can carry a bare `3+` charge: optional coefficient + one element. */
    private val singleElementHead = Regex("""\d*[A-Z][a-z]?$""")

    /** True when the token ends with a charge, in any of the supported shapes. */
    fun hasTrailingCharge(token: String): Boolean {
        val body = token.trim().removeSuffixState()
        if (body.isEmpty()) return false
        return caretCharge.containsMatchIn(body) ||
            signThenDigits.containsMatchIn(body) ||
            digitsThenSign.containsMatchIn(body) ||
            signOnly.containsMatchIn(body)
    }

    /** Formula or equation rendered for reading; the `^` marker is removed. */
    fun display(raw: String): String = format(raw).text

    fun format(raw: String): ChemicalFormattedText {
        val mapped = CharArray(raw.length) { ChemicalDroppedChar }
        var index = 0
        while (index < raw.length) {
            if (raw[index].isWhitespace()) {
                mapped[index] = raw[index]
                index++
                continue
            }
            val start = index
            while (index < raw.length && !raw[index].isWhitespace()) index++
            val token = raw.substring(start, index)
            val tokenChars = formatToken(token)
            for (offset in token.indices) {
                mapped[start + offset] = tokenChars[offset]
            }
        }

        val text = StringBuilder(raw.length)
        val originalToTransformed = IntArray(raw.length + 1)
        for (source in raw.indices) {
            originalToTransformed[source] = text.length
            if (mapped[source] != ChemicalDroppedChar) text.append(mapped[source])
        }
        originalToTransformed[raw.length] = text.length

        val transformedToOriginal = IntArray(text.length + 1) { -1 }
        for (source in 0..raw.length) {
            val target = originalToTransformed[source]
            if (transformedToOriginal[target] == -1) transformedToOriginal[target] = source
        }
        for (target in text.length downTo 1) {
            if (transformedToOriginal[target] == -1) transformedToOriginal[target] = transformedToOriginal[target - 1]
        }
        if (transformedToOriginal[0] == -1) transformedToOriginal[0] = 0

        return ChemicalFormattedText(text.toString(), originalToTransformed, transformedToOriginal)
    }

    /** Display characters for one whitespace-free token; length is preserved. */
    private fun formatToken(token: String): CharArray {
        val out = CharArray(token.length)
        for (i in token.indices) out[i] = token[i]

        // Operators, brackets and separators carry no formula semantics.
        if (token.none { it.isLetterOrDigit() }) return out

        val stateStart = stateSuffix.find(token)?.range?.first ?: token.length
        if (stateStart == 0) return out

        val body = token.substring(0, stateStart)
        val charge = splitCharge(body)

        // Atom counts: digits that follow a letter, a closing bracket or another
        // counted digit. Leading coefficients never qualify.
        for (i in body.indices) {
            val char = body[i]
            if (!char.isDigit()) continue
            var previous = i - 1
            while (previous >= 0 && body[previous].isDigit()) previous--
            val counted = previous >= 0 &&
                (body[previous].isLetter() || body[previous] == ')' || body[previous] == ']')
            if (counted) out[i] = subscriptDigits[char] ?: char
        }

        if (charge != null) {
            charge.text.forEachIndexed { offset, char ->
                out[charge.start + offset] = superscriptChars[char] ?: char
            }
            if (charge.caretIndex != null) out[charge.caretIndex] = ChemicalDroppedChar
        }
        return out
    }

    private data class Charge(
        val start: Int,
        val text: String,
        val caretIndex: Int? = null
    )

    /**
     * Locates the charge in a token body, returning it normalised as
     * digits-then-sign (`+3` is reported as `3+`) so `Fe+3` reads as Fe³⁺.
     */
    private fun splitCharge(body: String): Charge? {
        caretCharge.find(body)?.takeIf { it.range.last == body.lastIndex }?.let { match ->
            return Charge(match.range.first + 1, normalise(match.groupValues[1]), match.range.first)
        }
        signThenDigits.find(body)?.takeIf { it.range.last == body.lastIndex }?.let { match ->
            return Charge(match.range.first, normalise(match.value))
        }
        digitsThenSign.find(body)?.takeIf { it.range.last == body.lastIndex }?.let { match ->
            val head = body.substring(0, match.range.first)
            val headCarriesCharge = head.endsWith(")") || head.endsWith("]") || singleElementHead.matches(head)
            if (headCarriesCharge) return Charge(match.range.first, normalise(match.value))
        }
        signOnly.find(body)?.takeIf { it.range.last == body.lastIndex }?.let { match ->
            return Charge(match.range.first, match.value)
        }
        return null
    }

    private fun normalise(charge: String): String =
        if (charge.length > 1 && (charge.first() == '+' || charge.first() == '-') && charge.drop(1).all { it.isDigit() }) {
            charge.drop(1) + charge.first()
        } else {
            charge
        }

    private fun String.removeSuffixState(): String = stateSuffix.find(this)?.let { substring(0, it.range.first) } ?: this
}
