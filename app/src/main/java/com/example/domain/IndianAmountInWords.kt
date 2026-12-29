package com.example.domain

import com.example.domain.i18n.suiteUiStr
import com.example.domain.i18n.suiteUiFmt

/**
 * Pure-Kotlin Indian numbering system amount-in-words converter (zero Android/Firebase imports).
 *
 * Supports:
 * - English: Indian grouping (`Hundred`, `Thousand`, `Lakh`, `Crore`) with `Rupees ... and ... Paise Only`.
 * - Hindi: Devanagari words (`सौ`, `हज़ार`, `लाख`, `करोड़`) with `रुपये ... और ... पैसे मात्र`.
 * - Exact `Long` integer arithmetic — no floating-point conversions.
 */
object IndianAmountInWords {

    private val EN_ONES = arrayOf(
        "", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine",
        "Ten", "Eleven", "Twelve", "Thirteen", "Fourteen", "Fifteen", "Sixteen",
        "Seventeen", "Eighteen", "Nineteen"
    )

    private val EN_TENS = arrayOf(
        "", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty", "Ninety"
    )

    private val HI_ONES_TENS = arrayOf(
        "शून्य", "एक", "दो", "तीन", "चार", "पाँच", "छह", "सात", "आठ", "नौ",
        "दस", "ग्यारह", "बारह", "तेरह", "चौदह", "पंद्रह", "सोलह", "सत्रह", "अठारह", "उन्नीस",
        "बीस", "इक्कीस", "बाईस", "तेईस", "चौबीस", "पच्चीस", "छब्बीस", "सत्ताईस", "अट्ठाईस", "उनतीस",
        "तीस", "इकतीस", "बत्तीस", "तैंतीस", "चौंतीस", "पैंतीस", "छत्तीस", "सैंतीस", "अड़तीस", "उनतालीस",
        "चालीस", "इकतालीस", "बयालीस", "तैंतालीस", "चवालीस", "पैंतालीस", "छियालीस", "सैंतालीस", "अड़तालीस", "उनचास",
        "पचास", "इक्यावन", "बावन", "तिरपन", "चौवन", "पचपन", "छप्पन", "सत्तावन", "अट्ठावन", "उनसठ",
        "साठ", "इकसठ", "बासठ", "तिरसठ", "चौंसठ", "पैंसठ", "छियासठ", "सड़सठ", "अड़सठ", "उनहत्तर",
        "सत्तर", "इकहत्तर", "बहत्तर", "तिहत्तर", "चौहत्तर", "पचहत्तर", "छिहत्तर", "सतहत्तर", "अठहत्तर", "उनासी",
        "अस्सी", "इक्यासी", "बयासी", "तिरासी", "चौरासी", "पचासी", "छियासी", "सत्तासी", "अट्ठासी", "नवासी",
        "नब्बे", "इक्यानवे", "बानवे", "तिरानवे", "चौरानवे", "पचानवे", "छियानवे", "सत्तानवे", "अट्ठानवे", "निन्यानवे"
    )

    /**
     * Converts whole [rupees] and optional [paise] (0..99) into Indian currency words.
     * Negative values are prefixed with `Minus ` / `ऋण `.
     */
    fun formatCurrency(
        rupees: Long,
        paise: Int = 0,
        isHindi: Boolean = false
    ): String {
        val safePaise = paise.coerceIn(0, 99)
        val isNegative = rupees < 0L
        val absRupees = if (rupees == Long.MIN_VALUE) Long.MAX_VALUE else if (isNegative) -rupees else rupees
        return if (isHindi) {
            formatHindi(isNegative, absRupees, safePaise)
        } else {
            formatEnglish(isNegative, absRupees, safePaise)
        }
    }

    /**
     * Converts total [amountPaise] (`Long`, where 100 paise = ₹1) into Indian currency words.
     */
    fun formatFromPaise(amountPaise: Long, isHindi: Boolean = false): String {
        val isNegative = amountPaise < 0L
        val absPaise = if (amountPaise == Long.MIN_VALUE) Long.MAX_VALUE else if (isNegative) -amountPaise else amountPaise
        val rupees = absPaise / 100L
        val paise = (absPaise % 100L).toInt()
        return if (isHindi) {
            formatHindi(isNegative, rupees, paise)
        } else {
            formatEnglish(isNegative, rupees, paise)
        }
    }

    /**
     * Converts a non-negative integer into plain Indian numbering words without currency suffix.
     */
    fun convertNumber(value: Long, isHindi: Boolean = false): String {
        if (value == 0L) return suiteUiStr(isHindi, "शून्य", "Zero")
        val absVal = if (value == Long.MIN_VALUE) Long.MAX_VALUE else if (value < 0L) -value else value
        val body = if (isHindi) convertHindiPositive(absVal) else convertEnglishPositive(absVal)
        return if (value < 0L) (suiteUiFmt(isHindi, "ऋण {0}", "Minus {0}", body)) else body
    }

    private fun formatEnglish(isNegative: Boolean, rupees: Long, paise: Int): String {
        val sign = if (isNegative && (rupees > 0L || paise > 0)) "Minus " else ""
        if (rupees == 0L && paise == 0) return "Rupees Zero Only"
        val parts = mutableListOf<String>()
        if (rupees > 0L) {
            val word = convertEnglishPositive(rupees)
            val unit = if (rupees == 1L) "Rupee" else "Rupees"
            parts.add("$unit $word")
        }
        if (paise > 0) {
            val pWord = convertEnglishUnder100(paise)
            val pUnit = if (paise == 1) "Paisa" else "Paise"
            if (parts.isEmpty()) {
                parts.add("$pWord $pUnit")
            } else {
                parts.add("and $pWord $pUnit")
            }
        }
        return "$sign${parts.joinToString(" ")} Only"
    }

    private fun formatHindi(isNegative: Boolean, rupees: Long, paise: Int): String {
        val sign = if (isNegative && (rupees > 0L || paise > 0)) "ऋण " else ""
        if (rupees == 0L && paise == 0) return "शून्य रुपये मात्र"
        val parts = mutableListOf<String>()
        if (rupees > 0L) {
            val word = convertHindiPositive(rupees)
            val unit = if (rupees == 1L) "रुपया" else "रुपये"
            parts.add("$word $unit")
        }
        if (paise > 0) {
            val pWord = HI_ONES_TENS[paise]
            val pUnit = if (paise == 1) "पैसा" else "पैसे"
            if (parts.isEmpty()) {
                parts.add("$pWord $pUnit")
            } else {
                parts.add("और $pWord $pUnit")
            }
        }
        return "$sign${parts.joinToString(" ")} मात्र"
    }

    private fun convertEnglishPositive(n: Long): String {
        val parts = mutableListOf<String>()
        val crores = n / 10_000_000L
        var rem = n % 10_000_000L
        val lakhs = rem / 100_000L
        rem %= 100_000L
        val thousands = rem / 1_000L
        rem %= 1_000L
        val hundreds = rem / 100L
        val tensOnes = (rem % 100L).toInt()

        if (crores > 0L) {
            parts.add("${convertEnglishPositive(crores)} Crore")
        }
        if (lakhs > 0L) {
            parts.add("${convertEnglishUnder100(lakhs.toInt())} Lakh")
        }
        if (thousands > 0L) {
            parts.add("${convertEnglishUnder100(thousands.toInt())} Thousand")
        }
        if (hundreds > 0L) {
            parts.add("${EN_ONES[hundreds.toInt()]} Hundred")
        }
        if (tensOnes > 0) {
            parts.add(convertEnglishUnder100(tensOnes))
        }
        return parts.joinToString(" ")
    }

    private fun convertEnglishUnder100(n: Int): String {
        if (n < 20) return EN_ONES[n]
        val ten = EN_TENS[n / 10]
        val one = n % 10
        return if (one == 0) ten else "$ten ${EN_ONES[one]}"
    }

    private fun convertHindiPositive(n: Long): String {
        val parts = mutableListOf<String>()
        val crores = n / 10_000_000L
        var rem = n % 10_000_000L
        val lakhs = rem / 100_000L
        rem %= 100_000L
        val thousands = rem / 1_000L
        rem %= 1_000L
        val hundreds = rem / 100L
        val tensOnes = (rem % 100L).toInt()

        if (crores > 0L) {
            parts.add("${convertHindiPositive(crores)} करोड़")
        }
        if (lakhs > 0L) {
            parts.add("${HI_ONES_TENS[lakhs.toInt()]} लाख")
        }
        if (thousands > 0L) {
            parts.add("${HI_ONES_TENS[thousands.toInt()]} हज़ार")
        }
        if (hundreds > 0L) {
            parts.add("${HI_ONES_TENS[hundreds.toInt()]} सौ")
        }
        if (tensOnes > 0) {
            parts.add(HI_ONES_TENS[tensOnes])
        }
        return parts.joinToString(" ")
    }
}
