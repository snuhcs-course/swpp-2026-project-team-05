package com.swpp.team5.frameless.data

internal data class MarketQuote(val id: String, val value: Double, val changePercent: Double,
    val observedAt: String, val isClosed: Boolean)
