package xyz.x91m0n.volttrack.domain

import xyz.x91m0n.volttrack.domain.model.WeatherSnapshot
import java.util.Locale

enum class RoadSurfaceLevel(val badge: String, val shortTag: String) {
    BLACK_ICE("ГОЛОЛЁД", "Лёд"),
    SLIPPERY("СКОЛЬЗКО", "Снег/лёд"),
    WET("МОКРО", "Мокро"),
    HIGH_WIND("СИЛЬНЫЙ ВЕТЕР", "Ветер"),
    DRY("СУХО", "Сухо")
}

data class RoadConditionAssessment(
    val level: RoadSurfaceLevel,
    val title: String,
    val summary: String,
    val measuredFactors: String,
    val batteryColdWarning: Boolean,
    val tips: List<String>
)

object RoadSafetyAnalyzer {

    private val freezingPrecipCodes = setOf(56, 57, 66, 67)
    private val snowCodes = setOf(71, 73, 75, 77, 85, 86)
    private val rainCodes = setOf(51, 53, 55, 61, 63, 65, 80, 81, 82, 95, 96, 99)

    fun windDirectionLabel(deg: Double): String {
        val norm = ((deg % 360.0) + 360.0) % 360.0
        val dirs = listOf("С", "СВ", "В", "ЮВ", "Ю", "ЮЗ", "З", "СЗ")
        val idx = (((norm + 22.5) / 45.0).toInt()) % 8
        return dirs[idx]
    }

    fun hpaToMmHg(hpa: Double): Int = (hpa * 0.750062).toInt()

    fun analyze(snapshot: WeatherSnapshot): RoadConditionAssessment {
        val temp = snapshot.tempC
        val humidity = snapshot.humidityPercent ?: 60
        val dew = snapshot.dewPointC ?: (temp - 5.0)
        val precip = snapshot.precipitationMm
        val snow = snapshot.snowfallCm
        val gusts = snapshot.windGustsKmh ?: snapshot.windSpeedKmh
        val code = snapshot.weatherCode
        val coldBattery = temp <= 2.0

        val isFreezingPrecip = code in freezingPrecipCodes
        val isSnow = code in snowCodes || snow > 0.05
        val isRain = code in rainCodes || precip > 0.1
        val nearDewFreezing = temp <= 1.5 && (humidity >= 80 || (temp - dew) <= 1.8)

        val level: RoadSurfaceLevel
        val title: String
        val summary: String
        val tips = mutableListOf<String>()

        when {
            isFreezingPrecip || (temp in -4.0..1.5 && (isRain || nearDewFreezing)) -> {
                level = RoadSurfaceLevel.BLACK_ICE
                title = "Высокий риск гололёда"
                summary = "Замерзающая влага на асфальте может образовать незаметный чёрный лёд."
                tips += "Избегайте резкого торможения передним тормозом и наклонов в поворотах"
                tips += "На разметке, люках и плитке сцепление минимально"
            }
            temp < -4.0 && (isSnow || precip > 0.05 || humidity >= 85) -> {
                level = RoadSurfaceLevel.SLIPPERY
                title = "Скользко / укатанный снег"
                summary = "Зимнее покрытие: возможны наледь, снежная каша и заносы."
                tips += "Снизьте крейсерскую скорость и держите увеличенную дистанцию"
                tips += "Тормозите плавно обоими тормозами и рекуперацией"
            }
            temp < 0.0 -> {
                level = RoadSurfaceLevel.SLIPPERY
                title = "Морозное покрытие"
                summary = "Сухой мороз, но в тени, на мостах и у воды возможны участки наледи."
                tips += "Будьте внимательны на мостах, плитке и в тенистых дворах"
            }
            isRain -> {
                level = RoadSurfaceLevel.WET
                title = "Мокрый асфальт"
                summary = "Увеличенный тормозной путь и риск скольжения на рельсах/разметке."
                tips += "Защитите контроллер и порт зарядки от брызг из-под колёс"
                tips += "Повороты проходите шире и на пониженной скорости"
            }
            gusts >= 35.0 || snapshot.windSpeedKmh >= 26.0 -> {
                level = RoadSurfaceLevel.HIGH_WIND
                title = "Сильный ветер"
                summary = "Порывы до ${gusts.toInt()} км/ч могут сносить на открытых участках."
                tips += "Крепче держите руль на мостах, набережных и выездах из дворов"
            }
            else -> {
                level = RoadSurfaceLevel.DRY
                title = "Хорошие условия"
                summary = "Покрытие предположительно сухое, погодных рисков не зафиксировано."
                tips += "Отличная погода для поездки — не забывайте свет и экип"
            }
        }

        if (coldBattery) {
            tips += "Мороз (${temp.toInt()}°C): запас хода аккумулятора заметно снижается на холоде"
        }
        if ((snapshot.visibilityMeters ?: 10_000.0) < 1000.0) {
            tips += "Низкая видимость — включите фару и габариты"
        }

        val measuredFactors = buildList {
            add("${temp.toInt()}°C")
            if (snow > 0.0) add(String.format(Locale.US, "снег %.1f см", snow))
            else if (precip > 0.0) add(String.format(Locale.US, "осадки %.1f мм", precip))
            snapshot.humidityPercent?.let { add("влажн. $it%") }
            snapshot.dewPointC?.let { add(String.format(Locale.US, "роса %.1f°C", it)) }
            if (gusts >= 25.0) add("порывы ${gusts.toInt()} км/ч")
        }.joinToString(" · ")

        return RoadConditionAssessment(
            level = level,
            title = title,
            summary = summary,
            measuredFactors = measuredFactors,
            batteryColdWarning = coldBattery,
            tips = tips
        )
    }
}
