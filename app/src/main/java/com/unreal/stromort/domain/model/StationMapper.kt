package com.unreal.stromort.domain.model

import com.unreal.stromort.data.remote.ConnectionDto
import com.unreal.stromort.data.remote.StationDto

fun StationDto.toDomain(isBookmarked: Boolean = false): Station {
    val addr = addressInfo
    val formattedAddress = listOfNotNull(
        addr?.addressLine1?.takeIf { it.isNotBlank() },
        listOfNotNull(addr?.postcode, addr?.town).joinToString(" ").takeIf { it.isNotBlank() }
    ).joinToString(", ")

    val mappedConnectors = connections.orEmpty().map { it.toDomain() }
    val operational = statusType?.isOperational ?: (statusTypeId == 50)

    return Station(
        id = id,
        name = addr?.title?.takeIf { it.isNotBlank() } ?: "Unnamed Station",
        address = formattedAddress.ifBlank { "Address unavailable" },
        town = addr?.town.orEmpty(),
        latitude = addr?.latitude ?: 0.0,
        longitude = addr?.longitude ?: 0.0,
        distanceKm = addr?.distanceKm,
        isOperational = operational,
        statusText = statusType?.title ?: if (operational) "Operational" else "Unavailable",
        operatorName = operatorInfo?.title?.takeIf { it.isNotBlank() } ?: "Independent Operator",
        usageType = usageType?.title ?: "Public",
        usageCost = usageCost?.takeIf { it.isNotBlank() },
        accessComments = addr?.accessComments?.takeIf { it.isNotBlank() },
        generalComments = generalComments?.takeIf { it.isNotBlank() },
        totalPoints = numberOfPoints ?: mappedConnectors.sumOf { it.quantity },
        connectors = mappedConnectors,
        isBookmarked = isBookmarked
    )
}

private fun ConnectionDto.toDomain(): Connector {
    val label = connectionType?.title ?: when (connectionTypeId) {
        33 -> "CCS (Type 2)"
        25 -> "Type 2"
        2 -> "CHAdeMO"
        28 -> "Schuko"
        else -> "Unknown Plug"
    }
    val operational = statusType?.isOperational ?: (statusTypeId == 50)

    return Connector(
        id = id,
        typeName = label,
        powerKw = powerKw,
        quantity = quantity ?: 1,
        isOperational = operational
    )
}