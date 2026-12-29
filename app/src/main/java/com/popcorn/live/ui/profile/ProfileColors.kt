package com.popcorn.live.ui.profile

import androidx.compose.ui.graphics.Color
import com.popcorn.live.user.ProfileTheme

internal val ProfileTheme.glow: Color
    get() = when (this) {
        ProfileTheme.PREMIERE -> Color(0xFFFFAC43)
        ProfileTheme.NEON -> Color(0xFFED539D)
        ProfileTheme.ART_DECO -> Color(0xFFE2AD54)
        ProfileTheme.COSMOS -> Color(0xFF62B8FF)
        ProfileTheme.WESTERN -> Color(0xFFFF9C39)
        ProfileTheme.GIVRE -> Color(0xFFAD80FF)
    }

internal val ProfileTheme.light: Color
    get() = when (this) {
        ProfileTheme.PREMIERE -> Color(0xFFFFEBAD)
        ProfileTheme.NEON -> Color(0xFF9BEEFF)
        ProfileTheme.ART_DECO -> Color(0xFFFFE8A0)
        ProfileTheme.COSMOS -> Color(0xFFE3F6FF)
        ProfileTheme.WESTERN -> Color(0xFFFFE0A6)
        ProfileTheme.GIVRE -> Color(0xFFF2DBFF)
    }
