package com.finnuen.lemonary.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text as MaterialText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.finnuen.lemonary.ui.theme.InkCard
import com.finnuen.lemonary.ui.theme.Lavender
import com.finnuen.lemonary.ui.theme.TextMain
import com.finnuen.lemonary.ui.theme.TextMuted

/**
 * A release note, rendered from the Markdown GitHub stores.
 *
 * The notes use a small subset: a bold headline per bullet with the explanation
 * under it, `code`, *italics* and links. Blocks are separated rather than
 * joining every line, so the headline and its explanation keep the shape the
 * release writes them in.
 */
internal sealed interface MarkdownBlock {
  data class Heading(val text: String) : MarkdownBlock
  data class Bullet(val headline: String, val body: String? = null) : MarkdownBlock
  data class Paragraph(val text: String) : MarkdownBlock
}

/** Splits the note into headings, bullets and paragraphs; a JVM test's entry. */
internal fun markdownBlocks(markdown: String): List<MarkdownBlock> {
  val blocks = ArrayList<MarkdownBlock>()
  val paragraph = StringBuilder()

  fun flush() {
    if (paragraph.isNotEmpty()) {
      blocks += MarkdownBlock.Paragraph(paragraph.toString())
      paragraph.clear()
    }
  }

  for (raw in markdown.lines()) {
    val line = raw.trimEnd()
    when {
      line.isBlank() -> flush()

      line.startsWith("#") -> {
        flush()
        blocks += MarkdownBlock.Heading(line.trimStart('#').trim())
      }

      line.startsWith("- ") || line.startsWith("* ") -> {
        flush()
        blocks += MarkdownBlock.Bullet(line.substring(2).trim())
      }

      line.startsWith("> ") -> {
        flush()
        blocks += MarkdownBlock.Paragraph(line.substring(2).trim())
      }

      raw.startsWith("  ") && blocks.lastOrNull() is MarkdownBlock.Bullet -> {
        val last = blocks.last() as MarkdownBlock.Bullet
        val body = if (last.body == null) line.trim() else "${last.body} ${line.trim()}"
        blocks[blocks.lastIndex] = last.copy(body = body)
      }

      else -> {
        if (paragraph.isNotEmpty()) paragraph.append(' ')
        paragraph.append(line.trim())
      }
    }
  }
  flush()
  return blocks
}

@Composable
fun ReleaseNotes(
  markdown: String,
  modifier: Modifier = Modifier,
  /** Only headings and the bullet list, skipping the checksum and the footer paragraphs. */
  skipParagraphs: Boolean = false,
) {
  val blocks = remember(markdown) { markdownBlocks(markdown) }
  Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
    for (block in blocks) {
      if (skipParagraphs && block is MarkdownBlock.Paragraph) continue
      when (block) {
        is MarkdownBlock.Heading -> MaterialText(
          inline(block.text),
          style = MaterialTheme.typography.labelMedium,
          color = TextMain,
          fontWeight = FontWeight.SemiBold,
        )

        is MarkdownBlock.Bullet -> Row(verticalAlignment = Alignment.Top) {
          MaterialText(
            "•",
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted,
            modifier = Modifier.width(14.dp),
          )
          Column {
            MaterialText(
              inline(block.headline),
              style = MaterialTheme.typography.bodySmall,
              color = TextMain,
            )
            block.body?.let {
              MaterialText(
                inline(it),
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
              )
            }
          }
        }

        is MarkdownBlock.Paragraph -> MaterialText(
          inline(block.text),
          style = MaterialTheme.typography.bodySmall,
          color = TextMuted,
        )
      }
    }
  }
}

@Composable
private fun inline(text: String): AnnotatedString {
  return remember(text) {
    markdownInline(
      text,
      primary = Lavender,
      codeBackground = InkCard,
    )
  }
}

/** The pure parser behind [inline]; a JVM test's entry. */
internal fun markdownInline(
  text: String,
  primary: Color,
  codeBackground: Color,
): AnnotatedString = buildAnnotatedString {
  appendMarkdownInline(text, primary, codeBackground)
}

private fun AnnotatedString.Builder.appendMarkdownInline(
  text: String,
  primary: Color,
  codeBackground: Color,
) {
  var index = 0
  while (index < text.length) {
    when {
      text.startsWith("**", index) -> {
        val end = text.indexOf("**", index + 2)
        if (end > index) {
          withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
            appendMarkdownInline(text.substring(index + 2, end), primary, codeBackground)
          }
          index = end + 2
        } else {
          append(text[index++])
        }
      }

      text[index] == '[' -> {
        val close = text.indexOf(']', index)
        val open = if (close > index && close + 1 < text.length && text[close + 1] == '(') {
          close + 1
        } else {
          -1
        }
        val end = if (open > close) text.indexOf(')', open) else -1
        if (close > index && end > open) {
          val label = text.substring(index + 1, close)
          val url = text.substring(open + 1, end)
          withLink(LinkAnnotation.Url(url)) {
            withStyle(SpanStyle(color = primary)) {
              appendMarkdownInline(label, primary, codeBackground)
            }
          }
          index = end + 1
        } else {
          append(text[index++])
        }
      }

      text[index] == '`' -> {
        val end = text.indexOf('`', index + 1)
        if (end > index) {
          withStyle(
            SpanStyle(
              fontFamily = FontFamily.Monospace,
              fontSize = 0.85.em,
              background = codeBackground,
            ),
          ) {
            append(text.substring(index + 1, end))
          }
          index = end + 1
        } else {
          append(text[index++])
        }
      }

      text[index] == '*' -> {
        val end = text.indexOf('*', index + 1)
        if (end > index + 1) {
          withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
            appendMarkdownInline(text.substring(index + 1, end), primary, codeBackground)
          }
          index = end + 1
        } else {
          append(text[index++])
        }
      }

      else -> append(text[index++])
    }
  }
}
