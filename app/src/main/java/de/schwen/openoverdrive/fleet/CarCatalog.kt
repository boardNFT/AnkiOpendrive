package de.schwen.openoverdrive.fleet

import androidx.compose.ui.graphics.Color

enum class VehicleClass { CAR, TRUCK }

/** Static info about each Overdrive vehicle model, keyed by the model id the car advertises. */
data class CarModel(
    val id: Int,
    val name: String,
    val series: String,
    val color: Color,
    val accent: Color,
    val vehicleClass: VehicleClass = VehicleClass.CAR,
)

object CarCatalog {
    private val models = listOf(
        CarModel(1, "Kourai", "Drive", Color(0xFFFFD23F), Color(0xFF2B2B2B)),
        CarModel(2, "Boson", "Drive", Color(0xFF9AA5B1), Color(0xFF3B82F6)),
        CarModel(3, "Rho", "Drive", Color(0xFFFF7A1A), Color(0xFF1F2937)),
        CarModel(4, "Katal", "Drive", Color(0xFFE11D48), Color(0xFF111827)),
        CarModel(5, "Corax", "Drive", Color(0xFF6B7280), Color(0xFFF59E0B)),
        CarModel(6, "Hadion", "Drive", Color(0xFFF97316), Color(0xFFFDE68A)),
        CarModel(7, "Spektrix", "Drive", Color(0xFFA855F7), Color(0xFFF0ABFC)),
        CarModel(8, "Groundshock", "Overdrive", Color(0xFF1F7BFF), Color(0xFF00F4FF)),
        CarModel(9, "Skull", "Overdrive", Color(0xFFFF2F00), Color(0xFFE5E5E5)),
        CarModel(10, "Thermo", "Overdrive", Color(0xFFFF5A1F), Color(0xFFFFD800)),
        CarModel(11, "Nuke", "Overdrive", Color(0xFFA0FF00), Color(0xFF3A3D3F)),
        CarModel(12, "Guardian", "Overdrive", Color(0xFF6BD4FF), Color(0xFFE8F8FF)),
        CarModel(14, "Big Bang", "Overdrive", Color(0xFF7FA86A), Color(0xFFFFBC44)),
        CarModel(15, "Freewheel", "Supertruck", Color(0xFFC7FF00), Color(0xFFBCEEFF), VehicleClass.TRUCK),
        CarModel(16, "X52", "Supertruck", Color(0xFFEE0000), Color(0xFFEEEEEE), VehicleClass.TRUCK),
        CarModel(17, "X52 Ice", "Supertruck", Color(0xFF3B9BE0), Color(0xFFFFFFFF), VehicleClass.TRUCK),
        CarModel(18, "Mammoth", "Supertruck", Color(0xFF08EBF5), Color(0xFFD5EFFF), VehicleClass.TRUCK),
        CarModel(19, "Dynamo", "Overdrive", Color(0xFFE0182A), Color(0xFFDADADA)),
        CarModel(20, "Ghost", "Overdrive", Color(0xFFE676FF), Color(0xFF3C3C44)),
    ).associateBy { it.id }

    fun byId(id: Int?): CarModel? = id?.let { models[it] }

    /** Fallback colors for unknown cars, picked stably from the address. */
    fun fallbackColor(address: String): Color {
        val palette = listOf(0xFF22D3EE, 0xFFF43F7F, 0xFFFBBF24, 0xFF34D399, 0xFFA78BFA)
        return Color(palette[(address.hashCode() and 0x7fffffff) % palette.size])
    }
}
