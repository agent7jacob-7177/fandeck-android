package com.code7.fandeck.ui.platform

import android.os.Build
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.fromHtml

@Composable
actual fun BackHandler(
    enabled: Boolean,
    onBack: () -> Unit,
) = androidx.activity.compose.BackHandler(enabled, onBack)

@ChecksSdkIntAtLeast(api = Build.VERSION_CODES.S)
actual val blurSupported: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

@Composable
actual fun smallestScreenWidthDp(): Int = LocalConfiguration.current.smallestScreenWidthDp

actual fun boldHtml(html: String): AnnotatedString = AnnotatedString.fromHtml(html)
