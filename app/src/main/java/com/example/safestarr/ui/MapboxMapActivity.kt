package com.example.safestarr.ui

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.example.safestarr.R
import com.mapbox.api.geocoding.v5.MapboxGeocoding
import com.mapbox.api.geocoding.v5.models.CarmenFeature
import com.mapbox.api.geocoding.v5.models.GeocodingResponse
import com.mapbox.geojson.Point
import com.mapbox.maps.MapInitOptions
import com.mapbox.maps.MapView
import com.mapbox.maps.MapboxMap
import com.mapbox.maps.plugin.Plugin
import com.mapbox.maps.plugin.gestures.OnMapClickListener
import com.mapbox.maps.plugin.gestures.gestures
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response


class MapboxMapActivity : AppCompatActivity() {
    private lateinit var mapView: MapView
    private lateinit var mapboxMap: MapboxMap
    private val TAG = "MapboxMapActivity"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Initialize MapView with Gestures plugin
        val mapInitOptions = MapInitOptions(
            context = this,
            plugins = listOf(Plugin.Mapbox(Plugin.MAPBOX_GESTURES_PLUGIN_ID))
        )
        mapView = MapView(this, mapInitOptions)
        setContentView(mapView)

        mapboxMap = mapView.getMapboxMap()
        mapboxMap.loadStyleUri(com.mapbox.maps.Style.MAPBOX_STREETS) {
            mapboxMap.setCamera(
                com.mapbox.maps.CameraOptions.Builder()
                    .center(Point.fromLngLat(0.0, 0.0))
                    .zoom(10.0)
                    .build()
            )
            setupMapClickListener()
        }
    }

    private fun setupMapClickListener() {
        mapView.gestures.addOnMapClickListener(object : OnMapClickListener {
            override fun onMapClick(point: Point): Boolean {
                val geocoder = MapboxGeocoding.builder()
                    .accessToken(getString(R.string.mapbox_access_token))
                    .query(Point.fromLngLat(point.longitude(), point.latitude()))
                    .build()

                geocoder.enqueueCall(object : Callback<GeocodingResponse> {
                    override fun onResponse(
                        call: Call<GeocodingResponse>,
                        response: Response<GeocodingResponse>
                    ) {
                        val features: List<CarmenFeature>? = response.body()?.features()
                        val feature: CarmenFeature? = features?.firstOrNull()
                        val address = feature?.placeName() ?: "Unknown Address"
                        setResult(RESULT_OK, Intent().apply {
                            putExtra("latitude", point.latitude())
                            putExtra("longitude", point.longitude())
                            putExtra("selected_address", address)
                        })
                        Log.d(TAG, "Selected location: lat=${point.latitude()}, lng=${point.longitude()}, address=$address")
                        finish()
                    }

                    override fun onFailure(call: Call<GeocodingResponse>, t: Throwable) {
                        Log.e(TAG, "Geocoding failed: ${t.message}", t)
                        Toast.makeText(this@MapboxMapActivity, "Failed to get address", Toast.LENGTH_SHORT).show()
                    }
                })
                return true
            }
        })
    }

    override fun onStart() {
        super.onStart()
        mapView.onStart()
    }

    override fun onStop() {
        super.onStop()
        mapView.onStop()
    }

    override fun onLowMemory() {
        super.onLowMemory()
        mapView.onLowMemory()
    }

    override fun onDestroy() {
        super.onDestroy()
        mapView.onDestroy()
    }
}