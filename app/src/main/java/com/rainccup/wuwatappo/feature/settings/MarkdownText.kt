package com.rainccup.wuwatappo.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 轻量 Markdown 渲染：支持标题、列表、引用、代码块、加粗、斜体、行内代码和链接文本。 */
@Composable
internal fun MarkdownText(
    markdown: String,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 12.sp,
) {
    val blocks = remember(markdown) { parseMarkdown(markdown) }
    val colors = MiuixTheme.colorScheme
    val uriHandler = LocalUriHandler.current
    val openLink: (String) -> Unit = { url ->
        runCatching { uriHandler.openUri(url) }
    }
    SelectionContainer {
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            blocks.forEach { block ->
                when (block) {
                    is MarkdownBlock.Heading -> Text(
                        text = inlineMarkdown(block.text, colors.primary, colors.secondaryContainer, openLink),
                        color = colors.onSurface,
                        fontSize = when (block.level) {
                            1 -> 16.sp
                            2 -> 14.sp
                            3 -> 13.sp
                            else -> fontSize
                        },
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 20.sp,
                    )

                    is MarkdownBlock.Paragraph -> Text(
                        text = inlineMarkdown(block.text, colors.primary, colors.secondaryContainer, openLink),
                        color = colors.onSurface,
                        fontSize = fontSize,
                        lineHeight = 18.sp,
                    )

                    is MarkdownBlock.Bullet -> Row(Modifier.fillMaxWidth()) {
                        Text("•", color = colors.primary, fontSize = fontSize, lineHeight = 18.sp)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = inlineMarkdown(block.text, colors.primary, colors.secondaryContainer, openLink),
                            color = colors.onSurface,
                            fontSize = fontSize,
                            lineHeight = 18.sp,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    is MarkdownBlock.Ordered -> Row(Modifier.fillMaxWidth()) {
                        Text(
                            "${block.index}.",
                            color = colors.primary,
                            fontSize = fontSize,
                            lineHeight = 18.sp,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = inlineMarkdown(block.text, colors.primary, colors.secondaryContainer, openLink),
                            color = colors.onSurface,
                            fontSize = fontSize,
                            lineHeight = 18.sp,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    is MarkdownBlock.Quote -> Text(
                        text = inlineMarkdown(block.text, colors.primary, colors.secondaryContainer, openLink),
                        color = colors.onSurfaceVariantSummary,
                        fontSize = fontSize,
                        fontStyle = FontStyle.Italic,
                        lineHeight = 18.sp,
                        modifier = Modifier.padding(start = 8.dp),
                    )

                    is MarkdownBlock.Code -> Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(colors.secondaryContainer.copy(alpha = 0.55f))
                            .padding(8.dp),
                    ) {
                        Text(
                            text = block.text,
                            color = colors.onSurface,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            lineHeight = 16.sp,
                        )
                    }

                    MarkdownBlock.Rule -> Box(
                        Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(colors.outline.copy(alpha = 0.5f)),
                    )
                }
            }
        }
    }
}

private sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class Paragraph(val text: String) : MarkdownBlock
    data class Bullet(val text: String) : MarkdownBlock
    data class Ordered(val index: Int, val text: String) : MarkdownBlock
    data class Quote(val text: String) : MarkdownBlock
    data class Code(val text: String) : MarkdownBlock
    data object Rule : MarkdownBlock
}

private val HEADING = Regex("""^(#{1,6})\s+(.*)$""")
private val BULLET = Regex("""^\s*[-*+]\s+(.*)$""")
private val ORDERED = Regex("""^\s*(\d+)[.)]\s+(.*)$""")
private val QUOTE = Regex("""^>\s?(.*)$""")
private val INLINE = Regex("""\*\*([^*]+)\*\*|`([^`]+)`|\[([^]]+)]\(([^)\s]+)\)|\*([^*\n]+)\*|_([^_\n]+)_""")

private fun parseMarkdown(source: String): List<MarkdownBlock> {
    val lines = source.replace("\r\n", "\n").lines()
    val blocks = mutableListOf<MarkdownBlock>()
    var index = 0
    while (index < lines.size) {
        val raw = lines[index]
        val trimmed = raw.trim()
        when {
            trimmed.isEmpty() -> index++
            raw.trimStart().startsWith("```") -> {
                index++
                val code = StringBuilder()
                while (index < lines.size && !lines[index].trimStart().startsWith("```")) {
                    if (code.isNotEmpty()) code.append('\n')
                    code.append(lines[index])
                    index++
                }
                if (index < lines.size) index++
                blocks += MarkdownBlock.Code(code.toString())
            }
            HEADING.matches(trimmed) -> {
                val match = HEADING.matchEntire(trimmed)!!
                blocks += MarkdownBlock.Heading(match.groupValues[1].length, match.groupValues[2])
                index++
            }
            isRule(trimmed) -> {
                blocks += MarkdownBlock.Rule
                index++
            }
            BULLET.matches(raw) -> {
                blocks += MarkdownBlock.Bullet(BULLET.matchEntire(raw)!!.groupValues[1])
                index++
            }
            ORDERED.matches(raw) -> {
                val match = ORDERED.matchEntire(raw)!!
                blocks += MarkdownBlock.Ordered(match.groupValues[1].toIntOrNull() ?: 1, match.groupValues[2])
                index++
            }
            QUOTE.matches(raw) -> {
                blocks += MarkdownBlock.Quote(QUOTE.matchEntire(raw)!!.groupValues[1])
                index++
            }
            else -> {
                val paragraph = StringBuilder()
                while (index < lines.size) {
                    val line = lines[index]
                    val lineTrimmed = line.trim()
                    if (lineTrimmed.isEmpty() || isBlockStart(line, lineTrimmed)) break
                    if (paragraph.isNotEmpty()) paragraph.append('\n')
                    paragraph.append(lineTrimmed)
                    index++
                }
                if (paragraph.isNotEmpty()) blocks += MarkdownBlock.Paragraph(paragraph.toString())
                else index++
            }
        }
    }
    return blocks
}

private fun isRule(line: String): Boolean =
    line == "---" || line == "***" || line == "___"

private fun isBlockStart(raw: String, trimmed: String): Boolean =
    raw.trimStart().startsWith("```") ||
        HEADING.matches(trimmed) ||
        isRule(trimmed) ||
        BULLET.matches(raw) ||
        ORDERED.matches(raw) ||
        QUOTE.matches(raw)

private fun inlineMarkdown(
    text: String,
    linkColor: Color,
    codeBackground: Color,
    onOpenLink: (String) -> Unit,
): AnnotatedString {
    val builder = AnnotatedString.Builder()
    var last = 0
    INLINE.findAll(text).forEach { match ->
        if (match.range.first > last) builder.append(text.substring(last, match.range.first))
        val groups = match.groups
        when {
            groups[1] != null -> {
                builder.pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                builder.append(groups[1]!!.value)
                builder.pop()
            }
            groups[2] != null -> {
                builder.pushStyle(
                    SpanStyle(
                        color = linkColor,
                        background = codeBackground.copy(alpha = 0.55f),
                        fontFamily = FontFamily.Monospace,
                    )
                )
                builder.append(groups[2]!!.value)
                builder.pop()
            }
            groups[3] != null && groups[4] != null -> {
                val url = groups[4]!!.value
                builder.withLink(
                    LinkAnnotation.Url(
                        url = url,
                        styles = TextLinkStyles(
                            style = SpanStyle(
                                color = linkColor,
                                textDecoration = TextDecoration.Underline,
                            )
                        ),
                        linkInteractionListener = { onOpenLink(url) },
                    )
                ) {
                    append(groups[3]!!.value)
                }
            }
            groups[5] != null -> {
                builder.pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                builder.append(groups[5]!!.value)
                builder.pop()
            }
            groups[6] != null -> {
                builder.pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                builder.append(groups[6]!!.value)
                builder.pop()
            }
        }
        last = match.range.last + 1
    }
    if (last < text.length) builder.append(text.substring(last))
    return builder.toAnnotatedString()
}