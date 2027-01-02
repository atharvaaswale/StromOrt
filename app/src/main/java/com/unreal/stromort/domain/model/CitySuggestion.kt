package com.unreal.stromort.domain.model

data class CitySuggestion(
    val primaryText: String,
    val secondaryText: String?,
    val latitude: Double,
    val longitude: Double,
    val displayName: String = primaryText
)
