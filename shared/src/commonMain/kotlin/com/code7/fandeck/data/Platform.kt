package com.code7.fandeck.data

import kotlin.time.Clock

/** Milliseconds since the epoch, as `System.currentTimeMillis()` gave on Android. */
fun currentTimeMillis(): Long = Clock.System.now().toEpochMilliseconds()

/** [text] in Unicode canonical decomposition (NFD): "é" becomes "e" and a combining accent. */
expect fun decomposeCanonical(text: String): String

/** Orders text as an English reader expects (case and accents count after the letters). */
expect fun englishCollator(): Comparator<String>
