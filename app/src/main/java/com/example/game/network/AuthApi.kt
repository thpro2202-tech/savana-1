package com.example.game.network

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST

interface AuthApi {
  @GET("health")
  suspend fun health(): Response<HealthResponse>

  @GET("usage")
  suspend fun usage(): Response<UsageSnapshotResponse>

  @POST("auth/register")
  suspend fun register(@Body body: RegisterRequest): Response<AuthResponse>

  @POST("auth/login")
  suspend fun login(@Body body: LoginRequest): Response<AuthResponse>

  @POST("auth/logout")
  suspend fun logout(): Response<LogoutResponse>

  @GET("auth/me")
  suspend fun me(): Response<MeResponse>
}
