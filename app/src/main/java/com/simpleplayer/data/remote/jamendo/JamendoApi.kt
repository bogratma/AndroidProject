package com.simpleplayer.data.remote.jamendo

import com.simpleplayer.data.remote.jamendo.dto.JamendoResponse
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.Query

internal interface JamendoApi {
    @Headers("Accept: application/json")
    @GET("tracks/?format=json")
    suspend fun tracks(
        @Query("namesearch") titleQuery: String?,
        @Query("order") order: String?,
        @Query("limit") limit: Int,
        @Query("offset") offset: Int?,
        @Query("id") id: Int? = null,
        @Query("fullcount") fullCount: Boolean? = null
    ): Response<JamendoResponse>
}
