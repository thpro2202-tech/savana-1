package com.example.game.network

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PUT

interface CloudSaveApi {
  @GET("cloud-save")
  suspend fun getCloudSave(): Response<CloudSaveResponse>

  @PUT("cloud-save")
  suspend fun putCloudSave(@Body body: PutCloudSaveRequest): Response<PutCloudSaveResponse>
}
