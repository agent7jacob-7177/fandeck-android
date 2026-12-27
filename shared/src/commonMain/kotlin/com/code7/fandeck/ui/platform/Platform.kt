package com.code7.fandeck.ui.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.AnnotatedString

/** Calls [onBack] for the system back gesture or button while [enabled] (Android back, iOS edge swipe). */
@Composable
expect fun BackHandler(
    enabled: Boolean = true,
    onBack: () -> Unit,
)

/** Whether `Modifier.blur` draws on this device: Android 12 and later, and iOS. */
expect val blurSupported: Boolean

/** The window's smallest width in dp, as Android's `Configuration.smallestScreenWidthDp`. */
@Composable
expect fun smallestScreenWidthDp(): Int

/** [html] with its `<b>` runs bold, as Android's `AnnotatedString.fromHtml` reads them. */
expect fun boldHtml(html: String): AnnotatedString

/**
 * While composed, the status bar draws its clock and icons light, for the dark backdrop of search
 * and the lifted card in the light theme; after that, as before. Call it from one place at a time.
 */
@Composable
expect fun LightStatusBarContent()
