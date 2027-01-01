package com.dev.hone

import android.app.Application
import com.dev.hone.data.shell.ShizukuBridge

class HoneApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ShizukuBridge.init(this)
    }
}
