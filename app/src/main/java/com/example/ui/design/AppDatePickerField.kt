package com.example.ui.design

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import com.example.domain.i18n.suiteUiStr

private val HINDI_FULL_MONTHS = arrayOf(
    "जनवरी",
    "फ़रवरी",
    "मार्च",
    "अप्रैल",
    "मई",
    "जून",
    "जुलाई",
    "अगस्त",
    "सितंबर",
    "अक्टूबर",
    "नवंबर",
    "दिसंबर"
)

private val ENGLISH_SHORT_MONTHS = arrayOf(
    "Jan",
    "Feb",
    "Mar",
    "Apr",
    "May",
    "Jun",
    "Jul",
    "Aug",
    "Sep",
    "Oct",
    "Nov",
    "Dec"
)

/**
 * Formats an ISO date (`yyyy-MM-dd`) into a localized human-readable date string in the
 * selected language ONLY (e.g. `"15 दिसंबर 2026"` in Hindi or `"15 Dec 2026"` in English).
 * Stored value remains canonical `yyyy-MM-dd` ISO format.
 */
fun formatIsoDateForFormDisplay(isoDate: String, isHindi: Boolean): String {
    val trimmed = isoDate.trim()
    if (trimmed.isBlank()) return ""
    val parts = parseIsoYearMonthDay(trimmed) ?: return trimmed
    val (year, monthIndex0, day) = parts
    val monthLabel = if (isHindi) HINDI_FULL_MONTHS[monthIndex0] else ENGLISH_SHORT_MONTHS[monthIndex0]
    return "$day $monthLabel $year"
}

/**
 * Parses `yyyy-MM-dd` (or legacy `dd/MM/yyyy` / `dd-MM-yyyy`) into Triple(year, monthIndex0, day).
 */
internal fun parseIsoYearMonthDay(raw: String): Triple<Int, Int, Int>? {
    val clean = raw.trim()
    val isoMatch = Regex("^(\\d{4})-(\\d{1,2})-(\\d{1,2})$").matchEntire(clean)
    if (isoMatch != null) {
        val y = isoMatch.groupValues[1].toIntOrNull() ?: return null
        val m = isoMatch.groupValues[2].toIntOrNull() ?: return null
        val d = isoMatch.groupValues[3].toIntOrNull() ?: return null
        if (m in 1..12 && d in 1..31) return Triple(y, m - 1, d)
        return null
    }
    val dmyMatch = Regex("^(\\d{1,2})[/-](\\d{1,2})[/-](\\d{4})$").matchEntire(clean)
    if (dmyMatch != null) {
        val d = dmyMatch.groupValues[1].toIntOrNull() ?: return null
        val m = dmyMatch.groupValues[2].toIntOrNull() ?: return null
        val y = dmyMatch.groupValues[3].toIntOrNull() ?: return null
        if (m in 1..12 && d in 1..31) return Triple(y, m - 1, d)
    }
    return null
}

private fun isoDateToUtcMidnightMillis(isoDate: String): Long? {
    val (y, m0, d) = parseIsoYearMonthDay(isoDate) ?: return null
    val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        clear()
        set(Calendar.YEAR, y)
        set(Calendar.MONTH, m0)
        set(Calendar.DAY_OF_MONTH, d)
    }
    return cal.timeInMillis
}

private fun utcMillisToIsoDate(utcMillis: Long): String {
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }
    return sdf.format(Date(utcMillis))
}

/**
 * Localized date picker form field that renders human-readable dates in the selected language
 * (`"15 दिसंबर 2026"` / `"15 Dec 2026"`) and opens a Material 3 [DatePickerDialog] on tap while
 * preserving the canonical `yyyy-MM-dd` ISO value in state and persistence.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppDatePickerField(
    isoDateValue: String,
    onIsoDateSelected: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    isHindi: Boolean = false,
    required: Boolean = false,
    allowClear: Boolean = !required,
    enabled: Boolean = true,
    errorText: String? = null,
    supportingText: String? = null,
    placeholder: String? = null,
    fieldTestTag: String? = null
) {
    var showPicker by remember { mutableStateOf(false) }
    val displayLabel = if (required) "$label *" else label
    val formatted = remember(isoDateValue, isHindi) {
        formatIsoDateForFormDisplay(isoDateValue, isHindi)
    }
    val hasError = !errorText.isNullOrBlank()
    val borderColor = when {
        hasError -> MaterialTheme.colorScheme.error
        !enabled -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        else -> MaterialTheme.colorScheme.outline
    }
    val resolvedPlaceholder = placeholder ?: suiteUiStr(isHindi, "तारीख चुनें", "Select date")

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)
    ) {
        Text(
            text = displayLabel,
            style = DesignTokens.Type.scaledTextStyle(
                MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                isHindi = isHindi
            ),
            color = if (hasError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        val fieldShape = RoundedCornerShape(DesignTokens.Radius.button)
        Surface(
            shape = fieldShape,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(if (hasError) 1.5.dp else 1.dp, borderColor),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .clip(fieldShape)
                .clickable(
                    enabled = enabled,
                    role = Role.Button,
                    onClickLabel = suiteUiStr(isHindi, "तारीख चुनें", "Choose date")
                ) { showPicker = true }
                .then(if (fieldTestTag != null) Modifier.testTag(fieldTestTag) else Modifier)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = DesignTokens.Spacing.md, vertical = DesignTokens.Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)
            ) {
                Icon(
                    imageVector = Icons.Default.CalendarMonth,
                    contentDescription = null,
                    tint = if (hasError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = formatted.ifBlank { resolvedPlaceholder },
                    style = DesignTokens.Type.scaledTextStyle(
                        MaterialTheme.typography.bodyLarge,
                        isHindi = isHindi
                    ),
                    color = if (formatted.isNotBlank()) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (allowClear && enabled && isoDateValue.isNotBlank()) {
                    IconButton(
                        onClick = { onIsoDateSelected("") },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = suiteUiStr(isHindi, "तारीख साफ़ करें", "Clear date"),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        val helper = errorText?.takeIf { it.isNotBlank() } ?: supportingText?.takeIf { it.isNotBlank() }
        if (helper != null) {
            Text(
                text = helper,
                style = DesignTokens.Type.scaledTextStyle(
                    MaterialTheme.typography.bodySmall,
                    isHindi = isHindi
                ),
                color = if (hasError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    if (showPicker) {
        val initialUtcMillis = remember(isoDateValue) {
            isoDateToUtcMidnightMillis(isoDateValue)
        }
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialUtcMillis)
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            onIsoDateSelected(utcMillisToIsoDate(millis))
                        }
                        showPicker = false
                    },
                    modifier = Modifier.testTag("app_date_picker_confirm")
                ) {
                    Text(suiteUiStr(isHindi, "चुनें", "Select"))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showPicker = false },
                    modifier = Modifier.testTag("app_date_picker_cancel")
                ) {
                    Text(suiteUiStr(isHindi, "रद्द करें", "Cancel"))
                }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}
