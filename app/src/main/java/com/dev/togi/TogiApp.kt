package com.dev.togi

import android.app.Application
import com.dev.togi.data.shell.ShizukuBridge

class TogiApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ShizukuBridge.init(this)
    }
}
