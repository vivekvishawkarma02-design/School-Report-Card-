package com.example.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.cloud.OfflinePrefsStore
import com.example.domain.TeacherOfflineQuizEngine
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone
import com.example.ui.theme.AppTheme

@Composable
fun OfflineTeacherQuizPauseCard(
    isOffline: Boolean,
    isHindi: Boolean,
    onPlayQuizClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val offlinePrefs = remember(context) { OfflinePrefsStore(context) }
    val bestScore = remember(context) { offlinePrefs.getTeacherQuizBestScore() }
    val colors = AppTheme.colors

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("offline_teacher_quiz_card"),
        intensity = GlassIntensity.Subtle
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (isOffline) Icons.Default.CloudOff else Icons.Default.Psychology,
                    contentDescription = null,
                    tint = colors.primaryAccent
                )
                Text(
                    text = if (isOffline) {
                        if (isHindi) "इंटरनेट बंद — क्लाउड सिंक रुका (टीचर क्विज़ खेलें)" else "Offline Mode — Firebase Paused · Teacher Quiz"
                    } else {
                        if (isHindi) "टीचर शिक्षाशास्त्र व गणित क्विज़" else "Teacher Pedagogy & Quick Numeracy Quiz"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.primaryAccent
                )
            }
            Text(
                text = if (isHindi) {
                    "बिना इंटरनेट NEP 2020 और शिक्षण प्रश्नोत्तरी खेलें। सर्वश्रेष्ठ स्कोर: $bestScore / ${TeacherOfflineQuizEngine.questionBank.size}"
                } else {
                    "Zero-network NEP 2020, classroom pedagogy & coaching challenge. Best score: $bestScore / ${TeacherOfflineQuizEngine.questionBank.size}"
                },
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
            GlassButton(
                text = if (isHindi) "टीचर क्विज़ शुरू करें" else "Play Teacher Quiz",
                onClick = onPlayQuizClick,
                variant = GlassButtonVariant.Secondary,
                leadingIcon = Icons.Default.Psychology,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("open_teacher_quiz_button")
            )
        }
    }
}

@Composable
fun TeacherOfflineQuizDialog(
    isHindi: Boolean,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val offlinePrefs = remember(context) { OfflinePrefsStore(context) }
    val questions = TeacherOfflineQuizEngine.questionBank
    var currentIndex by remember { mutableIntStateOf(0) }
    val selectedAnswers = remember { mutableStateMapOf<String, Int>() }
    var submitted by remember { mutableStateOf(false) }

    val q = questions[currentIndex]
    val chosenIdx = selectedAnswers[q.id]

    GlassDialog(
        onDismissRequest = onDismiss,
        title = if (isHindi) "टीचर ऑफ़लाइन क्विज़" else "Teacher Pedagogy & Batch Quiz",
        confirmLabel = if (submitted) {
            if (isHindi) "बंद करें" else "Close"
        } else if (currentIndex == questions.lastIndex) {
            if (isHindi) "स्कोर देखें" else "Finish & Score"
        } else {
            if (isHindi) "अगला प्रश्न" else "Next Question"
        },
        onConfirm = {
            if (submitted) {
                onDismiss()
            } else if (currentIndex == questions.lastIndex) {
                submitted = true
                val (correct, _) = TeacherOfflineQuizEngine.evaluateScore(selectedAnswers)
                offlinePrefs.saveTeacherQuizBestScore(correct)
            } else {
                currentIndex++
            }
        },
        dismissLabel = if (submitted) null else (if (isHindi) "बाहर निकलें" else "Exit"),
        onDismiss = onDismiss,
        confirmTestTag = "teacher_quiz_confirm_btn"
    ) {
        if (submitted) {
            val (correct, total) = TeacherOfflineQuizEngine.evaluateScore(selectedAnswers)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                StatusMessageBox(
                    tone = if (correct >= total / 2) StatusMessageTone.SUCCESS else StatusMessageTone.INFO,
                    message = if (isHindi) {
                        "आपका स्कोर: $correct / $total — स्थानीय रूप से सहेजा गया!"
                    } else {
                        "Final Score: $correct / $total — saved offline on device!"
                    }
                )
                questions.forEach { item ->
                    val ans = selectedAnswers[item.id]
                    val ok = ans == item.correctIndex
                    Text(
                        text = "${if (ok) "✓" else "✗"} ${item.category}: ${item.explanation}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (ok) AppTheme.colors.positiveAmount else MaterialTheme.colorScheme.error
                    )
                }
                GlassButton(
                    text = if (isHindi) "पुनः खेलें" else "Play Again",
                    onClick = {
                        selectedAnswers.clear()
                        currentIndex = 0
                        submitted = false
                    },
                    variant = GlassButtonVariant.Secondary,
                    leadingIcon = Icons.Default.Refresh,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "${currentIndex + 1} / ${questions.size} · ${q.category}",
                    style = MaterialTheme.typography.labelMedium,
                    color = AppTheme.colors.primaryAccent,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = q.prompt,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold
                )
                q.options.forEachIndexed { idx, opt ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { selectedAnswers[q.id] = idx }
                            .padding(vertical = 2.dp)
                            .testTag("quiz_option_$idx"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = chosenIdx == idx,
                            onClick = { selectedAnswers[q.id] = idx }
                        )
                        Text(text = opt, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (chosenIdx != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = AppTheme.colors.positiveAmount
                        )
                        Text(
                            text = q.explanation,
                            style = MaterialTheme.typography.labelSmall,
                            color = AppTheme.colors.textSecondary
                        )
                    }
                }
            }
        }
    }
}
