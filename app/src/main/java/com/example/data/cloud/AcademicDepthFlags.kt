package com.example.data.cloud

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.remoteconfig.remoteConfig
import com.google.firebase.remoteconfig.remoteConfigSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Runtime Firebase Remote Config snapshot for D5-B Academic & Exam Depth features.
 *
 * All flags strictly default to `false` so existing marking, grading, marksheet, attendance,
 * and timetable behavior remain completely unchanged until explicitly rolled out.
 */
data class AcademicDepthFlagValues(
    val gradingStructureEnabled: Boolean = AcademicDepthFlagPolicy.DEFAULT_GRADING_STRUCTURE_ENABLED,
    val examPublishLockEnabled: Boolean = AcademicDepthFlagPolicy.DEFAULT_EXAM_PUBLISH_LOCK_ENABLED,
    val resultFeeWithholdEnabled: Boolean = AcademicDepthFlagPolicy.DEFAULT_RESULT_FEE_WITHHOLD_ENABLED,
    val marksheetStaleBadgeEnabled: Boolean = AcademicDepthFlagPolicy.DEFAULT_MARKSHEET_STALE_BADGE_ENABLED,
    val attendanceAbsenteeAlertsEnabled: Boolean = AcademicDepthFlagPolicy.DEFAULT_ATTENDANCE_ABSENTEE_ALERTS_ENABLED,
    val masterTimetableClashEnabled: Boolean = AcademicDepthFlagPolicy.DEFAULT_MASTER_TIMETABLE_CLASH_ENABLED
)

object AcademicDepthFlagPolicy {
    const val KEY_GRADING_STRUCTURE_ENABLED: String = "academic_grading_v2_enabled"
    const val KEY_EXAM_PUBLISH_LOCK_ENABLED: String = "exam_publish_lock_enabled"
    const val KEY_RESULT_FEE_WITHHOLD_ENABLED: String = "result_fee_withhold_enabled"
    const val KEY_MARKSHEET_STALE_BADGE_ENABLED: String = "marksheet_stale_badge_enabled"
    const val KEY_ATTENDANCE_ABSENTEE_ALERTS_ENABLED: String = "attendance_absentee_alerts_enabled"
    const val KEY_MASTER_TIMETABLE_CLASH_ENABLED: String = "master_timetable_clash_enabled"

    const val DEFAULT_GRADING_STRUCTURE_ENABLED: Boolean = false
    const val DEFAULT_EXAM_PUBLISH_LOCK_ENABLED: Boolean = false
    const val DEFAULT_RESULT_FEE_WITHHOLD_ENABLED: Boolean = false
    const val DEFAULT_MARKSHEET_STALE_BADGE_ENABLED: Boolean = false
    const val DEFAULT_ATTENDANCE_ABSENTEE_ALERTS_ENABLED: Boolean = false
    const val DEFAULT_MASTER_TIMETABLE_CLASH_ENABLED: Boolean = false

    fun defaultsMap(): Map<String, Any> = mapOf(
        KEY_GRADING_STRUCTURE_ENABLED to DEFAULT_GRADING_STRUCTURE_ENABLED,
        KEY_EXAM_PUBLISH_LOCK_ENABLED to DEFAULT_EXAM_PUBLISH_LOCK_ENABLED,
        KEY_RESULT_FEE_WITHHOLD_ENABLED to DEFAULT_RESULT_FEE_WITHHOLD_ENABLED,
        KEY_MARKSHEET_STALE_BADGE_ENABLED to DEFAULT_MARKSHEET_STALE_BADGE_ENABLED,
        KEY_ATTENDANCE_ABSENTEE_ALERTS_ENABLED to DEFAULT_ATTENDANCE_ABSENTEE_ALERTS_ENABLED,
        KEY_MASTER_TIMETABLE_CLASH_ENABLED to DEFAULT_MASTER_TIMETABLE_CLASH_ENABLED
    )

    fun resolve(
        gradingStructureEnabled: Boolean,
        examPublishLockEnabled: Boolean,
        resultFeeWithholdEnabled: Boolean,
        marksheetStaleBadgeEnabled: Boolean,
        attendanceAbsenteeAlertsEnabled: Boolean,
        masterTimetableClashEnabled: Boolean
    ): AcademicDepthFlagValues = AcademicDepthFlagValues(
        gradingStructureEnabled = gradingStructureEnabled,
        examPublishLockEnabled = examPublishLockEnabled,
        resultFeeWithholdEnabled = resultFeeWithholdEnabled,
        marksheetStaleBadgeEnabled = marksheetStaleBadgeEnabled,
        attendanceAbsenteeAlertsEnabled = attendanceAbsenteeAlertsEnabled,
        masterTimetableClashEnabled = masterTimetableClashEnabled
    )
}

object AcademicDepthFlags {
    private const val TAG = "AcademicDepthFlags"

    private val _state = MutableStateFlow(AcademicDepthFlagValues())
    val state: StateFlow<AcademicDepthFlagValues> = _state.asStateFlow()

    @Volatile
    private var initialized: Boolean = false

    fun current(): AcademicDepthFlagValues = _state.value
    fun isGradingStructureEnabled(): Boolean = _state.value.gradingStructureEnabled
    fun isExamPublishLockEnabled(): Boolean = _state.value.examPublishLockEnabled
    fun isResultFeeWithholdEnabled(): Boolean = _state.value.resultFeeWithholdEnabled
    fun isMarksheetStaleBadgeEnabled(): Boolean = _state.value.marksheetStaleBadgeEnabled
    fun isAttendanceAbsenteeAlertsEnabled(): Boolean = _state.value.attendanceAbsenteeAlertsEnabled
    fun isMasterTimetableClashEnabled(): Boolean = _state.value.masterTimetableClashEnabled

    fun initialize(context: Context) {
        if (initialized) return
        initialized = true
        try {
            if (FirebaseApp.getApps(context).isEmpty()) {
                _state.value = AcademicDepthFlagValues()
                return
            }
            val remoteConfig = Firebase.remoteConfig
            val fetchIntervalSeconds = if (BuildConfig.DEBUG) 300L else 3600L
            remoteConfig.setConfigSettingsAsync(
                remoteConfigSettings {
                    minimumFetchIntervalInSeconds = fetchIntervalSeconds
                }
            )
            remoteConfig.setDefaultsAsync(AcademicDepthFlagPolicy.defaultsMap())

            applyValues(
                grading = remoteConfig.getBoolean(AcademicDepthFlagPolicy.KEY_GRADING_STRUCTURE_ENABLED),
                publishLock = remoteConfig.getBoolean(AcademicDepthFlagPolicy.KEY_EXAM_PUBLISH_LOCK_ENABLED),
                feeWithhold = remoteConfig.getBoolean(AcademicDepthFlagPolicy.KEY_RESULT_FEE_WITHHOLD_ENABLED),
                staleBadge = remoteConfig.getBoolean(AcademicDepthFlagPolicy.KEY_MARKSHEET_STALE_BADGE_ENABLED),
                absenteeAlerts = remoteConfig.getBoolean(AcademicDepthFlagPolicy.KEY_ATTENDANCE_ABSENTEE_ALERTS_ENABLED),
                roomClash = remoteConfig.getBoolean(AcademicDepthFlagPolicy.KEY_MASTER_TIMETABLE_CLASH_ENABLED)
            )

            remoteConfig.fetchAndActivate()
                .addOnCompleteListener { task ->
                    val grading = runCatching {
                        remoteConfig.getBoolean(AcademicDepthFlagPolicy.KEY_GRADING_STRUCTURE_ENABLED)
                    }.getOrDefault(AcademicDepthFlagPolicy.DEFAULT_GRADING_STRUCTURE_ENABLED)
                    val publishLock = runCatching {
                        remoteConfig.getBoolean(AcademicDepthFlagPolicy.KEY_EXAM_PUBLISH_LOCK_ENABLED)
                    }.getOrDefault(AcademicDepthFlagPolicy.DEFAULT_EXAM_PUBLISH_LOCK_ENABLED)
                    val feeWithhold = runCatching {
                        remoteConfig.getBoolean(AcademicDepthFlagPolicy.KEY_RESULT_FEE_WITHHOLD_ENABLED)
                    }.getOrDefault(AcademicDepthFlagPolicy.DEFAULT_RESULT_FEE_WITHHOLD_ENABLED)
                    val staleBadge = runCatching {
                        remoteConfig.getBoolean(AcademicDepthFlagPolicy.KEY_MARKSHEET_STALE_BADGE_ENABLED)
                    }.getOrDefault(AcademicDepthFlagPolicy.DEFAULT_MARKSHEET_STALE_BADGE_ENABLED)
                    val absenteeAlerts = runCatching {
                        remoteConfig.getBoolean(AcademicDepthFlagPolicy.KEY_ATTENDANCE_ABSENTEE_ALERTS_ENABLED)
                    }.getOrDefault(AcademicDepthFlagPolicy.DEFAULT_ATTENDANCE_ABSENTEE_ALERTS_ENABLED)
                    val roomClash = runCatching {
                        remoteConfig.getBoolean(AcademicDepthFlagPolicy.KEY_MASTER_TIMETABLE_CLASH_ENABLED)
                    }.getOrDefault(AcademicDepthFlagPolicy.DEFAULT_MASTER_TIMETABLE_CLASH_ENABLED)
                    if (!task.isSuccessful) {
                        Log.w(TAG, "Remote Config fetch skipped/failed; keeping AcademicDepth defaults")
                    }
                    applyValues(grading, publishLock, feeWithhold, staleBadge, absenteeAlerts, roomClash)
                }
        } catch (t: Throwable) {
            val safeMsg = t.message?.takeIf { it.isNotBlank() } ?: t::class.java.simpleName
            Log.w(TAG, "AcademicDepth flags init caught safely: $safeMsg")
            _state.value = AcademicDepthFlagValues()
        }
    }

    private fun applyValues(
        grading: Boolean,
        publishLock: Boolean,
        feeWithhold: Boolean,
        staleBadge: Boolean,
        absenteeAlerts: Boolean,
        roomClash: Boolean
    ) {
        _state.value = AcademicDepthFlagPolicy.resolve(
            gradingStructureEnabled = grading,
            examPublishLockEnabled = publishLock,
            resultFeeWithholdEnabled = feeWithhold,
            marksheetStaleBadgeEnabled = staleBadge,
            attendanceAbsenteeAlertsEnabled = absenteeAlerts,
            masterTimetableClashEnabled = roomClash
        )
    }

    fun setForTest(values: AcademicDepthFlagValues) {
        _state.value = values
    }

    fun resetForTest() {
        initialized = false
        _state.value = AcademicDepthFlagValues()
    }
}
