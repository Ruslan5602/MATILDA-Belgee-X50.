package com.jarvis.belgee

import android.content.Context
import org.json.JSONObject

/** Exposes VOISK key1/key2/key3 aliases as parser data, not executable vehicle commands. */
class VoiskSynonymIndex(context: Context) {
    data class Alias(val phrase: String, val key: Int, val value: Int)

    private val builtInAliases: List<Alias>
    private val aliases: List<Alias>
    private val byKeyAndValue: Map<Pair<Int, Int>, List<String>>
    private val byKeyAndPhrase: Map<Pair<Int, String>, Set<Int>>

    init {
        val root = context.assets.open("voisk_commands.json").bufferedReader(Charsets.UTF_8).use { JSONObject(it.readText()) }
        val rows = root.getJSONArray("commands")
        val parsed = ArrayList<Alias>()
        for (i in 0 until rows.length()) {
            val row = rows.getJSONObject(i)
            val category = row.optString("category")
            val key = when (category) {
                "Синоним key1" -> 1
                "Синоним key2" -> 2
                "Синоним key3" -> 3
                else -> continue
            }
            val phrase = VoiskCommandEngine.normalize(row.optString("normalized", row.optString("phrase")))
            val value = row.optString("code").toIntOrNull() ?: continue
            if (phrase.isNotBlank()) parsed += Alias(phrase, key, value)
        }
        builtInAliases = parsed.toList()
        val userAliases = runCatching {
            val saved = context.getSharedPreferences("matilda_user_synonyms", Context.MODE_PRIVATE)
                .getString("aliases", "[]") ?: "[]"
            val array = org.json.JSONArray(saved)
            (0 until array.length()).mapNotNull { i ->
                val item = array.getJSONObject(i)
                val key = item.optInt("key")
                val value = item.optInt("value", -1)
                val phrase = VoiskCommandEngine.normalize(item.optString("phrase"))
                if (key in 1..3 && value in 0..9999 && phrase.isNotBlank()) Alias(phrase, key, value) else null
            }
        }.getOrDefault(emptyList())
        aliases = parsed + userAliases
        byKeyAndValue = aliases.groupBy { it.key to it.value }.mapValues { (_, v) -> v.map { it.phrase }.distinct() }
        byKeyAndPhrase = aliases.groupBy { it.key to it.phrase }.mapValues { (_, values) -> values.map { it.value }.toSet() }
    }

    val total: Int get() = aliases.size
    fun countForKey(key: Int): Int = aliases.count { it.key == key }
    /** Returns a value only when the exact phrase has one unambiguous mapping. */
    fun valueFor(key: Int, phrase: String): Int? = byKeyAndPhrase[key to VoiskCommandEngine.normalize(phrase)]
        ?.singleOrNull()

    /** All built-in values for an exact phrase; multiple values are a source ambiguity. */
    fun builtInValuesFor(key: Int, phrase: String): Set<Int> = builtInAliases.asSequence()
        .filter { it.key == key && it.phrase == VoiskCommandEngine.normalize(phrase) }
        .map { it.value }.toSet()

    /** Legacy singular accessor; ambiguous source phrases deliberately return null. */
    fun builtInValueFor(key: Int, phrase: String): Int? = builtInValuesFor(key, phrase).singleOrNull()

    /** Number of exact built-in phrase collisions with more than one numeric value. */
    fun builtInCollisionCount(): Int = builtInAliases.groupBy { it.key to it.phrase }
        .values.count { group -> group.map { it.value }.distinct().size > 1 }
    fun phrasesFor(key: Int, value: Int): List<String> = byKeyAndValue[key to value].orEmpty()

    /**
     * Finds the most specific key aliases occurring as whole token-prefix sequences.
     * VOISK stores stems (for example "откр"), so a token-prefix comparison is
     * intentional. Ties with different numeric values are preserved as ambiguity.
     */
    fun matchingValues(key: Int, text: String): Set<Int> {
        val words = VoiskCommandEngine.normalize(text).split(' ').filter { it.isNotBlank() }
        if (words.isEmpty()) return emptySet()
        val matches = aliases.asSequence().filter { it.key == key }.mapNotNull { alias ->
            val parts = alias.phrase.split(' ').filter { it.isNotBlank() }
            if (parts.isEmpty() || parts.size > words.size) return@mapNotNull null
            val found = (0..words.size - parts.size).any { start ->
                parts.indices.all { offset -> words[start + offset].startsWith(parts[offset]) }
            }
            if (found) Triple(alias.value, parts.size, alias.phrase.length) else null
        }.toList()
        if (matches.isEmpty()) return emptySet()
        val best = matches.maxOf { it.second * 1000 + it.third }
        return matches.filter { it.second * 1000 + it.third == best }.map { it.first }.toSet()
    }
}
