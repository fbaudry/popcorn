package com.popcorn.live.user

import java.util.UUID
import kotlinx.serialization.Serializable

@Serializable
enum class ProfileTheme { PREMIERE, NEON, ART_DECO, COSMOS, WESTERN, GIVRE }

@Serializable
data class ViewerProfile(val id: String, val name: String, val theme: ProfileTheme)

data class AccountProfiles(
    val profiles: List<ViewerProfile>,
    val selectedId: String?,
    val hasLegacyHistory: Boolean = false,
) {
    val selected: ViewerProfile? get() = profiles.find { it.id == selectedId }
    val owner: LibraryOwner?
        get() = selected?.let { LibraryOwner.Named(it.id) } ?: LibraryOwner.Legacy.takeIf { hasLegacyHistory }

    fun create(name: String, theme: ProfileTheme): AccountProfiles {
        require(profiles.size < MAX_PROFILES && name.isNotBlank())
        val profile = ViewerProfile(UUID.randomUUID().toString(), name, theme)
        return copy(profiles = profiles + profile, selectedId = profile.id)
    }

    fun edit(id: String, name: String, theme: ProfileTheme): AccountProfiles {
        require(name.isNotBlank())
        val updated = profiles.map { if (it.id == id) it.copy(name = name, theme = theme) else it }
        return copy(profiles = updated, selectedId = id)
    }

    companion object {
        const val MAX_PROFILES = 6
    }
}
