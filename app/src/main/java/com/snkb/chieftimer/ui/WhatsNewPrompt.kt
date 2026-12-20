package com.snkb.chieftimer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.snkb.chieftimer.R
import com.snkb.chieftimer.core.MdBlock
import com.snkb.chieftimer.core.MdSpan
import com.snkb.chieftimer.core.MiniMarkdown
import com.snkb.chieftimer.ui.theme.LocalChiefPalette
import com.snkb.chieftimer.ui.theme.TavernGold
import com.snkb.chieftimer.ui.theme.TavernGoldLight
import com.snkb.chieftimer.update.WhatsNew
import kotlinx.coroutines.delay

/**
 * After an update, once: shows the release notes of the new version in a bottom sheet.
 */
@Composable
fun WhatsNewPrompt(blocked: Boolean, test: Boolean = false, onTestDone: () -> Unit = {}) {
    val context = LocalContext.current
    var notes by remember { mutableStateOf<WhatsNew.Notes?>(null) }
    LaunchedEffect(blocked, test) {
        if (test) {
            notes = WhatsNew.fetch(context) ?: WhatsNew.Notes("v0", "0", "", SAMPLE_NOTES)
            return@LaunchedEffect
        }
        if (blocked || notes != null || !WhatsNew.due(context)) return@LaunchedEffect
        delay(3_000)
        val fetched = WhatsNew.fetch(context) ?: return@LaunchedEffect
        WhatsNew.markSeen(context)
        if (fetched.body.isNotBlank()) notes = fetched
    }
    notes?.let { n ->
        WhatsNewSheet(n) {
            notes = null
            if (test) onTestDone()
        }
    }
}

private const val SAMPLE_NOTES = "## Sample\n\n- Preview only (release notes could not be fetched).\n- **Bold**, *italic*, `code` and [links](https://github.com/Snk-B/Chief-Timer) work."

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WhatsNewSheet(notes: WhatsNew.Notes, onDismiss: () -> Unit) {
    val pal = LocalChiefPalette.current
    val notesHeight = (LocalConfiguration.current.screenHeightDp * 0.42f).dp
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false),
        containerColor = pal.cardBot,
        contentColor = Color.White,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ClashOutlinedText(
                text = stringResource(R.string.whats_new_title),
                fontSize = 19.sp,
                color = TavernGoldLight,
                strokeWidth = 4.5f,
            )
            if (notes.version.isNotBlank()) {
                Text(
                    text = listOfNotNull("v${notes.version}", notes.date.takeIf { it.isNotBlank() }).joinToString(" · "),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = notesHeight)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                MarkdownNotesView(notes.body)
            }
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = TavernGold, contentColor = Color(0xFF2B1703)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.whats_new_got_it), fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
internal fun MarkdownNotesView(body: String, modifier: Modifier = Modifier) {
    val blocks = remember(body) { runCatching { MiniMarkdown.parse(body) }.getOrDefault(emptyList()) }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (block in blocks) {
            when (block) {
                MdBlock.Rule -> HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = Color.White.copy(alpha = 0.16f))
                is MdBlock.Heading -> Text(
                    text = renderSpans(block.spans),
                    style = when (block.level) {
                        1 -> MaterialTheme.typography.titleMedium
                        2 -> MaterialTheme.typography.titleSmall
                        else -> MaterialTheme.typography.labelLarge
                    }.copy(fontWeight = FontWeight.Bold),
                    color = TavernGoldLight,
                    modifier = Modifier.padding(top = 4.dp),
                )
                is MdBlock.Bullet -> Row(
                    modifier = Modifier.padding(start = (block.depth * 12).dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("•", style = MaterialTheme.typography.bodySmall, color = TavernGold)
                    Text(renderSpans(block.spans), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                }
                is MdBlock.Numbered -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${block.number}.", style = MaterialTheme.typography.bodySmall, color = TavernGold)
                    Text(renderSpans(block.spans), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                }
                is MdBlock.Paragraph -> Text(
                    text = renderSpans(block.spans),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun renderSpans(spans: List<MdSpan>): AnnotatedString {
    val linkColor = TavernGoldLight
    return buildAnnotatedString {
        for (s in spans) {
            val style = SpanStyle(
                fontWeight = if (s.bold) FontWeight.Bold else null,
                fontStyle = if (s.italic) FontStyle.Italic else null,
                fontFamily = if (s.code) FontFamily.Monospace else null,
                background = if (s.code) Color.White.copy(alpha = 0.10f) else Color.Unspecified,
            )
            if (s.link != null) {
                withLink(
                    LinkAnnotation.Url(
                        s.link,
                        TextLinkStyles(style = style.copy(color = linkColor, textDecoration = TextDecoration.Underline)),
                    ),
                ) { append(s.text) }
            } else {
                withStyle(style) { append(s.text) }
            }
        }
    }
}
