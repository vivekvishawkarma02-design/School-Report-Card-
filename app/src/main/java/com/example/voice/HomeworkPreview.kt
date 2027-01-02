package com.example.voice

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.BuildConfig

internal object HomeworkPreview {
    val title = VoicePhrase("Online homework helper|ऑनलाइन होमवर्क सहायक|ऑनलाइन गृहपाठ मदत|ઑનલાઇન ગૃહકાર્ય સહાયક|অনলাইন বাড়ির কাজের সহায়ক|ஆன்லைன் வீட்டுப்பாட உதவி|ఆన్‌లైన్ హోంవర్క్ సహాయం|ಆನ್‌ಲೈನ್ ಮನೆಕೆಲಸ ಸಹಾಯ|ഓൺലൈൻ ഗൃഹപാഠ സഹായി|ਆਨਲਾਈਨ ਹੋਮਵਰਕ ਸਹਾਇਕ|ଅନଲାଇନ ଗୃହକାର୍ଯ୍ୟ ସହାୟକ|অনলাইন গৃহকাৰ্য সহায়ক|آن لائن ہوم ورک مددگار")
    val soon = VoicePhrase("Coming soon|जल्द आ रहा है|लवकरच येत आहे|ટૂંક સમયમાં આવશે|শীঘ্রই আসছে|விரைவில் வருகிறது|త్వరలో వస్తోంది|ಶೀಘ್ರದಲ್ಲೇ ಬರಲಿದೆ|ഉടൻ വരുന്നു|ਜਲਦੀ ਆ ਰਿਹਾ ਹੈ|ଶୀଘ୍ର ଆସୁଛି|সোনকালেই আহি আছে|جلد آ رہا ہے")
}

// An informational surface only. This feature has no client, key, input field or action.
@Composable
internal fun HomeworkPreviewCard(hi: Boolean) {
    if (!BuildConfig.OFFLINE_ASSISTANT) return
    val language = voiceCode(hi)
    Surface(
        modifier = Modifier.fillMaxWidth().testTag("homework_coming_soon").semantics(mergeDescendants = true) {},
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(HomeworkPreview.title(language), style = MaterialTheme.typography.titleSmall)
            Text(HomeworkPreview.soon(language), style = MaterialTheme.typography.bodyMedium)
        }
    }
}
