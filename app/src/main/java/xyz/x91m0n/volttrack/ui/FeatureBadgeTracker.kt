package xyz.x91m0n.volttrack.ui

import android.content.Context

object FeatureBadgeTracker {
    private const val PREFS_NAME = "flowride_seen_features"
    private const val KEY_SEEN = "seen_ids"

    const val GRAPHICS_PRESETS = "v18_graphics_preset"
    const val HEATMAP_THERMAL = "v18_heatmap_freq"
    const val ODOMETER_SYNC = "v18_odometer"
    const val SUSPENSION_CALIBRATION = "v18_suspension_cal"
    const val FREEZE_ZONES = "v18_freeze_zones"
    const val IMU_MOUNT_MODE = "v18_imu_mode"
    const val CRASH_DETECTION = "v19_crash_detection"
    const val PRIVACY_MAP_HIDE = "v19_privacy_map_hide"
    const val MUSIC_PRO = "v19_music_pro"

    fun loadSeen(context: Context): Set<String> =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getStringSet(KEY_SEEN, emptySet())
            ?.toSet()
            ?: emptySet()

    fun markSeen(context: Context, featureId: String): Set<String> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val next = (prefs.getStringSet(KEY_SEEN, emptySet())?.toMutableSet() ?: mutableSetOf())
        next.add(featureId)
        prefs.edit().putStringSet(KEY_SEEN, next).apply()
        return next.toSet()
    }
}
