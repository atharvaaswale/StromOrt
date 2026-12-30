package com.unreal.stromort.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface StationDao {

    @Query("SELECT * FROM saved_stations ORDER BY name ASC")
    fun getAllSavedStations(): Flow<List<StationEntity>>

    @Query("SELECT id FROM saved_stations")
    fun getSavedStationIds(): Flow<List<Int>>

    @Query("SELECT * FROM saved_stations WHERE id = :stationId LIMIT 1")
    suspend fun getStationById(stationId: Int): StationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStation(station: StationEntity)

    @Delete
    suspend fun deleteStation(station: StationEntity)

    @Query("DELETE FROM saved_stations WHERE id = :stationId")
    suspend fun deleteById(stationId: Int)
}