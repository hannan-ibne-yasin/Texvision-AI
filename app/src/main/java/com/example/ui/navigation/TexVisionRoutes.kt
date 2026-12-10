package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
data object InspectRoute

@Serializable
data object HistoryRoute

@Serializable
data object ModelRoute

@Serializable
data class ScanDetailRoute(val scanId: String)
