package com.teosinte.chatdeepseek.ui.markdown

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LatexCompatibilityTest {

    @Test
    fun chemicalFormulas_becomeUprightWithSubscriptsAndCharges() {
        assertEquals(
            "\\mathrm{H_{2}SO_{4}}",
            LatexCompatibility.normalize("\\ce{H2SO4}"),
        )
        assertEquals(
            "\\mathrm{Ca(OH)_{2}}",
            LatexCompatibility.normalize("\\ce{Ca(OH)2}"),
        )
        assertEquals(
            "\\mathrm{Fe}^{3+}",
            LatexCompatibility.normalize("\\ce{Fe3+}"),
        )
        assertEquals(
            "\\mathrm{SO_{4}}^{2-}",
            LatexCompatibility.normalize("\\ce{SO4^2-}"),
        )
        assertEquals(
            "\\mathrm{2H_{2}O}",
            LatexCompatibility.normalize("\\ce{2H2O}"),
        )
    }

    @Test
    fun chemicalReaction_keepsCoefficientPlusAndArrow() {
        val normalized = LatexCompatibility.normalize("\\ce{2H2 + O2 -> 2H2O}")
        assertTrue(normalized.contains("\\mathrm{2H_{2}}"))
        assertTrue(normalized.contains("\\mathrm{O_{2}}"))
        assertTrue(normalized.contains("\\rightarrow"))
        assertTrue(normalized.contains("\\mathrm{2H_{2}O}"))
        assertFalse(normalized.contains("->"))
    }

    @Test
    fun chemicalEquilibrium_andUnicodeArrow_areNormalized() {
        assertTrue(LatexCompatibility.normalize("\\ce{CO2 + H2O <=> H2CO3}").contains("\\rightleftharpoons"))
        assertTrue(LatexCompatibility.normalize("\\ce{A -> B}").contains("\\rightarrow"))
        assertTrue(LatexCompatibility.normalize("\\ce{A ⇌ B}").contains("\\rightleftharpoons"))
    }

    @Test
    fun unitsAndTextCommands_areSupported() {
        assertEquals("\\mathrm{123\\ kJ/mol}", LatexCompatibility.normalize("\\pu{123 kJ/mol}"))
        assertEquals("\\text{hello world}", LatexCompatibility.normalize("\\text{hello world}"))
    }

    @Test
    fun amsStarredAndEquationEnvironments_areAdapted() {
        val aligned = "\\begin{align*} a &= b \\\\ c &= d \\end{align*}"
        assertEquals(
            "\\begin{align} a &= b \\\\ c &= d \\end{align}",
            LatexCompatibility.normalize(aligned),
        )
        assertEquals("x + y", LatexCompatibility.normalize("\\begin{equation} x + y \\end{equation}"))
    }

    @Test
    fun boxedBmTagAndLabels_areHandledWithoutDroppingFormulaContent() {
        assertEquals("\\fbox{x+1}", LatexCompatibility.normalize("\\boxed{x+1}"))
        assertEquals("\\boldsymbol{\\alpha}", LatexCompatibility.normalize("\\bm{\\alpha}"))
        assertEquals("E = mc^2", LatexCompatibility.normalize("E = mc^2 \\tag{1} \\label{eq:e}"))
    }

    @Test
    fun ordinaryLatex_isNotRewritten() {
        val source = "\\frac{-b \\pm \\sqrt{b^2-4ac}}{2a}"
        assertEquals(source, LatexCompatibility.normalize(source))
    }
}
