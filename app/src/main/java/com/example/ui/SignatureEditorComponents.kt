package com.example.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.RectF
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.RotateLeft
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.LeaveSubDateUtils
import com.example.domain.SignatureBitmapCache
import com.example.domain.SignatureEngine
import com.example.domain.SignatureProcessedImageResult
import com.example.domain.SignatureSlot
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.theme.AppTheme
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SignatureUploadAndDrawDialog(
    target: SignatureEditorTarget,
    schoolName: String,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onSaveProcessed: (label: String, effectiveFromIso: String, processed: SignatureProcessedImageResult.Success) -> Unit
) {
    val context = LocalContext.current
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    val isSeal = target.slot.isSeal
    val inkColor = MaterialTheme.colorScheme.primary
    val guideLineColor = MaterialTheme.colorScheme.outlineVariant

    var inputMode by remember { mutableIntStateOf(0) }
    var customLabel by remember(target) { mutableStateOf(target.initialLabel) }
    var effectiveFromIso by remember { mutableStateOf(LeaveSubDateUtils.todayIso()) }

    var rawUploadedBitmap by remember(target) {
        mutableStateOf(
            target.existingVersion?.let {
                SignatureBitmapCache.getOrDecode(it.id, it.imageBase64)
            }
        )
    }

    var rotationDegrees by remember { mutableIntStateOf(0) }
    var cropHorizontalPct by remember { mutableFloatStateOf(0f) }
    var cropVerticalPct by remember { mutableFloatStateOf(0f) }

    var autoRemoveWhiteBg by remember { mutableStateOf(true) }
    var bgRemoveStrength by remember { mutableFloatStateOf(0.55f) }
    var keepColors by remember(isSeal) { mutableStateOf(isSeal) }

    val drawnStrokes = remember { mutableStateListOf<List<Pair<Float, Float>>>() }
    val activeStroke = remember { mutableStateListOf<Pair<Float, Float>>() }
    var canvasWidthPx by remember { mutableIntStateOf(600) }
    var canvasHeightPx by remember { mutableIntStateOf(240) }
    var strokeCreationCounter by remember { mutableIntStateOf(0) }

    var localError by remember { mutableStateOf<String?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
            }.onSuccess { bmp ->
                if (bmp != null) {
                    rawUploadedBitmap = bmp
                    rotationDegrees = 0
                    cropHorizontalPct = 0f
                    cropVerticalPct = 0f
                    inputMode = 0
                    localError = null
                } else {
                    localError = if (isHindi) "चुनी गई छवि पढ़ी नहीं जा सकी।" else "Could not decode the selected image."
                }
            }.onFailure { e ->
                localError = e.message ?: if (isHindi) "छवि पढ़ने में विफल।" else "Failed to read image."
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bmp ->
        if (bmp != null) {
            rawUploadedBitmap = bmp
            rotationDegrees = 0
            cropHorizontalPct = 0f
            cropVerticalPct = 0f
            inputMode = 0
            localError = null
        }
    }

    val sourceBitmapForProcessing: Bitmap? = remember(
        inputMode,
        rawUploadedBitmap,
        strokeCreationCounter,
        canvasWidthPx,
        canvasHeightPx,
        isSeal
    ) {
        if (inputMode == 1) {
            if (drawnStrokes.isEmpty()) {
                null
            } else {
                val cw = canvasWidthPx.coerceAtLeast(100).toFloat()
                val ch = canvasHeightPx.coerceAtLeast(80).toFloat()
                val normalized = drawnStrokes.map { stroke ->
                    stroke.map { (x, y) -> (x / cw).coerceIn(0f, 1f) to (y / ch).coerceIn(0f, 1f) }
                }
                SignatureEngine.renderStrokesToBitmap(
                    strokes = normalized,
                    isSeal = isSeal
                )
            }
        } else {
            rawUploadedBitmap
        }
    }

    val processedOutcome: SignatureProcessedImageResult? = remember(
        sourceBitmapForProcessing,
        inputMode,
        rotationDegrees,
        cropHorizontalPct,
        cropVerticalPct,
        autoRemoveWhiteBg,
        bgRemoveStrength,
        keepColors,
        isSeal
    ) {
        val src = sourceBitmapForProcessing ?: return@remember null
        if (inputMode == 1) {
            SignatureEngine.processAndEncodeSignaturePng(
                source = src,
                isSeal = isSeal,
                autoRemoveWhiteBg = false,
                bgRemovalStrength = 0f,
                keepColors = true
            )
        } else {
            val cropped = SignatureEngine.cropAndRotateBitmap(
                source = src,
                cropRectNormalized = RectF(
                    cropHorizontalPct,
                    cropVerticalPct,
                    1f - cropHorizontalPct,
                    1f - cropVerticalPct
                ),
                rotationDegrees = rotationDegrees
            )
            SignatureEngine.processAndEncodeSignaturePng(
                source = cropped,
                isSeal = isSeal,
                autoRemoveWhiteBg = autoRemoveWhiteBg,
                bgRemovalStrength = bgRemoveStrength,
                keepColors = keepColors
            )
        }
    }

    val processedSuccess = processedOutcome as? SignatureProcessedImageResult.Success
    val processedError = (processedOutcome as? SignatureProcessedImageResult.Error)?.let {
        if (isHindi) it.messageHi else it.messageEn
    }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = if (isHindi) {
            "${target.slot.labelHi} • अपलोड / बनाएं"
        } else {
            "${target.slot.labelEn} • Upload or Draw"
        },
        confirmLabel = if (isHindi) "हस्ताक्षर सहेजें" else "Save Signature",
        onConfirm = {
            val result = processedSuccess
            if (result == null) {
                localError = processedError ?: if (isHindi) {
                    "कृपया पहले एक छवि अपलोड करें या हस्ताक्षर बनाएं।"
                } else {
                    "Please upload an image or draw a signature first."
                }
                return@GlassDialog
            }
            onSaveProcessed(
                customLabel.trim().ifBlank { target.slot.labelEn },
                effectiveFromIso.trim().ifBlank { LeaveSubDateUtils.todayIso() },
                result
            )
        },
        confirmEnabled = processedSuccess != null,
        dismissLabel = if (isHindi) "रद्द करें" else "Cancel",
        onDismiss = onDismiss,
        confirmTestTag = "sig_dialog_save_button",
        dismissTestTag = "sig_dialog_cancel_button"
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GlassChip(
                    label = if (isHindi) "गैलरी / कैमरा अपलोड" else "Camera or Gallery",
                    selected = inputMode == 0,
                    leadingIcon = Icons.Default.Image,
                    onClick = { inputMode = 0 },
                    modifier = Modifier.testTag("sig_dialog_mode_upload_chip")
                )
                GlassChip(
                    label = if (isHindi) "उंगली से बनाएं" else "Draw with Finger",
                    selected = inputMode == 1,
                    leadingIcon = Icons.Default.Draw,
                    onClick = { inputMode = 1 },
                    modifier = Modifier.testTag("sig_dialog_mode_draw_chip")
                )
            }

            if (target.slot == SignatureSlot.CUSTOM || target.slot == SignatureSlot.CLASS_TEACHER) {
                GlassTextField(
                    value = customLabel,
                    onValueChange = { customLabel = it.take(60) },
                    label = if (isHindi) "दस्तावेज़ पर छपने वाला पद नाम" else "Printed Label Below Signature",
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sig_dialog_label_input")
                )
            }

            GlassTextField(
                value = effectiveFromIso,
                onValueChange = { effectiveFromIso = it.take(10) },
                label = if (isHindi) "प्रभावी तिथि (YYYY-MM-DD)" else "Effective From Date (YYYY-MM-DD)",
                placeholder = LeaveSubDateUtils.todayIso(),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sig_dialog_effective_from_input")
            )

            if (inputMode == 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GlassButton(
                        text = if (isHindi) "गैलरी चुनें" else "Gallery",
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        variant = GlassButtonVariant.Secondary,
                        leadingIcon = Icons.Default.Image,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("sig_dialog_pick_gallery_button")
                    )
                    GlassButton(
                        text = if (isHindi) "कैमरा" else "Camera",
                        onClick = { cameraLauncher.launch(null) },
                        variant = GlassButtonVariant.Secondary,
                        leadingIcon = Icons.Default.CameraAlt,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("sig_dialog_take_photo_button")
                    )
                }

                if (rawUploadedBitmap != null) {
                    GlassSurface(
                        shape = RoundedCornerShape(radii.md),
                        intensity = GlassIntensity.Subtle,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isHindi) "घुमाएँ और क्रॉप करें" else "Crop & Rotate",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    GlassChip(
                                        label = "↺ -90°",
                                        selected = false,
                                        leadingIcon = Icons.Default.RotateLeft,
                                        onClick = { rotationDegrees = (rotationDegrees - 90) % 360 },
                                        modifier = Modifier.testTag("sig_dialog_rotate_left_button")
                                    )
                                    GlassChip(
                                        label = "↻ +90°",
                                        selected = false,
                                        leadingIcon = Icons.Default.RotateRight,
                                        onClick = { rotationDegrees = (rotationDegrees + 90) % 360 },
                                        modifier = Modifier.testTag("sig_dialog_rotate_right_button")
                                    )
                                }
                            }

                            Text(
                                text = if (isHindi) {
                                    "किनारे का मार्जिन ट्रिम करें: ${(cropHorizontalPct * 100).roundToInt()}%"
                                } else {
                                    "Trim Side Edges: ${(cropHorizontalPct * 100).roundToInt()}%"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary
                            )
                            Slider(
                                value = cropHorizontalPct,
                                onValueChange = {
                                    cropHorizontalPct = it.coerceIn(0f, 0.35f)
                                    cropVerticalPct = (it * 0.7f).coerceIn(0f, 0.30f)
                                },
                                valueRange = 0f..0.35f,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("sig_dialog_crop_slider")
                            )
                        }
                    }

                    GlassSurface(
                        shape = RoundedCornerShape(radii.md),
                        intensity = GlassIntensity.Subtle,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(
                                        text = if (isHindi) "सफेद पृष्ठभूमि स्वतः हटाएं" else "Auto remove white background",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = if (isHindi) "कागज़ की पृष्ठभूमि को पारदर्शी बनाता है" else "Makes paper background transparent over documents",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
                                    )
                                }
                                Switch(
                                    checked = autoRemoveWhiteBg,
                                    onCheckedChange = { autoRemoveWhiteBg = it },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("sig_dialog_remove_bg_switch")
                                )
                            }

                            if (autoRemoveWhiteBg) {
                                Text(
                                    text = if (isHindi) {
                                        "पृष्ठभूमि हटाने की शक्ति (Strength): ${(bgRemoveStrength * 100).roundToInt()}%"
                                    } else {
                                        "Background Removal Strength: ${(bgRemoveStrength * 100).roundToInt()}%"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary
                                )
                                Slider(
                                    value = bgRemoveStrength,
                                    onValueChange = { bgRemoveStrength = it },
                                    valueRange = 0.05f..0.95f,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("sig_dialog_strength_slider")
                                )
                            }

                            if (isSeal) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                        Text(
                                            text = if (isHindi) "मुहर के रंग बनाए रखें (Keep colours)" else "Keep colours (do not turn black & white)",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = if (isHindi) "नीली/बैंगनी स्याही वाली स्कूल मुहर के लिए" else "Preserves blue/violet/red stamp ink colour",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary
                                        )
                                    }
                                    Switch(
                                        checked = keepColors,
                                        onCheckedChange = { keepColors = it },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("sig_dialog_keep_colors_switch")
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isHindi) "नीचे खाली कैनवास पर उंगली से हस्ताक्षर करें:" else "Draw your signature with your finger below:",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textSecondary
                        )
                        GlassChip(
                            label = if (isHindi) "साफ़ करें" else "Clear Canvas",
                            selected = false,
                            leadingIcon = Icons.Default.Clear,
                            onClick = {
                                drawnStrokes.clear()
                                activeStroke.clear()
                                strokeCreationCounter++
                            },
                            modifier = Modifier.testTag("sig_dialog_clear_canvas_button")
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (isSeal) 190.dp else 140.dp)
                            .clip(RoundedCornerShape(radii.md))
                            .background(Color.White)
                            .border(1.5.dp, colors.primaryAccent.copy(alpha = 0.6f), RoundedCornerShape(radii.md))
                            .testTag("sig_dialog_drawing_canvas")
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = { offset ->
                                        activeStroke.clear()
                                        activeStroke.add(offset.x to offset.y)
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        activeStroke.add(change.position.x to change.position.y)
                                    },
                                    onDragEnd = {
                                        if (activeStroke.isNotEmpty()) {
                                            drawnStrokes.add(activeStroke.toList())
                                            activeStroke.clear()
                                            strokeCreationCounter++
                                        }
                                    },
                                    onDragCancel = {
                                        activeStroke.clear()
                                    }
                                )
                            }
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            canvasWidthPx = size.width.roundToInt().coerceAtLeast(100)
                            canvasHeightPx = size.height.roundToInt().coerceAtLeast(80)

                            val guideY = size.height * 0.78f
                            drawLine(
                                color = guideLineColor,
                                start = Offset(20f, guideY),
                                end = Offset(size.width - 20f, guideY),
                                strokeWidth = 2f
                            )

                            val allStrokes = drawnStrokes + if (activeStroke.isNotEmpty()) listOf(activeStroke.toList()) else emptyList()
                            allStrokes.forEach { stroke ->
                                if (stroke.size == 1) {
                                    val pt = stroke.first()
                                    drawCircle(
                                        color = inkColor,
                                        radius = 3.5f,
                                        center = Offset(pt.first, pt.second)
                                    )
                                } else if (stroke.size > 1) {
                                    val path = Path().apply {
                                        moveTo(stroke.first().first, stroke.first().second)
                                        for (i in 1 until stroke.size) {
                                            lineTo(stroke[i].first, stroke[i].second)
                                        }
                                    }
                                    drawPath(
                                        path = path,
                                        color = inkColor,
                                        style = Stroke(
                                            width = 5.5f,
                                            cap = StrokeCap.Round,
                                            join = StrokeJoin.Round
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = if (isHindi) "पारदर्शिता पूर्वावलोकन (चेकरबोर्ड पर)" else "Transparency Preview (over checkerboard)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                CheckerboardPreviewBox(
                    bitmap = processedSuccess?.bitmap,
                    isSeal = isSeal,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (isSeal) 130.dp else 100.dp)
                        .testTag("sig_dialog_checkerboard_preview")
                )

                if (processedSuccess != null) {
                    val kb = processedSuccess.pngBytes.size / 1024.0
                    val maxDimText = if (isSeal) "≤ 500×500 px" else "≤ 600×240 px"
                    Text(
                        text = String.format(
                            java.util.Locale.US,
                            "PNG Output: %d×%d px (%s) • %.1f KB / 80.0 KB max",
                            processedSuccess.widthPx,
                            processedSuccess.heightPx,
                            maxDimText,
                            kb
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.primaryAccent,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.testTag("sig_dialog_output_stats")
                    )
                }
            }

            SampleDocumentSignaturePreview(
                schoolName = schoolName,
                roleLabel = customLabel.ifBlank { target.slot.labelEn },
                isSeal = isSeal,
                isHindi = isHindi,
                previewBitmap = processedSuccess?.bitmap,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sig_dialog_sample_doc_preview")
            )

            val errText = localError ?: processedError
            if (!errText.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(radii.sm),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sig_dialog_error_banner")
                ) {
                    Text(
                        text = errText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun SampleDocumentSignaturePreview(
    schoolName: String,
    roleLabel: String,
    isSeal: Boolean,
    isHindi: Boolean,
    previewBitmap: Bitmap?,
    modifier: Modifier = Modifier
) {
    val radii = AppTheme.radii
    val paperBg = MaterialTheme.colorScheme.surfaceContainerLowest
    val borderColor = MaterialTheme.colorScheme.outlineVariant
    val titleColor = MaterialTheme.colorScheme.onSurface
    val bodyColor = MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        shape = RoundedCornerShape(radii.md),
        color = paperBg,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = if (isHindi) "लाइव नमूना दस्तावेज़ पूर्वावलोकन" else "LIVE SAMPLE DOCUMENT PREVIEW",
                    style = MaterialTheme.typography.labelSmall,
                    color = bodyColor,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = schoolName,
                    style = MaterialTheme.typography.labelSmall,
                    color = bodyColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Text(
                text = if (isHindi) {
                    "यह प्रमाणित करता है कि उपरोक्त छात्र रिकॉर्ड और आधिकारिक विवरण ${LeaveSubDateUtils.todayIso()} को सत्यापित व जारी किए गए हैं।"
                } else {
                    "This certifies that the student record and official particulars above are verified and issued on ${LeaveSubDateUtils.todayIso()}."
                },
                style = MaterialTheme.typography.bodySmall,
                color = titleColor
            )

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.weight(1f)
                ) {
                    if (isSeal && previewBitmap != null) {
                        Image(
                            bitmap = previewBitmap.asImageBitmap(),
                            contentDescription = if (isHindi) "दस्तावेज़ पर नमूना मुहर" else "Sample seal on document",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(56.dp)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .border(1.dp, borderColor, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isHindi) "मुहर" else "SEAL",
                                style = MaterialTheme.typography.labelSmall,
                                color = bodyColor
                            )
                        }
                    }
                    Text(
                        text = if (isHindi) "स्कूल मुहर" else "School Seal",
                        style = MaterialTheme.typography.labelSmall,
                        color = bodyColor
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.weight(1f)
                ) {
                    if (!isSeal && previewBitmap != null) {
                        Image(
                            bitmap = previewBitmap.asImageBitmap(),
                            contentDescription = if (isHindi) "दस्तावेज़ पर नमूना हस्ताक्षर" else "Sample signature on document",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .width(120.dp)
                                .height(42.dp)
                        )
                    } else {
                        Spacer(modifier = Modifier.height(34.dp))
                    }
                    HorizontalDivider(
                        modifier = Modifier.width(120.dp),
                        thickness = 1.dp,
                        color = titleColor
                    )
                    Text(
                        text = roleLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = titleColor,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
