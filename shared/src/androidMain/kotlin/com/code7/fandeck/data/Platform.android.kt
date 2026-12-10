package com.code7.fandeck.data

import java.text.Collator
import java.text.Normalizer
import java.util.Locale

actual fun decomposeCanonical(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFD)

actual fun englishCollator(): Comparator<String> {
    val collator = Collator.getInstance(Locale.ENGLISH)
    return Comparator { a, b -> collator.compare(a, b) }
}
