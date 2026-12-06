package dev.hlmv.app

import android.app.Application

class HlmvApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashState.attach(this)
        CrashHandler.install(this)
    }
}
