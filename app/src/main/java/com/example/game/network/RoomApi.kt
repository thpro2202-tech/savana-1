package com.example.game.network

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path

interface RoomApi {
  @GET("rooms")
  suspend fun listRooms(): Response<RoomListResponse>

  @POST("rooms")
  suspend fun createRoom(@Body body: CreateRoomRequest): Response<CreateRoomResponse>

  @POST("rooms/{code}/join")
  suspend fun joinRoom(@Path("code") roomCode: String): Response<JoinRoomResponse>
}
