package com.example.safestarr.services

import com.example.safestarr.dataModel.NotificationRequest
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.POST

interface ApiService {
    @POST("send-notification")
    suspend fun sendNotification(@Body request: NotificationRequest): Response<Unit>
}