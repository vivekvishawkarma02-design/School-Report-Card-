package com.example.domain

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import com.example.domain.i18n.suiteUiStr
import com.example.domain.i18n.suiteUiFmt

/**
 * TASK S1: Signatures and School Seal domain models, validation, image processing,
 * historical version resolution, local bitmap caching, and per-school document print rules.
 */
enum class SignatureSlot(
    val id: String,
    val labelEn: String,
    val labelHi: String,
    val defaultPrintLabelEn: String,
    val isSeal: Boolean = false
) {
    PRINCIPAL(
        id = "PRINCIPAL",
        labelEn = "Principal",
        labelHi = "प्रधानाचार्य",
        defaultPrintLabelEn = "Principal"
    ),
    DIRECTOR_OWNER(
        id = "DIRECTOR_OWNER",
        labelEn = "Director / Owner",
        labelHi = "निदेशक / प्रबंधक",
        defaultPrintLabelEn = "Director / Owner"
    ),
    EXAM_INCHARGE(
        id = "EXAM_INCHARGE",
        labelEn = "Exam In-Charge",
        labelHi = "परीक्षा प्रभारी",
        defaultPrintLabelEn = "Exam In-Charge"
    ),
    FEE_CLERK(
        id = "FEE_CLERK",
        labelEn = "Fee Clerk",
        labelHi = "फीस लिपिक",
        defaultPrintLabelEn = "Fee Clerk"
    ),
    CLASS_TEACHER(
        id = "CLASS_TEACHER",
        labelEn = "Class Teacher",
        labelHi = "कक्षा अध्यापक",
        defaultPrintLabelEn = "Class Teacher"
    ),
    SCHOOL_SEAL(
        id = "SCHOOL_SEAL",
        labelEn = "School Seal",
        labelHi = "स्कूल मुहर",
        defaultPrintLabelEn = "School Seal",
        isSeal = true
    ),
    CUSTOM(
        id = "CUSTOM",
        labelEn = "Custom Signatory",
        labelHi = "अन्य हस्ताक्षरकर्ता",
        defaultPrintLabelEn = "Authorised Signatory"
    );

    companion object {
        fun fromId(raw: String?): SignatureSlot {
            val clean = raw?.trim().orEmpty()
            return entries.firstOrNull { it.id.equals(clean, ignoreCase = true) || it.name.equals(clean, ignoreCase = true) }
                ?: PRINCIPAL
        }
    }
}

enum class SignatureDocumentType(
    val id: String,
    val titleEn: String,
    val titleHi: String,
    val defaultSlots: List<SignatureSlot>
) {
    FEE_RECEIPT(
        id = "FEE_RECEIPT",
        titleEn = "Fee Receipt",
        titleHi = "फीस रसीद",
        defaultSlots = listOf(SignatureSlot.FEE_CLERK, SignatureSlot.SCHOOL_SEAL)
    ),
    REPORT_CARD(
        id = "REPORT_CARD",
        titleEn = "Report Card",
        titleHi = "रिपोर्ट कार्ड",
        defaultSlots = listOf(SignatureSlot.CLASS_TEACHER, SignatureSlot.PRINCIPAL, SignatureSlot.SCHOOL_SEAL)
    ),
    CERTIFICATE_GENERAL(
        id = "CERTIFICATE_GENERAL",
        titleEn = "Certificates (Bonafide / Fee / Character)",
        titleHi = "प्रमाणपत्र (बोनाफाइड / फीस / चरित्र)",
        defaultSlots = listOf(SignatureSlot.PRINCIPAL, SignatureSlot.SCHOOL_SEAL)
    ),
    TRANSFER_CERTIFICATE(
        id = "TRANSFER_CERTIFICATE",
        titleEn = "Transfer Certificate (TC)",
        titleHi = "स्थानांतरण प्रमाणपत्र (TC)",
        defaultSlots = listOf(SignatureSlot.PRINCIPAL, SignatureSlot.SCHOOL_SEAL)
    ),
    ADMIT_CARD(
        id = "ADMIT_CARD",
        titleEn = "Admit Card",
        titleHi = "प्रवेश पत्र",
        defaultSlots = listOf(SignatureSlot.EXAM_INCHARGE, SignatureSlot.PRINCIPAL, SignatureSlot.SCHOOL_SEAL)
    ),
    ID_CARD(
        id = "ID_CARD",
        titleEn = "Student ID Card",
        titleHi = "छात्र पहचान पत्र",
        defaultSlots = listOf(SignatureSlot.PRINCIPAL, SignatureSlot.SCHOOL_SEAL)
    ),
    SALARY_SLIP(
        id = "SALARY_SLIP",
        titleEn = "Salary Slip",
        titleHi = "वेतन पर्ची",
        defaultSlots = listOf(SignatureSlot.DIRECTOR_OWNER, SignatureSlot.PRINCIPAL, SignatureSlot.SCHOOL_SEAL)
    ),
    ADMISSION_FORM(
        id = "ADMISSION_FORM",
        titleEn = "Admission Form",
        titleHi = "प्रवेश फॉर्म",
        defaultSlots = listOf(SignatureSlot.FEE_CLERK, SignatureSlot.PRINCIPAL, SignatureSlot.SCHOOL_SEAL)
    );

    companion object {
        fun fromId(raw: String?): SignatureDocumentType? {
            val clean = raw?.trim().orEmpty()
            return entries.firstOrNull { it.id.equals(clean, ignoreCase = true) || it.name.equals(clean, ignoreCase = true) }
        }
    }
}

enum class TcSealPosition(
    val id: String,
    val labelEn: String,
    val labelHi: String
) {
    LEFT("LEFT", "Left", "बाएँ"),
    CENTER("CENTER", "Centre", "मध्य"),
    RIGHT("RIGHT", "Beside Principal", "प्रधानाचार्य के पास");

    companion object {
        fun fromId(raw: String?): TcSealPosition {
            val clean = raw?.trim().orEmpty()
            return entries.firstOrNull { it.id.equals(clean, ignoreCase = true) || it.name.equals(clean, ignoreCase = true) }
                ?: CENTER
        }
    }
}

enum class TcSealSizePreset(
    val id: String,
    val labelEn: String,
    val labelHi: String,
    val sizePt: Float
) {
    SMALL("SMALL", "Small", "छोटा", 40f),
    MEDIUM("MEDIUM", "Medium", "मध्यम", 50f),
    LARGE("LARGE", "Large", "बड़ा", 62f);

    companion object {
        fun fromId(raw: String?): TcSealSizePreset {
            val clean = raw?.trim().orEmpty()
            return entries.firstOrNull { it.id.equals(clean, ignoreCase = true) || it.name.equals(clean, ignoreCase = true) }
                ?: MEDIUM
        }
    }
}

data class SchoolSignatureVersion(
    val id: String = "",
    val schoolId: String = "",
    val slot: SignatureSlot = SignatureSlot.PRINCIPAL,
    val label: String = slot.defaultPrintLabelEn,
    val teacherId: String = "",
    val imageBase64: String = "",
    val widthPx: Int = 0,
    val heightPx: Int = 0,
    val effectiveFrom: String = "2026-04-01",
    val active: Boolean = true,
    val createdBy: String = "",
    val createdAtMs: Long = 0L
)

data class DocumentSignaturePrintRule(
    val documentType: SignatureDocumentType,
    val enabledByDefault: Boolean = true,
    val slots: List<SignatureSlot> = documentType.defaultSlots,
    val tcIncludeClassTeacher: Boolean = false,
    val tcSealPosition: TcSealPosition = TcSealPosition.CENTER,
    val tcSealSize: TcSealSizePreset = TcSealSizePreset.MEDIUM
)

data class SchoolSignaturePrintConfig(
    val schoolId: String = "",
    val rulesByDocType: Map<SignatureDocumentType, DocumentSignaturePrintRule> = defaultRules(),
    val updatedBy: String = "",
    val updatedAtMs: Long = 0L
) {
    fun ruleFor(docType: SignatureDocumentType): DocumentSignaturePrintRule =
        rulesByDocType[docType] ?: DocumentSignaturePrintRule(documentType = docType)

    fun toJsonString(): String {
        val root = JSONObject()
        val rulesObj = JSONObject()
        SignatureDocumentType.entries.forEach { docType ->
            val rule = ruleFor(docType)
            val ruleObj = JSONObject()
            ruleObj.put("enabledByDefault", rule.enabledByDefault)
            val slotsArr = JSONArray()
            rule.slots.distinct().forEach { slotsArr.put(it.id) }
            ruleObj.put("slots", slotsArr)
            if (docType == SignatureDocumentType.TRANSFER_CERTIFICATE) {
                ruleObj.put("tcIncludeClassTeacher", rule.tcIncludeClassTeacher)
                ruleObj.put("tcSealPosition", rule.tcSealPosition.id)
                ruleObj.put("tcSealSize", rule.tcSealSize.id)
            }
            rulesObj.put(docType.id, ruleObj)
        }
        root.put("version", 1)
        root.put("rules", rulesObj)
        return root.toString()
    }

    companion object {
        fun defaultRules(): Map<SignatureDocumentType, DocumentSignaturePrintRule> =
            SignatureDocumentType.entries.associateWith { docType ->
                DocumentSignaturePrintRule(documentType = docType)
            }

        fun fromJsonString(
            schoolId: String,
            rawJson: String,
            updatedBy: String = "",
            updatedAtMs: Long = 0L
        ): SchoolSignaturePrintConfig {
            val base = defaultRules().toMutableMap()
            if (rawJson.isBlank()) {
                return SchoolSignaturePrintConfig(
                    schoolId = schoolId,
                    rulesByDocType = base,
                    updatedBy = updatedBy,
                    updatedAtMs = updatedAtMs
                )
            }
            runCatching {
                val root = JSONObject(rawJson)
                val rulesObj = root.optJSONObject("rules") ?: return@runCatching
                SignatureDocumentType.entries.forEach { docType ->
                    val r = rulesObj.optJSONObject(docType.id) ?: return@forEach
                    val enabled = r.optBoolean("enabledByDefault", true)
                    val slotsArr = r.optJSONArray("slots")
                    val parsedSlots = if (slotsArr != null) {
                        buildList {
                            for (i in 0 until slotsArr.length()) {
                                val slotId = slotsArr.optString(i, "")
                                if (slotId.isNotBlank()) {
                                    add(SignatureSlot.fromId(slotId))
                                }
                            }
                        }.distinct()
                    } else {
                        docType.defaultSlots
                    }
                    val tcIncludeCt = r.optBoolean("tcIncludeClassTeacher", SignatureSlot.CLASS_TEACHER in parsedSlots)
                    val tcPos = TcSealPosition.fromId(r.optString("tcSealPosition", TcSealPosition.CENTER.id))
                    val tcSize = TcSealSizePreset.fromId(r.optString("tcSealSize", TcSealSizePreset.MEDIUM.id))
                    base[docType] = DocumentSignaturePrintRule(
                        documentType = docType,
                        enabledByDefault = enabled,
                        slots = parsedSlots,
                        tcIncludeClassTeacher = tcIncludeCt,
                        tcSealPosition = tcPos,
                        tcSealSize = tcSize
                    )
                }
            }
            return SchoolSignaturePrintConfig(
                schoolId = schoolId,
                rulesByDocType = base,
                updatedBy = updatedBy,
                updatedAtMs = updatedAtMs
            )
        }
    }
}

sealed class SignatureProcessedImageResult {
    data class Success(
        val bitmap: Bitmap,
        val pngBytes: ByteArray,
        val base64: String,
        val widthPx: Int,
        val heightPx: Int
    ) : SignatureProcessedImageResult()

    data class Error(
        val messageEn: String,
        val messageHi: String
    ) : SignatureProcessedImageResult()
}

data class ResolvedSignatureSlotItem(
    val slot: SignatureSlot,
    val displayLabel: String,
    val version: SchoolSignatureVersion?,
    val bitmap: Bitmap?
)

data class ResolvedDocumentSignatures(
    val documentType: SignatureDocumentType,
    val documentDateIso: String,
    val printEnabled: Boolean,
    val configuredSlots: List<SignatureSlot>,
    val items: List<ResolvedSignatureSlotItem>,
    val tcSealPosition: TcSealPosition = TcSealPosition.CENTER,
    val tcSealSize: TcSealSizePreset = TcSealSizePreset.MEDIUM
) {
    fun hasSlotConfigured(slot: SignatureSlot): Boolean =
        printEnabled && slot in configuredSlots

    fun itemFor(slot: SignatureSlot): ResolvedSignatureSlotItem? =
        if (!printEnabled) null else items.firstOrNull { it.slot == slot }

    fun bitmapFor(slot: SignatureSlot): Bitmap? =
        itemFor(slot)?.bitmap

    fun summaryLine(isHindi: Boolean = false): String {
        if (!printEnabled) {
            return suiteUiStr(isHindi, "हस्ताक्षर व मुहर: बंद (OFF)", "Signatures & Seal: OFF")
        }
        if (items.isEmpty()) {
            return suiteUiStr(isHindi, "कोई हस्ताक्षर स्लॉट चयनित नहीं", "No signature slots selected")
        }
        val parts = items.map { item ->
            if (item.version != null) {
                item.displayLabel
            } else {
                suiteUiFmt(isHindi, "{0} (खाली लाइन)", "{0} (blank line)", item.displayLabel)
            }
        }
        val prefix = suiteUiStr(isHindi, "प्रिंट होंगे: ", "Will print: ")
        return prefix + parts.joinToString(", ")
    }
}

/**
 * In-memory LRU cache of decoded signature & seal bitmaps keyed by version id + payload hash.
 * Ensures repeated PDF generation never re-decodes Base64 or hits Firestore.
 */
object SignatureBitmapCache {
    private const val MAX_ENTRIES = 64
    private val lock = Any()
    private val cache = object : LinkedHashMap<String, Bitmap>(MAX_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?): Boolean =
            size > MAX_ENTRIES
    }

    fun getOrDecode(versionId: String, imageBase64: String): Bitmap? {
        if (imageBase64.isBlank()) return null
        val key = "${versionId.trim()}|${imageBase64.hashCode()}|${imageBase64.length}"
        synchronized(lock) {
            val existing = cache[key]
            if (existing != null && !existing.isRecycled) {
                return existing
            }
        }
        val decoded = runCatching {
            val bytes = Base64.decode(imageBase64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }.getOrNull() ?: return null

        synchronized(lock) {
            cache[key] = decoded
        }
        return decoded
    }

    fun clear() {
        synchronized(lock) {
            cache.clear()
        }
    }
}

object SignatureEngine {
    const val MAX_SIGNATURE_WIDTH_PX = 600
    const val MAX_SIGNATURE_HEIGHT_PX = 240
    const val MAX_SEAL_WIDTH_PX = 500
    const val MAX_SEAL_HEIGHT_PX = 500
    const val MAX_PNG_BYTES = 80 * 1024
    const val MAX_BASE64_CHARS = 109232

    fun normalizeIsoDate(raw: String): String {
        val clean = raw.trim()
        return if (LeaveSubDateUtils.isValidIsoDate(clean)) clean else LeaveSubDateUtils.todayIso()
    }

    fun cropAndRotateBitmap(
        source: Bitmap,
        cropRectNormalized: RectF,
        rotationDegrees: Int
    ): Bitmap {
        val w = source.width.coerceAtLeast(1)
        val h = source.height.coerceAtLeast(1)
        val left = (cropRectNormalized.left.coerceIn(0f, 0.9f) * w).roundToInt().coerceIn(0, w - 1)
        val top = (cropRectNormalized.top.coerceIn(0f, 0.9f) * h).roundToInt().coerceIn(0, h - 1)
        val right = (cropRectNormalized.right.coerceIn(0.1f, 1f) * w).roundToInt().coerceIn(left + 1, w)
        val bottom = (cropRectNormalized.bottom.coerceIn(0.1f, 1f) * h).roundToInt().coerceIn(top + 1, h)
        val cropW = (right - left).coerceAtLeast(1)
        val cropH = (bottom - top).coerceAtLeast(1)

        val cropped = if (left == 0 && top == 0 && cropW == w && cropH == h) {
            source
        } else {
            Bitmap.createBitmap(source, left, top, cropW, cropH)
        }

        val normRot = ((rotationDegrees % 360) + 360) % 360
        if (normRot == 0) return cropped
        val matrix = Matrix().apply { postRotate(normRot.toFloat()) }
        return Bitmap.createBitmap(cropped, 0, 0, cropped.width, cropped.height, matrix, true)
    }

    /**
     * Converts white / light-paper background pixels to transparent while keeping dark ink crisp.
     * - When [keepColors] is true (e.g. blue/red/purple school seal), original ink colours are preserved.
     * - When [keepColors] is false, ink is normalized to a clean neutral dark-ink tone.
     */
    fun removeWhiteBackground(
        source: Bitmap,
        strength: Float = 0.55f,
        keepColors: Boolean = false
    ): Bitmap {
        val w = source.width.coerceAtLeast(1)
        val h = source.height.coerceAtLeast(1)
        val argbSource = if (source.config == Bitmap.Config.ARGB_8888) {
            source
        } else {
            source.copy(Bitmap.Config.ARGB_8888, false)
        }
        val pixels = IntArray(w * h)
        argbSource.getPixels(pixels, 0, w, 0, 0, w, h)

        val clampedStrength = strength.coerceIn(0.05f, 1.0f)
        // Higher strength removes darker paper shadows; lower strength removes only pure white.
        val whiteCutoff = (250f - clampedStrength * 95f).coerceIn(145f, 248f)
        val featherBand = 28f

        val outPixels = IntArray(pixels.size)
        for (i in pixels.indices) {
            val px = pixels[i]
            val srcAlpha = Color.alpha(px)
            if (srcAlpha == 0) {
                outPixels[i] = 0
                continue
            }
            val r = Color.red(px)
            val g = Color.green(px)
            val b = Color.blue(px)
            val lum = 0.299f * r + 0.587f * g + 0.114f * b
            val maxC = max(r, max(g, b))
            val minC = min(r, min(g, b))
            val chroma = (maxC - minC).toFloat()

            // For coloured stamps (keepColors = true), keep saturated ink pixels even if moderately bright
            val effectiveBrightness = if (keepColors && chroma > 32f) {
                lum - chroma * 0.55f
            } else {
                lum
            }

            if (effectiveBrightness >= whiteCutoff) {
                outPixels[i] = 0
            } else {
                val alphaFactor = if (effectiveBrightness > whiteCutoff - featherBand) {
                    ((whiteCutoff - effectiveBrightness) / featherBand).coerceIn(0f, 1f)
                } else {
                    1f
                }
                val finalAlpha = (srcAlpha * alphaFactor).roundToInt().coerceIn(0, 255)
                if (finalAlpha == 0) {
                    outPixels[i] = 0
                } else if (keepColors) {
                    outPixels[i] = Color.argb(finalAlpha, r, g, b)
                } else {
                    val gray = lum.roundToInt().coerceIn(15, 72)
                    outPixels[i] = Color.argb(finalAlpha, gray, gray, gray)
                }
            }
        }

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(outPixels, 0, w, 0, 0, w, h)
        return out
    }

    fun renderStrokesToBitmap(
        strokes: List<List<Pair<Float, Float>>>,
        isSeal: Boolean = false
    ): Bitmap {
        val w = if (isSeal) 420 else 560
        val h = if (isSeal) 420 else 220
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(15, 37, 71)
            strokeWidth = if (isSeal) 7f else 6f
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(15, 37, 71)
            style = Paint.Style.FILL
        }

        strokes.forEach { stroke ->
            if (stroke.size == 1) {
                val (nx, ny) = stroke.first()
                canvas.drawCircle(nx * w, ny * h, paint.strokeWidth / 2f, dotPaint)
            } else if (stroke.size > 1) {
                val path = Path().apply {
                    moveTo(stroke.first().first * w, stroke.first().second * h)
                    for (i in 1 until stroke.size) {
                        lineTo(stroke[i].first * w, stroke[i].second * h)
                    }
                }
                canvas.drawPath(path, paint)
            }
        }
        return bmp
    }

    fun validateEncodedPng(
        pngBytes: ByteArray,
        widthPx: Int,
        heightPx: Int,
        isSeal: Boolean
    ): SignatureProcessedImageResult {
        val maxW = if (isSeal) MAX_SEAL_WIDTH_PX else MAX_SIGNATURE_WIDTH_PX
        val maxH = if (isSeal) MAX_SEAL_HEIGHT_PX else MAX_SIGNATURE_HEIGHT_PX
        if (widthPx !in 1..maxW || heightPx !in 1..maxH) {
            return SignatureProcessedImageResult.Error(
                messageEn = "Image size ${widthPx}x${heightPx} px exceeds maximum allowed ${maxW}x${maxH} px.",
                messageHi = "छवि का आकार ${widthPx}x${heightPx} px अधिकतम सीमा ${maxW}x${maxH} px से अधिक है।"
            )
        }
        if (pngBytes.isEmpty()) {
            return SignatureProcessedImageResult.Error(
                messageEn = "Image payload is empty.",
                messageHi = "छवि डेटा खाली है।"
            )
        }
        if (pngBytes.size > MAX_PNG_BYTES) {
            val kb = String.format(Locale.US, "%.1f", pngBytes.size / 1024.0)
            return SignatureProcessedImageResult.Error(
                messageEn = "Compressed PNG is $kb KB, which exceeds the 80 KB limit. Crop closer or simplify the image.",
                messageHi = "कंप्रेस्ड PNG $kb KB है, जो 80 KB सीमा से अधिक है। कृपया छवि को थोड़ा और क्रॉप करें।"
            )
        }
        val b64 = Base64.encodeToString(pngBytes, Base64.NO_WRAP)
        if (b64.length > MAX_BASE64_CHARS) {
            return SignatureProcessedImageResult.Error(
                messageEn = "Encoded image exceeds the 80 KB storage limit.",
                messageHi = "एन्कोडेड छवि 80 KB स्टोरेज सीमा से अधिक है।"
            )
        }
        val decoded = BitmapFactory.decodeByteArray(pngBytes, 0, pngBytes.size)
            ?: Bitmap.createBitmap(widthPx.coerceAtLeast(1), heightPx.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        return SignatureProcessedImageResult.Success(
            bitmap = decoded,
            pngBytes = pngBytes,
            base64 = b64,
            widthPx = widthPx,
            heightPx = heightPx
        )
    }

    fun processAndEncodeSignaturePng(
        source: Bitmap,
        isSeal: Boolean,
        autoRemoveWhiteBg: Boolean = true,
        bgRemovalStrength: Float = 0.55f,
        keepColors: Boolean = isSeal
    ): SignatureProcessedImageResult {
        val maxW = if (isSeal) MAX_SEAL_WIDTH_PX else MAX_SIGNATURE_WIDTH_PX
        val maxH = if (isSeal) MAX_SEAL_HEIGHT_PX else MAX_SIGNATURE_HEIGHT_PX

        val initialScale = min(1f, min(maxW.toFloat() / source.width.coerceAtLeast(1), maxH.toFloat() / source.height.coerceAtLeast(1)))
        val targetW = (source.width * initialScale).roundToInt().coerceIn(1, maxW)
        val targetH = (source.height * initialScale).roundToInt().coerceIn(1, maxH)
        var working = if (targetW != source.width || targetH != source.height) {
            Bitmap.createScaledBitmap(source, targetW, targetH, true)
        } else {
            source.copy(Bitmap.Config.ARGB_8888, false)
        }

        if (autoRemoveWhiteBg) {
            working = removeWhiteBackground(working, strength = bgRemovalStrength, keepColors = keepColors)
        }

        // Encode as PNG and downscale gently if needed to stay strictly <= 80 KB
        var pngBytes = encodePngBytes(working)
        var attempts = 0
        while (pngBytes.size > MAX_PNG_BYTES && attempts < 6) {
            val nextW = (working.width * 0.82f).roundToInt().coerceAtLeast(48)
            val nextH = (working.height * 0.82f).roundToInt().coerceAtLeast(24)
            if (nextW == working.width && nextH == working.height) break
            working = Bitmap.createScaledBitmap(working, nextW, nextH, true)
            pngBytes = encodePngBytes(working)
            attempts++
        }

        if (pngBytes.size > MAX_PNG_BYTES) {
            val kb = String.format(Locale.US, "%.1f", pngBytes.size / 1024.0)
            return SignatureProcessedImageResult.Error(
                messageEn = "Image could not be compressed under 80 KB (current: $kb KB). Please crop tighter or draw directly.",
                messageHi = "छवि 80 KB से कम में कंप्रेस नहीं हो सकी (वर्तमान: $kb KB)। कृपया और क्रॉप करें या सीधे बनाएं।"
            )
        }

        val base64 = Base64.encodeToString(pngBytes, Base64.NO_WRAP)
        if (base64.length > MAX_BASE64_CHARS) {
            return SignatureProcessedImageResult.Error(
                messageEn = "Encoded PNG exceeds the 80 KB maximum size limit.",
                messageHi = "PNG छवि 80 KB अधिकतम सीमा से अधिक है।"
            )
        }

        return SignatureProcessedImageResult.Success(
            bitmap = working,
            pngBytes = pngBytes,
            base64 = base64,
            widthPx = working.width,
            heightPx = working.height
        )
    }

    private fun encodePngBytes(bitmap: Bitmap): ByteArray {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        return out.toByteArray()
    }

    /**
     * Resolves the signature/seal version effective on [documentDateIso] for a given school & slot.
     * - Append-only versioning: older replaced versions (`active = false`) remain valid for documents
     *   dated before the replacement's `effectiveFrom`.
     * - A deactivated version with no newer version is treated as inactive (`null`).
     */
    fun resolveVersionForDate(
        allVersions: List<SchoolSignatureVersion>,
        schoolId: String,
        slot: SignatureSlot,
        documentDateIso: String,
        teacherId: String = "",
        customLabel: String = ""
    ): SchoolSignatureVersion? {
        if (schoolId.isBlank()) return null
        val normDate = normalizeIsoDate(documentDateIso)
        val cleanTeacherId = teacherId.trim()
        val cleanCustomLabel = customLabel.trim()

        val slotCandidates = allVersions.filter { v ->
            v.schoolId == schoolId &&
                v.slot == slot &&
                when (slot) {
                    SignatureSlot.CLASS_TEACHER -> v.teacherId.trim() == cleanTeacherId
                    SignatureSlot.CUSTOM -> cleanCustomLabel.isBlank() || v.label.equals(cleanCustomLabel, ignoreCase = true)
                    else -> true
                }
        }
        if (slotCandidates.isEmpty()) return null

        val sortedEligible = slotCandidates
            .filter { normalizeIsoDate(it.effectiveFrom) <= normDate }
            .sortedWith(
                compareByDescending<SchoolSignatureVersion> { normalizeIsoDate(it.effectiveFrom) }
                    .thenByDescending { it.createdAtMs }
                    .thenByDescending { it.active }
            )

        val picked = sortedEligible.firstOrNull() ?: return null
        if (picked.active) return picked

        // If inactive, it is still the historical effective version ONLY when a newer version took over later.
        val hasNewerReplacement = slotCandidates.any { other ->
            other.id != picked.id && (
                normalizeIsoDate(other.effectiveFrom) > normDate ||
                    (normalizeIsoDate(other.effectiveFrom) == normalizeIsoDate(picked.effectiveFrom) &&
                        other.createdAtMs > picked.createdAtMs && other.active)
                )
        }
        return if (hasNewerReplacement) picked else null
    }

    fun resolveDocumentSignatures(
        allVersions: List<SchoolSignatureVersion>,
        config: SchoolSignaturePrintConfig,
        schoolId: String,
        documentType: SignatureDocumentType,
        documentDateIso: String,
        classTeacherId: String = "",
        classTeacherName: String = "",
        printEnabledOverride: Boolean? = null,
        isHindi: Boolean = false,
        decodeBitmaps: Boolean = true
    ): ResolvedDocumentSignatures {
        val normDate = normalizeIsoDate(documentDateIso)
        val rule = config.ruleFor(documentType)
        val effectiveEnabled = printEnabledOverride ?: rule.enabledByDefault

        val effectiveSlots = buildList {
            if (documentType == SignatureDocumentType.TRANSFER_CERTIFICATE && rule.tcIncludeClassTeacher) {
                add(SignatureSlot.CLASS_TEACHER)
            }
            addAll(rule.slots)
        }.distinct()

        if (!effectiveEnabled) {
            return ResolvedDocumentSignatures(
                documentType = documentType,
                documentDateIso = normDate,
                printEnabled = false,
                configuredSlots = effectiveSlots,
                items = emptyList(),
                tcSealPosition = rule.tcSealPosition,
                tcSealSize = rule.tcSealSize
            )
        }

        val resolvedItems = effectiveSlots.map { slot ->
            val version = when (slot) {
                SignatureSlot.CLASS_TEACHER -> {
                    val exact = if (classTeacherId.isNotBlank()) {
                        resolveVersionForDate(
                            allVersions = allVersions,
                            schoolId = schoolId,
                            slot = SignatureSlot.CLASS_TEACHER,
                            documentDateIso = normDate,
                            teacherId = classTeacherId
                        )
                    } else null
                    exact ?: resolveVersionForDate(
                        allVersions = allVersions,
                        schoolId = schoolId,
                        slot = SignatureSlot.CLASS_TEACHER,
                        documentDateIso = normDate,
                        teacherId = ""
                    )
                }
                else -> resolveVersionForDate(
                    allVersions = allVersions,
                    schoolId = schoolId,
                    slot = slot,
                    documentDateIso = normDate
                )
            }

            val defaultLabel = when {
                slot == SignatureSlot.CLASS_TEACHER && classTeacherName.isNotBlank() ->
                    com.example.domain.i18n.suiteUiFmt(
                        isHindi,
                        "{0} ({1})",
                        "{0} ({1})",
                        if (isHindi) slot.labelHi else slot.defaultPrintLabelEn,
                        classTeacherName
                    )
                isHindi -> slot.labelHi
                else -> slot.defaultPrintLabelEn
            }
            val displayLabel = version?.label?.takeIf { it.isNotBlank() } ?: defaultLabel
            val bitmap = if (decodeBitmaps && version != null) {
                SignatureBitmapCache.getOrDecode(version.id, version.imageBase64)
            } else {
                null
            }
            ResolvedSignatureSlotItem(
                slot = slot,
                displayLabel = displayLabel,
                version = version,
                bitmap = bitmap
            )
        }

        return ResolvedDocumentSignatures(
            documentType = documentType,
            documentDateIso = normDate,
            printEnabled = true,
            configuredSlots = effectiveSlots,
            items = resolvedItems,
            tcSealPosition = rule.tcSealPosition,
            tcSealSize = rule.tcSealSize
        )
    }
}
