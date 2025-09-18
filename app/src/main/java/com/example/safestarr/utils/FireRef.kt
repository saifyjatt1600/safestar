package com.example.safestarr.utils


import android.annotation.SuppressLint
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.FirebaseFirestore

object FireRef {
   @SuppressLint("StaticFieldLeak")
   private val db = FirebaseFirestore.getInstance()

    val feedback: CollectionReference = db.collection("Feedback")
    val unsafeLocations = FirebaseFirestore.getInstance().collection("unsafeLocations")
}
