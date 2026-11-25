
package com.jarvis.belgee

import android.content.Context
import android.util.Log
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
    ) {
        val codes: List<String>
            get() = actionCodes.map { it.toString() }
    }

    sealed class Resolution {
        data class Found(val match: Match) : Resolution()

        data class Ambiguous(
            val phrase: String,
            val candidates: List<Match>
        ) : Resolution()

        data object NotFound : Resolution()
    }

    private val index: Map<String, List<Match>>

    private var skippedCount = 0
    private var loadError: String? = null

    @Volatile
    private var lastDiagnostic = "Поиск ещё не выполнялся"

    init {
        index = try {
            load(context.applicationContext)
        } catch (e: Exception) {
            loadError = e.message ?: e.javaClass.simpleName
            Log.e(TAG, "Ошибка загрузки VOISK JSON", e)
            emptyMap()
        }

        Log.d(
            TAG,
            "VOISK: фраз=${phraseCount()}, " +
                "уникальных=${uniquePhraseCount()}, " +
                "пропущено=$skippedCount, " +
                "ошибка=${loadError ?: "нет"}"
        )
    }

    fun resolve(recognizedText: String): Resolution {
        val normalized = canonicalize(recognizedText)

        if (normalized.isBlank()) {
            lastDiagnostic = "Пустая распознанная фраза"
            return Resolution.NotFound
        }

        // 1. Сначала всегда выполняем точный поиск.
        val exactCandidates = index[normalized]

        if (exactCandidates != null) {
            return resolveCandidates(
                normalized,
                exactCandidates,
                "ТОЧНОЕ СОВПАДЕНИЕ"
            )
        }

        // 2. Безопасное уточнение только для общих команд окон.
        val clarification = findWindowClarification(normalized)

        if (clarification.isNotEmpty()) {
            lastDiagnostic =
                "ТРЕБУЕТСЯ УТОЧНЕНИЕ\n" +
                "Распознано: $recognizedText\n" +
                "Нормализация: $normalized\n" +
                "Варианты:\n" +
                clarification.joinToString("\n") {
                    "${it.action} [код ${it.code}]"
                }

            Log.d(TAG, lastDiagnostic)

            return Resolution.Ambiguous(
                normalized,
                clarification
            )
        }

        lastDiagnostic =
            "НЕ НАЙДЕНО\n" +
            "Распознано: $recognizedText\n" +
            "Нормализация: $normalized\n" +
            "Загружено фраз: ${phraseCount()}"

        Log.w(TAG, lastDiagnostic)
        return Resolution.NotFound
    }

    private fun resolveCandidates(
        normalized: String,
        candidates: List<Match>,
        searchType: String
    ): Resolution {
        val distinctCodes = candidates
            .map { it.code }
            .distinct()

        if (distinctCodes.size > 1) {
            lastDiagnostic =
                "НЕОДНОЗНАЧНО\n" +
                "Тип поиска: $searchType\n" +
                "Фраза: $normalized\n" +
                "Коды: ${distinctCodes.joinToString()}"

            Log.w(TAG, lastDiagnostic)

            return Resolution.Ambiguous(
                normalized,
                candidates
            )
        }

        val selected = candidates.firstOrNull {
            it.category != "Пользовательский сценарий"
        } ?: candidates.first()

        lastDiagnostic =
            "НАЙДЕНО\n" +
            "Тип поиска: $searchType\n" +
            "Фраза: ${selected.phrase}\n" +
            "Код: ${selected.code}\n" +
            "Действие: ${selected.action}\n" +
            "Нормализация: $normalized"

        Log.d(TAG, lastDiagnostic)

        return Resolution.Found(selected)
    }

    /**
     * Общая команда "открыть окно" не должна автоматически
     * выбирать конкретное окно или процент открытия.
     *
     * Поэтому здесь возвращаются варианты для уточнения.
     * Другие категории автомобиля не затрагиваются.
     */
    private fun findWindowClarification(
        normalized: String
    ): List<Match> {
        val queryTokens = normalized
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .toSet()

        val hasWindow = queryTokens.any {
            it == "окно" || it == "окна"
        }

        val hasOpenAction = queryTokens.contains("открыть")
        val hasCloseAction = queryTokens.contains("закрыть")

        if (!hasWindow || (!hasOpenAction && !hasCloseAction)) {
            return emptyList()
        }

        val possible = index.values
            .flatten()
            .filter { match ->
                val category = match.category.lowercase(Locale.ROOT)

                val isWindow =
                    category.contains("окно") ||
                    category.contains("окна") ||
                    category.contains("пользовательский сценарий")

                if (!isWindow) {
                    return@filter false
                }

                val phraseTokens = match.normalized
                    .split(Regex("\\s+"))
                    .filter { it.isNotBlank() }
                    .toSet()

                val containsRequestedWords =
                    phraseTokens.containsAll(queryTokens)

                val containsCorrectAction =
                    if (hasOpenAction) {
                        phraseTokens.contains("открыть")
                    } else {
                        phraseTokens.contains("закрыть")
                    }

                val containsWindow =
                    phraseTokens.contains("окно") ||
                    phraseTokens.contains("окна")

                containsRequestedWords &&
                    containsCorrectAction &&
                    containsWindow
            }

        if (possible.isEmpty()) {
            return emptyList()
        }

        // Убираем повторяющиеся фразы с одинаковым кодом.
        val unique = possible
            .distinctBy { it.code }
            .sortedWith(
                compareBy<Match> {
                    it.normalized.split(" ").size
                }.thenBy {
                    it.category
                }
            )

        // Не показываем бесконечный список вариантов.
        return unique.take(MAX_CLARIFICATION_OPTIONS)
    }

    fun phraseCount(): Int {
        return index.values.sumOf { it.size }
    }

    fun uniquePhraseCount(): Int {
        return index.size
    }

    fun diagnosticInfo(): String {
        return buildString {
            append("Диагностика VOISK\n\n")
            append("Загружено фраз: ${phraseCount()}\n")
            append("Уникальных фраз: ${uniquePhraseCount()}\n")
            append("Пропущено записей: $skippedCount\n")
            append("Ошибка загрузки: ${loadError ?: "нет"}\n\n")
            append("Последний поиск:\n")
            append(lastDiagnostic)
        }
    }

    private fun load(
        context: Context
    ): Map<String, List<Match>> {
        val jsonText = context.assets
            .open("voisk_commands.json")
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }

        val root = JSONObject(jsonText)
        val array = root.getJSONArray("commands")

        val map =
            LinkedHashMap<String, MutableList<Match>>(
                array.length()
            )

        for (i in 0 until array.length()) {
            try {
                val item = array.getJSONObject(i)

                val phrase = item
                    .optString("phrase")
                    .trim()

                val normalized = canonicalize(
                    item.optString("normalized", phrase)
                )

                val code = item
                    .optString("code")
                    .trim()

                if (
                    phrase.isBlank() ||
                    normalized.isBlank() ||
                    code.isBlank()
                ) {
                    skippedCount++
                    continue
                }

                val codeParts = code.split('+')

                val codes = codeParts.mapNotNull {
                    it.trim().toIntOrNull()
                }

                if (
                    codes.isEmpty() ||
                    codes.size != codeParts.size
                ) {
                    skippedCount++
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

            } catch (e: Exception) {
                skippedCount++

                Log.e(
                    TAG,
                    "Ошибка записи словаря №${i + 1}",
                    e
                )
            }
        }

        return map.mapValues { (_, matches) ->
            matches.toList()
        }
    }

    companion object {

        private const val TAG = "MATILDA_VOISK"

        private const val MAX_CLARIFICATION_OPTIONS = 8

        private val numberWords = mapOf(
            "ноль" to 0,
            "один" to 1,
            "одна" to 1,
            "одно" to 1,
            "одну" to 1,
            "два" to 2,
            "две" to 2,
            "три" to 3,
            "четыре" to 4,
            "пять" to 5,
            "шесть" to 6,
            "семь" to 7,
            "восемь" to 8,
            "девять" to 9,
            "десять" to 10,
            "одиннадцать" to 11,
            "двенадцать" to 12,
            "тринадцать" to 13,
            "четырнадцать" to 14,
            "пятнадцать" to 15,
            "шестнадцать" to 16,
            "семнадцать" to 17,
            "восемнадцать" to 18,
            "девятнадцать" to 19,
            "двадцать" to 20,
            "тридцать" to 30,
            "сорок" to 40,
            "пятьдесят" to 50,
            "шестьдесят" to 60,
            "семьдесят" to 70,
            "восемьдесят" to 80,
            "девяносто" to 90,
            "сто" to 100,
            "двести" to 200,
            "триста" to 300,
            "четыреста" to 400,
            "пятьсот" to 500,
            "шестьсот" to 600,
            "семьсот" to 700,
            "восемьсот" to 800,
            "девятьсот" to 900
        )

        private val wordAliases = mapOf(
            "открой" to "открыть",
            "откройте" to "открыть",
            "открывай" to "открыть",
            "закрой" to "закрыть",
            "закройте" to "закрыть",
            "закрывай" to "закрыть",
            "включи" to "включить",
            "включите" to "включить",
            "выключи" to "выключить",
            "выключите" to "выключить",
            "подними" to "поднять",
            "поднимите" to "поднять",
            "опусти" to "опустить",
            "опустите" to "опустить",
            "установи" to "установить",
            "установите" to "установить",
            "поставь" to "установить",
            "поставьте" to "установить"
        )

        fun normalize(value: String): String {
            return value
                .lowercase(Locale.forLanguageTag("ru-RU"))
                .replace('ё', 'е')
                .replace("%", " процент ")
                .replace(
                    Regex("[^\\p{L}\\p{N}+ ]+"),
                    " "
                )
                .replace(Regex("\\s+"), " ")
                .trim()
        }

        private fun canonicalize(value: String): String {
            val tokens = normalize(value)
                .split(Regex("\\s+"))
                .filter { it.isNotBlank() }

            val result = mutableListOf<String>()
            var i = 0

            while (i < tokens.size) {
                val firstNumber = numberWords[tokens[i]]

                if (firstNumber != null) {
                    var total = 0
                    var current = 0
                    var j = i

                    while (
                        j < tokens.size &&
                        numberWords.containsKey(tokens[j])
                    ) {
                        val valuePart = numberWords[tokens[j]]!!

                        if (valuePart >= 100) {
                            current += valuePart
                            total += current
                            current = 0
                        } else {
                            current += valuePart
                        }

                        j++
                    }

                    result.add((total + current).toString())
                    i = j
                    continue
                }

                var word = tokens[i]
                word = wordAliases[word] ?: word

                if (
                    word == "процента" ||
                    word == "процентов" ||
                    word == "проценту" ||
                    word == "процентом"
                ) {
                    word = "процент"
                }

                result.add(word)
                i++
            }

            return result.joinToString(" ")
        }
    }
}
