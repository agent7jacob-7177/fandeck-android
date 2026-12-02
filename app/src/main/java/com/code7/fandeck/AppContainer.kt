package com.code7.fandeck

import kotlinx.serialization.json.Json

/** Hand-wired dependencies, created once by [FanDeckApp]. */
class AppContainer {
    val json: Json =
        Json {
            ignoreUnknownKeys = true
            explicitNulls = false
        }
}
