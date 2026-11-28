
package com.jarvis.belgee

import android.content.Context
import android.content.Intent
import android.provider.Settings
import kotlin.math.roundToInt

/**
 * Передача команд VOISK в LunarisApp.
 *
 * Отправка Broadcast подтверждает только передачу сигнала Android.
 * Она не подтверждает физическое исполнение команды автомобилем.
 */
class LunarisCarController(context: Context) {

    private val appContext = context.applicationContext

    data class DispatchResult(
        val sent: Int,
        val description: String
    )

    private data class CarAction(
        val action: String,
        val intExtras: Map<String, Int> = emptyMap(),
        val floatExtras: Map<String, Float> = emptyMap()
    )

    /**
     * Сначала формируются и проверяются все действия.
     * Если хотя бы один код неизвестен, ничего не отправляется.
     */
    fun execute(match: VoiskCommandEngine.Match): DispatchResult? {
        val codes = match.actionCodes
        if (codes.isEmpty()) return null

        val actions = mutableListOf<CarAction>()

        for (code in codes) {
            val mapped = actionsFor(code.toString()) ?: return null
            actions.addAll(mapped)
        }

        if (actions.isEmpty()) return null

        actions.forEach { command ->
            val intent = Intent(command.action).apply {
                setPackage(LUNARIS_PACKAGE)

                command.intExtras.forEach { (key, value) ->
                    putExtra(key, value)
                }

                command.floatExtras.forEach { (key, value) ->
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

    private fun actionsFor(code: String): List<CarAction>? {

        fun one(
            action: String,
            extras: Map<String, Int> = emptyMap()
        ) = listOf(CarAction(action, extras))

        fun climate(name: String, enabled: Int) =
            one(
                "$CLIMAT.$name",
                mapOf("enabled" to enabled)
            )

        fun heater(name: String, enabled: Boolean) =
            one(
                "$FUNC.$name.${if (enabled) "enable" else "disable"}"
            )

        // Окна: windowId 0 — водитель, 1 — пассажир,
        // 2 — заднее левое, 3 — заднее правое.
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
            return one(
                ACTION_WINDOW,
                mapOf(
                    "windowId" to window.first,
                    "value" to window.second
                )
            )
        }

        // Люк.
        when (code) {
            "12" -> return one(
                ACTION_SUNROOF_STATE,
                mapOf("state" to 0)
            )

            "21" -> return one(
                ACTION_SUNROOF_STATE,
                mapOf("state" to 2)
            )

            "11" -> return one(
                ACTION_SUNROOF_STATE,
                mapOf("state" to 1)
            )

            "9010" -> return one(
                ACTION_SUNROOF,
                mapOf("value" to 10)
            )

            "9025" -> return one(
                ACTION_SUNROOF,
                mapOf("value" to 25)
            )

            "9050" -> return one(
                ACTION_SUNROOF,
                mapOf("value" to 50)
            )
        }

        // Солнцезащитная шторка.
        when (code) {
            "102" -> return one(
                ACTION_ROLLSHADE,
                mapOf("value" to 0)
            )

            "1010" -> return one(
                ACTION_ROLLSHADE,
                mapOf("value" to 10)
            )

            "1025" -> return one(
                ACTION_ROLLSHADE,
                mapOf("value" to 25)
            )

            "1050" -> return one(
                ACTION_ROLLSHADE,
                mapOf("value" to 50)
            )

            "101" -> return one(
                ACTION_ROLLSHADE,
                mapOf("value" to 100)
            )
        }

        // Подогрев руля.
        when (code) {
            "33" -> return heater("wheelheat", false)
            "35" -> return heater("wheelheat", true)
        }

        // Подогрев форсунок.
        when (code) {
            "43" -> return heater("nozzleheat", false)
            "45" -> return heater("nozzleheat", true)
        }

        // Подогрев зоны дворников.
        when (code) {
            "53" -> return heater("windshieldheat", false)
            "55" -> return heater("windshieldheat", true)
        }

        // Обогрев заднего стекла и зеркал.
        when (code) {
            "63" -> return heater("defrostrear", false)
            "65" -> return heater("defrostrear", true)
        }

        // Все четыре документированных внешних подогрева.
        when (code) {
            "73" -> return listOf(
                heater("wheelheat", false).first(),
                heater("nozzleheat", false).first(),
                heater("windshieldheat", false).first(),
                heater("defrostrear", false).first()
            )

            "75" -> return listOf(
                heater("wheelheat", true).first(),
                heater("nozzleheat", true).first(),
                heater("windshieldheat", true).first(),
                heater("defrostrear", true).first()
            )
        }

        // Дефрост переднего стекла.
        when (code) {
            "143" -> return heater("defrostfront", false)
            "145" -> return heater("defrostfront", true)
        }

        // Климатическая установка.
        when (code) {
            "113" -> return climate("state", 0)
            "115" -> return climate("state", 1)

            "123" -> return climate("auto", 0)
            "125" -> return climate("auto", 1)

            "133" -> return climate("cycle", 0)
            "135" -> return climate("cycle", 1)

            "293" -> return climate("ac", 0)
            "295" -> return climate("ac", 1)

            "303" -> return climate("ac_max", 0)
            "305" -> return climate("ac_max", 1)
        }

        // Свежий воздух = выключенная рециркуляция.
        // Проветривание и свежий воздух используют один механизм.
        when (code) {
            "93" -> return climate("cycle", 1)
            "95", "405" -> return climate("cycle", 0)
        }

        // Направление обдува.
        val flowMode = when (code) {
            "175" -> 0 // Лобовое стекло
            "165" -> 1 // Лицо
            "155" -> 2 // Ноги
            "365" -> 3 // Лицо + ноги
            "185" -> 5 // Стекло + ноги
            else -> null
        }

        if (flowMode != null) {
            return one(
                "$CLIMAT.flow_mode",
                mapOf("value" to flowMode)
            )
        }

        // Скорость вентилятора 1–8.
        val fanSpeed = when (code) {
            "215" -> 1
            "225" -> 2
            "235" -> 3
            "245" -> 4
            "255" -> 5
            "265" -> 6
            "275" -> 7
            "285" -> 8
            else -> null
        }

        if (fanSpeed != null) {
            return one(
                "$CLIMAT.fan_speed",
                mapOf("value" to fanSpeed)
            )
        }

        // Точная температура.
        val exactTemperature = when (code) {
            "917" -> 17f
            "920" -> 20f
            "923" -> 23f
            "926" -> 26f
            "929" -> 29f
            "932" -> 32f
            else -> null
        }

        if (exactTemperature != null) {
            return temperatureAction(exactTemperature)
        }

        // Изменение температуры относительно текущего значения.
        val temperatureDelta = when (code) {
            "956" -> 0.5f
            "957" -> -0.5f
            "316" -> 1f
            "317" -> -1f
            "326" -> 2f
            "327" -> -2f
            "336" -> 4f
            "337" -> -4f
            else -> null
        }

        if (temperatureDelta != null) {
            val current = readCurrentTemperature() ?: return null
            val updated = (current + temperatureDelta)
                .coerceIn(17f, 32f)

            val rounded = (updated * 2f).roundToInt() / 2f
            return temperatureAction(rounded)
        }

        // Подогрев сидений.
        // posId: 1 — водитель, 4 — пассажир.
        // value: 0 — выкл, 1 — минимум, 2 — средний, 3 — максимум.
        when (code) {
            "380" -> return seatHeat(1, 0)
            "381" -> return seatHeat(1, 1)
            "382" -> return seatHeat(1, 2)
            "383" -> return seatHeat(1, 3)

            "390" -> return seatHeat(4, 0)
            "391" -> return seatHeat(4, 1)
            "392" -> return seatHeat(4, 2)
            "393" -> return seatHeat(4, 3)
        }

        // Дневные ходовые огни.
        when (code) {
            "973" -> return heater("drl", false)
            "975" -> return heater("drl", true)
        }

        // Неизвестные коды, в том числе ячейки приложений
        // 1001–1005, не отправляются в Lunaris.
        return null
    }

    private fun seatHeat(posId: Int, value: Int): List<CarAction> {
        return listOf(
            CarAction(
                ACTION_SEAT_HEAT,
                mapOf(
                    "posId" to posId,
                    "value" to value
                )
            )
        )
    }

    private fun temperatureAction(value: Float): List<CarAction> {
        return listOf(
            CarAction(
                ACTION_CLIMAT_TEMP,
                floatExtras = mapOf("value" to value)
            )
        )
    }

    private fun readCurrentTemperature(): Float? {
        return try {
            val value = Settings.Global.getFloat(
                appContext.contentResolver,
                KEY_CURRENT_TEMPERATURE,
                Float.NaN
            )

            if (value.isFinite() && value in 17f..32f) {
                value
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private const val LUNARIS_PACKAGE = "ru.mark99.carapp"

        private const val FUNC = "ru.mark99.carapp.func"
        private const val CLIMAT = "$FUNC.climat"

        private const val ACTION_WINDOW =
            "$FUNC.window"

        private const val ACTION_SUNROOF =
            "$FUNC.sunroof"

        private const val ACTION_SUNROOF_STATE =
            "$FUNC.sunroof.state"

        private const val ACTION_ROLLSHADE =
            "$FUNC.rollshade"

        private const val ACTION_SEAT_HEAT =
            "$CLIMAT.seatheat"

        private const val ACTION_CLIMAT_TEMP =
            "$CLIMAT.temp"

        private const val KEY_CURRENT_TEMPERATURE =
            "ru.mark99.prop.climat.current_temp"
    }
}
