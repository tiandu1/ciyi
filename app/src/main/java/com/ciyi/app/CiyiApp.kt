package com.ciyi.app

import android.app.Application
import com.ciyi.app.data.TtsSpeaker

class CiyiApp : Application() {

    lateinit var tts: TtsSpeaker
        private set

    override fun onCreate() {
        super.onCreate()
        tts = TtsSpeaker(this)
    }

    override fun onTerminate() {
        tts.shutdown()
        super.onTerminate()
    }
}
