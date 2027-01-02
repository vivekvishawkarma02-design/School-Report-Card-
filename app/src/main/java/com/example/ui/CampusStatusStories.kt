package com.example.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.MessengerCatalogRules
import com.example.domain.i18n.suiteUiFmt
import com.example.domain.i18n.suiteUiStr
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassTextField
import com.example.ui.theme.AppTheme
import com.example.util.ImageUtils
import org.json.JSONArray
import org.json.JSONObject

internal const val STORY_TTL_MS: Long = 24L * 60L * 60L * 1000L

internal data class CampusStatusStory(
    val id: String,
    val authorUid: String,
    val authorName: String,
    val authorPhotoBase64: String = "",
    val caption: String,
    val createdAtMs: Long,
    val viewsCount: Int = 0,
    val bgTone: String = "accent"
)

internal val CAMPUS_STORY_TONES: List<String> = listOf("accent", "blue", "green", "amber")

internal fun filterActiveCampusStories(
    stories: List<CampusStatusStory>,
    nowMs: Long
): List<CampusStatusStory> = stories
    .filter { it.caption.isNotBlank() && it.createdAtMs > 0L && (nowMs - it.createdAtMs) in 0L..STORY_TTL_MS }
    .sortedByDescending { it.createdAtMs }

internal fun encodeCampusStoriesJson(stories: List<CampusStatusStory>): String {
    val arr = JSONArray()
    stories.take(30).forEach { s ->
        arr.put(
            JSONObject().apply {
                put("id", s.id)
                put("authorUid", s.authorUid)
                put("authorName", s.authorName.take(60))
                put("authorPhotoBase64", s.authorPhotoBase64)
                put("caption", s.caption.take(240))
                put("createdAtMs", s.createdAtMs)
                put("viewsCount", s.viewsCount.coerceAtLeast(0))
                put("bgTone", s.bgTone.ifBlank { "accent" })
            }
        )
    }
    return arr.toString()
}

internal fun decodeCampusStoriesJson(raw: String?): List<CampusStatusStory> {
    if (raw.isNullOrBlank()) return emptyList()
    return runCatching {
        val arr = JSONArray(raw)
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val caption = o.optString("caption").trim()
                if (caption.isBlank()) continue
                add(
                    CampusStatusStory(
                        id = o.optString("id"),
                        authorUid = o.optString("authorUid"),
                        authorName = o.optString("authorName", "Member"),
                        authorPhotoBase64 = o.optString("authorPhotoBase64", ""),
                        caption = caption,
                        createdAtMs = o.optLong("createdAtMs", 0L),
                        viewsCount = o.optInt("viewsCount", 0),
                        bgTone = o.optString("bgTone", "accent").ifBlank { "accent" }
                    )
                )
            }
        }
    }.getOrDefault(emptyList())
}

@Composable
internal fun CampusStoriesStrip(
    stories: List<CampusStatusStory>,
    actorName: String,
    actorPhotoBitmap: Bitmap?,
    isHindi: Boolean,
    onAddStoryClick: () -> Unit,
    onStoryClick: (CampusStatusStory) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    Column(
        modifier = modifier.fillMaxWidth().testTag("campus_stories_strip"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = suiteUiStr(isHindi, "कैंपस स्टेटस (24 घंटे)", "Campus Status (24h)"),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = colors.textSecondary
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(vertical = 4.dp)
        ) {
            item(key = "add_story") {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.width(64.dp).clickable(onClick = onAddStoryClick).testTag("add_campus_story_btn")
                ) {
                    Box(contentAlignment = Alignment.BottomEnd) {
                        if (actorPhotoBitmap != null) {
                            Image(
                                bitmap = actorPhotoBitmap.asImageBitmap(),
                                contentDescription = suiteUiStr(isHindi, "स्टेटस जोड़ें", "Add status"),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(52.dp).clip(CircleShape)
                            )
                        } else {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .background(colors.primaryAccent.copy(alpha = 0.16f))
                            ) {
                                Text(
                                    text = MessengerCatalogRules.monogramFor(actorName),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.primaryAccent
                                )
                            }
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(colors.primaryAccent)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    Text(
                        text = suiteUiStr(isHindi, "मेरा स्टेटस", "My Status"),
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
            items(stories, key = { it.id }) { story ->
                val bmp = remember(story.authorPhotoBase64) {
                    if (story.authorPhotoBase64.isNotBlank()) ImageUtils.decodeBase64ToBitmap(story.authorPhotoBase64, maxDimPx = 128) else null
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.width(64.dp).clickable { onStoryClick(story) }
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .border(2.dp, colors.primaryAccent, CircleShape)
                            .padding(2.dp)
                    ) {
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = story.authorName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(48.dp).clip(CircleShape)
                            )
                        } else {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(colors.solidSubtleSurface)
                            ) {
                                Text(
                                    text = MessengerCatalogRules.monogramFor(story.authorName),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.primaryAccent
                                )
                            }
                        }
                    }
                    Text(
                        text = story.authorName.substringBefore(" "),
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AddCampusStoryDialog(
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onPublish: (String, String) -> Unit
) {
    var caption by remember { mutableStateOf("") }
    var selectedTone by remember { mutableStateOf("accent") }
    GlassDialog(
        onDismissRequest = onDismiss,
        title = suiteUiStr(isHindi, "नया कैंपस स्टेटस (24 घंटे)", "New Campus Status (24h)"),
        confirmLabel = suiteUiStr(isHindi, "पोस्ट करें", "Post"),
        confirmEnabled = caption.trim().length >= 2,
        onConfirm = { onPublish(caption.trim(), selectedTone) },
        dismissLabel = suiteUiStr(isHindi, "रद्द करें", "Cancel"),
        onDismiss = onDismiss
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassTextField(
                value = caption,
                onValueChange = { caption = it.take(240) },
                label = suiteUiStr(isHindi, "आज का अपडेट या सूचना लिखें…", "Share today's update or notice…"),
                singleLine = false,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = suiteUiStr(isHindi, "स्टेटस शैली", "Story style"),
                style = MaterialTheme.typography.labelMedium,
                color = AppTheme.colors.textSecondary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                CAMPUS_STORY_TONES.forEach { tone ->
                    val label = when (tone) {
                        "blue" -> suiteUiStr(isHindi, "नीला", "Blue")
                        "green" -> suiteUiStr(isHindi, "हरा", "Green")
                        "amber" -> suiteUiStr(isHindi, "अंबर", "Amber")
                        else -> suiteUiStr(isHindi, "थीम", "Theme")
                    }
                    GlassChip(label = label, selected = selectedTone == tone, onClick = { selectedTone = tone })
                }
            }
        }
    }
}

@Composable
internal fun ViewCampusStoryDialog(
    story: CampusStatusStory,
    canDelete: Boolean,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = AppTheme.colors
    GlassDialog(
        onDismissRequest = onDismiss,
        title = story.authorName,
        confirmLabel = suiteUiStr(isHindi, "बंद करें", "Close"),
        onConfirm = onDismiss,
        dismissLabel = if (canDelete) suiteUiStr(isHindi, "हटाएँ", "Delete") else null,
        onDismiss = if (canDelete) onDelete else onDismiss
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val toneColor = when (story.bgTone) {
                "blue" -> MaterialTheme.colorScheme.secondary
                "green" -> colors.positiveAmount
                "amber" -> MaterialTheme.colorScheme.tertiary
                else -> colors.primaryAccent
            }
            Surface(
                color = toneColor.copy(alpha = 0.16f),
                shape = RoundedCornerShape(AppTheme.radii.md),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = story.caption,
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.textPrimary,
                    modifier = Modifier.padding(14.dp)
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Visibility,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = suiteUiFmt(isHindi, "{0} बार देखा गया · {1}", "{0} views · {1}", story.viewsCount, formatShortTime(story.createdAtMs)),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
            }
            if (canDelete) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = suiteUiStr(isHindi, "यह स्टेटस 24 घंटे बाद स्वतः हट जाएगा।", "This status expires automatically after 24 hours."),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }
            }
        }
    }
}
