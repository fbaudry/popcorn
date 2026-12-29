package com.popcorn.live.user

// Original destinations of the pre-profile history import and split.
enum class ProfileId(val storageKey: String) {
    Chloe("chloe"),
    Florian("florian"),
}

sealed interface LibraryOwner {
    val storageKey: String

    data object Legacy : LibraryOwner {
        override val storageKey = "legacy"
    }

    data class Named(override val storageKey: String) : LibraryOwner {
        constructor(profileId: ProfileId) : this(profileId.storageKey)

        init {
            require(storageKey.isNotBlank() && storageKey != Legacy.storageKey)
        }
    }
}
