package com.swpp.team5.frameless.data

internal data class WeatherSnapshot(
    val city: String,
    val temperature: Double,
    val minimum: Double,
    val maximum: Double,
    val condition: String,
    val observedAt: String
)
