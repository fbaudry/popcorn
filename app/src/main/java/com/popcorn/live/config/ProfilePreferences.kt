package com.popcorn.live.config

import android.content.Context
import androidx.core.content.edit
import com.popcorn.live.user.AccountProfiles
import com.popcorn.live.user.LibraryOwner
import com.popcorn.live.user.ProfileId
import com.popcorn.live.user.ProfileTheme
import com.popcorn.live.user.ViewerProfile
import kotlinx.serialization.json.Json

class ProfilePreferences(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        "popcorn_profiles",
        Context.MODE_PRIVATE,
    )

    internal fun premiere(accountKey: String, owner: LibraryOwner): String? =
        preferences.getString("premiere.v1.$accountKey.${owner.storageKey}", null)

    internal fun savePremiere(accountKey: String, owner: LibraryOwner, value: String) {
        preferences.edit { putString("premiere.v1.$accountKey.${owner.storageKey}", value) }
    }

    fun usesPopcornCategories(accountKey: String, owner: LibraryOwner): Boolean =
        preferences.getBoolean("popcorn_categories.$accountKey.${owner.storageKey}", false)

    fun setPopcornCategories(accountKey: String, owner: LibraryOwner, enabled: Boolean) {
        preferences.edit { putBoolean("popcorn_categories.$accountKey.${owner.storageKey}", enabled) }
    }

    suspend fun load(
        accountKey: String,
        hasLegacyHistory: Boolean,
        hasOriginalLibrary: suspend () -> Boolean,
    ): AccountProfiles {
        val lastId = preferences.getString("last_profile.$accountKey", null)
        val saved = preferences.getString("profiles.$accountKey", null)
        if (saved != null) return AccountProfiles(Json.decodeFromString(saved), lastId, hasLegacyHistory)

        // Splitting the original history did not necessarily set last_profile.
        val original = if (ProfileId.entries.any { it.storageKey == lastId } || hasOriginalLibrary()) {
            listOf(
                ViewerProfile(ProfileId.Chloe.storageKey, "Chloé", ProfileTheme.NEON),
                ViewerProfile(ProfileId.Florian.storageKey, "Florian", ProfileTheme.PREMIERE),
            )
        } else {
            emptyList()
        }
        return AccountProfiles(original, lastId, hasLegacyHistory)
    }

    fun save(accountKey: String, account: AccountProfiles) {
        preferences.edit {
            putString("profiles.$accountKey", Json.encodeToString(account.profiles))
            // Removing the named selection lets the original library reopen on its own.
            putString("last_profile.$accountKey", account.selected?.id)
        }
    }
}
