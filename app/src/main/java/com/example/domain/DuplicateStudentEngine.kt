package com.example.domain

import com.example.data.StudentEntity
import java.text.Normalizer
import java.util.Locale

enum class DuplicateConfidence(
    val rank: Int,
    val labelEn: String,
    val labelHi: String
) {
    STRONG(3, "Strong Match", "मजबूत मिलान"),
    MEDIUM(2, "Medium Match", "मध्यम मिलान"),
    WEAK(1, "Possible Match", "संभावित मिलान")
}

data class DuplicateCandidateInput(
    val schoolId: Long,
    val name: String,
    val fatherName: String = "",
    val motherName: String = "",
    val dob: String = "",
    val mobile: String = "",
    val secondMobile: String = "",
    val admNo: String = "",
    val className: String = ""
)

data class DuplicateStudentMatch(
    val existingStudent: StudentEntity,
    val confidence: DuplicateConfidence,
    val score: Int,
    val reasonsEn: List<String>,
    val reasonsHi: List<String>
) {
    val isStrong: Boolean get() = confidence == DuplicateConfidence.STRONG
}

/**
 * Fast, offline, zero-Firestore-query engine that detects duplicate student entries
 * (during Register Add/Edit and Bulk Import) across Hindi/Devanagari and English inputs.
 *
 * Security & privacy note: Does not emit student PII in logs.
 */
object DuplicateStudentEngine {

    private val whitespaceRegex = Regex("\\s+")
    private val nonWordRegex = Regex("[^a-z0-9\\s]")

    private val honorificTokens = setOf(
        "mr", "mrs", "ms", "miss", "shri", "sri", "smt", "km", "kumari", "master", "baby"
    )

    private val spellingAliases = mapOf(
        "mohd" to "mohammad",
        "md" to "mohammad",
        "mohammed" to "mohammad",
        "muhammad" to "mohammad",
        "muhammed" to "mohammad",
        "mohamad" to "mohammad",
        "kr" to "kumar",
        "kmar" to "kumar",
        "choudhary" to "chaudhary",
        "chowdhury" to "chaudhary",
        "choudhury" to "chaudhary",
        "chaudhari" to "chaudhary",
        "verma" to "varma",
        "shrivastav" to "srivastava",
        "srivastav" to "srivastava",
        "shrivastava" to "srivastava",
        "sharmma" to "sharma",
        "agrawal" to "agarwal",
        "aggarwal" to "agarwal",
        "agrewal" to "agarwal",
        "tiwary" to "tiwari",
        "tewari" to "tiwari",
        "tripathy" to "tripathi",
        "mishr" to "mishra",
        "misra" to "mishra",
        "pande" to "pandey",
        "yadav" to "yadav",
        "jadav" to "yadav",
        "sing" to "singh",
        "shekh" to "sheikh",
        "shaikh" to "sheikh",
        "ansari" to "ansari",
        "ansary" to "ansari",
        "pratap" to "pratap",
        "prtap" to "pratap",
        "arav" to "arav",
        "aarav" to "arav"
    )

    fun normalizePersonName(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val latinOrAscii = transliterateDevanagariIfPresent(trimmed)
        val decomposed = Normalizer.normalize(latinOrAscii, Normalizer.Form.NFD)
        val stripped = StringBuilder(decomposed.length)
        for (ch in decomposed) {
            if (Character.getType(ch) != Character.NON_SPACING_MARK.toInt()) {
                stripped.append(ch.lowercaseChar())
            }
        }
        val clean = nonWordRegex.replace(stripped.toString(), " ")
            .replace(whitespaceRegex, " ")
            .trim()
        if (clean.isEmpty()) return ""

        val tokens = clean.split(' ')
            .asSequence()
            .filter { it.isNotEmpty() && it !in honorificTokens }
            .map { tok ->
                val aliased = spellingAliases[tok] ?: tok
                phoneticFoldToken(aliased)
            }
            .toList()
        return tokens.joinToString(" ")
    }

    private fun phoneticFoldToken(token: String): String {
        if (token.length <= 2) return token
        val sb = StringBuilder(token.length)
        var i = 0
        while (i < token.length) {
            val ch = token[i]
            val next = if (i + 1 < token.length) token[i + 1] else '\u0000'
            when {
                ch == 'p' && next == 'h' -> {
                    sb.append('f')
                    i += 2
                }
                ch == 's' && next == 'h' -> {
                    sb.append('s')
                    i += 2
                }
                ch == 'w' -> {
                    sb.append('v')
                    i += 1
                }
                ch == 'a' && next == 'a' -> {
                    sb.append('a')
                    i += 2
                }
                ch == 'e' && next == 'e' -> {
                    sb.append('i')
                    i += 2
                }
                ch == 'o' && next == 'o' -> {
                    sb.append('u')
                    i += 2
                }
                ch == next && (ch == 'n' || ch == 'm' || ch == 's' || ch == 't' || ch == 'l' || ch == 'r') -> {
                    sb.append(ch)
                    i += 2
                }
                else -> {
                    sb.append(ch)
                    i += 1
                }
            }
        }
        return sb.toString()
    }

    private fun transliterateDevanagariIfPresent(input: String): String {
        var hasDevanagari = false
        for (ch in input) {
            if (ch in '\u0900'..'\u097F') {
                hasDevanagari = true
                break
            }
        }
        if (!hasDevanagari) return input

        val out = StringBuilder(input.length * 2)
        val n = input.length
        var i = 0
        while (i < n) {
            val ch = input[i]
            val next = if (i + 1 < n) input[i + 1] else '\u0000'
            when (ch) {
                // Devanagari digits
                in '\u0966'..'\u096F' -> out.append(('0'.code + (ch.code - '\u0966'.code)).toChar())
                // Independent vowels
                'अ' -> out.append('a')
                'आ' -> out.append("aa")
                'इ' -> out.append('i')
                'ई' -> out.append("ee")
                'उ' -> out.append('u')
                'ऊ' -> out.append("oo")
                'ऋ' -> out.append("ri")
                'ए' -> out.append('e')
                'ऐ' -> out.append("ai")
                'ओ' -> out.append('o')
                'औ' -> out.append("au")
                // Matras & signs
                'ा' -> out.append("aa")
                'ि' -> out.append('i')
                'ी' -> out.append("ee")
                'ु' -> out.append('u')
                'ू' -> out.append("oo")
                'ृ' -> out.append("ri")
                'े' -> out.append('e')
                'ै' -> out.append("ai")
                'ो' -> out.append('o')
                'ौ' -> out.append("au")
                'ं', 'ँ' -> out.append('n')
                'ः' -> out.append('h')
                '्' -> { /* virama suppresses inherent 'a' */ }
                '़' -> { /* nukta handled cleanly */ }
                // Consonants (add inherent 'a' unless followed by matra/virama/space/end)
                in '\u0915'..'\u0939', in '\u0958'..'\u095F' -> {
                    out.append(devConsonantLatin(ch))
                    val nextAfterNukta: Char = if (next == '़' && i + 2 < n) input[i + 2] else next
                    val suppressA = nextAfterNukta == '्' || nextAfterNukta in '\u093E'..'\u094C' || nextAfterNukta == '\u0000' || nextAfterNukta.isWhitespace()
                    if (!suppressA) out.append('a')
                }
                else -> out.append(ch)
            }
            i++
        }
        return out.toString()
    }

    private fun devConsonantLatin(ch: Char): String = when (ch) {
        'क', '\u0958' -> "k"
        'ख', '\u0959' -> "kh"
        'ग', '\u095A' -> "g"
        'घ' -> "gh"
        'ङ' -> "n"
        'च' -> "ch"
        'छ' -> "chh"
        'ज', '\u095B' -> "j"
        'झ' -> "jh"
        'ञ' -> "n"
        'ट', 'त' -> "t"
        'ठ', 'थ' -> "th"
        'ड', 'द', '\u095C' -> "d"
        'ढ', 'ध', '\u095D' -> "dh"
        'ण', 'न', 'ऩ' -> "n"
        'प' -> "p"
        'फ', '\u095E' -> "f"
        'ब' -> "b"
        'भ' -> "bh"
        'म' -> "m"
        'य', '\u095F' -> "y"
        'र', 'ऱ' -> "r"
        'ल', 'ळ', 'ऌ' -> "l"
        'व' -> "v"
        'श', 'ष', 'स' -> "s"
        'ह' -> "h"
        else -> ""
    }

    fun normalizePhoneDigits10(raw: String): String {
        if (raw.isBlank()) return ""
        val digits = StringBuilder(12)
        for (ch in raw) {
            if (ch in '0'..'9') digits.append(ch)
        }
        val str = digits.toString()
        if (str.length < 10) return ""
        return str.substring(str.length - 10)
    }

    fun normalizeAdmNo(raw: String): String =
        raw.trim().uppercase(Locale.US)

    fun normalizeDobIso(raw: String): String {
        val clean = raw.trim()
        if (clean.isEmpty()) return ""
        return BulkStudentImportEngine.normalizeImportDate(clean) ?: clean
    }

    fun boundedEditDistance(a: String, b: String, maxAllowed: Int = 2): Int {
        if (a == b) return 0
        val lenA = a.length
        val lenB = b.length
        if (kotlin.math.abs(lenA - lenB) > maxAllowed) return maxAllowed + 1
        var prev = IntArray(lenB + 1) { it }
        var curr = IntArray(lenB + 1)
        for (i in 1..lenA) {
            curr[0] = i
            var rowMin = curr[0]
            val ca = a[i - 1]
            for (j in 1..lenB) {
                val cost = if (ca == b[j - 1]) 0 else 1
                val v = minOf(
                    prev[j] + 1,
                    curr[j - 1] + 1,
                    prev[j - 1] + cost
                )
                curr[j] = v
                if (v < rowMin) rowMin = v
            }
            if (rowMin > maxAllowed) return maxAllowed + 1
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[lenB]
    }

    private fun namesMatchClose(normA: String, normB: String): Boolean {
        if (normA.isEmpty() || normB.isEmpty()) return false
        if (normA == normB) return true
        val minLen = minOf(normA.length, normB.length)
        if (minLen < 4) return false
        val maxDist = if (minLen >= 8) 2 else 1
        return boundedEditDistance(normA, normB, maxDist) <= maxDist
    }

    class DuplicateStudentIndex private constructor(
        private val entries: List<IndexedStudent>,
        private val bySchool: Map<Long, List<IndexedStudent>>
    ) {
        private data class IndexedStudent(
            val student: StudentEntity,
            val normName: String,
            val firstToken: String,
            val normFather: String,
            val normDob: String,
            val admUpper: String,
            val mobile10: String,
            val secondMobile10: String
        )

        fun findDuplicates(
            candidate: DuplicateCandidateInput,
            excludeStudentId: Long? = null,
            maxResults: Int = 5
        ): List<DuplicateStudentMatch> {
            val pool = bySchool[candidate.schoolId] ?: entries.filter { it.student.schoolId == candidate.schoolId }
            if (pool.isEmpty()) return emptyList()

            val cName = normalizePersonName(candidate.name)
            val cFirst = cName.substringBefore(' ', cName)
            val cFather = normalizePersonName(candidate.fatherName)
            val cDob = normalizeDobIso(candidate.dob)
            val cAdm = normalizeAdmNo(candidate.admNo)
            val cMob1 = normalizePhoneDigits10(candidate.mobile)
            val cMob2 = normalizePhoneDigits10(candidate.secondMobile)

            if (cName.isEmpty() && cAdm.isEmpty()) return emptyList()

            val matches = mutableListOf<DuplicateStudentMatch>()
            for (idx in pool) {
                val ex = idx.student
                if (excludeStudentId != null && ex.id == excludeStudentId) continue

                val admMatch = cAdm.isNotEmpty() && idx.admUpper.isNotEmpty() && cAdm == idx.admUpper
                val exactNameMatch = cName.isNotEmpty() && cName == idx.normName
                val dobMatch = cDob.isNotEmpty() && idx.normDob.isNotEmpty() && cDob == idx.normDob
                val phoneMatch = (cMob1.isNotEmpty() && (cMob1 == idx.mobile10 || cMob1 == idx.secondMobile10)) ||
                    (cMob2.isNotEmpty() && (cMob2 == idx.mobile10 || cMob2 == idx.secondMobile10))

                // Fast exact short-circuit: without admMatch or exactNameMatch, every tier requires at least dobMatch or phoneMatch
                if (!admMatch && !exactNameMatch && !dobMatch && !phoneMatch) continue

                val nearNameMatch = !exactNameMatch && cName.isNotEmpty() && idx.normName.isNotEmpty() &&
                    (cFirst == idx.firstToken || namesMatchClose(cName, idx.normName))

                if (!admMatch && !exactNameMatch && !nearNameMatch) continue

                val fatherMatch = cFather.isNotEmpty() && idx.normFather.isNotEmpty() &&
                    (cFather == idx.normFather || namesMatchClose(cFather, idx.normFather))

                val reasonsEn = mutableListOf<String>()
                val reasonsHi = mutableListOf<String>()
                if (admMatch) {
                    reasonsEn += "Same Admission No."
                    reasonsHi += "समान प्रवेश संख्या"
                }
                if (exactNameMatch) {
                    reasonsEn += "Same Name"
                    reasonsHi += "समान नाम"
                } else if (nearNameMatch) {
                    reasonsEn += "Similar Name"
                    reasonsHi += "मिलता-जुलता नाम"
                }
                if (fatherMatch) {
                    reasonsEn += "Same Father Name"
                    reasonsHi += "समान पिता का नाम"
                }
                if (dobMatch) {
                    reasonsEn += "Same Date of Birth"
                    reasonsHi += "समान जन्म तिथि"
                }
                if (phoneMatch) {
                    reasonsEn += "Same Mobile"
                    reasonsHi += "समान मोबाइल नंबर"
                }

                val strong = admMatch ||
                    (exactNameMatch && fatherMatch && dobMatch) ||
                    (exactNameMatch && phoneMatch) ||
                    (nearNameMatch && dobMatch && (fatherMatch || phoneMatch))

                val medium = !strong && (
                    (exactNameMatch && (fatherMatch || dobMatch)) ||
                        (nearNameMatch && fatherMatch && phoneMatch)
                    )

                val weak = !strong && !medium && (
                    exactNameMatch ||
                        (nearNameMatch && phoneMatch && namesMatchClose(cName, idx.normName))
                    )

                if (!strong && !medium && !weak) continue

                val confidence = when {
                    strong -> DuplicateConfidence.STRONG
                    medium -> DuplicateConfidence.MEDIUM
                    else -> DuplicateConfidence.WEAK
                }
                val score = (if (admMatch) 100 else 0) +
                    (if (exactNameMatch) 40 else if (nearNameMatch) 24 else 0) +
                    (if (fatherMatch) 25 else 0) +
                    (if (dobMatch) 25 else 0) +
                    (if (phoneMatch) 20 else 0)

                matches += DuplicateStudentMatch(
                    existingStudent = ex,
                    confidence = confidence,
                    score = score,
                    reasonsEn = reasonsEn,
                    reasonsHi = reasonsHi
                )
            }

            return matches
                .sortedWith(
                    compareByDescending<DuplicateStudentMatch> { it.confidence.rank }
                        .thenByDescending { it.score }
                        .thenBy { it.existingStudent.name.lowercase(Locale.US) }
                )
                .take(maxResults)
        }

        companion object {
            fun build(students: List<StudentEntity>): DuplicateStudentIndex {
                val indexed = students.map { st ->
                    val nn = normalizePersonName(st.name)
                    IndexedStudent(
                        student = st,
                        normName = nn,
                        firstToken = nn.substringBefore(' ', nn),
                        normFather = normalizePersonName(st.fatherName),
                        normDob = normalizeDobIso(st.dob),
                        admUpper = normalizeAdmNo(st.admNo),
                        mobile10 = normalizePhoneDigits10(st.mobile),
                        secondMobile10 = normalizePhoneDigits10(st.secondMobile)
                    )
                }
                return DuplicateStudentIndex(
                    entries = indexed,
                    bySchool = indexed.groupBy { it.student.schoolId }
                )
            }
        }
    }

    fun findDuplicates(
        candidate: DuplicateCandidateInput,
        existingStudents: List<StudentEntity>,
        excludeStudentId: Long? = null,
        maxResults: Int = 5
    ): List<DuplicateStudentMatch> =
        DuplicateStudentIndex.build(existingStudents).findDuplicates(
            candidate = candidate,
            excludeStudentId = excludeStudentId,
            maxResults = maxResults
        )
}
