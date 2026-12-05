package com.windinput.ime.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SymbolPairsTest {
    @Test
    fun usesExactSelectedGlyphAndKeepsUnpairedSymbolsLiteral() {
        val pairs = requireNotNull(
            SymbolPairs.fromConfig(
                """
                [input.auto_pair]
                chinese = true
                english = true
                chinese_pairs = ["（）", "“”", "【】"]
                english_pairs = ["()", "[]"]
                """.trimIndent(),
            ),
        )

        assertEquals("）", pairs.closingFor("（", chinesePunct = true))
        assertEquals(")", pairs.closingFor("(", chinesePunct = true))
        assertEquals("”", pairs.closingFor("“", chinesePunct = false))
        assertEquals("]", pairs.closingFor("[", chinesePunct = false))
        assertNull(pairs.closingFor("）", chinesePunct = true))
        assertNull(pairs.closingFor("，", chinesePunct = true))
        assertNull(pairs.closingFor("（）", chinesePunct = true))
    }

    @Test
    fun honorsEachSwitchAndCustomPairs() {
        val pairs = requireNotNull(
            SymbolPairs.fromConfig(
                """
                [input.auto_pair]
                chinese = false
                english = true
                chinese_pairs = ["（）"]
                english_pairs = ["🡐🡒", "«»", "abc"]
                """.trimIndent(),
            ),
        )

        assertNull(pairs.closingFor("（", chinesePunct = true))
        assertEquals("🡒", pairs.closingFor("🡐", chinesePunct = false))
        assertEquals("»", pairs.closingFor("«", chinesePunct = true))
        assertNull(pairs.closingFor("a", chinesePunct = false))
    }

    @Test
    fun prefersCurrentPunctuationModeForAnOpeningInBothLists() {
        val pairs = requireNotNull(
            SymbolPairs.fromConfig(
                """
                [input.auto_pair]
                chinese = true
                english = true
                chinese_pairs = ["〈〉"]
                english_pairs = ["〈>"]
                """.trimIndent(),
            ),
        )

        assertEquals("〉", pairs.closingFor("〈", chinesePunct = true))
        assertEquals(">", pairs.closingFor("〈", chinesePunct = false))
    }
}
