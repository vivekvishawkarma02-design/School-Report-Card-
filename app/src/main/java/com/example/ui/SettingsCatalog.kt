package com.example.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ContactPhone
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.BuildConfig
import com.example.domain.AppModule
import com.example.domain.i18n.suiteUiFmt
import com.example.domain.i18n.suiteUiStr

enum class SettingsGroupId(
    val id: String,
    val route: String,
    val titleEn: String,
    val titleHi: String,
    val descriptionEn: String,
    val descriptionHi: String,
    val icon: ImageVector,
    val testTag: String,
    val controllingModule: AppModule?,
    val canAccess: (SchoolUiState) -> Boolean,
    val canEdit: (SchoolUiState) -> Boolean,
    val statusBadge: (SchoolUiState) -> String?
) {
    SCHOOL_PROFILE(
        id = "school_profile",
        route = AppRoutes.ROUTE_SETTINGS_SCHOOL_PROFILE,
        titleEn = "School Profile",
        titleHi = "स्कूल प्रोफाइल",
        descriptionEn = "School names, logo, address, phone, principal & multi-school branches",
        descriptionHi = "स्कूल का नाम, लोगो, पता, फ़ोन, प्रधानाचार्य व शाखाएँ",
        icon = Icons.Default.Apartment,
        testTag = "settings_group_school_profile",
        controllingModule = AppModule.SETTINGS,
        canAccess = { state ->
            state.canView(AppModule.SETTINGS) || state.isAdmin
        },
        canEdit = { state ->
            state.canEdit(AppModule.SETTINGS)
        },
        statusBadge = { state ->
            suiteUiFmt(state.phase10HindiLabels, "{0} स्कूल", "{0} school(s)", state.activeSchools.size)
        }
    ),
    ACADEMIC_YEAR(
        id = "academic_year",
        route = AppRoutes.ROUTE_SETTINGS_ACADEMIC_YEAR,
        titleEn = "Academic Year",
        titleHi = "शैक्षणिक सत्र",
        descriptionEn = "Active session, school calendar & holidays, term working days & promotion wizard",
        descriptionHi = "सक्रिय सत्र, स्कूल कैलेंडर व छुट्टियाँ, कार्य दिवस व नया सत्र प्रमोशन",
        icon = Icons.Default.CalendarMonth,
        testTag = "settings_group_academic_year",
        controllingModule = AppModule.SETTINGS,
        canAccess = { state ->
            state.canView(AppModule.SETTINGS) ||
                state.canAccessStudentAttendance ||
                state.canView(AppModule.CO_SCHOLASTIC) ||
                state.canViewSessionPromotion
        },
        canEdit = { state ->
            state.canEdit(AppModule.SETTINGS) ||
                state.canEdit(AppModule.ATTENDANCE) ||
                state.canEdit(AppModule.CO_SCHOLASTIC) ||
                state.canEditSessionPromotion
        },
        statusBadge = { state ->
            state.filter.session
        }
    ),
    CLASSES_SUBJECTS(
        id = "classes_subjects",
        route = AppRoutes.ROUTE_SETTINGS_CLASSES_SUBJECTS,
        titleEn = "Classes & Subjects",
        titleHi = "कक्षाएँ व विषय",
        descriptionEn = "Class promotion order, sections, subjects per class group, subject rules & periods",
        descriptionHi = "कक्षा क्रम, सेक्शन, कक्षा समूह के विषय, विषय नियम व पीरियड समय",
        icon = Icons.Default.MenuBook,
        testTag = "settings_group_classes_subjects",
        controllingModule = AppModule.SETTINGS,
        canAccess = { state ->
            state.canView(AppModule.SETTINGS) ||
                state.canView(AppModule.TEACHERS) ||
                state.canView(AppModule.TIMETABLE) ||
                state.canViewSessionPromotion
        },
        canEdit = { state ->
            state.canEdit(AppModule.SETTINGS) ||
                state.canEdit(AppModule.TEACHERS) ||
                state.canEditSessionPromotion
        },
        statusBadge = { state ->
            suiteUiFmt(state.phase10HindiLabels, "{0} कक्षाएँ", "{0} classes", state.activeSchoolClassNames.size)
        }
    ),
    MEMBERS_PERMISSIONS(
        id = "members_permissions",
        route = AppRoutes.ROUTE_SETTINGS_MEMBERS,
        titleEn = "Members & Permissions",
        titleHi = "सदस्य व अनुमतियाँ",
        descriptionEn = "Staff members, join requests, roles, module access & class/subject scopes",
        descriptionHi = "स्टाफ़ सदस्य, जॉइन अनुरोध, भूमिकाएँ व मॉड्यूल अनुमतियाँ",
        icon = Icons.Default.AdminPanelSettings,
        testTag = "settings_group_members_permissions",
        controllingModule = AppModule.MEMBERS,
        canAccess = { state ->
            state.canView(AppModule.MEMBERS) || state.isAdmin
        },
        canEdit = { state ->
            state.canManageMembers()
        },
        statusBadge = { state ->
            if (state.pendingJoinRequestCount > 0) {
                suiteUiFmt(state.phase10HindiLabels, "{0} लंबित", "{0} pending", state.pendingJoinRequestCount)
            } else {
                val activeCount = state.orgMembers.count { it.status == "active" }
                suiteUiFmt(state.phase10HindiLabels, "{0} सक्रिय", "{0} active", activeCount)
            }
        }
    ),
    FEES_MONEY_TRANSPORT(
        id = "fees_money_transport",
        route = AppRoutes.ROUTE_SETTINGS_FEES_MONEY,
        titleEn = "Fees, Money & Transport",
        titleHi = "शुल्क, रोकड़ व परिवहन",
        descriptionEn = "Fee structure, WhatsApp fee templates, cash book rules, transport categories & salary rules",
        descriptionHi = "शुल्क संरचना, संदेश टेम्पलेट, रोकड़ नियम, परिवहन श्रेणियाँ व वेतन नियम",
        icon = Icons.Default.AccountBalanceWallet,
        testTag = "settings_group_fees_money_transport",
        controllingModule = AppModule.FEES,
        canAccess = { state ->
            state.canViewFees ||
                state.canViewCashBook ||
                state.canViewTransport ||
                state.canViewSalary ||
                state.canViewEnquiry ||
                state.canView(AppModule.SETTINGS) ||
                state.isAdmin
        },
        canEdit = { state ->
            state.canEditFees ||
                state.canEditCashBook ||
                state.canEditTransport ||
                state.canEditSalary ||
                state.canEditEnquiry ||
                state.canEditFeePolicy
        },
        statusBadge = { state ->
            suiteUiFmt(state.phase10HindiLabels, "{0} कक्षाएँ", "{0} classes", state.activeSchoolClassNames.size)
        }
    ),
    EXAMS_ATTENDANCE_REPORTS(
        id = "exams_attendance_reports",
        route = AppRoutes.ROUTE_SETTINGS_EXAMS_REPORTS,
        titleEn = "Exams, Attendance & Reports",
        titleHi = "परीक्षा, उपस्थिति व रिपोर्ट",
        descriptionEn = "Pass %, report card options, open exams, attendance rules, remark categories & birthdays",
        descriptionHi = "उत्तीर्ण %, रिपोर्ट कार्ड विकल्प, खुली परीक्षाएँ, उपस्थिति नियम, टिप्पणी व जन्मदिन",
        icon = Icons.Default.Assessment,
        testTag = "settings_group_exams_attendance_reports",
        controllingModule = AppModule.SETTINGS,
        canAccess = { state ->
            state.canView(AppModule.SETTINGS) ||
                state.canView(AppModule.MARKS) ||
                state.canView(AppModule.REPORTS) ||
                state.canViewExams ||
                state.canAccessStudentAttendance ||
                state.canOpenStudentRemarksModule ||
                state.canViewBirthdays
        },
        canEdit = { state ->
            state.canEdit(AppModule.SETTINGS) ||
                state.canManageBirthdaySettings
        },
        statusBadge = { state ->
            suiteUiFmt(state.phase10HindiLabels, "उत्तीर्ण {0}%", "Pass {0}%", state.settings.passPercent)
        }
    ),
    APPEARANCE_LANGUAGE(
        id = "appearance_language",
        route = AppRoutes.ROUTE_SETTINGS_APPEARANCE,
        titleEn = "Appearance & Language",
        titleHi = "दिखावट व भाषा",
        descriptionEn = "Dark mode, Liquid glass & Hindi / English labels",
        descriptionHi = "डार्क मोड, लिक्विड ग्लास व हिंदी / अंग्रेज़ी भाषा",
        icon = Icons.Default.Palette,
        testTag = "settings_group_appearance_language",
        controllingModule = null,
        canAccess = { true },
        canEdit = { true },
        statusBadge = { state ->
            if (state.phase10HindiLabels) "हिंदी + EN" else "English"
        }
    ),
    DATA_BACKUP_ACCOUNT(
        id = "data_backup_account",
        route = AppRoutes.ROUTE_SETTINGS_DATA_ACCOUNT,
        titleEn = "Data, Backup & Account",
        titleHi = "डेटा, बैकअप व खाता",
        descriptionEn = "JSON backup, Marks CSV import, ZIP CSV export, local upload, org/account & privacy",
        descriptionHi = "JSON बैकअप, अंक CSV इम्पोर्ट, ZIP निर्यात, संगठन, सदस्यता व खाता",
        icon = Icons.Default.Backup,
        testTag = "settings_group_data_backup_account",
        controllingModule = null,
        canAccess = { true },
        canEdit = { true },
        statusBadge = { state ->
            if (state.canUseBackupExport && state.backupReminderStatus.isOverdue30Days) {
                suiteUiStr(state.phase10HindiLabels, "बैकअप लंबित", "Backup overdue")
            } else {
                state.currentMember?.orgRole?.label ?: suiteUiStr(state.phase10HindiLabels, "खाता", "Account")
            }
        }
    )
}

enum class SettingsJumpAction {
    OPEN_GROUP_PAGE,
    OPEN_SCHOOLS,
    OPEN_SCHOOL_CALENDAR,
    OPEN_TERM_INFO,
    OPEN_SESSION_PROMOTION_WIZARD,
    OPEN_CLASS_ORDER,
    OPEN_PERIOD_STRUCTURE,
    OPEN_CLASS_ASSIGNMENTS,
    OPEN_SUBJECT_RULES,
    OPEN_MEMBERS,
    OPEN_FEE_STRUCTURE,
    OPEN_FEE_POLICY_RULES,
    OPEN_FEE_TEMPLATES,
    OPEN_CASH_BOOK_SETTINGS,
    OPEN_TRANSPORT_SETTINGS,
    OPEN_SALARY_RULES,
    OPEN_ENQUIRY_SETTINGS,
    OPEN_REMARK_CATEGORIES,
    OPEN_BIRTHDAY_SETTINGS,
    OPEN_ZIP_BACKUP_EXPORT,
    OPEN_SUBSCRIPTION,
    OPEN_SIGNATURES_AND_SEAL,
    OPEN_PRIVACY_DATA_HUB
}

data class SettingsEntryMeta(
    val id: String,
    val group: SettingsGroupId,
    val titleEn: String,
    val titleHi: String,
    val helperEn: String,
    val helperHi: String,
    val keywordsEn: String,
    val keywordsHi: String,
    val controllingModule: AppModule?,
    val ownerOnly: Boolean = false,
    val isScatteredConfigLink: Boolean = false,
    val scatteredConfigType: String? = null,
    val testTag: String,
    val icon: ImageVector = group.icon,
    val action: SettingsJumpAction = SettingsJumpAction.OPEN_GROUP_PAGE,
    val canAccess: (SchoolUiState) -> Boolean = group.canAccess,
    val canEdit: (SchoolUiState) -> Boolean = group.canEdit
)

object SettingsCatalog {

    val allEntries: List<SettingsEntryMeta> = listOf(
        // ==================== GROUP 1: SCHOOL PROFILE ====================
        SettingsEntryMeta(
            id = "school_names_quick_edit",
            group = SettingsGroupId.SCHOOL_PROFILE,
            titleEn = "School Names (School 1 & School 2)",
            titleHi = "स्कूल के नाम (स्कूल 1 व स्कूल 2)",
            helperEn = "Edit the printed school names shown on headers, receipts, and report cards.",
            helperHi = "हेडर, रसीद और रिपोर्ट कार्ड पर छपने वाले स्कूल के नाम बदलें।",
            keywordsEn = "school name rename branch title header",
            keywordsHi = "स्कूल नाम शाखा शीर्षक",
            controllingModule = AppModule.SETTINGS,
            testTag = "settings_entry_school_names",
            icon = Icons.Default.Apartment,
            action = SettingsJumpAction.OPEN_GROUP_PAGE
        ),
        SettingsEntryMeta(
            id = "school_logo_address_contact_branches",
            group = SettingsGroupId.SCHOOL_PROFILE,
            titleEn = "Logo, Address, Contact & Multi-School Branches",
            titleHi = "लोगो, पता, संपर्क व बहु-स्कूल शाखाएँ",
            helperEn = "Update school logo, address, phone, email, principal name, and active branches.",
            helperHi = "स्कूल लोगो, पता, फ़ोन, ईमेल, प्रधानाचार्य का नाम व शाखाएँ प्रबंधित करें।",
            keywordsEn = "logo address phone email principal branches manage schools",
            keywordsHi = "लोगो पता फ़ोन ईमेल प्रधानाचार्य शाखा",
            controllingModule = AppModule.SETTINGS,
            testTag = "settings_entry_manage_schools_profile",
            icon = Icons.Default.School,
            action = SettingsJumpAction.OPEN_SCHOOLS
        ),
        SettingsEntryMeta(
            id = "school_signatures_and_seal",
            group = SettingsGroupId.SCHOOL_PROFILE,
            titleEn = "Signatures & Seal",
            titleHi = "हस्ताक्षर और स्कूल मुहर",
            helperEn = "Upload principal, fee clerk, exam in-charge, class teacher signatures and school seal once to print on documents.",
            helperHi = "प्रधानाचार्य, शुल्क लिपिक, परीक्षा प्रभारी, कक्षा शिक्षक के हस्ताक्षर और स्कूल मुहर अपलोड करें व दस्तावेज़ प्रिंट नियम सेट करें।",
            keywordsEn = "signatures school seal stamp principal class teacher fee clerk report card receipt tc certificate",
            keywordsHi = "हस्ताक्षर स्कूल मुहर स्टाम्प प्रधानाचार्य कक्षा शिक्षक रसीद प्रमाणपत्र",
            controllingModule = AppModule.SETTINGS,
            isScatteredConfigLink = false,
            testTag = "settings_entry_signatures_and_seal",
            icon = Icons.Default.EditNote,
            action = SettingsJumpAction.OPEN_SIGNATURES_AND_SEAL,
            canAccess = { it.canView(AppModule.SETTINGS) || it.isAdmin },
            canEdit = { it.canManageSignatures }
        ),
        SettingsEntryMeta(
            id = "id_card_templates_and_print_settings",
            group = SettingsGroupId.SCHOOL_PROFILE,
            titleEn = "Student & Staff ID Card Templates & Duplex Print Setup (CR80)",
            titleHi = "छात्र और स्टाफ़ आईडी कार्ड टेम्पलेट व प्रिंट सेटअप (CR80)",
            helperEn = "Choose Classic/Modern Band/Minimal template, CR80 portrait or landscape, A4 crop marks, duplex mirroring, and privacy toggles.",
            helperHi = "क्लासिक/मॉडर्न बैंड/मिनिमल टेम्पलेट, CR80 पोर्ट्रेट या लैंडस्केप, A4 क्रॉप मार्क, डुप्लेक्स (आगे/पीछे) और गोपनीयता टॉगल सेट करें।",
            keywordsEn = "id card student id staff id cr80 portrait landscape duplex crop marks template photo blood group",
            keywordsHi = "आईडी कार्ड पहचान पत्र छात्र स्टाफ़ शिक्षक फोटो ब्लड ग्रुप डुप्लेक्स",
            controllingModule = AppModule.SETTINGS,
            ownerOnly = true,
            isScatteredConfigLink = false,
            testTag = "settings_entry_id_card_setup",
            icon = Icons.Default.ContactPhone,
            action = SettingsJumpAction.OPEN_GROUP_PAGE,
            canAccess = { it.canView(AppModule.SETTINGS) || it.isOwner },
            canEdit = { it.isOwner }
        ),

        // ==================== GROUP 2: ACADEMIC YEAR ====================
        SettingsEntryMeta(
            id = "academic_sessions_manage",
            group = SettingsGroupId.ACADEMIC_YEAR,
            titleEn = "Academic Sessions (Active Session & Add Session)",
            titleHi = "शैक्षणिक सत्र (सक्रिय सत्र चुनें व नया जोड़ें)",
            helperEn = "Switch the active academic year (e.g. 2025-26) or add a new session string.",
            helperHi = "वर्तमान शैक्षणिक वर्ष (जैसे 2025-26) चुनें या नया सत्र जोड़ें।",
            keywordsEn = "academic year session switch add 2025-26 2026-27",
            keywordsHi = "शैक्षणिक सत्र वर्ष नया सत्र",
            controllingModule = AppModule.SETTINGS,
            testTag = "settings_entry_academic_sessions",
            icon = Icons.Default.CalendarMonth,
            action = SettingsJumpAction.OPEN_GROUP_PAGE,
            canAccess = { it.canView(AppModule.SETTINGS) || it.isAdmin },
            canEdit = { it.canEdit(AppModule.SETTINGS) }
        ),
        SettingsEntryMeta(
            id = "school_calendar_holidays",
            group = SettingsGroupId.ACADEMIC_YEAR,
            titleEn = "School Calendar, Holidays & Exam Windows",
            titleHi = "स्कूल कैलेंडर, छुट्टियाँ व परीक्षा तिथियाँ",
            helperEn = "Set session start/end dates, Sunday/holiday list, and UT/Half-Yearly/Annual dates.",
            helperHi = "सत्र प्रारंभ/समाप्ति तिथि, छुट्टियों की सूची व परीक्षा विंडो सेट करें।",
            keywordsEn = "SchoolCalendarConfig school calendar holidays working days exam dates sunday",
            keywordsHi = "कैलेंडर छुट्टियाँ अवकाश कार्य दिवस परीक्षा तिथि",
            controllingModule = AppModule.ATTENDANCE,
            isScatteredConfigLink = true,
            scatteredConfigType = "SchoolCalendarConfig",
            testTag = "settings_entry_school_calendar",
            icon = Icons.Default.EventNote,
            action = SettingsJumpAction.OPEN_SCHOOL_CALENDAR,
            canAccess = { it.canAccessStudentAttendance },
            canEdit = { it.canEdit(AppModule.ATTENDANCE) || it.isAdmin }
        ),
        SettingsEntryMeta(
            id = "term_working_days_attendance",
            group = SettingsGroupId.ACADEMIC_YEAR,
            titleEn = "Term Working Days & Co-Scholastic Term Dates",
            titleHi = "टर्म कार्य दिवस व सह-शैक्षिक तिथियाँ",
            helperEn = "Configure total working days and term dates printed on report cards.",
            helperHi = "रिपोर्ट कार्ड पर छपने वाले कुल कार्य दिवस व टर्म तिथियाँ सेट करें।",
            keywordsEn = "TermInfo term working days co-scholastic attendance report card",
            keywordsHi = "कार्य दिवस टर्म उपस्थिति सह-शैक्षिक",
            controllingModule = AppModule.CO_SCHOLASTIC,
            isScatteredConfigLink = true,
            scatteredConfigType = "TermInfo",
            testTag = "settings_entry_term_working_days",
            icon = Icons.Default.FactCheck,
            action = SettingsJumpAction.OPEN_TERM_INFO,
            canAccess = { it.canView(AppModule.CO_SCHOLASTIC) },
            canEdit = { it.canEdit(AppModule.CO_SCHOLASTIC) }
        ),
        SettingsEntryMeta(
            id = "session_promotion_wizard_link",
            group = SettingsGroupId.ACADEMIC_YEAR,
            titleEn = "Start New Session & Student Promotion Wizard",
            titleHi = "नया सत्र शुरू करें व छात्र प्रमोशन विज़ार्ड",
            helperEn = "Promote students to next classes, assign roll numbers, and copy session structure.",
            helperHi = "छात्रों को अगली कक्षा में प्रमोट करें, रोल नंबर दें व नया सत्र शुरू करें।",
            keywordsEn = "start new session promotion wizard alumni roll number",
            keywordsHi = "नया सत्र प्रमोशन विज़ार्ड रोल नंबर",
            controllingModule = AppModule.SESSION_PROMOTION,
            testTag = "settings_entry_session_promotion_wizard",
            icon = Icons.Default.School,
            action = SettingsJumpAction.OPEN_SESSION_PROMOTION_WIZARD,
            canAccess = { it.canViewSessionPromotion },
            canEdit = { it.canEditSessionPromotion }
        ),

        // ==================== GROUP 3: CLASSES & SUBJECTS ====================
        SettingsEntryMeta(
            id = "class_promotion_order_config",
            group = SettingsGroupId.CLASSES_SUBJECTS,
            titleEn = "Class Promotion Order (Nursery to Highest Class)",
            titleHi = "कक्षा प्रमोशन क्रम (नर्सरी से उच्चतम कक्षा)",
            helperEn = "Define the sequence in which classes promote at year end and which class graduates.",
            helperHi = "सत्र के अंत में कक्षाएँ किस क्रम में प्रमोट होंगी और अंतिम कक्षा निर्धारित करें।",
            keywordsEn = "SchoolClassOrderConfig class order promotion sequence graduation alumni",
            keywordsHi = "कक्षा क्रम प्रमोशन अनुक्रम अंतिम कक्षा",
            controllingModule = AppModule.SESSION_PROMOTION,
            isScatteredConfigLink = true,
            scatteredConfigType = "SchoolClassOrderConfig",
            testTag = "settings_entry_class_order",
            icon = Icons.Default.Tune,
            action = SettingsJumpAction.OPEN_CLASS_ORDER,
            canAccess = { it.canViewSessionPromotion },
            canEdit = { it.canEditSessionPromotion }
        ),
        SettingsEntryMeta(
            id = "classes_and_sections_setup",
            group = SettingsGroupId.CLASSES_SUBJECTS,
            titleEn = "Classes & Sections per School",
            titleHi = "स्कूल की कक्षाएँ व सेक्शन",
            helperEn = "Add, rename, or remove classes (Nursery, LKG, 1st–12th) for each school branch.",
            helperHi = "प्रत्येक स्कूल शाखा के लिए कक्षाएँ (नर्सरी, LKG, 1st–12th) जोड़ें या बदलें।",
            keywordsEn = "classes sections add class nursery lkg ukg",
            keywordsHi = "कक्षा सेक्शन जोड़ें नर्सरी",
            controllingModule = AppModule.SETTINGS,
            testTag = "settings_entry_classes_sections",
            icon = Icons.Default.Apartment,
            action = SettingsJumpAction.OPEN_SCHOOLS,
            canAccess = { it.canView(AppModule.SETTINGS) || it.isAdmin },
            canEdit = { it.canEdit(AppModule.SETTINGS) }
        ),
        SettingsEntryMeta(
            id = "subjects_by_class_group",
            group = SettingsGroupId.CLASSES_SUBJECTS,
            titleEn = "Subjects by Class Group",
            titleHi = "कक्षा समूह के अनुसार विषय",
            helperEn = "Add, rename, reorder, delete, or restore default subjects for each class group.",
            helperHi = "प्रत्येक कक्षा समूह के लिए विषय जोड़ें, नाम बदलें, क्रम बदलें या डिफ़ॉल्ट रीसेट करें।",
            keywordsEn = "subjects class group add rename reorder delete restore default",
            keywordsHi = "विषय कक्षा समूह नाम क्रम डिफ़ॉल्ट",
            controllingModule = AppModule.SETTINGS,
            testTag = "settings_entry_subjects_by_class_group",
            icon = Icons.Default.MenuBook,
            action = SettingsJumpAction.OPEN_GROUP_PAGE,
            canAccess = { it.canView(AppModule.SETTINGS) || it.isAdmin },
            canEdit = { it.canEdit(AppModule.SETTINGS) }
        ),
        SettingsEntryMeta(
            id = "subject_rules_weekly_periods",
            group = SettingsGroupId.CLASSES_SUBJECTS,
            titleEn = "Subject Rules & Weekly Periods per Class",
            titleHi = "विषय नियम व साप्ताहिक पीरियड संख्या",
            helperEn = "Set how many periods per week each subject requires in each class for timetable.",
            helperHi = "समय-सारिणी के लिए प्रत्येक कक्षा में किस विषय के कितने पीरियड होंगे सेट करें।",
            keywordsEn = "SubjectRule subject rules weekly periods load timetable",
            keywordsHi = "विषय नियम साप्ताहिक पीरियड समय-सारिणी",
            controllingModule = AppModule.TEACHERS,
            isScatteredConfigLink = true,
            scatteredConfigType = "SubjectRule",
            testTag = "settings_entry_subject_rules",
            icon = Icons.Default.FactCheck,
            action = SettingsJumpAction.OPEN_SUBJECT_RULES,
            canAccess = { it.canView(AppModule.TEACHERS) },
            canEdit = { it.canEdit(AppModule.TEACHERS) }
        ),
        SettingsEntryMeta(
            id = "class_section_teacher_assignments",
            group = SettingsGroupId.CLASSES_SUBJECTS,
            titleEn = "Class Teachers & Subject-Teacher Assignments",
            titleHi = "कक्षा शिक्षक व विषय-शिक्षक असाइनमेंट",
            helperEn = "Assign class teachers and subject teachers for every class and section.",
            helperHi = "प्रत्येक कक्षा और सेक्शन के लिए कक्षा शिक्षक व विषय शिक्षक नियुक्त करें।",
            keywordsEn = "ClassSectionAssignment class teacher subject assignment section",
            keywordsHi = "कक्षा शिक्षक विषय असाइनमेंट नियुक्ति",
            controllingModule = AppModule.TEACHERS,
            isScatteredConfigLink = true,
            scatteredConfigType = "ClassSectionAssignment",
            testTag = "settings_entry_class_assignments",
            icon = Icons.Default.School,
            action = SettingsJumpAction.OPEN_CLASS_ASSIGNMENTS,
            canAccess = { it.canView(AppModule.TEACHERS) },
            canEdit = { it.canEdit(AppModule.TEACHERS) }
        ),
        SettingsEntryMeta(
            id = "school_period_structure_timings",
            group = SettingsGroupId.CLASSES_SUBJECTS,
            titleEn = "Period Structure, Bell Timings & Working Days",
            titleHi = "पीरियड संरचना, घंटी समय व कार्य दिवस",
            helperEn = "Configure daily period count, break/recess slots, bell timings, and active weekdays.",
            helperHi = "दैनिक पीरियड संख्या, लंच ब्रेक, घंटी का समय व सप्ताह के कार्य दिवस सेट करें।",
            keywordsEn = "SchoolPeriodStructure period structure bell timings recess lunch timetable setup",
            keywordsHi = "पीरियड संरचना घंटी समय लंच ब्रेक समय-सारिणी",
            controllingModule = AppModule.TEACHERS,
            isScatteredConfigLink = true,
            scatteredConfigType = "SchoolPeriodStructure",
            testTag = "settings_entry_period_structure",
            icon = Icons.Default.CalendarMonth,
            action = SettingsJumpAction.OPEN_PERIOD_STRUCTURE,
            canAccess = { it.canView(AppModule.TEACHERS) },
            canEdit = { it.canEdit(AppModule.TEACHERS) }
        ),

        // ==================== GROUP 4: MEMBERS & PERMISSIONS ====================
        SettingsEntryMeta(
            id = "members_directory_roles_access",
            group = SettingsGroupId.MEMBERS_PERMISSIONS,
            titleEn = "Members, Join Requests, Roles & Module Permissions",
            titleHi = "सदस्य, जॉइन अनुरोध, भूमिकाएँ व मॉड्यूल अनुमतियाँ",
            helperEn = "Approve staff join requests, share org code, assign Teacher/Office Staff/Fee Clerk/custom roles and module permissions.",
            helperHi = "स्टाफ़ अनुरोध स्वीकार करें, संगठन कोड साझा करें, भूमिकाएँ व मॉड्यूल अनुमतियाँ दें।",
            keywordsEn = "members join requests invite code roles permissions owner teacher staff fee clerk audit logs",
            keywordsHi = "सदस्य अनुरोध आमंत्रण कोड भूमिका अनुमति स्वामी शिक्षक स्टाफ",
            controllingModule = AppModule.MEMBERS,
            testTag = "settings_entry_members_access",
            icon = Icons.Default.AdminPanelSettings,
            action = SettingsJumpAction.OPEN_MEMBERS,
            canAccess = { it.canView(AppModule.MEMBERS) || it.isOwner },
            canEdit = { it.canManageMembers() }
        ),

        // ==================== GROUP 5: FEES, MONEY & TRANSPORT ====================
        SettingsEntryMeta(
            id = "fee_structure_config",
            group = SettingsGroupId.FEES_MONEY_TRANSPORT,
            titleEn = "Fee Structure, Fee Heads, Class Rates & Fine Rules",
            titleHi = "शुल्क संरचना, शुल्क मद, कक्षा दरें व विलंब शुल्क",
            helperEn = "Configure tuition/exam fee heads, class-wise amounts, sibling concessions, due day, and late fine.",
            helperHi = "ट्यूशन/परीक्षा शुल्क मद, कक्षा-वार राशि, भाई-बहन छूट व विलंब शुल्क नियम सेट करें।",
            keywordsEn = "FeeStructureConfig fee structure heads tuition rates late fine sibling discount receipt prefix",
            keywordsHi = "शुल्क संरचना फीस मद कक्षा दर विलंब शुल्क छूट रसीद",
            controllingModule = AppModule.FEES,
            isScatteredConfigLink = true,
            scatteredConfigType = "FeeStructureConfig",
            testTag = "settings_entry_fee_structure",
            icon = Icons.Default.AccountBalanceWallet,
            action = SettingsJumpAction.OPEN_FEE_STRUCTURE,
            canAccess = { it.canViewFees },
            canEdit = { it.canEditFees }
        ),
        SettingsEntryMeta(
            id = "fee_policy_rules_config",
            group = SettingsGroupId.FEES_MONEY_TRANSPORT,
            titleEn = "Fee Rules (Late Fine, Installments, Sibling, Scholarship & Admission)",
            titleHi = "फ़ीस नियम (विलंब शुल्क, किस्तें, भाई-बहन छूट, छात्रवृत्ति व प्रवेश शुल्क)",
            helperEn = "Configure optional school fee policy rules. Every rule defaults to OFF until enabled.",
            helperHi = "स्कूल के वैकल्पिक फ़ीस नियम सेट करें। जब तक आप चालू न करें, सभी नियम बंद रहते हैं।",
            keywordsEn = "FeePolicyConfig fee rules late fine installments sibling discount scholarship concession admission caution money",
            keywordsHi = "फ़ीस नियम विलंब शुल्क किस्तें भाई बहन छूट छात्रवृत्ति प्रवेश शुल्क",
            controllingModule = AppModule.FEES,
            isScatteredConfigLink = false,
            testTag = "settings_entry_fee_policy_rules",
            icon = Icons.Default.Tune,
            action = SettingsJumpAction.OPEN_FEE_POLICY_RULES,
            canAccess = { it.canViewFees || it.canView(AppModule.SETTINGS) || it.isAdmin },
            canEdit = { it.canEditFeePolicy }
        ),
        SettingsEntryMeta(
            id = "fee_whatsapp_templates",
            group = SettingsGroupId.FEES_MONEY_TRANSPORT,
            titleEn = "WhatsApp Message Templates (10 Modules)",
            titleHi = "व्हाट्सएप संदेश टेम्पलेट (10 मॉड्यूल)",
            helperEn = "Owner-only editor for Hindi/English templates: Fee Due, Receipt, Transport, Absent, Result, Diary, Birthday, Enquiry, PTM & Notice.",
            helperHi = "स्कूल स्वामी द्वारा शुल्क, परिवहन, अनुपस्थिति, परिणाम, डायरी, जन्मदिन, पूछताछ व पीटीएम के हिंदी/अंग्रेज़ी टेम्पलेट बदलें।",
            keywordsEn = "FeeMessageTemplates fee whatsapp message template reminder due receipt transport absent result diary birthday enquiry ptm",
            keywordsHi = "व्हाट्सएप संदेश टेम्पलेट बकाया शुल्क रसीद रिमाइंडर अनुपस्थिति परिणाम डायरी जन्मदिन",
            controllingModule = AppModule.FEES,
            isScatteredConfigLink = true,
            scatteredConfigType = "FeeMessageTemplates",
            testTag = "settings_entry_fee_templates",
            icon = Icons.Default.ContactPhone,
            action = SettingsJumpAction.OPEN_FEE_TEMPLATES,
            canAccess = { it.canViewFees },
            canEdit = { it.isOwner }
        ),
        SettingsEntryMeta(
            id = "cash_book_settings_config",
            group = SettingsGroupId.FEES_MONEY_TRANSPORT,
            titleEn = "Cash Book Opening Balance, Categories & Bill Rules",
            titleHi = "रोकड़ बही प्रारंभिक शेष, श्रेणियाँ व बिल नियम",
            helperEn = "Set cash/bank opening balances, expense categories, voucher prefix, and photo bill threshold.",
            helperHi = "रोकड़/बैंक प्रारंभिक शेष, खर्च श्रेणियाँ, वाउचर प्रीफिक्स व बिल फोटो नियम सेट करें।",
            keywordsEn = "CashBookSettingsConfig cash book opening balance expense categories voucher bill photo threshold",
            keywordsHi = "रोकड़ बही प्रारंभिक शेष खर्च श्रेणी वाउचर बिल",
            controllingModule = AppModule.CASH_BOOK,
            isScatteredConfigLink = true,
            scatteredConfigType = "CashBookSettingsConfig",
            testTag = "settings_entry_cash_book_settings",
            icon = Icons.Default.AccountBalance,
            action = SettingsJumpAction.OPEN_CASH_BOOK_SETTINGS,
            canAccess = { it.canViewCashBook },
            canEdit = { it.canEditCashBook }
        ),
        SettingsEntryMeta(
            id = "transport_expense_categories_config",
            group = SettingsGroupId.FEES_MONEY_TRANSPORT,
            titleEn = "Transport Vehicle Expense Categories",
            titleHi = "परिवहन वाहन खर्च श्रेणियाँ",
            helperEn = "Configure custom fuel, repair, insurance, and maintenance expense categories for vehicles.",
            helperHi = "बस/वैन के डीजल, मरम्मत, बीमा व रखरखाव खर्च की श्रेणियाँ सेट करें।",
            keywordsEn = "TransportSettingsConfig transport vehicle expense categories fuel diesel repair bus",
            keywordsHi = "परिवहन वाहन खर्च श्रेणी डीजल मरम्मत बस",
            controllingModule = AppModule.TRANSPORT,
            isScatteredConfigLink = true,
            scatteredConfigType = "TransportSettingsConfig",
            testTag = "settings_entry_transport_settings",
            icon = Icons.Default.DirectionsBus,
            action = SettingsJumpAction.OPEN_TRANSPORT_SETTINGS,
            canAccess = { it.canViewTransport },
            canEdit = { it.canEditTransport }
        ),
        SettingsEntryMeta(
            id = "salary_rules_config",
            group = SettingsGroupId.FEES_MONEY_TRANSPORT,
            titleEn = "Staff Salary Rules, Leave Deduction & Cash Book Link",
            titleHi = "स्टाफ़ वेतन नियम, छुट्टी कटौती व रोकड़ लिंक",
            helperEn = "Configure divisor mode (fixed 30 days vs month days), paid leaves, half-day weight, and auto-post to Cash Book.",
            helperHi = "मासिक वेतन गणना नियम, सवैतनिक छुट्टी, अर्ध-दिवस कटौती व रोकड़ बही पोस्टिंग सेट करें।",
            keywordsEn = "SalaryRuleConfig salary rules leave deduction divisor half day cash book staff pay",
            keywordsHi = "वेतन नियम छुट्टी कटौती स्टाफ़ सैलरी रोकड़",
            controllingModule = AppModule.SALARY,
            ownerOnly = false,
            isScatteredConfigLink = true,
            scatteredConfigType = "SalaryRuleConfig",
            testTag = "settings_entry_salary_rules",
            icon = Icons.Default.Payments,
            action = SettingsJumpAction.OPEN_SALARY_RULES,
            canAccess = { it.canViewSalary },
            canEdit = { it.isSalaryOwner }
        ),
        SettingsEntryMeta(
            id = "enquiry_whatsapp_template_config",
            group = SettingsGroupId.FEES_MONEY_TRANSPORT,
            titleEn = "Admission Enquiry Follow-up WhatsApp Template",
            titleHi = "प्रवेश पूछताछ फॉलो-अप व्हाट्सएप टेम्पलेट",
            helperEn = "Customize the default WhatsApp follow-up message sent to prospective parents.",
            helperHi = "प्रवेश पूछताछ करने वाले अभिभावकों को भेजा जाने वाला व्हाट्सएप संदेश टेम्पलेट बदलें।",
            keywordsEn = "EnquirySettingsConfig enquiry admission follow up whatsapp template parent lead",
            keywordsHi = "प्रवेश पूछताछ फॉलो-अप व्हाट्सएप टेम्पलेट अभिभावक",
            controllingModule = AppModule.ENQUIRY,
            isScatteredConfigLink = true,
            scatteredConfigType = "EnquirySettingsConfig",
            testTag = "settings_entry_enquiry_settings",
            icon = Icons.Default.ContactPhone,
            action = SettingsJumpAction.OPEN_ENQUIRY_SETTINGS,
            canAccess = { it.canViewEnquiry },
            canEdit = { it.canEditEnquiry }
        ),

        // ==================== GROUP 6: EXAMS, ATTENDANCE & REPORTS ====================
        SettingsEntryMeta(
            id = "pass_percentage_and_exam_structure",
            group = SettingsGroupId.EXAMS_ATTENDANCE_REPORTS,
            titleEn = "Pass Percentage & 10+30+60 Exam Structure",
            titleHi = "उत्तीर्ण प्रतिशत व 10+30+60 परीक्षा संरचना",
            helperEn = "Set minimum pass percentage (default 33%) and review the IA (10) + UT (30) + Exam (60) scheme.",
            helperHi = "न्यूनतम उत्तीर्ण प्रतिशत (डिफ़ॉल्ट 33%) सेट करें व 10+30+60 अंक योजना देखें।",
            keywordsEn = "pass percentage threshold 33% exam structure 10 30 60 internal assessment",
            keywordsHi = "उत्तीर्ण प्रतिशत पास अंक परीक्षा संरचना",
            controllingModule = AppModule.SETTINGS,
            testTag = "settings_entry_pass_percentage",
            icon = Icons.Default.Assessment,
            action = SettingsJumpAction.OPEN_GROUP_PAGE,
            canAccess = { it.canView(AppModule.SETTINGS) || it.canView(AppModule.MARKS) || it.canView(AppModule.REPORTS) },
            canEdit = { it.canEdit(AppModule.SETTINGS) }
        ),
        SettingsEntryMeta(
            id = "report_card_print_options",
            group = SettingsGroupId.EXAMS_ATTENDANCE_REPORTS,
            titleEn = "Report Card Options (Photo, Rank, Class Teacher & Readiness Check)",
            titleHi = "रिपोर्ट कार्ड विकल्प (फोटो, रैंक, कक्षा शिक्षक व तैयारी जाँच)",
            helperEn = "Toggle photo & admission no. on annual card, class rank 1..N, class teacher name, and report card readiness check.",
            helperHi = "वार्षिक कार्ड पर फोटो/प्रवेश संख्या, कक्षा रैंक, कक्षा शिक्षक का नाम व तैयारी जाँच सेट करें।",
            keywordsEn = "annual report card photo admission number class rank class teacher readiness check",
            keywordsHi = "रिपोर्ट कार्ड फोटो प्रवेश संख्या कक्षा रैंक कक्षा शिक्षक तैयारी जाँच",
            controllingModule = AppModule.SETTINGS,
            testTag = "settings_entry_report_card_options",
            icon = Icons.Default.EditNote,
            action = SettingsJumpAction.OPEN_GROUP_PAGE,
            canAccess = { it.canView(AppModule.SETTINGS) || it.canView(AppModule.REPORTS) },
            canEdit = { it.canEdit(AppModule.SETTINGS) }
        ),
        SettingsEntryMeta(
            id = "exams_open_for_teachers",
            group = SettingsGroupId.EXAMS_ATTENDANCE_REPORTS,
            titleEn = "Exams Open for Teachers (UT1, Half-Yearly, UT2, Annual)",
            titleHi = "शिक्षकों के लिए खुली परीक्षाएँ (UT1, अर्धवार्षिक, UT2, वार्षिक)",
            helperEn = "Control which exams teachers can currently edit marks for; closed exams become view-only for teachers.",
            helperHi = "तय करें कि शिक्षक किन परीक्षाओं के अंक भर सकते हैं; बंद परीक्षाएँ केवल देखने योग्य होंगी।",
            keywordsEn = "exams open for teachers lock unlock marks entry ut1 half yearly ut2 annual",
            keywordsHi = "खुली परीक्षा शिक्षक अंक लॉक अनलॉक अर्धवार्षिक वार्षिक",
            controllingModule = AppModule.SETTINGS,
            testTag = "settings_entry_exams_open_for_teachers",
            icon = Icons.Default.EventNote,
            action = SettingsJumpAction.OPEN_GROUP_PAGE,
            canAccess = { it.canView(AppModule.SETTINGS) || it.canView(AppModule.MARKS) || it.canViewExams },
            canEdit = { it.canEdit(AppModule.SETTINGS) }
        ),
        SettingsEntryMeta(
            id = "student_attendance_rules",
            group = SettingsGroupId.EXAMS_ATTENDANCE_REPORTS,
            titleEn = "Student Attendance Auto-Fill & Past Edit Limit",
            titleHi = "छात्र उपस्थिति ऑटो-फ़िल व पुरानी तिथि संशोधन सीमा",
            helperEn = "Auto-fill report card attendance from daily register and set how many days back class teachers can edit.",
            helperHi = "दैनिक रजिस्टर से रिपोर्ट कार्ड उपस्थिति ऑटो-फ़िल करें व कक्षा शिक्षक के लिए पिछले दिनों की सीमा तय करें।",
            keywordsEn = "student attendance auto fill report card class teacher edit days back limit",
            keywordsHi = "छात्र उपस्थिति ऑटो-फ़िल रिपोर्ट कार्ड कक्षा शिक्षक दिन सीमा",
            controllingModule = AppModule.SETTINGS,
            testTag = "settings_entry_student_attendance_rules",
            icon = Icons.Default.FactCheck,
            action = SettingsJumpAction.OPEN_GROUP_PAGE,
            canAccess = { it.canView(AppModule.SETTINGS) || it.canAccessStudentAttendance },
            canEdit = { it.canEdit(AppModule.SETTINGS) }
        ),
        SettingsEntryMeta(
            id = "student_remark_categories_config",
            group = SettingsGroupId.EXAMS_ATTENDANCE_REPORTS,
            titleEn = "Student Remark Categories & PTM Tags",
            titleHi = "छात्र टिप्पणी श्रेणियाँ",
            helperEn = "Manage built-in and custom categories (Appreciation, Homework, Discipline, Health) for student remarks.",
            helperHi = "छात्र टिप्पणियों के लिए अंतर्निहित व कस्टम श्रेणियाँ (प्रशंसा, गृहकार्य, अनुशासन, स्वास्थ्य) प्रबंधित करें।",
            keywordsEn = "SchoolRemarkCategoryConfig student remark categories tags ptm appreciation discipline",
            keywordsHi = "छात्र टिप्पणी श्रेणी प्रशंसा अनुशासन गृहकार्य",
            controllingModule = AppModule.STUDENT_REMARKS,
            isScatteredConfigLink = true,
            scatteredConfigType = "SchoolRemarkCategoryConfig",
            testTag = "settings_entry_remark_categories",
            icon = Icons.AutoMirrored.Filled.Assignment,
            action = SettingsJumpAction.OPEN_REMARK_CATEGORIES,
            canAccess = { it.canOpenStudentRemarksModule },
            canEdit = { it.isAdmin }
        ),
        SettingsEntryMeta(
            id = "birthday_wishes_config",
            group = SettingsGroupId.EXAMS_ATTENDANCE_REPORTS,
            titleEn = "Birthday Templates, Toggles & Excluded Students/Staff",
            titleHi = "जन्मदिन बधाई टेम्पलेट, टॉगल व छूट सूची",
            helperEn = "Configure student/staff birthday alerts, Hindi/English wish templates, and excluded individuals.",
            helperHi = "छात्र/स्टाफ़ जन्मदिन अलर्ट, हिंदी/अंग्रेज़ी बधाई संदेश टेम्पलेट व छूट सूची सेट करें।",
            keywordsEn = "SchoolBirthdayConfig birthday wishes template exclusions students staff greeting card",
            keywordsHi = "जन्मदिन बधाई टेम्पलेट छात्र स्टाफ़ कार्ड",
            controllingModule = AppModule.STUDENTS,
            isScatteredConfigLink = true,
            scatteredConfigType = "SchoolBirthdayConfig",
            testTag = "settings_entry_birthday_settings",
            icon = Icons.Default.Cake,
            action = SettingsJumpAction.OPEN_BIRTHDAY_SETTINGS,
            canAccess = { it.canViewBirthdays },
            canEdit = { it.canManageBirthdaySettings }
        ),

        // ==================== GROUP 7: APPEARANCE & LANGUAGE ====================
        SettingsEntryMeta(
            id = "appearance_dark_mode_and_glass",
            group = SettingsGroupId.APPEARANCE_LANGUAGE,
            titleEn = "Dark Mode & Liquid Glass",
            titleHi = "डार्क मोड व लिक्विड ग्लास",
            helperEn = "Switch Dark mode or Liquid glass surfaces on or off.",
            helperHi = "डार्क मोड या लिक्विड ग्लास सतह चालू या बंद करें।",
            keywordsEn = "appearance dark mode liquid glass solid surfaces contrast",
            keywordsHi = "दिखावट डार्क मोड लिक्विड ग्लास ठोस सतह",
            controllingModule = null,
            testTag = "settings_entry_appearance_switches",
            icon = Icons.Default.Palette,
            action = SettingsJumpAction.OPEN_GROUP_PAGE,
            canAccess = { true },
            canEdit = { true }
        ),
        SettingsEntryMeta(
            id = "suite_ui_pattern",
            group = SettingsGroupId.APPEARANCE_LANGUAGE,
            titleEn = "Suite UI Pattern (5 Flagship Themes)",
            titleHi = "सुइट UI पैटर्न (5 प्रमुख थीम)",
            helperEn = "Customize the shared card framing & look synced across Main, Parent, and Transport.",
            helperHi = "मेन, पैरेंट और ट्रांसपोर्ट ऐप्स में दिखने वाले साझा कार्ड पैटर्न को चुनें।",
            keywordsEn = "ui pattern theme liquid glass vintage register swiss minimal command hud campus folio customization style",
            keywordsHi = "पैटर्न थीम लिक्विड ग्लास विंटेज रजिस्टर स्विस कमांड कैंपस फोलियो स्टाइल कस्टमाइज़ेशन",
            controllingModule = null,
            testTag = "settings_entry_suite_ui_pattern",
            icon = Icons.Default.Palette,
            action = SettingsJumpAction.OPEN_GROUP_PAGE,
            canAccess = { true },
            canEdit = { true }
        ),
        SettingsEntryMeta(
            id = "app_display_language",
            group = SettingsGroupId.APPEARANCE_LANGUAGE,
            titleEn = "App Display Language (Hindi / English Labels)",
            titleHi = "ऐप प्रदर्शन भाषा (हिंदी / अंग्रेज़ी लेबल)",
            helperEn = "Switch navigation bars, section cards, and module screens between Hindi and English labels.",
            helperHi = "नेविगेशन बार, सेक्शन कार्ड व स्क्रीन लेबल को हिंदी या अंग्रेज़ी में बदलें।",
            keywordsEn = "language hindi english labels bhasha translation",
            keywordsHi = "भाषा हिंदी अंग्रेज़ी लेबल अनुवाद",
            controllingModule = null,
            testTag = "settings_entry_language_toggle",
            icon = Icons.Default.Tune,
            action = SettingsJumpAction.OPEN_GROUP_PAGE,
            canAccess = { true },
            canEdit = { true }
        ),

        // ==================== GROUP 8: DATA, BACKUP & ACCOUNT ====================
        SettingsEntryMeta(
            id = "privacy_and_data_dpdp_hub",
            group = SettingsGroupId.DATA_BACKUP_ACCOUNT,
            titleEn = "Privacy & Data (DPDP Readiness)",
            titleHi = "गोपनीयता और डेटा (DPDP)",
            helperEn = "School privacy profile, grievance officer, consent register, data requests, retention rules, erasure & incident log.",
            helperHi = "स्कूल गोपनीयता प्रोफ़ाइल, शिकायत अधिकारी, सहमति रजिस्टर, डेटा अनुरोध, अवधि नियम, विलोपन व घटना लॉग।",
            keywordsEn = "privacy dpdp consent data requests grievance officer retention erasure anonymise incident breach notice",
            keywordsHi = "गोपनीयता सहमति डेटा अनुरोध शिकायत अधिकारी अवधि विलोपन घटना लॉग",
            controllingModule = AppModule.SETTINGS,
            testTag = "settings_entry_privacy_data_hub",
            icon = Icons.Default.AdminPanelSettings,
            action = SettingsJumpAction.OPEN_PRIVACY_DATA_HUB,
            canAccess = { it.canManagePrivacyHub },
            canEdit = { it.canManagePrivacyHub }
        ),
        SettingsEntryMeta(
            id = "json_offline_backup_restore",
            group = SettingsGroupId.DATA_BACKUP_ACCOUNT,
            titleEn = "JSON Offline Backup & Restore (All Schools / Single School)",
            titleHi = "JSON ऑफ़लाइन बैकअप व रीस्टोर (सभी स्कूल / एक स्कूल)",
            helperEn = "Export or share a portable JSON backup file, or restore a v3/legacy JSON backup into this organisation.",
            helperHi = "पोर्टेबल JSON बैकअप फ़ाइल सेव या शेयर करें, अथवा पुराना JSON बैकअप रीस्टोर करें।",
            keywordsEn = "json offline backup restore export save share import v3 legacy multi school",
            keywordsHi = "JSON ऑफ़लाइन बैकअप रीस्टोर सेव शेयर इम्पोर्ट",
            controllingModule = AppModule.SETTINGS,
            testTag = "settings_entry_json_backup",
            icon = Icons.Default.Backup,
            action = SettingsJumpAction.OPEN_GROUP_PAGE,
            canAccess = { it.canEdit(AppModule.SETTINGS) },
            canEdit = { it.canEdit(AppModule.SETTINGS) }
        ),
        SettingsEntryMeta(
            id = "marks_csv_import_template",
            group = SettingsGroupId.DATA_BACKUP_ACCOUNT,
            titleEn = "Marks CSV Import & Sample Marks CSV Template",
            titleHi = "अंक CSV इम्पोर्ट व सैंपल अंक CSV टेम्पलेट",
            helperEn = "Import student exam marks from a CSV spreadsheet or download the sample Marks CSV template.",
            helperHi = "CSV स्प्रेडशीट से परीक्षा अंक इम्पोर्ट करें या सैंपल अंक CSV टेम्पलेट डाउनलोड करें।",
            keywordsEn = "marks csv import sample template spreadsheet exam scores",
            keywordsHi = "अंक CSV इम्पोर्ट सैंपल टेम्पलेट परीक्षा",
            controllingModule = AppModule.MARKS,
            testTag = "settings_entry_marks_csv_import",
            icon = Icons.Default.UploadFile,
            action = SettingsJumpAction.OPEN_GROUP_PAGE,
            canAccess = { it.canEdit(AppModule.SETTINGS) || it.canEdit(AppModule.MARKS) },
            canEdit = { it.canEdit(AppModule.SETTINGS) || it.canEdit(AppModule.MARKS) }
        ),
        SettingsEntryMeta(
            id = "zip_backup_and_csv_export",
            group = SettingsGroupId.DATA_BACKUP_ACCOUNT,
            titleEn = "Full ZIP Backup & Human-Readable CSV Exports",
            titleHi = "पूर्ण ZIP बैकअप व पठनीय CSV फ़ाइल निर्यात",
            helperEn = "Open the Backup & Export screen to create a complete ZIP containing backup.json + 10 CSV spreadsheets.",
            helperHi = "backup.json और 10 CSV शीट्स वाला पूर्ण ZIP बैकअप बनाने या रीस्टोर करने के लिए खोलें।",
            keywordsEn = "zip backup csv export restore history full organisation",
            keywordsHi = "ZIP बैकअप CSV निर्यात रीस्टोर इतिहास",
            controllingModule = AppModule.SETTINGS,
            testTag = "settings_entry_zip_backup_export",
            icon = Icons.Default.Backup,
            action = SettingsJumpAction.OPEN_ZIP_BACKUP_EXPORT,
            canAccess = { it.canUseBackupExport },
            canEdit = { it.canUseBackupExport }
        ),
        SettingsEntryMeta(
            id = "organisation_and_account_controls",
            group = SettingsGroupId.DATA_BACKUP_ACCOUNT,
            titleEn = "Organisation & Account (Switch Org, Sign Out, Leave / Delete Org)",
            titleHi = "संगठन व खाता (संगठन बदलें, साइन आउट, संगठन छोड़ें / हटाएँ)",
            helperEn = "View signed-in Google account, switch organisation, upload local phone data, sign out, or leave/delete org.",
            helperHi = "लॉगिन खाता देखें, संगठन बदलें, लोकल डेटा अपलोड करें, साइन आउट करें या संगठन हटाएँ।",
            keywordsEn = "organisation account switch org sign out leave delete organisation upload local phone data",
            keywordsHi = "संगठन खाता साइन आउट बदलें हटाएँ लोकल डेटा",
            controllingModule = null,
            testTag = "settings_entry_org_account",
            icon = Icons.Default.Settings,
            action = SettingsJumpAction.OPEN_GROUP_PAGE,
            canAccess = { true },
            canEdit = { true }
        ),
        SettingsEntryMeta(
            id = "subscription_remove_ads_privacy",
            group = SettingsGroupId.DATA_BACKUP_ACCOUNT,
            titleEn = "School Plans, Ad-Free Pass & Privacy Choices",
            titleHi = "स्कूल प्लान, विज्ञापन-मुक्त पास व गोपनीयता विकल्प",
            helperEn = "Manage school plans & child limits, view ad-free status, or review UMP privacy choices.",
            helperHi = "स्कूल प्लान व छात्र सीमा प्रबंधित करें, विज्ञापन-मुक्त स्थिति देखें या गोपनीयता विकल्प चुनें।",
            keywordsEn = "school plans remove ads subscription ad free pass privacy choices billing child limit aarambh vikas unnati shikhar aseem",
            keywordsHi = "स्कूल प्लान विज्ञापन हटाएँ सदस्यता गोपनीयता प्लान आरंभ विकास उन्नति शिखर असीम",
            controllingModule = null,
            testTag = "settings_entry_subscription_ads",
            icon = Icons.Default.WorkspacePremium,
            action = SettingsJumpAction.OPEN_GROUP_PAGE,
            canAccess = { true },
            canEdit = { it.isOwner }
        ),
        SettingsEntryMeta(
            id = "about_legal_delete_account",
            group = SettingsGroupId.DATA_BACKUP_ACCOUNT,
            titleEn = "About, Privacy Policy, Terms, Contact Support & Delete Account",
            titleHi = "ऐप जानकारी, गोपनीयता नीति, शर्तें, सहायता व खाता हटाएँ",
            helperEn = "View app version, privacy policy, terms of use, support email, or permanently delete your account.",
            helperHi = "ऐप संस्करण, गोपनीयता नीति, उपयोग की शर्तें, सहायता ईमेल देखें या अपना खाता हटाएँ।",
            keywordsEn = "about version privacy policy terms support email delete my account",
            keywordsHi = "जानकारी संस्करण गोपनीयता नीति शर्तें सहायता खाता हटाएँ",
            controllingModule = null,
            testTag = "settings_entry_about_legal",
            icon = Icons.Default.Settings,
            action = SettingsJumpAction.OPEN_GROUP_PAGE,
            canAccess = { true },
            canEdit = { true }
        ),
        SettingsEntryMeta(
            id = "app_lock_biometric_security",
            group = SettingsGroupId.DATA_BACKUP_ACCOUNT,
            titleEn = "App Lock (Fingerprint / Face / Phone PIN)",
            titleHi = "ऐप लॉक (फ़िंगरप्रिंट / फेस / फ़ोन पिन)",
            helperEn = "Optionally lock the app on this phone using your fingerprint, face, or phone screen lock with a configurable grace delay.",
            helperHi = "इस फ़ोन पर फ़िंगरप्रिंट, फेस या फ़ोन स्क्रीन लॉक से ऐप लॉक चालू करें व समय चुनें।",
            keywordsEn = "app lock security fingerprint face biometric pin pattern screen lock grace delay",
            keywordsHi = "ऐप लॉक सुरक्षा फ़िंगरप्रिंट फेस बायोमेट्रिक पिन पैटर्न स्क्रीन लॉक",
            controllingModule = null,
            testTag = "settings_entry_app_lock",
            icon = Icons.Default.Settings,
            action = SettingsJumpAction.OPEN_GROUP_PAGE,
            canAccess = { true },
            canEdit = { true }
        ),
        SettingsEntryMeta(
            id = "privacy_safe_crash_reporting",
            group = SettingsGroupId.DATA_BACKUP_ACCOUNT,
            titleEn = "Share Crash Reports (Privacy-Safe Diagnostics)",
            titleHi = "क्रैश रिपोर्ट भेजें (गोपनीयता-सुरक्षित)",
            helperEn = "Toggle crash reporting (sends crash traces, device info, and an installation ID; zero school or personal data).",
            helperHi = "क्रैश रिपोर्ट चालू या बंद करें (क्रैश ट्रेस, डिवाइस जानकारी व इंस्टॉलेशन आईडी जाती है; स्कूल/व्यक्तिगत डेटा नहीं)।",
            keywordsEn = "crash reports crashlytics diagnostics error logs privacy safe share crash",
            keywordsHi = "क्रैश रिपोर्ट त्रुटि लॉग गोपनीयता डायग्नोस्टिक्स",
            controllingModule = null,
            testTag = "settings_entry_crash_reporting",
            icon = Icons.Default.Settings,
            action = SettingsJumpAction.OPEN_GROUP_PAGE,
            canAccess = { true },
            canEdit = { true }
        ),
        SettingsEntryMeta(
            id = "screenshot_protection_flag_secure",
            group = SettingsGroupId.DATA_BACKUP_ACCOUNT,
            titleEn = "Block Screenshots & Screen Recording",
            titleHi = "स्क्रीनशॉट और स्क्रीन रिकॉर्डिंग रोकें",
            helperEn = "Optional extra privacy (default OFF): blanks screenshots and recent-apps preview while using the app.",
            helperHi = "वैकल्पिक अतिरिक्त सुरक्षा (डिफ़ॉल्ट बंद): ऐप खोलते समय स्क्रीनशॉट और रीसेंट प्रीव्यू रोकता है।",
            keywordsEn = "screenshot screen recording privacy flag secure recents block capture",
            keywordsHi = "स्क्रीनशॉट स्क्रीन रिकॉर्डिंग सुरक्षा गोपनीयता रोकें",
            controllingModule = null,
            testTag = "settings_entry_screenshot_protection",
            icon = Icons.Default.Settings,
            action = SettingsJumpAction.OPEN_GROUP_PAGE,
            canAccess = { true },
            canEdit = { true }
        )
    )

    fun visibleGroups(uiState: SchoolUiState): List<SettingsGroupId> =
        SettingsGroupId.entries.filter { it.canAccess(uiState) }

    fun entriesForGroup(group: SettingsGroupId, uiState: SchoolUiState): List<SettingsEntryMeta> =
        allEntries.filter { it.group == group && it.canAccess(uiState) }

    fun visibleEntries(uiState: SchoolUiState): List<SettingsEntryMeta> =
        allEntries.filter { it.canAccess(uiState) }

    fun scatteredConfigEntries(): List<SettingsEntryMeta> =
        allEntries.filter { it.isScatteredConfigLink }

    fun searchEntries(query: String, uiState: SchoolUiState): List<SettingsEntryMeta> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        val tokens = trimmed.lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
        return visibleEntries(uiState).filter { entry ->
            val haystack = buildString {
                append(entry.titleEn).append(' ')
                append(entry.titleHi).append(' ')
                append(entry.helperEn).append(' ')
                append(entry.helperHi).append(' ')
                append(entry.keywordsEn).append(' ')
                append(entry.keywordsHi).append(' ')
                append(entry.group.titleEn).append(' ')
                append(entry.group.titleHi).append(' ')
                if (entry.scatteredConfigType != null) {
                    append(entry.scatteredConfigType).append(' ')
                }
            }.lowercase()
            tokens.all { token -> haystack.contains(token) }
        }
    }

    fun isDebugToolsEnabled(): Boolean = BuildConfig.DEBUG
}
