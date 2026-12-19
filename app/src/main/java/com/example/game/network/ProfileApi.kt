package com.example.game.network

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PUT
import retrofit2.http.Path

interface ProfileApi {
  @GET("profile")
  suspend fun getProfile(): Response<ProfileResponse>

  @PUT("profile")
  suspend fun updateProfile(@Body body: UpdateProfileRequest): Response<UpdateProfileResponse>

  @GET("stats/{userId}")
  suspend fun getPlayerStats(@Path("userId") userId: String): Response<ProfileResponse>
}
