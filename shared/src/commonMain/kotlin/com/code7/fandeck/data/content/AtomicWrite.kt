package com.code7.fandeck.data.content

import kotlinx.io.IOException
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.writeString

/** Writes [text] to a temporary file, then moves it over [target]; false, keeping the old file, when it fails. */
internal fun writeAtomically(
    target: Path,
    text: String,
): Boolean =
    try {
        val parent = checkNotNull(target.parent)
        SystemFileSystem.createDirectories(parent)
        val tmp = Path(parent, target.name + ".tmp")
        SystemFileSystem.sink(tmp).buffered().use { it.writeString(text) }
        SystemFileSystem.atomicMove(tmp, target)
        true
    } catch (_: IOException) {
        false
    }
