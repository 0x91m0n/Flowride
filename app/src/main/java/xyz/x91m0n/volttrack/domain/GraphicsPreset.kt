package xyz.x91m0n.volttrack.domain

enum class GraphicsPreset(
    val id: String,
    val label: String,
    val subtitle: String,
    val enable3d: Boolean,
    val minZoom3d: Float,
    val motionEffects: Boolean,
    val houseNumbers: Boolean,
    val festiveSnow: Boolean
) {
    POTATO(
        id = "potato",
        label = "Эконом",
        subtitle = "Для слабых телефонов",
        enable3d = false,
        minZoom3d = 15.5f,
        motionEffects = false,
        houseNumbers = false,
        festiveSnow = false
    ),
    BALANCED(
        id = "balanced",
        label = "Баланс",
        subtitle = "3D с 13.5x · эффекты",
        enable3d = true,
        minZoom3d = 13.5f,
        motionEffects = true,
        houseNumbers = true,
        festiveSnow = true
    ),
    ULTRA(
        id = "ultra",
        label = "Ультра 3D",
        subtitle = "3D издалека (11.5x)",
        enable3d = true,
        minZoom3d = 11.5f,
        motionEffects = true,
        houseNumbers = true,
        festiveSnow = true
    ),
    CUSTOM(
        id = "custom",
        label = "Свой",
        subtitle = "Ручной порог 3D",
        enable3d = true,
        minZoom3d = 13.5f,
        motionEffects = true,
        houseNumbers = true,
        festiveSnow = true
    );

    companion object {
        fun fromId(id: String): GraphicsPreset =
            entries.firstOrNull { it.id == id } ?: BALANCED
    }
}
