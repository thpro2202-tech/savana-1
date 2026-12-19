package com.example.game.network

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query

interface LeaderboardApi {
  @GET("leaderboard")
  suspend fun getLeaderboard(
    @Query("metric") metric: String = "kills",
    @Query("courseId") courseId: String = "default",
    @Query("limit") limit: Int = 50,
  ): Response<LeaderboardResponse>

  @GET("leaderboard/parkour")
  suspend fun getParkourLeaderboard(
    @Query("courseId") courseId: String = "default",
    @Query("limit") limit: Int = 50,
  ): Response<LeaderboardResponse>

  @POST("parkour/record")
  suspend fun submitParkourRecord(@Body body: SubmitParkourRecordRequest): Response<SubmitParkourRecordResponse>

  @GET("matches/history")
  suspend fun getMatchHistory(@Query("limit") limit: Int = 20): Response<MatchHistoryResponse>
}
