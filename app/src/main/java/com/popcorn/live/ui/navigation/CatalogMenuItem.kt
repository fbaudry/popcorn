package com.popcorn.live.ui.navigation

enum class CatalogMenuItemType {
    All,
    Favorites,
    Resume,
    Category,
}

data class CatalogMenuItem(
    val id: String,
    val title: String,
    val type: CatalogMenuItemType,
    val categoryId: String? = null,
)

object CatalogMenuIds {
    const val ALL = "catalog:all"
    const val FAVORITES = "library:favorites"
    const val RESUME = "library:resume"

    fun category(categoryId: String): String = "category:$categoryId"

    fun categoryId(menuItemId: String): String? =
        menuItemId.removePrefix("category:").takeIf { id -> id != menuItemId }

    fun theme(name: String): String = "theme:$name"

    fun themeName(menuItemId: String): String? =
        menuItemId.removePrefix("theme:").takeIf { it != menuItemId }
}
