package com.example.game.network

import com.example.game.content.ContentManifestDto
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Streaming

interface ContentApi {
  @GET("content/manifest")
  suspend fun getManifest(
    @Query("clientVersion") clientVersion: Int,
  ): Response<ContentManifestDto>

  @Streaming
  @GET("content/assets/{id}")
  suspend fun downloadAsset(
    @Path("id") assetId: String,
  ): Response<ResponseBody>

  @GET("content/preview/manifest")
  suspend fun getPreviewManifest(
    @Query("clientVersion") clientVersion: Int,
    @Query("type") focusType: String? = null,
    @Query("id") focusId: String? = null,
  ): Response<ContentManifestDto>

  @Streaming
  @GET("content/preview/assets/{id}")
  suspend fun downloadPreviewAsset(
    @Path("id") assetId: String,
  ): Response<ResponseBody>
}
