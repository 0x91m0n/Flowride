package xyz.x91m0n.volttrack.map

import android.content.Context
import com.yandex.mapkit.MapKitFactory

sealed interface YandexInitState {
    data object Ready : YandexInitState
    data object NoApiKey : YandexInitState
    data object RestartRequired : YandexInitState
    data class Failed(val message: String) : YandexInitState
}

/**
 * Process-safe singleton guarding Yandex MapKit initialization.
 * MapKitFactory.setApiKey() must never be called with an empty string or called twice in one process.
 */
object YandexMapKitHolder {
    @Volatile
    private var initializedKey: String? = null

    fun ensureInitialized(context: Context, apiKey: String): YandexInitState {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return YandexInitState.NoApiKey
        }
        val current = initializedKey
        if (current != null) {
            return if (current == cleanKey) YandexInitState.Ready else YandexInitState.RestartRequired
        }
        return synchronized(this) {
            val recheck = initializedKey
            if (recheck != null) {
                if (recheck == cleanKey) YandexInitState.Ready else YandexInitState.RestartRequired
            } else {
                runCatching {
                    MapKitFactory.setLocale("ru_RU")
                    MapKitFactory.setApiKey(cleanKey)
                    MapKitFactory.initialize(context.applicationContext)
                    initializedKey = cleanKey
                    YandexInitState.Ready
                }.getOrElse { err ->
                    YandexInitState.Failed(err.localizedMessage ?: "Ошибка инициализации Yandex MapKit")
                }
            }
        }
    }
}
