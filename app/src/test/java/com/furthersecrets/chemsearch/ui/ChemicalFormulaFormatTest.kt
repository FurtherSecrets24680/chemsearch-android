package com.furthersecrets.chemsearch.ui

import com.furthersecrets.chemsearch.data.formulaCharge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Rendering rules for chemical text: atom counts are subscripts, ionic charges
 * are superscripts, coefficients and state labels stay on the baseline.
 */
class ChemicalFormulaFormatTest {

    private fun display(raw: String) = ChemicalFormulaFormat.display(raw)

    @Test
    fun atomCountsBecomeSubscripts() {
        assertEquals("H₂O", display("H2O"))
        assertEquals("C₆H₁₂O₆", display("C6H12O6"))
        assertEquals("Fe₂O₃", display("Fe2O3"))
        assertEquals("Fe(OH)₃", display("Fe(OH)3"))
        assertEquals("Al₂(SO₄)₃", display("Al2(SO4)3"))
    }

    @Test
    fun monatomicIonChargesBecomeSuperscripts() {
        assertEquals("Fe³⁺", display("Fe3+"))
        assertEquals("Ca²⁺", display("Ca2+"))
        assertEquals("O²⁻", display("O2-"))
        assertEquals("Ag⁺", display("Ag+"))
        assertEquals("Cl⁻", display("Cl-"))
    }

    @Test
    fun polyatomicIonSignOnlyChargesStayOnTheLastElement() {
        assertEquals("OH⁻", display("OH-"))
        assertEquals("NO₃⁻", display("NO3-"))
        assertEquals("NH₄⁺", display("NH4+"))
        assertEquals("SO₄⁻", display("SO4-"))
    }

    @Test
    fun caretNotationSupportsMultiDigitCharges() {
        assertEquals("SO₄²⁻", display("SO4^2-"))
        assertEquals("[Fe(CN)₆]³⁻", display("[Fe(CN)6]^3-"))
        assertEquals("Fe³⁺", display("Fe^3+"))
        assertEquals("Fe²⁺", display("Fe^+2"))
        assertEquals("PO₄³⁻", display("PO4^3-"))
    }

    @Test
    fun coefficientsAndStateLabelsKeepTheirBaseline() {
        assertEquals("3OH⁻", display("3OH-"))
        assertEquals("2H₂ + O₂", display("2H2 + O2"))
        assertEquals("Fe(OH)₃(aq)", display("Fe(OH)3(aq)"))
        assertEquals("2Na⁺ + CO₃²⁻(aq)", display("2Na+ + CO3^2-(aq)"))
    }

    @Test
    fun wholeEquationsRenderTermsIndependently() {
        assertEquals("Fe³⁺ + 3OH⁻ ⟶ Fe(OH)₃", display("Fe3+ + 3OH- ⟶ Fe(OH)3"))
        assertEquals("Ag⁺ + Cl⁻ ⟶ AgCl", display("Ag+ + Cl- ⟶ AgCl"))
        assertEquals("2H₂ + O₂ ⟶ 2H₂O", display("2H2 + O2 ⟶ 2H2O"))
        assertEquals("Ca²⁺ + 2Cl⁻ ⟶ CaCl₂", display("Ca2+ + 2Cl- ⟶ CaCl2"))
    }

    @Test
    fun emptyAndOperatorOnlyInputIsUntouched() {
        assertEquals("", display(""))
        assertEquals("+", display("+"))
        assertEquals("⟶", display("⟶"))
        assertEquals("H₂O + ⟶", display("H2O + ⟶"))
        assertEquals("( ) ⟶", display("( ) ⟶"))
    }

    @Test
    fun offsetMappingIsIdentityWhenNothingIsDropped() {
        val formatted = ChemicalFormulaFormat.format("Fe3+ + OH-")
        assertEquals(formatted.text.length, formatted.originalToTransformed.last())
        for (source in "Fe3+ + OH-".indices) {
            assertEquals(source, formatted.originalToTransformed[source])
        }
    }

    @Test
    fun offsetMappingAccountsForTheDroppedCaret() {
        val raw = "SO4^2-"
        val formatted = ChemicalFormulaFormat.format(raw)
        assertEquals("SO₄²⁻", formatted.text)
        assertEquals(raw.length - 1, formatted.text.length)
        assertEquals(formatted.text.length, formatted.originalToTransformed.last())
        assertEquals(3, formatted.originalToTransformed[3]) // caret collapses onto the next glyph
        assertEquals(3, formatted.originalToTransformed[4])
        assertEquals(4, formatted.originalToTransformed[5])
        assertEquals(raw.length, formatted.transformedToOriginal.last())
        for (index in 1..formatted.text.length) {
            assert(formatted.originalToTransformed[index - 1] <= formatted.originalToTransformed[index])
            assert(formatted.transformedToOriginal[index - 1] <= formatted.transformedToOriginal[index])
        }
        for (offset in formatted.originalToTransformed) {
            assert(offset in 0..formatted.text.length)
        }
    }

    @Test
    fun chargesAreReadFromTheFormulaText() {
        assertEquals(3, formulaCharge("Fe3+"))
        assertEquals(2, formulaCharge("Ca2+"))
        assertEquals(-1, formulaCharge("OH-"))
        assertEquals(-1, formulaCharge("Cl-"))
        assertEquals(1, formulaCharge("Ag+"))
        assertEquals(1, formulaCharge("NH4+"))
        assertEquals(-1, formulaCharge("NO3-"))
        assertEquals(-2, formulaCharge("SO4^2-"))
        assertEquals(-3, formulaCharge("[Fe(CN)6]^3-"))
        assertEquals(2, formulaCharge("Fe^+2"))
        assertNull(formulaCharge("H2O"))
        assertNull(formulaCharge("Fe(OH)3"))
    }
}
