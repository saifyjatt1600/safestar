package com.example.safestarr.dataModel


import com.mapbox.geojson.Point

object RouteDataHolder {
    var routePoints: List<Point>? = null
    var locationName: String? = null
    var travelMode: String? = null
    var startLat: Double? = null
    var startLng: Double? = null
    var destLat: Double? = null
    var destLng: Double? = null
    var distance: Double? = null
    var duration: Double? = null
}
