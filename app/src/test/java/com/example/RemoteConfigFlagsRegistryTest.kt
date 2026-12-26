package com.example

import com.example.data.cloud.AcademicDepthFlagPolicy
import com.example.data.cloud.AcademicDepthFlagValues
import com.example.data.cloud.AcademicDepthFlags
import com.example.data.cloud.RegionalLanguageFlagPolicy
import com.example.data.cloud.RegionalLanguageFlagValues
import com.example.data.cloud.RegionalLanguageFlags
import com.example.data.cloud.SuiteHardeningFlagPolicy
import com.example.data.cloud.SuiteHardeningFlagValues
import com.example.data.cloud.SuiteHardeningFlags
import com.example.data.cloud.AppCheckPolicy
import com.example.data.cloud.FirestoreScaleFlagPolicy
import com.example.data.cloud.FirestoreScaleFlagValues
import com.example.data.cloud.FirestoreScaleFlags
import com.example.data.cloud.LaunchSuiteFeatureFlags
import com.example.data.cloud.LaunchSuiteFlagPolicy
import com.example.data.cloud.LaunchSuiteFlagValues
import com.example.data.cloud.OrgCodeAliasFlagPolicy
import com.example.data.cloud.OrgCodeAliasFlags
import com.example.data.cloud.ParentAdoptionFlagPolicy
import com.example.data.cloud.ParentAdoptionFlags
import com.example.data.cloud.PromotionContinuityFlagPolicy
import com.example.data.cloud.PromotionContinuityFlags
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * M-REL-1 Part 1 — Locks Firebase Remote Config flag defaults to `false` and guarantees that
 * every Remote Config key read anywhere in `app/src/main/java/` is documented in
 * `docs/REMOTE_CONFIG_FLAGS.md`.
 */
class RemoteConfigFlagsRegistryTest {

    private fun resolveRepoRoot(): File {
        var dir = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(6) {
            if (File(dir, "docs/REMOTE_CONFIG_FLAGS.md").exists() &&
                File(dir, "app/src/main/java").exists()
            ) {
                return dir
            }
            dir = dir.parentFile ?: return@repeat
        }
        error("Could not locate repository root from ${System.getProperty("user.dir")}")
    }

    @After
    fun tearDown() {
        PromotionContinuityFlags.resetForTest()
        OrgCodeAliasFlags.resetForTest()
        ParentAdoptionFlags.resetForTest()
        LaunchSuiteFeatureFlags.resetForTest()
        FirestoreScaleFlags.resetForTest()
        AcademicDepthFlags.resetForTest()
    }

    @Test
    fun allKnownRemoteConfigFlags_defaultToFalse() {
        assertFalse(AppCheckPolicy.DEFAULT_ENABLED)
        assertFalse(PromotionContinuityFlagPolicy.DEFAULT_V2_ENABLED)
        assertFalse(PromotionContinuityFlagPolicy.DEFAULT_CARRY_PARENT_LINKS_ENABLED)
        assertFalse(PromotionContinuityFlagPolicy.DEFAULT_CARRY_AUX_ENABLED)
        assertFalse(PromotionContinuityFlagPolicy.DEFAULT_INVITE_SLIPS_ENABLED)

        val defaults = PromotionContinuityFlagPolicy.defaultsMap()
        assertEquals(4, defaults.size)
        for ((key, value) in defaults) {
            assertEquals("Flag '$key' MUST default to false", false, value)
        }

        PromotionContinuityFlags.resetForTest()
        val current = PromotionContinuityFlags.current()
        assertFalse(current.v2Enabled)
        assertFalse(current.carryParentLinksEnabled)
        assertFalse(current.carryAuxEnabled)
        assertFalse(current.inviteSlipsEnabled)
        assertFalse(current.isCarryActive)
        assertFalse(current.isCarryAuxActive)

        assertFalse(OrgCodeAliasFlagPolicy.DEFAULT_ALIAS_CODE_ENABLED)
        val aliasDefaults = OrgCodeAliasFlagPolicy.defaultsMap()
        assertEquals(1, aliasDefaults.size)
        assertEquals(false, aliasDefaults[OrgCodeAliasFlagPolicy.KEY_ALIAS_CODE_ENABLED])
        OrgCodeAliasFlags.resetForTest()
        assertFalse(OrgCodeAliasFlags.current().aliasCodeEnabled)
        assertFalse(OrgCodeAliasFlags.isAliasCodeEnabled())

        assertFalse(ParentAdoptionFlagPolicy.DEFAULT_HUB_ENABLED)
        val adoptionDefaults = ParentAdoptionFlagPolicy.defaultsMap()
        assertEquals(1, adoptionDefaults.size)
        assertEquals(false, adoptionDefaults[ParentAdoptionFlagPolicy.KEY_HUB_ENABLED])
        ParentAdoptionFlags.resetForTest()
        assertFalse(ParentAdoptionFlags.current().hubEnabled)
        assertFalse(ParentAdoptionFlags.isHubEnabled())

        assertFalse(LaunchSuiteFlagPolicy.DEFAULT_UPI_SLIP_QR_ENABLED)
        assertFalse(LaunchSuiteFlagPolicy.DEFAULT_LIVE_CLASS_LINKS_ENABLED)
        assertFalse(LaunchSuiteFlagPolicy.DEFAULT_HOUSES_CLUBS_ENABLED)
        val launchDefaults = LaunchSuiteFlagPolicy.defaultsMap()
        assertEquals(3, launchDefaults.size)
        for ((key, value) in launchDefaults) {
            assertEquals("Launch suite flag '$key' MUST default to false", false, value)
        }
        LaunchSuiteFeatureFlags.resetForTest()
        assertFalse(LaunchSuiteFeatureFlags.current().upiSlipQrEnabled)
        assertFalse(LaunchSuiteFeatureFlags.current().liveClassLinksEnabled)
        assertFalse(LaunchSuiteFeatureFlags.current().housesClubsEnabled)
        assertFalse(LaunchSuiteFeatureFlags.isUpiSlipQrEnabled())
        assertFalse(LaunchSuiteFeatureFlags.isLiveClassLinksEnabled())
        assertFalse(LaunchSuiteFeatureFlags.isHousesClubsEnabled())

        LaunchSuiteFeatureFlags.setForTest(
            LaunchSuiteFlagValues(
                upiSlipQrEnabled = true,
                liveClassLinksEnabled = true,
                housesClubsEnabled = true
            )
        )
        assertTrue(LaunchSuiteFeatureFlags.isUpiSlipQrEnabled())
        assertTrue(LaunchSuiteFeatureFlags.isLiveClassLinksEnabled())
        assertTrue(LaunchSuiteFeatureFlags.isHousesClubsEnabled())
        LaunchSuiteFeatureFlags.resetForTest()
        assertFalse(LaunchSuiteFeatureFlags.isUpiSlipQrEnabled())

        assertFalse(FirestoreScaleFlagPolicy.DEFAULT_BOUNDED_V2_ENABLED)
        val d3bDefaults = FirestoreScaleFlagPolicy.defaultsMap()
        assertEquals(1, d3bDefaults.size)
        assertEquals(false, d3bDefaults[FirestoreScaleFlagPolicy.KEY_BOUNDED_V2_ENABLED])
        FirestoreScaleFlags.resetForTest()
        assertFalse(FirestoreScaleFlags.isBoundedV2Enabled())
        FirestoreScaleFlags.setForTest(FirestoreScaleFlagValues(boundedV2Enabled = true))
        assertTrue(FirestoreScaleFlags.isBoundedV2Enabled())
        FirestoreScaleFlags.resetForTest()
        assertFalse(FirestoreScaleFlags.isBoundedV2Enabled())

        assertFalse(AcademicDepthFlagPolicy.DEFAULT_GRADING_STRUCTURE_ENABLED)
        assertFalse(AcademicDepthFlagPolicy.DEFAULT_EXAM_PUBLISH_LOCK_ENABLED)
        assertFalse(AcademicDepthFlagPolicy.DEFAULT_RESULT_FEE_WITHHOLD_ENABLED)
        assertFalse(AcademicDepthFlagPolicy.DEFAULT_MARKSHEET_STALE_BADGE_ENABLED)
        assertFalse(AcademicDepthFlagPolicy.DEFAULT_ATTENDANCE_ABSENTEE_ALERTS_ENABLED)
        assertFalse(AcademicDepthFlagPolicy.DEFAULT_MASTER_TIMETABLE_CLASH_ENABLED)
        val d5bDefaults = AcademicDepthFlagPolicy.defaultsMap()
        assertEquals(6, d5bDefaults.size)
        for ((key, value) in d5bDefaults) {
            assertEquals("D5-B flag '$key' MUST default to false", false, value)
        }
        AcademicDepthFlags.resetForTest()
        assertFalse(AcademicDepthFlags.isGradingStructureEnabled())
        assertFalse(AcademicDepthFlags.isExamPublishLockEnabled())
        assertFalse(AcademicDepthFlags.isResultFeeWithholdEnabled())
        assertFalse(AcademicDepthFlags.isMarksheetStaleBadgeEnabled())
        assertFalse(AcademicDepthFlags.isAttendanceAbsenteeAlertsEnabled())
        assertFalse(AcademicDepthFlags.isMasterTimetableClashEnabled())
        AcademicDepthFlags.setForTest(
            AcademicDepthFlagValues(
                gradingStructureEnabled = true,
                examPublishLockEnabled = true,
                resultFeeWithholdEnabled = true,
                marksheetStaleBadgeEnabled = true,
                attendanceAbsenteeAlertsEnabled = true,
                masterTimetableClashEnabled = true
            )
        )
        assertTrue(AcademicDepthFlags.isGradingStructureEnabled())
        assertTrue(AcademicDepthFlags.isMasterTimetableClashEnabled())
        AcademicDepthFlags.resetForTest()
        assertFalse(AcademicDepthFlags.isGradingStructureEnabled())

        assertFalse(RegionalLanguageFlagPolicy.DEFAULT_REGIONAL_LANGUAGES_ENABLED)
        assertFalse(RegionalLanguageFlagPolicy.DEFAULT_BEGINNER_GUIDE_V2_ENABLED)
        val regDefaults = RegionalLanguageFlagPolicy.defaultsMap()
        assertEquals(2, regDefaults.size)
        for ((key, value) in regDefaults) {
            assertEquals("Vision flag '$key' MUST default to false", false, value)
        }
        RegionalLanguageFlags.resetForTest()
        assertFalse(RegionalLanguageFlags.isRegionalLanguagesEnabled())
        assertFalse(RegionalLanguageFlags.isBeginnerGuideV2Enabled())
        RegionalLanguageFlags.setForTest(
            RegionalLanguageFlagValues(
                regionalLanguagesEnabled = true,
                beginnerGuideV2Enabled = true
            )
        )
        assertTrue(RegionalLanguageFlags.isRegionalLanguagesEnabled())
        assertTrue(RegionalLanguageFlags.isBeginnerGuideV2Enabled())
        RegionalLanguageFlags.resetForTest()
        assertFalse(RegionalLanguageFlags.isRegionalLanguagesEnabled())

        assertFalse(SuiteHardeningFlagPolicy.DEFAULT_SUITE_HARDENING_V1_ENABLED)
        assertEquals(1, SuiteHardeningFlagPolicy.defaultsMap().size)
        assertEquals(false, SuiteHardeningFlagPolicy.defaultsMap()[SuiteHardeningFlagPolicy.KEY_SUITE_HARDENING_V1_ENABLED])
        SuiteHardeningFlags.resetForTest()
        assertFalse(SuiteHardeningFlags.isEnabled())
        SuiteHardeningFlags.setForTest(SuiteHardeningFlagValues(suiteHardeningV1Enabled = true))
        assertTrue(SuiteHardeningFlags.isEnabled())
        SuiteHardeningFlags.resetForTest()
        assertFalse(SuiteHardeningFlags.isEnabled())
    }

    @Test
    fun allRemoteConfigKeysInMainSources_areDocumentedInRegistry() {
        val root = resolveRepoRoot()
        val srcRoot = File(root, "app/src/main/java")
        val docFile = File(root, "docs/REMOTE_CONFIG_FLAGS.md")
        assertTrue("docs/REMOTE_CONFIG_FLAGS.md must exist", docFile.exists())
        val docText = docFile.readText(Charsets.UTF_8)

        val discoveredKeys = linkedSetOf<String>()
        val constValRegex = Regex("""const\s+val\s+([A-Z0-9_]+)\s*(?::\s*String)?\s*=\s*"([^"]+)"""")
        val rcReadRegex = Regex("""remoteConfig\.(?:getBoolean|getString|getLong|getDouble|getValue)\(\s*([^)\s]+)\s*\)""")

        val kotlinFiles = srcRoot.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        val globalConsts = mutableMapOf<String, String>()
        for (file in kotlinFiles) {
            val content = file.readText(Charsets.UTF_8)
            for (m in constValRegex.findAll(content)) {
                globalConsts[m.groupValues[1]] = m.groupValues[2]
            }
        }

        for (file in kotlinFiles) {
            val content = file.readText(Charsets.UTF_8)
            if (!content.contains("Firebase.remoteConfig")) continue
            val localConsts = mutableMapOf<String, String>()
            for (m in constValRegex.findAll(content)) {
                localConsts[m.groupValues[1]] = m.groupValues[2]
            }
            for (m in rcReadRegex.findAll(content)) {
                val arg = m.groupValues[1]
                val resolved = when {
                    arg.startsWith("\"") && arg.endsWith("\"") -> arg.removeSurrounding("\"")
                    else -> {
                        val symbol = arg.substringAfterLast('.')
                        localConsts[symbol] ?: globalConsts[symbol]
                            ?: error("Unresolved Remote Config key symbol '$arg' in ${file.path}")
                    }
                }
                discoveredKeys.add(resolved)
            }
        }

        assertEquals(
            "Expected the 20 verified Remote Config keys in Main app",
            setOf(
                "app_check_enabled",
                "org_alias_code_enabled",
                "parent_adoption_hub_enabled",
                "promotion_continuity_v2_enabled",
                "promotion_carry_parent_links_enabled",
                "promotion_carry_aux_enabled",
                "promotion_invite_slips_enabled",
                "upi_slip_qr_enabled",
                "live_class_links_enabled",
                "houses_clubs_enabled",
                "firestore_bounded_v2_enabled",
                "academic_grading_v2_enabled",
                "exam_publish_lock_enabled",
                "result_fee_withhold_enabled",
                "marksheet_stale_badge_enabled",
                "attendance_absentee_alerts_enabled",
                "master_timetable_clash_enabled",
                "regional_languages_enabled",
                "beginner_guide_v2_enabled",
                "android_suite_hardening_v1_enabled"
            ),
            discoveredKeys
        )

        for (key in discoveredKeys) {
            assertTrue(
                "Remote Config key '$key' is missing from docs/REMOTE_CONFIG_FLAGS.md",
                docText.contains("`$key`")
            )
        }
        assertTrue(
            "docs/REMOTE_CONFIG_FLAGS.md must include safe rollout order section",
            docText.contains("सुरक्षित क्रम")
        )
    }

    @Test
    fun legalDocOnlyFlags_areExplicitlyNotFoundInMainSource() {
        val root = resolveRepoRoot()
        val srcRoot = File(root, "app/src/main/java")
        val docText = File(root, "docs/REMOTE_CONFIG_FLAGS.md").readText(Charsets.UTF_8)
        val legalOnlyKeys = listOf("plan_gating_enabled", "bus_live_enabled_parent", "bus_contract_v11_enabled")

        val allSource = srcRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .joinToString("\n") { it.readText(Charsets.UTF_8) }

        for (key in legalOnlyKeys) {
            assertFalse(
                "Flag '$key' was documented as absent from Main source; if added, update REMOTE_CONFIG_FLAGS.md first",
                allSource.contains("\"$key\"")
            )
            assertTrue(
                "docs/REMOTE_CONFIG_FLAGS.md should explicitly document status of '$key'",
                docText.contains(key)
            )
        }
    }
}
