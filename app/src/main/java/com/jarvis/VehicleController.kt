
package com.jarvis.belgee

data class VehicleCommand(
    val phrase: String,
    val normalizedPhrase: String,
    val category: String,
    val code: String,
    val action: String,
    val actionCodes: List<Int>
)

enum class CapabilityStatus {
    DISCOVERED,
    SUPPORTED,
    DISPATCH_TESTED,
    PHYSICALLY_VERIFIED,
    FEEDBACK_VERIFIED
}

data class VehicleCapability(
    val featureId: String,
    val displayName: String,
    val status: CapabilityStatus,
    val adapterId: String? = null,
    val description: String = ""
)

class VehicleCapabilities {

    private val capabilities =
        LinkedHashMap<String, VehicleCapability>()

    @Synchronized
    fun register(capability: VehicleCapability) {
        capabilities[capability.featureId] = capability
    }

    @Synchronized
    fun get(featureId: String): VehicleCapability? {
        return capabilities[featureId]
    }

    @Synchronized
    fun getAll(): List<VehicleCapability> {
        return capabilities.values.toList()
    }

    @Synchronized
    fun updateStatus(
        featureId: String,
        status: CapabilityStatus,
        description: String? = null
    ): Boolean {
        val current = capabilities[featureId] ?: return false

        capabilities[featureId] = current.copy(
            status = status,
            description = description ?: current.description
        )

        return true
    }

    @Synchronized
    fun isAvailable(featureId: String): Boolean {
        return capabilities.containsKey(featureId)
    }
}

enum class VehicleCommandStatus {
    SENT,
    UNSUPPORTED,
    REJECTED,
    FAILED
}

data class VehicleCommandResult(
    val status: VehicleCommandStatus,
    val sentCount: Int = 0,
    val description: String = "",
    val controllerId: String = ""
)

interface VehicleController {

    val controllerId: String

    fun cancelPending() {
        // По умолчанию контроллер не имеет отложенных команд.
    }

    fun canHandle(command: VehicleCommand): Boolean

    fun execute(command: VehicleCommand): VehicleCommandResult
}
