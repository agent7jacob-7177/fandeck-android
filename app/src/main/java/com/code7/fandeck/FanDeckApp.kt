package com.code7.fandeck

import android.app.Application

class FanDeckApp : Application() {
    val container: AppContainer by lazy { AppContainer() }
}
