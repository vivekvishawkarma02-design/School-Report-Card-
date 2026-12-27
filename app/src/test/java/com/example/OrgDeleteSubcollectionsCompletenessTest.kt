package com.example

import com.example.data.cloud.OrgCloudRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * TASK M16 (C6): Dynamically parses `firestore.rules` to guarantee 100% parity
 * between every organisation-level & school-level subcollection declared in rules
 * and the client teardown lists in [OrgCloudRepository].
 */
class OrgDeleteSubcollectionsCompletenessTest {

    private fun resolveRepoRoot(): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").canonicalFile
        repeat(5) {
            val current = dir
            if (current != null && File(current, "firestore.rules").isFile) {
                return current
            }
            dir = current?.parentFile
        }
        error("Could not locate repository root containing firestore.rules from ${System.getProperty("user.dir")}")
    }

    private fun extractBlockBody(source: String, blockHeaderRegex: Regex): String {
        val match = blockHeaderRegex.find(source)
            ?: error("Could not find block matching ${blockHeaderRegex.pattern}")
        val openBraceIdx = source.indexOf('{', match.range.last)
        require(openBraceIdx >= 0) { "No opening brace after ${match.value}" }
        var depth = 0
        var i = openBraceIdx
        while (i < source.length) {
            when (source[i]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) {
                        return source.substring(openBraceIdx + 1, i)
                    }
                }
            }
            i++
        }
        error("Unclosed brace for block ${match.value}")
    }

    private fun extractDirectChildMatches(blockBody: String): Set<String> {
        val result = linkedSetOf<String>()
        var depth = 0
        val lines = blockBody.lines()
        val directMatchRegex = Regex("""^\s*match\s+/([A-Za-z0-9_]+)/\{[^}]+\}\s*\{""")
        for (line in lines) {
            if (depth == 0) {
                val m = directMatchRegex.find(line)
                if (m != null) {
                    result.add(m.groupValues[1])
                }
            }
            for (ch in line) {
                if (ch == '{') depth++ else if (ch == '}') depth--
            }
        }
        return result
    }

    private fun extractDynamicCollectionsFromWildcardBlock(wildcardBody: String): Set<String> {
        val result = linkedSetOf<String>()
        val singleEqRegex = Regex("""\bC\s*==\s*'([A-Za-z0-9_]+)'""")
        val listInRegex = Regex("""\bC\s+in\s+\[([^\]]+)\]""")
        val quoteItemRegex = Regex("""'([A-Za-z0-9_]+)'""")

        // Inspect all C comparisons inside allow statements of `match /{C}/{I}`
        val allowIndex = wildcardBody.indexOf("allow get, list:")
        require(allowIndex >= 0) { "Missing `allow get, list:` inside wildcard block" }
        val allowSection = wildcardBody.substring(allowIndex)

        singleEqRegex.findAll(allowSection).forEach { m ->
            result.add(m.groupValues[1])
        }
        listInRegex.findAll(allowSection).forEach { m ->
            val inside = m.groupValues[1]
            quoteItemRegex.findAll(inside).forEach { item ->
                result.add(item.groupValues[1])
            }
        }
        return result
    }

    @Test
    fun orgDeleteSubcollections_matchesAllFirestoreRulesSubcollectionsExactly() {
        val rulesText = File(resolveRepoRoot(), "firestore.rules").readText()
        val orgBody = extractBlockBody(rulesText, Regex("""match\s+/organisations/\{O\}\s*\{"""))
        val explicitOrgMatches = extractDirectChildMatches(orgBody)

        assertTrue("Expected `schools` match block under organisations", "schools" in explicitOrgMatches)
        assertTrue("Expected `members` match block under organisations", "members" in explicitOrgMatches)

        val schoolsBody = extractBlockBody(orgBody, Regex("""match\s+/schools/\{S\}\s*\{"""))
        val rulesSchoolSubcollections = extractDirectChildMatches(schoolsBody)

        val wildcardBody = extractBlockBody(orgBody, Regex("""match\s+/\{C\}/\{I\}\s*\{"""))
        val dynamicOrgCollections = extractDynamicCollectionsFromWildcardBlock(wildcardBody)

        val rulesOrgSubcollections = (explicitOrgMatches - setOf("schools", "members")) + dynamicOrgCollections

        val codeOrgList = OrgCloudRepository.ORG_DELETE_SUBCOLLECTIONS
        val codeSchoolList = OrgCloudRepository.SCHOOL_DELETE_SUBCOLLECTIONS

        // 1. Zero duplicates in code lists
        assertEquals(
            "Duplicate entries in ORG_DELETE_SUBCOLLECTIONS",
            codeOrgList.size,
            codeOrgList.toSet().size
        )
        assertEquals(
            "Duplicate entries in SCHOOL_DELETE_SUBCOLLECTIONS",
            codeSchoolList.size,
            codeSchoolList.toSet().size
        )

        // 2. 100% parity between firestore.rules and Kotlin teardown constants
        val missingOrg = rulesOrgSubcollections - codeOrgList.toSet()
        val extraOrg = codeOrgList.toSet() - rulesOrgSubcollections
        assertTrue(
            "Org subcollections present in firestore.rules but missing from ORG_DELETE_SUBCOLLECTIONS: $missingOrg",
            missingOrg.isEmpty()
        )
        assertTrue(
            "Extra entries in ORG_DELETE_SUBCOLLECTIONS not found in firestore.rules: $extraOrg",
            extraOrg.isEmpty()
        )
        assertEquals(102, rulesOrgSubcollections.size)

        val missingSchool = rulesSchoolSubcollections - codeSchoolList.toSet()
        val extraSchool = codeSchoolList.toSet() - rulesSchoolSubcollections
        assertTrue(
            "School subcollections missing from SCHOOL_DELETE_SUBCOLLECTIONS: $missingSchool",
            missingSchool.isEmpty()
        )
        assertTrue(
            "Extra entries in SCHOOL_DELETE_SUBCOLLECTIONS: $extraSchool",
            extraSchool.isEmpty()
        )
        assertEquals(5, rulesSchoolSubcollections.size)
    }
}
