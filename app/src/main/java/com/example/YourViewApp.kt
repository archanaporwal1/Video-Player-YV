package com.example

import android.app.Application
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import com.example.cache.CacheHolder

class YourViewApp : Application() {
    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        // Initialize download manager & offline cache index early so cached badges load immediately
        CacheHolder.getDownloadManager(this)
    }
}
