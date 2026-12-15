package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PersonOff
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.StudentEntity
import com.example.domain.SchoolCertificateRecord
import com.example.domain.StudentLeavingEngine
import com.example.domain.StudentLibraryClearanceSummary
import com.example.ui.design.formatIndianRupees
import com.example.ui.design.formatIstDateDdMmmYyyy
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassTextField

/**
 * M7 PART 3 — Dues warning dialog shown BEFORE issuing a Transfer Certificate when the student
 * has outstanding dues computed by [com.example.domain.FeeCollectionEngine].
 *
 * Offers:
 * 1. "Collect now" -> navigates directly to Fee Collection for this student.
 * 2. "Proceed anyway" (Owner-only) -> requires mandatory reason (>= 3 chars) and records
 *    computed TC wording (`Dues pending: ₹X`) plus `tcProceedWithDues` audit log.
 */
@Composable
fun LeavingDuesWarningDialog(
    student: StudentEntity,
    duesSummary: StudentLeavingEngine.StudentLeavingDuesSummary,
    isOwner: Boolean,
    isHindi: Boolean,
    onCollectNow: () -> Unit,
    onProceedAnyway: (reason: String, customWording: String) -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    var showOverrideForm by remember { mutableStateOf(false) }
    var overrideReason by remember { mutableStateOf("") }
    var customWording by remember(duesSummary.computedTcDuesWording) {
        mutableStateOf(duesSummary.computedTcDuesWording)
    }
    var localError by remember { mutableStateOf<String?>(null) }

    GlassDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Default.WarningAmber,
        title = if (isHindi) "TC से पहले बकाया शुल्क जाँचें" else "Pending Dues Before TC",
        subtitle = "${student.name} (${student.className}-${student.section} • ${student.admNo})",
        confirmLabel = if (showOverrideForm) {
            if (isHindi) "बकाया के साथ आगे बढ़ें" else "Proceed with Dues"
        } else {
            if (isHindi) "अभी शुल्क जमा करें" else "Collect Now"
        },
        isDestructiveConfirm = showOverrideForm,
        confirmTestTag = if (showOverrideForm) "leaving_dues_proceed_confirm_button" else "leaving_dues_collect_now_button",
        onConfirm = {
            if (!showOverrideForm) {
                onCollectNow()
            } else {
                val trimmed = overrideReason.trim()
                if (trimmed.length < 3) {
                    localError = if (isHindi) {
                        "कृपया बकाया के साथ TC जारी करने का कारण दर्ज करें (कम से कम 3 अक्षर)।"
                    } else {
                        "Please enter a reason for issuing TC with pending dues (at least 3 characters)."
                    }
                } else {
                    onProceedAnyway(trimmed, customWording.trim())
                }
            }
        },
        dismissLabel = if (isHindi) "रद्द करें" else "Cancel",
        dismissTestTag = "leaving_dues_dismiss_button",
        onDismiss = onDismiss
    ) {
        Surface(
            color = cs.errorContainer,
            contentColor = cs.onErrorContainer,
            shape = RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.md),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("leaving_dues_total_banner")
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = if (isHindi) {
                        "कुल बकाया: ${formatIndianRupees(duesSummary.totalRemainingDueRs)}"
                    } else {
                        "Total Pending Due: ${formatIndianRupees(duesSummary.totalRemainingDueRs)}"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = cs.onErrorContainer
                )
                Text(
                    text = if (isHindi) {
                        "TC पर स्वचालित रूप से दर्ज होगा: \"${duesSummary.computedTcDuesWording}\""
                    } else {
                        "TC will state: \"${duesSummary.computedTcDuesWording}\""
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onErrorContainer
                )
            }
        }

        if (duesSummary.itemisedLines.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (isHindi) "बकाया विवरण:" else "Itemised breakdown:",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = cs.onSurfaceVariant
            )
            duesSummary.itemisedLines.forEach { item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = if (isHindi) item.labelHi else item.labelEn,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = formatIndianRupees(item.amountRs),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.error
                    )
                }
            }
        }

        if (duesSummary.refundableCautionDueRs > 0) {
            Spacer(modifier = Modifier.height(6.dp))
            com.example.ui.designsystem.StatusMessageBox(
                tone = com.example.ui.designsystem.StatusMessageTone.INFO,
                icon = Icons.Default.AccountBalanceWallet,
                title = if (isHindi) {
                    "वापसी देय: ${formatIndianRupees(duesSummary.refundableCautionDueRs)}"
                } else {
                    "Refund due: ${formatIndianRupees(duesSummary.refundableCautionDueRs)}"
                },
                message = if (isHindi) {
                    "छात्र द्वारा जमा की गई वापसी योग्य जमानत — विद्यालय छोड़ने के समय अलग से लौटाएं।"
                } else {
                    "Refundable caution deposit paid by student — settle refund separately at leaving."
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("leaving_refundable_caution_banner")
            )
        }

        if (isOwner) {
            Spacer(modifier = Modifier.height(8.dp))
            if (!showOverrideForm) {
                OutlinedButton(
                    onClick = { showOverrideForm = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("leaving_dues_proceed_anyway_toggle")
                ) {
                    Text(
                        text = if (isHindi) "फिर भी आगे बढ़ें (केवल संस्था स्वामी)" else "Proceed Anyway (Owner Only)"
                    )
                }
            } else {
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                GlassTextField(
                    value = overrideReason,
                    onValueChange = {
                        overrideReason = it
                        localError = null
                    },
                    label = if (isHindi) {
                        "बकाया के साथ TC देने का कारण (अनिवार्य)"
                    } else {
                        "Reason to proceed with dues (required)"
                    },
                    singleLine = false,
                    modifier = Modifier.testTag("leaving_dues_override_reason_input")
                )
                Spacer(modifier = Modifier.height(6.dp))
                GlassTextField(
                    value = customWording,
                    onValueChange = { customWording = it },
                    label = if (isHindi) {
                        "TC पर शुल्क स्थिति (बकाया रहते हुए 'बकाया रहित' नहीं लिखा जा सकता)"
                    } else {
                        "TC dues wording (cannot be set to Cleared while due > ₹0)"
                    },
                    singleLine = true,
                    modifier = Modifier.testTag("leaving_dues_custom_wording_input")
                )
                if (localError != null) {
                    Text(
                        text = localError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.error
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedButton(
                    onClick = onCollectNow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("leaving_dues_collect_secondary_button")
                ) {
                    Text(text = if (isHindi) "अभी शुल्क जमा करें" else "Collect Fee Now Instead")
                }
            }
        }
    }
}

/**
 * M7 PART 2 — Final irreversible confirmation dialog for the ONE atomic "Leave School" step
 * (used both when issuing a TC and when marking a student Left without TC).
 */
@Composable
fun LeaveSchoolConfirmDialog(
    student: StudentEntity,
    issueTc: Boolean,
    initialDateIso: String,
    initialReason: String,
    tcDuesWording: String = "",
    refundableCautionDueRs: Int = 0,
    activePickupsCount: Int = 0,
    openGatePassesCount: Int = 0,
    originalDocumentsToReturn: List<String> = emptyList(),
    libraryClearance: StudentLibraryClearanceSummary? = null,
    isHindi: Boolean,
    onConfirm: (dateIso: String, reason: String) -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    var dateIso by remember(initialDateIso) { mutableStateOf(initialDateIso) }
    var reason by remember(initialReason) { mutableStateOf(initialReason) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val consequences = remember(student.usesTransport, issueTc, activePickupsCount, openGatePassesCount, tcDuesWording, isHindi) {
        buildList {
            if (issueTc) {
                add(
                    if (isHindi) {
                        "ट्रांसफर सर्टिफिकेट (TC) जारी होगा — शुल्क स्थिति: \"$tcDuesWording\""
                    } else {
                        "Transfer Certificate (TC) will be issued — Dues: \"$tcDuesWording\""
                    }
                )
            }
            add(
                if (isHindi) {
                    "छात्र को विद्यालय छोड़ने की स्थिति में चिह्नित किया जाएगा और सक्रिय सूचियों, उपस्थिति व नए शुल्क से हटाया जाएगा (पुरानी रसीदें सुरक्षित रहेंगी)।"
                } else {
                    "Student will be marked Left and hidden from active lists; attendance & new fee collection will be blocked (past receipts stay readable)."
                }
            )
            if (student.usesTransport || student.transportRouteName.isNotBlank()) {
                add(
                    if (isHindi) {
                        "परिवहन (${student.transportRouteName.ifBlank { "रूट" }}) इस माह के अंत तक रुक जाएगा और पिछला बकाया सुरक्षित रहेगा।"
                    } else {
                        "Transport (${student.transportRouteName.ifBlank { "Route" }}) will stop at end of leaving month while preserving past unpaid dues."
                    }
                )
            }
            add(
                if (isHindi) {
                    "अधिकृत पिकअप व्यक्ति बंद किए जाएंगे${if (activePickupsCount > 0) " ($activePickupsCount)" else ""} और आगामी गेट पास रद्द होंगे${if (openGatePassesCount > 0) " ($openGatePassesCount)" else ""}।"
                } else {
                    "Authorized pickup persons will be closed${if (activePickupsCount > 0) " ($activePickupsCount)" else ""} and open/future gate passes cancelled${if (openGatePassesCount > 0) " ($openGatePassesCount)" else ""}."
                }
            )
            add(
                if (isHindi) {
                    "सभी बदलाव एक ही चरण में सुरक्षित होंगे और ऑडिट लॉग में दर्ज होंगे।"
                } else {
                    "All updates commit in ONE atomic step and are recorded in the audit log."
                }
            )
        }
    }

    GlassDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Default.PersonOff,
        title = if (issueTc) {
            if (isHindi) "TC जारी करें और छात्र को विद्यालय छोड़ना चिह्नित करें?" else "Issue TC & Leave School?"
        } else {
            if (isHindi) "छात्र को विद्यालय छोड़ना चिह्नित करें?" else "Mark Student as Left School?"
        },
        subtitle = "${student.name} (${student.className}-${student.section} • ${student.admNo})",
        confirmLabel = if (issueTc) {
            if (isHindi) "हाँ, TC जारी करें" else "Confirm & Issue TC"
        } else {
            if (isHindi) "हाँ, छोड़ना चिह्नित करें" else "Confirm Leave School"
        },
        isDestructiveConfirm = true,
        confirmTestTag = "leave_school_confirm_button",
        onConfirm = {
            val d = dateIso.trim()
            val r = reason.trim()
            if (d.length < 10) {
                errorText = if (isHindi) "कृपया सही तिथि चुनें।" else "Please select a valid date."
                return@GlassDialog
            }
            if (r.length < 3) {
                errorText = if (isHindi) "कृपया छोड़ने का कारण दर्ज करें (कम से कम 3 अक्षर)।" else "Please enter a leaving reason (at least 3 characters)."
                return@GlassDialog
            }
            onConfirm(d, r)
        },
        dismissLabel = if (isHindi) "वापस" else "Cancel",
        dismissTestTag = "leave_school_cancel_button",
        onDismiss = onDismiss
    ) {
        Surface(
            color = cs.surfaceVariant.copy(alpha = 0.65f),
            shape = RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.md),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("leave_school_summary_card")
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                consequences.forEach { bullet ->
                    Text(
                        text = "• $bullet",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
            }
        }

        if (refundableCautionDueRs > 0) {
            Spacer(modifier = Modifier.height(6.dp))
            com.example.ui.designsystem.StatusMessageBox(
                tone = com.example.ui.designsystem.StatusMessageTone.INFO,
                icon = Icons.Default.AccountBalanceWallet,
                title = if (isHindi) {
                    "वापसी देय: ${formatIndianRupees(refundableCautionDueRs)}"
                } else {
                    "Refund due: ${formatIndianRupees(refundableCautionDueRs)}"
                },
                message = if (isHindi) {
                    "छात्र द्वारा जमा की गई वापसी योग्य जमानत — विद्यालय छोड़ते समय अलग से लौटाएं।"
                } else {
                    "Refundable caution deposit paid — settle refund separately at leaving."
                },
                modifier = Modifier.testTag("leave_school_refund_due_banner")
            )
        }

        if (originalDocumentsToReturn.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            com.example.ui.designsystem.StatusMessageBox(
                tone = com.example.ui.designsystem.StatusMessageTone.WARNING,
                icon = Icons.Default.WarningAmber,
                title = if (isHindi) {
                    "लौटाने योग्य मूल दस्तावेज़ (${originalDocumentsToReturn.size})"
                } else {
                    "Documents to Return (${originalDocumentsToReturn.size})"
                },
                message = if (isHindi) {
                    "विद्यालय के पास रखे मूल दस्तावेज़ छात्र/अभिभावक को लौटाएं: ${originalDocumentsToReturn.joinToString(", ")}"
                } else {
                    "Original documents held by the school to hand back on leaving: ${originalDocumentsToReturn.joinToString(", ")}"
                },
                modifier = Modifier.testTag("leave_school_documents_to_return_banner")
            )
        }

        if (libraryClearance != null && libraryClearance.hasWarning) {
            Spacer(modifier = Modifier.height(6.dp))
            val heldTitles = libraryClearance.heldLoans.take(3).joinToString(", ") {
                "${it.bookTitle} [${it.accessionNumber}]"
            }
            val fineText = if (libraryClearance.totalPendingFinePaise > 0L) {
                com.example.domain.LibraryMoneyFormat.formatPaise(libraryClearance.totalPendingFinePaise)
            } else ""
            val msgText = if (isHindi) {
                buildString {
                    if (libraryClearance.heldCount > 0) append("जारी पुस्तकें (${libraryClearance.heldCount}): $heldTitles। ")
                    if (fineText.isNotEmpty()) append("बकाया पुस्तकालय जुर्माना: $fineText। ")
                    append("आप चाहें तो बाद में पुस्तकालय से वापस ले सकते हैं।")
                }
            } else {
                buildString {
                    if (libraryClearance.heldCount > 0) append("Books still held (${libraryClearance.heldCount}): $heldTitles. ")
                    if (fineText.isNotEmpty()) append("Pending library dues: $fineText. ")
                    append("You can still proceed — returned books can be checked in later.")
                }
            }
            com.example.ui.designsystem.StatusMessageBox(
                tone = com.example.ui.designsystem.StatusMessageTone.WARNING,
                icon = Icons.Default.WarningAmber,
                title = if (isHindi) "पुस्तकालय बकाया / पुस्तक चेतावनी (गैर-अवरोधक)" else "Library No-Dues Warning (Non-blocking)",
                message = msgText,
                modifier = Modifier.testTag("leave_school_library_warning_banner")
            )
        }

        if (!issueTc) {
            Spacer(modifier = Modifier.height(6.dp))
            com.example.ui.design.AppDatePickerField(
                isoDateValue = dateIso,
                onIsoDateSelected = {
                    dateIso = it
                    errorText = null
                },
                label = if (isHindi) "छोड़ने की तिथि" else "Leaving Date",
                isHindi = isHindi,
                required = true,
                allowClear = false,
                fieldTestTag = "leave_school_date_input"
            )
            Spacer(modifier = Modifier.height(6.dp))
            GlassTextField(
                value = reason,
                onValueChange = {
                    reason = it
                    errorText = null
                },
                label = if (isHindi) "छोड़ने का कारण (अनिवार्य)" else "Reason for leaving (required)",
                singleLine = false,
                modifier = Modifier.testTag("leave_school_reason_input")
            )
        }

        if (errorText != null) {
            Text(
                text = errorText!!,
                style = MaterialTheme.typography.bodySmall,
                color = cs.error
            )
        }
    }
}

/**
 * M7 PART 5 — Post-TC-Cancel checklist reminding the Owner that transport and pickup persons
 * were NOT silently restored and offering quick navigation to review them.
 */
@Composable
fun TcCancelChecklistDialog(
    cert: SchoolCertificateRecord,
    checklist: StudentLeavingEngine.TcCancelChecklist,
    isHindi: Boolean,
    onOpenTransport: (() -> Unit)? = null,
    onOpenPickups: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    GlassDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Default.CheckCircle,
        title = if (isHindi) "TC रद्द हुआ — छात्र पुनः सक्रिय हैं" else "TC Cancelled — Student Restored",
        subtitle = "${cert.certificateNumber} • ${cert.studentName}",
        confirmLabel = if (isHindi) "ठीक है" else "Done",
        confirmTestTag = "tc_cancel_checklist_done_button",
        onConfirm = onDismiss,
        dismissLabel = null,
        onDismiss = onDismiss
    ) {
        Text(
            text = if (isHindi) {
                "TC रजिस्टर में 'रद्द' स्थिति में सुरक्षित है और छात्र अब पुनः सक्रिय हैं। सुरक्षा के लिए परिवहन और अधिकृत पिकअप स्वतः चालू नहीं किए गए हैं:"
            } else {
                "The TC remains marked Cancelled (serial preserved) and the student is ACTIVE again. For safety, transport and pickup persons were NOT restored automatically:"
            },
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(6.dp))

        Surface(
            color = cs.secondaryContainer.copy(alpha = 0.55f),
            shape = RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.md),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("tc_cancel_checklist_card")
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val transportLine = if (checklist.hadTransport) {
                    if (isHindi) {
                        "• क्या परिवहन फिर से असाइन करना है? (पूर्व रूट: ${checklist.previousRouteLabel.ifBlank { "हाँ" }})"
                    } else {
                        "• Re-assign transport? (Previous: ${checklist.previousRouteLabel.ifBlank { "Yes" }})"
                    }
                } else {
                    if (isHindi) "• क्या परिवहन फिर से असाइन करना है? (पहले परिवहन नहीं था)"
                    else "• Re-assign transport? (No previous transport)"
                }
                Text(
                    text = transportLine,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = cs.onSecondaryContainer
                )

                val pickupLine = if (isHindi) {
                    "• क्या अधिकृत पिकअप व्यक्ति फिर से जोड़ने हैं? (${checklist.closedPickupCount} बंद किए गए थे)"
                } else {
                    "• Re-add pickup persons? (${checklist.closedPickupCount} closed when left)"
                }
                Text(
                    text = pickupLine,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = cs.onSecondaryContainer
                )
            }
        }

        if (onOpenTransport != null && checklist.hadTransport) {
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedButton(
                onClick = {
                    onOpenTransport()
                    onDismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("tc_cancel_checklist_transport_button")
            ) {
                Text(if (isHindi) "परिवहन असाइनमेंट खोलें" else "Open Transport Assignment")
            }
        }
        if (onOpenPickups != null && checklist.closedPickupCount > 0) {
            Spacer(modifier = Modifier.height(4.dp))
            OutlinedButton(
                onClick = {
                    onOpenPickups()
                    onDismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("tc_cancel_checklist_pickups_button")
            ) {
                Text(if (isHindi) "अधिकृत पिकअप सूची खोलें" else "Review Pickup Persons")
            }
        }
    }
}

/**
 * M7 PART 5 — Owner-only re-admission dialog for a Left student with session/class/section
 * selection and N7 active-child plan limit warning + Upgrade CTA.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReadmitStudentDialog(
    student: StudentEntity,
    availableSessions: List<String>,
    availableClasses: List<String>,
    defaultSession: String,
    isHindi: Boolean,
    planLimitBlockedMessage: String? = null,
    onUpgradePlan: (() -> Unit)? = null,
    onConfirm: (session: String, className: String, section: String, reason: String) -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val sessions = remember(availableSessions, defaultSession, student.session) {
        (listOf(defaultSession, student.session) + availableSessions)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
    }
    val classes = remember(availableClasses, student.className) {
        (availableClasses + student.className)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
    }
    var selectedSession by remember(defaultSession) {
        mutableStateOf(defaultSession.ifBlank { student.session })
    }
    var selectedClass by remember(student.className) { mutableStateOf(student.className) }
    var selectedSection by remember(student.section) { mutableStateOf(student.section.ifBlank { "A" }) }
    var reason by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }

    GlassDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Default.PersonAdd,
        title = if (isHindi) "छात्र का पुनः प्रवेश" else "Re-admit Left Student",
        subtitle = "${student.name} (${student.admNo})",
        confirmLabel = if (isHindi) "पुनः प्रवेश करें" else "Confirm Re-admission",
        confirmEnabled = planLimitBlockedMessage == null,
        confirmTestTag = "readmit_confirm_button",
        onConfirm = {
            if (reason.trim().length < 3) {
                localError = if (isHindi) {
                    "कृपया पुनः प्रवेश का कारण दर्ज करें (कम से कम 3 अक्षर)।"
                } else {
                    "Please enter a reason for re-admission (at least 3 characters)."
                }
                return@GlassDialog
            }
            onConfirm(selectedSession, selectedClass, selectedSection.trim().ifBlank { "A" }, reason.trim())
        },
        dismissLabel = if (isHindi) "रद्द करें" else "Cancel",
        dismissTestTag = "readmit_cancel_button",
        onDismiss = onDismiss
    ) {
        Text(
            text = if (isHindi) {
                "पुनः प्रवेश से छात्र पुनः ACTIVE होंगे। पिछला शुल्क बकाया, रसीदें और Leaving इतिहास सुरक्षित रहेगा।"
            } else {
                "Re-admission restores the student to ACTIVE in the chosen session and class while preserving all fee dues, receipts, and leaving history."
            },
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant
        )

        if (planLimitBlockedMessage != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                color = cs.errorContainer,
                contentColor = cs.onErrorContainer,
                shape = RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.md),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("readmit_plan_limit_banner")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = planLimitBlockedMessage,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onErrorContainer
                    )
                    if (onUpgradePlan != null) {
                        Button(
                            onClick = {
                                onUpgradePlan()
                                onDismiss()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = cs.error,
                                contentColor = cs.onError
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("readmit_upgrade_plan_button")
                        ) {
                            Text(if (isHindi) "प्लान अपग्रेड करें" else "Upgrade Plan")
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (isHindi) "सत्र चुनें" else "Target Session",
            style = MaterialTheme.typography.labelMedium,
            color = cs.onSurfaceVariant
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            sessions.forEach { ses ->
                GlassChip(
                    label = ses,
                    selected = selectedSession.equals(ses, ignoreCase = true),
                    onClick = { selectedSession = ses }
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (isHindi) "कक्षा चुनें" else "Target Class",
            style = MaterialTheme.typography.labelMedium,
            color = cs.onSurfaceVariant
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            classes.take(12).forEach { cls ->
                GlassChip(
                    label = cls,
                    selected = selectedClass.equals(cls, ignoreCase = true),
                    onClick = { selectedClass = cls }
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        GlassTextField(
            value = selectedSection,
            onValueChange = { selectedSection = it.take(6).uppercase() },
            label = if (isHindi) "सेक्शन (जैसे A)" else "Section (e.g. A)",
            singleLine = true,
            modifier = Modifier.testTag("readmit_section_input")
        )

        Spacer(modifier = Modifier.height(6.dp))
        GlassTextField(
            value = reason,
            onValueChange = {
                reason = it
                localError = null
            },
            label = if (isHindi) "पुनः प्रवेश का कारण (अनिवार्य)" else "Reason for re-admission (required)",
            singleLine = false,
            modifier = Modifier.testTag("readmit_reason_input")
        )

        if (localError != null) {
            Text(
                text = localError!!,
                style = MaterialTheme.typography.bodySmall,
                color = cs.error
            )
        }
    }
}

/**
 * M7 PART 4 — Warning dialog shown when issuing a Bonafide certificate if the student already
 * received a Bonafide in the same session or has already Left / been issued a TC.
 */
@Composable
fun BonafideWarningConfirmDialog(
    student: StudentEntity,
    warning: StudentLeavingEngine.BonafideIssueWarning,
    isHindi: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    GlassDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Default.WarningAmber,
        title = if (isHindi) "बोनाफाइड प्रमाण पत्र चेतावनी" else "Bonafide Certificate Warning",
        subtitle = "${student.name} (${student.admNo})",
        confirmLabel = if (isHindi) "फिर भी बोनाफाइड जारी करें" else "Issue Bonafide Anyway",
        confirmTestTag = "bonafide_warning_confirm_button",
        onConfirm = onConfirm,
        dismissLabel = if (isHindi) "रद्द करें" else "Cancel",
        dismissTestTag = "bonafide_warning_cancel_button",
        onDismiss = onDismiss
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (warning.hasDuplicateInSession) {
                Surface(
                    color = cs.tertiaryContainer,
                    contentColor = cs.onTertiaryContainer,
                    shape = RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.md),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val formattedBonafideDate = formatIstDateDdMmmYyyy(warning.existingBonafideDateIso)
                    Text(
                        text = if (isHindi) {
                            "• इस सत्र में पहले ही बोनाफाइड (${warning.existingBonafideNumber}) दिनांक $formattedBonafideDate को जारी हो चुका है।"
                        } else {
                            "• A Bonafide certificate (${warning.existingBonafideNumber}) was already issued on $formattedBonafideDate in this session."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
            if (warning.isAfterTcOrLeft) {
                Surface(
                    color = cs.errorContainer,
                    contentColor = cs.onErrorContainer,
                    shape = RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.md),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (isHindi) {
                            "• यह छात्र पहले ही विद्यालय छोड़ चुके हैं${if (warning.existingTcNumber.isNotBlank()) " (TC: ${warning.existingTcNumber})" else ""}। क्या आप फिर भी बोनाफाइड जारी करना चाहते हैं?"
                        } else {
                            "• This student has already Left school${if (warning.existingTcNumber.isNotBlank()) " (TC: ${warning.existingTcNumber})" else ""}. Are you sure you want to issue a Bonafide?"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
            Text(
                text = if (isHindi) {
                    "नोट: बोनाफाइड प्रमाण पत्र से छात्र की सक्रिय स्थिति नहीं बदलती।"
                } else {
                    "Note: Issuing a Bonafide certificate never removes or deactivates a student."
                },
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant
            )
        }
    }
}
