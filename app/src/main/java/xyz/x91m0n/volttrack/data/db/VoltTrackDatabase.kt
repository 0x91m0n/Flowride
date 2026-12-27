package xyz.x91m0n.volttrack.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        RideEntity::class,
        TrackPointEntity::class,
        MaintenanceItemEntity::class,
        ScooterProfileEntity::class,
        PrivacyZoneEntity::class,
        FreezeZoneEntity::class,
        RideTrackPlayEntity::class,
        RideIncidentEntity::class
    ],
    version = 13,
    exportSchema = true
)
abstract class VoltTrackDatabase : RoomDatabase() {
    abstract fun rideDao(): RideDao
    abstract fun maintenanceDao(): MaintenanceDao
    abstract fun scooterProfileDao(): ScooterProfileDao
    abstract fun privacyZoneDao(): PrivacyZoneDao
    abstract fun freezeZoneDao(): FreezeZoneDao
    abstract fun incidentDao(): IncidentDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE rides ADD COLUMN matchedTrackJson TEXT")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `ride_track_plays` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `rideId` INTEGER NOT NULL,
                        `title` TEXT NOT NULL,
                        `artist` TEXT NOT NULL,
                        `album` TEXT NOT NULL,
                        `packageName` TEXT NOT NULL,
                        `startedAtMs` INTEGER NOT NULL,
                        `latitude` REAL,
                        `longitude` REAL,
                        FOREIGN KEY(`rideId`) REFERENCES `rides`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_ride_track_plays_rideId_startedAtMs` ON `ride_track_plays` (`rideId`, `startedAtMs`)"
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Rides: heart rate & elevation loss
                db.execSQL("ALTER TABLE rides ADD COLUMN elevationLossMeters REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE rides ADD COLUMN avgHeartRateBpm INTEGER")
                db.execSQL("ALTER TABLE rides ADD COLUMN maxHeartRateBpm INTEGER")

                // Track points: per-point heart rate
                db.execSQL("ALTER TABLE track_points ADD COLUMN heartRateBpm INTEGER")

                // Ride track plays: exact listened seconds
                db.execSQL("ALTER TABLE ride_track_plays ADD COLUMN listenedSeconds INTEGER NOT NULL DEFAULT 0")

                // Scooter profile: theme, visibility toggles, music skip filter, BLE HR sensor
                db.execSQL("ALTER TABLE scooter_profile ADD COLUMN themeId TEXT NOT NULL DEFAULT 'slate'")
                db.execSQL("ALTER TABLE scooter_profile ADD COLUMN showBatteryMetrics INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE scooter_profile ADD COLUMN showDevMockButton INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE scooter_profile ADD COLUMN minTrackListenSec INTEGER NOT NULL DEFAULT 15")
                db.execSQL("ALTER TABLE scooter_profile ADD COLUMN hrSensorAddress TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE scooter_profile ADD COLUMN hrSensorName TEXT NOT NULL DEFAULT ''")

                // Privacy zones: independent start/end trimming toggles
                db.execSQL("ALTER TABLE privacy_zones ADD COLUMN trimStart INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE privacy_zones ADD COLUMN trimEnd INTEGER NOT NULL DEFAULT 1")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE scooter_profile ADD COLUMN autoLaunchMiFitness INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE rides ADD COLUMN title TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE rides ADD COLUMN notes TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE scooter_profile ADD COLUMN dashStyleId TEXT NOT NULL DEFAULT 'arc_sport'")
                db.execSQL("ALTER TABLE scooter_profile ADD COLUMN dashMaxSpeedKmh REAL NOT NULL DEFAULT 65.0")
                db.execSQL("ALTER TABLE scooter_profile ADD COLUMN speedWarningKmh REAL NOT NULL DEFAULT 0.0")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE scooter_profile ADD COLUMN enable3dBuildings INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE scooter_profile ADD COLUMN showTrafficLayer INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE scooter_profile ADD COLUMN tomtomApiKey TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE scooter_profile ADD COLUMN enableFestiveSnow INTEGER NOT NULL DEFAULT 1")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE scooter_profile ADD COLUMN debugModeEnabled INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE scooter_profile ADD COLUMN pinnedHudActions TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE scooter_profile ADD COLUMN riderMarkerStyleId TEXT NOT NULL DEFAULT 'scooter'")
                db.execSQL("ALTER TABLE scooter_profile ADD COLUMN riderMarkerPulse INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE scooter_profile ADD COLUMN customMarkerPath TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE scooter_profile ADD COLUMN enableMotionEffects INTEGER NOT NULL DEFAULT 1")
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE scooter_profile ADD COLUMN compactPinnedHud INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE scooter_profile ADD COLUMN autoMapDayNight INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE scooter_profile ADD COLUMN dayMapStyleId TEXT NOT NULL DEFAULT 'openfreemap_bright'")
                db.execSQL("ALTER TABLE scooter_profile ADD COLUMN nightMapStyleId TEXT NOT NULL DEFAULT 'openfreemap_dark'")
                db.execSQL("ALTER TABLE scooter_profile ADD COLUMN trafficProviderId TEXT NOT NULL DEFAULT 'osm'")
                db.execSQL("ALTER TABLE scooter_profile ADD COLUMN customTrafficTileUrl TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE scooter_profile ADD COLUMN yandexWeatherApiKey TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE scooter_profile ADD COLUMN mapEngineId TEXT NOT NULL DEFAULT 'maplibre'")
                db.execSQL("ALTER TABLE scooter_profile ADD COLUMN yandexMapKitApiKey TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `freeze_zones` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `latitude` REAL NOT NULL,
                        `longitude` REAL NOT NULL,
                        `radiusMeters` REAL NOT NULL,
                        `enabled` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("ALTER TABLE rides ADD COLUMN avgRoughnessRms REAL")
                db.execSQL("ALTER TABLE rides ADD COLUMN maxShockG REAL")
                db.execSQL("ALTER TABLE rides ADD COLUMN impactCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE rides ADD COLUMN maxLeanAngleDeg REAL")
                db.execSQL("ALTER TABLE track_points ADD COLUMN roughnessRms REAL")
                db.execSQL("ALTER TABLE track_points ADD COLUMN leanAngleDeg REAL")
                db.execSQL("ALTER TABLE track_points ADD COLUMN peakShockG REAL")
                db.execSQL("ALTER TABLE scooter_profile ADD COLUMN phoneMountMode TEXT NOT NULL DEFAULT 'pocket'")
            }
        }

        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE scooter_profile ADD COLUMN roughnessCalibrationScale REAL NOT NULL DEFAULT 1.0")
                db.execSQL("ALTER TABLE scooter_profile ADD COLUMN roughnessCalibrated INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE scooter_profile ADD COLUMN heatmapStyleMode TEXT NOT NULL DEFAULT 'thermal'")
                db.execSQL("ALTER TABLE scooter_profile ADD COLUMN graphicsPresetId TEXT NOT NULL DEFAULT 'balanced'")
                db.execSQL("ALTER TABLE scooter_profile ADD COLUMN buildings3dMinZoom REAL NOT NULL DEFAULT 13.5")
                db.execSQL("ALTER TABLE scooter_profile ADD COLUMN showHouseNumbers INTEGER NOT NULL DEFAULT 1")
            }
        }

        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE scooter_profile ADD COLUMN hidePrivacyZonesOnMap INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE scooter_profile ADD COLUMN crashDetectionEnabled INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE scooter_profile ADD COLUMN crashDetectionSensitivity TEXT NOT NULL DEFAULT 'medium'")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `ride_incidents` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `rideId` INTEGER,
                        `timestampMs` INTEGER NOT NULL,
                        `latitude` REAL NOT NULL,
                        `longitude` REAL NOT NULL,
                        `type` TEXT NOT NULL,
                        `severity` INTEGER NOT NULL,
                        `peakG` REAL,
                        `speedBeforeKmh` REAL,
                        `speedAfterKmh` REAL,
                        `isAutoDetected` INTEGER NOT NULL,
                        `confirmed` INTEGER NOT NULL,
                        `notes` TEXT NOT NULL,
                        FOREIGN KEY(`rideId`) REFERENCES `rides`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_ride_incidents_rideId_timestampMs` ON `ride_incidents` (`rideId`, `timestampMs`)"
                )
            }
        }

        @Volatile
        private var INSTANCE: VoltTrackDatabase? = null

        fun getInstance(context: Context): VoltTrackDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    VoltTrackDatabase::class.java,
                    "volttrack.db"
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7,
                        MIGRATION_7_8,
                        MIGRATION_8_9,
                        MIGRATION_9_10,
                        MIGRATION_10_11,
                        MIGRATION_11_12,
                        MIGRATION_12_13
                    )
                    .addCallback(object : Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            super.onCreate(db)
                            CoroutineScope(Dispatchers.IO).launch {
                                val instance = getInstance(context)
                                seedDefaults(instance)
                            }
                        }
                    })
                    .build()
                    .also { INSTANCE = it }
            }
        }

        suspend fun seedDefaults(db: VoltTrackDatabase) {
            if (db.scooterProfileDao().getProfile() == null) {
                db.scooterProfileDao().upsert(ScooterProfileEntity())
            }
            if (db.maintenanceDao().count() == 0) {
                db.maintenanceDao().insertAll(
                    listOf(
                        MaintenanceItemEntity(
                            name = "Тормозные колодки",
                            intervalKm = 800.0,
                            lastServiceOdometerKm = 0.0,
                            notifyThresholdKm = 80.0,
                            notes = "Проверка толщины накладок и регулировка калипера"
                        ),
                        MaintenanceItemEntity(
                            name = "Протяжка и тормоза",
                            intervalKm = 500.0,
                            lastServiceOdometerKm = 0.0,
                            notifyThresholdKm = 50.0,
                            notes = "Фиксатор руля, ось, роторы"
                        ),
                        MaintenanceItemEntity(
                            name = "Подшипники колес",
                            intervalKm = 2000.0,
                            lastServiceOdometerKm = 0.0,
                            notifyThresholdKm = 150.0,
                            notes = "Люфт, шум, смазка"
                        ),
                        MaintenanceItemEntity(
                            name = "Герметизация деки",
                            intervalKm = 3000.0,
                            lastServiceOdometerKm = 0.0,
                            notifyThresholdKm = 200.0,
                            notes = "Контроль швов перед сезоном дождей"
                        ),
                        MaintenanceItemEntity(
                            name = "Покрышки",
                            intervalKm = 2500.0,
                            lastServiceOdometerKm = 0.0,
                            notifyThresholdKm = 200.0,
                            notes = "Протектор, давление 3.2-3.5 bar"
                        )
                    )
                )
            }
        }
    }
}
