package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import com.example.data.cloud.CollectionQueryLimits
import com.example.ui.design.DesignTokens
import com.example.ui.design.SecondaryButton
import com.example.ui.feedback.LocalFeedbackController
import com.example.ui.theme.AppTheme

/**
 * Quiet pagination footer rendered below bounded D3-A history/log lists.
 *
 * - Displays `"सबसे नई N प्रविष्टियाँ दिखाई जा रही हैं"` / `"Showing the latest N entries"`.
 * - Renders `"और पुरानी देखें"` / `"Load older"` (`>= 48.dp` touch target via [SecondaryButton])
 *   only when older pages may exist and the 5-page session cap has not been reached.
 * - Guards offline clicks: shows the standard offline error via [LocalFeedbackController]
 *   and triggers zero Firestore `.get()` requests.
 */
@Composable
fun HistoryPaginationFooter(
    shownCount: Int,
    decision: CollectionQueryLimits.HistoryFooterDecision,
    isLoadingMore: Boolean,
    isOnline: Boolean,
    isHindi: Boolean,
    onLoadOlder: () -> Unit,
    modifier: Modifier = Modifier,
    testTagPrefix: String = "history_pagination"
) {
    if (!decision.showFooter || shownCount <= 0) return
    val feedback = LocalFeedbackController.current
    val colors = AppTheme.colors

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                horizontal = DesignTokens.Spacing.md,
                vertical = DesignTokens.Spacing.sm
            )
            .testTag("${testTagPrefix}_footer_container"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)
    ) {
        Text(
            text = p10Label(
                isHindi,
                "सबसे नई $shownCount प्रविष्टियाँ दिखाई जा रही हैं",
                "Showing the latest $shownCount entries"
            ),
            style = DesignTokens.Type.scaledTextStyle(
                MaterialTheme.typography.bodySmall,
                isHindi = isHindi
            ),
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("${testTagPrefix}_footer_text")
        )
        if (decision.showLoadOlderButton) {
            SecondaryButton(
                text = if (isLoadingMore) {
                    p10Label(isHindi, "लोड हो रहा है...", "Loading...")
                } else {
                    p10Label(isHindi, "और पुरानी देखें", "Load older")
                },
                onClick = {
                    if (!isOnline) {
                        feedback.showError(
                            p10Label(
                                isHindi,
                                "आप ऑफ़लाइन हैं — इंटरनेट जुड़ने के बाद पुराने रिकॉर्ड लोड करें।",
                                "You are offline — connect to the internet to load older entries."
                            )
                        )
                    } else {
                        onLoadOlder()
                    }
                },
                loading = isLoadingMore,
                isHindi = isHindi,
                modifier = Modifier.testTag("${testTagPrefix}_load_older_button")
            )
        }
    }
}

fun LazyListScope.historyPaginationFooterItem(
    key: String,
    shownCount: Int,
    decision: CollectionQueryLimits.HistoryFooterDecision,
    isLoadingMore: Boolean,
    isOnline: Boolean,
    isHindi: Boolean,
    onLoadOlder: () -> Unit,
    testTagPrefix: String
) {
    if (!decision.showFooter || shownCount <= 0) return
    item(key = key) {
        HistoryPaginationFooter(
            shownCount = shownCount,
            decision = decision,
            isLoadingMore = isLoadingMore,
            isOnline = isOnline,
            isHindi = isHindi,
            onLoadOlder = onLoadOlder,
            testTagPrefix = testTagPrefix
        )
    }
}
