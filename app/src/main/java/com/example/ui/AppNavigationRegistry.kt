package com.example.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.AssignmentInd
import androidx.compose.material.icons.filled.AssignmentLate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ContactPhone
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.HowToReg
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocalLibrary
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TableView
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.BuildConfig
import com.example.domain.AppModule
import com.example.domain.OrgRole
import com.example.domain.StudentLifecycle
import com.example.ui.designsystem.GlassBottomBarItem

object AppNavigationRegistry {

    val allRoutes: List<RouteInfo> = listOf(
        // ==================== TOP-LEVEL SECTION DESTINATIONS (5) ====================
        RouteInfo(
            route = AppRoutes.ROUTE_DASHBOARD,
            parentSection = NavSection.HOME,
            isTopLevelDestination = true,
            titleEn = "Home",
            titleHi = "होम",
            controllingModule = null,
            needsSchool = false,
            icon = Icons.Filled.Home,
            testTag = "nav_home",
            canAccess = { true }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_SECTION_STUDENTS,
            parentSection = NavSection.STUDENTS,
            isTopLevelDestination = true,
            titleEn = "Students",
            titleHi = "छात्र",
            controllingModule = null,
            needsSchool = false,
            icon = Icons.Filled.Groups,
            testTag = "section_home_students",
            canAccess = { state -> cardsForSection(NavSection.STUDENTS, state).isNotEmpty() }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_SECTION_ACADEMICS,
            parentSection = NavSection.ACADEMICS,
            isTopLevelDestination = true,
            titleEn = "Academics",
            titleHi = "शैक्षणिक",
            controllingModule = null,
            needsSchool = false,
            icon = Icons.Filled.School,
            testTag = "section_home_academics",
            canAccess = { state -> cardsForSection(NavSection.ACADEMICS, state).isNotEmpty() }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_SECTION_FINANCE,
            parentSection = NavSection.FINANCE_OPS,
            isTopLevelDestination = true,
            titleEn = "Finance & Ops",
            titleHi = "वित्त व संचालन",
            controllingModule = null,
            needsSchool = false,
            icon = Icons.Filled.AccountBalanceWallet,
            testTag = "section_home_finance",
            canAccess = { state -> cardsForSection(NavSection.FINANCE_OPS, state).isNotEmpty() }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_SECTION_MANAGE,
            parentSection = NavSection.MANAGE,
            isTopLevelDestination = true,
            titleEn = "Manage",
            titleHi = "प्रबंधन",
            controllingModule = null,
            needsSchool = false,
            icon = Icons.Filled.Tune,
            testTag = "section_home_manage",
            canAccess = { true }
        ),

        // ==================== STUDENTS SECTION SUB-SCREENS ====================
        RouteInfo(
            route = AppRoutes.ROUTE_STUDENT_REGISTER,
            parentSection = NavSection.STUDENTS,
            isTopLevelDestination = false,
            titleEn = "Student Register",
            titleHi = "छात्र रजिस्टर",
            controllingModule = AppModule.STUDENTS,
            needsSchool = true,
            group = SectionCardGroup.STUDENTS_DIRECTORY,
            sortOrder = 10,
            icon = Icons.Default.Badge,
            testTag = "section_card_student_register",
            viewOnlyDescriptionEn = "View student register, profiles & ID cards",
            editDescriptionEn = "Add, edit, transport, siblings & ID cards",
            viewOnlyDescriptionHi = "छात्र सूची, प्रोफाइल व आईडी कार्ड देखें",
            editDescriptionHi = "छात्र जोड़ें/संपादित करें, परिवहन, भाई-बहन व आईडी कार्ड",
            canEditResolver = { it.canEditStudentRegister || it.canEdit(AppModule.STUDENTS) },
            canAccess = { it.canViewStudentRegister || it.canView(AppModule.STUDENTS) },
            statusBadge = { state, isHindi ->
                val activeCount = state.allStudents.count {
                    it.schoolId == state.activeSchool.id &&
                        StudentLifecycle.isActiveInSession(
                            student = it,
                            currentSession = state.filter.session,
                            studentDocId = state.studentDocIdFor(it.id),
                            certificates = state.schoolCertificates,
                            schoolDocId = state.activeSchoolDocId
                        )
                }
                if (activeCount > 0) p10Fmt(isHindi, "{0} सक्रिय", "{0} active", activeCount) to false else null
            }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_ENQUIRY,
            parentSection = NavSection.STUDENTS,
            isTopLevelDestination = false,
            titleEn = "Admission Enquiry",
            titleHi = "प्रवेश पूछताछ",
            controllingModule = AppModule.ENQUIRY,
            needsSchool = true,
            group = SectionCardGroup.STUDENTS_DIRECTORY,
            sortOrder = 20,
            icon = Icons.Default.ContactPhone,
            testTag = "section_card_enquiry",
            viewOnlyDescriptionEn = "View admission enquiries and follow-ups",
            editDescriptionEn = "Track leads, follow-ups, WhatsApp & admit",
            viewOnlyDescriptionHi = "प्रवेश पूछताछ व फॉलो-अप देखें",
            editDescriptionHi = "पूछताछ, फॉलो-अप, व्हाट्सएप व प्रवेश रूपांतरण",
            canEditResolver = { it.canEditEnquiry },
            canAccess = { it.canViewEnquiry },
            statusBadge = { state, isHindi ->
                val count = state.admissionEnquiries.count {
                    it.schoolId == state.activeSchoolDocId &&
                        it.status.name in setOf("NEW", "FOLLOW_UP", "INTERESTED")
                }
                if (count > 0) p10Fmt(isHindi, "{0} खुली", "{0} open", count) to false else null
            }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_BULK_IMPORT,
            parentSection = NavSection.STUDENTS,
            isTopLevelDestination = false,
            titleEn = "Bulk Student Import",
            titleHi = "बल्क छात्र इम्पोर्ट",
            controllingModule = AppModule.STUDENTS,
            needsSchool = true,
            group = SectionCardGroup.STUDENTS_DIRECTORY,
            sortOrder = 30,
            icon = Icons.Default.UploadFile,
            testTag = "section_card_bulk_import",
            viewOnlyDescriptionEn = "Import student lists via CSV or Excel",
            editDescriptionEn = "Import students from CSV or Excel (.xlsx)",
            viewOnlyDescriptionHi = "CSV या Excel से छात्र सूची इम्पोर्ट करें",
            editDescriptionHi = "CSV / Excel (.xlsx) से एक साथ छात्र जोड़ें",
            canEditResolver = { it.canUseBulkStudentImport },
            canAccess = { it.canUseBulkStudentImport }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_CERTIFICATES,
            parentSection = NavSection.STUDENTS,
            isTopLevelDestination = false,
            titleEn = "Certificates",
            titleHi = "प्रमाणपत्र",
            controllingModule = AppModule.CERTIFICATES,
            needsSchool = true,
            group = SectionCardGroup.STUDENTS_RECORDS,
            sortOrder = 40,
            icon = Icons.Default.Verified,
            testTag = "section_card_certificates",
            viewOnlyDescriptionEn = "View issued certificates register & PDFs",
            editDescriptionEn = "Issue TC, Bonafide & Character A4 PDFs",
            viewOnlyDescriptionHi = "जारी प्रमाणपत्र रजिस्टर व PDF देखें",
            editDescriptionHi = "TC, बोनाफाइड व चरित्र प्रमाणपत्र PDF बनाएँ",
            canEditResolver = { it.canEditCertificates },
            canAccess = { it.canViewCertificates }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_STUDENT_REMARKS,
            parentSection = NavSection.STUDENTS,
            isTopLevelDestination = false,
            titleEn = "Remarks & PTM",
            titleHi = "टिप्पणियाँ व PTM",
            controllingModule = AppModule.STUDENT_REMARKS,
            needsSchool = true,
            group = SectionCardGroup.STUDENTS_RECORDS,
            sortOrder = 50,
            icon = Icons.AutoMirrored.Filled.Assignment,
            testTag = "section_card_student_remarks",
            viewOnlyDescriptionEn = "View student remarks & parent meeting notes",
            editDescriptionEn = "Student remarks, follow-ups & Parent Meetings",
            viewOnlyDescriptionHi = "छात्र टिप्पणियाँ व PTM विवरण देखें",
            editDescriptionHi = "छात्र टिप्पणियाँ, फॉलो-अप व अभिभावक बैठक",
            canEditResolver = { it.canEdit(AppModule.STUDENT_REMARKS) },
            canAccess = { it.canOpenStudentRemarksModule }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_GATE_PASS,
            parentSection = NavSection.STUDENTS,
            isTopLevelDestination = false,
            titleEn = "Gate & Visitors",
            titleHi = "गेट पास व आगंतुक",
            controllingModule = AppModule.GATE,
            needsSchool = true,
            group = SectionCardGroup.STUDENTS_RECORDS,
            sortOrder = 60,
            icon = Icons.Default.Badge,
            testTag = "section_card_gate_pass",
            viewOnlyDescriptionEn = "View early leave passes & visitor register",
            editDescriptionEn = "A5 early leave pass, gate & visitor register",
            viewOnlyDescriptionHi = "गेट पास व आगंतुक रजिस्टर देखें",
            editDescriptionHi = "A5 छुट्टी पर्ची, गेट रजिस्टर व आगंतुक",
            canEditResolver = { it.canEditGateModule },
            canAccess = { it.canViewGateModule },
            statusBadge = { state, isHindi ->
                val inside = state.visitorEntries.count {
                    it.schoolId == state.activeSchoolDocId && it.timeOut.isBlank()
                }
                if (inside > 0) p10Fmt(isHindi, "{0} अंदर", "{0} inside", inside) to false else null
            }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_BIRTHDAYS,
            parentSection = NavSection.STUDENTS,
            isTopLevelDestination = false,
            titleEn = "Birthdays",
            titleHi = "जन्मदिन",
            controllingModule = AppModule.STUDENTS,
            needsSchool = true,
            group = SectionCardGroup.STUDENTS_RECORDS,
            sortOrder = 70,
            icon = Icons.Default.Cake,
            testTag = "section_card_birthdays",
            viewOnlyDescriptionEn = "View today & upcoming 7 days birthdays",
            editDescriptionEn = "Today & next 7 days, WhatsApp wishes & cards",
            viewOnlyDescriptionHi = "आज व अगले 7 दिनों के जन्मदिन देखें",
            editDescriptionHi = "आज व अगले 7 दिन, व्हाट्सएप बधाई व कार्ड",
            canEditResolver = { it.canEdit(AppModule.STUDENTS) || it.canEdit(AppModule.CLASS_DIARY) },
            canAccess = { it.canViewBirthdays }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_SESSION_PROMOTION,
            parentSection = NavSection.STUDENTS,
            isTopLevelDestination = false,
            titleEn = "Session & Promotion",
            titleHi = "नया सत्र व प्रमोशन",
            controllingModule = AppModule.SESSION_PROMOTION,
            needsSchool = true,
            group = SectionCardGroup.STUDENTS_RECORDS,
            sortOrder = 80,
            icon = Icons.Default.School,
            testTag = "section_card_session_promotion",
            viewOnlyDescriptionEn = "View promotion register & alumni history",
            editDescriptionEn = "Start new session, promote students & alumni",
            viewOnlyDescriptionHi = "प्रमोशन रजिस्टर व पूर्व छात्र रिकॉर्ड देखें",
            editDescriptionHi = "नया सत्र, कक्षा प्रोन्नति व पूर्व छात्र इतिहास",
            canEditResolver = { it.canEditSessionPromotion },
            canAccess = { it.canViewSessionPromotion }
        ),

        // ==================== ACADEMICS SECTION SUB-SCREENS ====================
        RouteInfo(
            route = AppRoutes.ROUTE_MARKS,
            parentSection = NavSection.ACADEMICS,
            isTopLevelDestination = false,
            titleEn = "Marks Entry",
            titleHi = "अंक प्रविष्टि",
            controllingModule = AppModule.MARKS,
            needsSchool = true,
            group = SectionCardGroup.ACADEMICS_EXAMS,
            sortOrder = 10,
            icon = Icons.Default.EditNote,
            testTag = "section_card_marks",
            viewOnlyDescriptionEn = "View entered marks (IA 10, UT 30, Exam 60)",
            editDescriptionEn = "Enter marks: IA 10, UT 30, Exam 60",
            viewOnlyDescriptionHi = "दर्ज अंक देखें (IA 10, UT 30, परीक्षा 60)",
            editDescriptionHi = "अंक दर्ज करें: IA 10, UT 30, परीक्षा 60",
            canAccess = { it.canView(AppModule.MARKS) },
            statusBadge = { state, isHindi ->
                if (state.marksCompletionPercent > 0) p10Fmt(isHindi, "{0}% पूर्ण", "{0}% done", state.marksCompletionPercent) to false else null
            }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_PENDING_MARKS,
            parentSection = NavSection.ACADEMICS,
            isTopLevelDestination = false,
            titleEn = "Pending Marks",
            titleHi = "बकाया अंक",
            controllingModule = AppModule.MARKS,
            needsSchool = true,
            group = SectionCardGroup.ACADEMICS_EXAMS,
            sortOrder = 20,
            icon = Icons.Default.AssignmentLate,
            testTag = "section_card_pending_marks",
            viewOnlyDescriptionEn = "View pending mark sheets by exam & class",
            editDescriptionEn = "Incomplete mark sheets by exam & reminders",
            viewOnlyDescriptionHi = "परीक्षा के अनुसार बकाया अंक सूची देखें",
            editDescriptionHi = "परीक्षा के अनुसार अधूरे अंक व अनुस्मारक",
            canAccess = { it.canView(AppModule.MARKS) }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_COSCHOLASTIC,
            parentSection = NavSection.ACADEMICS,
            isTopLevelDestination = false,
            titleEn = "Co-Scholastic",
            titleHi = "सह-शैक्षिक ग्रेड",
            controllingModule = AppModule.CO_SCHOLASTIC,
            needsSchool = true,
            group = SectionCardGroup.ACADEMICS_EXAMS,
            sortOrder = 30,
            icon = Icons.Default.FactCheck,
            testTag = "section_card_coscholastic",
            viewOnlyDescriptionEn = "View co-scholastic grades & attendance",
            editDescriptionEn = "Co-scholastic grades, traits & attendance",
            viewOnlyDescriptionHi = "सह-शैक्षिक ग्रेड व उपस्थिति देखें",
            editDescriptionHi = "सह-शैक्षिक ग्रेड व उपस्थिति दर्ज करें",
            canAccess = { it.canView(AppModule.CO_SCHOLASTIC) }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_EXAMS,
            parentSection = NavSection.ACADEMICS,
            isTopLevelDestination = false,
            titleEn = "Exams & Admit Cards",
            titleHi = "परीक्षा व प्रवेश पत्र",
            controllingModule = AppModule.EXAMS,
            needsSchool = true,
            group = SectionCardGroup.ACADEMICS_EXAMS,
            sortOrder = 40,
            icon = Icons.Default.EventNote,
            testTag = "section_card_exams",
            viewOnlyDescriptionEn = "View exam schedule, seating & admit cards",
            editDescriptionEn = "Schedule, rooms, seating, duties & admit PDF",
            viewOnlyDescriptionHi = "परीक्षा समय-सारिणी व प्रवेश पत्र देखें",
            editDescriptionHi = "परीक्षा कार्यक्रम, कक्ष, ड्यूटी व प्रवेश पत्र PDF",
            canEditResolver = { it.canEditExams },
            canAccess = { it.canViewExams }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_MY_EXAM_DUTIES,
            parentSection = NavSection.ACADEMICS,
            isTopLevelDestination = false,
            titleEn = "My Exam Duties",
            titleHi = "मेरी परीक्षा ड्यूटी",
            controllingModule = null,
            needsSchool = false,
            group = SectionCardGroup.ACADEMICS_EXAMS,
            sortOrder = 45,
            icon = Icons.Default.AssignmentInd,
            testTag = "section_card_my_exam_duties",
            viewOnlyDescriptionEn = "View your assigned invigilation room & timings",
            editDescriptionEn = "View your assigned invigilation room & timings",
            viewOnlyDescriptionHi = "अपनी कक्ष निरीक्षक ड्यूटी व समय देखें",
            editDescriptionHi = "अपनी कक्ष निरीक्षक ड्यूटी व समय देखें",
            canEditResolver = { false },
            canAccess = { state ->
                state.currentMember?.orgRole == OrgRole.TEACHER ||
                    state.resolveOwnLinkedTeacher() != null ||
                    state.ownExamDuties.isNotEmpty()
            },
            statusBadge = { state, isHindi ->
                if (state.ownExamDuties.isNotEmpty()) {
                    p10Fmt(isHindi, "{0} ड्यूटी", "{0} duty", state.ownExamDuties.size) to false
                } else null
            }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_REPORTS,
            parentSection = NavSection.ACADEMICS,
            isTopLevelDestination = false,
            titleEn = "Report Cards (A4 PDF)",
            titleHi = "रिपोर्ट कार्ड (A4 PDF)",
            controllingModule = AppModule.REPORTS,
            needsSchool = true,
            group = SectionCardGroup.ACADEMICS_REPORTS,
            sortOrder = 50,
            icon = Icons.Default.Description,
            testTag = "section_card_reports",
            viewOnlyDescriptionEn = "Preview and export UT, Half-Yearly & Annual PDFs",
            editDescriptionEn = "UT slips, Half-Yearly, Annual & class ZIP",
            viewOnlyDescriptionHi = "UT, अर्धवार्षिक व वार्षिक PDF देखें",
            editDescriptionHi = "रिपोर्ट कार्ड, स्लिप्स व कक्षा ZIP निर्यात करें",
            canAccess = { it.canView(AppModule.REPORTS) }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_MARKSHEET_REGISTER,
            parentSection = NavSection.ACADEMICS,
            isTopLevelDestination = false,
            titleEn = "Marksheet Register",
            titleHi = "मार्कशीट रजिस्टर",
            controllingModule = AppModule.REPORTS,
            needsSchool = true,
            group = SectionCardGroup.ACADEMICS_REPORTS,
            sortOrder = 55,
            icon = Icons.Default.Verified,
            testTag = "section_card_marksheet_register",
            viewOnlyDescriptionEn = "Issued marksheet serials, snapshots, cancel & re-issue",
            editDescriptionEn = "Issued marksheet serials, snapshots, cancel & re-issue",
            viewOnlyDescriptionHi = "जारी मार्कशीट सीरियल, स्नैपशॉट, रद्द व दोबारा जारी",
            editDescriptionHi = "जारी मार्कशीट सीरियल, स्नैपशॉट, रद्द व दोबारा जारी",
            canEditResolver = { it.canAccessMarksheetRegister },
            canAccess = { it.canAccessMarksheetRegister }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_RESULT_ANALYSIS,
            parentSection = NavSection.ACADEMICS,
            isTopLevelDestination = false,
            titleEn = "Result Analysis",
            titleHi = "रिज़ल्ट विश्लेषण",
            controllingModule = AppModule.RESULT_ANALYSIS,
            needsSchool = true,
            group = SectionCardGroup.ACADEMICS_REPORTS,
            sortOrder = 60,
            icon = Icons.Default.Analytics,
            testTag = "section_card_result_analysis",
            viewOnlyDescriptionEn = "Toppers, subject averages, weak students & PDF",
            editDescriptionEn = "Toppers, subject averages, weak students & PDF",
            viewOnlyDescriptionHi = "टॉपर्स, विषय औसत, कमज़ोर छात्र व PDF",
            editDescriptionHi = "टॉपर्स, विषय औसत, कमज़ोर छात्र व PDF",
            canEditResolver = { false },
            canAccess = { it.canViewResultAnalysis }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_STUDENT_ATTENDANCE,
            parentSection = NavSection.ACADEMICS,
            isTopLevelDestination = false,
            titleEn = "Student Attendance",
            titleHi = "छात्र उपस्थिति",
            controllingModule = AppModule.ATTENDANCE,
            needsSchool = true,
            group = SectionCardGroup.ACADEMICS_DAILY,
            sortOrder = 70,
            icon = Icons.Default.FactCheck,
            testTag = "section_card_student_attendance",
            viewOnlyDescriptionEn = "View daily attendance, calendar & PDF reports",
            editDescriptionEn = "Mark daily roll, calendar & monthly PDF",
            viewOnlyDescriptionHi = "दैनिक उपस्थिति व मासिक रिपोर्ट देखें",
            editDescriptionHi = "दैनिक हाज़िरी दर्ज करें व PDF निकालें",
            canEditResolver = { it.canEdit(AppModule.ATTENDANCE) || (it.effectiveOwnTeacherScope?.classTeacherSections?.isNotEmpty() == true) },
            canAccess = { it.canAccessStudentAttendance }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_TIMETABLE,
            parentSection = NavSection.ACADEMICS,
            isTopLevelDestination = false,
            titleEn = "Timetable & Substitutions",
            titleHi = "समय-सारिणी व प्रतिस्थापन",
            controllingModule = AppModule.TIMETABLE,
            needsSchool = true,
            group = SectionCardGroup.ACADEMICS_DAILY,
            sortOrder = 80,
            icon = Icons.Default.CalendarMonth,
            testTag = "section_card_timetable",
            viewOnlyDescriptionEn = "View class/teacher schedules, leaves & A4 PDF",
            editDescriptionEn = "Edit schedules, clashes, substitutions & PDF",
            viewOnlyDescriptionHi = "कक्षा व शिक्षक समय-सारिणी देखें",
            editDescriptionHi = "समय-सारिणी, टकराव, प्रतिस्थापन व PDF",
            canAccess = { it.canView(AppModule.TIMETABLE) },
            statusBadge = { state, isHindi ->
                val clashes = state.timetableClashes().size
                if (clashes > 0) p10Fmt(isHindi, "{0} टकराव", "{0} clash", clashes) to true else null
            }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_CURRICULUM,
            parentSection = NavSection.ACADEMICS,
            isTopLevelDestination = false,
            titleEn = "Curriculum & Syllabus",
            titleHi = "पाठ्यक्रम व सिलेबस",
            controllingModule = AppModule.MARKS,
            needsSchool = true,
            group = SectionCardGroup.ACADEMICS_DAILY,
            sortOrder = 85,
            icon = Icons.Default.MenuBook,
            testTag = "section_card_curriculum",
            viewOnlyDescriptionEn = "Track class & subject syllabus progress & PDF",
            editDescriptionEn = "Syllabus plans, CSV import, pace dashboard & PDF",
            viewOnlyDescriptionHi = "कक्षा व विषय सिलेबस प्रगति व PDF देखें",
            editDescriptionHi = "सिलेबस योजना, CSV इम्पोर्ट, प्रगति डैशबोर्ड व PDF",
            canEditResolver = { it.canManageCurriculum },
            canAccess = { it.canAccessCurriculum }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_LIBRARY,
            parentSection = NavSection.ACADEMICS,
            isTopLevelDestination = false,
            titleEn = "Library",
            titleHi = "पुस्तकालय",
            controllingModule = AppModule.STOCK,
            needsSchool = true,
            group = SectionCardGroup.ACADEMICS_DAILY,
            sortOrder = 87,
            icon = Icons.Default.LocalLibrary,
            testTag = "section_card_library",
            viewOnlyDescriptionEn = "Browse books, overdue alerts & library reports",
            editDescriptionEn = "Catalog, CSV import, issue/return, fines & reports",
            viewOnlyDescriptionHi = "पुस्तक सूची, अतिदेय अलर्ट व पुस्तकालय रिपोर्ट देखें",
            editDescriptionHi = "पुस्तक सूची, CSV इम्पोर्ट, जारी/वापसी, जुर्माना व रिपोर्ट",
            canEditResolver = { it.canManageLibrary },
            canAccess = { it.canViewLibrary },
            statusBadge = { state, isHindi ->
                val ov = state.libraryHubSummary().overdueCount
                if (ov > 0) p10Fmt(isHindi, "{0} विलंबित", "{0} overdue", ov) to true else null
            }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_CLASS_DIARY,
            parentSection = NavSection.ACADEMICS,
            isTopLevelDestination = false,
            titleEn = "Class Diary",
            titleHi = "कक्षा डायरी",
            controllingModule = AppModule.CLASS_DIARY,
            needsSchool = true,
            group = SectionCardGroup.ACADEMICS_DAILY,
            sortOrder = 90,
            icon = Icons.Default.MenuBook,
            testTag = "section_card_class_diary",
            viewOnlyDescriptionEn = "View classwork, homework & weekly PDF",
            editDescriptionEn = "Classwork, homework, share & weekly PDF",
            viewOnlyDescriptionHi = "कक्षा कार्य, गृहकार्य व साप्ताहिक PDF देखें",
            editDescriptionHi = "कक्षा कार्य, गृहकार्य, व्हाट्सएप व साप्ताहिक PDF",
            canEditResolver = { it.canEdit(AppModule.CLASS_DIARY) || it.resolveOwnLinkedTeacher() != null },
            canAccess = { it.canViewClassDiary }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_TEACHER_ATTENDANCE,
            parentSection = NavSection.ACADEMICS,
            isTopLevelDestination = false,
            titleEn = "Staff Attendance",
            titleHi = "स्टाफ़ उपस्थिति",
            controllingModule = AppModule.TIMETABLE,
            needsSchool = true,
            group = SectionCardGroup.ACADEMICS_DAILY,
            sortOrder = 100,
            icon = Icons.Default.HowToReg,
            testTag = "section_card_teacher_attendance",
            viewOnlyDescriptionEn = "View daily staff attendance & monthly sheet",
            editDescriptionEn = "Daily staff roll, monthly register & A4 PDF",
            viewOnlyDescriptionHi = "दैनिक स्टाफ़ उपस्थिति व मासिक शीट देखें",
            editDescriptionHi = "दैनिक स्टाफ़ हाज़िरी व A4 PDF",
            canEditResolver = { it.canEdit(AppModule.TIMETABLE) },
            canAccess = { it.canView(AppModule.TIMETABLE) }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_TEACHERS,
            parentSection = NavSection.ACADEMICS,
            isTopLevelDestination = false,
            titleEn = "Teachers & Setup",
            titleHi = "शिक्षक व असाइनमेंट",
            controllingModule = AppModule.TEACHERS,
            needsSchool = true,
            group = SectionCardGroup.ACADEMICS_DAILY,
            sortOrder = 110,
            icon = Icons.Default.School,
            testTag = "section_card_teachers",
            viewOnlyDescriptionEn = "View teacher profiles, periods & subject load",
            editDescriptionEn = "Teachers, period structure & class assignments",
            viewOnlyDescriptionHi = "शिक्षक प्रोफाइल, पीरियड व विषय भार देखें",
            editDescriptionHi = "शिक्षक, पीरियड संरचना व कक्षा असाइनमेंट",
            canAccess = { it.canView(AppModule.TEACHERS) },
            statusBadge = { state, isHindi ->
                val count = state.teachers.count { it.active }
                if (count > 0) p10Fmt(isHindi, "{0} सक्रिय", "{0} active", count) to false else null
            }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_WORKLOAD_REPORT,
            parentSection = NavSection.ACADEMICS,
            isTopLevelDestination = false,
            titleEn = "Workload Report",
            titleHi = "कार्यभार रिपोर्ट",
            controllingModule = AppModule.TIMETABLE,
            needsSchool = true,
            group = SectionCardGroup.ACADEMICS_DAILY,
            sortOrder = 120,
            icon = Icons.Default.Assessment,
            testTag = "section_card_workload_report",
            viewOnlyDescriptionEn = "Teacher periods, substitutions, PDF & CSV",
            editDescriptionEn = "Teacher periods, substitutions, PDF & CSV",
            viewOnlyDescriptionHi = "शिक्षक पीरियड, प्रतिस्थापन, PDF व CSV",
            editDescriptionHi = "शिक्षक पीरियड, प्रतिस्थापन, PDF व CSV",
            canEditResolver = { false },
            canAccess = { it.canView(AppModule.TIMETABLE) || it.canView(AppModule.TEACHERS) }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_TEACHER_PROFILE,
            parentSection = NavSection.ACADEMICS,
            isTopLevelDestination = false,
            titleEn = "My Teacher Profile",
            titleHi = "मेरा शिक्षक प्रोफाइल",
            controllingModule = null,
            needsSchool = false,
            group = SectionCardGroup.ACADEMICS_DAILY,
            sortOrder = 130,
            icon = Icons.Default.Person,
            testTag = "section_card_teacher_profile",
            viewOnlyDescriptionEn = "View or update your photo, contact & subjects",
            editDescriptionEn = "Update your photo, phone, classes & subjects",
            viewOnlyDescriptionHi = "अपना फोटो, मोबाइल, विषय व कक्षा अपडेट करें",
            editDescriptionHi = "अपना फोटो, मोबाइल, विषय व कक्षा अपडेट करें",
            canEditResolver = { true },
            canAccess = { state ->
                state.currentMember?.orgRole == OrgRole.TEACHER ||
                    state.resolveOwnLinkedTeacher() != null
            }
        ),

        // ==================== FINANCE & OPS SECTION SUB-SCREENS ====================
        RouteInfo(
            route = AppRoutes.ROUTE_FEE_MANAGEMENT,
            parentSection = NavSection.FINANCE_OPS,
            isTopLevelDestination = false,
            titleEn = "Fee Management",
            titleHi = "शुल्क प्रबंधन",
            controllingModule = AppModule.FEES,
            needsSchool = true,
            group = SectionCardGroup.FINANCE_ACCOUNTS,
            sortOrder = 10,
            icon = Icons.Default.AccountBalanceWallet,
            testTag = "section_card_fee_management",
            viewOnlyDescriptionEn = "View fee accounts, dues & receipt reports",
            editDescriptionEn = "Collect fees, receipts, structure & send queue",
            viewOnlyDescriptionHi = "शुल्क खाते, बकाया व रसीद रिपोर्ट देखें",
            editDescriptionHi = "शुल्क संग्रह, रसीद, बकाया व संदेश कतार",
            canEditResolver = { it.canEditFees },
            canAccess = { it.canViewFees }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_FEE_REGISTER,
            parentSection = NavSection.FINANCE_OPS,
            isTopLevelDestination = false,
            titleEn = "Fee Register",
            titleHi = "शुल्क रजिस्टर",
            controllingModule = AppModule.FEES,
            needsSchool = true,
            group = SectionCardGroup.FINANCE_ACCOUNTS,
            sortOrder = 15,
            icon = Icons.Default.Description,
            testTag = "section_card_fee_register",
            viewOnlyDescriptionEn = "Search all fee receipts, filters, totals & PDF reprint",
            editDescriptionEn = "Search all fee receipts, filters, totals & PDF reprint",
            viewOnlyDescriptionHi = "सभी शुल्क रसीदें खोजें, फ़िल्टर, कुल योग व PDF प्रिंट",
            editDescriptionHi = "सभी शुल्क रसीदें खोजें, फ़िल्टर, कुल योग व PDF प्रिंट",
            canEditResolver = { it.canEditFees },
            canAccess = { it.canViewFees }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_FEE_POLICY_RULES,
            parentSection = NavSection.FINANCE_OPS,
            isTopLevelDestination = false,
            titleEn = "Fee Rules & Policy",
            titleHi = "फ़ीस नियम",
            controllingModule = AppModule.FEES,
            needsSchool = true,
            group = SectionCardGroup.FINANCE_ACCOUNTS,
            sortOrder = 18,
            icon = Icons.Default.Tune,
            testTag = "section_card_fee_policy_rules",
            viewOnlyDescriptionEn = "View late fine, installments, sibling, scholarship & admission rules",
            editDescriptionEn = "Configure late fine, installments, sibling, scholarship & admission fees",
            viewOnlyDescriptionHi = "विलंब शुल्क, किस्तें, भाई-बहन, छात्रवृत्ति व प्रवेश नियम देखें",
            editDescriptionHi = "विलंब शुल्क, किस्तें, भाई-बहन छूट, छात्रवृत्ति व प्रवेश शुल्क सेट करें",
            canEditResolver = { it.canEditFeePolicy },
            canAccess = { it.canViewFees || it.canView(AppModule.SETTINGS) || it.isAdmin },
            statusBadge = { state, isHindi ->
                val policy = state.feePolicyForSchool(state.activeSchoolDocId)
                if (policy.isAllOff) null else p10Label(isHindi, "सक्रिय", "Active") to false
            }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_CASH_BOOK,
            parentSection = NavSection.FINANCE_OPS,
            isTopLevelDestination = false,
            titleEn = "Cash Book",
            titleHi = "रोकड़ बही",
            controllingModule = AppModule.CASH_BOOK,
            needsSchool = true,
            group = SectionCardGroup.FINANCE_ACCOUNTS,
            sortOrder = 20,
            icon = Icons.Default.AccountBalance,
            testTag = "section_card_cash_book",
            viewOnlyDescriptionEn = "View day book, fee income & closing reports",
            editDescriptionEn = "Expenses, fee income, day closing & PDF",
            viewOnlyDescriptionHi = "दैनिक रोकड़ बही व रिपोर्ट देखें",
            editDescriptionHi = "खर्च, शुल्क आय, दैनिक बंद व PDF",
            canEditResolver = { it.canEditCashBook },
            canAccess = { it.canViewCashBook }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_SALARY,
            parentSection = NavSection.FINANCE_OPS,
            isTopLevelDestination = false,
            titleEn = "Staff Salary",
            titleHi = "स्टाफ़ वेतन",
            controllingModule = AppModule.SALARY,
            needsSchool = true,
            group = SectionCardGroup.FINANCE_ACCOUNTS,
            sortOrder = 30,
            icon = Icons.Default.Payments,
            testTag = "section_card_salary",
            viewOnlyDescriptionEn = "View salary sheet, deductions & pay slips",
            editDescriptionEn = "Salary setup, monthly sheet, advances & slips",
            viewOnlyDescriptionHi = "वेतन शीट, कटौती व वेतन पर्ची देखें",
            editDescriptionHi = "वेतन सेटअप, मासिक शीट, अग्रिम व पर्ची",
            canEditResolver = { it.canEditSalary },
            canAccess = { it.canViewSalary }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_TRANSPORT,
            parentSection = NavSection.FINANCE_OPS,
            isTopLevelDestination = false,
            titleEn = "Transport",
            titleHi = "परिवहन",
            controllingModule = AppModule.TRANSPORT,
            needsSchool = true,
            group = SectionCardGroup.FINANCE_OPS,
            sortOrder = 40,
            icon = Icons.Default.DirectionsBus,
            testTag = "section_card_transport",
            viewOnlyDescriptionEn = "View routes, vehicles & student assignments",
            editDescriptionEn = "Routes, stops, vehicle docs & driver list",
            viewOnlyDescriptionHi = "रूट, वाहन व छात्र परिवहन सूची देखें",
            editDescriptionHi = "रूट, स्टॉप, वाहन कागज़ात व ड्राइवर सूची",
            canEditResolver = { it.canEditTransport },
            canAccess = { it.canViewTransport },
            statusBadge = { state, isHindi ->
                val activeRoutes = state.transportRoutes.count {
                    it.schoolId == state.activeSchoolDocId && it.active
                }
                if (activeRoutes > 0) p10Fmt(isHindi, "{0} रूट", "{0} routes", activeRoutes) to false else null
            }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_STOCK,
            parentSection = NavSection.FINANCE_OPS,
            isTopLevelDestination = false,
            titleEn = "Stock & Inventory",
            titleHi = "स्टॉक व सामग्री",
            controllingModule = AppModule.STOCK,
            needsSchool = true,
            group = SectionCardGroup.FINANCE_OPS,
            sortOrder = 50,
            icon = Icons.Default.Inventory2,
            testTag = "section_card_stock",
            viewOnlyDescriptionEn = "View stock summary & inventory PDF",
            editDescriptionEn = "Purchases, sales, issues & low-stock alerts",
            viewOnlyDescriptionHi = "स्टॉक सारांश व PDF देखें",
            editDescriptionHi = "खरीद, बिक्री व कम स्टॉक चेतावनी",
            canEditResolver = { it.canEditStock },
            canAccess = { it.canViewStock },
            statusBadge = { state, isHindi ->
                val lowCount = state.lowStockCountForSchool()
                if (lowCount > 0) p10Fmt(isHindi, "{0} कम", "{0} low", lowCount) to true else null
            }
        ),

        // ==================== MANAGE SECTION SUB-SCREENS ====================
        RouteInfo(
            route = AppRoutes.ROUTE_MEMBERS,
            parentSection = NavSection.MANAGE,
            isTopLevelDestination = false,
            titleEn = "Members & Access",
            titleHi = "सदस्य व अनुमतियाँ",
            controllingModule = AppModule.MEMBERS,
            needsSchool = false,
            group = SectionCardGroup.MANAGE_ORG,
            sortOrder = 10,
            icon = Icons.Default.AdminPanelSettings,
            testTag = "section_card_members",
            viewOnlyDescriptionEn = "View member directory & role permissions",
            editDescriptionEn = "Approve join requests, invites, roles & logs",
            viewOnlyDescriptionHi = "सदस्य सूची व भूमिका अनुमतियाँ देखें",
            editDescriptionHi = "अनुरोध स्वीकृति, आमंत्रण कोड व भूमिकाएँ",
            canEditResolver = { it.canManageMembers() },
            canAccess = { it.canView(AppModule.MEMBERS) || it.isAdmin },
            statusBadge = { state, isHindi ->
                if (state.pendingJoinRequestCount > 0) {
                    p10Fmt(isHindi, "{0} लंबित", "{0} pending", state.pendingJoinRequestCount) to true
                } else {
                    val active = state.orgMembers.count { it.status == "active" }
                    if (active > 0) p10Fmt(isHindi, "{0} सदस्य", "{0} members", active) to false else null
                }
            }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_SCHOOLS,
            parentSection = NavSection.MANAGE,
            isTopLevelDestination = false,
            titleEn = "Schools & Classes",
            titleHi = "स्कूल व कक्षाएँ",
            controllingModule = AppModule.SETTINGS,
            needsSchool = false,
            group = SectionCardGroup.MANAGE_ORG,
            sortOrder = 20,
            icon = Icons.Default.Apartment,
            testTag = "section_card_schools",
            viewOnlyDescriptionEn = "Manage school branches, logos & classes",
            editDescriptionEn = "Branches, logos, contact info & class setup",
            viewOnlyDescriptionHi = "स्कूल शाखाएँ, लोगो व कक्षाएँ",
            editDescriptionHi = "शाखाएँ, लोगो, संपर्क व कक्षा सेटअप",
            canEditResolver = { it.canEdit(AppModule.SETTINGS) },
            canAccess = { it.canEdit(AppModule.SETTINGS) },
            statusBadge = { state, isHindi ->
                p10Fmt(isHindi, "{0} सक्रिय", "{0} active", state.activeSchools.size) to false
            }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_SETTINGS,
            parentSection = NavSection.MANAGE,
            isTopLevelDestination = false,
            titleEn = "Settings & Account",
            titleHi = "सेटिंग्स व खाता",
            controllingModule = AppModule.SETTINGS,
            needsSchool = false,
            group = SectionCardGroup.MANAGE_ORG,
            sortOrder = 30,
            icon = Icons.Default.Settings,
            testTag = "section_card_settings",
            viewOnlyDescriptionEn = "Appearance, account, org switch & privacy",
            editDescriptionEn = "Sessions, pass %, subjects, theme & JSON backup",
            viewOnlyDescriptionHi = "थीम, खाता, संगठन बदलें व गोपनीयता",
            editDescriptionHi = "सत्र, उत्तीर्ण %, विषय, थीम व JSON बैकअप",
            canEditResolver = { it.canEdit(AppModule.SETTINGS) },
            canAccess = { true }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_SCHOOL_SUBSCRIPTION,
            parentSection = NavSection.MANAGE,
            isTopLevelDestination = false,
            titleEn = "School Plans",
            titleHi = "स्कूल प्लान",
            controllingModule = null,
            needsSchool = false,
            group = SectionCardGroup.MANAGE_DATA,
            sortOrder = 40,
            icon = Icons.Default.WorkspacePremium,
            testTag = "section_card_subscription",
            viewOnlyDescriptionEn = "Ask your school owner to manage the school plan",
            editDescriptionEn = "Set C school plans, active child count & limits",
            viewOnlyDescriptionHi = "स्कूल प्लान देखने के लिए ओनर से कहें",
            editDescriptionHi = "स्कूल प्लान, सक्रिय बच्चे व सीमा प्रबंधन",
            canEditResolver = { it.isOwner },
            canAccess = { true }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_BACKUP_EXPORT,
            parentSection = NavSection.MANAGE,
            isTopLevelDestination = false,
            titleEn = "Backup & Export (ZIP)",
            titleHi = "बैकअप व निर्यात (ZIP)",
            controllingModule = AppModule.SETTINGS,
            needsSchool = false,
            group = SectionCardGroup.MANAGE_DATA,
            sortOrder = 50,
            icon = Icons.Default.Backup,
            testTag = "section_card_backup_export",
            viewOnlyDescriptionEn = "Export full organisation ZIP backup",
            editDescriptionEn = "Full JSON / CSV ZIP backup & restore history",
            viewOnlyDescriptionHi = "संगठन डेटा ZIP बैकअप निर्यात करें",
            editDescriptionHi = "पूर्ण JSON / CSV ZIP बैकअप व इतिहास",
            canEditResolver = { it.canUseBackupExport },
            canAccess = { it.canUseBackupExport },
            statusBadge = { state, isHindi ->
                val status = state.backupReminderStatus
                if (status.isOverdue30Days) {
                    p10Label(isHindi, "विलंबित", "Overdue") to true
                } else {
                    null
                }
            }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_UDISE_EXPORT,
            parentSection = NavSection.MANAGE,
            isTopLevelDestination = false,
            titleEn = "UDISE+ Export",
            titleHi = "UDISE+ निर्यात",
            controllingModule = AppModule.STUDENTS,
            needsSchool = true,
            group = SectionCardGroup.MANAGE_DATA,
            sortOrder = 55,
            icon = Icons.Default.TableView,
            testTag = "section_card_udise_export",
            viewOnlyDescriptionEn = "Validate & export UDISE+ student CSV",
            editDescriptionEn = "Validate 12 mandatory fields, check duplicates & export UDISE+ CSV",
            viewOnlyDescriptionHi = "UDISE+ छात्र CSV सत्यापन व निर्यात",
            editDescriptionHi = "12 अनिवार्य फ़ील्ड जाँच, डुप्लिकेट व UDISE+ CSV निर्यात",
            canEditResolver = { it.isOwner || it.canEditStudentRegister || it.canEdit(AppModule.STUDENTS) },
            canAccess = { it.isOwner || it.canEditStudentRegister || it.canEdit(AppModule.STUDENTS) }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_PRIVACY_DATA_HUB,
            parentSection = NavSection.MANAGE,
            isTopLevelDestination = false,
            titleEn = "Privacy & Data",
            titleHi = "गोपनीयता और डेटा",
            controllingModule = AppModule.SETTINGS,
            needsSchool = true,
            group = SectionCardGroup.MANAGE_DATA,
            sortOrder = 58,
            icon = Icons.Default.AdminPanelSettings,
            testTag = "section_card_privacy_data_hub",
            viewOnlyDescriptionEn = "Privacy notice, consent register, data requests & incident log",
            editDescriptionEn = "DPDP privacy notice, consent register, data requests, retention & incident log",
            viewOnlyDescriptionHi = "गोपनीयता सूचना, सहमति रजिस्टर, अनुरोध व घटना लॉग",
            editDescriptionHi = "DPDP गोपनीयता सूचना, सहमति रजिस्टर, डेटा अनुरोध, अवधि व घटना लॉग",
            canEditResolver = { it.canManagePrivacyHub },
            canAccess = { it.canManagePrivacyHub }
        ),
        // ==================== SETTINGS GROUP SUB-ROUTES (8) ====================
        RouteInfo(
            route = AppRoutes.ROUTE_SETTINGS_SCHOOL_PROFILE,
            parentSection = NavSection.MANAGE,
            isTopLevelDestination = false,
            titleEn = "School Profile",
            titleHi = "स्कूल प्रोफाइल",
            controllingModule = AppModule.SETTINGS,
            needsSchool = false,
            showOnSectionHome = false,
            icon = Icons.Default.Apartment,
            testTag = "route_settings_school_profile",
            canEditResolver = { SettingsGroupId.SCHOOL_PROFILE.canEdit(it) },
            canAccess = { SettingsGroupId.SCHOOL_PROFILE.canAccess(it) }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_SETTINGS_ACADEMIC_YEAR,
            parentSection = NavSection.MANAGE,
            isTopLevelDestination = false,
            titleEn = "Academic Year",
            titleHi = "शैक्षणिक सत्र",
            controllingModule = AppModule.SETTINGS,
            needsSchool = false,
            showOnSectionHome = false,
            icon = Icons.Default.CalendarMonth,
            testTag = "route_settings_academic_year",
            canEditResolver = { SettingsGroupId.ACADEMIC_YEAR.canEdit(it) },
            canAccess = { SettingsGroupId.ACADEMIC_YEAR.canAccess(it) }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_SETTINGS_CLASSES_SUBJECTS,
            parentSection = NavSection.MANAGE,
            isTopLevelDestination = false,
            titleEn = "Classes & Subjects",
            titleHi = "कक्षाएँ व विषय",
            controllingModule = AppModule.SETTINGS,
            needsSchool = false,
            showOnSectionHome = false,
            icon = Icons.Default.MenuBook,
            testTag = "route_settings_classes_subjects",
            canEditResolver = { SettingsGroupId.CLASSES_SUBJECTS.canEdit(it) },
            canAccess = { SettingsGroupId.CLASSES_SUBJECTS.canAccess(it) }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_SETTINGS_MEMBERS,
            parentSection = NavSection.MANAGE,
            isTopLevelDestination = false,
            titleEn = "Members & Permissions",
            titleHi = "सदस्य व अनुमतियाँ",
            controllingModule = AppModule.MEMBERS,
            needsSchool = false,
            showOnSectionHome = false,
            icon = Icons.Default.AdminPanelSettings,
            testTag = "route_settings_members_permissions",
            canEditResolver = { SettingsGroupId.MEMBERS_PERMISSIONS.canEdit(it) },
            canAccess = { SettingsGroupId.MEMBERS_PERMISSIONS.canAccess(it) }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_SETTINGS_FEES_MONEY,
            parentSection = NavSection.MANAGE,
            isTopLevelDestination = false,
            titleEn = "Fees, Money & Transport",
            titleHi = "शुल्क, रोकड़ व परिवहन",
            controllingModule = AppModule.FEES,
            needsSchool = false,
            showOnSectionHome = false,
            icon = Icons.Default.AccountBalanceWallet,
            testTag = "route_settings_fees_money",
            canEditResolver = { SettingsGroupId.FEES_MONEY_TRANSPORT.canEdit(it) },
            canAccess = { SettingsGroupId.FEES_MONEY_TRANSPORT.canAccess(it) }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_SETTINGS_EXAMS_REPORTS,
            parentSection = NavSection.MANAGE,
            isTopLevelDestination = false,
            titleEn = "Exams, Attendance & Reports",
            titleHi = "परीक्षा, उपस्थिति व रिपोर्ट",
            controllingModule = AppModule.SETTINGS,
            needsSchool = false,
            showOnSectionHome = false,
            icon = Icons.Default.Assessment,
            testTag = "route_settings_exams_reports",
            canEditResolver = { SettingsGroupId.EXAMS_ATTENDANCE_REPORTS.canEdit(it) },
            canAccess = { SettingsGroupId.EXAMS_ATTENDANCE_REPORTS.canAccess(it) }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_SETTINGS_APPEARANCE,
            parentSection = NavSection.MANAGE,
            isTopLevelDestination = false,
            titleEn = "Appearance & Language",
            titleHi = "दिखावट व भाषा",
            controllingModule = null,
            needsSchool = false,
            showOnSectionHome = false,
            icon = Icons.Default.Palette,
            testTag = "route_settings_appearance",
            canEditResolver = { SettingsGroupId.APPEARANCE_LANGUAGE.canEdit(it) },
            canAccess = { SettingsGroupId.APPEARANCE_LANGUAGE.canAccess(it) }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_SETTINGS_DATA_ACCOUNT,
            parentSection = NavSection.MANAGE,
            isTopLevelDestination = false,
            titleEn = "Data, Backup & Account",
            titleHi = "डेटा, बैकअप व खाता",
            controllingModule = null,
            needsSchool = false,
            showOnSectionHome = false,
            icon = Icons.Default.Backup,
            testTag = "route_settings_data_account",
            canEditResolver = { SettingsGroupId.DATA_BACKUP_ACCOUNT.canEdit(it) },
            canAccess = { SettingsGroupId.DATA_BACKUP_ACCOUNT.canAccess(it) }
        ),

        // ==================== UNIFIED STUDENT PROFILE SUB-ROUTE (N3) ====================
        RouteInfo(
            route = AppRoutes.ROUTE_STUDENT_PROFILE,
            parentSection = NavSection.STUDENTS,
            isTopLevelDestination = false,
            titleEn = "Student Profile",
            titleHi = "छात्र प्रोफाइल",
            controllingModule = AppModule.STUDENTS,
            needsSchool = true,
            showOnSectionHome = false,
            icon = Icons.Default.Person,
            testTag = "route_student_profile",
            canEditResolver = { it.canEditStudentRegister || it.canEdit(AppModule.STUDENTS) },
            canAccess = { it.canViewStudentProfile() }
        ),

        // ==================== SEPARATED SUITE MODULES (MESSENGER, AI, TOOLS) ====================
        RouteInfo(
            route = AppRoutes.ROUTE_MESSENGER,
            parentSection = NavSection.HOME,
            isTopLevelDestination = false,
            titleEn = "Campus Messenger",
            titleHi = "कैंपस मैसेंजर",
            controllingModule = null,
            needsSchool = false,
            showOnSectionHome = false,
            icon = Icons.Default.Forum,
            testTag = "route_messenger",
            canEditResolver = { true },
            canAccess = { true }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_AI_HELPER,
            parentSection = NavSection.HOME,
            isTopLevelDestination = false,
            titleEn = "AI Helper",
            titleHi = "AI सहायक",
            controllingModule = null,
            needsSchool = false,
            showOnSectionHome = false,
            icon = Icons.Default.AutoAwesome,
            testTag = "route_ai_helper",
            canEditResolver = { true },
            canAccess = { true }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_USER_PROFILE,
            parentSection = NavSection.MANAGE,
            isTopLevelDestination = false,
            titleEn = "My Profile",
            titleHi = "मेरी प्रोफ़ाइल",
            controllingModule = null,
            needsSchool = false,
            group = SectionCardGroup.MANAGE_ORG,
            showOnSectionHome = true,
            sortOrder = 5,
            icon = Icons.Default.Person,
            testTag = "route_user_profile",
            canEditResolver = { true },
            canAccess = { true }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_INBOX_DESK,
            parentSection = NavSection.STUDENTS,
            isTopLevelDestination = false,
            titleEn = "Office Inbox Desk",
            titleHi = "ऑफ़िस इनबॉक्स डेस्क",
            controllingModule = null,
            needsSchool = true,
            group = SectionCardGroup.STUDENTS_RECORDS,
            showOnSectionHome = true,
            sortOrder = 90,
            icon = Icons.Default.ContactPhone,
            testTag = "route_inbox_desk",
            canEditResolver = { it.isOwner || it.isAdmin },
            canAccess = { it.isOwner || it.isAdmin || it.canView(AppModule.STUDENTS) || it.canViewStudentRegister }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_AI_PAPER_STUDIO,
            parentSection = NavSection.ACADEMICS,
            isTopLevelDestination = false,
            titleEn = "AI Paper Studio (A4)",
            titleHi = "AI पेपर स्टूडियो (A4)",
            controllingModule = null,
            needsSchool = false,
            group = SectionCardGroup.ACADEMICS_EXAMS,
            showOnSectionHome = true,
            sortOrder = 90,
            icon = Icons.Default.Description,
            testTag = "route_ai_paper_studio",
            canEditResolver = { true },
            canAccess = { it.isOwner || it.isAdmin || it.canView(AppModule.EXAMS) || it.canView(AppModule.MARKS) }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_STUDY_ROUTE_TOOLS,
            parentSection = NavSection.ACADEMICS,
            isTopLevelDestination = false,
            titleEn = "Study & Route Tools",
            titleHi = "स्टडी व रूट टूल्स",
            controllingModule = null,
            needsSchool = true,
            group = SectionCardGroup.ACADEMICS_DAILY,
            showOnSectionHome = true,
            sortOrder = 90,
            icon = Icons.Default.Build,
            testTag = "route_study_route_tools",
            canEditResolver = { it.isOwner || it.isAdmin },
            canAccess = { it.isOwner || it.isAdmin || it.canView(AppModule.TIMETABLE) || it.canView(AppModule.CLASS_DIARY) || it.canView(AppModule.TRANSPORT) }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_UPI_QR_DESK,
            parentSection = NavSection.FINANCE_OPS,
            isTopLevelDestination = false,
            titleEn = "Online Pay & UPI QR",
            titleHi = "ऑनलाइन भुगतान व UPI QR",
            controllingModule = AppModule.FEES,
            needsSchool = true,
            group = SectionCardGroup.FINANCE_ACCOUNTS,
            showOnSectionHome = true,
            sortOrder = 90,
            icon = Icons.Default.QrCode2,
            testTag = "route_upi_qr_desk",
            canEditResolver = { it.isOwner || it.isAdmin },
            canAccess = { it.canViewFees }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_OWNER_SUITE_CONTROLS,
            parentSection = NavSection.MANAGE,
            isTopLevelDestination = false,
            titleEn = "Owner Suite Controls",
            titleHi = "स्वामी सूट नियंत्रण",
            controllingModule = null,
            needsSchool = false,
            group = SectionCardGroup.MANAGE_ORG,
            showOnSectionHome = true,
            sortOrder = 85,
            icon = Icons.Default.AdminPanelSettings,
            testTag = "route_owner_suite_controls",
            canEditResolver = { it.isOwner },
            canAccess = { it.isOwner }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_LOCAL_ARCHIVE_3YR,
            parentSection = NavSection.MANAGE,
            isTopLevelDestination = false,
            titleEn = "3-Yr Local Archive",
            titleHi = "3-वर्षीय लोकल बैकअप",
            controllingModule = null,
            needsSchool = false,
            group = SectionCardGroup.MANAGE_DATA,
            showOnSectionHome = true,
            sortOrder = 90,
            icon = Icons.Default.Archive,
            testTag = "route_local_archive_3yr",
            canEditResolver = { it.isOwner || it.isAdmin },
            canAccess = { it.isOwner || it.isAdmin }
        ),
        RouteInfo(
            route = AppRoutes.ROUTE_ERP_TOOLS,
            parentSection = NavSection.MANAGE,
            isTopLevelDestination = false,
            titleEn = "ERP Tools & Insights",
            titleHi = "ERP टूल्स व विश्लेषण",
            controllingModule = null,
            needsSchool = true,
            group = SectionCardGroup.MANAGE_ORG,
            showOnSectionHome = true,
            sortOrder = 88,
            icon = Icons.Default.Analytics,
            testTag = "route_erp_tools",
            canEditResolver = { it.isOwner || it.isAdmin },
            canAccess = { it.isOwner || it.isAdmin }
        )
    )

    private val byRoute: Map<String, RouteInfo> = allRoutes.associateBy { it.route }

    fun infoFor(route: String?): RouteInfo? = route?.let { byRoute[it] }

    fun isSubScreenRoute(route: String?): Boolean {
        val info = infoFor(route) ?: return true
        return !info.isTopLevelDestination
    }

    fun parentSectionFor(route: String?): NavSection =
        infoFor(route)?.parentSection ?: NavSection.HOME

    fun canAccessRoute(route: String, uiState: SchoolUiState): Boolean =
        infoFor(route)?.canAccess?.invoke(uiState) ?: false

    fun cardsForSection(section: NavSection, uiState: SchoolUiState): List<RouteInfo> =
        allRoutes
            .filter {
                !it.isTopLevelDestination &&
                    it.showOnSectionHome &&
                    it.parentSection == section &&
                    it.canAccess(uiState)
            }
            .sortedBy { it.sortOrder }

    fun searchRoutes(query: String, uiState: SchoolUiState): List<RouteInfo> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        val tokens = trimmed.lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
        return allRoutes
            .filter { !it.isTopLevelDestination && it.canAccess(uiState) }
            .filter { info ->
                val haystack = buildString {
                    append(info.route).append(' ')
                    append(info.titleEn).append(' ')
                    append(info.titleHi).append(' ')
                    append(info.viewOnlyDescriptionEn).append(' ')
                    append(info.editDescriptionEn).append(' ')
                    append(info.viewOnlyDescriptionHi).append(' ')
                    append(info.editDescriptionHi).append(' ')
                    append(info.parentSection.titleEn).append(' ')
                    append(info.parentSection.titleHi)
                }.lowercase()
                tokens.all { token -> haystack.contains(token) }
            }
            .sortedBy { it.sortOrder }
    }

    fun visibleSections(uiState: SchoolUiState): List<NavSection> =
        NavSection.entries.filter { section ->
            when (section) {
                NavSection.HOME -> true
                NavSection.MANAGE -> true
                NavSection.STUDENTS,
                NavSection.ACADEMICS,
                NavSection.FINANCE_OPS -> cardsForSection(section, uiState).isNotEmpty()
            }
        }

    fun buildBottomNavItems(
        uiState: SchoolUiState,
        isHindi: Boolean = uiState.phase10HindiLabels,
        regionalCode: String = com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value
    ): List<GlassBottomBarItem> {
        val canSeeMembersBadge = uiState.canView(AppModule.MEMBERS) || uiState.isAdmin
        return visibleSections(uiState).map { section ->
            val badge = if (section == NavSection.MANAGE && canSeeMembersBadge) {
                uiState.pendingJoinRequestCount
            } else {
                0
            }
            val labelKey = when (section) {
                NavSection.HOME -> com.example.domain.RegionalStringKey.DASHBOARD_HOME
                NavSection.STUDENTS -> com.example.domain.RegionalStringKey.STUDENTS
                NavSection.ACADEMICS -> com.example.domain.RegionalStringKey.ACADEMICS
                NavSection.FINANCE_OPS -> com.example.domain.RegionalStringKey.FINANCE_OPS
                NavSection.MANAGE -> com.example.domain.RegionalStringKey.MANAGE
            }
            val compactLabel = regionalLabel(
                key = labelKey,
                isHindi = isHindi,
                fallbackHindi = section.compactLabelHi,
                fallbackEnglish = section.compactLabelEn,
                languageCode = regionalCode
            )
            GlassBottomBarItem(
                id = section.route,
                label = compactLabel,
                icon = section.unselectedIcon,
                selectedIcon = section.selectedIcon,
                contentDescription = p10Label(isHindi, section.titleHi, section.titleEn),
                badgeCount = badge,
                testTag = section.navTestTag
            )
        }
    }
}
