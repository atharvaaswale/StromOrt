package com.unreal.stromort.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.unreal.stromort.domain.model.Connector
import com.unreal.stromort.domain.model.Station

@Entity(tableName = "saved_stations")
data class StationEntity(
    @PrimaryKey val id: Int,
    val name: String,
    val address: String,
    val town: String,
    val latitude: Double,
    val longitude: Double,
    val distanceKm: Double?,
    val isOperational: Boolean,
    val statusText: String,
    val operatorName: String,
    val usageType: String,
    val usageCost: String?,
    val accessComments: String?,
    val generalComments: String?,
    val totalPoints: Int,
    val connectorsJson: String
)

private val gson = Gson()

fun Station.toEntity(): StationEntity = StationEntity(
    id = id,
    name = name,
    address = address,
    town = town,
    latitude = latitude,
    longitude = longitude,
    distanceKm = distanceKm,
    isOperational = isOperational,
    statusText = statusText,
    operatorName = operatorName,
    usageType = usageType,
    usageCost = usageCost,
    accessComments = accessComments,
    generalComments = generalComments,
    totalPoints = totalPoints,
    connectorsJson = gson.toJson(connectors)
)

fun StationEntity.toDomain(): Station {
    val type = object : TypeToken<List<Connector>>() {}.type
    val parsedConnectors: List<Connector> = try {
        gson.fromJson(connectorsJson, type) ?: emptyList()
    } catch (_: Exception) {
        emptyList()
    }

    return Station(
        id = id,
        name = name,
        address = address,
        town = town,
        latitude = latitude,
        longitude = longitude,
        distanceKm = distanceKm,
        isOperational = isOperational,
        statusText = statusText,
        operatorName = operatorName,
        usageType = usageType,
        usageCost = usageCost,
        accessComments = accessComments,
        generalComments = generalComments,
        totalPoints = totalPoints,
        connectors = parsedConnectors,
        isBookmarked = true
    )
}