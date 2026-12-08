package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
data object LibraryRoute

@Serializable
data object PlaylistsRoute

@Serializable
data class PlaylistDetailRoute(
    val playlistId: Long = -1L,
    val smartType: String? = null
)

@Serializable
data object NowPlayingRoute
