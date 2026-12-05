package com.Tumbuhbersama.ui.map

import android.content.ComponentCallbacks
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Battery2Bar
import androidx.compose.material.icons.rounded.Battery5Bar
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.BatteryUnknown
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.Tumbuhbersama.data.model.LatLngPoint
import com.Tumbuhbersama.data.model.LocationConstants
import com.Tumbuhbersama.data.model.SharedLocation
import com.Tumbuhbersama.data.model.haversineMeters
import com.Tumbuhbersama.data.model.relativeTime
import com.Tumbuhbersama.ui.theme.AvatarPastels
import kotlinx.coroutines.launch
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.iconAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.iconIgnorePlacement
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.layers.PropertyFactory.iconOpacity
import org.maplibre.android.style.layers.PropertyFactory.iconSize
import org.maplibre.android.style.layers.PropertyFactory.lineCap
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineDasharray
import org.maplibre.android.style.layers.PropertyFactory.lineJoin
import org.maplibre.android.style.layers.PropertyFactory.lineOpacity
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import kotlin.math.roundToInt

private const val PAIR_CONNECTOR_SOURCE_ID = "pair_connector_source"
private const val PAIR_CONNECTOR_LAYER_ID = "pair_connector_layer"
private const val ME_MARKER_SOURCE_ID = "me_marker_source"
private const val ME_MARKER_LAYER_ID = "me_marker_layer"
private const val PARTNER_MARKER_SOURCE_ID = "partner_marker_source"
private const val PARTNER_MARKER_LAYER_ID = "partner_marker_layer"
private const val ME_AVATAR_IMAGE_ID = "me_avatar_icon"
private const val PARTNER_AVATAR_IMAGE_ID = "partner_avatar_icon"

private enum class SelectedMapMarker {
    PARTNER,
    ME,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapScreen(
    viewModel: MapViewModel,
    onNavigateBack: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val latestState by rememberUpdatedState(state)
    val context = LocalContext.current
    val density = LocalDensity.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var selectedMarker by remember { mutableStateOf<SelectedMapMarker?>(null) }
    var styleReloadTrigger by remember { mutableIntStateOf(0) }
    var isStyleLoading by remember { mutableStateOf(true) }
    var styleLoadFailed by remember { mutableStateOf(false) }
    var loadedStyle by remember { mutableStateOf<Style?>(null) }
    var mapLibreMap by remember { mutableStateOf<MapLibreMap?>(null) }
    var hasDoneInitialFit by remember { mutableStateOf(false) }
    var topCardHeightPx by remember { mutableIntStateOf(0) }

    val lineColorArgb = MaterialTheme.colorScheme.primary.toArgb()
    val borderColorArgb = MaterialTheme.colorScheme.surface.toArgb()
    val textColorArgb = android.graphics.Color.WHITE

    val mapView = remember(context) {
        MapLibre.getInstance(context.applicationContext)
        MapView(context).apply {
            onCreate(null)
        }
    }

    // Forward MapView lifecycle events and low-memory callbacks cleanly without leaks.
    DisposableEffect(lifecycleOwner, mapView) {
        var started = false
        var resumed = false
        var destroyed = false

        val componentCallbacks = object : ComponentCallbacks {
            override fun onConfigurationChanged(newConfig: Configuration) = Unit
            override fun onLowMemory() {
                if (!destroyed) {
                    runCatching { mapView.onLowMemory() }
                }
            }
        }
        context.applicationContext.registerComponentCallbacks(componentCallbacks)

        fun syncToState(target: Lifecycle.State) {
            if (destroyed) return
            if (target.isAtLeast(Lifecycle.State.STARTED) && !started) {
                runCatching { mapView.onStart() }
                started = true
            }
            if (target.isAtLeast(Lifecycle.State.RESUMED) && !resumed) {
                runCatching { mapView.onResume() }
                resumed = true
                viewModel.refreshEnvironment()
            }
        }

        syncToState(lifecycleOwner.lifecycle.currentState)

        val observer = LifecycleEventObserver { _, event ->
            if (destroyed) return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_START -> {
                    if (!started) {
                        runCatching { mapView.onStart() }
                        started = true
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (!resumed) {
                        runCatching { mapView.onResume() }
                        resumed = true
                    }
                    viewModel.refreshEnvironment()
                }
                Lifecycle.Event.ON_PAUSE -> {
                    if (resumed) {
                        runCatching { mapView.onPause() }
                        resumed = false
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    if (started) {
                        runCatching { mapView.onStop() }
                        started = false
                    }
                }
                Lifecycle.Event.ON_DESTROY -> {
                    if (resumed) {
                        runCatching { mapView.onPause() }
                        resumed = false
                    }
                    if (started) {
                        runCatching { mapView.onStop() }
                        started = false
                    }
                    runCatching { mapView.onDestroy() }
                    destroyed = true
                }
                else -> Unit
            }
        }

        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching { context.applicationContext.unregisterComponentCallbacks(componentCallbacks) }
            if (resumed && !destroyed) {
                runCatching { mapView.onPause() }
                resumed = false
            }
            if (started && !destroyed) {
                runCatching { mapView.onStop() }
                started = false
            }
            if (!destroyed) {
                runCatching { mapView.onDestroy() }
                destroyed = true
            }
        }
    }

    // Attach MapView readiness, style load failure, and tap detection for both partner & self pins.
    DisposableEffect(mapView) {
        val failListener = MapView.OnDidFailLoadingMapListener {
            if (loadedStyle == null) {
                isStyleLoading = false
                styleLoadFailed = true
            }
        }
        mapView.addOnDidFailLoadingMapListener(failListener)

        mapView.getMapAsync { map ->
            map.uiSettings.apply {
                isAttributionEnabled = false
                isLogoEnabled = false
                isRotateGesturesEnabled = true
                isTiltGesturesEnabled = false
                isCompassEnabled = true
            }
            map.addOnMapClickListener { clickedLatLng ->
                val current = latestState
                val screenPoint = map.projection.toScreenLocation(clickedLatLng)
                val hitBoxSizePx = with(density) { 30.dp.toPx() }
                val tapRect = RectF(
                    screenPoint.x - hitBoxSizePx,
                    screenPoint.y - hitBoxSizePx,
                    screenPoint.x + hitBoxSizePx,
                    screenPoint.y + hitBoxSizePx,
                )

                val partnerLoc = current.partnerLocation
                val partnerVisible = current.header.canShowPartnerMarker && partnerLoc != null
                val partnerDist = if (partnerVisible && partnerLoc != null) {
                    val featureHit = map.queryRenderedFeatures(tapRect, PARTNER_MARKER_LAYER_ID).isNotEmpty()
                    val partnerScreen = map.projection.toScreenLocation(
                        LatLng(partnerLoc.lat, partnerLoc.lng),
                    )
                    val dist = PointF(
                        partnerScreen.x - screenPoint.x,
                        partnerScreen.y - screenPoint.y,
                    ).length()
                    if (featureHit || dist <= hitBoxSizePx * 1.45f) dist else Float.MAX_VALUE
                } else {
                    Float.MAX_VALUE
                }

                val myPoint = current.myPoint
                val meDist = if (myPoint != null) {
                    val featureHit = map.queryRenderedFeatures(tapRect, ME_MARKER_LAYER_ID).isNotEmpty()
                    val meScreen = map.projection.toScreenLocation(
                        LatLng(myPoint.lat, myPoint.lng),
                    )
                    val dist = PointF(
                        meScreen.x - screenPoint.x,
                        meScreen.y - screenPoint.y,
                    ).length()
                    if (featureHit || dist <= hitBoxSizePx * 1.45f) dist else Float.MAX_VALUE
                } else {
                    Float.MAX_VALUE
                }

                when {
                    partnerDist == Float.MAX_VALUE && meDist == Float.MAX_VALUE -> false
                    partnerDist <= meDist -> {
                        selectedMarker = SelectedMapMarker.PARTNER
                        true
                    }
                    else -> {
                        selectedMarker = SelectedMapMarker.ME
                        true
                    }
                }
            }
            mapLibreMap = map
        }

        onDispose {
            mapView.removeOnDidFailLoadingMapListener(failListener)
        }
    }

    // Load or reload the MapLibre vector style.
    LaunchedEffect(mapLibreMap, styleReloadTrigger) {
        val map = mapLibreMap ?: return@LaunchedEffect
        isStyleLoading = true
        styleLoadFailed = false
        loadedStyle = null
        map.setStyle(Style.Builder().fromUri(MapStyleConfig.STYLE_URL)) { style ->
            ensureSourcesAndLayers(
                style = style,
                lineColorArgb = lineColorArgb,
            )
            isStyleLoading = false
            styleLoadFailed = false
            loadedStyle = style
        }
    }

    // Keep Love8-style avatar + battery badge marker bitmaps synced with live telemetry.
    val partnerBatteryLevel = state.partnerLocation?.batteryLevel ?: LocationConstants.BATTERY_LEVEL_UNKNOWN
    val partnerBatteryCharging = state.partnerLocation?.batteryCharging ?: false
    LaunchedEffect(
        loadedStyle,
        state.myName,
        state.myAvatarColorIndex,
        state.myBatteryLevel,
        state.myBatteryCharging,
        state.partnerName,
        state.partnerAvatarColorIndex,
        partnerBatteryLevel,
        partnerBatteryCharging,
    ) {
        val style = loadedStyle ?: return@LaunchedEffect
        val avatarSizePx = with(density) { 44.dp.toPx() }.roundToInt().coerceAtLeast(64)
        val myColor = AvatarPastels[state.myAvatarColorIndex.coerceIn(0, AvatarPastels.lastIndex)].toArgb()
        val partnerColor = AvatarPastels[state.partnerAvatarColorIndex.coerceIn(0, AvatarPastels.lastIndex)].toArgb()
        style.addImage(
            ME_AVATAR_IMAGE_ID,
            createLove8MarkerBitmap(
                initial = markerInitial(state.myName, "K"),
                fillColor = myColor,
                borderColor = borderColorArgb,
                textColor = textColorArgb,
                avatarSizePx = avatarSizePx,
                batteryLevel = state.myBatteryLevel,
                batteryCharging = state.myBatteryCharging,
            ),
        )
        style.addImage(
            PARTNER_AVATAR_IMAGE_ID,
            createLove8MarkerBitmap(
                initial = markerInitial(state.partnerName, "P"),
                fillColor = partnerColor,
                borderColor = borderColorArgb,
                textColor = textColorArgb,
                avatarSizePx = avatarSizePx,
                batteryLevel = partnerBatteryLevel,
                batteryCharging = partnerBatteryCharging,
            ),
        )
    }

    // Update GeoJSON sources and partner opacity whenever locations or staleness change.
    LaunchedEffect(
        loadedStyle,
        state.myPoint,
        state.partnerLocation,
        state.header.canShowPartnerMarker,
        state.header.isPartnerStale,
    ) {
        val style = loadedStyle ?: return@LaunchedEffect
        updateMapGeoJson(
            style = style,
            myPoint = state.myPoint,
            partnerLocation = if (state.header.canShowPartnerMarker) state.partnerLocation else null,
            isPartnerStale = state.header.isPartnerStale,
        )
    }

    // Fit camera to both markers (or the available marker) on first load.
    LaunchedEffect(
        mapLibreMap,
        loadedStyle,
        state.myPoint,
        state.partnerLocation,
        state.header.canShowPartnerMarker,
        topCardHeightPx,
    ) {
        val map = mapLibreMap ?: return@LaunchedEffect
        if (loadedStyle == null || hasDoneInitialFit) return@LaunchedEffect
        val partnerPoint = if (state.header.canShowPartnerMarker) state.partnerLocation?.toLatLng() else null
        val myPoint = state.myPoint
        if (myPoint == null && partnerPoint == null) return@LaunchedEffect

        hasDoneInitialFit = true
        mapView.post {
            fitCameraToMarkers(
                map = map,
                myPoint = myPoint,
                partnerPoint = partnerPoint,
                topPaddingPx = topCardHeightPx + with(density) { 48.dp.toPx() }.roundToInt(),
                sidePaddingPx = with(density) { 56.dp.toPx() }.roundToInt(),
                bottomPaddingPx = with(density) { 100.dp.toPx() }.roundToInt(),
                animate = false,
            )
        }
    }

    val canCenterCamera = state.myPoint != null ||
        (state.header.canShowPartnerMarker && state.partnerLocation != null)

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.96f),
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("map_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Kembali ke pohon",
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = "Peta Kita",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (state.roomCode.isNotBlank()) {
                            Text(
                                text = "Ruang ${state.roomCode}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            AndroidView(
                factory = { mapView },
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("map_libre_view"),
            )

            // Top Distance & Love8 Status Card
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                tonalElevation = 2.dp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .widthIn(max = 580.dp)
                    .fillMaxWidth()
                    .onSizeChanged { topCardHeightPx = it.height }
                    .testTag("map_top_card"),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (!state.header.distanceText.isNullOrBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LocationOn,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = state.header.distanceText.orEmpty(),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.testTag("map_distance_text"),
                            )
                        }
                    }

                    Text(
                        text = state.header.partnerStatusText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (state.header.isPartnerStale || !state.header.canShowPartnerMarker) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.testTag("map_partner_status_text"),
                    )

                    // Love8-style clickable quick member chips (tap partner or self)
                    val partnerVisibleLoc = state.partnerLocation.takeIf { state.header.canShowPartnerMarker }
                    if (partnerVisibleLoc != null || state.myPoint != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (partnerVisibleLoc != null) {
                                MemberQuickStatusChip(
                                    label = state.partnerName,
                                    swatch = AvatarPastels[state.partnerAvatarColorIndex.coerceIn(0, AvatarPastels.lastIndex)],
                                    batteryLevel = partnerVisibleLoc.batteryLevel,
                                    batteryCharging = partnerVisibleLoc.batteryCharging,
                                    deviceName = partnerVisibleLoc.deviceName,
                                    onClick = { selectedMarker = SelectedMapMarker.PARTNER },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("map_partner_quick_chip"),
                                )
                            }
                            if (state.myPoint != null) {
                                MemberQuickStatusChip(
                                    label = "Kamu",
                                    swatch = AvatarPastels[state.myAvatarColorIndex.coerceIn(0, AvatarPastels.lastIndex)],
                                    batteryLevel = state.myBatteryLevel,
                                    batteryCharging = state.myBatteryCharging,
                                    deviceName = state.myDeviceName,
                                    onClick = { selectedMarker = SelectedMapMarker.ME },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("map_me_quick_chip"),
                                )
                            }
                        }
                    }

                    if (state.header.showSettingsHint && !state.header.settingsHintText.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = state.header.settingsHintText.orEmpty(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(
                                    onClick = onOpenSettings,
                                    modifier = Modifier.testTag("map_open_settings_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Settings,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Pengaturan")
                                }
                            }
                        }
                    }
                }
            }

            // Loading / Style Error Overlay
            AnimatedVisibility(
                visible = isStyleLoading && !styleLoadFailed,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.Center),
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = "Memuat peta...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = styleLoadFailed,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 24.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    tonalElevation = 2.dp,
                    modifier = Modifier
                        .widthIn(max = 420.dp)
                        .testTag("map_style_error_card"),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(32.dp),
                        )
                        Text(
                            text = "Peta gagal dimuat",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = "Layanan peta sedang tidak dapat dijangkau atau koneksi internet terputus. Coba muat ulang beberapa saat lagi.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Button(
                            onClick = { styleReloadTrigger += 1 },
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier.testTag("map_style_retry_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Muat Ulang Peta")
                        }
                    }
                }
            }

            // Visible OpenStreetMap attribution pill
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 12.dp, bottom = 16.dp)
                    .testTag("map_osm_attribution"),
            ) {
                Text(
                    text = MapStyleConfig.OSM_ATTRIBUTION,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }

            // "Pusatkan kita berdua" button
            FilledTonalButton(
                onClick = {
                    val map = mapLibreMap ?: return@FilledTonalButton
                    val partnerPoint = if (state.header.canShowPartnerMarker) {
                        state.partnerLocation?.toLatLng()
                    } else {
                        null
                    }
                    fitCameraToMarkers(
                        map = map,
                        myPoint = state.myPoint,
                        partnerPoint = partnerPoint,
                        topPaddingPx = topCardHeightPx + with(density) { 48.dp.toPx() }.roundToInt(),
                        sidePaddingPx = with(density) { 56.dp.toPx() }.roundToInt(),
                        bottomPaddingPx = with(density) { 100.dp.toPx() }.roundToInt(),
                        animate = true,
                    )
                },
                enabled = canCenterCamera,
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 16.dp)
                    .height(48.dp)
                    .testTag("map_center_both_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.MyLocation,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Pusatkan kita berdua")
            }
        }
    }

    val activeSelection = selectedMarker
    val partnerLoc = state.partnerLocation
    val myPoint = state.myPoint

    val sheetTarget: MarkerSheetModel? = when (activeSelection) {
        SelectedMapMarker.PARTNER -> if (state.header.canShowPartnerMarker && partnerLoc != null) {
            MarkerSheetModel(
                isPartner = true,
                displayName = state.partnerName,
                initial = markerInitial(state.partnerName, "P"),
                swatch = AvatarPastels[state.partnerAvatarColorIndex.coerceIn(0, AvatarPastels.lastIndex)],
                statusLine = state.header.partnerStatusText,
                lat = partnerLoc.lat,
                lng = partnerLoc.lng,
                batteryLevel = partnerLoc.batteryLevel,
                batteryCharging = partnerLoc.batteryCharging,
                deviceName = partnerLoc.deviceName,
                precisionSummary = formatPrecisionSummary(
                    precision = partnerLoc.precision,
                    accuracyM = partnerLoc.accuracyM,
                    isLocalOnly = false,
                ),
            )
        } else {
            null
        }
        SelectedMapMarker.ME -> if (myPoint != null) {
            val myStatusLine = if (state.myIsLocalOnly) {
                "Lokasi lokal • berbagi mati"
            } else if (state.myUpdatedAtMillis > 0L) {
                "Kamu • diperbarui ${relativeTime(state.myUpdatedAtMillis)}"
            } else {
                "Kamu • sedang membagikan lokasi"
            }
            MarkerSheetModel(
                isPartner = false,
                displayName = "Kamu (${state.myName})",
                initial = markerInitial(state.myName, "K"),
                swatch = AvatarPastels[state.myAvatarColorIndex.coerceIn(0, AvatarPastels.lastIndex)],
                statusLine = myStatusLine,
                lat = myPoint.lat,
                lng = myPoint.lng,
                batteryLevel = state.myBatteryLevel,
                batteryCharging = state.myBatteryCharging,
                deviceName = state.myDeviceName,
                precisionSummary = formatPrecisionSummary(
                    precision = state.myPrecision,
                    accuracyM = state.myAccuracyM,
                    isLocalOnly = state.myIsLocalOnly,
                ),
            )
        } else {
            null
        }
        null -> null
    }

    if (sheetTarget != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val coordsText = formatRoundedCoordinates(sheetTarget.lat, sheetTarget.lng)
        val batteryTint = batterySemanticColor(
            batteryLevel = sheetTarget.batteryLevel,
            batteryCharging = sheetTarget.batteryCharging,
        )

        ModalBottomSheet(
            onDismissRequest = { selectedMarker = null },
            sheetState = sheetState,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            modifier = Modifier.testTag("map_partner_bottom_sheet"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(sheetTarget.swatch),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = sheetTarget.initial,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = sheetTarget.displayName,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = sheetTarget.statusLine,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        onClick = {
                            val map = mapLibreMap
                            if (map != null) {
                                map.animateCamera(
                                    CameraUpdateFactory.newLatLngZoom(
                                        LatLng(sheetTarget.lat, sheetTarget.lng),
                                        16.0,
                                    ),
                                    600,
                                )
                            }
                            selectedMarker = null
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("map_focus_marker_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CenterFocusStrong,
                            contentDescription = "Fokus ke titik ini",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                // Love8-style Battery & Phone Model status grid
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("map_sheet_battery_card"),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = batteryVectorFor(
                                        batteryLevel = sheetTarget.batteryLevel,
                                        batteryCharging = sheetTarget.batteryCharging,
                                    ),
                                    contentDescription = null,
                                    tint = batteryTint,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = "Baterai",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                text = formatBatteryStatusText(
                                    batteryLevel = sheetTarget.batteryLevel,
                                    batteryCharging = sheetTarget.batteryCharging,
                                ),
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("map_sheet_device_card"),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Smartphone,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = "Perangkat",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                text = formatDeviceDisplayName(sheetTarget.deviceName),
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                // Precision & Coordinates summary
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Presisi",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = sheetTarget.precisionSummary,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Koordinat",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = coordsText,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.testTag("map_partner_coords_text"),
                            )
                        }
                    }
                }

                if (sheetTarget.isPartner) {
                    Button(
                        onClick = {
                            val launched = launchNavigationWithFallback(context, sheetTarget.lat, sheetTarget.lng)
                            selectedMarker = null
                            if (!launched) {
                                scope.launch {
                                    snackbarHostState.showSnackbar("Tidak ada aplikasi navigasi atau browser di perangkat ini.")
                                }
                            }
                        },
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("map_navigate_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Directions,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Navigasi ke sini")
                    }

                    FilledTonalButton(
                        onClick = {
                            val launched = launchViewInMaps(
                                context = context,
                                lat = sheetTarget.lat,
                                lng = sheetTarget.lng,
                                label = sheetTarget.displayName,
                            )
                            selectedMarker = null
                            if (!launched) {
                                scope.launch {
                                    snackbarHostState.showSnackbar("Tidak ada aplikasi peta di perangkat ini.")
                                }
                            }
                        },
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("map_view_in_maps_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Map,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Lihat di Maps")
                    }
                } else {
                    Button(
                        onClick = {
                            selectedMarker = null
                            onOpenSettings()
                        },
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("map_sheet_settings_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Atur berbagi lokasi")
                    }
                }

                OutlinedButton(
                    onClick = {
                        val copied = copyCoordinatesToClipboard(context, sheetTarget.lat, sheetTarget.lng)
                        selectedMarker = null
                        scope.launch {
                            snackbarHostState.showSnackbar("Koordinat disalin: $copied")
                        }
                    },
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("map_copy_coords_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Salin koordinat")
                }
            }
        }
    }
}

private data class MarkerSheetModel(
    val isPartner: Boolean,
    val displayName: String,
    val initial: String,
    val swatch: Color,
    val statusLine: String,
    val lat: Double,
    val lng: Double,
    val batteryLevel: Int,
    val batteryCharging: Boolean,
    val deviceName: String,
    val precisionSummary: String,
)

@Composable
private fun MemberQuickStatusChip(
    label: String,
    swatch: Color,
    batteryLevel: Int,
    batteryCharging: Boolean,
    deviceName: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val badge = formatBatteryBadge(batteryLevel, batteryCharging)
    val cleanDevice = deviceName.trim()
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.52f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(swatch),
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (badge != null) {
                        Text(
                            text = badge,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = batterySemanticColor(batteryLevel, batteryCharging),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
                if (cleanDevice.isNotBlank()) {
                    Text(
                        text = cleanDevice,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun batterySemanticColor(
    batteryLevel: Int,
    batteryCharging: Boolean,
): Color = when {
    batteryCharging -> Color(0xFF2E7D32)
    batteryLevel in 0..15 -> MaterialTheme.colorScheme.error
    batteryLevel in 16..25 -> Color(0xFFD97706)
    else -> MaterialTheme.colorScheme.primary
}

private fun batteryVectorFor(
    batteryLevel: Int,
    batteryCharging: Boolean,
): ImageVector = when {
    batteryCharging -> Icons.Rounded.BatteryChargingFull
    batteryLevel !in 0..100 -> Icons.Rounded.BatteryUnknown
    batteryLevel <= 15 -> Icons.Rounded.BatteryAlert
    batteryLevel <= 35 -> Icons.Rounded.Battery2Bar
    batteryLevel <= 80 -> Icons.Rounded.Battery5Bar
    else -> Icons.Rounded.BatteryFull
}

private fun ensureSourcesAndLayers(
    style: Style,
    lineColorArgb: Int,
) {
    if (style.getSource(PAIR_CONNECTOR_SOURCE_ID) == null) {
        style.addSource(GeoJsonSource(PAIR_CONNECTOR_SOURCE_ID))
    }
    if (style.getSource(ME_MARKER_SOURCE_ID) == null) {
        style.addSource(GeoJsonSource(ME_MARKER_SOURCE_ID))
    }
    if (style.getSource(PARTNER_MARKER_SOURCE_ID) == null) {
        style.addSource(GeoJsonSource(PARTNER_MARKER_SOURCE_ID))
    }

    if (style.getLayer(PAIR_CONNECTOR_LAYER_ID) == null) {
        style.addLayer(
            LineLayer(PAIR_CONNECTOR_LAYER_ID, PAIR_CONNECTOR_SOURCE_ID).withProperties(
                lineColor(lineColorArgb),
                lineWidth(2.8f),
                lineOpacity(0.75f),
                lineCap(Property.LINE_CAP_ROUND),
                lineJoin(Property.LINE_JOIN_ROUND),
                lineDasharray(arrayOf(2.5f, 2.0f)),
            ),
        )
    }

    if (style.getLayer(ME_MARKER_LAYER_ID) == null) {
        style.addLayer(
            SymbolLayer(ME_MARKER_LAYER_ID, ME_MARKER_SOURCE_ID).withProperties(
                iconImage(ME_AVATAR_IMAGE_ID),
                iconSize(1.0f),
                iconAllowOverlap(true),
                iconIgnorePlacement(true),
            ),
        )
    }

    if (style.getLayer(PARTNER_MARKER_LAYER_ID) == null) {
        style.addLayer(
            SymbolLayer(PARTNER_MARKER_LAYER_ID, PARTNER_MARKER_SOURCE_ID).withProperties(
                iconImage(PARTNER_AVATAR_IMAGE_ID),
                iconSize(1.0f),
                iconAllowOverlap(true),
                iconIgnorePlacement(true),
            ),
        )
    }
}

private fun updateMapGeoJson(
    style: Style,
    myPoint: LatLngPoint?,
    partnerLocation: SharedLocation?,
    isPartnerStale: Boolean,
) {
    val meSource = style.getSourceAs<GeoJsonSource>(ME_MARKER_SOURCE_ID)
    val partnerSource = style.getSourceAs<GeoJsonSource>(PARTNER_MARKER_SOURCE_ID)
    val lineSource = style.getSourceAs<GeoJsonSource>(PAIR_CONNECTOR_SOURCE_ID)

    meSource?.setGeoJson(
        if (myPoint != null) {
            FeatureCollection.fromFeature(
                Feature.fromGeometry(Point.fromLngLat(myPoint.lng, myPoint.lat)),
            )
        } else {
            FeatureCollection.fromFeatures(emptyArray())
        },
    )

    partnerSource?.setGeoJson(
        if (partnerLocation != null) {
            FeatureCollection.fromFeature(
                Feature.fromGeometry(Point.fromLngLat(partnerLocation.lng, partnerLocation.lat)),
            )
        } else {
            FeatureCollection.fromFeatures(emptyArray())
        },
    )

    lineSource?.setGeoJson(
        if (myPoint != null && partnerLocation != null) {
            FeatureCollection.fromFeature(
                Feature.fromGeometry(
                    LineString.fromLngLats(
                        listOf(
                            Point.fromLngLat(myPoint.lng, myPoint.lat),
                            Point.fromLngLat(partnerLocation.lng, partnerLocation.lat),
                        ),
                    ),
                ),
            )
        } else {
            FeatureCollection.fromFeatures(emptyArray())
        },
    )

    style.getLayerAs<SymbolLayer>(PARTNER_MARKER_LAYER_ID)?.setProperties(
        iconOpacity(if (isPartnerStale) 0.48f else 1.0f),
    )
}

private fun fitCameraToMarkers(
    map: MapLibreMap,
    myPoint: LatLngPoint?,
    partnerPoint: LatLngPoint?,
    topPaddingPx: Int,
    sidePaddingPx: Int,
    bottomPaddingPx: Int,
    animate: Boolean,
) {
    val cameraUpdate = when {
        myPoint != null && partnerPoint != null -> {
            val distance = haversineMeters(myPoint, partnerPoint)
            if (distance < 35.0) {
                CameraUpdateFactory.newLatLngZoom(
                    LatLng(partnerPoint.lat, partnerPoint.lng),
                    15.5,
                )
            } else {
                val bounds = LatLngBounds.Builder()
                    .include(LatLng(myPoint.lat, myPoint.lng))
                    .include(LatLng(partnerPoint.lat, partnerPoint.lng))
                    .build()
                CameraUpdateFactory.newLatLngBounds(
                    bounds,
                    sidePaddingPx,
                    topPaddingPx,
                    sidePaddingPx,
                    bottomPaddingPx,
                )
            }
        }
        partnerPoint != null -> CameraUpdateFactory.newLatLngZoom(
            LatLng(partnerPoint.lat, partnerPoint.lng),
            15.0,
        )
        myPoint != null -> CameraUpdateFactory.newLatLngZoom(
            LatLng(myPoint.lat, myPoint.lng),
            15.0,
        )
        else -> return
    }

    if (animate) {
        map.animateCamera(cameraUpdate, 650)
    } else {
        map.moveCamera(cameraUpdate)
    }
}

private fun createLove8MarkerBitmap(
    initial: String,
    fillColor: Int,
    borderColor: Int,
    textColor: Int,
    avatarSizePx: Int,
    batteryLevel: Int,
    batteryCharging: Boolean,
): Bitmap {
    val badgeText = formatBatteryBadge(batteryLevel, batteryCharging)
    val badgeHeight = if (badgeText != null) (avatarSizePx * 0.42f).roundToInt().coerceAtLeast(24) else 0
    val widthPx = (avatarSizePx * 1.45f).roundToInt().coerceAtLeast(avatarSizePx)
    val heightPx = avatarSizePx + if (badgeText != null) (badgeHeight * 0.68f).roundToInt() else 0

    val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val centerX = widthPx / 2f
    val avatarCenterY = avatarSizePx / 2f
    val avatarRadius = avatarSizePx / 2f
    val borderWidth = (avatarSizePx * 0.09f).coerceAtLeast(3f)
    val shadowPad = borderWidth

    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(55, 0, 0, 0)
        style = Paint.Style.FILL
    }
    canvas.drawCircle(centerX, avatarCenterY + shadowPad * 0.35f, avatarRadius - shadowPad * 0.4f, shadowPaint)

    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = borderColor
        style = Paint.Style.FILL
    }
    canvas.drawCircle(centerX, avatarCenterY, avatarRadius - shadowPad * 0.6f, borderPaint)

    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = fillColor
        style = Paint.Style.FILL
    }
    canvas.drawCircle(centerX, avatarCenterY, avatarRadius - borderWidth - shadowPad * 0.6f, fillPaint)

    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = textColor
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textSize = avatarSizePx * 0.42f
    }
    val baseline = avatarCenterY - (textPaint.descent() + textPaint.ascent()) / 2f
    canvas.drawText(initial, centerX, baseline, textPaint)

    if (badgeText != null) {
        val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = badgeHeight * 0.56f
        }
        val measuredTextW = badgeTextPaint.measureText(badgeText)
        val pillWidth = (measuredTextW + badgeHeight * 0.8f).coerceAtLeast(avatarSizePx * 0.72f)
        val pillTop = heightPx - badgeHeight.toFloat() - 2f
        val pillRect = RectF(
            centerX - pillWidth / 2f,
            pillTop,
            centerX + pillWidth / 2f,
            pillTop + badgeHeight,
        )
        val pillColor = when {
            batteryCharging -> android.graphics.Color.rgb(46, 125, 50)
            batteryLevel in 0..15 -> android.graphics.Color.rgb(198, 40, 40)
            batteryLevel in 16..25 -> android.graphics.Color.rgb(217, 119, 6)
            else -> android.graphics.Color.rgb(46, 58, 48)
        }
        val pillBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = borderColor
            style = Paint.Style.FILL
        }
        val outerRect = RectF(
            pillRect.left - 2.5f,
            pillRect.top - 2.5f,
            pillRect.right + 2.5f,
            pillRect.bottom + 2.5f,
        )
        canvas.drawRoundRect(outerRect, badgeHeight / 2f, badgeHeight / 2f, pillBorderPaint)

        val pillFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pillColor
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(pillRect, badgeHeight / 2f, badgeHeight / 2f, pillFillPaint)

        val badgeBaseline = pillRect.centerY() - (badgeTextPaint.descent() + badgeTextPaint.ascent()) / 2f
        canvas.drawText(badgeText, centerX, badgeBaseline, badgeTextPaint)
    }

    return bitmap
}
