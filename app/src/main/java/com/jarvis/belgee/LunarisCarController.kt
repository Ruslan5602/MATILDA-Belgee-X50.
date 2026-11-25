
package com.jarvis.belgee

import android.content.Context
import android.content.Intent

/**
 * Передача поддерживаемых команд VOISK в LunarisApp.
 *
 * Важно:
 * отправка Broadcast означает передачу команды Android,
 * но не подтверждает фактическое движение механизмов автомобиля.
 */
class LunarisCarController(context: Context) {

    private val appContext = context.applicationContext

    data class DispatchResult(
        val sent: Int,
        val description: String
    )

    private data class CarAction(
        val action: String,
        val intExtras: Map<String, Int> = emptyMap()
    )

    /**
     * Сначала проверяются все коды.
     * Если хотя бы один код неизвестен, ничего не отправляется.
     */
    fun execute(
        match: VoiskCommandEngine.Match
    ): DispatchResult? {

        val codes = match.actionCodes

        if (codes.isEmpty()) return null

        val actions = codes.map { code ->
            actionFor(code.toString()) ?: return null
        }

        actions.forEach { command ->
            val intent = Intent(command.action).apply {
                setPackage(LUNARIS_PACKAGE)

                command.intExtras.forEach { (key, value) ->
                    putExtra(key, value)
                }
            }

            appContext.sendBroadcast(intent)
        }

        return DispatchResult(
            sent = actions.size,
            description = match.action.ifBlank {
                "Команда передана в Lunaris"
            }
        )
    }

    private fun actionFor(code: String): CarAction? {

        // Люк: 0 — закрыт, 1 — открыт, 2 — проветривание.
        when (code) {
            "12" -> return CarAction(
                ACTION_SUNROOF_STATE,
                mapOf("state" to 0)
            )

            "21" -> return CarAction(
                ACTION_SUNROOF_STATE,
                mapOf("state" to 2)
            )

            "11" -> return CarAction(
                ACTION_SUNROOF_STATE,
                mapOf("state" to 1)
            )
        }

        // Шторка люка.
        when (code) {
            "102" -> return CarAction(
                ACTION_ROLLSHADE,
                mapOf("value" to 0)
            )

            "1010" -> return CarAction(
                ACTION_ROLLSHADE,
                mapOf("value" to 10)
            )

            "1025" -> return CarAction(
                ACTION_ROLLSHADE,
                mapOf("value" to 25)
            )

            "1050" -> return CarAction(
                ACTION_ROLLSHADE,
                mapOf("value" to 50)
            )

            "101" -> return CarAction(
                ACTION_ROLLSHADE,
                mapOf("value" to 100)
            )
        }

        // Положение люка в процентах.
        when (code) {
            "9010" -> return CarAction(
                ACTION_SUNROOF,
                mapOf("value" to 10)
            )

            "9025" -> return CarAction(
                ACTION_SUNROOF,
                mapOf("value" to 25)
            )

            "9050" -> return CarAction(
                ACTION_SUNROOF,
                mapOf("value" to 50)
            )
        }

        // Стеклоподъёмники.
        // windowId: идентификатор окна.
        // value: положение в процентах.

        val window = when (code) {

            "500" -> 0 to 0
            "510" -> 0 to 10
            "525" -> 0 to 25
            "550" -> 0 to 50
            "599" -> 0 to 100

            "600" -> 1 to 0
            "610" -> 1 to 10
            "625" -> 1 to 25
            "650" -> 1 to 50
            "699" -> 1 to 100

            "700" -> 2 to 0
            "710" -> 2 to 10
            "725" -> 2 to 25
            "750" -> 2 to 50
            "799" -> 2 to 100

            "800" -> 3 to 0
            "810" -> 3 to 10
            "825" -> 3 to 25
            "850" -> 3 to 50
            "899" -> 3 to 100

            else -> null
        } ?: return null

        return CarAction(
            action = ACTION_WINDOW,
            intExtras = mapOf(
                "windowId" to window.first,
                "value" to window.second
            )
        )
    }

    companion object {

        private const val LUNARIS_PACKAGE =
            "ru.mark99.carapp"

        private const val ACTION_WINDOW =
            "ru.mark99.carapp.func.window"

        private const val ACTION_SUNROOF =
            "ru.mark99.carapp.func.sunroof"

        private const val ACTION_SUNROOF_STATE =
            "ru.mark99.carapp.func.sunroof.state"

        private const val ACTION_ROLLSHADE =
            "ru.mark99.carapp.func.rollshade"
    }
}
