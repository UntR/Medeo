package com.untr.medeo.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import com.untr.medeo.R
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun MedeoLogo(modifier: Modifier = Modifier) {
    val dark = MiuixTheme.colorSchemeMode == ColorSchemeMode.Dark
    Icon(
        painter = painterResource(R.drawable.ic_medeo_logo_mark),
        contentDescription = "Medeo",
        modifier = modifier,
        tint = colorResource(if (dark) R.color.medeo_blue_night else R.color.medeo_blue)
    )
}
