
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
    )

    sealed class Resolution {
        data class Found(val match: Match) : Resolution()

        data class Ambiguous(
            val phrase: String,
            val candidates: List<Match>
        ) : Resolution()

        data object NotFound : Resolution()
    }

    private val index: Map<String, List<Match>>

    private var loadedCount = 0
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
            "VOISK загрузка: фраз=${phraseCount()}, " +
                "уникальных=${index.size}, " +
                "пропущено=$skippedCount, " +
                "ошибка=${loadError ?: "нет"}"
        )
    }

    fun resolve(recognizedText: String): Resolution {

        val normalized = normalize(recognizedText)

        if (normalized.isBlank()) {
            lastDiagnostic = "Пустая распознанная фраза"
            Log.w(TAG, lastDiagnostic)
            return Resolution.NotFound
        }

        val candidates = index[normalized]

        if (candidates == null) {
            lastDiagnostic =
                "НЕ НАЙДЕНО\n" +
                "Распознано: $recognizedText\n" +
                "Нормализация: $normalized\n" +
                "Загружено фраз: ${phraseCount()}"

            Log.w(TAG, lastDiagnostic)

            return Resolution.NotFound
        }

        val distinctCodes = candidates
            .map { it.code }
            .distinct()

        if (distinctCodes.size > 1) {

            lastDiagnostic =
                "НЕОДНОЗНАЧНО\n" +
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
            "Фраза: ${selected.phrase}\n" +
            "Код: ${selected.code}\n" +
            "Действие: ${selected.action}"

        Log.d(TAG, lastDiagnostic)

        return Resolution.Found(selected)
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

                val normalized = normalize(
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

                loadedCount++

            } catch (e: Exception) {
                skippedCount++
                Log.e(
                    TAG,
                    "Ошибка записи словаря №${i + 1}",
                    e
                )
            }
        }

        return map
    }

    companion object {

        private const val TAG = "MATILDA_VOISK"

        fun normalize(value: String): String {
            return value
                .lowercase(Locale.forLanguageTag("ru-RU"))
                .replace('ё', 'е')
                .replace(Regex("[^\\p{L}\\p{N}+% ]+"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
        }
    }
}
