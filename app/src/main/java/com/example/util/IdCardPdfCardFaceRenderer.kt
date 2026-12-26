package com.example.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.example.data.SchoolEntity
import com.example.domain.IdCardLayoutEngine
import com.example.domain.IdCardOrientation
import com.example.domain.IdCardPhotoShape
import com.example.domain.IdCardPrintSettings
import com.example.domain.IdCardPrivacyGuard
import com.example.domain.IdCardSubjectData
import com.example.domain.IdCardSubjectKind
import com.example.domain.IdCardTemplate
import com.example.domain.PdfBoxPt
import com.example.domain.ResolvedDocumentSignatures
import com.example.domain.SignatureSlot
import kotlin.math.min

/**
 * Extracted vector canvas renderer for individual CR80 ID Card Front & Back faces.
 * Keeps `IdCardPdfGenerator.kt` focused on chunked batch orchestration and text shaping
 * under the 1,500-line file cap.
 */
internal object IdCardPdfCardFaceRenderer {

    fun drawSingleCardFrontInBox(
        canvas: Canvas,
        targetBox: PdfBoxPt,
        school: SchoolEntity,
        session: String,
        subject: IdCardSubjectData,
        settings: IdCardPrintSettings,
        logoBmp: Bitmap?,
        signatures: ResolvedDocumentSignatures?,
        photoSource: IdCardPhotoSource,
        onPhotoRecycled: () -> Unit,
        onPhotoWarning: (String) -> Unit
    ) {
        val canonicalW = IdCardLayoutEngine.canonicalCardWidthPt(settings.orientation)
        val canonicalH = IdCardLayoutEngine.canonicalCardHeightPt(settings.orientation)
        val scaleX = targetBox.width / canonicalW
        val scaleY = targetBox.height / canonicalH
        val uniformScale = min(scaleX, scaleY)

        val detailRows = IdCardPdfGenerator.buildFrontDetailRows(subject, settings)
        val layout = IdCardLayoutEngine.buildCanonicalFrontLayout(
            orientation = settings.orientation,
            detailRowCount = detailRows.size.coerceAtLeast(1)
        )

        val accentColor = IdCardPdfGenerator.parseColorSafe(settings.accentColorHex, Color.parseColor("#1E3A5F"))
        val accentLightColor = IdCardPdfGenerator.blendWithWhite(accentColor, 0.88f)
        val accentMidColor = IdCardPdfGenerator.blendWithWhite(accentColor, 0.25f)

        canvas.save()
        canvas.translate(targetBox.left, targetBox.top)
        canvas.scale(uniformScale, uniformScale)

        // 1. Card Base & Template Background
        val cardRect = RectF(0f, 0f, canonicalW, canonicalH)
        canvas.drawRoundRect(cardRect, 6f, 6f, IdCardPdfGenerator.fillPaint(Color.WHITE))

        when (settings.template) {
            IdCardTemplate.CLASSIC -> {
                val hdrRect = RectF(0f, 0f, canonicalW, layout.headerBox.bottom)
                canvas.drawRoundRect(hdrRect, 6f, 6f, IdCardPdfGenerator.fillPaint(accentColor))
                canvas.drawRect(0f, layout.headerBox.bottom - 6f, canonicalW, layout.headerBox.bottom, IdCardPdfGenerator.fillPaint(accentColor))
                canvas.drawRect(0f, layout.headerBox.bottom - 1.8f, canonicalW, layout.headerBox.bottom, IdCardPdfGenerator.fillPaint(IdCardPdfGenerator.COLOR_GOLD_ACCENT))
                canvas.drawRect(0f, layout.footerBox.top, canonicalW, canonicalH, IdCardPdfGenerator.fillPaint(accentLightColor))
            }
            IdCardTemplate.MODERN_BAND -> {
                val hdrRect = RectF(0f, 0f, canonicalW, layout.headerBox.bottom)
                canvas.drawRoundRect(hdrRect, 6f, 6f, IdCardPdfGenerator.fillPaint(accentColor))
                canvas.drawRect(0f, layout.headerBox.bottom - 6f, canonicalW, layout.headerBox.bottom, IdCardPdfGenerator.fillPaint(accentColor))
                canvas.drawRect(0f, layout.headerBox.bottom, 3.5f, canonicalH - 4f, IdCardPdfGenerator.fillPaint(accentMidColor))
                canvas.drawRect(0f, layout.footerBox.top, canonicalW, canonicalH, IdCardPdfGenerator.fillPaint(accentLightColor))
            }
            IdCardTemplate.ROYAL_CREST_SPLIT -> {
                // Split dual-ribbon: crisp top hairline + light tinted crest header + full solid bottom banner
                canvas.drawRect(0f, 0f, canonicalW, 3.5f, IdCardPdfGenerator.fillPaint(accentColor))
                canvas.drawRect(0f, 3.5f, canonicalW, layout.headerBox.bottom, IdCardPdfGenerator.fillPaint(accentLightColor))
                canvas.drawRect(0f, layout.headerBox.bottom - 1.6f, canonicalW, layout.headerBox.bottom, IdCardPdfGenerator.fillPaint(IdCardPdfGenerator.COLOR_GOLD_ACCENT))
                canvas.drawRect(canonicalW - 3.5f, layout.headerBox.bottom, canonicalW, layout.footerBox.top, IdCardPdfGenerator.fillPaint(accentMidColor))
                canvas.drawRect(0f, layout.footerBox.top, canonicalW, canonicalH, IdCardPdfGenerator.fillPaint(accentColor))
            }
            IdCardTemplate.MINIMAL -> {
                canvas.drawRect(0f, layout.headerBox.bottom - 1.5f, canonicalW, layout.headerBox.bottom, IdCardPdfGenerator.fillPaint(accentColor))
                canvas.drawLine(6f, layout.footerBox.top, canonicalW - 6f, layout.footerBox.top, IdCardPdfGenerator.strokePaint(IdCardPdfGenerator.COLOR_BORDER_MUTED, 0.7f))
            }
        }

        // Card outer border
        canvas.drawRoundRect(cardRect, 6f, 6f, IdCardPdfGenerator.strokePaint(accentColor, 1.1f))

        // 2. School Logo & Header Text
        val isDarkHeader = settings.template == IdCardTemplate.CLASSIC ||
            settings.template == IdCardTemplate.MODERN_BAND
        val isDarkFooter = settings.template == IdCardTemplate.ROYAL_CREST_SPLIT
        val headerTitleColor = if (isDarkHeader) Color.WHITE else accentColor
        val headerSubColor = if (isDarkHeader) Color.parseColor("#E2E8F0") else IdCardPdfGenerator.COLOR_TEXT_MUTED
        val headerTagColor = if (isDarkHeader) IdCardPdfGenerator.COLOR_GOLD_LIGHT else accentColor

        val hasLogo = logoBmp != null && !logoBmp.isRecycled
        if (hasLogo) {
            val logoDst = RectF(
                layout.logoBox.left,
                layout.logoBox.top,
                layout.logoBox.right,
                layout.logoBox.bottom
            )
            if (isDarkHeader) {
                canvas.drawRoundRect(logoDst, 4f, 4f, IdCardPdfGenerator.fillPaint(Color.WHITE))
            }
            val insetLogo = RectF(logoDst.left + 1.5f, logoDst.top + 1.5f, logoDst.right - 1.5f, logoDst.bottom - 1.5f)
            canvas.drawBitmap(logoBmp, null, insetLogo, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        }

        val headerTextLeft = if (hasLogo) layout.headerTextBox.left else 7f
        val headerTextMaxW = (canonicalW - headerTextLeft - 6f).coerceAtLeast(40f)
        val rawSchoolName = IdCardPrivacyGuard.scrubSensitiveIdPatterns(school.name).ifBlank { "SCHOOL IDENTITY CARD" }

        val schoolFit = IdCardPdfGenerator.shrinkAndFitText(
            text = rawSchoolName,
            initialSizePt = if (settings.orientation == IdCardOrientation.PORTRAIT) 7.8f else 8.4f,
            minSizePt = 5.6f,
            maxWidthPt = headerTextMaxW,
            bold = true
        )
        val schoolPaint = IdCardPdfGenerator.textPaint(schoolFit.resolvedFontSizePt, headerTitleColor, bold = true)
        IdCardPdfGenerator.drawScaledText(canvas, schoolFit.fittedText, headerTextLeft, layout.headerBox.top + 12f, schoolPaint)

        val taglineClean = IdCardPrivacyGuard.scrubSensitiveIdPatterns(settings.schoolTagline)
        val schoolMetaLine = if (taglineClean.isNotBlank()) {
            taglineClean
        } else {
            listOf(
                IdCardPrivacyGuard.scrubSensitiveIdPatterns(school.address),
                IdCardPrivacyGuard.scrubNonPhoneSecretPatterns(school.mobile).takeIf { it.isNotBlank() }?.let { "Ph: $it" }.orEmpty()
            ).filter { it.isNotBlank() }.joinToString(" • ")
        }

        if (schoolMetaLine.isNotBlank()) {
            val subFit = IdCardPdfGenerator.shrinkAndFitText(
                text = schoolMetaLine,
                initialSizePt = 5.4f,
                minSizePt = 4.6f,
                maxWidthPt = headerTextMaxW,
                bold = false
            )
            IdCardPdfGenerator.drawScaledText(
                canvas,
                subFit.fittedText,
                headerTextLeft,
                layout.headerBox.top + 22f,
                IdCardPdfGenerator.textPaint(subFit.resolvedFontSizePt, headerSubColor, bold = false)
            )
        }

        val kindTag = if (subject.kind == IdCardSubjectKind.STAFF) {
            "STAFF ID • ${settings.resolvedValidityLine(subject.session.ifBlank { session })}"
        } else {
            "STUDENT ID • ${settings.resolvedValidityLine(subject.session.ifBlank { session })}"
        }
        val tagFit = IdCardPdfGenerator.shrinkAndFitText(
            text = kindTag,
            initialSizePt = 5.4f,
            minSizePt = 4.5f,
            maxWidthPt = headerTextMaxW,
            bold = true
        )
        IdCardPdfGenerator.drawScaledText(
            canvas,
            tagFit.fittedText,
            headerTextLeft,
            layout.headerBox.bottom - 5f,
            IdCardPdfGenerator.textPaint(tagFit.resolvedFontSizePt, headerTagColor, bold = true)
        )

        // 3. Photo Box (One photo decoded at a time, immediately recycled after draw)
        val photoRect = RectF(
            layout.photoBox.left,
            layout.photoBox.top,
            layout.photoBox.right,
            layout.photoBox.bottom
        )
        val cornerRadius = if (settings.photoShape == IdCardPhotoShape.ROUNDED) 7f else 1.5f
        canvas.drawRoundRect(photoRect, cornerRadius, cornerRadius, IdCardPdfGenerator.fillPaint(accentLightColor))

        when (val decodeOutcome = photoSource.decodePhotoForCard(
            subject = subject,
            targetWidthPx = IdCardPdfGenerator.PRINT_PHOTO_TARGET_W_PX,
            targetHeightPx = IdCardPdfGenerator.PRINT_PHOTO_TARGET_H_PX
        )) {
            is IdCardPhotoDecodeOutcome.Decoded -> {
                val bmp = decodeOutcome.bitmap
                try {
                    val inset = RectF(
                        photoRect.left + 1.2f,
                        photoRect.top + 1.2f,
                        photoRect.right - 1.2f,
                        photoRect.bottom - 1.2f
                    )
                    canvas.save()
                    val clipPath = Path().apply {
                        addRoundRect(inset, cornerRadius, cornerRadius, Path.Direction.CW)
                    }
                    canvas.clipPath(clipPath)
                    canvas.drawBitmap(
                        bmp,
                        null,
                        inset,
                        Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                    )
                    canvas.restore()
                } finally {
                    if (!bmp.isRecycled) {
                        bmp.recycle()
                        onPhotoRecycled()
                    }
                }
            }
            is IdCardPhotoDecodeOutcome.CorruptOrUnreadable -> {
                onPhotoWarning("Skipped unreadable photo for ${subject.fullName} (${decodeOutcome.reason})")
                drawVectorSilhouettePlaceholder(canvas, photoRect, subject.fullName, accentColor)
            }
            is IdCardPhotoDecodeOutcome.NoPhotoProvided -> {
                drawVectorSilhouettePlaceholder(canvas, photoRect, subject.fullName, accentColor)
            }
        }
        canvas.drawRoundRect(photoRect, cornerRadius, cornerRadius, IdCardPdfGenerator.strokePaint(accentColor, 0.9f))

        // 4. Admission / Staff Code Pill Badge
        val badgeRect = RectF(
            layout.badgePillBox.left,
            layout.badgePillBox.top,
            layout.badgePillBox.right,
            layout.badgePillBox.bottom
        )
        val isFilledBadge = settings.template == IdCardTemplate.MODERN_BAND ||
            settings.template == IdCardTemplate.ROYAL_CREST_SPLIT
        val badgeBg = if (isFilledBadge) accentColor else accentLightColor
        val badgeTextCol = if (isFilledBadge) Color.WHITE else accentColor
        canvas.drawRoundRect(badgeRect, 4f, 4f, IdCardPdfGenerator.fillPaint(badgeBg))
        val badgeFit = IdCardPdfGenerator.shrinkAndFitText(
            text = subject.badgeCodeLabel,
            initialSizePt = 5.8f,
            minSizePt = 4.6f,
            maxWidthPt = badgeRect.width() - 6f,
            bold = true
        )
        IdCardPdfGenerator.drawScaledText(
            canvas,
            badgeFit.fittedText,
            badgeRect.centerX(),
            badgeRect.centerY() + 2.1f,
            IdCardPdfGenerator.textPaint(badgeFit.resolvedFontSizePt, badgeTextCol, bold = true, align = Paint.Align.CENTER)
        )

        // 5. Auto-Shrink Subject Full Name (Hindi + English Conjunct/Matra Safe)
        val nameBox = layout.nameBox
        val isPortrait = settings.orientation == IdCardOrientation.PORTRAIT
        val nameFit = IdCardPdfGenerator.shrinkAndFitText(
            text = subject.fullName,
            initialSizePt = if (isPortrait) 8.6f else 8.8f,
            minSizePt = 5.6f,
            maxWidthPt = nameBox.width - 4f,
            bold = true
        )
        val nameAlign = if (isPortrait) Paint.Align.CENTER else Paint.Align.LEFT
        val nameX = if (isPortrait) nameBox.centerX else nameBox.left
        IdCardPdfGenerator.drawScaledText(
            canvas,
            nameFit.fittedText,
            nameX,
            nameBox.top + 10.5f,
            IdCardPdfGenerator.textPaint(nameFit.resolvedFontSizePt, accentColor, bold = true, align = nameAlign)
        )

        // 6. Structured Detail Rows (Strictly within layout.detailRowBoxes)
        val labelWidthPt = if (isPortrait) 38f else 44f
        detailRows.forEachIndexed { idx, (label, value) ->
            val rowBox = layout.detailRowBoxes.getOrNull(idx) ?: return@forEachIndexed
            val baselineY = rowBox.top + min(rowBox.height * 0.78f, 8.8f)

            val labelFit = IdCardPdfGenerator.shrinkAndFitText(
                text = label,
                initialSizePt = 5.8f,
                minSizePt = 4.6f,
                maxWidthPt = labelWidthPt - 2f,
                bold = true
            )
            IdCardPdfGenerator.drawScaledText(
                canvas,
                labelFit.fittedText,
                rowBox.left,
                baselineY,
                IdCardPdfGenerator.textPaint(labelFit.resolvedFontSizePt, IdCardPdfGenerator.COLOR_TEXT_MUTED, bold = true)
            )

            val valueLeft = rowBox.left + labelWidthPt
            val valueMaxW = (rowBox.right - valueLeft - 2f).coerceAtLeast(24f)
            val valueFit = IdCardPdfGenerator.shrinkAndFitText(
                text = value.ifBlank { "-" },
                initialSizePt = 6.2f,
                minSizePt = 4.8f,
                maxWidthPt = valueMaxW,
                bold = true
            )
            IdCardPdfGenerator.drawScaledText(
                canvas,
                valueFit.fittedText,
                valueLeft,
                baselineY,
                IdCardPdfGenerator.textPaint(valueFit.resolvedFontSizePt, IdCardPdfGenerator.COLOR_TEXT_DARK, bold = true)
            )
        }

        // 7. Footer Bar + Optional Principal Signatory
        val footerTop = layout.footerBox.top
        val footerBaseY = canonicalH - 5.5f
        val leftBadgeText = when {
            subject.transportBadge.isNotBlank() -> "BUS: ${subject.transportBadge}"
            subject.kind == IdCardSubjectKind.STAFF -> "AUTHORIZED STAFF"
            else -> "REGULAR STUDENT"
        }
        val leftFooterMaxW = (layout.signatureBox.left - 10f).coerceAtLeast(36f)
        val leftFootFit = IdCardPdfGenerator.shrinkAndFitText(
            text = leftBadgeText,
            initialSizePt = 5.4f,
            minSizePt = 4.4f,
            maxWidthPt = leftFooterMaxW,
            bold = true
        )
        IdCardPdfGenerator.drawScaledText(
            canvas,
            leftFootFit.fittedText,
            6f,
            footerBaseY,
            IdCardPdfGenerator.textPaint(
                leftFootFit.resolvedFontSizePt,
                if (isDarkFooter) IdCardPdfGenerator.COLOR_GOLD_LIGHT else IdCardPdfGenerator.COLOR_TEXT_MUTED,
                bold = true
            )
        )

        if (settings.showPrincipalSignature) {
            IdCardPdfGenerator.drawScaledText(
                canvas,
                "Principal Signatory",
                canonicalW - 6f,
                footerBaseY,
                IdCardPdfGenerator.textPaint(
                    5.4f,
                    if (isDarkFooter) Color.WHITE else accentColor,
                    bold = true,
                    align = Paint.Align.RIGHT
                )
            )
            if (signatures != null && signatures.printEnabled) {
                val idSlot = signatures.configuredSlots.firstOrNull { !it.isSeal } ?: SignatureSlot.PRINCIPAL
                SignaturePdfDrawHelper.drawSignatureAboveLine(
                    canvas = canvas,
                    signatures = signatures,
                    slot = idSlot,
                    anchorX = layout.signatureBox.centerX,
                    lineY = footerBaseY - 6.5f,
                    maxWidthPt = 44f,
                    maxHeightPt = 13f,
                    centerAroundX = true,
                    verticalGapAboveLinePt = 0.5f
                )
                SignaturePdfDrawHelper.drawSchoolSeal(
                    canvas = canvas,
                    signatures = signatures,
                    centerX = layout.signatureBox.left - 12f,
                    centerY = footerTop + 10f,
                    diameterPt = 17f
                )
            }
        }

        canvas.restore()
    }

    fun drawSingleCardBackInBox(
        canvas: Canvas,
        targetBox: PdfBoxPt,
        school: SchoolEntity,
        session: String,
        subject: IdCardSubjectData,
        settings: IdCardPrintSettings,
        logoBmp: Bitmap?,
        signatures: ResolvedDocumentSignatures?
    ) {
        val canonicalW = IdCardLayoutEngine.canonicalCardWidthPt(settings.orientation)
        val canonicalH = IdCardLayoutEngine.canonicalCardHeightPt(settings.orientation)
        val uniformScale = min(targetBox.width / canonicalW, targetBox.height / canonicalH)

        val accentColor = IdCardPdfGenerator.parseColorSafe(settings.accentColorHex, Color.parseColor("#1E3A5F"))
        val accentLightColor = IdCardPdfGenerator.blendWithWhite(accentColor, 0.90f)

        canvas.save()
        canvas.translate(targetBox.left, targetBox.top)
        canvas.scale(uniformScale, uniformScale)

        val cardRect = RectF(0f, 0f, canonicalW, canonicalH)
        canvas.drawRoundRect(cardRect, 6f, 6f, IdCardPdfGenerator.fillPaint(Color.WHITE))

        val backHeaderH = 22f
        canvas.drawRoundRect(RectF(0f, 0f, canonicalW, backHeaderH), 6f, 6f, IdCardPdfGenerator.fillPaint(accentColor))
        canvas.drawRect(0f, backHeaderH - 6f, canonicalW, backHeaderH, IdCardPdfGenerator.fillPaint(accentColor))
        canvas.drawRoundRect(cardRect, 6f, 6f, IdCardPdfGenerator.strokePaint(accentColor, 1.1f))

        val backHdrFit = IdCardPdfGenerator.shrinkAndFitText(
            text = "महत्वपूर्ण विवरण • IMPORTANT INFORMATION",
            initialSizePt = 6.0f,
            minSizePt = 4.8f,
            maxWidthPt = canonicalW - 12f,
            bold = true
        )
        IdCardPdfGenerator.drawScaledText(
            canvas,
            backHdrFit.fittedText,
            canonicalW / 2f,
            14f,
            IdCardPdfGenerator.textPaint(backHdrFit.resolvedFontSizePt, Color.WHITE, bold = true, align = Paint.Align.CENTER)
        )

        var y = backHeaderH + 11f
        val contentLeft = 8f
        val contentW = canonicalW - 16f
        val lineStep = if (settings.orientation == IdCardOrientation.PORTRAIT) 11.5f else 9.8f

        fun drawBackSection(title: String, body: String) {
            if (body.isBlank() || y > canonicalH - 36f) return
            val titleFit = IdCardPdfGenerator.shrinkAndFitText(title, 5.5f, 4.6f, contentW, bold = true)
            IdCardPdfGenerator.drawScaledText(
                canvas,
                titleFit.fittedText,
                contentLeft,
                y,
                IdCardPdfGenerator.textPaint(titleFit.resolvedFontSizePt, accentColor, bold = true)
            )
            y += lineStep * 0.82f

            val lines = IdCardPdfGenerator.wrapTextIntoLines(
                text = body,
                fontSizePt = 5.6f,
                maxWidthPt = contentW,
                maxLines = 2
            )
            lines.forEach { ln ->
                if (y <= canonicalH - 32f) {
                    IdCardPdfGenerator.drawScaledText(
                        canvas,
                        ln,
                        contentLeft,
                        y,
                        IdCardPdfGenerator.textPaint(5.6f, IdCardPdfGenerator.COLOR_TEXT_DARK, bold = false)
                    )
                    y += lineStep * 0.82f
                }
            }
            y += 2.5f
        }

        if (settings.showBackStudentAddress && subject.residentialAddress.isNotBlank()) {
            drawBackSection(
                title = "Address / पता:",
                body = subject.residentialAddress
            )
        }

        if (settings.showBackEmergencyPhones) {
            val emergencyLine = listOfNotNull(
                subject.emergencyPhone.takeIf { it.isNotBlank() }?.let { "Guardian/Staff: $it" },
                IdCardPrivacyGuard.scrubNonPhoneSecretPatterns(school.mobile).takeIf { it.isNotBlank() }?.let { "School Office: $it" }
            ).joinToString("  |  ")
            if (emergencyLine.isNotBlank()) {
                drawBackSection(
                    title = "Emergency Contact / आपातकालीन संपर्क:",
                    body = emergencyLine
                )
            }
        }

        val emailOpt = if (settings.showBackSchoolEmail && school.email.isNotBlank()) {
            IdCardPrivacyGuard.scrubNonPhoneSecretPatterns(school.email)
        } else ""

        val schoolReturnAddr = listOf(
            IdCardPrivacyGuard.scrubSensitiveIdPatterns(school.name),
            IdCardPrivacyGuard.scrubSensitiveIdPatterns(school.address),
            IdCardPrivacyGuard.scrubNonPhoneSecretPatterns(school.mobile).takeIf { it.isNotBlank() }?.let { "Ph: $it" }.orEmpty(),
            emailOpt.takeIf { it.isNotBlank() }?.let { "Email: $it" }.orEmpty()
        ).filter { it.isNotBlank() }.joinToString(", ")

        if (settings.showBackReturnLine) {
            drawBackSection(
                title = settings.resolvedBackReturnLine(),
                body = schoolReturnAddr
            )
        } else if (schoolReturnAddr.isNotBlank()) {
            drawBackSection(
                title = "School Address / विद्यालय पता:",
                body = schoolReturnAddr
            )
        }

        drawBackSection(
            title = "Instructions / निर्देश (${settings.resolvedValidityLine(subject.session.ifBlank { session })}):",
            body = settings.resolvedBackInstructionsLine()
        )

        val footerTop = canonicalH - 26f
        canvas.drawRect(1f, footerTop, canonicalW - 1f, canonicalH - 1f, IdCardPdfGenerator.fillPaint(accentLightColor))
        canvas.drawLine(6f, footerTop, canonicalW - 6f, footerTop, IdCardPdfGenerator.strokePaint(IdCardPdfGenerator.COLOR_BORDER_MUTED, 0.6f))

        if (logoBmp != null && !logoBmp.isRecycled) {
            val smLogo = RectF(8f, footerTop + 4f, 24f, canonicalH - 4f)
            canvas.drawBitmap(logoBmp, null, smLogo, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        }
        val validityFoot = settings.resolvedValidityLine(subject.session.ifBlank { session })
        val valX = if (logoBmp != null && !logoBmp.isRecycled) 28f else 8f
        val valFit = IdCardPdfGenerator.shrinkAndFitText(
            text = "Valid: $validityFoot",
            initialSizePt = 5.3f,
            minSizePt = 4.4f,
            maxWidthPt = (canonicalW - valX - 68f).coerceAtLeast(36f),
            bold = true
        )
        IdCardPdfGenerator.drawScaledText(
            canvas,
            valFit.fittedText,
            valX,
            canonicalH - 8f,
            IdCardPdfGenerator.textPaint(valFit.resolvedFontSizePt, IdCardPdfGenerator.COLOR_TEXT_MUTED, bold = true)
        )

        if (settings.showPrincipalSignature) {
            IdCardPdfGenerator.drawScaledText(
                canvas,
                "Issuing Authority",
                canonicalW - 8f,
                canonicalH - 5f,
                IdCardPdfGenerator.textPaint(5.2f, accentColor, bold = true, align = Paint.Align.RIGHT)
            )
            if (signatures != null && signatures.printEnabled) {
                val idSlot = signatures.configuredSlots.firstOrNull { !it.isSeal } ?: SignatureSlot.PRINCIPAL
                SignaturePdfDrawHelper.drawSignatureAboveLine(
                    canvas = canvas,
                    signatures = signatures,
                    slot = idSlot,
                    anchorX = canonicalW - 34f,
                    lineY = canonicalH - 11f,
                    maxWidthPt = 42f,
                    maxHeightPt = 12f,
                    centerAroundX = true,
                    verticalGapAboveLinePt = 0.5f
                )
            }
        }

        canvas.restore()
    }

    private fun drawVectorSilhouettePlaceholder(
        canvas: Canvas,
        photoRect: RectF,
        fullName: String,
        accentColor: Int
    ) {
        val silhouetteColor = IdCardPdfGenerator.blendWithWhite(accentColor, 0.45f)
        val cx = photoRect.centerX()
        val cy = photoRect.centerY()
        val rHead = min(photoRect.width(), photoRect.height()) * 0.17f

        canvas.drawCircle(cx, cy - rHead * 0.85f, rHead, IdCardPdfGenerator.fillPaint(silhouetteColor))

        val shoulderW = photoRect.width() * 0.56f
        val shoulderH = photoRect.height() * 0.30f
        val shoulderRect = RectF(
            cx - shoulderW / 2f,
            cy + rHead * 0.35f,
            cx + shoulderW / 2f,
            cy + rHead * 0.35f + shoulderH
        )
        canvas.drawRoundRect(shoulderRect, shoulderW * 0.35f, shoulderW * 0.35f, IdCardPdfGenerator.fillPaint(silhouetteColor))

        val initials = IdCardPdfGenerator.extractInitials(fullName)
        if (initials.isNotEmpty()) {
            val initP = IdCardPdfGenerator.textPaint(6.2f, accentColor, bold = true, align = Paint.Align.CENTER)
            IdCardPdfGenerator.drawScaledText(canvas, initials, cx, photoRect.bottom - 4.5f, initP)
        }
    }
}
