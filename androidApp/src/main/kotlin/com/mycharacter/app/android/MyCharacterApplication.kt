package com.mycharacter.app.android

import android.app.Application
import com.mycharacter.app.storage.AndroidPlatformHost
import com.mycharacter.app.ui.AppController

class MyCharacterApplication : Application() {

    val controller: AppController by lazy { AppController() }

    override fun onCreate() {
        super.onCreate()
        AndroidPlatformHost.init(this)
    }
}
