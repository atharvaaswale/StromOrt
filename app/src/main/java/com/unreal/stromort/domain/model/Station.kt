package com.unreal.stromort.domain.model

data class Station(
    val id: Int,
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
    val connectors: List<Connector>,
    val isBookmarked: Boolean = false
) {
    val maxPowerKw: Double
        get() = connectors.maxOfOrNull { it.powerKw ?: 0.0 } ?: 0.0
}

data class Connector(
    val id: Int,
    val typeName: String,
    val powerKw: Double?,
    val quantity: Int,
    val isOperational: Boolean
)