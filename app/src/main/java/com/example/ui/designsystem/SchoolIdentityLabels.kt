package com.example.ui.designsystem

import com.example.data.SchoolEntity
import com.example.data.cloud.CloudOrganisation
import com.example.domain.i18n.suiteUiStr
import com.example.domain.i18n.suiteUiFmt

/**
 * Single shared source of truth for displaying School names vs Organisation names across the UI.
 *
 * Prevents screens from accidentally showing the short Organisation name (e.g., "Sunrise") where
 * the active School's full name (e.g., "Sunrise Public School") belongs, and guarantees clear labelling
 * ("Organisation: …" / "संगठन: …") whenever an organisation name is intentionally shown.
 */
object SchoolIdentityLabels {

    fun schoolDisplayName(school: SchoolEntity?, isHindi: Boolean = false): String =
        schoolDisplayName(school?.name, isHindi)

    fun schoolDisplayName(rawName: String?, isHindi: Boolean = false): String =
        rawName?.trim()?.takeIf { it.isNotEmpty() } ?: suiteUiStr(isHindi, "स्कूल", "School")

    fun organisationDisplayName(org: CloudOrganisation?, isHindi: Boolean = false): String =
        organisationDisplayName(org?.name, isHindi)

    fun organisationDisplayName(rawOrgName: String?, isHindi: Boolean = false): String =
        rawOrgName?.trim()?.takeIf { it.isNotEmpty() } ?: suiteUiStr(isHindi, "संगठन", "Organisation")

    fun labelledOrganisationName(org: CloudOrganisation?, isHindi: Boolean = false): String =
        labelledOrganisationName(org?.name, isHindi)

    fun labelledOrganisationName(rawOrgName: String?, isHindi: Boolean = false): String {
        val prefix = suiteUiStr(isHindi, "संगठन", "Organisation")
        return "$prefix: ${organisationDisplayName(rawOrgName, isHindi)}"
    }

    fun labelledSchoolName(school: SchoolEntity?, isHindi: Boolean = false): String =
        labelledSchoolName(school?.name, isHindi)

    fun labelledSchoolName(rawSchoolName: String?, isHindi: Boolean = false): String {
        val prefix = suiteUiStr(isHindi, "स्कूल", "School")
        return "$prefix: ${schoolDisplayName(rawSchoolName, isHindi)}"
    }

    fun schoolWithSessionSubtitle(
        school: SchoolEntity?,
        session: String,
        isHindi: Boolean = false
    ): String = schoolWithSessionSubtitle(school?.name, session, isHindi)

    fun schoolWithSessionSubtitle(
        rawSchoolName: String?,
        session: String,
        isHindi: Boolean = false
    ): String {
        val schoolLabel = schoolDisplayName(rawSchoolName, isHindi)
        val cleanSession = session.trim()
        return if (cleanSession.isNotEmpty()) {
            val sessionPart = suiteUiFmt(isHindi, "सत्र {0}", "Session {0}", cleanSession)
            "$schoolLabel • $sessionPart"
        } else {
            schoolLabel
        }
    }

    /**
     * Subtitle for the Manage hub ("Manage" / "प्रबंधन"): always shows the active school's full
     * name (+ session when present), never the short organisation name.
     */
    fun manageHubSubtitle(
        school: SchoolEntity?,
        session: String,
        isHindi: Boolean = false
    ): String = schoolWithSessionSubtitle(school, session, isHindi)
}
