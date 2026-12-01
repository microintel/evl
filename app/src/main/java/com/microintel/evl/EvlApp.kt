package com.microintel.evl

import android.app.Application

class EvlApp : Application() {
    companion object { lateinit var instance: EvlApp; private set }
    override fun onCreate() { super.onCreate(); instance = this }
}
