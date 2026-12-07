package com.popcorn.live.ui.components

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.popcorn.live.R

@Composable
internal fun PopcornBrand(modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(R.drawable.popcorn_brand),
        contentDescription = stringResource(R.string.app_name),
        alignment = Alignment.CenterStart,
        modifier = modifier,
    )
}
