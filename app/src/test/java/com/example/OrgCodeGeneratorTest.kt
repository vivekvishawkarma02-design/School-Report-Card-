package com.example

import com.example.domain.OrgAccessEvaluator
import com.example.domain.OrgCodeGenerator
import com.example.domain.OrgCodeReservationResult
import com.example.domain.OrgCodeValidation
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OrgCodeGeneratorTest {

    // Mirrors firestore.rules line 67:
    // function n2(a) { return H(a, 4, 30) && a.matches('^[a-z0-9][a-z0-9\\-]{2,28}[a-z0-9]$'); }
    // Keep this regex strictly in sync with firestore.rules.
    private val FIRESTORE_N2_REGEX = Regex("^[a-z0-9][a-z0-9-]{2,28}[a-z0-9]$")

    @Test
    fun generatedBatchOf10000_satisfiesFormatRulesDistributionAndLowCollisionRate() {
        val sampleSize = 10_000
        val seen = HashSet<String>(sampleSize)
        var collisions = 0
        var oneLetterCount = 0
        var twoLetterCount = 0
        val letterCounts = IntArray(OrgCodeGenerator.LETTERS.length)
        val digitCounts = IntArray(OrgCodeGenerator.DIGITS.length)

        repeat(sampleSize) {
            val code = OrgCodeGenerator.generateOrgCode()
            assertEquals("Code length must be exactly 8: $code", 8, code.length)
            assertFalse("Code must not contain I: $code", code.contains('I'))
            assertFalse("Code must not contain O: $code", code.contains('O'))
            assertTrue("Code must pass isNewStyleOrgCode: $code", OrgCodeGenerator.isNewStyleOrgCode(code))

            val stored = OrgCodeGenerator.storageId(code)
            assertEquals(code.lowercase(), stored)
            assertTrue("Stored code must be 4..30 chars: $stored", stored.length in 4..30)
            assertTrue("Stored code must satisfy firestore.rules n2 regex: $stored", FIRESTORE_N2_REGEX.matches(stored))
            assertEquals("displayCode must round-trip uppercase: $stored", code, OrgCodeGenerator.displayCode(stored))

            val lettersInCode = code.count { it.isLetter() }
            when (lettersInCode) {
                1 -> {
                    oneLetterCount++
                    assertTrue(code[0].isLetter() && code.substring(1).all { it.isDigit() })
                }
                2 -> {
                    twoLetterCount++
                    assertTrue(code[0].isLetter() && code[1].isLetter() && code.substring(2).all { it.isDigit() })
                }
                else -> error("Unexpected letter count $lettersInCode in $code")
            }

            for (ch in code) {
                if (ch.isLetter()) {
                    letterCounts[OrgCodeGenerator.LETTERS.indexOf(ch)]++
                } else {
                    digitCounts[OrgCodeGenerator.DIGITS.indexOf(ch)]++
                }
            }

            if (!seen.add(stored)) {
                collisions++
            }
        }

        // Proportional keyspace expectation: 240/816 ≈ 29.41% 1-letter, 576/816 ≈ 70.59% 2-letter.
        val oneLetterShare = oneLetterCount.toDouble() / sampleSize
        assertTrue(
            "Expected 1-letter share near 29.4% (25%-34%), got ${(oneLetterShare * 100.0)}%",
            oneLetterShare in 0.25..0.34
        )
        assertEquals(sampleSize, oneLetterCount + twoLetterCount)

        // Every allowed letter and digit must appear across 10,000 samples (basic uniformity check).
        assertTrue("Every allowed letter should appear", letterCounts.all { it > 0 })
        assertTrue("Every digit 0-9 should appear", digitCounts.all { it > 0 })

        // Expected collisions in 10,000 draws from 816,000,000 is ~0.06; fail if unexpectedly high.
        println(
            "ORG_CODE_BATCH_STATS sample=$sampleSize unique=${seen.size} collisions=$collisions " +
                "oneLetter=$oneLetterCount twoLetter=$twoLetterCount"
        )
        assertTrue("Unexpectedly high collision count in 10,000 codes: $collisions", collisions <= 3)
    }

    @Test
    fun isNewStyleOrgCode_andDisplayCode_handleNewAndLegacyCodesCorrectly() {
        val legacy = "vivekvishwakarma0050gmailcom"
        assertFalse(OrgCodeGenerator.isNewStyleOrgCode(legacy))
        assertEquals(legacy, OrgCodeGenerator.storageId(legacy))
        assertEquals(legacy, OrgCodeGenerator.displayCode(legacy))

        val legacyHyphen = "my-school-group"
        assertFalse(OrgCodeGenerator.isNewStyleOrgCode(legacyHyphen))
        assertEquals(legacyHyphen, OrgCodeGenerator.displayCode(legacyHyphen))

        // Valid new-style in mixed/lower/upper cases
        assertTrue(OrgCodeGenerator.isNewStyleOrgCode("AB123456"))
        assertTrue(OrgCodeGenerator.isNewStyleOrgCode("ab123456"))
        assertTrue(OrgCodeGenerator.isNewStyleOrgCode(" k1234567 "))
        assertEquals("ab123456", OrgCodeGenerator.storageId("  AB123456 "))
        assertEquals("AB123456", OrgCodeGenerator.displayCode("ab123456"))
        assertEquals("K1234567", OrgCodeGenerator.displayCode("k1234567"))

        // Rejected ambiguous letters I and O
        assertFalse(OrgCodeGenerator.isNewStyleOrgCode("AI123456"))
        assertFalse(OrgCodeGenerator.isNewStyleOrgCode("BO123456"))
        assertFalse(OrgCodeGenerator.isNewStyleOrgCode("I1234567"))
        assertFalse(OrgCodeGenerator.isNewStyleOrgCode("O1234567"))

        // Wrong lengths or shapes
        assertFalse(OrgCodeGenerator.isNewStyleOrgCode("AB12345"))    // 7 chars
        assertFalse(OrgCodeGenerator.isNewStyleOrgCode("AB1234567"))  // 9 chars
        assertFalse(OrgCodeGenerator.isNewStyleOrgCode("ABC12345"))   // 3 letters
        assertFalse(OrgCodeGenerator.isNewStyleOrgCode("12345678"))   // 0 letters
        assertFalse(OrgCodeGenerator.isNewStyleOrgCode("AB-12345"))   // hyphenated
    }

    @Test
    fun joinFlowNormalization_handlesUppercaseSpacesLengthsAndLegacyCodes() {
        // Uppercase new-style normalizes cleanly to lowercase Firestore doc ID.
        val upper = OrgAccessEvaluator.validateOrgCode("AB123456")
        assertTrue(upper is OrgCodeValidation.Valid)
        assertEquals("ab123456", (upper as OrgCodeValidation.Valid).normalized)

        val lower = OrgAccessEvaluator.validateOrgCode("ab123456")
        assertTrue(lower is OrgCodeValidation.Valid)
        assertEquals("ab123456", (lower as OrgCodeValidation.Valid).normalized)

        // Leading/trailing whitespace is trimmed.
        assertEquals("ab123456", OrgAccessEvaluator.normalizeOrgCode("  AB123456  "))

        // Inner spaces intentionally normalize to hyphens in OrgAccessEvaluator (legacy contract unchanged).
        // Note: JoinOrganisationScreen UI strips spaces on input before calling lookup.
        assertEquals("ab-123456", OrgAccessEvaluator.normalizeOrgCode(" AB 123456 "))

        // 7-char and 9-char inputs remain valid general n2 lookups (legacy compatibility),
        // while not matching the new-style 8-char predicate.
        val seven = OrgAccessEvaluator.validateOrgCode("AB12345")
        assertTrue(seven is OrgCodeValidation.Valid)
        assertEquals("ab12345", (seven as OrgCodeValidation.Valid).normalized)
        assertFalse(OrgCodeGenerator.isNewStyleOrgCode("AB12345"))

        val nine = OrgAccessEvaluator.validateOrgCode("AB1234567")
        assertTrue(nine is OrgCodeValidation.Valid)
        assertEquals("ab1234567", (nine as OrgCodeValidation.Valid).normalized)
        assertFalse(OrgCodeGenerator.isNewStyleOrgCode("AB1234567"))

        // 28-char legacy code remains valid and untouched.
        val legacy28 = "vivekvishwakarma0050gmailcom"
        assertEquals(28, legacy28.length)
        val legacyVal = OrgAccessEvaluator.validateOrgCode(legacy28)
        assertTrue(legacyVal is OrgCodeValidation.Valid)
        assertEquals(legacy28, (legacyVal as OrgCodeValidation.Valid).normalized)
        assertTrue(FIRESTORE_N2_REGEX.matches((legacyVal as OrgCodeValidation.Valid).normalized))
    }

    @Test
    fun generateAvailableCode_retriesUpTo5AttemptsAndReportsExhausted() = runBlocking {
        // Succeeds on attempt 3 after 2 collisions.
        val seq1 = listOf("AA111111", "BB222222", "CC333333").iterator()
        val taken = setOf("aa111111", "bb222222")
        val ok = OrgCodeGenerator.generateAvailableCode(
            maxAttempts = 5,
            generator = { seq1.next() },
            isAvailable = { id -> Result.success(id !in taken) }
        )
        assertTrue(ok is OrgCodeReservationResult.Available)
        val available = ok as OrgCodeReservationResult.Available
        assertEquals("cc333333", available.storageId)
        assertEquals("CC333333", available.displayCode)
        assertEquals(3, available.attempts)

        // Fails cleanly with Exhausted after 5 consecutive collisions.
        var calls = 0
        val exhausted = OrgCodeGenerator.generateAvailableCode(
            maxAttempts = 5,
            generator = {
                calls++
                "DD44444$calls"
            },
            isAvailable = { Result.success(false) }
        )
        assertEquals(5, calls)
        assertTrue(exhausted is OrgCodeReservationResult.Exhausted)

        // Propagates lookup error without retrying endlessly.
        var errCalls = 0
        val boom = IllegalStateException("offline")
        val err = OrgCodeGenerator.generateAvailableCode(
            maxAttempts = 5,
            generator = {
                errCalls++
                "EE555555"
            },
            isAvailable = { Result.failure(boom) }
        )
        assertEquals(1, errCalls)
        assertTrue(err is OrgCodeReservationResult.Error)
        assertEquals(boom, (err as OrgCodeReservationResult.Error).cause)
    }

    @Test
    fun buildCode_deterministicBoundaries() {
        val oneLetter = OrgCodeGenerator.buildCode(letterCount = 1) { 0 }
        assertEquals("A0000000", oneLetter)

        val twoLetterMax = OrgCodeGenerator.buildCode(letterCount = 2) { bound -> bound - 1 }
        assertEquals("ZZ999999", twoLetterMax)
    }
}
