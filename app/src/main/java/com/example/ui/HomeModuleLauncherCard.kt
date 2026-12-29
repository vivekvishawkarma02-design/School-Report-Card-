package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Comment
import androidx.compose.material.icons.filled.CurrencyRupee
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import com.example.domain.AppModule
import com.example.domain.i18n.suiteUiStr
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.SectionHeader
import com.example.ui.theme.AppTheme
import com.example.ui.design.DesignTokens

private data class HomeModuleTile(
    val id: String,
    val titleEn: String,
    val titleHi: String,
    val icon: ImageVector,
    val onClick: () -> Unit
)

private data class HomeModuleGroup(
    val id: String,
    val titleEn: String,
    val titleHi: String,
    val tiles: List<HomeModuleTile>
)

/**
 * Grouped Home launcher organized into 6 calm functional sections
 * (Academics, Money, People, Communication, Transport, Settings), filtered by
 * the signed-in member's existing module permissions.
 */
@Composable
fun HomeModuleLauncherCard(
    uiState: SchoolUiState,
    isHindi: Boolean,
    onNavigateToAttendance: () -> Unit,
    onNavigateToMarks: () -> Unit,
    onNavigateToExams: () -> Unit,
    onNavigateToTimetable: () -> Unit,
    onNavigateToReports: () -> Unit,
    onNavigateToResultAnalysis: () -> Unit,
    onNavigateToFees: () -> Unit,
    onNavigateToCashBook: () -> Unit,
    onNavigateToSalary: () -> Unit,
    onNavigateToStock: () -> Unit,
    onNavigateToStudentRegister: () -> Unit,
    onNavigateToEnquiry: () -> Unit,
    onNavigateToTeachers: () -> Unit,
    onNavigateToMembers: () -> Unit,
    onNavigateToGatePass: () -> Unit,
    onNavigateToClassDiary: () -> Unit,
    onNavigateToRemarks: () -> Unit,
    onNavigateToBirthdays: () -> Unit,
    onNavigateToCertificates: () -> Unit,
    onNavigateToTransport: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToBackupExport: () -> Unit,
    onOpenSubscriptionScreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val groups = buildList {
        val academics = buildList {
            if (uiState.canView(AppModule.ATTENDANCE)) {
                add(HomeModuleTile("attendance", "Attendance", "उपस्थिति", Icons.Default.Checklist, onNavigateToAttendance))
            }
            if (uiState.canView(AppModule.MARKS)) {
                add(HomeModuleTile("marks", "Marks", "अंक प्रविष्टि", Icons.Default.EditNote, onNavigateToMarks))
            }
            if (uiState.canView(AppModule.EXAMS)) {
                add(HomeModuleTile("exams", "Exams", "परीक्षा", Icons.Default.FactCheck, onNavigateToExams))
            }
            if (uiState.canView(AppModule.TIMETABLE)) {
                add(HomeModuleTile("timetable", "Timetable", "समय सारणी", Icons.Default.CalendarMonth, onNavigateToTimetable))
            }
            if (uiState.canView(AppModule.REPORTS)) {
                add(HomeModuleTile("reports", "Report Cards", "रिपोर्ट कार्ड", Icons.AutoMirrored.Filled.Assignment, onNavigateToReports))
            }
            if (uiState.canView(AppModule.RESULT_ANALYSIS)) {
                add(HomeModuleTile("result_analysis", "Result Analysis", "परिणाम विश्लेषण", Icons.Default.Assessment, onNavigateToResultAnalysis))
            }
        }
        if (academics.isNotEmpty()) {
            add(HomeModuleGroup("academics", "Academics", "शैक्षणिक", academics))
        }

        val money = buildList {
            if (uiState.canViewFees) {
                add(HomeModuleTile("fees", "Fees", "शुल्क प्रबंधन", Icons.Default.CurrencyRupee, onNavigateToFees))
            }
            if (uiState.canView(AppModule.CASH_BOOK)) {
                add(HomeModuleTile("cash_book", "Cash Book", "कैश बुक", Icons.Default.AccountBalanceWallet, onNavigateToCashBook))
            }
            if (uiState.canView(AppModule.SALARY)) {
                add(HomeModuleTile("salary", "Salary", "स्टाफ वेतन", Icons.Default.Payments, onNavigateToSalary))
            }
            if (uiState.canView(AppModule.STOCK)) {
                add(HomeModuleTile("stock", "Stock", "स्टॉक", Icons.Default.Inventory2, onNavigateToStock))
            }
        }
        if (money.isNotEmpty()) {
            add(HomeModuleGroup("money", "Money", "वित्त व शुल्क", money))
        }

        val people = buildList {
            if (uiState.canViewStudentRegister || uiState.canView(AppModule.STUDENTS)) {
                add(HomeModuleTile("students", "Students", "छात्र रजिस्टर", Icons.Default.School, onNavigateToStudentRegister))
            }
            if (uiState.canView(AppModule.ENQUIRY)) {
                add(HomeModuleTile("enquiry", "Enquiry", "प्रवेश पूछताछ", Icons.Default.PersonAdd, onNavigateToEnquiry))
            }
            if (uiState.canView(AppModule.TEACHERS)) {
                add(HomeModuleTile("teachers", "Teachers", "शिक्षक", Icons.Default.Groups, onNavigateToTeachers))
            }
            if (uiState.canManageMembers() || uiState.isAdmin) {
                add(HomeModuleTile("members", "Staff & Roles", "सदस्य व भूमिकाएँ", Icons.Default.Badge, onNavigateToMembers))
            }
            if (uiState.canView(AppModule.GATE)) {
                add(HomeModuleTile("gate_pass", "Gate Pass", "गेट पास", Icons.Default.FactCheck, onNavigateToGatePass))
            }
        }
        if (people.isNotEmpty()) {
            add(HomeModuleGroup("people", "People", "छात्र व स्टाफ", people))
        }

        val communication = buildList {
            if (uiState.canViewClassDiary) {
                add(HomeModuleTile("class_diary", "Class Diary", "क्लास डायरी", Icons.AutoMirrored.Filled.MenuBook, onNavigateToClassDiary))
            }
            if (uiState.canView(AppModule.STUDENT_REMARKS)) {
                add(HomeModuleTile("remarks", "Remarks & PTM", "टिप्पणी व PTM", Icons.Default.Comment, onNavigateToRemarks))
            }
            if (uiState.canView(AppModule.STUDENTS) || uiState.canViewStudentRegister) {
                add(HomeModuleTile("birthdays", "Birthdays", "जन्मदिन", Icons.Default.Cake, onNavigateToBirthdays))
            }
            if (uiState.canView(AppModule.CERTIFICATES)) {
                add(HomeModuleTile("certificates", "Certificates", "प्रमाणपत्र", Icons.Default.Badge, onNavigateToCertificates))
            }
        }
        if (communication.isNotEmpty()) {
            add(HomeModuleGroup("communication", "Communication", "संवाद व प्रमाणपत्र", communication))
        }

        val transport = buildList {
            if (uiState.canView(AppModule.TRANSPORT)) {
                add(HomeModuleTile("transport", "Transport", "परिवहन व बस", Icons.Default.DirectionsBus, onNavigateToTransport))
            }
        }
        if (transport.isNotEmpty()) {
            add(HomeModuleGroup("transport", "Transport", "परिवहन", transport))
        }

        val settings = buildList {
            add(HomeModuleTile("settings", "Settings", "सेटिंग्स", Icons.Default.Settings, onNavigateToSettings))
            if (uiState.isOwner) {
                add(HomeModuleTile("plan", "School Plan", "स्कूल प्लान", Icons.Default.WorkspacePremium, onOpenSubscriptionScreen))
            }
            if (uiState.canView(AppModule.SETTINGS)) {
                add(HomeModuleTile("backup", "Backup & Export", "बैकअप व एक्सपोर्ट", Icons.Default.CloudDownload, onNavigateToBackupExport))
            }
        }
        if (settings.isNotEmpty()) {
            add(HomeModuleGroup("settings", "Settings", "सेटिंग्स", settings))
        }
    }

    if (groups.isEmpty()) return

    var expanded by remember { mutableStateOf(false) }
    val totalModules = remember(groups) { groups.sumOf { it.tiles.size } }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_grouped_module_launcher"),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)
    ) {
        SectionHeader(
            title = suiteUiStr(isHindi, "सभी मॉड्यूल ($totalModules)", "All Modules ($totalModules)"),
            actionLabel = if (expanded) {
                suiteUiStr(isHindi, "छुपाएँ", "Hide")
            } else {
                suiteUiStr(isHindi, "खोलें", "Browse")
            },
            onAction = { expanded = !expanded },
            modifier = Modifier.testTag("home_modules_toggle_chip")
        )
        if (!expanded) return@Column

        groups.forEach { group ->
            SectionHeader(
                title = suiteUiStr(isHindi, group.titleHi, group.titleEn),
                modifier = Modifier.testTag("home_section_${group.id}")
            )
            group.tiles.chunked(2).forEach { rowTiles ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)
                ) {
                    rowTiles.forEach { tile ->
                        GlassCard(
                            intensity = GlassIntensity.Subtle,
                            onClick = tile.onClick,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("home_module_${tile.id}")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = tile.icon,
                                    contentDescription = null,
                                    tint = AppTheme.colors.primaryAccent
                                )
                                Text(
                                    text = suiteUiStr(isHindi, tile.titleHi, tile.titleEn),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = AppTheme.colors.textPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                    if (rowTiles.size == 1) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
