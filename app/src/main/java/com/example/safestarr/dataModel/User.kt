package com.example.safestarr.dataModel

import com.google.firebase.firestore.GeoPoint
import com.google.firebase.Timestamp

data class User(
    var uid: String = "",
    var email: String? = "",
    var name: String? = "",
    var password: String? = "",
    var signupType: String? = "",
    var status: Int? = null,
    var userName: String? = "",
    val created: Timestamp? = null,
    var updated: Timestamp? = null,
    var about: String? = "",
    var address: String? = "",
    var fcmToken: String? = "",
    var gender: String? = "",
    var imageUrl: String? = "",
    var lat_lng: GeoPoint? = null,
    var phoneCode: String? = "",
    var phoneNo: String? = "",
    var selectedConcerns: List<String> = emptyList(),
    var selectedEmergencyContacts: List<String> = emptyList(),

)