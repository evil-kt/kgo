// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

package gokotlin.goast

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class QuoteTest {
    @Test
    fun asciiAndEscapes() {
        assertEquals("\"a\\tb\\\"c\\\\d\\n\"", BasicLit.quote("a\tb\"c\\d\n"))
        assertEquals("\"\\x01\\x7f\"", BasicLit.quote("\u0001\u007f"))
    }

    @Test
    fun rawStringWhereItReadsBetterAndMeansTheSame() {
        // P-291: a `"` or three non-empty lines, printable ASCII and line breaks only, no backquote
        assertEquals("`{\"id\": 1}`", BasicLit.string("{\"id\": 1}").value)
        assertEquals("`a\nb\nc`", BasicLit.string("a\nb\nc").value)
        assertEquals("`back\\slash \"q\"`", BasicLit.string("back\\slash \"q\"").value)
        for (s in listOf("plain", "done\n", "a\nb\n", "say \"hi\" `x`", "caf\u00e9 \"q\"", "tab\t\"x\"", "cr\r\n\"x\"", "\"\u0000\"")) {
            assertEquals(BasicLit.quote(s), BasicLit.string(s).value, s)
        }
    }

    @Test
    fun bmpCharactersUseUnicodeEscape() {
        assertEquals("\"\\u00fc\\u4e2d\"", BasicLit.quote("\u00fc\u4e2d"))
    }

    @Test
    fun surrogatePairIsOneCodePoint() {
        // U+1F600 is the UTF-16 pair D83D DE00; Go has no `\ud83d`, it needs `\U0001f600`
        assertEquals("\"\\U0001f600\"", BasicLit.quote("\uD83D\uDE00"))
        assertEquals("\"x\\U0001f600y\"", BasicLit.quote("x\uD83D\uDE00y"))
    }

    @Test
    fun loneSurrogatePreservesItsCodeUnit() {
        for ((s, bytes) in listOf(
            "\uD83D" to "\\xed\\xa0\\xbd",
            "\uDE00" to "\\xed\\xb8\\x80",
            "a\uDE00\uD83D" to "a\\xed\\xb8\\x80\\xed\\xa0\\xbd",
            "\uD83Dx" to "\\xed\\xa0\\xbdx",
        )) {
            assertTrue(BasicLit.hasLoneSurrogate(s), s)
            assertEquals("\"$bytes\"", BasicLit.quote(s))
        }
        assertFalse(BasicLit.hasLoneSurrogate("\uD83D\uDE00"))
        assertFalse(BasicLit.hasLoneSurrogate("plain"))
    }
}
