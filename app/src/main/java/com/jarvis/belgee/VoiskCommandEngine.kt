
package com.jarvis.belgee

import android.content.Context
import org.json.JSONObject
import java.util.Locale

class VoiskCommandEngine(context: Context) {

    data class Match(
        val phrase: String,
        val normalized: String,
        val category: String,
        val code: String,
        val action: String,
        val actionCodes: List<Int>
    )

    sealed class Resolution {
        data class Found(val match: Match) : Resolution()

        data class Ambiguous(
            val phrase: String,
            val candidates: List<Match>
        ) : Resolution()

        data object NotFound : Resolution()
    }

    private val index: Map<String, List<Match>> = load(context)

    fun resolve(recognizedText: String): Resolution {
        val normalized = normalize(recognizedText)

        if (normalized.isBlank()) {
            return Resolution.NotFound
        }

        val candidates = index[normalized]
            ?: return Resolution.NotFound

        val distinctCodes = candidates.map { it.code }.distinct()

        if (distinctCodes.size > 1) {
            return Resolution.Ambiguous(normalized, candidates)
        }

        val selected = candidates.firstOrNull {
            it.category != "Пользовательский сценарий"
        } ?: candidates.first()

        return Resolution.Found(selected)
    }

    fun phraseCount(): Int = index.values.sumOf { it.size }

    private fun load(context: Context): Map<String, List<Match>> {
        val jsonText = context.assets
            .open("voisk_commands.json")
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }

        val root = JSONObject(jsonText)
        val array = root.getJSONArray("commands")

        val map = LinkedHashMap<String, MutableList<Match>>(array.length())

        for (i in 0 until array.length()) {
            val item = array.getJSONObject(i)

            val phrase = item.optString("phrase").trim()

            val normalized = normalize(
                item.optString("normalized", phrase)
            )

            val code = item.optString("code").trim()

            if (phrase.isBlank() || normalized.isBlank() || code.isBlank()) {
                continue
            }

            val codeParts = code.split('+')

            val codes = codeParts.mapNotNull {
                it.trim().toIntOrNull()
            }

            if (codes.isEmpty() || codes.size != codeParts.size) {
                continue
            }

            val match = Match(
                phrase = phrase,
                normalized = normalized,
                category = item.optString("category"),
                code = code,
                action = item.optString("action"),
                actionCodes = codes
            )

            map.getOrPut(normalized) {
                mutableListOf()
            }.add(match)
        }

        return map
    }

    companion object {

        fun normalize(value: String): String = value
            .lowercase(Locale.forLanguageTag("ru-RU"))
            .replace('ё', 'е')
            .replace(Regex("[^\\p{L}\\p{N}+% ]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
