package com.example.ui

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.SchoolEntity
import com.example.domain.BirthdayOccurrenceItem
import com.example.domain.ClassDiaryEntryRecord
import com.example.ui.design.SecondaryButton
import com.example.ui.designsystem.GlassDialog
import com.example.ui.theme.AppTheme
import com.example.util.BirthdayCardRenderBundle
import com.example.util.DiaryAndBirthdayPdfGenerator
import com.example.util.ImageUtils
import com.example.util.PdfExportHelper
import com.example.domain.i18n.suiteUiFmt

@Composable
internal fun DiaryDeleteEntryDialog(
    entry: ClassDiaryEntryRecord,
    hi: Boolean,
    viewModel: SchoolViewModel,
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(hi, "डायरी प्रविष्टि हटाएँ?", "Delete Diary Entry?"),
        confirmLabel = p10Label(hi, "हटाएँ", "Delete"),
        isDestructiveConfirm = true,
        confirmTestTag = "diary_confirm_delete_btn",
        dismissLabel = p10Label(hi, "रद्द करें", "Cancel"),
        modifier = Modifier.testTag("feedback_dialog"),
        onConfirm = {
            viewModel.deleteClassDiaryEntry(entry) { ok, msg ->
                viewModel.feedbackController.showResult(ok, msg)
            }
            onDismiss()
        }
    ) {
        val formattedEntryDate = com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(entry.dateIso, hi)
        Text(
            text = suiteUiFmt(hi, "क्या आप {3} ({1}-{2}) की '{0}' डायरी प्रविष्टि हटाना चाहते हैं? इसका रिकॉर्ड इतिहास में सुरक्षित रहेगा।", "Delete '{0}' diary entry for {1}-{2} ({3})? Its audit history will still be kept.", entry.subjectName, entry.className, entry.section, formattedEntryDate),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textPrimary
        )
    }
}

@Composable
internal fun DiaryPhotoZoomDialog(
    photoBase64: String,
    hi: Boolean,
    onDismiss: () -> Unit
) {
    val fullBmp = remember(photoBase64) { ImageUtils.decodeBase64ToBitmap(photoBase64) }
    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(hi, "ब्लैकबोर्ड / होमवर्क फोटो", "Blackboard / Homework Photo"),
        confirmLabel = p10Label(hi, "बंद करें", "Close"),
        dismissLabel = null,
        onConfirm = onDismiss
    ) {
        if (fullBmp != null) {
            Image(
                bitmap = fullBmp.asImageBitmap(),
                contentDescription = p10Label(hi, "बड़ी ब्लैकबोर्ड फोटो", "Zoomed blackboard photo"),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 200.dp, max = 420.dp)
                    .clip(RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.sm))
            )
        }
    }
}

@Composable
internal fun BirthdayCardPreviewDialog(
    item: BirthdayOccurrenceItem,
    activeSchool: SchoolEntity,
    hi: Boolean,
    context: Context,
    viewModel: SchoolViewModel,
    onShareCardPng: ((java.io.File) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    val cardBundle = remember(activeSchool, item, hi) {
        BirthdayCardRenderBundle(
            school = activeSchool,
            item = item,
            wishMessage = item.formattedWishMessage,
            hindiLabels = hi
        )
    }
    val previewBmp = remember(cardBundle) {
        DiaryAndBirthdayPdfGenerator.renderBirthdayCardBitmap(cardBundle)
    }
    GlassDialog(
        onDismissRequest = onDismiss,
        title = suiteUiFmt(hi, "जन्मदिन कार्ड: {0}", "Birthday Card: {0}", item.name),
        confirmLabel = p10Label(hi, "इमेज शेयर करें", "Share Image"),
        confirmTestTag = "birthday_card_share_png_btn",
        dismissLabel = p10Label(hi, "बंद करें", "Close"),
        onConfirm = {
            viewModel.shareBirthdayCardPng(item, item.formattedWishMessage) { pngFile ->
                if (onShareCardPng != null) {
                    onShareCardPng(pngFile)
                } else {
                    viewModel.markBirthdayPersonWished(item, "CARD")
                    PdfExportHelper.shareFile(
                        context = context,
                        file = pngFile,
                        mimeType = "image/png",
                        chooserTitle = "Share Birthday Card for ${item.name}"
                    )
                }
            }
            onDismiss()
        }
    ) {
        Image(
            bitmap = previewBmp.asImageBitmap(),
            contentDescription = p10Fmt(hi, "{0} के जन्मदिन कार्ड का पूर्वावलोकन", "Birthday Card Preview for {0}", item.name),
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 180.dp, max = 300.dp)
                .clip(RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.md))
        )
        Text(
            text = p10Label(
                hi,
                "आप इस कार्ड को इमेज या A4 PDF के रूप में साझा या प्रिंट कर सकते हैं।",
                "Share this birthday card as an Image (PNG) to WhatsApp or preview/print as an A4 PDF."
            ),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
        SecondaryButton(
            text = "A4 PDF",
            onClick = {
                viewModel.previewBirthdayCardPdf(item, item.formattedWishMessage)
                onDismiss()
            },
            leadingIcon = Icons.Default.PictureAsPdf,
            isHindi = hi,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("birthday_card_pdf_btn")
        )
    }
}
