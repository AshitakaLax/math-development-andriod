package com.ashitakalax.mathsprint.ui.components

import com.ashitakalax.mathsprint.domain.math.Fraction
import com.ashitakalax.mathsprint.domain.model.Answer
import com.ashitakalax.mathsprint.domain.model.InputKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EntryTest {
    private fun type(kind: InputKind, vararg keys: Key): Entry =
        keys.fold(Entry.start(kind)) { entry, key -> entry.press(key, kind) }

    private fun digits(text: String): Array<Key> = text.map { if (it == '.') Key.Dot else Key.Digit(it - '0') }.toTypedArray()

    @Test
    fun wholeNumbersDropALeadingZero() {
        val entry = type(InputKind.WHOLE, *digits("056"))
        assertEquals("56", entry.input.whole)
        assertEquals(Answer.Whole(56), entry.input.toAnswer(InputKind.WHOLE))
    }

    @Test
    fun minusTogglesTheSign() {
        val entry = type(InputKind.WHOLE, Key.Minus, *digits("5"))
        assertEquals(Answer.Whole(-5), entry.input.toAnswer(InputKind.WHOLE))
        assertEquals(Answer.Whole(5), entry.press(Key.Minus, InputKind.WHOLE).input.toAnswer(InputKind.WHOLE))
    }

    @Test
    fun aDecimalTakesOnePointAndStartsWithZero() {
        val entry = type(InputKind.DECIMAL, Key.Dot, Key.Digit(5), Key.Dot, Key.Digit(2))
        assertEquals("0.52", entry.input.whole)
    }

    @Test
    fun aFractionStartsOnTopAndTheBarMovesDown() {
        val entry = type(InputKind.FRACTION, Key.Digit(3), Key.FractionBar, Key.Digit(4))
        assertEquals(InputBox.DENOMINATOR, entry.focus)
        assertEquals(Answer.Frac(Fraction.of(3, 4)), entry.input.toAnswer(InputKind.FRACTION))
    }

    @Test
    fun aMixedNumberFillsThreeBoxes() {
        val entry = type(InputKind.MIXED, Key.Digit(2), Key.FractionBar, Key.Digit(1), Key.FractionBar, Key.Digit(3))
        assertEquals("2", entry.input.whole)
        assertEquals("1", entry.input.numerator)
        assertEquals("3", entry.input.denominator)
    }

    @Test
    fun deleteEmptiesABoxThenStepsBack() {
        var entry = type(InputKind.REMAINDER, Key.Digit(3), Key.Remainder, Key.Digit(2))
        assertEquals(Answer.WithRemainder(3, 2), entry.input.toAnswer(InputKind.REMAINDER))
        entry = entry.press(Key.Delete, InputKind.REMAINDER)
        assertEquals(InputBox.REMAINDER, entry.focus)
        entry = entry.press(Key.Delete, InputKind.REMAINDER)
        assertEquals(InputBox.WHOLE, entry.focus)
        assertEquals("3", entry.input.whole)
    }

    @Test
    fun keysThatDoNotFitTheAnswerDoNothing() {
        val start = Entry.start(InputKind.WHOLE)
        assertEquals(start, start.press(Key.FractionBar, InputKind.WHOLE))
        assertEquals(start, start.press(Key.Remainder, InputKind.WHOLE))
        val fraction = Entry.start(InputKind.FRACTION)
        assertEquals(fraction, fraction.press(Key.Dot, InputKind.FRACTION))
    }

    @Test
    fun typingStopsAtTheDigitLimit() {
        val entry = type(InputKind.WHOLE, *digits("123456789"))
        assertEquals(Entry.MAX_DIGITS, entry.input.whole.length)
    }

    @Test
    fun anIncompleteFractionIsNoAnswerYet() {
        assertNull(type(InputKind.FRACTION, Key.Digit(3)).input.toAnswer(InputKind.FRACTION))
    }
}
