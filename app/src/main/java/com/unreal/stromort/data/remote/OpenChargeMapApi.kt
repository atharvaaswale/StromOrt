package com.unreal.stromort.data.remote

import retrofit2.http.GET
import retrofit2.http.Query

interface OpenChargeMapApi {

    @GET("v3/poi/")
    suspend fun getNearbyStations(
        @Query("output") output: String = "json",
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("distance") distanceKm: Int = 10,
        @Query("distanceunit") distanceUnit: String = "KM",
        @Query("maxresults") maxResults: Int = 25,
        @Query("compact") compact: Boolean = true,
        @Query("verbose") verbose: Boolean = false
    ): List<StationDto>

    @GET("v3/poi/")
    suspend fun getStationDetail(
        @Query("output") output: String = "json",
        @Query("chargepointid") stationId: Int,
        @Query("compact") compact: Boolean = false,
        @Query("verbose") verbose: Boolean = true
    ): List<StationDto>
}