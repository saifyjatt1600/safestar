package com.example.safestarr.dataModel

import android.os.Parcelable
import com.google.firebase.Timestamp
import com.google.firebase.firestore.GeoPoint
import kotlinx.parcelize.IgnoredOnParcel
import kotlinx.parcelize.Parcelize

@Parcelize
data class MyUnsafeLocation(
    val id: String = "",
    val title: String = "",
    val address: String = "",
    val category: String = "",
    val description: String = "",
    val imageURLs: List<String> = emptyList(),
    val categoryImage: String = "",
    val status: String = "approved",
    val uid: String = "",
    @IgnoredOnParcel
    val geoPoint: GeoPoint? = null,
    @IgnoredOnParcel
    val timestamp: Timestamp? = null,
    val rating: Int = 0,
    val distance: String = "",
    val type: String = "unSafeLocation",
    val placeId: String? = null
) : Parcelable {

    constructor() : this(
        id = "",
        title = "",
        address = "",
        category = "",
        description = "",
        imageURLs = emptyList(),
        categoryImage = "",
        status = "approved",
        uid = "",
        geoPoint = null,
        timestamp = null,
        type = "unSafeLocation"
    )
}