package com.popcorn.live.user

enum class ProfileId(val storageKey: String) {
    First("firstOwner"),
    Second("secondOwner"),
}

sealed interface LibraryOwner {
    val storageKey: String

    data object Legacy : LibraryOwner {
        override val storageKey = "legacy"
    }

    data class Named(val profileId: ProfileId) : LibraryOwner {
        override val storageKey = profileId.storageKey
    }
}
