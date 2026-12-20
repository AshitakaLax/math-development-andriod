package com.ashitakalax.mathsprint.domain.math

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FractionTest {

    @Test
    fun `keeps the form it was given until simplified`() {
        val f = Fraction.of(6, 8)
        assertEquals("6/8", f.toString())
        assertFalse(f.isSimplified)
        assertEquals(Fraction.of(3, 4), f.simplified())
    }

    @Test
    fun `moves the sign to the numerator`() {
        assertEquals(Fraction.of(-1, 2), Fraction.of(1, -2))
    }

    @Test
    fun `adds with a common denominator`() {
        assertEquals(Fraction.of(7, 12), Fraction.of(1, 3) + Fraction.of(1, 4))
        assertEquals(Fraction.of(1, 2), Fraction.of(3, 4) - Fraction.of(1, 4))
    }

    @Test
    fun `multiplies and divides`() {
        assertEquals(Fraction.of(1, 3), Fraction.of(2, 3) * Fraction.of(1, 2))
        assertEquals(Fraction.of(4, 3), Fraction.of(2, 3) / Fraction.of(1, 2))
    }

    @Test(expected = ArithmeticException::class)
    fun `refuses to divide by zero`() {
        Fraction.of(1, 2) / Fraction.ZERO
    }

    @Test
    fun `compares values however they are written`() {
        assertTrue(Fraction.of(1, 2).valueEquals(Fraction.of(2, 4)))
        assertFalse(Fraction.of(1, 2) == Fraction.of(2, 4))
        assertTrue(Fraction.of(1, 3) < Fraction.of(1, 2))
    }

    @Test
    fun `writes mixed numbers`() {
        assertEquals("1 1/2", Fraction.of(3, 2).toMixedString())
        assertEquals("-2 1/3", Fraction.of(-7, 3).toMixedString())
        assertEquals("2", Fraction.of(4, 2).toMixedString())
        assertEquals(Fraction.of(-7, 3), Fraction.mixed(-2, 1, 3))
    }

    @Test
    fun `parses fractions, mixed numbers and whole numbers`() {
        assertEquals(Fraction.of(3, 4), Fraction.parse("3/4"))
        assertEquals(Fraction.of(-3, 4), Fraction.parse("−3/4"))
        assertEquals(Fraction.of(3, 2), Fraction.parse("1 1/2"))
        assertEquals(Fraction.of(5), Fraction.parse("5"))
        assertNull(Fraction.parse("3/0"))
        assertNull(Fraction.parse("1 -1/2"))
        assertNull(Fraction.parse("abc"))
    }

    @Test
    fun `raises to powers`() {
        assertEquals(Fraction.of(8, 27), Fraction.of(2, 3).pow(3))
        assertEquals(Fraction.of(3, 2), Fraction.of(2, 3).pow(-1))
        assertEquals(Fraction.ONE, Fraction.of(5).pow(0))
    }

    @Test
    fun `finds the gcd and lcm`() {
        assertEquals(6L, gcd(12L, 18L))
        assertEquals(12L, lcm(4L, 6L))
    }
}
