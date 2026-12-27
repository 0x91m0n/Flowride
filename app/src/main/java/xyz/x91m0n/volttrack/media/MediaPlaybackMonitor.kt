package xyz.x91m0n.volttrack.media

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.SystemClock
import android.provider.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class MediaSessionSummary(
    val packageName: String,
    val appLabel: String,
    val title: String,
    val isPlaying: Boolean
)

data class NowPlayingState(
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val packageName: String = "",
    val sourceAppLabel: String = "",
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1f,
    val positionUpdateElapsedMs: Long = 0L,
    val albumArt: Bitmap? = null,
    val accentColorInt: Int? = null,
    val volumeLevel: Int = 0,
    val maxVolume: Int = 15,
    val isMuted: Boolean = false,
    val availableSessions: List<MediaSessionSummary> = emptyList(),
    val listenedSeconds: Int = 0,
    val isCommittedToRide: Boolean = false,
    val remainingSkipFilterSec: Int? = null,
    val hasListenerAccess: Boolean = false
) {
    val hasTrack: Boolean get() = title.isNotBlank()

    fun currentEstimatedPositionMs(nowElapsedMs: Long = SystemClock.elapsedRealtime()): Long {
        if (!isPlaying || positionUpdateElapsedMs <= 0L) return positionMs.coerceAtLeast(0L)
        val dt = (nowElapsedMs - positionUpdateElapsedMs).coerceAtLeast(0L)
        val est = positionMs + (dt * playbackSpeed).toLong()
        return if (durationMs > 0L) est.coerceIn(0L, durationMs) else est.coerceAtLeast(0L)
    }
}

sealed interface TrackPlayRecordEvent {
    data class CommitTrack(
        val key: String,
        val title: String,
        val artist: String,
        val album: String,
        val packageName: String,
        val startedAtMs: Long,
        val listenedSeconds: Int
    ) : TrackPlayRecordEvent

    data class UpdateDuration(
        val key: String,
        val listenedSeconds: Int
    ) : TrackPlayRecordEvent
}

data class MediaSessionCandidate(
    val packageName: String,
    val title: String,
    val playbackState: Int,
    val durationMs: Long
)

/**
 * Pure Kotlin selector that ignores Nothing widgets / system launchers / stopped sessions
 * and keeps the user's paused local music player pinned instead of jumping to another session.
 */
object MediaSessionSelector {
    private val ignoredPrefixes = listOf(
        "com.nothing.",
        "com.android.launcher",
        "com.google.android.apps.nexuslauncher"
    )

    private val ignoredExact = setOf(
        "com.android.systemui",
        "com.google.android.googlequicksearchbox",
        "com.android.bluetooth",
        "xyz.x91m0n.volttrack"
    )

    fun isIgnoredPackage(packageName: String): Boolean {
        val pkg = packageName.trim().lowercase()
        if (pkg.isEmpty()) return true
        if (pkg in ignoredExact) return true
        return ignoredPrefixes.any { pkg.startsWith(it) }
    }

    fun isEligibleSession(candidate: MediaSessionCandidate): Boolean {
        if (isIgnoredPackage(candidate.packageName)) return false
        if (candidate.title.isBlank()) return false
        return when (candidate.playbackState) {
            PlaybackState.STATE_PLAYING,
            PlaybackState.STATE_PAUSED,
            PlaybackState.STATE_BUFFERING,
            PlaybackState.STATE_CONNECTING,
            PlaybackState.STATE_FAST_FORWARDING,
            PlaybackState.STATE_REWINDING,
            PlaybackState.STATE_SKIPPING_TO_NEXT,
            PlaybackState.STATE_SKIPPING_TO_PREVIOUS,
            PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM -> true
            else -> false
        }
    }

    fun selectBestIndex(
        candidates: List<MediaSessionCandidate>,
        lastPlayingPackage: String?
    ): Int {
        // 1. Prefer actively playing eligible session
        val playingIdx = candidates.indexOfFirst {
            isEligibleSession(it) && it.playbackState == PlaybackState.STATE_PLAYING
        }
        if (playingIdx >= 0) return playingIdx

        // 2. Keep last playing local player pinned while paused/buffering so widgets never hijack
        if (!lastPlayingPackage.isNullOrBlank()) {
            val samePkgIdx = candidates.indexOfFirst {
                isEligibleSession(it) && it.packageName == lastPlayingPackage
            }
            if (samePkgIdx >= 0) return samePkgIdx
        }

        // 3. Prefer a paused real audio track with known duration > 0
        val withDurationIdx = candidates.indexOfFirst {
            isEligibleSession(it) && it.durationMs > 0L
        }
        if (withDurationIdx >= 0) return withDurationIdx

        // 4. Fallback to any eligible non-ignored session (e.g. paused local player with durationMs == 0)
        return candidates.indexOfFirst { isEligibleSession(it) }
    }
}

/**
 * Pure Kotlin filter that counts real playing time and ignores tracks skipped
 * faster than [minListenMs] (default 15s, configurable 5..30s).
 */
class TrackListenFilter(
    private var minListenMs: Long = 15_000L
) {
    data class Candidate(
        val key: String,
        val title: String,
        val artist: String,
        val album: String,
        val packageName: String,
        val startedAtMs: Long,
        var accumulatedPlayMs: Long = 0L,
        var isPlaying: Boolean = false,
        var lastTickWallMs: Long = 0L,
        var committed: Boolean = false,
        var lastReportedSec: Int = 0
    )

    private var active: Candidate? = null

    fun setMinListenSeconds(seconds: Int) {
        minListenMs = seconds.coerceIn(5, 60) * 1000L
    }

    fun getMinListenSeconds(): Int = (minListenMs / 1000L).toInt()

    fun getActiveCandidateSnapshot(): Candidate? = active?.copy()

    fun getRemainingSecondsToCommit(): Int? {
        val cur = active ?: return null
        if (cur.committed) return 0
        val remMs = (minListenMs - cur.accumulatedPlayMs).coerceAtLeast(0L)
        return ((remMs + 999L) / 1000L).toInt()
    }

    fun reset() {
        active = null
    }

    fun onStateUpdate(
        title: String,
        artist: String,
        album: String,
        packageName: String,
        isPlaying: Boolean,
        nowMs: Long
    ): List<TrackPlayRecordEvent> {
        val events = mutableListOf<TrackPlayRecordEvent>()
        val cleanTitle = title.trim()
        val cleanArtist = artist.trim()

        active?.let { cur ->
            if (cur.isPlaying && nowMs > cur.lastTickWallMs) {
                cur.accumulatedPlayMs += (nowMs - cur.lastTickWallMs)
            }
            cur.lastTickWallMs = nowMs
        }

        if (cleanTitle.isEmpty()) {
            active?.let { cur ->
                if (cur.committed) {
                    val secs = (cur.accumulatedPlayMs / 1000L).toInt()
                    if (secs != cur.lastReportedSec) {
                        cur.lastReportedSec = secs
                        events.add(TrackPlayRecordEvent.UpdateDuration(cur.key, secs))
                    }
                }
            }
            active = null
            return events
        }

        val trackKey = "${cleanArtist.lowercase()}|${cleanTitle.lowercase()}"
        val current = active

        if (current == null || current.key != trackKey) {
            if (current != null && current.committed) {
                val secs = (current.accumulatedPlayMs / 1000L).toInt()
                if (secs != current.lastReportedSec) {
                    current.lastReportedSec = secs
                    events.add(TrackPlayRecordEvent.UpdateDuration(current.key, secs))
                }
            }
            active = Candidate(
                key = trackKey,
                title = cleanTitle,
                artist = cleanArtist,
                album = album.trim(),
                packageName = packageName,
                startedAtMs = nowMs,
                accumulatedPlayMs = 0L,
                isPlaying = isPlaying,
                lastTickWallMs = nowMs,
                committed = false
            )
            return events
        }

        current.isPlaying = isPlaying
        val secs = (current.accumulatedPlayMs / 1000L).toInt()
        if (!current.committed && current.accumulatedPlayMs >= minListenMs) {
            current.committed = true
            current.lastReportedSec = secs
            events.add(
                TrackPlayRecordEvent.CommitTrack(
                    key = current.key,
                    title = current.title,
                    artist = current.artist,
                    album = current.album,
                    packageName = current.packageName,
                    startedAtMs = current.startedAtMs,
                    listenedSeconds = secs
                )
            )
        } else if (current.committed && secs > current.lastReportedSec) {
            current.lastReportedSec = secs
            events.add(TrackPlayRecordEvent.UpdateDuration(current.key, secs))
        }
        return events
    }

    fun onTick(nowMs: Long): List<TrackPlayRecordEvent> {
        val cur = active ?: return emptyList()
        return onStateUpdate(
            title = cur.title,
            artist = cur.artist,
            album = cur.album,
            packageName = cur.packageName,
            isPlaying = cur.isPlaying,
            nowMs = nowMs
        )
    }
}

class MediaPlaybackMonitor(private val context: Context) {

    private val appContext = context.applicationContext
    private val listenerComponent = ComponentName(appContext, VoltNotificationListenerService::class.java)
    private val mediaSessionManager = appContext.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val filter = TrackListenFilter(minListenMs = 15_000L)
    private var tickJob: Job? = null

    private val _nowPlaying = MutableStateFlow(NowPlayingState(hasListenerAccess = hasNotificationAccess()))
    val nowPlaying: StateFlow<NowPlayingState> = _nowPlaying.asStateFlow()

    private val _trackEvents = MutableSharedFlow<TrackPlayRecordEvent>(extraBufferCapacity = 32)
    val trackEvents: SharedFlow<TrackPlayRecordEvent> = _trackEvents.asSharedFlow()

    private var activeController: MediaController? = null
    private val monitoredControllers = LinkedHashMap<MediaSession.Token, Pair<MediaController, MediaController.Callback>>()
    private var lastPlayingPackageName: String? = null
    private var preferredPackageName: String? = null
    private var preMuteVolume: Int = 5
    private var lastAccentCacheKey: String = ""
    private var lastAccentColorInt: Int? = null
    private val appLabelCache = HashMap<String, String>()
    private var sessionsListenerRegistered = false
    private var isMonitoringActive = false

    private fun createControllerCallback(): MediaController.Callback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) {
            rebindFromSystemSessions()
        }

        override fun onPlaybackStateChanged(state: PlaybackState?) {
            rebindFromSystemSessions()
        }

        override fun onSessionDestroyed() {
            rebindFromSystemSessions()
        }
    }

    private val sessionsChangedListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        bindBestController(controllers.orEmpty())
    }

    fun setMinListenSeconds(seconds: Int) {
        filter.setMinListenSeconds(seconds)
    }

    fun hasNotificationAccess(): Boolean {
        val enabled = Settings.Secure.getString(appContext.contentResolver, "enabled_notification_listeners")
            ?: return false
        return enabled.contains(listenerComponent.flattenToString()) ||
            enabled.contains(appContext.packageName)
    }

    fun refreshPermissionState() {
        val granted = hasNotificationAccess()
        _nowPlaying.update { it.copy(hasListenerAccess = granted) }
        if (granted && isMonitoringActive) {
            attach()
        } else if (!granted) {
            detach()
        }
    }

    /**
     * Enables/disables active media polling and session callbacks so the app drains
     * zero battery in the background when no ride is active and the UI is closed.
     */
    fun setActiveMonitoring(active: Boolean) {
        isMonitoringActive = active
        if (active) {
            attach()
        } else {
            detach()
        }
    }

    fun onSystemListenerConnected() {
        if (isMonitoringActive) {
            attach()
        }
    }

    fun attach() {
        if (!isMonitoringActive) return
        if (!hasNotificationAccess()) {
            _nowPlaying.update { it.copy(hasListenerAccess = false) }
            return
        }
        runCatching {
            if (!sessionsListenerRegistered) {
                mediaSessionManager.addOnActiveSessionsChangedListener(sessionsChangedListener, listenerComponent)
                sessionsListenerRegistered = true
            }
            rebindFromSystemSessions()
        }
        ensureTicker()
    }

    fun detach() {
        tickJob?.cancel()
        tickJob = null
        if (sessionsListenerRegistered) {
            runCatching { mediaSessionManager.removeOnActiveSessionsChangedListener(sessionsChangedListener) }
            sessionsListenerRegistered = false
        }
        monitoredControllers.values.forEach { (ctrl, cb) ->
            runCatching { ctrl.unregisterCallback(cb) }
        }
        monitoredControllers.clear()
        activeController = null
    }

    private fun rebindFromSystemSessions() {
        if (!hasNotificationAccess()) return
        runCatching {
            val sessions = mediaSessionManager.getActiveSessions(listenerComponent)
            bindBestController(sessions)
        }
    }

    private fun ensureTicker() {
        if (tickJob?.isActive == true) return
        tickJob = scope.launch {
            var ticks = 0
            while (isActive) {
                delay(1000L)
                ticks++
                if (ticks % 3 == 0) {
                    rebindFromSystemSessions()
                }
                val now = System.currentTimeMillis()
                filter.onTick(now).forEach { ev -> _trackEvents.tryEmit(ev) }
                val cand = filter.getActiveCandidateSnapshot()
                val curVol = runCatching { audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) }.getOrDefault(0)
                val maxVol = runCatching { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }.getOrDefault(15)
                if (_nowPlaying.value.hasTrack) {
                    _nowPlaying.update {
                        it.copy(
                            listenedSeconds = cand?.let { c -> (c.accumulatedPlayMs / 1000L).toInt() } ?: it.listenedSeconds,
                            isCommittedToRide = cand?.committed ?: it.isCommittedToRide,
                            remainingSkipFilterSec = filter.getRemainingSecondsToCommit(),
                            volumeLevel = curVol,
                            maxVolume = maxVol,
                            isMuted = curVol <= 0
                        )
                    }
                }
            }
        }
    }

    fun resetRideFilterKeepingCurrent() {
        val np = _nowPlaying.value
        filter.reset()
        if (np.hasTrack && np.isPlaying) {
            filter.onStateUpdate(
                title = np.title,
                artist = np.artist,
                album = np.album,
                packageName = np.packageName,
                isPlaying = true,
                nowMs = System.currentTimeMillis()
            )
        }
    }

    fun togglePlayPause() {
        val ctrl = activeController ?: return
        val isPlaying = ctrl.playbackState?.state == PlaybackState.STATE_PLAYING
        if (isPlaying) ctrl.transportControls.pause() else ctrl.transportControls.play()
    }

    fun skipNext() {
        activeController?.transportControls?.skipToNext()
    }

    fun skipPrevious() {
        activeController?.transportControls?.skipToPrevious()
    }

    fun seekTo(positionMs: Long) {
        activeController?.transportControls?.seekTo(positionMs.coerceAtLeast(0L))
    }

    fun seekByDelta(deltaMs: Long) {
        val current = _nowPlaying.value
        val base = current.currentEstimatedPositionMs()
        val max = if (current.durationMs > 0L) current.durationMs else Long.MAX_VALUE
        seekTo((base + deltaMs).coerceIn(0L, max))
    }

    fun setMediaVolume(level: Int) {
        val maxVol = runCatching { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }.getOrDefault(15)
        val clamped = level.coerceIn(0, maxVol)
        runCatching { audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, clamped, 0) }
        if (clamped > 0) preMuteVolume = clamped
        _nowPlaying.update { it.copy(volumeLevel = clamped, maxVolume = maxVol, isMuted = clamped <= 0) }
    }

    fun adjustMediaVolume(delta: Int) {
        val cur = runCatching { audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) }.getOrDefault(0)
        setMediaVolume(cur + delta)
    }

    fun toggleMute() {
        val cur = runCatching { audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) }.getOrDefault(0)
        if (cur > 0) {
            preMuteVolume = cur
            setMediaVolume(0)
        } else {
            val restore = preMuteVolume.coerceAtLeast(2)
            setMediaVolume(restore)
        }
    }

    fun selectSessionPackage(packageName: String) {
        preferredPackageName = packageName.takeIf { it.isNotBlank() }
        rebindFromSystemSessions()
    }

    private fun resolveAppLabel(packageName: String): String {
        if (packageName.isBlank()) return ""
        return appLabelCache.getOrPut(packageName) {
            runCatching {
                val pm = appContext.packageManager
                val info = pm.getApplicationInfo(packageName, 0)
                pm.getApplicationLabel(info).toString()
            }.getOrElse { packageName.substringAfterLast('.') }
        }
    }

    private fun extractAccentColor(trackKey: String, art: Bitmap?): Int? {
        if (art == null) {
            lastAccentCacheKey = ""
            lastAccentColorInt = null
            return null
        }
        if (trackKey == lastAccentCacheKey) return lastAccentColorInt
        val color = runCatching {
            val scaled = Bitmap.createScaledBitmap(art, 16, 16, true)
            var bestScore = -1f
            var bestColor: Int? = null
            val hsv = FloatArray(3)
            for (y in 0 until scaled.height) {
                for (x in 0 until scaled.width) {
                    val px = scaled.getPixel(x, y)
                    if (Color.alpha(px) < 180) continue
                    Color.colorToHSV(px, hsv)
                    val sat = hsv[1]
                    val bri = hsv[2]
                    if (bri < 0.25f) continue
                    val score = sat * 1.6f + bri * 0.6f
                    if (score > bestScore && sat > 0.22f) {
                        bestScore = score
                        bestColor = px
                    }
                }
            }
            if (scaled !== art) scaled.recycle()
            bestColor?.let { c ->
                Color.colorToHSV(c, hsv)
                hsv[1] = hsv[1].coerceIn(0.45f, 0.9f)
                hsv[2] = hsv[2].coerceIn(0.68f, 0.96f)
                Color.HSVToColor(hsv)
            }
        }.getOrNull()
        lastAccentCacheKey = trackKey
        lastAccentColorInt = color
        return color
    }

    fun openSourcePlayerApp(launchContext: Context) {
        val pkg = _nowPlaying.value.packageName
        if (pkg.isBlank()) return
        val intent = launchContext.packageManager.getLaunchIntentForPackage(pkg)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } ?: return
        runCatching { launchContext.startActivity(intent) }
    }

    private fun extractTitle(meta: MediaMetadata?): String {
        return meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?.takeIf { it.isNotBlank() }
            ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
                ?.takeIf { it.isNotBlank() }
            ?: meta?.description?.title?.toString()
                ?.takeIf { it.isNotBlank() }
            ?: ""
    }

    private fun extractArtist(meta: MediaMetadata?): String {
        return meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?.takeIf { it.isNotBlank() }
            ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
                ?.takeIf { it.isNotBlank() }
            ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
                ?.takeIf { it.isNotBlank() }
            ?: meta?.description?.subtitle?.toString()
                ?.takeIf { it.isNotBlank() }
            ?: ""
    }

    private fun updateMonitoredControllers(controllers: List<MediaController>) {
        val eligibleControllers = controllers.filter { ctrl ->
            !MediaSessionSelector.isIgnoredPackage(ctrl.packageName ?: "")
        }
        val activeTokens = eligibleControllers.map { it.sessionToken }.toSet()

        val iterator = monitoredControllers.entries.iterator()
        while (iterator.hasNext()) {
            val (token, pair) = iterator.next()
            if (token !in activeTokens) {
                runCatching { pair.first.unregisterCallback(pair.second) }
                iterator.remove()
            }
        }

        for (ctrl in eligibleControllers) {
            val token = ctrl.sessionToken
            if (token !in monitoredControllers) {
                val cb = createControllerCallback()
                runCatching { ctrl.registerCallback(cb) }
                monitoredControllers[token] = ctrl to cb
            }
        }
    }

    private fun bindBestController(controllers: List<MediaController>) {
        updateMonitoredControllers(controllers)

        val candidates = controllers.map { ctrl ->
            val meta = ctrl.metadata
            val title = extractTitle(meta)
            val durationMs = meta?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.coerceAtLeast(0L) ?: 0L
            MediaSessionCandidate(
                packageName = ctrl.packageName ?: "",
                title = title,
                playbackState = ctrl.playbackState?.state ?: PlaybackState.STATE_NONE,
                durationMs = durationMs
            )
        }

        val summaries = candidates.filter { MediaSessionSelector.isEligibleSession(it) }
            .distinctBy { it.packageName }
            .map { cand ->
                MediaSessionSummary(
                    packageName = cand.packageName,
                    appLabel = resolveAppLabel(cand.packageName),
                    title = cand.title,
                    isPlaying = cand.playbackState == PlaybackState.STATE_PLAYING
                )
            }

        val preferredIdx = preferredPackageName?.let { pref ->
            candidates.indexOfFirst { it.packageName == pref && MediaSessionSelector.isEligibleSession(it) }
        } ?: -1

        val bestIdx = if (preferredIdx >= 0 &&
            candidates[preferredIdx].playbackState == PlaybackState.STATE_PLAYING
        ) {
            preferredIdx
        } else if (preferredIdx >= 0 && candidates.none {
                MediaSessionSelector.isEligibleSession(it) && it.playbackState == PlaybackState.STATE_PLAYING
            }
        ) {
            preferredIdx
        } else {
            MediaSessionSelector.selectBestIndex(candidates, lastPlayingPackageName)
        }
        val best = if (bestIdx >= 0) controllers[bestIdx] else null

        if (best != null && best.playbackState?.state == PlaybackState.STATE_PLAYING) {
            lastPlayingPackageName = best.packageName
        } else if (best == null) {
            lastPlayingPackageName = null
        }

        activeController = best
        syncFromController(best, summaries)
    }

    private fun syncFromController(
        controller: MediaController?,
        summaries: List<MediaSessionSummary> = _nowPlaying.value.availableSessions
    ) {
        val hasAccess = hasNotificationAccess()
        val curVol = runCatching { audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) }.getOrDefault(0)
        val maxVol = runCatching { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }.getOrDefault(15)
        if (controller == null) {
            _nowPlaying.value = NowPlayingState(
                hasListenerAccess = hasAccess,
                volumeLevel = curVol,
                maxVolume = maxVol,
                isMuted = curVol <= 0,
                availableSessions = summaries
            )
            filter.onStateUpdate("", "", "", "", isPlaying = false, nowMs = System.currentTimeMillis())
                .forEach { _trackEvents.tryEmit(it) }
            return
        }

        val meta = controller.metadata
        val title = extractTitle(meta)
        val artist = extractArtist(meta)
        val album = meta?.getString(MediaMetadata.METADATA_KEY_ALBUM) ?: ""
        val durationMs = meta?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.coerceAtLeast(0L) ?: 0L
        val art = meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_ART)
        val pbState = controller.playbackState
        val stateCode = pbState?.state ?: PlaybackState.STATE_NONE
        val pkg = controller.packageName ?: ""

        // Double-check eligibility so STOPPED/ERROR never flashes a ghost bar or widget
        if (!MediaSessionSelector.isEligibleSession(
                MediaSessionCandidate(pkg, title, stateCode, durationMs)
            )
        ) {
            _nowPlaying.value = NowPlayingState(
                hasListenerAccess = hasAccess,
                volumeLevel = curVol,
                maxVolume = maxVol,
                isMuted = curVol <= 0,
                availableSessions = summaries
            )
            filter.onStateUpdate("", "", "", "", isPlaying = false, nowMs = System.currentTimeMillis())
                .forEach { _trackEvents.tryEmit(it) }
            return
        }

        val isPlaying = stateCode == PlaybackState.STATE_PLAYING
        if (isPlaying) {
            lastPlayingPackageName = pkg
        }
        val posMs = pbState?.position?.coerceAtLeast(0L) ?: 0L
        val speed = pbState?.playbackSpeed?.takeIf { it > 0f } ?: 1f
        val elapsedMs = pbState?.lastPositionUpdateTime?.takeIf { it > 0L } ?: SystemClock.elapsedRealtime()
        val accentColor = extractAccentColor("${pkg}|${artist}|${title}", art)

        filter.onStateUpdate(
            title = title,
            artist = artist,
            album = album,
            packageName = pkg,
            isPlaying = isPlaying,
            nowMs = System.currentTimeMillis()
        ).forEach { _trackEvents.tryEmit(it) }

        val cand = filter.getActiveCandidateSnapshot()
        _nowPlaying.value = NowPlayingState(
            title = title,
            artist = artist,
            album = album,
            packageName = pkg,
            sourceAppLabel = resolveAppLabel(pkg),
            isPlaying = isPlaying,
            positionMs = posMs,
            durationMs = durationMs,
            playbackSpeed = speed,
            positionUpdateElapsedMs = elapsedMs,
            albumArt = art,
            accentColorInt = accentColor,
            volumeLevel = curVol,
            maxVolume = maxVol,
            isMuted = curVol <= 0,
            availableSessions = summaries,
            listenedSeconds = ((cand?.accumulatedPlayMs ?: 0L) / 1000L).toInt(),
            isCommittedToRide = cand?.committed ?: false,
            remainingSkipFilterSec = filter.getRemainingSecondsToCommit(),
            hasListenerAccess = hasAccess
        )
    }
}
