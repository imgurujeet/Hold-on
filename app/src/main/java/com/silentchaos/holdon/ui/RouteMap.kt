package com.silentchaos.holdon.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.silentchaos.holdon.safety.SavedRoute
import com.silentchaos.holdon.safety.SafePlace
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource

/**
 * The map.
 *
 * Tiles come from **OpenFreeMap**, whose public instance needs no API key, no
 * registration and no account, sets no limit on views or requests, and allows
 * commercial use. The data underneath is OpenStreetMap. That combination is
 * what makes a map shippable here at all: Google's free tier now needs a
 * billing account with a card, and the OSM Foundation's own tile servers ask
 * apps not to lean on donated hardware.
 *
 * **No offline download.** It is tempting and it is not offered, because
 * pre-fetching tiles a person isn't looking at is exactly what tile policies
 * forbid. Tiles you have actually viewed are cached and will still draw
 * without a connection; anything else needs a map app built for it.
 *
 * The map is never in the way of help: every helpline, every alert and the
 * whole journey watch work with this screen never opened.
 */
/**
 * Dark, to match the app.
 *
 * A bright map dropped into a dark screen at 11pm is not a style quibble: it
 * is a face full of white light from the one app someone opened because they
 * were uneasy walking home.
 */
private const val STYLE_URL = "https://tiles.openfreemap.org/styles/dark"

/** Close enough to see your street, far enough to see where it goes. */
private const val MAX_FIT_ZOOM = 15.5

private const val ROUTE_SOURCE = "holdon-route"
private const val ROUTE_LAYER = "holdon-route-line"
private const val PLACES_SOURCE = "holdon-places"
private const val PLACES_LAYER = "holdon-places-dots"

@Composable
fun RouteMap(
    route: SavedRoute?,
    places: List<SafePlace>,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // MapLibre wants initialising once before any MapView exists.
    remember { MapLibre.getInstance(context) }

    val mapView = remember { MapView(context) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                Lifecycle.Event.ON_DESTROY -> mapView.onDestroy()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        mapView.onCreate(null)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDestroy()
        }
    }

    AndroidView(factory = { mapView }, modifier = modifier) { view ->
        view.getMapAsync { map ->
            map.setStyle(Style.Builder().fromUri(STYLE_URL)) { style ->
                drawRoute(style, route)
                drawPlaces(style, places)
                frame(map, route, places)
            }
        }
    }
}

private fun drawRoute(style: Style, route: SavedRoute?) {
    val points = route?.points.orEmpty()
    if (points.size < 2) return

    val line = LineString.fromLngLats(
        points.map { Point.fromLngLat(it.longitude, it.latitude) }
    )

    style.removeLayer(ROUTE_LAYER)
    style.removeSource(ROUTE_SOURCE)
    style.addSource(GeoJsonSource(ROUTE_SOURCE, Feature.fromGeometry(line)))
    style.addLayer(
        LineLayer(ROUTE_LAYER, ROUTE_SOURCE).withProperties(
            PropertyFactory.lineColor("#8AB4F8"),
            PropertyFactory.lineWidth(5f),
            PropertyFactory.lineOpacity(0.9f)
        )
    )
}

private fun drawPlaces(style: Style, places: List<SafePlace>) {
    if (places.isEmpty()) return

    val features = places.map {
        Feature.fromGeometry(Point.fromLngLat(it.longitude, it.latitude))
    }

    style.removeLayer(PLACES_LAYER)
    style.removeSource(PLACES_SOURCE)
    style.addSource(GeoJsonSource(PLACES_SOURCE, FeatureCollection.fromFeatures(features)))
    style.addLayer(
        CircleLayer(PLACES_LAYER, PLACES_SOURCE).withProperties(
            PropertyFactory.circleRadius(7f),
            PropertyFactory.circleColor("#7AD88F"),
            PropertyFactory.circleStrokeWidth(2f),
            PropertyFactory.circleStrokeColor("#13301C")
        )
    )
}

/** Fit what there is, rather than dropping the person in the middle of nowhere. */
private fun frame(
    map: org.maplibre.android.maps.MapLibreMap,
    route: SavedRoute?,
    places: List<SafePlace>
) {
    val coords = buildList {
        route?.points?.forEach { add(LatLng(it.latitude, it.longitude)) }
        places.forEach { add(LatLng(it.latitude, it.longitude)) }
    }

    when {
        coords.size >= 2 -> runCatching {
            val bounds = LatLngBounds.Builder().includes(coords).build()
            val padding = intArrayOf(90, 90, 90, 90)
            val fitted = map.getCameraForLatLngBounds(bounds, padding)

            // Two safe places a street apart would otherwise fill the frame
            // with one building and no context. A map you can't place
            // yourself on is decoration.
            val zoom = fitted?.zoom?.coerceAtMost(MAX_FIT_ZOOM) ?: MAX_FIT_ZOOM
            map.cameraPosition = CameraPosition.Builder()
                .target(fitted?.target ?: coords.first())
                .zoom(zoom)
                .build()
        }

        coords.size == 1 -> map.cameraPosition = CameraPosition.Builder()
            .target(coords.first())
            .zoom(15.0)
            .build()

        else -> Unit
    }
}
