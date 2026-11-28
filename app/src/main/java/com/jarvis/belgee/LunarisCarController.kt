
package com.jarvis.belgee

import android.content.Context
import android.content.Intent
import android.provider.Settings
import kotlin.math.roundToInt

class LunarisCarController(context: Context) {

    private val appContext = context.applicationContext

    data class DispatchResult(
        val sent: Int,
        val description: String
    )

    private data class CarAction(
        val intentAction: String,
        val extras: Map<String, Any> = emptyMap()
    )

    companion object {
        private const val LUNARIS_PACKAGE = "ru.mark99.carapp"
        private const val FUNC = "ru.mark99.carapp.func"
        private const val CLIMAT = "$FUNC.climat"
        private const val CURRENT_TEMP_KEY =
            "ru.mark99.prop.climat.current_temp"
    }

    /**
     * Отправляет команду Lunaris.
     *
     * Отправка broadcast означает только передачу сигнала.
     * Она не подтверждает физическое выполнение команды автомобилем.
     */
    fun execute(match: VoiskCommandEngine.Match): DispatchResult? {
        val codes = match.actionCodes.ifEmpty {
            match.code
                .split("+")
                .mapNotNull { it.trim().toIntOrNull() }
        }

        if (codes.isEmpty()) return null

        val actions = mutableListOf<CarAction>()

        for (code in codes) {
            val mapped = actionsFor(code) ?: return null
            actions.addAll(mapped)
        }

        if (actions.isEmpty()) return null

        var sent = 0

        return try {
            for (action in actions) {
                val intent = Intent(action.intentAction).apply {
                    setPackage(LUNARIS_PACKAGE)

                    action.extras.forEach { (key, value) ->
                        when (value) {
                            is Int -> putExtra(key, value)
                            is Float -> putExtra(key, value)
                            is Long -> putExtra(key, value)
                            is String -> putExtra(key, value)
                            is Boolean -> putExtra(key, value)
                        }
                    }
                }

                appContext.sendBroadcast(intent)
                sent++
            }

            DispatchResult(
                sent = sent,
                description = "Сигнал передан Lunaris: $sent"
            )
        } catch (e: Exception) {
            DispatchResult(
                sent = sent,
                description = if (sent > 0) {
                    "Передано сигналов: $sent. Ошибка: ${e.message}"
                } else {
                    "Не удалось передать сигнал Lunaris: ${e.message}"
                }
            )
        }
    }

    private fun actionsFor(code: Int): List<CarAction>? {

        // Окна: 0 — водитель, 1 — пассажир,
        // 2 — заднее левое, 3 — заднее правое.

        windowAction(code, 0)?.let { return listOf(it) }
        windowAction(code, 1)?.let { return listOf(it) }
        windowAction(code, 2)?.let { return listOf(it) }
        windowAction(code, 3)?.let { return listOf(it) }

        // Люк.

        when (code) {
            11 -> return listOf(
                action("$FUNC.sunroof.state", "state" to 1)
            )

            12 -> return listOf(
                action("$FUNC.sunroof.state", "state" to 0)
            )

            21 -> return listOf(
                action("$FUNC.sunroof.state", "state" to 2)
            )

            9010 -> return listOf(
                action("$FUNC.sunroof", "value" to 10)
            )

            9025 -> return listOf(
                action("$FUNC.sunroof", "value" to 25)
            )

            9050 -> return listOf(
                action("$FUNC.sunroof", "value" to 50)
            )
        }

        // Солнцезащитная шторка.

        when (code) {
            101 -> return listOf(
                action("$FUNC.rollshade", "value" to 100)
            )

            102 -> return listOf(
                action("$FUNC.rollshade", "value" to 0)
            )

            1010 -> return listOf(
                action("$FUNC.rollshade", "value" to 10)
            )

            1025 -> return listOf(
                action("$FUNC.rollshade", "value" to 25)
            )

            1050 -> return listOf(
                action("$FUNC.rollshade", "value" to 50)
            )
        }

        // Отдельные обогревы.

        when (code) {
            33 -> return listOf(heater("wheelheat", false))
            35 -> return listOf(heater("wheelheat", true))

            43 -> return listOf(heater("nozzleheat", false))
            45 -> return listOf(heater("nozzleheat", true))

            53 -> return listOf(heater("windshieldheat", false))
            55 -> return listOf(heater("windshieldheat", true))

            63 -> return listOf(heater("defrostrear", false))
            65 -> return listOf(heater("defrostrear", true))

            // Все поддерживаемые дополнительные обогревы.
            // Обогрев сидений управляется отдельными командами.

            73 -> return listOf(
                heater("wheelheat", false),
                heater("nozzleheat", false),
                heater("windshieldheat", false),
                heater("defrostrear", false)
            )

            75 -> return listOf(
                heater("wheelheat", true),
                heater("nozzleheat", true),
                heater("windshieldheat", true),
                heater("defrostrear", true)
            )
        }

        // Свежий воздух / рециркуляция.
        // 93 — выключить свежий воздух,
        // 95 и 405 — включить свежий воздух.

        when (code) {
            93 -> return listOf(
                climateAction("cycle", true)
            )

            95, 405 -> return listOf(
                climateAction("cycle", false)
            )
        }

        // Общий климат.

        when (code) {
            113 -> return listOf(climateAction("state", false))
            115 -> return listOf(climateAction("state", true))

            123 -> return listOf(climateAction("auto", false))
            125 -> return listOf(climateAction("auto", true))

            133 -> return listOf(climateAction("cycle", false))
            135 -> return listOf(climateAction("cycle", true))

            293 -> return listOf(climateAction("ac", false))
            295 -> return listOf(climateAction("ac", true))

            303 -> return listOf(climateAction("ac_max", false))
            305 -> return listOf(climateAction("ac_max", true))
        }

        // Обдув лобового стекла.

        when (code) {
            143 -> return listOf(
                heater("defrostfront", false)
            )

            145 -> return listOf(
                heater("defrostfront", true)
            )
        }

        // Направление воздушного потока.
        // 0 — стекло, 1 — лицо, 2 — ноги,
        // 3 — лицо + ноги, 5 — стекло + ноги.

        val flowMode = when (code) {
            175 -> 0
            165 -> 1
            155 -> 2
            365 -> 3
            185 -> 5
            else -> null
        }

        if (flowMode != null) {
            return listOf(
                action(
                    "$CLIMAT.flow_mode",
                    "value" to flowMode
                )
            )
        }

        // Скорость вентилятора: уровни 1–8.

        if (code in 215..285 && (code - 215) % 10 == 0) {
            val level = (code - 215) / 10 + 1

            if (level in 1..8) {
                return listOf(
                    action(
                        "$CLIMAT.fan_speed",
                        "value" to level
                    )
                )
            }
        }

        // Изменение температуры относительно текущей.

        val temperatureDelta = when (code) {
            316 -> 1.0f
            317 -> -1.0f

            326 -> 2.0f
            327 -> -2.0f

            336 -> 4.0f
            337 -> -4.0f

            956 -> 0.5f
            957 -> -0.5f

            else -> null
        }

        if (temperatureDelta != null) {
            return relativeTemperatureAction(temperatureDelta)
        }

        // Установка конкретной температуры.

        val absoluteTemperature = when (code) {
            917 -> 17.0f
            920 -> 20.0f
            923 -> 23.0f
            926 -> 26.0f
            929 -> 29.0f
            932 -> 32.0f
            else -> null
        }

        if (absoluteTemperature != null) {
            return listOf(
                action(
                    "$CLIMAT.temp",
                    "value" to absoluteTemperature
                )
            )
        }

        // Обогрев водительского сиденья.

        when (code) {
            380 -> return listOf(seatHeat(posId = 1, level = 0))
            381 -> return listOf(seatHeat(posId = 1, level = 1))
            382 -> return listOf(seatHeat(posId = 1, level = 2))
            383 -> return listOf(seatHeat(posId = 1, level = 3))
        }

        // Обогрев пассажирского сиденья.

        when (code) {
            390 -> return listOf(seatHeat(posId = 4, level = 0))
            391 -> return listOf(seatHeat(posId = 4, level = 1))
            392 -> return listOf(seatHeat(posId = 4, level = 2))
            393 -> return listOf(seatHeat(posId = 4, level = 3))
        }

        // Дневные ходовые огни.

        when (code) {
            973 -> return listOf(
                action("$FUNC.drl.disable")
            )

            975 -> return listOf(
                action("$FUNC.drl.enable")
            )
        }

        // Неизвестные коды не отправляем.

        return null
    }

    private fun windowAction(
        code: Int,
        windowId: Int
    ): CarAction? {

        val value = when (windowId) {
            0 -> when (code) {
                500 -> 0
                510 -> 10
                525 -> 25
                550 -> 50
                599 -> 100
                else -> null
            }

            1 -> when (code) {
                600 -> 0
                610 -> 10
                625 -> 25
                650 -> 50
                699 -> 100
                else -> null
            }

            2 -> when (code) {
                700 -> 0
                710 -> 10
                725 -> 25
                750 -> 50
                799 -> 100
                else -> null
            }

            3 -> when (code) {
                800 -> 0
                810 -> 10
                825 -> 25
                850 -> 50
                899 -> 100
                else -> null
            }

            else -> null
        } ?: return null

        return action(
            "$FUNC.window",
            "windowId" to windowId,
            "value" to value
        )
    }

    private fun relativeTemperatureAction(
        delta: Float
    ): List<CarAction>? {

        val current = Settings.Global.getFloat(
            appContext.contentResolver,
            CURRENT_TEMP_KEY,
            Float.NaN
        )

        // Если текущая температура недоступна,
        // не отправляем приблизительную команду.

        if (current.isNaN() || current < 17.0f || current > 32.0f) {
            return null
        }

        val target = (current + delta)
            .coerceIn(17.0f, 32.0f)

        val rounded = (target * 2f).roundToInt() / 2f

        return listOf(
            action(
                "$CLIMAT.temp",
                "value" to rounded
            )
        )
    }

    private fun seatHeat(
        posId: Int,
        level: Int
    ): CarAction {
        return action(
            "$CLIMAT.seatheat",
            "posId" to posId,
            "value" to level
        )
    }

    private fun heater(
        name: String,
        enabled: Boolean
    ): CarAction {
        val operation = if (enabled) "enable" else "disable"

        return action("$FUNC.$name.$operation")
    }

    private fun climateAction(
        name: String,
        enabled: Boolean
    ): CarAction {
        return action(
            "$CLIMAT.$name",
            "enabled" to if (enabled) 1 else 0
        )
    }

    private fun action(
        intentAction: String,
        vararg extras: Pair<String, Any>
    ): CarAction {
        return CarAction(
            intentAction = intentAction,
            extras = extras.toMap()
        )
    }
}
