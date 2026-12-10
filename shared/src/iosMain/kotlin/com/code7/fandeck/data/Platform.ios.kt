package com.code7.fandeck.data

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSLocale
import platform.Foundation.NSMakeRange
import platform.Foundation.NSString
import platform.Foundation.compare
import platform.Foundation.create
import platform.Foundation.decomposedStringWithCanonicalMapping

@OptIn(BetaInteropApi::class)
private fun ns(text: String): NSString = NSString.create(string = text)

actual fun decomposeCanonical(text: String): String = ns(text).decomposedStringWithCanonicalMapping

private val English = NSLocale(localeIdentifier = "en")

/** Foundation's locale-aware compare in English, the iOS counterpart of `java.text.Collator` for English. */
@OptIn(ExperimentalForeignApi::class)
actual fun englishCollator(): Comparator<String> =
    Comparator { a, b ->
        val text = ns(a)
        text.compare(b, options = 0u, range = NSMakeRange(0u, text.length), locale = English).toInt()
    }
