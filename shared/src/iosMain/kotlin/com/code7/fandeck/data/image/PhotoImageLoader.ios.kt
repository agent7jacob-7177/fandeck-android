package com.code7.fandeck.data.image

import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.darwin.Darwin

actual fun photoHttpEngine(): HttpClientEngine =
    Darwin.create {
        configureSession { HTTPMaximumConnectionsPerHost = PhotoImageLoader.MAX_REQUESTS_PER_HOST.toLong() }
    }
