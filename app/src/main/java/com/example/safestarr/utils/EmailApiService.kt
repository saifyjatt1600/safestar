package com.example.safestarr.utils

import retrofit2.Response
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.POST
import retrofit2.http.Query

data class ApiResponse(
    val success: Boolean,
    val message: String
)

interface EmailApiService {
    @FormUrlEncoded
    @POST("mailapi/index.php")
    suspend fun sendVerificationEmail(
        @Query("key") key: String = "sk286292djd926d",
        @Field("to") to: String,
        @Field("subject") subject: String,
        @Field("message") message: String
    ): Response<ApiResponse>
}
