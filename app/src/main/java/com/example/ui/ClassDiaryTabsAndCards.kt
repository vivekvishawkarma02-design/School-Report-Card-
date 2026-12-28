package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import android.content.Intent
import android.net.Uri
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.AuthorDisplayHelper
import com.example.domain.ClassDiaryEntryRecord
import com.example.domain.DiaryAndBirthdayEngine
import com.example.domain.DiaryMissingClassSection
import com.example.domain.OnlineClassLinkHelper
import com.example.domain.WeeklyDiaryBundle
import com.example.ui.design.DesignTokens
import com.example.ui.design.EmptyState as DesignEmptyState
import com.example.ui.design.InfoCard
import com.example.ui.design.PrimaryButton
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.design.TextActionButton
import com.example.ui.design.semanticColorsFor
import com.example.ui.designsystem.AdaptiveActionItem
import com.example.ui.designsystem.AdaptiveActionRow
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.AppDateFormatter
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassSurface
import com.example.ui.theme.AppTheme
import com.example.util.ImageUtils

internal fun LazyListScope.classDiaryEntriesSection(
    entriesForClassDate: List<ClassDiaryEntryRecord>,
    selectedDateIso: String,
    hi: Boolean,
    deletedUserUids: Set<String>,
    liveClassLinksEnabled: Boolean = false,
    canEditOrDelete: (ClassDiaryEntryRecord) -> Boolean,
    onZoomPhoto: (String) -> Unit,
    onEditEntry: (ClassDiaryEntryRecord) -> Unit,
    onDeleteEntry: (ClassDiaryEntryRecord) -> Unit,
    onPublishToParentApp: ((ClassDiaryEntryRecord) -> Unit)? = null
) {
    item {
        AdaptiveTitleText(
            text = p10Label(
                hi,
                "$selectedDateIso की डायरी प्रविष्टियाँ (${entriesForClassDate.size})",
                "Diary Entries for $selectedDateIso (${entriesForClassDate.size})"
            ),
            style = MaterialTheme.typography.titleSmall,
            color = AppTheme.colors.textPrimary
        )
    }

    if (entriesForClassDate.isEmpty()) {
        item {
            DesignEmptyState(
                title = p10Label(hi, "कोई डायरी नहीं", "No diary entries yet"),
                message = p10Label(
                    hi,
                    "इस तारीख के लिए अभी तक कोई डायरी नहीं लिखी गई है। ऊपर विषय चुनकर लिखें।",
                    "No diary entries written for this class and date yet."
                ),
                icon = Icons.Default.MenuBook,
                isHindi = hi
            )
        }
        return
    }

    items(entriesForClassDate, key = { it.id }) { entry ->
        val colors = AppTheme.colors
        val canModify = canEditOrDelete(entry)
        val authorDisplay = AuthorDisplayHelper.resolveAuthorName(
            authorUid = entry.authorUid,
            storedName = entry.authorName,
            deletedUserUids = deletedUserUids
        )
        val subjSlug = entry.subjectName.lowercase().replace(" ", "_")

        InfoCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("diary_entry_card_$subjSlug")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = entry.subjectName,
                    style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.titleMedium, isHindi = hi),
                    fontWeight = FontWeight.Bold,
                    color = colors.primaryAccent,
                    modifier = Modifier.weight(1f)
                )
                if (entry.editHistory.isNotEmpty()) {
                    StatusChip(
                        label = p10Label(
                            hi,
                            "${entry.editHistory.size} बार संशोधित",
                            "Edited ${entry.editHistory.size}x"
                        ),
                        tone = StatusTone.INFO,
                        isHindi = hi
                    )
                }
            }

            if (entry.classwork.isNotBlank()) {
                Text(
                    text = "${p10Label(hi, "कक्षा कार्य", "Classwork")}: ${entry.classwork}",
                    style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodyMedium, isHindi = hi),
                    color = colors.textPrimary
                )
            }
            if (entry.homework.isNotBlank()) {
                Text(
                    text = "${p10Label(hi, "गृहकार्य", "Homework")}: ${entry.homework}",
                    style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodyMedium, isHindi = hi),
                    fontWeight = FontWeight.Medium,
                    color = colors.textPrimary
                )
            }
            val displayNote = if (liveClassLinksEnabled) {
                OnlineClassLinkHelper.stripMeetingLine(entry.note)
            } else {
                entry.note
            }
            val liveClassUrl = if (liveClassLinksEnabled) {
                OnlineClassLinkHelper.extractMeetingUrl(entry.note)
            } else {
                null
            }
            if (displayNote.isNotBlank()) {
                Text(
                    text = "${p10Label(hi, "नोट", "Note")}: $displayNote",
                    style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi = hi),
                    color = colors.secondaryAccent
                )
            }
            if (liveClassUrl != null) {
                val ctx = LocalContext.current
                GlassButton(
                    text = p10Label(hi, "लाइव कक्षा से जुड़ें", "Join Live Class"),
                    leadingIcon = Icons.Default.Videocam,
                    variant = GlassButtonVariant.Secondary,
                    onClick = {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(liveClassUrl)).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        runCatching { ctx.startActivity(intent) }
                    },
                    modifier = Modifier.testTag("diary_join_live_class_${entry.id}")
                )
            }

            if (entry.photoBase64.isNotBlank()) {
                val entryBmp = remember(entry.photoBase64) {
                    ImageUtils.decodeBase64ToBitmap(entry.photoBase64)
                }
                if (entryBmp != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm),
                        modifier = Modifier
                            .clip(RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.sm))
                            .clickable { onZoomPhoto(entry.photoBase64) }
                            .padding(vertical = DesignTokens.Spacing.xs)
                    ) {
                        Image(
                            bitmap = entryBmp.asImageBitmap(),
                            contentDescription = "Blackboard or homework photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.sm))
                        )
                        Text(
                            text = p10Label(
                                hi,
                                "ब्लैकबोर्ड/होमवर्क फोटो बड़ा देखने के लिए टैप करें",
                                "Tap to view blackboard/homework photo"
                            ),
                            style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.labelMedium, isHindi = hi),
                            color = colors.primaryAccent
                        )
                    }
                }
            }

            HorizontalDivider(color = colors.glassSubtleBorder)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = p10Label(hi, "लेखक: $authorDisplay", "By: $authorDisplay"),
                    style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.labelSmall, isHindi = hi),
                    color = colors.textSecondary,
                    modifier = Modifier.weight(1f)
                )
                if (!canModify) {
                    Text(
                        text = p10Label(hi, "केवल लेखक/स्वामी बदल सकते हैं", "Author/Owner only"),
                        style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.labelSmall, isHindi = hi),
                        color = colors.textSecondary
                    )
                }
            }

            if (canModify || onPublishToParentApp != null) {
                AdaptiveActionRow(
                    actions = buildList {
                        if (onPublishToParentApp != null && entry.homework.isNotBlank()) {
                            add(
                                AdaptiveActionItem(
                                    id = "diary_publish_$subjSlug",
                                    label = p10Label(hi, "अभिभावक ऐप पर भेजें", "Publish to Parent"),
                                    icon = Icons.Default.Send,
                                    testTag = "diary_publish_parent_btn_$subjSlug",
                                    onClick = { onPublishToParentApp(entry) }
                                )
                            )
                        }
                        if (canModify) {
                            add(
                                AdaptiveActionItem(
                                    id = "diary_edit_$subjSlug",
                                    label = p10Label(hi, "बदलें", "Edit"),
                                    icon = Icons.Default.Edit,
                                    testTag = "diary_edit_btn_$subjSlug",
                                    onClick = { onEditEntry(entry) }
                                )
                            )
                            add(
                                AdaptiveActionItem(
                                    id = "diary_del_$subjSlug",
                                    label = p10Label(hi, "हटाएँ", "Delete"),
                                    icon = Icons.Default.Delete,
                                    isDestructive = true,
                                    testTag = "diary_delete_btn_$subjSlug",
                                    onClick = { onDeleteEntry(entry) }
                                )
                            )
                        }
                    },
                    collapseToOverflowWhenTight = false
                )
            }
        }
    }
}

internal fun LazyListScope.classDiaryWeeklySection(
    weeklyBundle: WeeklyDiaryBundle,
    todayIso: String,
    hi: Boolean,
    onShiftWeek: (Int) -> Unit,
    onExportWeeklyPdf: () -> Unit,
    onOpenDay: (String) -> Unit
) {
    item {
        val colors = AppTheme.colors
        InfoCard(modifier = Modifier.fillMaxWidth()) {
            AdaptiveActionRow(
                actions = listOf(
                    AdaptiveActionItem(
                        id = "diary_prev_week",
                        label = p10Label(hi, "◀ पिछला सप्ताह", "◀ Prev Week"),
                        onClick = { onShiftWeek(-7) }
                    ),
                    AdaptiveActionItem(
                        id = "diary_next_week",
                        label = p10Label(hi, "अगला सप्ताह ▶", "Next Week ▶"),
                        onClick = { onShiftWeek(7) }
                    )
                ),
                collapseToOverflowWhenTight = false
            )
            Text(
                text = "${weeklyBundle.weekStartIso} – ${weeklyBundle.weekEndIso}",
                style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.titleSmall, isHindi = hi),
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
            PrimaryButton(
                text = p10Label(
                    hi,
                    "साप्ताहिक डायरी A4 PDF (${weeklyBundle.totalEntries})",
                    "Weekly Diary A4 PDF (${weeklyBundle.totalEntries})"
                ),
                onClick = onExportWeeklyPdf,
                leadingIcon = Icons.Default.PictureAsPdf,
                isHindi = hi,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("diary_weekly_tab_pdf_btn")
            )
        }
    }

    items(weeklyBundle.daysByDate.entries.toList(), key = { it.key }) { (dayIso, dayEntries) ->
        val colors = AppTheme.colors
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(DesignTokens.Radius.card),
            borderOverride = if (dayIso == todayIso) BorderStroke(1.5.dp, colors.primaryAccent) else null
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$dayIso (${DiaryAndBirthdayEngine.dayOfWeekShortLabel(dayIso, hi)})",
                    style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.titleSmall, isHindi = hi),
                    fontWeight = FontWeight.Bold,
                    color = colors.primaryAccent,
                    modifier = Modifier.weight(1f)
                )
                TextActionButton(
                    text = p10Label(hi, "इस दिन खोलें", "Open Day"),
                    onClick = { onOpenDay(dayIso) },
                    isHindi = hi
                )
            }
            if (dayEntries.isEmpty()) {
                Text(
                    text = p10Label(hi, "कोई डायरी प्रविष्टि नहीं", "No diary entries"),
                    style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi = hi),
                    color = colors.textSecondary
                )
            } else {
                dayEntries.forEach { e ->
                    GlassSurface(
                        shape = RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.sm),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(DesignTokens.Spacing.sm),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "${e.subjectName} • ${e.authorName}",
                                style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.labelLarge, isHindi = hi),
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            if (e.classwork.isNotBlank()) {
                                Text(
                                    text = "CW: ${e.classwork}",
                                    style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi = hi),
                                    color = colors.textPrimary
                                )
                            }
                            if (e.homework.isNotBlank()) {
                                Text(
                                    text = "HW: ${e.homework}",
                                    style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi = hi),
                                    fontWeight = FontWeight.Medium,
                                    color = colors.textPrimary
                                )
                            }
                            if (e.note.isNotBlank()) {
                                Text(
                                    text = "Note: ${e.note}",
                                    style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi = hi),
                                    color = colors.secondaryAccent
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

internal fun LazyListScope.classDiaryNotWrittenSection(
    missingSections: List<DiaryMissingClassSection>,
    todayIso: String,
    hi: Boolean,
    onWriteForSection: (DiaryMissingClassSection) -> Unit
) {
    item {
        val tone = if (missingSections.isEmpty()) StatusTone.SUCCESS else StatusTone.WARNING
        val palette = semanticColorsFor(tone)
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(DesignTokens.Radius.card),
            tintOverride = palette.container,
            borderOverride = BorderStroke(1.dp, palette.border)
        ) {
            val displayToday = com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(todayIso, hi)
            Text(
                text = if (missingSections.isEmpty()) {
                    p10Label(hi, "✓ आज ($displayToday) सभी कक्षाओं की डायरी लिखी जा चुकी है!", "✓ All classes have diary entries written today ($displayToday)!")
                } else {
                    p10Label(
                        hi,
                        "आज ($displayToday) ${missingSections.size} कक्षा/सेक्शन में डायरी नहीं लिखी गई है",
                        "Diary not written today ($displayToday) in ${missingSections.size} class-section(s)"
                    )
                },
                style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.titleSmall, isHindi = hi),
                fontWeight = FontWeight.Bold,
                color = palette.content
            )
            Text(
                text = p10Label(
                    hi,
                    "केवल स्कूल स्वामी को यह सूची दिखाई देती है। किसी कक्षा पर टैप करके तुरंत डायरी खोलें।",
                    "Visible to the school Owner. Tap any class below to open its diary for today."
                ),
                style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi = hi),
                color = AppTheme.colors.textPrimary
            )
        }
    }

    items(missingSections, key = { "${it.className}_${it.section}" }) { missing ->
        val colors = AppTheme.colors
        val ctName = missing.classTeacherName
        InfoCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("diary_missing_card_${missing.className}_${missing.section}")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${missing.className}-${missing.section}",
                        style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.titleMedium, isHindi = hi),
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = buildString {
                            append(
                                p10Label(
                                    hi,
                                    "${missing.activeStudentCount} सक्रिय छात्र",
                                    "${missing.activeStudentCount} active students"
                                )
                            )
                            if (ctName.isNotBlank()) {
                                append(" • CT: $ctName")
                            }
                        },
                        style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi = hi),
                        color = colors.textSecondary
                    )
                }
                Spacer(Modifier.width(DesignTokens.Spacing.sm))
                PrimaryButton(
                    text = p10Label(hi, "डायरी लिखें", "Write Diary"),
                    onClick = { onWriteForSection(missing) },
                    isHindi = hi
                )
            }
        }
    }
}

internal fun LazyListScope.classDiaryHistorySection(
    historyForClass: List<com.example.domain.ClassDiaryHistoryRecord>,
    selectedClass: String,
    selectedSection: String,
    deletedUserUids: Set<String>,
    hi: Boolean,
    totalLoadedCount: Int = historyForClass.size,
    hasMoreFromServer: Boolean = false,
    isLoadingMore: Boolean = false,
    pagesLoaded: Int = 0,
    exhausted: Boolean = false,
    isOnline: Boolean = true,
    onLoadOlder: () -> Unit = {}
) {
    item {
        AdaptiveTitleText(
            text = p10Label(
                hi,
                "$selectedClass-$selectedSection का डायरी संशोधन इतिहास (${historyForClass.size})",
                "Diary Revision & Deletion History for $selectedClass-$selectedSection (${historyForClass.size})"
            ),
            style = MaterialTheme.typography.titleSmall,
            color = AppTheme.colors.textPrimary
        )
    }

    if (historyForClass.isEmpty()) {
        item {
            DesignEmptyState(
                title = p10Label(hi, "कोई इतिहास नहीं", "No history yet"),
                message = p10Label(
                    hi,
                    "इस कक्षा के लिए अभी तक कोई डायरी इतिहास रिकॉर्ड नहीं है।",
                    "No diary history records for this class-section yet."
                ),
                icon = Icons.Default.MenuBook,
                isHindi = hi
            )
        }
        return
    }

    items(historyForClass, key = { it.id }) { h ->
        val colors = AppTheme.colors
        val actorDisplay = AuthorDisplayHelper.resolveAuthorName(
            authorUid = h.actorUid,
            storedName = h.actorName,
            deletedUserUids = deletedUserUids
        )
        val tone = when (h.action) {
            "DELETED" -> StatusTone.ERROR
            "EDITED" -> StatusTone.WARNING
            else -> StatusTone.SUCCESS
        }
        InfoCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${AppDateFormatter.formatDisplayDate(h.dateIso, hi)} • ${h.subjectName}",
                    style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.titleSmall, isHindi = hi),
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                StatusChip(
                    label = h.action,
                    tone = tone,
                    isHindi = hi
                )
            }
            if (h.classwork.isNotBlank()) {
                Text(
                    "CW: ${h.classwork}",
                    style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi = hi),
                    color = colors.textPrimary
                )
            }
            if (h.homework.isNotBlank()) {
                Text(
                    "HW: ${h.homework}",
                    style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi = hi),
                    color = colors.textPrimary
                )
            }
            if (h.previousClasswork.isNotBlank() || h.previousHomework.isNotBlank()) {
                Text(
                    text = p10Label(
                        hi,
                        "पहले: CW='${h.previousClasswork}' | HW='${h.previousHomework}'",
                        "Previous: CW='${h.previousClasswork}' | HW='${h.previousHomework}'"
                    ),
                    style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi = hi),
                    color = colors.textSecondary
                )
            }
            Text(
                text = p10Label(hi, "द्वारा: $actorDisplay", "By: $actorDisplay"),
                style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.labelSmall, isHindi = hi),
                color = colors.textSecondary
            )
        }
    }

    val diaryFooterDecision = com.example.data.cloud.CollectionQueryLimits.evaluateHistoryFooter(
        liveItemCount = totalLoadedCount,
        displayedItemCount = historyForClass.size,
        pageSize = com.example.data.cloud.CollectionQueryLimits.CLASS_DIARY_HISTORY_PAGE_SIZE,
        hasMoreFromServer = hasMoreFromServer,
        pagesLoaded = pagesLoaded,
        exhausted = exhausted
    )
    historyPaginationFooterItem(
        key = "class_diary_history_footer",
        shownCount = historyForClass.size,
        decision = diaryFooterDecision,
        isLoadingMore = isLoadingMore,
        isOnline = isOnline,
        isHindi = hi,
        onLoadOlder = onLoadOlder,
        testTagPrefix = "class_diary_history"
    )
}
