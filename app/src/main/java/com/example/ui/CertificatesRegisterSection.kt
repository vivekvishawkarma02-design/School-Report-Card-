package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.AuthorDisplayHelper
import com.example.domain.CertificateEngine
import com.example.domain.CertificateRegisterStatusFilter
import com.example.domain.CertificateType
import com.example.domain.EntityLookup
import com.example.domain.LeaveSubDateUtils
import com.example.domain.SchoolCertificateRecord
import com.example.ui.design.DesignTokens
import com.example.ui.design.EmptyState as DesignEmptyState
import com.example.ui.design.InfoCard
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.design.semanticColorsFor
import com.example.ui.designsystem.AdaptiveActionItem
import com.example.ui.designsystem.AdaptiveActionRow
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.rememberScrollBottomPadding
import com.example.ui.theme.AppTheme
import com.example.ui.theme.calmEnterOnce
import com.example.domain.i18n.suiteUiFmt
import com.example.domain.i18n.suiteUiStr

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CertificateRegisterTabContent(
    session: String,
    isHindi: Boolean,
    isOwner: Boolean,
    canEdit: Boolean,
    registerSearch: String,
    onRegisterSearchChange: (String) -> Unit,
    registerAllSessions: Boolean,
    onRegisterAllSessionsChange: (Boolean) -> Unit,
    showDateRangeInputs: Boolean,
    onToggleShowDateRangeInputs: () -> Unit,
    registerFromDateIso: String,
    onRegisterFromDateChange: (String) -> Unit,
    registerToDateIso: String,
    onRegisterToDateChange: (String) -> Unit,
    registerTypeFilter: CertificateType?,
    onRegisterTypeFilterChange: (CertificateType?) -> Unit,
    registerStatusFilter: CertificateRegisterStatusFilter,
    onRegisterStatusFilterChange: (CertificateRegisterStatusFilter) -> Unit,
    onClearFilters: () -> Unit,
    registerList: List<SchoolCertificateRecord>,
    entityLookup: EntityLookup,
    deletedUserUids: Set<String>,
    onOpenPdf: (SchoolCertificateRecord) -> Unit,
    onCancelClick: (SchoolCertificateRecord) -> Unit,
    onReissueClick: (SchoolCertificateRecord) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val bottomScrollPadding = rememberScrollBottomPadding()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = DesignTokens.Spacing.screenHorizontal,
                end = DesignTokens.Spacing.screenHorizontal,
                top = DesignTokens.Spacing.md
            )
    ) {
        GlassTextField(
            value = registerSearch,
            onValueChange = onRegisterSearchChange,
            label = p10Label(
                isHindi,
                "नंबर, छात्र, प्रवेश क्र., पिता, फ़ोन या जारीकर्ता खोजें",
                "Search number, student, adm no, father, phone, or issuer"
            ),
            leadingIcon = Icons.Default.Search,
            singleLine = true,
            modifier = Modifier.testTag("cert_register_search_input")
        )

        Spacer(modifier = Modifier.height(spacing.sm))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            verticalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            GlassChip(
                label = suiteUiFmt(isHindi, "सत्र {0}", "Session {0}", session),
                selected = !registerAllSessions,
                onClick = { onRegisterAllSessionsChange(false) },
                modifier = Modifier.testTag("cert_filter_current_session")
            )
            GlassChip(
                label = p10Label(isHindi, "सभी सत्र", "All sessions"),
                selected = registerAllSessions,
                onClick = { onRegisterAllSessionsChange(true) },
                modifier = Modifier.testTag("cert_filter_all_sessions")
            )
            GlassChip(
                label = if (registerFromDateIso.isNotBlank() || registerToDateIso.isNotBlank()) {
                    "${registerFromDateIso.ifBlank { "…" }} → ${registerToDateIso.ifBlank { "…" }}"
                } else {
                    p10Label(isHindi, "तिथि सीमा", "Date Range")
                },
                selected = showDateRangeInputs || registerFromDateIso.isNotBlank() || registerToDateIso.isNotBlank(),
                onClick = onToggleShowDateRangeInputs,
                modifier = Modifier.testTag("cert_filter_date_range_toggle")
            )
        }

        if (showDateRangeInputs || registerFromDateIso.isNotBlank() || registerToDateIso.isNotBlank()) {
            Spacer(modifier = Modifier.height(spacing.xs))
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                if (tight) {
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                        GlassTextField(
                            value = registerFromDateIso,
                            onValueChange = onRegisterFromDateChange,
                            label = p10Label(isHindi, "तिथि से", "From Date"),
                            placeholder = LeaveSubDateUtils.todayIso(),
                            singleLine = true,
                            modifier = Modifier.testTag("cert_filter_from_date_input")
                        )
                        GlassTextField(
                            value = registerToDateIso,
                            onValueChange = onRegisterToDateChange,
                            label = p10Label(isHindi, "तिथि तक", "To Date"),
                            placeholder = LeaveSubDateUtils.todayIso(),
                            singleLine = true,
                            modifier = Modifier.testTag("cert_filter_to_date_input")
                        )
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        Box(modifier = Modifier.weight(1f)) {
                            GlassTextField(
                                value = registerFromDateIso,
                                onValueChange = onRegisterFromDateChange,
                                label = p10Label(isHindi, "तिथि से", "From Date"),
                                placeholder = LeaveSubDateUtils.todayIso(),
                                singleLine = true,
                                modifier = Modifier.testTag("cert_filter_from_date_input")
                            )
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            GlassTextField(
                                value = registerToDateIso,
                                onValueChange = onRegisterToDateChange,
                                label = p10Label(isHindi, "तिथि तक", "To Date"),
                                placeholder = LeaveSubDateUtils.todayIso(),
                                singleLine = true,
                                modifier = Modifier.testTag("cert_filter_to_date_input")
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(spacing.xs))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            verticalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            GlassChip(
                label = p10Label(isHindi, "सभी प्रकार", "All Types"),
                selected = registerTypeFilter == null,
                onClick = { onRegisterTypeFilterChange(null) },
                modifier = Modifier.testTag("cert_filter_type_all")
            )
            CertificateType.entries.forEach { t ->
                GlassChip(
                    label = t.shortLabel,
                    selected = registerTypeFilter == t,
                    onClick = { onRegisterTypeFilterChange(if (registerTypeFilter == t) null else t) },
                    modifier = Modifier.testTag("cert_filter_type_${t.wireValue.lowercase()}")
                )
            }
            CertificateRegisterStatusFilter.entries.forEach { st ->
                GlassChip(
                    label = suiteUiStr(isHindi, st.labelHi, st.labelEn),
                    selected = registerStatusFilter == st,
                    onClick = { onRegisterStatusFilterChange(st) },
                    modifier = Modifier.testTag("cert_filter_status_${st.wireValue.lowercase()}")
                )
            }
        }

        Spacer(modifier = Modifier.height(spacing.xs))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("cert_register_result_count_row"),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = suiteUiFmt(isHindi, "{0} प्रमाण पत्र मिले", "{0} certificate(s) found", registerList.size),
                style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.labelMedium, isHindi = isHindi),
                fontWeight = FontWeight.SemiBold,
                color = colors.textSecondary,
                modifier = Modifier.testTag("cert_register_result_count_text")
            )
            if (registerSearch.isNotBlank() || registerAllSessions || registerTypeFilter != null ||
                registerStatusFilter != CertificateRegisterStatusFilter.ALL ||
                registerFromDateIso.isNotBlank() || registerToDateIso.isNotBlank()
            ) {
                GlassChip(
                    label = p10Label(isHindi, "फ़िल्टर साफ़ करें", "Clear Filters"),
                    selected = false,
                    onClick = onClearFilters,
                    modifier = Modifier.testTag("cert_register_clear_filters")
                )
            }
        }

        Spacer(modifier = Modifier.height(spacing.sm))

        if (registerList.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = bottomScrollPadding),
                contentAlignment = Alignment.Center
            ) {
                DesignEmptyState(
                    title = p10Label(isHindi, "कोई प्रमाण पत्र नहीं", "No certificates found"),
                    message = p10Label(
                        isHindi,
                        "चयनित फ़िल्टर या खोज के लिए कोई प्रमाण पत्र नहीं मिला।",
                        "No certificates match the current search or filters."
                    ),
                    icon = Icons.Default.Description,
                    isHindi = isHindi
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("cert_register_list"),
                verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md),
                contentPadding = PaddingValues(bottom = bottomScrollPadding)
            ) {
                items(registerList, key = { it.id }) { cert ->
                    val livePhone = remember(cert.id, cert.studentId, entityLookup) {
                        CertificateEngine.resolveLiveStudentPhonesForCertificate(cert, entityLookup).firstOrNull().orEmpty()
                    }
                    val canModifyThisCert = if (cert.certificateType == CertificateType.TC) isOwner else canEdit
                    CertificateRegisterCard(
                        cert = cert,
                        liveStudentPhone = livePhone,
                        isHindi = isHindi,
                        canEdit = canModifyThisCert,
                        deletedUserUids = deletedUserUids,
                        onOpenPdf = { onOpenPdf(cert) },
                        onCancelClick = { onCancelClick(cert) },
                        onReissueClick = { onReissueClick(cert) }
                    )
                }
            }
        }
    }
}

@Composable
private fun CertificateRegisterCard(
    cert: SchoolCertificateRecord,
    liveStudentPhone: String = "",
    isHindi: Boolean,
    canEdit: Boolean,
    deletedUserUids: Set<String> = emptySet(),
    onOpenPdf: () -> Unit,
    onCancelClick: () -> Unit,
    onReissueClick: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii

    val issuedByLabel = AuthorDisplayHelper.resolveAuthorName(
        authorUid = cert.issuedByUid,
        storedName = cert.issuedByName,
        deletedUserUids = deletedUserUids
    )

    val actions = buildList {
        add(
            AdaptiveActionItem(
                id = "open_pdf",
                label = p10Label(isHindi, "A4 PDF प्रिंट करें", "A4 PDF"),
                onClick = onOpenPdf,
                icon = Icons.Default.PictureAsPdf,
                variant = GlassButtonVariant.Secondary,
                testTag = "cert_pdf_button_${cert.certificateNumber}"
            )
        )
        if (canEdit && !cert.isCancelled) {
            add(
                AdaptiveActionItem(
                    id = "cancel_cert",
                    label = p10Label(isHindi, "रद्द करें", "Cancel"),
                    onClick = onCancelClick,
                    icon = Icons.Default.Cancel,
                    variant = GlassButtonVariant.Secondary,
                    isDestructive = true,
                    testTag = "cert_cancel_button_${cert.certificateNumber}"
                )
            )
        }
        if (canEdit && cert.isCancelled) {
            add(
                AdaptiveActionItem(
                    id = "reissue_cert",
                    label = p10Label(isHindi, "पुनः जारी करें", "Re-issue"),
                    onClick = onReissueClick,
                    icon = Icons.Default.Refresh,
                    variant = GlassButtonVariant.Primary,
                    testTag = "cert_reissue_button_${cert.certificateNumber}"
                )
            )
        }
    }

    InfoCard(
        modifier = Modifier
            .fillMaxWidth()
            .calmEnterOnce()
            .testTag("cert_register_card_${cert.certificateNumber}"),
        onClick = onOpenPdf
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            GlassSurface(
                intensity = GlassIntensity.Subtle,
                shape = RoundedCornerShape(radii.xs)
            ) {
                Text(
                    text = cert.certificateType.shortLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.primaryAccent,
                    modifier = Modifier.padding(horizontal = spacing.sm, vertical = spacing.xs)
                )
            }
            Text(
                text = cert.certificateNumber,
                style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.titleSmall, isHindi = isHindi),
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                textDecoration = if (cert.isCancelled) TextDecoration.LineThrough else TextDecoration.None,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            StatusChip(
                label = if (cert.isCancelled) {
                    p10Label(isHindi, "रद्द", "CANCELLED")
                } else {
                    p10Label(isHindi, "जारी", "ISSUED")
                },
                tone = if (cert.isCancelled) StatusTone.ERROR else StatusTone.SUCCESS,
                isHindi = isHindi
            )
        }

        AdaptiveTitleText(
            text = p10Fmt(com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi", "{0} • प्रवेश {1} • कक्षा {2}-{3}", "{0} • Adm {1} • Class {2}-{3}", cert.studentName, cert.studentAdmNo, cert.className, cert.section),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold
        )

        val fatherAndPhoneLine = buildList {
            if (cert.fatherName.isNotBlank()) {
                add("${p10Label(isHindi, "पिता", "Father")}: ${cert.fatherName}")
            }
            if (liveStudentPhone.isNotBlank()) {
                add("${p10Label(isHindi, "फ़ोन", "Phone")}: $liveStudentPhone")
            }
            if (cert.session.isNotBlank()) {
                add("${p10Label(isHindi, "सत्र", "Session")}: ${cert.session}")
            }
        }.joinToString(" • ")

        if (fatherAndPhoneLine.isNotBlank()) {
            Text(
                text = fatherAndPhoneLine,
                style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi = isHindi),
                color = colors.textSecondary
            )
        }

        Text(
            text = "${p10Label(isHindi, "तिथि", "Date")}: ${LeaveSubDateUtils.formatDisplayDate(cert.issueDateIso)} • ${p10Label(isHindi, "जारीकर्ता", "Issued by")}: $issuedByLabel",
            style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi = isHindi),
            color = colors.textSecondary
        )

        if (cert.reissuedFromCertNumber.isNotBlank()) {
            Text(
                text = "${p10Label(isHindi, "पुनः जारी मूल नंबर", "Re-issued from")}: ${cert.reissuedFromCertNumber}",
                style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.labelSmall, isHindi = isHindi),
                color = colors.secondaryAccent
            )
        }

        if (cert.isCancelled) {
            val errPalette = semanticColorsFor(StatusTone.ERROR)
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(DesignTokens.Radius.card),
                tintOverride = errPalette.container,
                borderOverride = BorderStroke(1.dp, errPalette.border)
            ) {
                Text(
                    text = "${p10Label(isHindi, "रद्द कारण", "Cancel Reason")}: ${cert.cancelReason} (${cert.cancelledByName})",
                    style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.labelSmall, isHindi = isHindi),
                    color = errPalette.content
                )
            }
        }

        HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.55f))

        AdaptiveActionRow(
            actions = actions,
            collapseToOverflowWhenTight = actions.size > 1,
            maxInlineWhenTight = 1
        )
    }
}
