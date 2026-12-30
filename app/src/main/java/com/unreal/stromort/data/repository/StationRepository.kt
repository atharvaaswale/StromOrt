package com.unreal.stromort.data.repository

import com.unreal.stromort.data.local.StationDao
import com.unreal.stromort.data.local.toDomain
import com.unreal.stromort.data.local.toEntity
import com.unreal.stromort.data.remote.OpenChargeMapApi
import com.unreal.stromort.domain.model.Station
import com.unreal.stromort.domain.model.toDomain
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class StationRepository @Inject constructor(
    private val api: OpenChargeMapApi,
    private val dao: StationDao
) {

    fun getSavedStations(): Flow<List<Station>> =
        dao.getAllSavedStations().map { entities -> entities.map { it.toDomain() } }

    fun getSavedStationIds(): Flow<List<Int>> = dao.getSavedStationIds()

    suspend fun getNearbyStations(
        latitude: Double,
        longitude: Double,
        distanceKm: Int = 10
    ): Result<List<Station>> = runCatching {
        api.getNearbyStations(
            latitude = latitude,
            longitude = longitude,
            distanceKm = distanceKm
        ).map { it.toDomain() }
    }

    suspend fun getStationDetail(stationId: Int): Result<Station> = runCatching {
        // Offline-first: check Room bookmark cache first
        val cached = dao.getStationById(stationId)
        try {
            val remote = api.getStationDetail(stationId = stationId).firstOrNull()
                ?: throw NoSuchElementException("Station not found")
            remote.toDomain(isBookmarked = cached != null)
        } catch (e: Exception) {
            cached?.toDomain() ?: throw e
        }
    }

    suspend fun toggleBookmark(station: Station): Boolean {
        return if (dao.getStationById(station.id) != null) {
            dao.deleteById(station.id)
            false
        } else {
            dao.insertStation(station.copy(isBookmarked = true).toEntity())
            true
        }
    }

    suspend fun saveStation(station: Station) {
        dao.insertStation(station.copy(isBookmarked = true).toEntity())
    }

    suspend fun deleteStation(station: Station) {
        dao.deleteById(station.id)
    }
}