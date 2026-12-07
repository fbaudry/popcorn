package com.popcorn.live.config

import android.content.Context
import com.popcorn.live.user.ProfileId

class ProfilePreferences(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        "popcorn_profiles",
        Context.MODE_PRIVATE,
    )

    fun lastProfile(accountKey: String): ProfileId? {
        val saved = preferences.getString("last_profile.$accountKey", null)
        return ProfileId.entries.firstOrNull { it.storageKey == saved }
    }

    fun saveLastProfile(accountKey: String, profileId: ProfileId) {
        preferences.edit().putString("last_profile.$accountKey", profileId.storageKey).apply()
    }
}
