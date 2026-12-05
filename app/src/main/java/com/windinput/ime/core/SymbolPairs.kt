package com.windinput.ime.core

import org.tomlj.Toml

/** 符号页按选中的字形匹配引擎配置中的配对字符。 */
class SymbolPairs private constructor(
    private val chinese: List<String>,
    private val english: List<String>,
) {
    fun closingFor(symbol: String, chinesePunct: Boolean): String? {
        if (symbol.codePointCount(0, symbol.length) != 1) return null
        val preferred = if (chinesePunct) chinese else english
        val other = if (chinesePunct) english else chinese
        val pair = preferred.firstOrNull { it.startsWith(symbol) }
            ?: other.firstOrNull { it.startsWith(symbol) }
        return pair?.substring(symbol.length)
    }

    companion object {
        internal fun fromConfig(snapshot: String): SymbolPairs? {
            val config = Toml.parse(snapshot)
            if (config.hasErrors()) return null

            fun enabledPairs(mode: String): List<String> {
                if (config.getBoolean("input.auto_pair.$mode") != true) return emptyList()
                return config.getArray("input.auto_pair.${mode}_pairs")?.toList().orEmpty()
                    .filterIsInstance<String>()
                    .filter { it.codePointCount(0, it.length) == 2 }
            }

            return SymbolPairs(enabledPairs("chinese"), enabledPairs("english"))
        }
    }
}
