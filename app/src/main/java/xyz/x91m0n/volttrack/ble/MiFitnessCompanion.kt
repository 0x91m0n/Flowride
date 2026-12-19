package xyz.x91m0n.volttrack.ble

import android.content.Context
import android.content.Intent

object MiFitnessCompanion {
    const val MI_FITNESS_PACKAGE = "com.xiaomi.wearable"
    const val ACTION_COMMON_SPORT = "com.xiaomi.fitness.sport.activity.COMMON_SPORT"

    data class LaunchResult(
        val launched: Boolean,
        val message: String
    )

    fun isInstalled(context: Context): Boolean {
        return runCatching {
            context.packageManager.getPackageInfo(MI_FITNESS_PACKAGE, 0)
            true
        }.getOrDefault(false)
    }

    fun launchWorkout(context: Context): LaunchResult {
        if (!isInstalled(context)) {
            return LaunchResult(
                launched = false,
                message = "Приложение Mi Fitness не установлено"
            )
        }

        val sportIntent = Intent(ACTION_COMMON_SPORT).apply {
            setPackage(MI_FITNESS_PACKAGE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (runCatching { context.startActivity(sportIntent) }.isSuccess) {
            return LaunchResult(
                launched = true,
                message = "Открыт экран тренировки Mi Fitness"
            )
        }

        val launchIntent = context.packageManager.getLaunchIntentForPackage(MI_FITNESS_PACKAGE)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (launchIntent != null && runCatching { context.startActivity(launchIntent) }.isSuccess) {
            return LaunchResult(
                launched = true,
                message = "Открыт Mi Fitness — запустите велотренировку"
            )
        }

        return LaunchResult(
            launched = false,
            message = "Не удалось открыть Mi Fitness"
        )
    }
}
