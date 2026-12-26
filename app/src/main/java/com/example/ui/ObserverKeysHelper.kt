package com.example.ui

import com.example.data.cloud.CloudSchoolAcademicSnapshot
import com.example.data.cloud.CloudSchoolRecord
import com.example.domain.MemberAccessProfile
import com.example.domain.TeacherAccessScope

internal data class MultiSchoolPendingObserverKey(
    val tick: Int,
    val profile: MemberAccessProfile?,
    val schoolDocIds: List<String>,
    val schools: List<CloudSchoolRecord>,
    val activeSession: String
)

internal data class AcademicObserverKey(
    val tick: Int,
    val profile: MemberAccessProfile?,
    val schoolDocId: String?,
    val isClassTeacher: Boolean,
    val includeCoScholasticAndTermInfo: Boolean,
    val includeMarkEditLogs: Boolean,
    val activeSession: String = "",
    val boundedV2Enabled: Boolean = false
)

internal data class AcademicObserverEmission(
    val schoolDocId: String?,
    val includeCoTerm: Boolean,
    val includeMarkLogs: Boolean,
    val snapshot: CloudSchoolAcademicSnapshot
)

internal data class StudentAttendanceObserverKey(
    val tick: Int,
    val profile: MemberAccessProfile?,
    val scope: TeacherAccessScope?,
    val includeEditLogs: Boolean
)

internal data class OfficeOpsObserverKey(
    val tick: Int,
    val profile: MemberAccessProfile?,
    val includeCertificates: Boolean,
    val includeCashBookAuditLogs: Boolean
)

internal data class CampusOpsDemandFlags(
    val includeExamsDetail: Boolean = false,
    val includeStock: Boolean = false,
    val includeTransportDetail: Boolean = false,
    val includeCashBookAuditLogs: Boolean = false
)

internal data class CampusOpsObserverKey(
    val tick: Int,
    val profile: MemberAccessProfile?,
    val flags: CampusOpsDemandFlags
)

internal data class DiaryObserverKey(
    val tick: Int,
    val profile: MemberAccessProfile?,
    val scope: TeacherAccessScope?,
    val includeDiaryEntries: Boolean,
    val includeDiaryHistory: Boolean
)

internal data class RemarksGateObserverKey(
    val tick: Int,
    val profile: MemberAccessProfile?,
    val scope: TeacherAccessScope?,
    val includeRemarks: Boolean,
    val includeGateAndPickups: Boolean
)

internal data class SignatureObserverKey(
    val tick: Int,
    val profile: MemberAccessProfile?,
    val scope: TeacherAccessScope?,
    val demanded: Boolean
)

internal data class MarksheetRegisterObserverKey(
    val tick: Int,
    val profile: MemberAccessProfile?,
    val demanded: Boolean
)

internal data class StockCatalogObserverKey(
    val tick: Int,
    val profile: MemberAccessProfile?,
    val demanded: Boolean
)
