package maro.minimal.ui

import android.speech.tts.TextToSpeech
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import maro.minimal.R
import maro.minimal.ui.theme.LocalMinimalColors
import maro.minimal.ui.theme.T
import java.util.Locale

/**
 * Reader mode, with the page read aloud by the system's own text-to-speech engine.
 *
 * The text is the page's own, in our type, at a size meant for reading rather than for
 * fitting a phone screen. Speak reads it in the app's language.
 */
@Composable
fun ReaderScreen(
    title: String,
    text: String,
    onDone: () -> Unit,
) {
    val colors = LocalMinimalColors.current
    val context = LocalContext.current
    var speaking by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }
    var engine by remember { mutableStateOf<TextToSpeech?>(null) }

    DisposableEffect(Unit) {
        val tts = TextToSpeech(context) { status ->
            ready = status == TextToSpeech.SUCCESS
        }
        engine = tts
        onDispose {
            runCatching { tts.stop() }
            runCatching { tts.shutdown() }
        }
    }

    Column(Modifier.fillMaxSize().background(colors.page)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 14.dp, top = 20.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.reader),
                style = T.meta,
                color = colors.textMuted,
            )
            Spacer(Modifier.weight(1f))
            if (ready && text.isNotBlank()) {
                Text(
                    text = stringResource(if (speaking) R.string.stop_reading else R.string.read_aloud),
                    style = T.action,
                    color = colors.clay,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable {
                            val tts = engine ?: return@clickable
                            if (speaking) {
                                tts.stop()
                                speaking = false
                            } else {
                                val locale = if (Locale.getDefault().language == "ar") {
                                    Locale.forLanguageTag("ar")
                                } else {
                                    Locale.getDefault()
                                }
                                runCatching { tts.language = locale }
                                tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "minimal-reader")
                                speaking = true
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                )
            }
            Text(
                text = stringResource(R.string.done),
                style = T.action,
                color = colors.textMuted,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable { onDone() }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            )
        }

        if (text.isBlank()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.reader_empty), style = T.meta, color = colors.textMuted)
            }
        } else {
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 26.dp),
            ) {
                Text(title, style = T.header, color = colors.text)
                Spacer(Modifier.height(14.dp))
                Text(
                    text = text,
                    style = T.body.copy(fontSize = 18.sp, lineHeight = 30.sp),
                    color = colors.text,
                )
                Spacer(Modifier.height(40.dp))
            }
        }
    }
}
