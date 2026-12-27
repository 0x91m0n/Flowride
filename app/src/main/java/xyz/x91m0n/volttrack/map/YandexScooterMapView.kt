package xyz.x91m0n.volttrack.map

import android.graphics.Color
import android.graphics.PointF
import java.lang.ref.WeakReference
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.yandex.mapkit.Animation
import com.yandex.mapkit.MapKitFactory
import com.yandex.mapkit.geometry.Circle
import com.yandex.mapkit.geometry.Point
import com.yandex.mapkit.geometry.Polyline
import com.yandex.mapkit.map.CameraListener
import com.yandex.mapkit.map.CameraPosition
import com.yandex.mapkit.map.CameraUpdateReason
import com.yandex.mapkit.map.IconStyle
import com.yandex.mapkit.map.InputListener
import com.yandex.mapkit.map.Map
import com.yandex.mapkit.map.PlacemarkMapObject
import com.yandex.mapkit.map.RotationType
import com.yandex.mapkit.mapview.MapView
import com.yandex.mapkit.traffic.TrafficLevel
import com.yandex.mapkit.traffic.TrafficListener
import com.yandex.runtime.image.ImageProvider
import xyz.x91m0n.volttrack.domain.model.CameraMode
import xyz.x91m0n.volttrack.domain.model.LiveTrackPoint
import xyz.x91m0n.volttrack.ui.theme.LocalAccentColor

@Composable
fun YandexScooterMapView(
    isLightStyle: Boolean,
    cameraMode: CameraMode,
    riderPosition: LiveTrackPoint?,
    activeTrackPoints: List<LiveTrackPoint>,
    inspectedRideId: Long?,
    inspectedRidePoints: List<LiveTrackPoint>,
    privacyZones: List<MapPrivacyZoneCircle>,
    freezeZones: List<MapPrivacyZoneCircle> = emptyList(),
    draftFreezeZone: MapPrivacyZoneCircle? = null,
    isPickingZone: Boolean = false,
    zoneFocusTarget: Pair<Double, Double>? = null,
    zoneFocusNonce: Int = 0,
    impactPins: List<Pair<Double, Double>> = emptyList(),
    recenterNonce: Int,
    onUserGestureInterruptFollow: () -> Unit,
    onMapCenterChanged: (Double, Double) -> Unit,
    modifier: Modifier = Modifier,
    draftPrivacyZone: MapPrivacyZoneCircle? = null,
    showHeatmap: Boolean = false,
    heatmapStyleMode: String = "thermal",
    heatmapTracks: List<List<LiveTrackPoint>> = emptyList(),
    gpxGuidePoints: List<Pair<Double, Double>> = emptyList(),
    navRoutePoints: List<Pair<Double, Double>> = emptyList(),
    navAltRoutePolylines: List<List<Pair<Double, Double>>> = emptyList(),
    navBoundsNonce: Int = 0,
    navDestPoint: Pair<Double, Double>? = null,
    isEditingTrack: Boolean = false,
    editAddedVertices: List<Pair<Double, Double>> = emptyList(),
    isReplayingRide: Boolean = false,
    replayPosition: LiveTrackPoint? = null,
    replayFollowCamera: Boolean = false,
    onReplayUserPan: () -> Unit = {},
    enable3dBuildings: Boolean = true,
    is3dTiltActive: Boolean = false,
    showTrafficLayer: Boolean = true,
    yandexApiKey: String = "",
    tilt3dNonce: Int = 0,
    riderMarkerStyle: RiderMarkerStyle = RiderMarkerStyle.ARROW,
    customMarkerPath: String = "",
    customMarkerNonce: Int = 0,
    onMapTap: (Double, Double) -> Unit = { _, _ -> },
    onMapLongClick: (Double, Double) -> Unit = { _, _ -> },
    onTiltChangedFromMap: (Boolean) -> Unit = {},
    onTrafficLevelChanged: (Int?) -> Unit = {},
    onFallbackToMapLibre: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val accentColorInt = LocalAccentColor.current.toArgb()

    val latestCameraMode by rememberUpdatedState(cameraMode)
    val latestOnGesture by rememberUpdatedState(onUserGestureInterruptFollow)
    val latestOnCenter by rememberUpdatedState(onMapCenterChanged)
    val latestOnTap by rememberUpdatedState(onMapTap)
    val latestOnLongClick by rememberUpdatedState(onMapLongClick)
    val latestOnReplayUserPan by rememberUpdatedState(onReplayUserPan)
    val latestIsReplaying by rememberUpdatedState(isReplayingRide)
    val latestReplayFollow by rememberUpdatedState(replayFollowCamera)
    val latestOnTiltChanged by rememberUpdatedState(onTiltChangedFromMap)
    val latestOnTrafficLevel by rememberUpdatedState(onTrafficLevelChanged)
    val latestOnFallback by rememberUpdatedState(onFallbackToMapLibre)
    val latestIs3dTilt by rememberUpdatedState(is3dTiltActive)
    val latestIsPickingZone by rememberUpdatedState(isPickingZone)

    val initState = remember(yandexApiKey) {
        YandexMapKitHolder.ensureInitialized(context, yandexApiKey)
    }

    if (initState !is YandexInitState.Ready) {
        LaunchedEffect(initState) {
            val msg = when (initState) {
                YandexInitState.NoApiKey -> "Введите бесплатный ключ Yandex MapKit API в Настройках"
                YandexInitState.RestartRequired -> "Перезапустите приложение, чтобы применить новый ключ Яндекс Карт"
                is YandexInitState.Failed -> initState.message
                YandexInitState.Ready -> ""
            }
            if (msg.isNotBlank()) latestOnFallback(msg)
        }
        Box(modifier = modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF0B0F17)))
        return
    }

    val mapView = remember { MapView(context) }
    val map = remember(mapView) { mapView.mapWindow.map }
    val overlayCollection = remember(map) { map.mapObjects.addCollection() }
    val trackCollection = remember(map) { map.mapObjects.addCollection() }
    val riderCollection = remember(map) { map.mapObjects.addCollection() }
    val trafficLayer = remember(mapView) {
        MapKitFactory.getInstance().createTrafficLayer(mapView.mapWindow)
    }

    var riderPlacemark by remember { mutableStateOf<PlacemarkMapObject?>(null) }
    var hasCenteredInitially by remember { mutableStateOf(false) }

    // Strong references prevent Yandex JNI weak listeners from being garbage collected!
    var lastYandexMoveMs = remember { object { var value = 0L } }
    val cameraListener = remember {
        CameraListener { _, pos, reason, finished ->
            if (reason == CameraUpdateReason.GESTURES) {
                if (latestIsReplaying && latestReplayFollow) {
                    latestOnReplayUserPan()
                } else if (latestCameraMode != CameraMode.FREE) {
                    latestOnGesture()
                }
            }
            if (finished) {
                latestOnCenter(pos.target.latitude, pos.target.longitude)
                latestOnTiltChanged(pos.tilt > 18f)
            } else if (latestIsPickingZone) {
                val now = android.os.SystemClock.elapsedRealtime()
                if (now - lastYandexMoveMs.value >= 50L) {
                    lastYandexMoveMs.value = now
                    latestOnCenter(pos.target.latitude, pos.target.longitude)
                }
            }
        }
    }
    val inputListener = remember {
        object : InputListener {
            override fun onMapTap(m: Map, point: Point) {
                latestOnTap(point.latitude, point.longitude)
            }
            override fun onMapLongTap(m: Map, point: Point) {
                latestOnLongClick(point.latitude, point.longitude)
            }
        }
    }
    val trafficListener = remember {
        object : TrafficListener {
            override fun onTrafficChanged(trafficLevel: TrafficLevel?) {
                latestOnTrafficLevel(trafficLevel?.level)
            }
            override fun onTrafficLoading() = Unit
            override fun onTrafficExpired() {
                latestOnTrafficLevel(null)
            }
        }
    }

    val cameraListenerRef = remember(cameraListener) { WeakReference<CameraListener>(cameraListener) }
    val inputListenerRef = remember(inputListener) { WeakReference<InputListener>(inputListener) }
    val trafficListenerRef = remember(trafficListener) { WeakReference<TrafficListener>(trafficListener) }

    // Lifecycle forwarding + listener registration
    DisposableEffect(lifecycleOwner, mapView) {
        map.addCameraListener(cameraListenerRef)
        map.addInputListener(inputListenerRef)
        trafficLayer.addTrafficListener(trafficListenerRef)

        val initPos = riderPosition
        val startPoint = if (initPos != null) {
            hasCenteredInitially = true
            Point(initPos.latitude, initPos.longitude)
        } else {
            Point(57.1522, 65.5272)
        }
        map.move(CameraPosition(startPoint, 16.0f, 0f, if (latestIs3dTilt) 54f else 0f))

        var started = false
        fun startYandex() {
            if (!started) {
                started = true
                MapKitFactory.getInstance().onStart()
                mapView.onStart()
            }
        }
        fun stopYandex() {
            if (started) {
                started = false
                mapView.onStop()
                MapKitFactory.getInstance().onStop()
            }
        }

        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            startYandex()
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> startYandex()
                Lifecycle.Event.ON_STOP -> stopYandex()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            trafficLayer.removeTrafficListener(trafficListenerRef)
            map.removeCameraListener(cameraListenerRef)
            map.removeInputListener(inputListenerRef)
            latestOnTrafficLevel(null)
            stopYandex()
        }
    }

    // Night mode & live Russian traffic visibility
    LaunchedEffect(map, isLightStyle) {
        map.isNightModeEnabled = !isLightStyle
    }
    LaunchedEffect(trafficLayer, showTrafficLayer) {
        trafficLayer.isTrafficVisible = showTrafficLayer
        if (!showTrafficLayer) {
            latestOnTrafficLevel(null)
        }
    }

    // Reset azimuth/tilt/focusPoint when entering zone picker so reticle center matches map target exactly
    LaunchedEffect(map, isPickingZone) {
        if (!isPickingZone) return@LaunchedEffect
        val cur = map.cameraPosition
        map.move(CameraPosition(cur.target, maxOf(cur.zoom, 15.8f), 0f, 0f))
        latestOnCenter(cur.target.latitude, cur.target.longitude)
    }

    LaunchedEffect(map, zoneFocusNonce) {
        if (zoneFocusNonce <= 0) return@LaunchedEffect
        val (fLat, fLng) = zoneFocusTarget ?: return@LaunchedEffect
        val cur = map.cameraPosition
        map.move(
            CameraPosition(Point(fLat, fLng), maxOf(cur.zoom, 16.0f), 0f, 0f),
            Animation(Animation.Type.SMOOTH, 0.4f),
            null
        )
        latestOnCenter(fLat, fLng)
    }

    // 1-tap 2D/3D camera tilt animation
    LaunchedEffect(map, tilt3dNonce) {
        if (tilt3dNonce <= 0) return@LaunchedEffect
        val cur = map.cameraPosition
        val targetTilt = if (latestIs3dTilt) 54f else 0f
        val targetZoom = if (latestIs3dTilt && cur.zoom < 15.2f) 16.0f else cur.zoom
        map.move(
            CameraPosition(cur.target, targetZoom, cur.azimuth, targetTilt),
            Animation(Animation.Type.SMOOTH, 0.5f),
            null
        )
    }

    // Static overlays: privacy zones, heatmap, GPX guide, A->B nav route + alternatives, edit waypoints
    LaunchedEffect(
        overlayCollection,
        privacyZones,
        draftPrivacyZone,
        freezeZones,
        draftFreezeZone,
        impactPins,
        inspectedRideId,
        showHeatmap,
        heatmapStyleMode,
        heatmapTracks,
        gpxGuidePoints,
        navRoutePoints,
        navAltRoutePolylines,
        navDestPoint,
        isEditingTrack,
        editAddedVertices,
        accentColorInt
    ) {
        overlayCollection.clear()
        val allZones = if (draftPrivacyZone != null) privacyZones + draftPrivacyZone else privacyZones
        allZones.forEach { z ->
            overlayCollection.addCircle(Circle(Point(z.latitude, z.longitude), z.radiusMeters.toFloat())).apply {
                strokeColor = Color.argb(120, Color.red(accentColorInt), Color.green(accentColorInt), Color.blue(accentColorInt))
                strokeWidth = 2f
                fillColor = Color.argb(28, Color.red(accentColorInt), Color.green(accentColorInt), Color.blue(accentColorInt))
            }
        }
        val allFreezeZones = if (draftFreezeZone != null) freezeZones + draftFreezeZone else freezeZones
        allFreezeZones.forEach { fz ->
            overlayCollection.addCircle(Circle(Point(fz.latitude, fz.longitude), fz.radiusMeters.toFloat())).apply {
                strokeColor = Color.parseColor("#38BDF8")
                strokeWidth = 2.5f
                fillColor = Color.argb(38, 56, 189, 248)
            }
        }
        if (inspectedRideId != null) {
            impactPins.forEach { (lat, lng) ->
                overlayCollection.addCircle(Circle(Point(lat, lng), 7f)).apply {
                    fillColor = Color.parseColor("#EF4444")
                    strokeColor = Color.WHITE
                    strokeWidth = 2f
                }
            }
        }
        if (showHeatmap) {
            if (heatmapStyleMode == "classic") {
                heatmapTracks.forEach { track ->
                    if (track.size >= 2) {
                        val pts = track.map { Point(it.latitude, it.longitude) }
                        overlayCollection.addPolyline(Polyline(pts)).apply {
                            strokeWidth = 3f
                            setStrokeColor(Color.argb(140, Color.red(accentColorInt), Color.green(accentColorInt), Color.blue(accentColorInt)))
                        }
                    }
                }
            } else {
                HeatmapFrequencyBuilder.build(heatmapTracks).forEach { seg ->
                    val colorHex = when (seg.tier) {
                        4 -> "#E6F43F5E"
                        3 -> "#D9F59E0B"
                        2 -> "#CC22C55E"
                        else -> "#B338BDF8"
                    }
                    val width = when (seg.tier) {
                        4 -> 5.2f
                        3 -> 4.0f
                        2 -> 3.2f
                        else -> 2.4f
                    }
                    overlayCollection.addPolyline(Polyline(seg.coords.map { (lat, lng) -> Point(lat, lng) })).apply {
                        strokeWidth = width
                        setStrokeColor(Color.parseColor(colorHex))
                    }
                }
            }
        }
        if (gpxGuidePoints.size >= 2) {
            val pts = gpxGuidePoints.map { (lat, lng) -> Point(lat, lng) }
            overlayCollection.addPolyline(Polyline(pts)).apply {
                strokeWidth = 4f
                setStrokeColor(Color.parseColor("#38BDF8"))
                dashLength = 12f
                gapLength = 10f
            }
        }
        navAltRoutePolylines.forEach { poly ->
            if (poly.size >= 2) {
                overlayCollection.addPolyline(Polyline(poly.map { (lat, lng) -> Point(lat, lng) })).apply {
                    strokeWidth = 4.5f
                    setStrokeColor(Color.parseColor("#9994A3B8"))
                }
            }
        }
        if (navRoutePoints.size >= 2) {
            val pts = navRoutePoints.map { (lat, lng) -> Point(lat, lng) }
            overlayCollection.addPolyline(Polyline(pts)).apply {
                strokeWidth = 6f
                setStrokeColor(Color.parseColor("#38BDF8"))
                outlineColor = Color.parseColor("#08101C")
                outlineWidth = 2f
            }
        }
        navDestPoint?.let { (dLat, dLng) ->
            overlayCollection.addCircle(Circle(Point(dLat, dLng), 14f)).apply {
                fillColor = Color.parseColor("#38BDF8")
                strokeColor = Color.WHITE
                strokeWidth = 3f
            }
        }
        if (isEditingTrack) {
            editAddedVertices.forEach { (lat, lng) ->
                overlayCollection.addCircle(Circle(Point(lat, lng), 8f)).apply {
                    fillColor = Color.parseColor("#22C55E")
                    strokeColor = Color.WHITE
                    strokeWidth = 2f
                }
            }
        }
    }

    // Active / inspected ride polyline
    val pointsToDraw = if (inspectedRideId != null) inspectedRidePoints else activeTrackPoints
    LaunchedEffect(trackCollection, pointsToDraw, accentColorInt) {
        trackCollection.clear()
        if (pointsToDraw.size >= 2) {
            val pts = pointsToDraw.map { Point(it.latitude, it.longitude) }
            trackCollection.addPolyline(Polyline(pts)).apply {
                strokeWidth = 5.5f
                setStrokeColor(accentColorInt)
                outlineColor = Color.parseColor("#050508")
                outlineWidth = 2f
            }
        }
    }

    // Crisp minimalist rider icon bitmap
    val markerBitmap = remember(riderMarkerStyle, accentColorInt, isLightStyle, customMarkerPath, customMarkerNonce) {
        when (riderMarkerStyle) {
            RiderMarkerStyle.ARROW,
            RiderMarkerStyle.DOT -> RiderMarkerBitmaps.createRiderMarkerBitmap(
                style = riderMarkerStyle,
                accentColorInt = accentColorInt,
                isLightMap = isLightStyle
            )
            RiderMarkerStyle.CUSTOM -> RiderMarkerBitmaps.createCustomPhotoMarkerBitmap(customMarkerPath, accentColorInt)
                ?: RiderMarkerBitmaps.createRiderMarkerBitmap(
                    style = RiderMarkerStyle.ARROW,
                    accentColorInt = accentColorInt,
                    isLightMap = isLightStyle
                )
        }
    }

    // Rider / Replay placemark update without wiping tracks/overlays
    val displayedMarkerPos = if (inspectedRideId != null && isReplayingRide) replayPosition else riderPosition
    LaunchedEffect(riderCollection, displayedMarkerPos, markerBitmap, riderMarkerStyle, inspectedRideId, isReplayingRide) {
        val pos = displayedMarkerPos
        if (pos == null || (inspectedRideId != null && !isReplayingRide)) {
            riderPlacemark?.isVisible = false
            return@LaunchedEffect
        }
        val isCustom = riderMarkerStyle == RiderMarkerStyle.CUSTOM
        val style = IconStyle().apply {
            setAnchor(PointF(0.5f, 0.5f))
            setRotationType(if (isCustom) RotationType.NO_ROTATION else RotationType.ROTATE)
            setFlat(!isCustom)
            setScale(if (isCustom) 0.42f else 0.46f)
            setZIndex(10f)
        }
        val target = Point(pos.latitude, pos.longitude)
        val existing = riderPlacemark
        if (existing == null || !existing.isValid) {
            riderCollection.clear()
            riderPlacemark = riderCollection.addPlacemark().apply {
                geometry = target
                setIcon(ImageProvider.fromBitmap(markerBitmap), style)
                direction = if (isCustom) 0f else pos.bearingDeg
                isVisible = true
            }
        } else {
            existing.geometry = target
            existing.setIcon(ImageProvider.fromBitmap(markerBitmap), style)
            existing.direction = if (isCustom) 0f else pos.bearingDeg
            existing.isVisible = true
        }
    }

    // Replay camera follow
    val lastYandexReplayCam = remember { object { var value = 0L } }
    LaunchedEffect(map, inspectedRideId, isReplayingRide, replayPosition, replayFollowCamera) {
        if (inspectedRideId == null || !isReplayingRide || !replayFollowCamera) return@LaunchedEffect
        val pos = replayPosition ?: return@LaunchedEffect
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - lastYandexReplayCam.value < 180L) return@LaunchedEffect
        lastYandexReplayCam.value = now
        val cur = map.cameraPosition
        map.move(
            CameraPosition(Point(pos.latitude, pos.longitude), cur.zoom, cur.azimuth, cur.tilt),
            Animation(Animation.Type.SMOOTH, 0.16f),
            null
        )
    }

    // Follow / Course-Up / Recenter camera updates
    LaunchedEffect(map, riderPosition, cameraMode, recenterNonce, inspectedRideId) {
        val pos = riderPosition ?: return@LaunchedEffect
        if (inspectedRideId != null) return@LaunchedEffect
        val target = Point(pos.latitude, pos.longitude)
        val curZoom = map.cameraPosition.zoom
        if (!hasCenteredInitially) {
            hasCenteredInitially = true
            map.move(
                CameraPosition(target, maxOf(curZoom, 16.5f), 0f, if (latestIs3dTilt) 54f else 0f),
                Animation(Animation.Type.SMOOTH, 0.5f),
                null
            )
            return@LaunchedEffect
        }
        when (cameraMode) {
            CameraMode.FOLLOW -> map.move(
                CameraPosition(target, maxOf(curZoom, 16.2f), 0f, if (latestIs3dTilt) 54f else 0f),
                Animation(Animation.Type.SMOOTH, 0.42f),
                null
            )
            CameraMode.COURSE_UP -> map.move(
                CameraPosition(target, maxOf(curZoom, 17.0f), pos.bearingDeg, if (latestIs3dTilt) 56f else 0f),
                Animation(Animation.Type.SMOOTH, 0.42f),
                null
            )
            CameraMode.FREE -> {
                if (recenterNonce > 0) {
                    map.move(
                        CameraPosition(target, maxOf(curZoom, 16.2f), 0f, if (latestIs3dTilt) 54f else 0f),
                        Animation(Animation.Type.SMOOTH, 0.45f),
                        null
                    )
                }
            }
        }
    }

    AndroidView(
        factory = { mapView },
        modifier = modifier
    )
}
