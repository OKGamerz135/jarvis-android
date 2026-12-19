package dev.jarvis.assistant.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import dev.jarvis.assistant.ui.orb.OrbChoreography
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.jarvis.assistant.ui.theme.JarvisTokens

/**
 * Renders assistant text. Parsed again only when [text] changes, so streaming stays smooth.
 *
 * With [reveal] the whole reply is laid out at once (so the bubble never changes size) but only the first `reveal.chars`
 * characters are drawn; the rest is transparent. The position of the next letter is reported to [reveal] so the orb can sit there.
 */
@Composable
fun MarkdownText(text: String, streaming: Boolean, modifier: Modifier = Modifier, reveal: ReplyReveal? = null) {
    val blocks = remember(text, streaming) { Markdown.parse(text, streaming) }
    // Code sits on the darkest (Dark) or lightest (Light) container with a 1 dp border, so it stands out inside a bubble.
    val codeBackground = MaterialTheme.colorScheme.surfaceContainerLowest
    val codeBorder = MaterialTheme.colorScheme.outlineVariant
    val lengths = remember(blocks) { blocks.map { OrbChoreography.blockLength(it) } }
    val starts = remember(lengths) { lengths.runningFold(0) { acc, n -> acc + n }.dropLast(1) }
    val revealed = reveal?.chars ?: Int.MAX_VALUE
    // Layout results and positions are plain maps: writing them must not cause a recomposition on every frame. The tick makes
    // the caret be worked out again when a layout or position arrives for the first time or moves.
    val layouts = remember { HashMap<Int, TextLayoutResult>() }
    val origins = remember { HashMap<Int, Offset>() }
    var tick by remember { mutableIntStateOf(0) }
    if (reveal != null) {
        val ready = tick // read so a new layout or position recomputes the caret
        val i = OrbChoreography.caretBlock(lengths, revealed)
        val layout = layouts[i]
        val origin = origins[i]
        val caret = if (layout != null && origin != null && ready >= 0) {
            val n = OrbChoreography.visibleIn(starts[i], lengths[i], revealed).coerceAtMost(layout.layoutInput.text.length)
            val r = layout.getCursorRect(n)
            Offset(origin.x + r.left, origin.y + r.center.y)
        } else null
        SideEffect { reveal.caret = caret }
    }
    fun tracked(i: Int): Modifier = if (reveal == null) Modifier else Modifier.onGloballyPositioned {
        val p = it.positionInRoot()
        if (origins.put(i, p) != p) tick++
    }
    fun laidOut(i: Int): (TextLayoutResult) -> Unit = { r -> if (reveal != null) { val old = layouts.put(i, r); if (old == null || old.size != r.size) tick++ } }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((i, block) in blocks.withIndex()) {
            val visible = OrbChoreography.visibleIn(starts[i], lengths[i], revealed)
            when (block) {
                is Block.Paragraph ->
                    Text(
                        styled(block.spans, codeBackground).revealed(visible),
                        style = MaterialTheme.typography.bodyLarge,
                        onTextLayout = laidOut(i),
                        modifier = tracked(i),
                    )
                is Block.Heading -> Text(
                    styled(block.spans, codeBackground).revealed(visible),
                    style = when (block.level) {
                        1 -> MaterialTheme.typography.titleLarge
                        2 -> MaterialTheme.typography.titleMedium
                        else -> MaterialTheme.typography.titleSmall
                    },
                    fontWeight = FontWeight.Bold,
                    onTextLayout = laidOut(i),
                    modifier = Modifier.padding(top = 4.dp).then(tracked(i)),
                )
                is Block.Bullet -> ListRow("\u2022", block.indent, styled(block.spans, codeBackground).revealed(visible), visible > 0, laidOut(i), tracked(i))
                is Block.Numbered -> ListRow(block.number + ".", block.indent, styled(block.spans, codeBackground).revealed(visible), visible > 0, laidOut(i), tracked(i))
                is Block.CodeBlock -> Text(
                    block.text,
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace, fontSize = (MaterialTheme.typography.bodyMedium.fontSize.value * 13f / 14f).sp),
                    softWrap = false,
                    onTextLayout = laidOut(i),
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (visible > 0) 1f else 0f) // a code block appears whole when the reveal reaches it
                        .background(codeBackground, JarvisTokens.current.shapes.small)
                        .border(1.dp, codeBorder, JarvisTokens.current.shapes.small)
                        .horizontalScroll(rememberScrollState())
                        .padding(12.dp)
                        .then(tracked(i)),
                )
            }
        }
    }
}

@Composable
private fun ListRow(marker: String, indent: Int, content: AnnotatedString, markerShown: Boolean, onLayout: (TextLayoutResult) -> Unit, contentModifier: Modifier) {
    Row(Modifier.padding(start = (indent * 16).dp)) {
        Text(marker, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.widthIn(min = 20.dp).alpha(if (markerShown) 1f else 0f))
        Text(content, style = MaterialTheme.typography.bodyLarge, onTextLayout = onLayout, modifier = Modifier.weight(1f).then(contentModifier))
    }
}

private val HIDDEN = SpanStyle(color = Color.Transparent, background = Color.Transparent)

/** The same text with everything after the first [visible] characters transparent, so the layout does not change. */
private fun AnnotatedString.revealed(visible: Int): AnnotatedString =
    if (visible >= length) this else buildAnnotatedString {
        append(this@revealed)
        addStyle(HIDDEN, visible.coerceAtLeast(0), length)
    }

private fun styled(spans: List<Span>, codeBackground: androidx.compose.ui.graphics.Color): AnnotatedString = buildAnnotatedString {
    for (s in spans) {
        val style = SpanStyle(
            fontWeight = if (s.bold) FontWeight.Bold else null,
            fontStyle = if (s.italic) FontStyle.Italic else null,
            fontFamily = if (s.code) FontFamily.Monospace else null,
            background = if (s.code) codeBackground else androidx.compose.ui.graphics.Color.Unspecified,
        )
        withStyle(style) { append(s.text) }
    }
}
