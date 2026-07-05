package com.clarityboost.app.data.remote

import com.clarityboost.app.data.model.EnhancementRequest
import com.clarityboost.app.data.model.EnhancementResponse
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Body
import retrofit2.http.Path

interface ApiService {
    @POST("enhance")
    suspend fun enhanceMedia(@Body request: EnhancementRequest): Response<EnhancementResponse>
    
    @GET("enhance/status/{id}")
    suspend fun getEnhancementStatus(@Path("id") id: String): Response<EnhancementResponse>
}
