package com.example

import com.example.domain.IndianAmountInWords
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM tests for [IndianAmountInWords] covering English and Hindi Indian numbering
 * across required edge cases: 0, 1, 99, 100, 1,00,000, 12,34,567, 1,25,00,000, and paise.
 */
class IndianAmountInWordsTest {

    @Test
    fun englishRequiredBoundaryValues() {
        assertEquals("Rupees Zero Only", IndianAmountInWords.formatCurrency(0L, 0, isHindi = false))
        assertEquals("Rupee One Only", IndianAmountInWords.formatCurrency(1L, 0, isHindi = false))
        assertEquals("Rupees Ninety Nine Only", IndianAmountInWords.formatCurrency(99L, 0, isHindi = false))
        assertEquals("Rupees One Hundred Only", IndianAmountInWords.formatCurrency(100L, 0, isHindi = false))
        assertEquals("Rupees One Lakh Only", IndianAmountInWords.formatCurrency(100_000L, 0, isHindi = false))
        assertEquals(
            "Rupees Twelve Lakh Thirty Four Thousand Five Hundred Sixty Seven Only",
            IndianAmountInWords.formatCurrency(1_234_567L, 0, isHindi = false)
        )
        assertEquals(
            "Rupees One Crore Twenty Five Lakh Only",
            IndianAmountInWords.formatCurrency(12_500_000L, 0, isHindi = false)
        )
    }

    @Test
    fun hindiRequiredBoundaryValues() {
        assertEquals("शून्य रुपये मात्र", IndianAmountInWords.formatCurrency(0L, 0, isHindi = true))
        assertEquals("एक रुपया मात्र", IndianAmountInWords.formatCurrency(1L, 0, isHindi = true))
        assertEquals("निन्यानवे रुपये मात्र", IndianAmountInWords.formatCurrency(99L, 0, isHindi = true))
        assertEquals("एक सौ रुपये मात्र", IndianAmountInWords.formatCurrency(100L, 0, isHindi = true))
        assertEquals("एक लाख रुपये मात्र", IndianAmountInWords.formatCurrency(100_000L, 0, isHindi = true))
        assertEquals(
            "बारह लाख चौंतीस हज़ार पाँच सौ सड़सठ रुपये मात्र",
            IndianAmountInWords.formatCurrency(1_234_567L, 0, isHindi = true)
        )
        assertEquals(
            "एक करोड़ पच्चीस लाख रुपये मात्र",
            IndianAmountInWords.formatCurrency(12_500_000L, 0, isHindi = true)
        )
    }

    @Test
    fun paiseAndNegativeCases() {
        assertEquals(
            "Rupees One Hundred Twenty Five and Fifty Paise Only",
            IndianAmountInWords.formatFromPaise(12_550L, isHindi = false)
        )
        assertEquals(
            "One Paisa Only",
            IndianAmountInWords.formatFromPaise(1L, isHindi = false)
        )
        assertEquals(
            "एक सौ पच्चीस रुपये और पचास पैसे मात्र",
            IndianAmountInWords.formatFromPaise(12_550L, isHindi = true)
        )
        assertEquals(
            "एक पैसा मात्र",
            IndianAmountInWords.formatFromPaise(1L, isHindi = true)
        )
        assertTrue(IndianAmountInWords.formatCurrency(-500L, 0, isHindi = false).startsWith("Minus "))
        assertTrue(IndianAmountInWords.formatCurrency(-500L, 0, isHindi = true).startsWith("ऋण "))
    }
}
