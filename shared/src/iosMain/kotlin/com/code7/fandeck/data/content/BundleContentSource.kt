package com.code7.fandeck.data.content

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.io.IOException
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import platform.Foundation.NSBundle

/**
 * Reads the content bundled with the iOS app at `<bundle>/<root>/<path>` (Android: the APK's
 * `assets/content`). The Xcode project copies `app/src/main/assets/content` into the app bundle as
 * a folder named `content`, so both platforms ship the same files.
 */
class BundleContentSource(
    private val bundle: NSBundle = NSBundle.mainBundle,
    private val root: String = "content",
) : ContentSource {
    override suspend fun read(path: String): String =
        withContext(Dispatchers.IO) {
            val resources = bundle.resourcePath ?: throw IOException("No resource directory in $bundle")
            val file = Path(resources, root, path)
            if (!SystemFileSystem.exists(file)) throw IOException("Not bundled: $root/$path")
            file.readText()
        }
}
