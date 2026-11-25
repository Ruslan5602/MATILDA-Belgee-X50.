
package com.jarvis.belgee

import android.content.Context
import android.content.Intent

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

    fun execute(match: VoiskCommandEngine.Match): DispatchResult? {
        // Проверяем все коды до отправки команд.
        // Если хотя бы один код неизвестен, ничего не отправляем.
        val actions = match.actionCodes.map { code ->
            actionFor(code) ?: return null
        }

        if (actions.isEmpty()) return null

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
                "Команда отправлена в Lunaris"
            }
        )
    }

    private fun actionFor(code: String): CarAction? {

        // ЛЮК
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

        // ШТОРКА ПАНОРАМЫ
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

        // ОКНА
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
        }

        if (window != null) {
            return CarAction(
                ACTION_WINDOW,
                mapOf(
                    "windowId" to window.first,
                    "value" to window.second
                )
            )
        }

        // ОБОГРЕВ РУЛЯ
        when (code) {
            "33" -> return CarAction(ACTION_WHEELHEAT_ENABLE)
            "35" -> return CarAction(ACTION_WHEELHEAT_DISABLE)
        }

        // ОБОГРЕВ ФОРСУНОК
        when (code) {
            "43" -> return CarAction(ACTION_NOZZLEHEAT_ENABLE)
            "45" -> return CarAction(ACTION_NOZZLEHEAT_DISABLE)
        }

        // ОБОГРЕВ ЛОБОВОГО СТЕКЛА / ДВОРНИКОВ
        when (code) {
            "53" -> return CarAction(ACTION_WINDSHIELDHEAT_ENABLE)
            "55" -> return CarAction(ACTION_WINDSHIELDHEAT_DISABLE)
        }

        // ОБОГРЕВ ЗАДНЕГО СТЕКЛА И ЗЕРКАЛ
        when (code) {
            "63" -> return CarAction(ACTION_DEFROSTREAR_ENABLE)
            "65" -> return CarAction(ACTION_DEFROSTREAR_DISABLE)
        }

        // ОБДУВ ЛОБОВОГО СТЕКЛА
        when (code) {
            "143" -> return CarAction(ACTION_DEFROSTFRONT_ENABLE)
            "145" -> return CarAction(ACTION_DEFROSTFRONT_DISABLE)
        }

        // ДНЕВНЫЕ ХОДОВЫЕ ОГНИ
        when (code) {
            "975" -> return CarAction(ACTION_DRL_ENABLE)
            "973" -> return CarAction(ACTION_DRL_DISABLE)
        }

        // ТОЧНАЯ ТЕМПЕРАТУРА
        val temperature = when (code) {
            "917" -> 17
            "920" -> 20
            "923" -> 23
            "926" -> 26
            "929" -> 29
            "932" -> 32
            else -> null
        }

        if (temperature != null) {
            return CarAction(
                ACTION_CLIMATE_TEMP,
                mapOf("value" to temperature)
            )
        }

        // Неизвестные команды не отправляем.
        return null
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

        private const val ACTION_CLIMATE_TEMP =
            "ru.mark99.carapp.func.climat.temp"

        private const val ACTION_WHEELHEAT_ENABLE =
            "ru.mark99.carapp.func.wheelheat.enable"

        private const val ACTION_WHEELHEAT_DISABLE =
            "ru.mark99.carapp.func.wheelheat.disable"

        private const val ACTION_NOZZLEHEAT_ENABLE =
            "ru.mark99.carapp.func.nozzleheat.enable"

        private const val ACTION_NOZZLEHEAT_DISABLE =
            "ru.mark99.carapp.func.nozzleheat.disable"

        private const val ACTION_WINDSHIELDHEAT_ENABLE =
            "ru.mark99.carapp.func.windshieldheat.enable"

        private const val ACTION_WINDSHIELDHEAT_DISABLE =
            "ru.mark99.carapp.func.windshieldheat.disable"

        private const val ACTION_DEFROSTREAR_ENABLE =
            "ru.mark99.carapp.func.defrostrear.enable"

        private const val ACTION_DEFROSTREAR_DISABLE =
            "ru.mark99.carapp.func.defrostrear.disable"

        private const val ACTION_DEFROSTFRONT_ENABLE =
            "ru.mark99.carapp.func.defrostfront.enable"

        private const val ACTION_DEFROSTFRONT_DISABLE =
            "ru.mark99.carapp.func.defrostfront.disable"

        private const val ACTION_DRL_ENABLE =
            "ru.mark99.carapp.func.drl.enable"

        private const val ACTION_DRL_DISABLE =
            "ru.mark99.carapp.func.drl.disable"
    }
}
