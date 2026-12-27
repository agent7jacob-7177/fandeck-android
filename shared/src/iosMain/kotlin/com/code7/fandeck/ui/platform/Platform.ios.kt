package com.code7.fandeck.ui.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
actual fun BackHandler(
    enabled: Boolean,
    onBack: () -> Unit,
) = NavigationBackHandler(
    state = rememberNavigationEventState(NavigationEventInfo.None),
    isBackEnabled = enabled,
    onBackCompleted = onBack,
)

actual val blurSupported: Boolean = true

@OptIn(ExperimentalComposeUiApi::class)
@Composable
actual fun smallestScreenWidthDp(): Int {
    val size = LocalWindowInfo.current.containerSize
    return (min(size.width, size.height) / LocalDensity.current.density).roundToInt()
}

/**
 * What the app shell's view controller shows in the status bar: it reads [light] and is told of a
 * change through [onChange]. SwiftUI's own host does not ask a child for a style, so the shell is UIKit.
 */
object IosStatusBar {
    var light: Boolean = false
        private set

    var onChange: (() -> Unit)? = null

    internal fun show(light: Boolean) {
        this.light = light
        onChange?.invoke()
    }
}

@Composable
actual fun LightStatusBarContent() {
    DisposableEffect(Unit) {
        IosStatusBar.show(true)
        onDispose { IosStatusBar.show(false) }
    }
}

/** Bold for `<b>…</b>`; other tags are not used by the app's strings and are dropped. */
actual fun boldHtml(html: String): AnnotatedString =
    buildAnnotatedString {
        var bold = 0
        var start = 0
        Regex("</?b>|<[^>]*>").findAll(html).forEach { tag ->
            append(html.substring(start, tag.range.first))
            when (tag.value) {
                "<b>" -> bold = pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                "</b>" -> pop(bold)
            }
            start = tag.range.last + 1
        }
        append(html.substring(start))
    }
