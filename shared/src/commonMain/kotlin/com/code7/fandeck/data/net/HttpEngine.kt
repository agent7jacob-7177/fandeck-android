package com.code7.fandeck.data.net

import io.ktor.client.engine.HttpClientEngine

/** The platform's HTTP engine for the Wikimedia, YouTube and Bluesky clients: OkHttp on Android, Darwin on iOS. */
expect fun httpEngine(): HttpClientEngine
