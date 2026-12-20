package xyz.x91m0n.volttrack.domain

import xyz.x91m0n.volttrack.domain.model.WeatherSnapshot
import java.util.Locale

enum class RoadSurfaceLevel(val badge: String, val shortTag: String) {
    BLACK_ICE("ГОЛОЛЕДИЦА", "Лёд"),
    SLIPPERY("СНЕГ / НАЛЕДЬ", "Снег/лёд"),
    WET("МОКРО", "Мокро"),
    HIGH_WIND("СИЛЬНЫЙ ВЕТЕР", "Ветер"),
    DRY("СУХО", "Сухо")
}

data class RoadConditionAssessment(
    val level: RoadSurfaceLevel,
    val title: String,
    val summary: String,
    val measuredFactors: String,
    val maintenanceNote: String,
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
        val surfaceTemp = snapshot.surfaceTempC
        val humidity = snapshot.humidityPercent ?: 60
        val dew = snapshot.dewPointC ?: (temp - 5.0)
        val precip = snapshot.precipitationMm
        val snowNow = snapshot.snowfallCm
        val snowDepth = snapshot.snowDepthCm
        val snow24h = snapshot.snowfall24hCm
        val gusts = snapshot.windGustsKmh ?: snapshot.windSpeedKmh
        val code = snapshot.weatherCode
        val coldBattery = temp <= 2.0

        val isFreezingPrecip = code in freezingPrecipCodes
        val isSnowNow = code in snowCodes || snowNow >= 0.1
        val hasSnowpack = snowDepth >= 1.5 || snow24h >= 1.0
        val isRain = code in rainCodes || precip > 0.1
        val nearDewFreezing = temp <= 1.5 && (humidity >= 80 || (temp - dew) <= 1.8)
        val surfaceFreezing = surfaceTemp != null && surfaceTemp <= 0.5

        val level: RoadSurfaceLevel
        val title: String
        val summary: String
        val maintenanceNote: String
        val tips = mutableListOf<String>()

        when {
            isFreezingPrecip || snapshot.hadFreezeThaw24h || (temp in -4.0..1.5 && (isRain || nearDewFreezing || (surfaceFreezing && hasSnowpack))) -> {
                level = RoadSurfaceLevel.BLACK_ICE
                title = "Погодный риск гололедицы"
                summary = if (snapshot.hadFreezeThaw24h) {
                    "За последние 24 часа температура переходила через 0°C при наличии влаги/снега. На обработанных реагентами дорогах может быть чисто, но на плитке, во дворах и на мостах вероятен лёд."
                } else {
                    "Переохлаждённые осадки или высокая влажность около 0°C. На посыпанных магистралях асфальт обычно держит, а в тени, на разметке и плитке высок риск чёрного льда."
                }
                maintenanceNote = "Оценка по метеоданным без учёта работы коммунальных служб и реагентов."
                tips += "Избегайте резкого переднего торможения и глубоких наклонов в поворотах"
                tips += "Особая осторожность на плитке, люках, мостах и во дворах"
            }
            hasSnowpack || isSnowNow || (temp < -4.0 && precip > 0.05) -> {
                level = RoadSurfaceLevel.SLIPPERY
                title = "Зимнее покрытие (зависит от уборки)"
                val depthText = if (snowDepth >= 1.0) {
                    String.format(Locale.US, "~%.0f см снежного покрова", snowDepth)
                } else if (snow24h >= 0.5) {
                    String.format(Locale.US, "+%.1f см снега за 24ч", snow24h)
                } else {
                    "свежий снегопад"
                }
                summary = "По данным моделей сейчас $depthText. Чищенные дороги с реагентами могут быть мокрыми и проходимыми, а нерасчищенные тротуары и дворы — в каше или накате."
                maintenanceNote = "Фактическое состояние зависит от уборки улиц и обработки реагентами."
                tips += "Выбирайте расчищенные маршруты, держите плавный газ и увеличенную дистанцию"
                tips += "Тормозите плавно механическими тормозами заранее — без резких нажатий"
            }
            temp < 0.0 -> {
                level = RoadSurfaceLevel.SLIPPERY
                title = "Мороз без осадков"
                summary = "Сухой мороз: на сухом или обработанном асфальте сцепление обычно нормальное, но в тени, на плитке и у воды возможны локальные участки наледи."
                maintenanceNote = "Оценка по метеоданным; локальная наледь зависит от уборки и дренажа."
                tips += "Снижайте скорость на затенённой плитке и съездах с мостов"
            }
            isRain -> {
                level = RoadSurfaceLevel.WET
                title = "Мокрый асфальт"
                summary = "Увеличенный тормозной путь и скольжение на разметке, плитке и рельсах."
                maintenanceNote = "Учитывайте лужи и грязь на неочищенных обочинах."
                tips += "Защитите контроллер и порт зарядки от брызг"
                tips += "Повороты проходите шире и на пониженной скорости"
            }
            gusts >= 35.0 || snapshot.windSpeedKmh >= 26.0 -> {
                level = RoadSurfaceLevel.HIGH_WIND
                title = "Сильный ветер"
                summary = "Порывы до ${gusts.toInt()} км/ч могут сносить на открытых участках."
                maintenanceNote = "Проверено по скорости и порывам ветра."
                tips += "Крепче держите руль на мостах, набережных и выездах из дворов"
            }
            else -> {
                level = RoadSurfaceLevel.DRY
                title = "Хорошие условия"
                summary = "Погодных предпосылок для скользкого покрытия не зафиксировано."
                maintenanceNote = "Оценка по метеоданным (не учитывает поливальные машины и песок)."
                tips += "Отличная погода для поездки — не забывайте свет и экип"
            }
        }

        if (temp <= 0.0) {
            tips += "В мороз (${temp.toInt()}°C) отключите или минимизируйте рекуперацию: зарядный ток на холоде вызывает литий-плейтинг, деградацию и риск возгорания АКБ"
        }
        if (coldBattery) {
            tips += "Мороз (${temp.toInt()}°C): токоотдача и реальный пробег аккумулятора снижаются"
            tips += "После зимней поездки дайте аккумулятору согреться до комнатной температуры перед зарядкой"
        }
        if ((snapshot.visibilityMeters ?: 10_000.0) < 1000.0) {
            tips += "Низкая видимость — включите фару и габариты"
        }

        val measuredFactors = buildList {
            add("${temp.toInt()}°C")
            if (snowDepth >= 0.5) {
                add(String.format(Locale.US, "покров %.0f см", snowDepth))
            }
            if (snow24h >= 0.2) {
                add(String.format(Locale.US, "за 24ч +%.1f см", snow24h))
            } else if (snowNow > 0.0) {
                add(String.format(Locale.US, "снег %.1f см/ч", snowNow))
            } else if (precip > 0.0) {
                add(String.format(Locale.US, "осадки %.1f мм", precip))
            }
            if (snapshot.hadFreezeThaw24h) add("переход через 0°C")
            surfaceTemp?.let { add(String.format(Locale.US, "земля %.1f°C", it)) }
            snapshot.humidityPercent?.let { add("влажн. $it%") }
            if (gusts >= 25.0) add("порывы ${gusts.toInt()} км/ч")
        }.joinToString(" · ")

        return RoadConditionAssessment(
            level = level,
            title = title,
            summary = summary,
            measuredFactors = measuredFactors,
            maintenanceNote = maintenanceNote,
            batteryColdWarning = coldBattery,
            tips = tips
        )
    }
}
