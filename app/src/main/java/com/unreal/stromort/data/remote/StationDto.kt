package com.unreal.stromort.data.remote

import com.google.gson.annotations.SerializedName

data class StationDto(
    @SerializedName("ID") val id: Int,
    @SerializedName("AddressInfo") val addressInfo: AddressInfoDto?,
    @SerializedName("Connections") val connections: List<ConnectionDto>?,
    @SerializedName("NumberOfPoints") val numberOfPoints: Int?,
    @SerializedName("GeneralComments") val generalComments: String?,
    @SerializedName("UsageCost") val usageCost: String?,
    @SerializedName("StatusTypeID") val statusTypeId: Int?,
    @SerializedName("StatusType") val statusType: TitleDto?,
    @SerializedName("OperatorInfo") val operatorInfo: OperatorInfoDto?,
    @SerializedName("UsageType") val usageType: TitleDto?,
    @SerializedName("DateLastStatusUpdate") val lastUpdated: String?
)

data class AddressInfoDto(
    @SerializedName("Title") val title: String?,
    @SerializedName("AddressLine1") val addressLine1: String?,
    @SerializedName("Town") val town: String?,
    @SerializedName("Postcode") val postcode: String?,
    @SerializedName("Latitude") val latitude: Double?,
    @SerializedName("Longitude") val longitude: Double?,
    @SerializedName("AccessComments") val accessComments: String?,
    @SerializedName("Distance") val distanceKm: Double?
)

data class ConnectionDto(
    @SerializedName("ID") val id: Int,
    @SerializedName("ConnectionTypeID") val connectionTypeId: Int?,
    @SerializedName("ConnectionType") val connectionType: TitleDto?,
    @SerializedName("StatusTypeID") val statusTypeId: Int?,
    @SerializedName("StatusType") val statusType: TitleDto?,
    @SerializedName("PowerKW") val powerKw: Double?,
    @SerializedName("Quantity") val quantity: Int?
)

data class OperatorInfoDto(
    @SerializedName("Title") val title: String?
)

data class TitleDto(
    @SerializedName("Title") val title: String?,
    @SerializedName("IsOperational") val isOperational: Boolean? = null
)