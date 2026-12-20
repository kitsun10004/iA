package com.example.util

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Color

sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class Paragraph(val text: String) : MarkdownBlock
    data class BulletItem(val text: String) : MarkdownBlock
    data class NumberedItem(val index: String, val text: String) : MarkdownBlock
    data class Quote(val text: String) : MarkdownBlock
    data class CodeBlock(val language: String, val code: String, val suggestedTitle: String) : MarkdownBlock
    data object Divider : MarkdownBlock
}

/**
 * Lightweight, allocation-conscious markdown parser optimized for smooth streaming
 * on armeabi-v7a devices with zero external markdown/HTML rendering dependencies.
 */
object MarkdownParser {

    fun parse(raw: String): List<MarkdownBlock> {
        if (raw.isBlank()) return emptyList()
        val blocks = mutableListOf<MarkdownBlock>()
        val lines = raw.split('\n')
        var i = 0
        val paragraphBuf = StringBuilder()

        fun flushParagraph() {
            if (paragraphBuf.isNotEmpty()) {
                val text = paragraphBuf.toString().trim()
                if (text.isNotEmpty()) blocks.add(MarkdownBlock.Paragraph(text))
                paragraphBuf.clear()
            }
        }

        while (i < lines.size) {
            val line = lines[i]
            val trimmed = line.trim()

            if (trimmed.startsWith("```")) {
                flushParagraph()
                val lang = trimmed.removePrefix("```").trim().ifEmpty { "code" }.take(24)
                val codeBuf = StringBuilder()
                i++
                while (i < lines.size && !lines[i].trim().startsWith("```")) {
                    if (codeBuf.isNotEmpty()) codeBuf.append('\n')
                    codeBuf.append(lines[i])
                    i++
                }
                // Consume closing ``` if present
                if (i < lines.size && lines[i].trim().startsWith("```")) {
                    i++
                }
                val codeStr = codeBuf.toString().trimEnd()
                if (codeStr.isNotEmpty()) {
                    blocks.add(
                        MarkdownBlock.CodeBlock(
                            language = lang,
                            code = codeStr,
                            suggestedTitle = buildArtifactTitle(lang, codeStr)
                        )
                    )
                }
                continue
            }

            if (trimmed.isEmpty()) {
                flushParagraph()
                i++
                continue
            }

            if (trimmed == "---" || trimmed == "***" || trimmed == "___") {
                flushParagraph()
                blocks.add(MarkdownBlock.Divider)
                i++
                continue
            }

            if (trimmed.startsWith("#### ")) {
                flushParagraph()
                blocks.add(MarkdownBlock.Heading(3, trimmed.removePrefix("#### ").trim()))
                i++
                continue
            }
            if (trimmed.startsWith("### ")) {
                flushParagraph()
                blocks.add(MarkdownBlock.Heading(3, trimmed.removePrefix("### ").trim()))
                i++
                continue
            }
            if (trimmed.startsWith("## ")) {
                flushParagraph()
                blocks.add(MarkdownBlock.Heading(2, trimmed.removePrefix("## ").trim()))
                i++
                continue
            }
            if (trimmed.startsWith("# ")) {
                flushParagraph()
                blocks.add(MarkdownBlock.Heading(1, trimmed.removePrefix("# ").trim()))
                i++
                continue
            }

            if (trimmed.startsWith("> ")) {
                flushParagraph()
                blocks.add(MarkdownBlock.Quote(trimmed.removePrefix("> ").trim()))
                i++
                continue
            }

            if (trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("• ")) {
                flushParagraph()
                blocks.add(MarkdownBlock.BulletItem(trimmed.drop(2).trim()))
                i++
                continue
            }

            val dotIndex = trimmed.indexOf(". ")
            if (dotIndex in 1..3 && trimmed.substring(0, dotIndex).all { it.isDigit() }) {
                flushParagraph()
                blocks.add(
                    MarkdownBlock.NumberedItem(
                        index = trimmed.substring(0, dotIndex),
                        text = trimmed.substring(dotIndex + 2).trim()
                    )
                )
                i++
                continue
            }

            if (paragraphBuf.isNotEmpty()) paragraphBuf.append('\n')
            paragraphBuf.append(line)
            i++
        }
        flushParagraph()
        return blocks
    }

    private fun buildArtifactTitle(language: String, code: String): String {
        val firstMeaningful = code.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.isNotEmpty() && !it.startsWith("//") && !it.startsWith("#") && !it.startsWith("/*") }
            .orEmpty()

        val candidate = when {
            firstMeaningful.startsWith("fun ") -> firstMeaningful.substringAfter("fun ").substringBefore("(")
            firstMeaningful.startsWith("class ") -> firstMeaningful.substringAfter("class ").substringBefore(" ").substringBefore("(").substringBefore(":")
            firstMeaningful.startsWith("def ") -> firstMeaningful.substringAfter("def ").substringBefore("(")
            firstMeaningful.startsWith("function ") -> firstMeaningful.substringAfter("function ").substringBefore("(")
            firstMeaningful.contains("<title>") -> firstMeaningful.substringAfter("<title>").substringBefore("</title>")
            else -> ""
        }.trim().take(48)

        return if (candidate.isNotEmpty()) candidate else "${language.replaceFirstChar { it.uppercase() }} snippet"
    }

    fun formatInline(
        text: String,
        codeBgColor: Color,
        codeTextColor: Color,
        monoFamily: FontFamily
    ): AnnotatedString = buildAnnotatedString {
        var i = 0
        val n = text.length
        while (i < n) {
            when {
                text.startsWith("**", i) -> {
                    val end = text.indexOf("**", i + 2)
                    if (end > i + 2) {
                        val startIdx = length
                        append(text.substring(i + 2, end))
                        addStyle(SpanStyle(fontWeight = FontWeight.SemiBold), startIdx, length)
                        i = end + 2
                    } else {
                        append("**")
                        i += 2
                    }
                }
                text[i] == '`' -> {
                    val end = text.indexOf('`', i + 1)
                    if (end > i + 1) {
                        val startIdx = length
                        append(" ${text.substring(i + 1, end)} ")
                        addStyle(
                            SpanStyle(
                                fontFamily = monoFamily,
                                background = codeBgColor,
                                color = codeTextColor,
                                fontWeight = FontWeight.Medium
                            ),
                            startIdx,
                            length
                        )
                        i = end + 1
                    } else {
                        append('`')
                        i++
                    }
                }
                text[i] == '*' && (i + 1 < n && text[i + 1] != ' ') -> {
                    val end = text.indexOf('*', i + 1)
                    if (end > i + 1) {
                        val startIdx = length
                        append(text.substring(i + 1, end))
                        addStyle(SpanStyle(fontStyle = FontStyle.Italic), startIdx, length)
                        i = end + 1
                    } else {
                        append('*')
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
}
