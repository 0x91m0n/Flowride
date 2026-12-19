package xyz.x91m0n.volttrack.map

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.maplibre.android.MapLibre
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.offline.OfflineManager
import org.maplibre.android.offline.OfflineRegion
import org.maplibre.android.offline.OfflineRegionError
import org.maplibre.android.offline.OfflineRegionStatus
import org.maplibre.android.offline.OfflineTilePyramidRegionDefinition
import kotlin.math.cos

data class OfflineRegionSummary(
    val id: Long,
    val name: String,
    val styleUrl: String,
    val completedResources: Long,
    val requiredResources: Long,
    val completedBytes: Long,
    val isComplete: Boolean
)

data class OfflineDownloadProgress(
    val regionName: String,
    val percent: Int,
    val downloadedMb: Double
)

data class OfflineMapUiState(
    val regions: List<OfflineRegionSummary> = emptyList(),
    val activeDownload: OfflineDownloadProgress? = null,
    val lastError: String? = null
)

class OfflineMapManager(context: Context) {

    @Serializable
    private data class RegionMeta(
        val name: String,
        val radiusKm: Double = 5.0
    )

    private val appContext = context.applicationContext
    private val json = Json { ignoreUnknownKeys = true }

    private val offlineManager: OfflineManager by lazy {
        MapLibre.getInstance(appContext)
        OfflineManager.getInstance(appContext).apply {
            setOfflineMapboxTileCountLimit(15_000L)
        }
    }

    private val _uiState = MutableStateFlow(OfflineMapUiState())
    val uiState: StateFlow<OfflineMapUiState> = _uiState.asStateFlow()

    fun refreshRegions() {
        offlineManager.listOfflineRegions(object : OfflineManager.ListOfflineRegionsCallback {
            override fun onList(offlineRegions: Array<OfflineRegion>?) {
                val list = offlineRegions?.toList().orEmpty()
                if (list.isEmpty()) {
                    _uiState.update { it.copy(regions = emptyList()) }
                    return
                }
                val summaries = mutableListOf<OfflineRegionSummary>()
                var remaining = list.size
                list.forEach { region ->
                    val meta = decodeMeta(region.metadata)
                    val styleUrl = (region.definition as? OfflineTilePyramidRegionDefinition)?.styleURL ?: ""
                    region.getStatus(object : OfflineRegion.OfflineRegionStatusCallback {
                        override fun onStatus(status: OfflineRegionStatus?) {
                            synchronized(summaries) {
                                summaries.add(
                                    OfflineRegionSummary(
                                        id = region.id,
                                        name = meta.name,
                                        styleUrl = styleUrl,
                                        completedResources = status?.completedResourceCount ?: 0L,
                                        requiredResources = status?.requiredResourceCount ?: 0L,
                                        completedBytes = status?.completedResourceSize ?: 0L,
                                        isComplete = status?.isComplete ?: false
                                    )
                                )
                                remaining--
                                if (remaining <= 0) {
                                    _uiState.update { it.copy(regions = summaries.sortedByDescending { r -> r.id }) }
                                }
                            }
                        }

                        override fun onError(error: String?) {
                            synchronized(summaries) {
                                remaining--
                                if (remaining <= 0) {
                                    _uiState.update { it.copy(regions = summaries.sortedByDescending { r -> r.id }) }
                                }
                            }
                        }
                    })
                }
            }

            override fun onError(error: String) {
                _uiState.update { it.copy(lastError = error) }
            }
        })
    }

    fun downloadAround(
        name: String,
        centerLat: Double,
        centerLng: Double,
        radiusKm: Double,
        styleUrl: String,
        pixelRatio: Float
    ) {
        if (_uiState.value.activeDownload != null) return

        val latDelta = radiusKm / 111.0
        val cosLat = cos(Math.toRadians(centerLat)).coerceAtLeast(0.2)
        val lngDelta = radiusKm / (111.0 * cosLat)

        val bounds = LatLngBounds.Builder()
            .include(LatLng((centerLat - latDelta).coerceAtLeast(-85.0), centerLng - lngDelta))
            .include(LatLng((centerLat + latDelta).coerceAtMost(85.0), centerLng + lngDelta))
            .build()

        // z10..z14.5 vector tiles overzoom cleanly down to z18+ while keeping file size compact (~15-60 MB)
        val definition = OfflineTilePyramidRegionDefinition(
            styleUrl,
            bounds,
            10.0,
            14.5,
            pixelRatio
        )

        val metaBytes = json.encodeToString(RegionMeta.serializer(), RegionMeta(name, radiusKm))
            .toByteArray(Charsets.UTF_8)

        _uiState.update {
            it.copy(
                activeDownload = OfflineDownloadProgress(name, 0, 0.0),
                lastError = null
            )
        }

        offlineManager.createOfflineRegion(
            definition,
            metaBytes,
            object : OfflineManager.CreateOfflineRegionCallback {
                override fun onCreate(offlineRegion: OfflineRegion) {
                    offlineRegion.setObserver(object : OfflineRegion.OfflineRegionObserver {
                        override fun onStatusChanged(status: OfflineRegionStatus) {
                            val req = status.requiredResourceCount.coerceAtLeast(1L)
                            val pct = ((status.completedResourceCount * 100.0) / req).toInt().coerceIn(0, 100)
                            val mb = status.completedResourceSize / (1024.0 * 1024.0)
                            if (status.isComplete) {
                                offlineRegion.setDownloadState(OfflineRegion.STATE_INACTIVE)
                                offlineRegion.setObserver(null)
                                _uiState.update { it.copy(activeDownload = null, lastError = null) }
                                refreshRegions()
                            } else {
                                _uiState.update {
                                    it.copy(activeDownload = OfflineDownloadProgress(name, pct, mb))
                                }
                            }
                        }

                        override fun onError(error: OfflineRegionError) {
                            _uiState.update { it.copy(lastError = error.message) }
                        }

                        override fun mapboxTileCountLimitExceeded(limit: Long) {
                            offlineRegion.setDownloadState(OfflineRegion.STATE_INACTIVE)
                            _uiState.update {
                                it.copy(
                                    activeDownload = null,
                                    lastError = "Превышен лимит тайлов ($limit)"
                                )
                            }
                        }
                    })
                    offlineRegion.setDownloadState(OfflineRegion.STATE_ACTIVE)
                }

                override fun onError(error: String) {
                    _uiState.update { it.copy(activeDownload = null, lastError = error) }
                }
            }
        )
    }

    fun deleteRegion(regionId: Long) {
        offlineManager.listOfflineRegions(object : OfflineManager.ListOfflineRegionsCallback {
            override fun onList(offlineRegions: Array<OfflineRegion>?) {
                val target = offlineRegions?.firstOrNull { it.id == regionId } ?: return
                target.delete(object : OfflineRegion.OfflineRegionDeleteCallback {
                    override fun onDelete() {
                        refreshRegions()
                    }

                    override fun onError(error: String) {
                        _uiState.update { it.copy(lastError = error) }
                    }
                })
            }

            override fun onError(error: String) {
                _uiState.update { it.copy(lastError = error) }
            }
        })
    }

    private fun decodeMeta(bytes: ByteArray?): RegionMeta {
        if (bytes == null || bytes.isEmpty()) return RegionMeta("Офлайн-область")
        return runCatching {
            json.decodeFromString(RegionMeta.serializer(), bytes.toString(Charsets.UTF_8))
        }.getOrDefault(RegionMeta("Офлайн-область"))
    }
}
