package com.example.safestarr.dataModel

import com.google.firebase.firestore.GeoPoint
import com.google.firebase.firestore.ServerTimestamp
import java.util.Date

data class SearchedAndSavedLocation(
    var Id: String = "",
    var coordinates: GeoPoint? = null,
    var formattedAddress: String = "",
    var name: String = "",
    var distance: String = "",
    @ServerTimestamp var time: Date? = null,
    var type: String = "searched",
    var userId: String = "",
    var timestamp: Long = 0L
)