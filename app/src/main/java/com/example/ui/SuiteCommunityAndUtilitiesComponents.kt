package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContactPhone
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.cloud.OfflinePrefsStore
import com.example.domain.SuiteCommunityChannel
import com.example.domain.i18n.suiteUiFmt
import com.example.domain.i18n.suiteUiStr
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.SectionHeader
import com.example.ui.theme.AppTheme

private data class WorkspaceQuickAction(
    val id: String,
    val label: String,
    val subtitle: String,
    val icon: ImageVector,
    val onClick: () -> Unit
)

/**
 * Clean 2x2 Home entry card replacing the former crammed 12-pill hub card.
 * Each module now opens its own spacious, full-screen destination.
 */
@Composable
fun SuiteCommunityAndUtilitiesCard(
    uiState: SchoolUiState,
    isHindi: Boolean,
    modifier: Modifier = Modifier,
    onOpenMessenger: () -> Unit = {},
    onOpenAiHelper: () -> Unit = {},
    onOpenInboxDesk: () -> Unit = {},
    onOpenPaperStudio: () -> Unit = {}
) {
    val context = LocalContext.current
    val prefs = remember(context) { OfflinePrefsStore(context) }
    val orgId = uiState.activeOrgId
    val posts = remember(context, orgId) { prefs.loadCommunityPosts(orgId) }
    val rooms = remember(context, orgId) { prefs.loadVideoRooms(orgId) }
    val activeRoomsCount = rooms.count { it.active }
    val incomingDeskCount = posts.count {
        (it.channel == SuiteCommunityChannel.PARENT_DESK || it.channel == SuiteCommunityChannel.TRANSPORT_DISPATCH) &&
            (it.authorRole.equals("Parent", ignoreCase = true) || it.authorRole.equals("Driver", ignoreCase = true))
    }

    val actions = listOf(
        WorkspaceQuickAction(
            id = "messenger",
            label = suiteUiStr(isHindi, "मैसेंजर", "Messenger"),
            subtitle = if (activeRoomsCount > 0) {
                suiteUiFmt(isHindi, "{0} लाइव कॉल", "{0} live calls", activeRoomsCount)
            } else {
                suiteUiStr(isHindi, "ग्रुप · चैनल · कॉल", "Groups · Channels · Calls")
            },
            icon = Icons.Default.Forum,
            onClick = onOpenMessenger
        ),
        WorkspaceQuickAction(
            id = "ai_helper",
            label = suiteUiStr(isHindi, "AI सहायक", "AI Helper"),
            subtitle = suiteUiStr(isHindi, "ऑन-डिवाइस सहायता", "Full-screen assistant"),
            icon = Icons.Default.AutoAwesome,
            onClick = onOpenAiHelper
        ),
        WorkspaceQuickAction(
            id = "inbox_desk",
            label = suiteUiStr(isHindi, "ऑफ़िस इनबॉक्स", "Inbox Desk"),
            subtitle = if (incomingDeskCount > 0) {
                suiteUiFmt(isHindi, "{0} नए संदेश", "{0} pending", incomingDeskCount)
            } else {
                suiteUiStr(isHindi, "अभिभावक व बस डेस्क", "Parent & bus desk")
            },
            icon = Icons.Default.ContactPhone,
            onClick = onOpenInboxDesk
        ),
        WorkspaceQuickAction(
            id = "paper_studio",
            label = suiteUiStr(isHindi, "पेपर स्टूडियो", "Paper Studio"),
            subtitle = suiteUiStr(isHindi, "A4 प्रश्न-पत्र", "A4 exam builder"),
            icon = Icons.Default.Description,
            onClick = onOpenPaperStudio
        )
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("suite_community_utilities_card"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SectionHeader(
            title = suiteUiStr(isHindi, "त्वरित संचार व AI", "Communication & AI"),
            subtitle = suiteUiStr(isHindi, "हर मॉड्यूल पूरी स्क्रीन में खुलता है", "Each module opens full-screen")
        )
        actions.chunked(2).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rowItems.forEach { item ->
                    GlassCard(
                        intensity = GlassIntensity.Subtle,
                        onClick = item.onClick,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("suite_hub_${item.id}_tile")
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = null,
                                    tint = AppTheme.colors.primaryAccent
                                )
                                Text(
                                    text = item.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = AppTheme.colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Text(
                                text = item.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = AppTheme.colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (rowItems.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}
