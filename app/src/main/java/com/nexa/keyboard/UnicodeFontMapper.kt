package com.nexa.keyboard

/** Maps ASCII letters and digits to mathematical Unicode alphabets. No network or font assets. */
object UnicodeFontMapper {
    val styles = listOf("Normal", "Bold", "Italic", "Bold Italic", "Script", "Gothic", "Bubble", "Small Caps", "Monospace", "Fullwidth", "Double-Struck", "Strikethrough")

    fun convert(input: String, style: String): String {
        if (style == "Normal") return input
        val out = StringBuilder(input.length)
        input.codePoints().forEach { cp ->
            val ch = cp.toChar()
            val mapped = when (style) {
                "Bold" -> mapRange(ch, 'A', 0x1D400) ?: mapRange(ch, 'a', 0x1D41A) ?: mapRange(ch, '0', 0x1D7CE)
                "Italic" -> mapRange(ch, 'A', 0x1D434) ?: mapRange(ch, 'a', 0x1D44E)
                "Bold Italic" -> mapRange(ch, 'A', 0x1D468) ?: mapRange(ch, 'a', 0x1D482)
                "Script" -> mapRange(ch, 'A', 0x1D49C) ?: mapRange(ch, 'a', 0x1D4B6)
                "Gothic" -> mapRange(ch, 'A', 0x1D504) ?: mapRange(ch, 'a', 0x1D51E)
                "Bubble" -> mapRange(ch, 'A', 0x24B6) ?: mapRange(ch, 'a', 0x24D0) ?: if (ch == '0') 0x24EA else if (ch in '1'..'9') 0x2460 + (ch - '1') else null
                "Monospace" -> mapRange(ch, 'A', 0x1D670) ?: mapRange(ch, 'a', 0x1D68A) ?: mapRange(ch, '0', 0x1D7F6)
                "Fullwidth" -> when { ch in '!'..'~' -> ch.code + 0xFEE0; ch == ' ' -> 0x3000; else -> null }
                "Double-Struck" -> mapRange(ch, 'A', 0x1D538) ?: mapRange(ch, 'a', 0x1D552) ?: mapRange(ch, '0', 0x1D7D8)
                "Strikethrough" -> if (ch.isLetterOrDigit()) ch.code else null
                "Small Caps" -> smallCaps[ch]
                else -> null
            }
            if (mapped != null) {
                out.appendCodePoint(mapped)
                if (style == "Strikethrough") out.append('\u0336')
            } else out.appendCodePoint(cp)
        }
        return out.toString()
    }

    private fun mapRange(ch: Char, start: Char, target: Int): Int? =
        if (start == '0') {
            if (ch in '0'..'9') target + (ch - '0') else null
        } else if (ch in start..(start + 25)) target + (ch - start) else null

    private val smallCaps = mapOf(
        'a' to 0x1D00, 'b' to 0x0299, 'c' to 0x1D04, 'd' to 0x1D05, 'e' to 0x1D07,
        'f' to 0xA730, 'g' to 0x0262, 'h' to 0x029C, 'i' to 0x026A, 'j' to 0x1D0A,
        'k' to 0x1D0B, 'l' to 0x029F, 'm' to 0x1D0D, 'n' to 0x0274, 'o' to 0x1D0F,
        'p' to 0x1D18, 'r' to 0x0280, 's' to 0xA731, 't' to 0x1D1B, 'u' to 0x1D1C,
        'v' to 0x1D20, 'w' to 0x1D21, 'x' to 0x0078, 'y' to 0x028F, 'z' to 0x1D22
    )
}