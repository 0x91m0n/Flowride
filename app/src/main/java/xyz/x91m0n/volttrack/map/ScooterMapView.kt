package xyz.x91m0n.volttrack.map

import android.animation.ValueAnimator
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import android.view.animation.LinearInterpolator
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillExtrusionLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleOpacity
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.layers.PropertyFactory.fillColor
import org.maplibre.android.style.layers.PropertyFactory.fillExtrusionBase
import org.maplibre.android.style.layers.PropertyFactory.fillExtrusionColor
import org.maplibre.android.style.layers.PropertyFactory.fillExtrusionHeight
import org.maplibre.android.style.layers.PropertyFactory.fillExtrusionOpacity
import org.maplibre.android.style.layers.PropertyFactory.fillOpacity
import org.maplibre.android.style.layers.PropertyFactory.iconAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.iconIgnorePlacement
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.layers.PropertyFactory.iconOpacity
import org.maplibre.android.style.layers.PropertyFactory.iconPitchAlignment
import org.maplibre.android.style.layers.PropertyFactory.iconRotate
import org.maplibre.android.style.layers.PropertyFactory.iconRotationAlignment
import org.maplibre.android.style.layers.PropertyFactory.iconSize
import org.maplibre.android.style.layers.PropertyFactory.lineCap
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineDasharray
import org.maplibre.android.style.layers.PropertyFactory.lineGradient
import org.maplibre.android.style.layers.PropertyFactory.lineJoin
import org.maplibre.android.style.layers.PropertyFactory.lineOpacity
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.layers.PropertyFactory.rasterOpacity
import org.maplibre.android.style.layers.PropertyFactory.textAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.textColor
import org.maplibre.android.style.layers.PropertyFactory.textField
import org.maplibre.android.style.layers.PropertyFactory.textFont
import org.maplibre.android.style.layers.PropertyFactory.textHaloColor
import org.maplibre.android.style.layers.PropertyFactory.textHaloWidth
import org.maplibre.android.style.layers.PropertyFactory.textOpacity
import org.maplibre.android.style.layers.PropertyFactory.textSize
import org.maplibre.android.style.layers.PropertyFactory.visibility
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonOptions
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import org.maplibre.geojson.Polygon
import xyz.x91m0n.volttrack.domain.model.CameraMode
import xyz.x91m0n.volttrack.domain.model.LiveTrackPoint
import xyz.x91m0n.volttrack.ui.theme.LocalAccentColor
import kotlin.coroutines.resume
import kotlin.math.cos
import kotlin.math.sin

data class MapMusicPin(
    val id: Long,
    val title: String,
    val latitude: Double,
    val longitude: Double
)

data class MapPrivacyZoneCircle(
    val id: Long,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Double
)

@Composable
fun ScooterMapView(
    mapStyleOption: MapStyleOption,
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
    inspectedSheetBottomPaddingPx: Int,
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
    editVertices: List<Pair<Double, Double>> = emptyList(),
    editAddedVertices: List<Pair<Double, Double>> = emptyList(),
    editSelectedPoint: Pair<Double, Double>? = null,
    editCutPreviewCoords: List<Pair<Double, Double>> = emptyList(),
    isReplayingRide: Boolean = false,
    replayPosition: LiveTrackPoint? = null,
    replaySpeedKmh: Float = 0f,
    replayAccelMs2: Float = 0f,
    replayFollowCamera: Boolean = false,
    onReplayUserPan: () -> Unit = {},
    musicPins: List<MapMusicPin> = emptyList(),
    inspectedFocusPoint: LiveTrackPoint? = null,
    focusCameraNonce: Int = 0,
    enable3dBuildings: Boolean = true,
    buildings3dMinZoom: Float = 13.5f,
    showHouseNumbers: Boolean = true,
    is3dTiltActive: Boolean = false,
    showTrafficLayer: Boolean = false,
    tilt3dNonce: Int = 0,
    riderMarkerStyle: RiderMarkerStyle = RiderMarkerStyle.ARROW,
    riderMarkerPulse: Boolean = false,
    customMarkerPath: String = "",
    customMarkerNonce: Int = 0,
    currentSpeedKmh: Float = 0f,
    currentAccelMs2: Float = 0f,
    enableMotionEffects: Boolean = true,
    onMapTap: (Double, Double) -> Unit = { _, _ -> },
    onMapLongClick: (Double, Double) -> Unit = { _, _ -> },
    onTrafficStatusMessage: (String) -> Unit = {},
    onTiltChangedFromMap: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val density = LocalDensity.current
    val accentColorInt = LocalAccentColor.current.toArgb()

    val statusBarTopPx = WindowInsets.statusBars.getTop(density)
    val navBarBottomPx = WindowInsets.navigationBars.getBottom(density)

    val latestCameraMode by rememberUpdatedState(cameraMode)
    val latestOnUserGesture by rememberUpdatedState(onUserGestureInterruptFollow)
    val latestOnCenterChanged by rememberUpdatedState(onMapCenterChanged)
    val latestOnMapTap by rememberUpdatedState(onMapTap)
    val latestOnMapLongClick by rememberUpdatedState(onMapLongClick)
    val latestOnReplayUserPan by rememberUpdatedState(onReplayUserPan)
    val latestIsReplaying by rememberUpdatedState(isReplayingRide)
    val latestReplayFollow by rememberUpdatedState(replayFollowCamera)
    val latestOnTiltChanged by rememberUpdatedState(onTiltChangedFromMap)
    val latestIs3dTilt by rememberUpdatedState(is3dTiltActive)
    val latestIsPickingZone by rememberUpdatedState(isPickingZone)
    val latestAccentInt by rememberUpdatedState(accentColorInt)
    val latestIsLightStyle by rememberUpdatedState(mapStyleOption.isLight)

    // Ensure MapLibre singleton is initialized before MapView instantiation
    remember(context) {
        MapLibre.getInstance(context.applicationContext)
    }

    val mapView = remember {
        MapView(context).apply {
            onCreate(null)
        }
    }

    var mapLibreMap by remember { mutableStateOf<MapLibreMap?>(null) }
    var activeStyle by remember { mutableStateOf<Style?>(null) }
    var loadedStyleUrl by remember { mutableStateOf<String?>(null) }
    var styleRetryNonce by remember { mutableIntStateOf(0) }
    var styleLoadFailures by remember { mutableIntStateOf(0) }
    var hasCenteredOnRealUser by remember { mutableStateOf(false) }
    var lastFittedRideId by remember { mutableStateOf<Long?>(null) }
    var isDestroyed by remember { mutableStateOf(false) }

    // Animated rider state for smooth interpolation between GPS ticks
    val riderAnimHolder = remember {
        object {
            var currentLat = 57.1522
            var currentLng = 65.5272
            var currentBearing = 0f
            var hasInitialized = false
            var animator: ValueAnimator? = null
            var pulseAnimator: ValueAnimator? = null
            var pulseRadius = 11f
            var pulseOpacity = 0.45f
        }
    }

    // Lifecycle & LowMemory forwarding
    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            if (isDestroyed) return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                Lifecycle.Event.ON_DESTROY -> {
                    isDestroyed = true
                    riderAnimHolder.animator?.cancel()
                    riderAnimHolder.pulseAnimator?.cancel()
                    mapView.onDestroy()
                }
                else -> Unit
            }
        }
        val memCallback = object : ComponentCallbacks2 {
            override fun onConfigurationChanged(newConfig: Configuration) = Unit
            override fun onLowMemory() {
                if (!isDestroyed) mapView.onLowMemory()
            }
            override fun onTrimMemory(level: Int) {
                if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND && !isDestroyed) {
                    mapView.onLowMemory()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        context.applicationContext.registerComponentCallbacks(memCallback)

        // Start right away if lifecycle is already RESUMED/STARTED
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            mapView.onStart()
        }
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            mapView.onResume()
        }

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            context.applicationContext.unregisterComponentCallbacks(memCallback)
            if (!isDestroyed) {
                isDestroyed = true
                riderAnimHolder.animator?.cancel()
                riderAnimHolder.pulseAnimator?.cancel()
                mapView.onPause()
                mapView.onStop()
                mapView.onDestroy()
            }
        }
    }

    // Pulse ring animator for rider marker (OFF by default — no annoying blinking!)
    DisposableEffect(mapView, riderMarkerPulse) {
        if (!riderMarkerPulse) {
            riderAnimHolder.pulseAnimator?.cancel()
            riderAnimHolder.pulseAnimator = null
            return@DisposableEffect onDispose {}
        }
        val anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1600L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener { va ->
                val t = va.animatedFraction
                riderAnimHolder.pulseRadius = 10f + 16f * t
                riderAnimHolder.pulseOpacity = 0.45f * (1f - t)
                val style = activeStyle
                if (style != null && style.isFullyLoaded) {
                    style.getLayerAs<CircleLayer>(LAYER_RIDER_PULSE)?.setProperties(
                        circleRadius(riderAnimHolder.pulseRadius),
                        circleOpacity(riderAnimHolder.pulseOpacity)
                    )
                }
            }
            start()
        }
        riderAnimHolder.pulseAnimator = anim
        onDispose {
            anim.cancel()
        }
    }

    // Initial map async setup, style loading & resilient retry/fallback
    val effectiveStyleUrl = if (styleLoadFailures >= 2 && mapStyleOption != MapStyleOption.OPENFREEMAP_FIORD) {
        MapStyleOption.OPENFREEMAP_FIORD.styleUrl
    } else {
        mapStyleOption.styleUrl
    }

    DisposableEffect(mapView) {
        val styleLoadedListener = MapView.OnDidFinishLoadingStyleListener {
            val map = mapLibreMap ?: return@OnDidFinishLoadingStyleListener
            map.getStyle { style ->
                if (style.isFullyLoaded) {
                    Log.d("VoltMap", "onDidFinishLoadingStyle: ${style.uri}")
                    setupStyleLayers(style, latestAccentInt, latestIsLightStyle)
                    activeStyle = style
                    styleLoadFailures = 0
                }
            }
        }
        val failListener = MapView.OnDidFailLoadingMapListener { errorMsg ->
            Log.w("VoltMap", "onDidFailLoadingMap ($styleLoadFailures): $errorMsg")
            if (activeStyle == null && !isDestroyed) {
                styleLoadFailures += 1
                styleRetryNonce += 1
            }
        }
        mapView.addOnDidFinishLoadingStyleListener(styleLoadedListener)
        mapView.addOnDidFailLoadingMapListener(failListener)
        onDispose {
            mapView.removeOnDidFinishLoadingStyleListener(styleLoadedListener)
            mapView.removeOnDidFailLoadingMapListener(failListener)
        }
    }

    LaunchedEffect(mapView, effectiveStyleUrl, styleRetryNonce) {
        val map = mapLibreMap ?: suspendCancellableCoroutineMap(mapView).also { mlMap ->
            mapLibreMap = mlMap
            configureMapUiAndListeners(
                map = mlMap,
                onGesture = {
                    if (latestIsReplaying && latestReplayFollow) {
                        latestOnReplayUserPan()
                    } else if (latestCameraMode != CameraMode.FREE) {
                        latestOnUserGesture()
                    }
                },
                onCameraIdle = {
                    val target = mlMap.cameraPosition.target
                    if (target != null) {
                        latestOnCenterChanged(target.latitude, target.longitude)
                    }
                    latestOnTiltChanged(mlMap.cameraPosition.tilt > 18.0)
                },
                onCameraMove = {
                    if (latestIsPickingZone) {
                        val target = mlMap.cameraPosition.target
                        if (target != null) {
                            latestOnCenterChanged(target.latitude, target.longitude)
                        }
                    }
                },
                onClick = { lat, lng ->
                    latestOnMapTap(lat, lng)
                },
                onLongClick = { lat, lng ->
                    latestOnMapLongClick(lat, lng)
                }
            )
            // Initial camera center (automatically jumps to user's actual GPS fix as soon as available)
            val initialPos = riderPosition
            if (initialPos != null) {
                hasCenteredOnRealUser = true
                mlMap.moveCamera(
                    CameraUpdateFactory.newCameraPosition(
                        CameraPosition.Builder()
                            .target(LatLng(initialPos.latitude, initialPos.longitude))
                            .zoom(16.2)
                            .build()
                    )
                )
            } else {
                mlMap.moveCamera(
                    CameraUpdateFactory.newCameraPosition(
                        CameraPosition.Builder()
                            .target(LatLng(57.1522, 65.5272))
                            .zoom(14.8)
                            .build()
                    )
                )
            }
        }

        if (styleRetryNonce > 0 && activeStyle == null) {
            delay(1500L)
        }

        if (loadedStyleUrl != effectiveStyleUrl || activeStyle == null) {
            activeStyle = null
            Log.d("VoltMap", "Loading style: $effectiveStyleUrl (attempt retry=$styleRetryNonce)")
            map.setStyle(Style.Builder().fromUri(effectiveStyleUrl)) { style ->
                Log.d("VoltMap", "setStyle callback fired: ${style.uri}")
                setupStyleLayers(style, latestAccentInt, latestIsLightStyle)
                activeStyle = style
                loadedStyleUrl = effectiveStyleUrl
                styleLoadFailures = 0
            }
        }
    }

    // Update accent-dependent colors, minimalist markers (Курсор / Точка + курс / Своё фото), headlight & brake glow
    LaunchedEffect(activeStyle, accentColorInt, mapStyleOption.isLight, riderMarkerStyle, riderMarkerPulse, customMarkerPath, customMarkerNonce, enableMotionEffects) {
        val style = activeStyle ?: return@LaunchedEffect
        if (!style.isFullyLoaded) return@LaunchedEffect
        style.addImage(IMAGE_RIDER_CONE, RiderMarkerBitmaps.createHeadlightBeamBitmap())
        style.addImage(IMAGE_RIDER_BRAKE, RiderMarkerBitmaps.createBrakeLightBitmap())
        style.addImage(IMAGE_MUSIC_PIN, RiderMarkerBitmaps.createMusicPinBitmap(accentColorInt))

        val avatarBmp = when (riderMarkerStyle) {
            RiderMarkerStyle.ARROW,
            RiderMarkerStyle.DOT -> RiderMarkerBitmaps.createRiderMarkerBitmap(
                style = riderMarkerStyle,
                accentColorInt = accentColorInt,
                isLightMap = mapStyleOption.isLight
            )
            RiderMarkerStyle.CUSTOM -> RiderMarkerBitmaps.createCustomPhotoMarkerBitmap(customMarkerPath, accentColorInt)
                ?: RiderMarkerBitmaps.createRiderMarkerBitmap(
                    style = RiderMarkerStyle.ARROW,
                    accentColorInt = accentColorInt,
                    isLightMap = mapStyleOption.isLight
                )
        }
        style.addImage(IMAGE_RIDER_AVATAR, avatarBmp)

        val isCustomPhoto = riderMarkerStyle == RiderMarkerStyle.CUSTOM
        val zoomScaledSize = Expression.interpolate(
            Expression.linear(),
            Expression.zoom(),
            Expression.stop(12, 0.28f),
            Expression.stop(15, 0.36f),
            Expression.stop(17, 0.44f),
            Expression.stop(19, 0.52f)
        )
        val pitchAlign = if (isCustomPhoto) {
            Property.ICON_PITCH_ALIGNMENT_VIEWPORT
        } else {
            Property.ICON_PITCH_ALIGNMENT_MAP
        }
        style.getLayerAs<SymbolLayer>(LAYER_RIDER_AVATAR)?.setProperties(
            visibility(Property.VISIBLE),
            iconSize(zoomScaledSize),
            iconRotate(if (isCustomPhoto) Expression.literal(0f) else Expression.get("bearing")),
            iconRotationAlignment(
                if (isCustomPhoto) Property.ICON_ROTATION_ALIGNMENT_VIEWPORT else Property.ICON_ROTATION_ALIGNMENT_MAP
            ),
            iconPitchAlignment(pitchAlign)
        )
        style.getLayerAs<SymbolLayer>(LAYER_RIDER_CONE)?.setProperties(
            visibility(if (enableMotionEffects) Property.VISIBLE else Property.NONE),
            iconPitchAlignment(Property.ICON_PITCH_ALIGNMENT_MAP)
        )
        style.getLayerAs<SymbolLayer>(LAYER_RIDER_BRAKE)?.setProperties(
            iconPitchAlignment(Property.ICON_PITCH_ALIGNMENT_MAP)
        )
        style.getLayerAs<CircleLayer>(LAYER_RIDER_CORE)?.setProperties(
            visibility(Property.NONE)
        )
        style.getLayerAs<CircleLayer>(LAYER_RIDER_OUTER)?.setProperties(
            visibility(Property.NONE)
        )
        style.getLayerAs<CircleLayer>(LAYER_RIDER_PULSE)?.setProperties(
            circleColor(accentColorInt),
            visibility(if (riderMarkerPulse) Property.VISIBLE else Property.NONE)
        )
        style.getLayerAs<FillLayer>(LAYER_PRIVACY_FILL)?.setProperties(
            fillColor(accentColorInt)
        )
        style.getLayerAs<LineLayer>(LAYER_PRIVACY_OUTLINE)?.setProperties(
            lineColor(accentColorInt)
        )
        style.getLayerAs<LineLayer>(LAYER_HEATMAP_GLOW)?.setProperties(
            lineColor(accentColorInt)
        )
        style.getLayerAs<LineLayer>(LAYER_HEATMAP_CORE)?.setProperties(
            lineColor(accentColorInt)
        )
        style.getLayerAs<CircleLayer>(LAYER_SCRUB_OUTER)?.setProperties(
            circleColor(accentColorInt)
        )
    }

    // Dynamic headlight intensity with speed & rear crimson brake-light on hard deceleration
    val effectiveSpeed = if (isReplayingRide) replaySpeedKmh else currentSpeedKmh
    val effectiveAccel = if (isReplayingRide) replayAccelMs2 else currentAccelMs2
    LaunchedEffect(activeStyle, effectiveSpeed, effectiveAccel, enableMotionEffects) {
        val style = activeStyle ?: return@LaunchedEffect
        if (!style.isFullyLoaded) return@LaunchedEffect
        val beamOpacity = if (!enableMotionEffects) 0f else (0.38f + (effectiveSpeed / 65f).coerceIn(0f, 1f) * 0.52f)
        val isBraking = enableMotionEffects && effectiveAccel < -0.55f
        style.getLayerAs<SymbolLayer>(LAYER_RIDER_CONE)?.setProperties(
            iconOpacity(beamOpacity),
            visibility(if (enableMotionEffects) Property.VISIBLE else Property.NONE)
        )
        style.getLayerAs<SymbolLayer>(LAYER_RIDER_BRAKE)?.setProperties(
            visibility(if (isBraking) Property.VISIBLE else Property.NONE),
            iconOpacity(if (isBraking) ((-effectiveAccel - 0.35f) / 1.8f).coerceIn(0.45f, 1f) else 0f)
        )
    }

    // Toggle 3D extruded buildings visibility + user-tunable minZoom threshold + house numbers
    LaunchedEffect(activeStyle, enable3dBuildings, buildings3dMinZoom, showHouseNumbers) {
        val style = activeStyle ?: return@LaunchedEffect
        if (!style.isFullyLoaded) return@LaunchedEffect
        style.getLayerAs<FillExtrusionLayer>(LAYER_3D_BUILDINGS)?.let { layer ->
            layer.minZoom = buildings3dMinZoom.coerceIn(11.0f, 16.0f)
            layer.setProperties(visibility(if (enable3dBuildings) Property.VISIBLE else Property.NONE))
        }
        val houseVis = if (showHouseNumbers) Property.VISIBLE else Property.NONE
        style.layers.forEach { layer ->
            val idLower = layer.id.lowercase()
            if (layer is SymbolLayer && (layer.id == LAYER_HOUSENUMBERS || idLower.contains("housenum") || idLower.contains("house_num"))) {
                layer.setProperties(visibility(houseVis))
            }
        }
    }

    // Reset camera padding/tilt/bearing when entering zone picker so Alignment.Center matches cameraPosition.target 100%
    LaunchedEffect(mapLibreMap, isPickingZone) {
        if (!isPickingZone) return@LaunchedEffect
        val map = mapLibreMap ?: return@LaunchedEffect
        val cur = map.cameraPosition
        val target = cur.target ?: return@LaunchedEffect
        map.moveCamera(
            CameraUpdateFactory.newCameraPosition(
                CameraPosition.Builder()
                    .target(target)
                    .zoom(maxOf(cur.zoom, 15.8))
                    .bearing(0.0)
                    .tilt(0.0)
                    .padding(0.0, 0.0, 0.0, 0.0)
                    .build()
            )
        )
        latestOnCenterChanged(target.latitude, target.longitude)
    }

    // Focus camera cleanly on tapped coordinate or edited zone with zero padding
    LaunchedEffect(mapLibreMap, zoneFocusNonce) {
        if (zoneFocusNonce <= 0) return@LaunchedEffect
        val map = mapLibreMap ?: return@LaunchedEffect
        val (fLat, fLng) = zoneFocusTarget ?: return@LaunchedEffect
        val cur = map.cameraPosition
        map.animateCamera(
            CameraUpdateFactory.newCameraPosition(
                CameraPosition.Builder()
                    .target(LatLng(fLat, fLng))
                    .zoom(maxOf(cur.zoom, 16.0))
                    .bearing(0.0)
                    .tilt(0.0)
                    .padding(0.0, 0.0, 0.0, 0.0)
                    .build()
            ),
            400
        )
        latestOnCenterChanged(fLat, fLng)
    }

    // Animate camera tilt when user taps the 1-tap 2D/3D toggle button
    LaunchedEffect(mapLibreMap, tilt3dNonce) {
        if (tilt3dNonce <= 0) return@LaunchedEffect
        val map = mapLibreMap ?: return@LaunchedEffect
        val current = map.cameraPosition
        val targetTilt = if (latestIs3dTilt) 54.0 else 0.0
        val targetZoom = if (latestIs3dTilt && current.zoom < 15.2) 16.0 else current.zoom
        map.animateCamera(
            CameraUpdateFactory.newCameraPosition(
                CameraPosition.Builder()
                    .target(current.target)
                    .zoom(targetZoom)
                    .bearing(current.bearing)
                    .tilt(targetTilt)
                    .build()
            ),
            550
        )
    }

    // OSM major arteries highlight when traffic toggle is on in MapLibre mode (live traffic runs in Yandex MapKit!)
    LaunchedEffect(activeStyle, showTrafficLayer) {
        val style = activeStyle ?: return@LaunchedEffect
        if (!style.isFullyLoaded) return@LaunchedEffect
        style.getLayerAs<LineLayer>(LAYER_ROAD_ARTERIES)?.setProperties(
            visibility(if (showTrafficLayer) Property.VISIBLE else Property.NONE)
        )
    }

    // Personal Heatmap layer (thermal visit-frequency tiers OR classic single-accent)
    LaunchedEffect(activeStyle, showHeatmap, heatmapStyleMode, heatmapTracks, accentColorInt) {
        val style = activeStyle ?: return@LaunchedEffect
        if (!style.isFullyLoaded) return@LaunchedEffect
        val source = style.getSourceAs<GeoJsonSource>(SOURCE_HEATMAP) ?: return@LaunchedEffect
        val glowLayer = style.getLayerAs<LineLayer>(LAYER_HEATMAP_GLOW)
        val coreLayer = style.getLayerAs<LineLayer>(LAYER_HEATMAP_CORE)
        if (!showHeatmap || heatmapTracks.isEmpty()) {
            source.setGeoJson(FeatureCollection.fromFeatures(emptyArray()))
            return@LaunchedEffect
        }
        if (heatmapStyleMode == "classic") {
            val features = heatmapTracks.mapNotNull { track ->
                if (track.size < 2) null
                else Feature.fromGeometry(LineString.fromLngLats(track.map { Point.fromLngLat(it.longitude, it.latitude) }))
            }
            source.setGeoJson(FeatureCollection.fromFeatures(features))
            glowLayer?.setProperties(lineColor(accentColorInt), lineWidth(9f), lineOpacity(0.14f))
            coreLayer?.setProperties(lineColor(accentColorInt), lineWidth(2.6f), lineOpacity(0.55f))
        } else {
            val tiered = HeatmapFrequencyBuilder.build(heatmapTracks)
            val features = tiered.map { seg ->
                Feature.fromGeometry(
                    LineString.fromLngLats(seg.coords.map { (lat, lng) -> Point.fromLngLat(lng, lat) })
                ).apply { addNumberProperty("tier", seg.tier) }
            }
            source.setGeoJson(FeatureCollection.fromFeatures(features))
            val colorExpr = Expression.match(
                Expression.get("tier"),
                Expression.color(Color.parseColor("#38BDF8")),
                Expression.stop(1, Expression.color(Color.parseColor("#38BDF8"))),
                Expression.stop(2, Expression.color(Color.parseColor("#22C55E"))),
                Expression.stop(3, Expression.color(Color.parseColor("#F59E0B"))),
                Expression.stop(4, Expression.color(Color.parseColor("#F43F5E")))
            )
            val coreWidthExpr = Expression.match(
                Expression.get("tier"),
                Expression.literal(2.4f),
                Expression.stop(1, Expression.literal(2.4f)),
                Expression.stop(2, Expression.literal(3.2f)),
                Expression.stop(3, Expression.literal(4.0f)),
                Expression.stop(4, Expression.literal(5.0f))
            )
            val glowWidthExpr = Expression.match(
                Expression.get("tier"),
                Expression.literal(7f),
                Expression.stop(1, Expression.literal(7f)),
                Expression.stop(2, Expression.literal(9.5f)),
                Expression.stop(3, Expression.literal(12.5f)),
                Expression.stop(4, Expression.literal(16f))
            )
            glowLayer?.setProperties(lineColor(colorExpr), lineWidth(glowWidthExpr), lineOpacity(0.24f))
            coreLayer?.setProperties(lineColor(colorExpr), lineWidth(coreWidthExpr), lineOpacity(0.82f))
        }
    }

    // GPX Guide overlay
    LaunchedEffect(activeStyle, gpxGuidePoints) {
        val style = activeStyle ?: return@LaunchedEffect
        if (!style.isFullyLoaded) return@LaunchedEffect
        val source = style.getSourceAs<GeoJsonSource>(SOURCE_GPX_GUIDE) ?: return@LaunchedEffect
        if (gpxGuidePoints.size < 2) {
            source.setGeoJson(FeatureCollection.fromFeatures(emptyArray()))
            return@LaunchedEffect
        }
        val coords = gpxGuidePoints.map { (lat, lng) -> Point.fromLngLat(lng, lat) }
        source.setGeoJson(Feature.fromGeometry(LineString.fromLngLats(coords)))
    }

    // Active A->B Navigator route + alternative routes overlay
    LaunchedEffect(activeStyle, navRoutePoints, navAltRoutePolylines, navDestPoint) {
        val style = activeStyle ?: return@LaunchedEffect
        if (!style.isFullyLoaded) return@LaunchedEffect
        val altSource = style.getSourceAs<GeoJsonSource>(SOURCE_NAV_ALT_ROUTES)
        val lineSource = style.getSourceAs<GeoJsonSource>(SOURCE_NAV_ROUTE)
        val destSource = style.getSourceAs<GeoJsonSource>(SOURCE_NAV_DEST)
        if (navAltRoutePolylines.isEmpty()) {
            altSource?.setGeoJson(FeatureCollection.fromFeatures(emptyArray()))
        } else {
            val altFeatures = navAltRoutePolylines.mapNotNull { poly ->
                if (poly.size < 2) null
                else Feature.fromGeometry(LineString.fromLngLats(poly.map { (lat, lng) -> Point.fromLngLat(lng, lat) }))
            }
            altSource?.setGeoJson(FeatureCollection.fromFeatures(altFeatures))
        }
        if (navRoutePoints.size < 2) {
            lineSource?.setGeoJson(FeatureCollection.fromFeatures(emptyArray()))
        } else {
            val coords = navRoutePoints.map { (lat, lng) -> Point.fromLngLat(lng, lat) }
            lineSource?.setGeoJson(Feature.fromGeometry(LineString.fromLngLats(coords)))
        }
        if (navDestPoint == null) {
            destSource?.setGeoJson(FeatureCollection.fromFeatures(emptyArray()))
        } else {
            destSource?.setGeoJson(Feature.fromGeometry(Point.fromLngLat(navDestPoint.second, navDestPoint.first)))
        }
    }

    // Fit bounds when new multi-route navigator options arrive
    LaunchedEffect(mapLibreMap, navBoundsNonce) {
        if (navBoundsNonce <= 0) return@LaunchedEffect
        val map = mapLibreMap ?: return@LaunchedEffect
        val allPts = buildList {
            addAll(navRoutePoints)
            navAltRoutePolylines.forEach { addAll(it) }
        }
        if (allPts.size < 2) return@LaunchedEffect
        val builder = LatLngBounds.Builder()
        allPts.forEach { (lat, lng) -> builder.include(LatLng(lat, lng)) }
        val sidePad = with(density) { 44.dp.roundToPx() }
        val topPad = statusBarTopPx + with(density) { 74.dp.roundToPx() }
        val bottomPad = with(density) { 360.dp.roundToPx() }
        runCatching {
            map.animateCamera(
                CameraUpdateFactory.newLatLngBounds(builder.build(), sidePad, topPad, sidePad, bottomPad),
                650
            )
        }
    }

    // Track editor vertices, selected point & cut-range red preview overlay
    LaunchedEffect(activeStyle, isEditingTrack, editVertices, editAddedVertices, editSelectedPoint, editCutPreviewCoords) {
        val style = activeStyle ?: return@LaunchedEffect
        if (!style.isFullyLoaded) return@LaunchedEffect
        val src = style.getSourceAs<GeoJsonSource>(SOURCE_EDIT_VERTICES) ?: return@LaunchedEffect
        val addedSrc = style.getSourceAs<GeoJsonSource>(SOURCE_EDIT_ADDED) ?: return@LaunchedEffect
        val cutSrc = style.getSourceAs<GeoJsonSource>(SOURCE_EDIT_CUT_PREVIEW)
        val selSrc = style.getSourceAs<GeoJsonSource>(SOURCE_EDIT_SELECTED)
        if (!isEditingTrack) {
            src.setGeoJson(FeatureCollection.fromFeatures(emptyArray()))
            addedSrc.setGeoJson(FeatureCollection.fromFeatures(emptyArray()))
            cutSrc?.setGeoJson(FeatureCollection.fromFeatures(emptyArray()))
            selSrc?.setGeoJson(FeatureCollection.fromFeatures(emptyArray()))
            return@LaunchedEffect
        }
        val step = ((editVertices.size - 1) / 350).coerceAtLeast(1)
        val sampled = ArrayList<Feature>()
        var i = 0
        while (i < editVertices.size) {
            val (lat, lng) = editVertices[i]
            sampled.add(Feature.fromGeometry(Point.fromLngLat(lng, lat)))
            i += step
        }
        src.setGeoJson(FeatureCollection.fromFeatures(sampled))
        val addedFeats = editAddedVertices.map { (lat, lng) ->
            Feature.fromGeometry(Point.fromLngLat(lng, lat))
        }
        addedSrc.setGeoJson(FeatureCollection.fromFeatures(addedFeats))
        if (editCutPreviewCoords.size >= 2) {
            cutSrc?.setGeoJson(
                Feature.fromGeometry(LineString.fromLngLats(editCutPreviewCoords.map { (lat, lng) -> Point.fromLngLat(lng, lat) }))
            )
        } else {
            cutSrc?.setGeoJson(FeatureCollection.fromFeatures(emptyArray()))
        }
        if (editSelectedPoint != null) {
            selSrc?.setGeoJson(Feature.fromGeometry(Point.fromLngLat(editSelectedPoint.second, editSelectedPoint.first)))
        } else {
            selSrc?.setGeoJson(FeatureCollection.fromFeatures(emptyArray()))
        }
    }

    // Music pin markers on inspected ride
    LaunchedEffect(activeStyle, inspectedRideId, musicPins) {
        val style = activeStyle ?: return@LaunchedEffect
        if (!style.isFullyLoaded) return@LaunchedEffect
        val source = style.getSourceAs<GeoJsonSource>(SOURCE_MUSIC_PINS) ?: return@LaunchedEffect
        if (inspectedRideId == null || musicPins.isEmpty()) {
            source.setGeoJson(FeatureCollection.fromFeatures(emptyArray()))
            return@LaunchedEffect
        }
        val features = musicPins.map { pin ->
            Feature.fromGeometry(Point.fromLngLat(pin.longitude, pin.latitude))
        }
        source.setGeoJson(FeatureCollection.fromFeatures(features))
    }

    // Scrubbing / soundtrack focus marker (hidden during animated replay so user's marker shines)
    LaunchedEffect(activeStyle, inspectedFocusPoint, isReplayingRide) {
        val style = activeStyle ?: return@LaunchedEffect
        if (!style.isFullyLoaded) return@LaunchedEffect
        val source = style.getSourceAs<GeoJsonSource>(SOURCE_SCRUB) ?: return@LaunchedEffect
        if (inspectedFocusPoint == null || isReplayingRide) {
            source.setGeoJson(FeatureCollection.fromFeatures(emptyArray()))
        } else {
            source.setGeoJson(
                Feature.fromGeometry(Point.fromLngLat(inspectedFocusPoint.longitude, inspectedFocusPoint.latitude))
            )
        }
    }

    // Animated ride replay marker update (renders user's selected Курсор / Точка / Своё фото!)
    val lastReplayCamMs = remember { object { var value = 0L } }
    LaunchedEffect(activeStyle, mapLibreMap, inspectedRideId, isReplayingRide, replayPosition, replayFollowCamera) {
        val style = activeStyle ?: return@LaunchedEffect
        if (!style.isFullyLoaded) return@LaunchedEffect
        if (inspectedRideId != null && isReplayingRide && replayPosition != null) {
            riderAnimHolder.animator?.cancel()
            riderAnimHolder.currentLat = replayPosition.latitude
            riderAnimHolder.currentLng = replayPosition.longitude
            riderAnimHolder.currentBearing = replayPosition.bearingDeg
            updateRiderSource(style, replayPosition.latitude, replayPosition.longitude, replayPosition.bearingDeg)

            val map = mapLibreMap
            val now = android.os.SystemClock.elapsedRealtime()
            if (map != null && replayFollowCamera && (now - lastReplayCamMs.value >= 160L)) {
                lastReplayCamMs.value = now
                val cur = map.cameraPosition
                val viewH = mapView.height.toDouble().coerceAtLeast(800.0)
                map.easeCamera(
                    CameraUpdateFactory.newCameraPosition(
                        CameraPosition.Builder()
                            .target(LatLng(replayPosition.latitude, replayPosition.longitude))
                            .zoom(cur.zoom)
                            .tilt(cur.tilt)
                            .bearing(if (latestIs3dTilt) replayPosition.bearingDeg.toDouble() else cur.bearing)
                            .padding(0.0, 0.0, 0.0, viewH * 0.16)
                            .build()
                    ),
                    155
                )
            }
        } else if (inspectedRideId != null && !isReplayingRide) {
            style.getSourceAs<GeoJsonSource>(SOURCE_RIDER)?.setGeoJson(FeatureCollection.fromFeatures(emptyArray()))
        }
    }

    // Fly camera to focused point when user taps a track in ride soundtrack
    LaunchedEffect(mapLibreMap, focusCameraNonce) {
        if (focusCameraNonce <= 0) return@LaunchedEffect
        val map = mapLibreMap ?: return@LaunchedEffect
        val pt = inspectedFocusPoint ?: return@LaunchedEffect
        val bottomPad = inspectedSheetBottomPaddingPx.coerceAtLeast(with(density) { 280.dp.roundToPx() })
        map.animateCamera(
            CameraUpdateFactory.newCameraPosition(
                CameraPosition.Builder()
                    .target(LatLng(pt.latitude, pt.longitude))
                    .zoom(maxOf(map.cameraPosition.zoom, 16.5))
                    .tilt(0.0)
                    .padding(0.0, 0.0, 0.0, bottomPad.toDouble())
                    .build()
            ),
            550
        )
    }

    // Adjust logo & attribution margins with live insets so nothing overlaps HUD pills
    LaunchedEffect(mapLibreMap, statusBarTopPx, navBarBottomPx) {
        val map = mapLibreMap ?: return@LaunchedEffect
        val padSide = with(density) { 14.dp.roundToPx() }
        val topMargin = statusBarTopPx + with(density) { 54.dp.roundToPx() }
        map.uiSettings.isCompassEnabled = false
        map.uiSettings.isLogoEnabled = true
        map.uiSettings.isAttributionEnabled = true
        map.uiSettings.setLogoMargins(padSide, topMargin, padSide, padSide)
        map.uiSettings.setAttributionMargins(padSide + with(density) { 92.dp.roundToPx() }, topMargin, padSide, padSide)
    }

    // Render privacy zones on map (+ live draft circle while picking a new zone)
    LaunchedEffect(activeStyle, privacyZones, draftPrivacyZone) {
        val style = activeStyle ?: return@LaunchedEffect
        if (!style.isFullyLoaded) return@LaunchedEffect
        val source = style.getSourceAs<GeoJsonSource>(SOURCE_PRIVACY_ZONES) ?: return@LaunchedEffect
        val allZones = if (draftPrivacyZone != null) privacyZones + draftPrivacyZone else privacyZones
        val features = allZones.map { zone ->
            Feature.fromGeometry(buildCirclePolygon(zone.latitude, zone.longitude, zone.radiusMeters))
        }
        source.setGeoJson(FeatureCollection.fromFeatures(features))
    }

    // Render GPS Freeze Zones (ice-cyan circles for bridge elevators / tunnels)
    LaunchedEffect(activeStyle, freezeZones, draftFreezeZone) {
        val style = activeStyle ?: return@LaunchedEffect
        if (!style.isFullyLoaded) return@LaunchedEffect
        val source = style.getSourceAs<GeoJsonSource>(SOURCE_FREEZE_ZONES) ?: return@LaunchedEffect
        val allZones = if (draftFreezeZone != null) freezeZones + draftFreezeZone else freezeZones
        val features = allZones.map { zone ->
            Feature.fromGeometry(buildCirclePolygon(zone.latitude, zone.longitude, zone.radiusMeters))
        }
        source.setGeoJson(FeatureCollection.fromFeatures(features))
    }

    // Render red shock/impact pins on inspected historical rides
    LaunchedEffect(activeStyle, inspectedRideId, impactPins) {
        val style = activeStyle ?: return@LaunchedEffect
        if (!style.isFullyLoaded) return@LaunchedEffect
        val source = style.getSourceAs<GeoJsonSource>(SOURCE_IMPACT_PINS) ?: return@LaunchedEffect
        if (inspectedRideId == null || impactPins.isEmpty()) {
            source.setGeoJson(FeatureCollection.fromFeatures(emptyArray()))
            return@LaunchedEffect
        }
        val features = impactPins.map { (lat, lng) ->
            Feature.fromGeometry(Point.fromLngLat(lng, lat))
        }
        source.setGeoJson(FeatureCollection.fromFeatures(features))
    }

    // Render track (either inspected historical ride or active live track)
    val pointsToDraw = if (inspectedRideId != null) inspectedRidePoints else activeTrackPoints
    LaunchedEffect(activeStyle, pointsToDraw) {
        val style = activeStyle ?: return@LaunchedEffect
        if (!style.isFullyLoaded) return@LaunchedEffect
        val source = style.getSourceAs<GeoJsonSource>(SOURCE_TRACK) ?: return@LaunchedEffect
        val gradientLayer = style.getLayerAs<LineLayer>(LAYER_TRACK_GRADIENT)

        if (pointsToDraw.size < 2) {
            source.setGeoJson(FeatureCollection.fromFeatures(emptyArray()))
            return@LaunchedEffect
        }

        val lineCoords = pointsToDraw.map { Point.fromLngLat(it.longitude, it.latitude) }
        val feature = Feature.fromGeometry(LineString.fromLngLats(lineCoords))
        source.setGeoJson(feature)

        val gradientExpr = SpeedGradientBuilder.buildExpression(pointsToDraw)
        gradientLayer?.setProperties(lineGradient(gradientExpr))
    }

    // Smoothly animate rider marker & handle FOLLOW / COURSE_UP camera
    LaunchedEffect(activeStyle, mapLibreMap, riderPosition, cameraMode, recenterNonce, inspectedRideId) {
        val map = mapLibreMap ?: return@LaunchedEffect
        val style = activeStyle

        if (riderPosition != null && inspectedRideId == null) {
            val targetLat = riderPosition.latitude
            val targetLng = riderPosition.longitude
            val targetBearing = riderPosition.bearingDeg

            if (!riderAnimHolder.hasInitialized) {
                riderAnimHolder.currentLat = targetLat
                riderAnimHolder.currentLng = targetLng
                riderAnimHolder.currentBearing = targetBearing
                riderAnimHolder.hasInitialized = true
                if (style != null && style.isFullyLoaded) {
                    updateRiderSource(style, targetLat, targetLng, targetBearing)
                }
            } else {
                val startLat = riderAnimHolder.currentLat
                val startLng = riderAnimHolder.currentLng
                val startBearing = riderAnimHolder.currentBearing
                val deltaBearing = shortestAngleDiff(startBearing, targetBearing)

                riderAnimHolder.animator?.cancel()
                riderAnimHolder.animator = ValueAnimator.ofFloat(0f, 1f).apply {
                    duration = 420L
                    interpolator = LinearInterpolator()
                    addUpdateListener { va ->
                        val f = va.animatedFraction
                        val lat = startLat + (targetLat - startLat) * f
                        val lng = startLng + (targetLng - startLng) * f
                        val brg = ((startBearing + deltaBearing * f) + 360f) % 360f
                        riderAnimHolder.currentLat = lat
                        riderAnimHolder.currentLng = lng
                        riderAnimHolder.currentBearing = brg
                        val s = activeStyle
                        if (s != null && s.isFullyLoaded) {
                            updateRiderSource(s, lat, lng, brg)
                        }
                    }
                    start()
                }
            }

            if (!hasCenteredOnRealUser) {
                hasCenteredOnRealUser = true
                applyCameraForMode(
                    map = map,
                    mapView = mapView,
                    mode = if (cameraMode == CameraMode.FREE) CameraMode.FOLLOW else cameraMode,
                    lat = targetLat,
                    lng = targetLng,
                    bearing = targetBearing,
                    is3dTiltActive = latestIs3dTilt,
                    animateMs = 600
                )
            } else if (cameraMode == CameraMode.FOLLOW || cameraMode == CameraMode.COURSE_UP) {
                applyCameraForMode(
                    map = map,
                    mapView = mapView,
                    mode = cameraMode,
                    lat = targetLat,
                    lng = targetLng,
                    bearing = targetBearing,
                    is3dTiltActive = latestIs3dTilt,
                    animateMs = 450
                )
            }
        }
    }

    // Explicit recenter trigger
    LaunchedEffect(recenterNonce) {
        if (recenterNonce <= 0) return@LaunchedEffect
        val map = mapLibreMap ?: return@LaunchedEffect
        val pos = riderPosition ?: return@LaunchedEffect
        if (inspectedRideId != null) return@LaunchedEffect
        val targetMode = if (cameraMode == CameraMode.FREE) CameraMode.FOLLOW else cameraMode
        applyCameraForMode(
            map = map,
            mapView = mapView,
            mode = targetMode,
            lat = pos.latitude,
            lng = pos.longitude,
            bearing = pos.bearingDeg,
            is3dTiltActive = latestIs3dTilt,
            animateMs = 550
        )
    }

    // Fit LatLngBounds ONLY once per newly inspected ride (never hijacks camera during Edit or Replay!)
    LaunchedEffect(mapLibreMap, inspectedRideId, isEditingTrack, isReplayingRide) {
        if (inspectedRideId == null) {
            lastFittedRideId = null
            return@LaunchedEffect
        }
        if (isEditingTrack || isReplayingRide) return@LaunchedEffect
        if (lastFittedRideId == inspectedRideId) return@LaunchedEffect
        val map = mapLibreMap ?: return@LaunchedEffect
        if (inspectedRidePoints.isEmpty()) return@LaunchedEffect
        lastFittedRideId = inspectedRideId

        val sidePad = with(density) { 48.dp.roundToPx() }
        val topPad = statusBarTopPx + with(density) { 76.dp.roundToPx() }
        val bottomPad = inspectedSheetBottomPaddingPx.coerceAtLeast(with(density) { 280.dp.roundToPx() })

        if (inspectedRidePoints.size == 1) {
            val pt = inspectedRidePoints.first()
            map.animateCamera(
                CameraUpdateFactory.newCameraPosition(
                    CameraPosition.Builder()
                        .target(LatLng(pt.latitude, pt.longitude))
                        .zoom(16.0)
                        .tilt(0.0)
                        .bearing(0.0)
                        .padding(0.0, 0.0, 0.0, bottomPad.toDouble())
                        .build()
                ),
                600
            )
            return@LaunchedEffect
        }

        val builder = LatLngBounds.Builder()
        inspectedRidePoints.forEach { builder.include(LatLng(it.latitude, it.longitude)) }
        val bounds = builder.build()
        map.animateCamera(
            CameraUpdateFactory.newLatLngBounds(bounds, sidePad, topPad, sidePad, bottomPad),
            700
        )
    }

    AndroidView(
        factory = { mapView },
        modifier = modifier
    )
}

private suspend fun suspendCancellableCoroutineMap(mapView: MapView): MapLibreMap =
    kotlinx.coroutines.suspendCancellableCoroutine { cont ->
        mapView.getMapAsync { map ->
            if (cont.isActive) {
                cont.resume(map)
            }
        }
    }

private fun configureMapUiAndListeners(
    map: MapLibreMap,
    onGesture: () -> Unit,
    onCameraIdle: () -> Unit,
    onCameraMove: () -> Unit = {},
    onClick: (Double, Double) -> Unit,
    onLongClick: (Double, Double) -> Unit
) {
    map.uiSettings.apply {
        isCompassEnabled = false
        isTiltGesturesEnabled = true
        isRotateGesturesEnabled = true
        isScrollGesturesEnabled = true
        isZoomGesturesEnabled = true
        isQuickZoomGesturesEnabled = true
    }
    var lastMoveReportMs = 0L
    map.addOnCameraMoveStartedListener { reason ->
        if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) {
            onGesture()
        }
    }
    map.addOnCameraMoveListener {
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - lastMoveReportMs >= 45L) {
            lastMoveReportMs = now
            onCameraMove()
        }
    }
    map.addOnCameraIdleListener {
        onCameraIdle()
    }
    map.addOnMapClickListener { point ->
        onClick(point.latitude, point.longitude)
        false
    }
    map.addOnMapLongClickListener { point ->
        onLongClick(point.latitude, point.longitude)
        true
    }
}

private fun setupStyleLayers(style: Style, accentColorInt: Int, isLightStyle: Boolean = false) {
    // 0. 3D Extruded Buildings, road arteries fallback & house numbers (OpenMapTiles)
    if (style.getSource("openmaptiles") != null && style.getLayer(LAYER_3D_BUILDINGS) == null) {
        val buildings3d = FillExtrusionLayer(LAYER_3D_BUILDINGS, "openmaptiles").apply {
            sourceLayer = "building"
            minZoom = 14.0f
            setProperties(
                fillExtrusionColor(if (isLightStyle) "#CBD5E1" else "#1F2A3D"),
                fillExtrusionHeight(
                    Expression.coalesce(Expression.get("render_height"), Expression.literal(10.0))
                ),
                fillExtrusionBase(
                    Expression.coalesce(Expression.get("render_min_height"), Expression.literal(0.0))
                ),
                fillExtrusionOpacity(0.82f)
            )
        }
        style.addLayer(buildings3d)
    }

    if (style.getSource("openmaptiles") != null && style.getLayer(LAYER_ROAD_ARTERIES) == null) {
        val arteries = LineLayer(LAYER_ROAD_ARTERIES, "openmaptiles").apply {
            sourceLayer = "transportation"
            minZoom = 11.0f
            setFilter(
                Expression.any(
                    Expression.eq(Expression.get("class"), Expression.literal("motorway")),
                    Expression.eq(Expression.get("class"), Expression.literal("trunk")),
                    Expression.eq(Expression.get("class"), Expression.literal("primary")),
                    Expression.eq(Expression.get("class"), Expression.literal("secondary"))
                )
            )
            setProperties(
                lineColor(
                    Expression.match(
                        Expression.get("class"),
                        Expression.color(Color.parseColor("#EF4444")),
                        Expression.stop("motorway", Expression.color(Color.parseColor("#EF4444"))),
                        Expression.stop("trunk", Expression.color(Color.parseColor("#F97316"))),
                        Expression.stop("primary", Expression.color(Color.parseColor("#F59E0B"))),
                        Expression.stop("secondary", Expression.color(Color.parseColor("#22C55E")))
                    )
                ),
                lineWidth(
                    Expression.interpolate(
                        Expression.linear(),
                        Expression.zoom(),
                        Expression.stop(11, 2.0f),
                        Expression.stop(15, 4.5f),
                        Expression.stop(18, 7.0f)
                    )
                ),
                lineOpacity(0.55f),
                lineCap(Property.LINE_CAP_ROUND),
                lineJoin(Property.LINE_JOIN_ROUND),
                visibility(Property.NONE)
            )
        }
        style.addLayer(arteries)
    }

    // House numbers overlay for OpenMapTiles-based styles (subtle & unobtrusive!)
    val subtleHouseTextSize = Expression.interpolate(
        Expression.linear(),
        Expression.zoom(),
        Expression.stop(16.2, 8.0f),
        Expression.stop(18.5, 9.8f)
    )
    val subtleHouseColor = if (isLightStyle) "#64748B" else "#7E8BA0"
    val subtleHouseHalo = if (isLightStyle) "#F8FAFC" else "#0D131F"

    style.layers.forEach { layer ->
        val idLower = layer.id.lowercase()
        if (layer is SymbolLayer && layer.id != LAYER_HOUSENUMBERS &&
            (idLower.contains("housenum") || idLower.contains("house_num"))
        ) {
            layer.minZoom = 16.2f
            layer.setProperties(
                textSize(subtleHouseTextSize),
                textOpacity(0.45f),
                textColor(subtleHouseColor),
                textHaloColor(subtleHouseHalo),
                textHaloWidth(0.65f)
            )
        }
    }

    if (style.getSource("openmaptiles") != null && style.getLayer(LAYER_HOUSENUMBERS) == null) {
        val houseLayer = SymbolLayer(LAYER_HOUSENUMBERS, "openmaptiles").apply {
            sourceLayer = "housenumber"
            minZoom = 16.2f
            setProperties(
                textField(Expression.get("housenumber")),
                textFont(arrayOf("Noto Sans Regular")),
                textSize(subtleHouseTextSize),
                textOpacity(0.46f),
                textColor(subtleHouseColor),
                textHaloColor(subtleHouseHalo),
                textHaloWidth(0.65f),
                textAllowOverlap(false)
            )
        }
        style.addLayer(houseLayer)
    }

    // 1. Privacy zones layer (below track)
    if (style.getSource(SOURCE_PRIVACY_ZONES) == null) {
        style.addSource(GeoJsonSource(SOURCE_PRIVACY_ZONES))
    }
    if (style.getLayer(LAYER_PRIVACY_FILL) == null) {
        style.addLayer(
            FillLayer(LAYER_PRIVACY_FILL, SOURCE_PRIVACY_ZONES).withProperties(
                fillColor(accentColorInt),
                fillOpacity(0.10f)
            )
        )
    }
    if (style.getLayer(LAYER_PRIVACY_OUTLINE) == null) {
        style.addLayer(
            LineLayer(LAYER_PRIVACY_OUTLINE, SOURCE_PRIVACY_ZONES).withProperties(
                lineColor(accentColorInt),
                lineOpacity(0.45f),
                lineWidth(1.5f)
            )
        )
    }

    // 1a. GPS Freeze zones layer (ice-cyan, distinct from privacy zones)
    if (style.getSource(SOURCE_FREEZE_ZONES) == null) {
        style.addSource(GeoJsonSource(SOURCE_FREEZE_ZONES))
    }
    if (style.getLayer(LAYER_FREEZE_FILL) == null) {
        style.addLayer(
            FillLayer(LAYER_FREEZE_FILL, SOURCE_FREEZE_ZONES).withProperties(
                fillColor(Color.parseColor("#38BDF8")),
                fillOpacity(0.14f)
            )
        )
    }
    if (style.getLayer(LAYER_FREEZE_OUTLINE) == null) {
        style.addLayer(
            LineLayer(LAYER_FREEZE_OUTLINE, SOURCE_FREEZE_ZONES).withProperties(
                lineColor(Color.parseColor("#38BDF8")),
                lineOpacity(0.75f),
                lineWidth(2.0f),
                lineDasharray(arrayOf(2.0f, 1.5f))
            )
        )
    }

    // 1a2. Road impact / shock markers for inspected rides
    if (style.getSource(SOURCE_IMPACT_PINS) == null) {
        style.addSource(GeoJsonSource(SOURCE_IMPACT_PINS))
    }
    if (style.getLayer(LAYER_IMPACT_PINS) == null) {
        style.addLayer(
            CircleLayer(LAYER_IMPACT_PINS, SOURCE_IMPACT_PINS).withProperties(
                circleRadius(6.5f),
                circleColor(Color.parseColor("#EF4444")),
                circleStrokeColor(Color.WHITE),
                circleStrokeWidth(2.0f)
            )
        )
    }

    // 1b. Personal heatmap (below active track)
    if (style.getSource(SOURCE_HEATMAP) == null) {
        style.addSource(GeoJsonSource(SOURCE_HEATMAP))
    }
    if (style.getLayer(LAYER_HEATMAP_GLOW) == null) {
        style.addLayer(
            LineLayer(LAYER_HEATMAP_GLOW, SOURCE_HEATMAP).withProperties(
                lineWidth(9f),
                lineColor(accentColorInt),
                lineOpacity(0.14f),
                lineCap(Property.LINE_CAP_ROUND),
                lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
    }
    if (style.getLayer(LAYER_HEATMAP_CORE) == null) {
        style.addLayer(
            LineLayer(LAYER_HEATMAP_CORE, SOURCE_HEATMAP).withProperties(
                lineWidth(2.6f),
                lineColor(accentColorInt),
                lineOpacity(0.55f),
                lineCap(Property.LINE_CAP_ROUND),
                lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
    }

    // 1c. GPX Guide dashed polyline
    if (style.getSource(SOURCE_GPX_GUIDE) == null) {
        style.addSource(GeoJsonSource(SOURCE_GPX_GUIDE))
    }
    if (style.getLayer(LAYER_GPX_GUIDE) == null) {
        style.addLayer(
            LineLayer(LAYER_GPX_GUIDE, SOURCE_GPX_GUIDE).withProperties(
                lineWidth(3.5f),
                lineColor(Color.parseColor("#38BDF8")),
                lineOpacity(0.85f),
                lineDasharray(arrayOf(2.0f, 2.0f)),
                lineCap(Property.LINE_CAP_ROUND),
                lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
    }

    // 2. Two-layer route track (MUST use withLineMetrics(true) for lineGradient)
    if (style.getSource(SOURCE_TRACK) == null) {
        style.addSource(
            GeoJsonSource(
                SOURCE_TRACK,
                GeoJsonOptions().withLineMetrics(true)
            )
        )
    }
    if (style.getLayer(LAYER_TRACK_CASING) == null) {
        style.addLayer(
            LineLayer(LAYER_TRACK_CASING, SOURCE_TRACK).withProperties(
                lineWidth(10.5f),
                lineColor(Color.parseColor("#050508")),
                lineOpacity(0.85f),
                lineCap(Property.LINE_CAP_ROUND),
                lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
    }
    if (style.getLayer(LAYER_TRACK_GRADIENT) == null) {
        style.addLayer(
            LineLayer(LAYER_TRACK_GRADIENT, SOURCE_TRACK).withProperties(
                lineWidth(5.5f),
                lineCap(Property.LINE_CAP_ROUND),
                lineJoin(Property.LINE_JOIN_ROUND),
                lineGradient(
                    Expression.interpolate(
                        Expression.linear(),
                        Expression.lineProgress(),
                        Expression.stop(0.0, Expression.color(Color.parseColor("#00E5FF"))),
                        Expression.stop(1.0, Expression.color(Color.parseColor("#C6FF00")))
                    )
                )
            )
        )
    }

    // 2b. Music pins on inspected route
    style.addImage(IMAGE_MUSIC_PIN, RiderMarkerBitmaps.createMusicPinBitmap(accentColorInt))
    if (style.getSource(SOURCE_MUSIC_PINS) == null) {
        style.addSource(GeoJsonSource(SOURCE_MUSIC_PINS))
    }
    if (style.getLayer(LAYER_MUSIC_PINS) == null) {
        style.addLayer(
            SymbolLayer(LAYER_MUSIC_PINS, SOURCE_MUSIC_PINS).withProperties(
                iconImage(IMAGE_MUSIC_PIN),
                iconAllowOverlap(true),
                iconIgnorePlacement(true)
            )
        )
    }

    // 2c. Chart scrub / soundtrack focus marker
    if (style.getSource(SOURCE_SCRUB) == null) {
        style.addSource(GeoJsonSource(SOURCE_SCRUB))
    }
    if (style.getLayer(LAYER_SCRUB_OUTER) == null) {
        style.addLayer(
            CircleLayer(LAYER_SCRUB_OUTER, SOURCE_SCRUB).withProperties(
                circleRadius(13f),
                circleColor(accentColorInt),
                circleOpacity(0.35f)
            )
        )
    }
    if (style.getLayer(LAYER_SCRUB_CORE) == null) {
        style.addLayer(
            CircleLayer(LAYER_SCRUB_CORE, SOURCE_SCRUB).withProperties(
                circleRadius(6.5f),
                circleColor(Color.WHITE),
                circleStrokeColor(Color.parseColor("#050508")),
                circleStrokeWidth(2f)
            )
        )
    }

    // 2d. Active A->B navigator route + alternatives & destination marker (below rider beacon)
    if (style.getSource(SOURCE_NAV_ALT_ROUTES) == null) {
        style.addSource(GeoJsonSource(SOURCE_NAV_ALT_ROUTES))
    }
    if (style.getLayer(LAYER_NAV_ALT_ROUTES) == null) {
        style.addLayer(
            LineLayer(LAYER_NAV_ALT_ROUTES, SOURCE_NAV_ALT_ROUTES).withProperties(
                lineWidth(4.5f),
                lineColor(Color.parseColor("#94A3B8")),
                lineOpacity(0.62f),
                lineCap(Property.LINE_CAP_ROUND),
                lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
    }
    if (style.getSource(SOURCE_NAV_ROUTE) == null) {
        style.addSource(GeoJsonSource(SOURCE_NAV_ROUTE))
    }
    if (style.getLayer(LAYER_NAV_ROUTE_CASING) == null) {
        style.addLayer(
            LineLayer(LAYER_NAV_ROUTE_CASING, SOURCE_NAV_ROUTE).withProperties(
                lineWidth(9.5f),
                lineColor(Color.parseColor("#08101C")),
                lineOpacity(0.85f),
                lineCap(Property.LINE_CAP_ROUND),
                lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
    }
    if (style.getLayer(LAYER_NAV_ROUTE_LINE) == null) {
        style.addLayer(
            LineLayer(LAYER_NAV_ROUTE_LINE, SOURCE_NAV_ROUTE).withProperties(
                lineWidth(5.5f),
                lineColor(Color.parseColor("#38BDF8")),
                lineOpacity(0.95f),
                lineCap(Property.LINE_CAP_ROUND),
                lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
    }
    if (style.getSource(SOURCE_NAV_DEST) == null) {
        style.addSource(GeoJsonSource(SOURCE_NAV_DEST))
    }
    if (style.getLayer(LAYER_NAV_DEST) == null) {
        style.addLayer(
            CircleLayer(LAYER_NAV_DEST, SOURCE_NAV_DEST).withProperties(
                circleRadius(9f),
                circleColor(Color.parseColor("#38BDF8")),
                circleStrokeColor(Color.WHITE),
                circleStrokeWidth(2.8f)
            )
        )
    }

    // 2e. Track editor vertices & newly added artificial GPS waypoints
    if (style.getSource(SOURCE_EDIT_VERTICES) == null) {
        style.addSource(GeoJsonSource(SOURCE_EDIT_VERTICES))
    }
    if (style.getLayer(LAYER_EDIT_VERTICES) == null) {
        style.addLayer(
            CircleLayer(LAYER_EDIT_VERTICES, SOURCE_EDIT_VERTICES).withProperties(
                circleRadius(4f),
                circleColor(Color.parseColor("#E2E8F0")),
                circleOpacity(0.65f),
                circleStrokeColor(Color.parseColor("#0B0F17")),
                circleStrokeWidth(1.2f)
            )
        )
    }
    if (style.getSource(SOURCE_EDIT_ADDED) == null) {
        style.addSource(GeoJsonSource(SOURCE_EDIT_ADDED))
    }
    if (style.getLayer(LAYER_EDIT_ADDED) == null) {
        style.addLayer(
            CircleLayer(LAYER_EDIT_ADDED, SOURCE_EDIT_ADDED).withProperties(
                circleRadius(7f),
                circleColor(Color.parseColor("#22C55E")),
                circleStrokeColor(Color.WHITE),
                circleStrokeWidth(2.2f)
            )
        )
    }
    if (style.getSource(SOURCE_EDIT_CUT_PREVIEW) == null) {
        style.addSource(GeoJsonSource(SOURCE_EDIT_CUT_PREVIEW))
    }
    if (style.getLayer(LAYER_EDIT_CUT_PREVIEW) == null) {
        style.addLayer(
            LineLayer(LAYER_EDIT_CUT_PREVIEW, SOURCE_EDIT_CUT_PREVIEW).withProperties(
                lineWidth(7.5f),
                lineColor(Color.parseColor("#EF4444")),
                lineOpacity(0.95f),
                lineCap(Property.LINE_CAP_ROUND),
                lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
    }
    if (style.getSource(SOURCE_EDIT_SELECTED) == null) {
        style.addSource(GeoJsonSource(SOURCE_EDIT_SELECTED))
    }
    if (style.getLayer(LAYER_EDIT_SELECTED) == null) {
        style.addLayer(
            CircleLayer(LAYER_EDIT_SELECTED, SOURCE_EDIT_SELECTED).withProperties(
                circleRadius(9f),
                circleColor(Color.parseColor("#38BDF8")),
                circleStrokeColor(Color.WHITE),
                circleStrokeWidth(2.5f)
            )
        )
    }

    // 3. Crisp procedural 3D rider marker + headlight & brake glow
    style.addImage(IMAGE_RIDER_CONE, RiderMarkerBitmaps.createHeadlightBeamBitmap())
    style.addImage(IMAGE_RIDER_BRAKE, RiderMarkerBitmaps.createBrakeLightBitmap())
    style.addImage(
        IMAGE_RIDER_AVATAR,
        RiderMarkerBitmaps.createRiderMarkerBitmap(RiderMarkerStyle.ARROW, accentColorInt, isLightStyle)
    )
    if (style.getSource(SOURCE_RIDER) == null) {
        style.addSource(GeoJsonSource(SOURCE_RIDER))
    }
    if (style.getLayer(LAYER_RIDER_CONE) == null) {
        style.addLayer(
            SymbolLayer(LAYER_RIDER_CONE, SOURCE_RIDER).withProperties(
                iconImage(IMAGE_RIDER_CONE),
                iconSize(0.75f),
                iconRotate(Expression.get("bearing")),
                iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
                iconAllowOverlap(true),
                iconIgnorePlacement(true),
                iconOpacity(0.42f)
            )
        )
    }
    if (style.getLayer(LAYER_RIDER_BRAKE) == null) {
        style.addLayer(
            SymbolLayer(LAYER_RIDER_BRAKE, SOURCE_RIDER).withProperties(
                iconImage(IMAGE_RIDER_BRAKE),
                iconSize(0.60f),
                iconRotate(Expression.get("bearing")),
                iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
                iconAllowOverlap(true),
                iconIgnorePlacement(true),
                visibility(Property.NONE)
            )
        )
    }
    if (style.getLayer(LAYER_RIDER_PULSE) == null) {
        style.addLayer(
            CircleLayer(LAYER_RIDER_PULSE, SOURCE_RIDER).withProperties(
                circleRadius(14f),
                circleColor(accentColorInt),
                circleOpacity(0.35f),
                visibility(Property.NONE)
            )
        )
    }
    if (style.getLayer(LAYER_RIDER_OUTER) == null) {
        style.addLayer(
            CircleLayer(LAYER_RIDER_OUTER, SOURCE_RIDER).withProperties(
                circleRadius(9f),
                circleColor(Color.parseColor("#000000")),
                circleStrokeColor(Color.parseColor("#F4F4F5")),
                circleStrokeWidth(2f),
                visibility(Property.NONE)
            )
        )
    }
    if (style.getLayer(LAYER_RIDER_CORE) == null) {
        style.addLayer(
            CircleLayer(LAYER_RIDER_CORE, SOURCE_RIDER).withProperties(
                circleRadius(5.5f),
                circleColor(accentColorInt),
                visibility(Property.NONE)
            )
        )
    }
    if (style.getLayer(LAYER_RIDER_AVATAR) == null) {
        style.addLayer(
            SymbolLayer(LAYER_RIDER_AVATAR, SOURCE_RIDER).withProperties(
                iconImage(IMAGE_RIDER_AVATAR),
                iconAllowOverlap(true),
                iconIgnorePlacement(true),
                iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_VIEWPORT),
                visibility(Property.VISIBLE)
            )
        )
    }
}

private fun updateRiderSource(style: Style, lat: Double, lng: Double, bearing: Float) {
    val source = style.getSourceAs<GeoJsonSource>(SOURCE_RIDER) ?: return
    val feature = Feature.fromGeometry(Point.fromLngLat(lng, lat)).apply {
        addNumberProperty("bearing", bearing)
    }
    source.setGeoJson(feature)
}

private fun applyCameraForMode(
    map: MapLibreMap,
    mapView: MapView,
    mode: CameraMode,
    lat: Double,
    lng: Double,
    bearing: Float,
    is3dTiltActive: Boolean,
    animateMs: Int
) {
    val currentZoom = map.cameraPosition.zoom
    val viewHeight = mapView.height.toDouble().coerceAtLeast(800.0)
    val builder = CameraPosition.Builder()
        .target(LatLng(lat, lng))

    when (mode) {
        CameraMode.FOLLOW -> {
            builder
                .bearing(0.0)
                .tilt(if (is3dTiltActive) 54.0 else 0.0)
                .zoom(if (currentZoom < 15.0) 16.5 else currentZoom)
                .padding(0.0, 0.0, 0.0, viewHeight * 0.14)
        }
        CameraMode.COURSE_UP -> {
            builder
                .bearing(bearing.toDouble())
                .tilt(if (is3dTiltActive) 56.0 else 0.0)
                .zoom(if (currentZoom < 16.2) 17.4 else currentZoom)
                // Push target into lower third for better road-ahead visibility
                .padding(0.0, viewHeight * 0.34, 0.0, viewHeight * 0.12)
        }
        CameraMode.FREE -> return
    }

    map.easeCamera(CameraUpdateFactory.newCameraPosition(builder.build()), animateMs)
}

private fun shortestAngleDiff(fromDeg: Float, toDeg: Float): Float {
    var diff = (toDeg - fromDeg) % 360f
    if (diff > 180f) diff -= 360f
    if (diff < -180f) diff += 360f
    return diff
}

private fun buildCirclePolygon(lat: Double, lng: Double, radiusMeters: Double, steps: Int = 40): Polygon {
    val earthRadius = 6371000.0
    val latRad = Math.toRadians(lat)
    val lngRad = Math.toRadians(lng)
    val angDist = radiusMeters / earthRadius
    val ring = ArrayList<Point>(steps + 1)
    for (i in 0..steps) {
        val theta = 2.0 * Math.PI * (i % steps) / steps
        val pLat = Math.asin(
            sin(latRad) * cos(angDist) + cos(latRad) * sin(angDist) * cos(theta)
        )
        val pLng = lngRad + Math.atan2(
            sin(theta) * sin(angDist) * cos(latRad),
            cos(angDist) - sin(latRad) * sin(pLat)
        )
        ring.add(Point.fromLngLat(Math.toDegrees(pLng), Math.toDegrees(pLat)))
    }
    return Polygon.fromLngLats(listOf(ring))
}

private const val SOURCE_TRACK = "volt-track-source"
private const val LAYER_TRACK_CASING = "volt-track-casing"
private const val LAYER_TRACK_GRADIENT = "volt-track-gradient"

private const val SOURCE_RIDER = "volt-rider-source"
private const val LAYER_RIDER_CONE = "volt-rider-cone"
private const val LAYER_RIDER_BRAKE = "volt-rider-brake"
private const val LAYER_RIDER_PULSE = "volt-rider-pulse"
private const val LAYER_RIDER_OUTER = "volt-rider-outer"
private const val LAYER_RIDER_CORE = "volt-rider-core"
private const val LAYER_RIDER_AVATAR = "volt-rider-avatar"
private const val IMAGE_RIDER_CONE = "volt-rider-cone-img"
private const val IMAGE_RIDER_BRAKE = "volt-rider-brake-img"
private const val IMAGE_RIDER_AVATAR = "volt-rider-avatar-img"

private fun isNetworkOnline(context: Context): Boolean {
    return runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val net = cm.activeNetwork ?: return@runCatching false
        val caps = cm.getNetworkCapabilities(net) ?: return@runCatching false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(false)
}

private const val LAYER_HOUSENUMBERS = "volt-housenumbers"
private const val LAYER_3D_BUILDINGS = "volt-3d-buildings"
private const val LAYER_ROAD_ARTERIES = "volt-road-arteries"
private const val SOURCE_TRAFFIC_RASTER = "volt-traffic-raster-src"
private const val LAYER_TRAFFIC_RASTER = "volt-traffic-raster-layer"

private const val SOURCE_PRIVACY_ZONES = "volt-privacy-source"
private const val LAYER_PRIVACY_FILL = "volt-privacy-fill"
private const val LAYER_PRIVACY_OUTLINE = "volt-privacy-outline"

private const val SOURCE_FREEZE_ZONES = "volt-freeze-zones-source"
private const val LAYER_FREEZE_FILL = "volt-freeze-fill"
private const val LAYER_FREEZE_OUTLINE = "volt-freeze-outline"

private const val SOURCE_IMPACT_PINS = "volt-impact-pins-source"
private const val LAYER_IMPACT_PINS = "volt-impact-pins-layer"

private const val SOURCE_HEATMAP = "volt-heatmap-source"
private const val LAYER_HEATMAP_GLOW = "volt-heatmap-glow"
private const val LAYER_HEATMAP_CORE = "volt-heatmap-core"

private const val SOURCE_GPX_GUIDE = "volt-gpx-guide-source"
private const val LAYER_GPX_GUIDE = "volt-gpx-guide"

private const val SOURCE_NAV_ALT_ROUTES = "volt-nav-alt-routes-source"
private const val LAYER_NAV_ALT_ROUTES = "volt-nav-alt-routes-layer"
private const val SOURCE_NAV_ROUTE = "volt-nav-route-source"
private const val LAYER_NAV_ROUTE_CASING = "volt-nav-route-casing"
private const val LAYER_NAV_ROUTE_LINE = "volt-nav-route-line"
private const val SOURCE_NAV_DEST = "volt-nav-dest-source"
private const val LAYER_NAV_DEST = "volt-nav-dest"

private const val SOURCE_EDIT_VERTICES = "volt-edit-vertices-source"
private const val LAYER_EDIT_VERTICES = "volt-edit-vertices-layer"
private const val SOURCE_EDIT_ADDED = "volt-edit-added-source"
private const val LAYER_EDIT_ADDED = "volt-edit-added-layer"
private const val SOURCE_EDIT_CUT_PREVIEW = "volt-edit-cut-preview-source"
private const val LAYER_EDIT_CUT_PREVIEW = "volt-edit-cut-preview-layer"
private const val SOURCE_EDIT_SELECTED = "volt-edit-selected-source"
private const val LAYER_EDIT_SELECTED = "volt-edit-selected-layer"

private const val SOURCE_MUSIC_PINS = "volt-music-pins-source"
private const val LAYER_MUSIC_PINS = "volt-music-pins"
private const val IMAGE_MUSIC_PIN = "volt-music-pin-img"

private const val SOURCE_SCRUB = "volt-scrub-source"
private const val LAYER_SCRUB_OUTER = "volt-scrub-outer"
private const val LAYER_SCRUB_CORE = "volt-scrub-core"
