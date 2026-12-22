package xyz.x91m0n.volttrack.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import xyz.x91m0n.volttrack.ui.theme.LocalVoltPalette
import xyz.x91m0n.volttrack.ui.theme.VoltMaterialTypography

sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class Bullet(val indentLevel: Int, val text: String) : MarkdownBlock
    data class Paragraph(val text: String) : MarkdownBlock
}

fun parseMarkdownBlocks(raw: String): List<MarkdownBlock> {
    val blocks = mutableListOf<MarkdownBlock>()
    for (lineRaw in raw.replace("\r\n", "\n").lines()) {
        val trimmedStart = lineRaw.trimStart()
        if (trimmedStart.isBlank()) continue
        val leadingSpaces = lineRaw.length - trimmedStart.length
        when {
            trimmedStart.startsWith("### ") -> blocks.add(MarkdownBlock.Heading(3, trimmedStart.removePrefix("### ").trim()))
            trimmedStart.startsWith("## ") -> blocks.add(MarkdownBlock.Heading(2, trimmedStart.removePrefix("## ").trim()))
            trimmedStart.startsWith("# ") -> blocks.add(MarkdownBlock.Heading(1, trimmedStart.removePrefix("# ").trim()))
            trimmedStart.startsWith("- ") -> blocks.add(MarkdownBlock.Bullet(leadingSpaces / 2, trimmedStart.removePrefix("- ").trim()))
            trimmedStart.startsWith("* ") -> blocks.add(MarkdownBlock.Bullet(leadingSpaces / 2, trimmedStart.removePrefix("* ").trim()))
            else -> blocks.add(MarkdownBlock.Paragraph(trimmedStart.trim()))
        }
    }
    return blocks
}

fun parseInlineMarkdown(
    text: String,
    boldColor: Color,
    codeColor: Color,
    codeBg: Color
): AnnotatedString = buildAnnotatedString {
    var i = 0
    val len = text.length
    while (i < len) {
        when {
            // Bold **...**
            text.startsWith("**", i) -> {
                val end = text.indexOf("**", i + 2)
                if (end > i + 2) {
                    val startOut = length
                    append(text.substring(i + 2, end))
                    addStyle(SpanStyle(fontWeight = FontWeight.Bold, color = boldColor), startOut, length)
                    i = end + 2
                } else {
                    append(text[i])
                    i++
                }
            }
            // Inline code `...`
            text[i] == '`' -> {
                val end = text.indexOf('`', i + 1)
                if (end > i + 1) {
                    val startOut = length
                    append(" ${text.substring(i + 1, end)} ")
                    addStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            color = codeColor,
                            background = codeBg
                        ),
                        startOut,
                        length
                    )
                    i = end + 1
                } else {
                    append(text[i])
                    i++
                }
            }
            // Italic *...*
            text[i] == '*' -> {
                val end = text.indexOf('*', i + 1)
                if (end > i + 1) {
                    val startOut = length
                    append(text.substring(i + 1, end))
                    addStyle(SpanStyle(fontStyle = FontStyle.Italic), startOut, length)
                    i = end + 1
                } else {
                    append(text[i])
                    i++
                }
            }
            else -> {
                append(text[i])
                i++
            }
        }
    }
}

@Composable
fun MarkdownReleaseNotes(
    markdown: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalVoltPalette.current
    val blocks = remember(markdown) { parseMarkdownBlocks(markdown) }
    val codeBg = palette.background.copy(alpha = 0.8f)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Heading -> {
                    val style = when (block.level) {
                        1 -> VoltMaterialTypography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        2 -> VoltMaterialTypography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        else -> VoltMaterialTypography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                    }
                    Text(
                        text = parseInlineMarkdown(block.text, palette.textPrimary, palette.accent, codeBg),
                        style = style,
                        color = if (block.level == 3) palette.accent else palette.textPrimary,
                        modifier = Modifier.padding(top = if (block.level <= 2) 4.dp else 2.dp)
                    )
                }
                is MarkdownBlock.Bullet -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = (block.indentLevel * 12).dp)
                    ) {
                        Text(
                            text = "• ",
                            style = VoltMaterialTypography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                            color = palette.accent
                        )
                        Text(
                            text = parseInlineMarkdown(block.text, palette.textPrimary, palette.accent, codeBg),
                            style = VoltMaterialTypography.bodyMedium,
                            color = palette.textSecondary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                is MarkdownBlock.Paragraph -> {
                    Text(
                        text = parseInlineMarkdown(block.text, palette.textPrimary, palette.accent, codeBg),
                        style = VoltMaterialTypography.bodyMedium,
                        color = palette.textSecondary
                    )
                }
            }
        }
    }
}
