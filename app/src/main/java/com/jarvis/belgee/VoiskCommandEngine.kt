package com.jarvis.belgee

import android.content.Context
import org.json.JSONObject
import java.util.Locale

/** Local VOISK phrase dictionary. Keeps original phrase rows and composite numeric codes. */
class VoiskCommandEngine(context: Context) {
    data class Match(
        val phrase: String, val normalized: String, val category: String,
        val code: String, val action: String, val actionCodes: List<Int>
    )
    sealed class Resolution {
        data class Found(val match: Match) : Resolution()
        data class Ambiguous(val phrase: String, val candidates: List<Match>) : Resolution()
        data object NotFound : Resolution()
    }

    private val index: Map<String, List<Match>> = load(context)
    private val synonymIndex = VoiskSynonymIndex(context)
    private val allMatches: List<Match> by lazy(LazyThreadSafetyMode.NONE) { index.values.flatten() }
    val totalRows: Int get() = allMatches.size
    val uniquePhrases: Int get() = index.size
    val scenarioRows: Int get() = allMatches.count { it.category == "Пользовательский сценарий" }
    val uniqueScenarioSequences: Int get() = allMatches
        .filter { it.category == "Пользовательский сценарий" }
        .map { it.code }.distinct().size

    fun resolve(text: String): Resolution {
        val key = normalize(text)
        if (key.isBlank()) return Resolution.NotFound
        val exact = index[key] ?: resolveAllWindowsPercent(key) ?: resolveSeatHeatByKey3(key)
            ?: resolveByAliases(key) ?: return Resolution.NotFound
        val byCode = exact.distinctBy { it.code }
        if (byCode.size > 1) return Resolution.Ambiguous(key, byCode.take(8))
        return Resolution.Found(exact.firstOrNull { it.category != "Пользовательский сценарий" } ?: exact.first())
    }

    /**
     * Conservative key1+key3 reconstruction for seat-heater levels.
     * The source dictionary explicitly defines key1=38/39 (driver/passenger seat)
     * and key3=0..3 (off/low/medium/high), with corresponding numeric commands
     * 380..383 and 390..393. No other key1/key3 combinations are inferred.
     */
    private fun resolveSeatHeatByKey3(key: String): List<Match>? {
        val seats = synonymIndex.matchingValues(1, key).filter { it == 38 || it == 39 }.toSet()
        val levels = synonymIndex.matchingValues(3, key).filter { it in 0..3 }.toSet()
        if (seats.size != 1 || levels.size != 1) return null
        val seat = seats.single()
        val level = levels.single()
        val code = seat * 10 + level
        val seatName = if (seat == 38) "водительского" else "пассажирского"
        val levelName = listOf("выключить", "минимум", "средний", "максимум")[level]
        return listOf(Match(
            phrase = key,
            normalized = key,
            category = "Составная команда VOISK key1+key3",
            code = code.toString(),
            action = "Подогрев $seatName сиденья: $levelName",
            actionCodes = listOf(code)
        ))
    }

    /**
     * Reconstructs VOISK key1+key2 commands from the original alias tables.
     * The original numeric command convention is key1 * 10 + key2. We only
     * accept combinations whose resulting code exists as a non-synonym,
     * non-user-scenario command in the shipped VOISK dictionary. This keeps
     * unsupported combinations inert while covering climate, fan, airflow,
     * seat heat, windows, roof, shade, defrost and macro commands uniformly.
     */
    private fun resolveByAliases(key: String): List<Match>? {
        val key1Values = synonymIndex.matchingValues(1, key)
        val key2Values = synonymIndex.matchingValues(2, key)
        if (key1Values.isEmpty() || key2Values.isEmpty()) return null

        val resolved = key1Values.flatMap { first -> key2Values.mapNotNull { second ->
            val code = first * 10 + second
            val base = allMatches.firstOrNull {
                it.actionCodes == listOf(code) &&
                    !it.category.startsWith("Синоним") &&
                    it.category != "Пользовательский сценарий"
            } ?: when (code) {
                // These two all-window macros are stored as user-scenario rows
                // in the source dictionary, but are dedicated adapter macros.
                491 -> Match(key, key, "Макрокоманда окон", "491", "Открыть все четыре окна полностью", listOf(491))
                492 -> Match(key, key, "Макрокоманда окон", "492", "Закрыть все четыре окна", listOf(492))
                else -> return@mapNotNull null
            }
            base.copy(
                phrase = key,
                normalized = key,
                category = "Составная команда VOISK key1+key2"
            )
        } }.distinctBy { it.code }

        return resolved.takeIf { it.isNotEmpty() }
    }

    /** Resolve a stored numeric VOISK code back to its dictionary command. */
    fun commandForCode(code: Int): Match? = allMatches.firstOrNull {
        it.actionCodes == listOf(code) && it.category != "Пользовательский сценарий"
    } ?: allMatches.firstOrNull { it.actionCodes == listOf(code) }

    fun diagnosticInfo(): String = "Строк словаря: $totalRows\nУникальных фраз: $uniquePhrases\nСценариев: $scenarioRows\nУникальных последовательностей сценариев: $uniqueScenarioSequences\nКонфликтов системных синонимов: ${synonymIndex.builtInCollisionCount()} (неоднозначные значения не выбираются автоматически)"

    /** Natural percentage phrasing for the four-window macro, even when the exact wording is absent. */
    private fun resolveAllWindowsPercent(key: String): List<Match>? {
        if (!key.contains("все окна") || !(key.contains("открыть") || key.contains("приоткрыть"))) return null
        val percent = Regex("\\b(10|25|50|100)\\s+процент\\b").find(key)?.groupValues?.get(1)?.toIntOrNull() ?: return null
        val values = when (percent) {
            10 -> listOf(510, 610, 710, 810)
            25 -> listOf(525, 625, 725, 825)
            50 -> listOf(550, 650, 750, 850)
            100 -> listOf(599, 699, 799, 899)
            else -> return null
        }
        return listOf(Match(
            phrase = key,
            normalized = key,
            category = "Макрокоманда окон",
            code = values.joinToString("+"),
            action = "Все окна: ${percent}%",
            actionCodes = values
        ))
    }

    private fun load(context: Context): Map<String, List<Match>> {
        val root = context.assets.open("voisk_commands.json").bufferedReader(Charsets.UTF_8).use { JSONObject(it.readText()) }
        val rows = root.getJSONArray("commands")
        val out = linkedMapOf<String, MutableList<Match>>()
        for (i in 0 until rows.length()) {
            val row = rows.getJSONObject(i)
            val category = row.optString("category")
            // key1/key2/key3 rows are parser aliases, not executable commands.
            // Keep them in the source dictionary but never dispatch them as raw vehicle codes.
            if (category.startsWith("Синоним")) continue
            val phrase = row.optString("phrase").trim()
            val normalized = normalize(row.optString("normalized", phrase))
            val code = row.optString("code").trim()
            if (phrase.isBlank() || normalized.isBlank() || code.isBlank()) continue
            val pieces = code.split('+')
            val codes = pieces.map { it.trim().toIntOrNull() ?: return@map -1 }
            if (codes.isEmpty() || codes.any { it < 0 }) continue
            out.getOrPut(normalized) { mutableListOf() }.add(
                Match(phrase, normalized, category, code, row.optString("action"), codes)
            )
        }
        return out
    }

    companion object {
        private val numbers = mapOf(
            "ноль" to "0", "один" to "1", "одна" to "1", "одно" to "1", "два" to "2", "две" to "2",
            "три" to "3", "четыре" to "4", "пять" to "5", "шесть" to "6", "семь" to "7", "восемь" to "8",
            "девять" to "9", "десять" to "10", "одиннадцать" to "11", "двенадцать" to "12", "тринадцать" to "13",
            "четырнадцать" to "14", "пятнадцать" to "15", "шестнадцать" to "16", "семнадцать" to "17",
            "восемнадцать" to "18", "девятнадцать" to "19", "двадцать" to "20", "двадцать пять" to "25",
            "тридцать" to "30", "пятьдесят" to "50", "сто" to "100"
        )
        fun normalize(value: String): String {
            var s = value.lowercase(Locale.forLanguageTag("ru-RU")).replace('ё', 'е')
                .replace("%", " процент ").replace(Regex("[^\\p{L}\\p{N}+., ]+"), " ")
                .replace(Regex("[.,]"), " ").replace(Regex("\\s+"), " ").trim()
            numbers.entries.sortedByDescending { it.key.length }.forEach { (word, digit) ->
                s = s.replace(Regex("(?<![\\p{L}])${Regex.escape(word)}(?![\\p{L}])"), digit)
            }
            val aliases = mapOf("открой" to "открыть", "закрой" to "закрыть", "включи" to "включить", "выключи" to "выключить")
            s = s.replace(Regex("\\bпроцентов?\\b|\\bпроцента\\b"), "процент")
            return s.split(' ').map { aliases[it] ?: it }.joinToString(" ").replace(Regex("\\s+"), " ").trim()
        }
    }
}
