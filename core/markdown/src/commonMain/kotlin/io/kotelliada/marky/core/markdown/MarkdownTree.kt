package io.kotelliada.marky.core.markdown

import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import org.intellij.markdown.parser.CancellationToken
import org.intellij.markdown.parser.MarkdownParser

/** Parses GFM. A parser per call: the preview, the editor and saving can parse on different threads. */
internal fun parseMarkdownTree(source: String): ASTNode =
    MarkdownParser(
        flavour = GFMFlavourDescriptor(),
        assertionsEnabled = false,
        cancellationToken = CancellationToken.NonCancellable,
    ).buildMarkdownTreeFromString(source as CharSequence)

internal fun ASTNode.text(source: String): String = source.substring(startOffset, endOffset)

/**
 * Text as a reader sees it: backslash escapes of ASCII punctuation are removed and HTML entities
 * (`&amp;`, `&#123;`, `&#x1F600;`, …) are decoded. Unknown named entities stay as written.
 */
internal fun decodeMarkdownText(raw: String): String {
    if ('\\' !in raw && '&' !in raw) return raw
    val out = StringBuilder(raw.length)
    var i = 0
    while (i < raw.length) {
        val c = raw[i]
        when {
            c == '\\' && i + 1 < raw.length && raw[i + 1].isAsciiPunctuation() -> {
                out.append(raw[i + 1])
                i += 2
            }
            c == '&' -> {
                val end = raw.indexOf(';', startIndex = i + 1)
                val decoded = if (end in (i + 2)..(i + 33)) decodeEntity(raw.substring(i + 1, end)) else null
                if (decoded != null) {
                    out.append(decoded)
                    i = end + 1
                } else {
                    out.append(c)
                    i++
                }
            }
            else -> {
                out.append(c)
                i++
            }
        }
    }
    return out.toString()
}

private fun Char.isAsciiPunctuation(): Boolean = this in "!\"#$%&'()*+,-./:;<=>?@[\\]^_`{|}~"

private val NamedEntities = mapOf(
    "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ",
    "copy" to "©", "reg" to "®", "trade" to "™", "hellip" to "…", "mdash" to "—", "ndash" to "–",
    "lsquo" to "‘", "rsquo" to "’", "ldquo" to "“", "rdquo" to "”", "euro" to "€", "times" to "×",
)

/** `name` is what sits between `&` and `;`. Invalid code points become U+FFFD, as CommonMark says. */
private fun decodeEntity(name: String): String? {
    if (!name.startsWith("#")) return NamedEntities[name]
    val hex = name.length > 1 && (name[1] == 'x' || name[1] == 'X')
    val digits = name.substring(if (hex) 2 else 1)
    if (digits.isEmpty() || digits.length > (if (hex) 6 else 7)) return null
    if (!digits.all { if (hex) it.isHexDigit() else it in '0'..'9' }) return null
    val codePoint = digits.toInt(if (hex) 16 else 10)
    return codePointToString(codePoint)
}

private fun Char.isHexDigit(): Boolean = this in '0'..'9' || this in 'a'..'f' || this in 'A'..'F'

private fun codePointToString(codePoint: Int): String = when {
    codePoint == 0 || codePoint > 0x10FFFF || codePoint in 0xD800..0xDFFF -> "�"
    codePoint < 0x10000 -> codePoint.toChar().toString()
    else -> {
        val v = codePoint - 0x10000
        charArrayOf(((v shr 10) + 0xD800).toChar(), ((v and 0x3FF) + 0xDC00).toChar()).concatToString()
    }
}
