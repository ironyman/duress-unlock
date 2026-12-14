package com.duressunlock

import android.app.Application
import com.duressunlock.data.FakeRepo

class DuressApp : Application() {
    override fun onCreate() {
        super.onCreate()
        FakeRepo.init(this)
    }
}
