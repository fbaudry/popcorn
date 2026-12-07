package com.popcorn.live.ui.navigation

enum class AppSection(
    val title: String,
    val sidebarLabel: String,
    val emoji: String,
) {
    Home(title = "Accueil", sidebarLabel = "Accueil", emoji = "🏠"),
    Live(title = "Direct", sidebarLabel = "Direct", emoji = "📺"),
    Movies(title = "Films", sidebarLabel = "Films", emoji = "🎬"),
    Series(title = "Séries", sidebarLabel = "Séries", emoji = "🎞️"),
}
