package com.example.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.domain.AppModule

enum class NavSection(
    val id: String,
    val route: String,
    val titleEn: String,
    val titleHi: String,
    val compactLabelEn: String,
    val compactLabelHi: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val navTestTag: String
) {
    HOME(
        id = "home",
        route = AppRoutes.ROUTE_DASHBOARD,
        titleEn = "Home",
        titleHi = "होम",
        compactLabelEn = "Home",
        compactLabelHi = "होम",
        selectedIcon = Icons.Filled.Home,
        unselectedIcon = Icons.Outlined.Home,
        navTestTag = "nav_home"
    ),
    STUDENTS(
        id = "students",
        route = AppRoutes.ROUTE_SECTION_STUDENTS,
        titleEn = "Students",
        titleHi = "छात्र",
        compactLabelEn = "Students",
        compactLabelHi = "छात्र",
        selectedIcon = Icons.Filled.Groups,
        unselectedIcon = Icons.Outlined.Groups,
        navTestTag = "nav_students"
    ),
    ACADEMICS(
        id = "academics",
        route = AppRoutes.ROUTE_SECTION_ACADEMICS,
        titleEn = "Academics",
        titleHi = "शैक्षणिक",
        compactLabelEn = "Academics",
        compactLabelHi = "शैक्षणिक",
        selectedIcon = Icons.Filled.School,
        unselectedIcon = Icons.Outlined.School,
        navTestTag = "nav_academics"
    ),
    FINANCE_OPS(
        id = "finance_ops",
        route = AppRoutes.ROUTE_SECTION_FINANCE,
        titleEn = "Finance & Ops",
        titleHi = "वित्त व संचालन",
        compactLabelEn = "Finance",
        compactLabelHi = "वित्त",
        selectedIcon = Icons.Filled.AccountBalanceWallet,
        unselectedIcon = Icons.Outlined.AccountBalanceWallet,
        navTestTag = "nav_finance"
    ),
    MANAGE(
        id = "manage",
        route = AppRoutes.ROUTE_SECTION_MANAGE,
        titleEn = "Manage",
        titleHi = "प्रबंधन",
        compactLabelEn = "Manage",
        compactLabelHi = "प्रबंधन",
        selectedIcon = Icons.Filled.Tune,
        unselectedIcon = Icons.Outlined.Tune,
        navTestTag = "nav_manage"
    )
}

enum class SectionCardGroup(
    val titleEn: String,
    val titleHi: String
) {
    STUDENTS_DIRECTORY("Directory & Admissions", "डायरेक्टरी व प्रवेश"),
    STUDENTS_RECORDS("Records, Communication & Campus", "दस्तावेज़, संपर्क व परिसर"),
    ACADEMICS_EXAMS("Exams & Marks", "परीक्षा व अंक"),
    ACADEMICS_REPORTS("Reports & Analysis", "रिपोर्ट व विश्लेषण"),
    ACADEMICS_DAILY("Attendance, Diary & Staff", "हाज़िरी, डायरी व शिक्षक"),
    FINANCE_ACCOUNTS("Fees & Accounts", "शुल्क व लेखा"),
    FINANCE_OPS("Campus Operations", "परिसर संचालन"),
    MANAGE_ORG("Organisation & Members", "संगठन व सदस्य"),
    MANAGE_DATA("Subscription & Backup", "सदस्यता व बैकअप")
}

data class RouteInfo(
    val route: String,
    val parentSection: NavSection,
    val isTopLevelDestination: Boolean,
    val titleEn: String,
    val titleHi: String,
    val controllingModule: AppModule?,
    val needsSchool: Boolean,
    val group: SectionCardGroup? = null,
    val showOnSectionHome: Boolean = true,
    val sortOrder: Int = 0,
    val icon: ImageVector = Icons.Default.School,
    val testTag: String = "route_$route",
    val viewOnlyDescriptionEn: String = "",
    val editDescriptionEn: String = "",
    val viewOnlyDescriptionHi: String = "",
    val editDescriptionHi: String = "",
    val canEditResolver: (SchoolUiState) -> Boolean = { state ->
        controllingModule != null && state.canEdit(controllingModule)
    },
    val canAccess: (SchoolUiState) -> Boolean,
    val statusBadge: (SchoolUiState, Boolean) -> Pair<String, Boolean>? = { _, _ -> null }
)
