package com.chintu.embroidery

import android.app.Application
import com.chintu.embroidery.data.share.NativeShareManager
import com.chintu.embroidery.data.storage.ImageProcessor
import com.chintu.embroidery.data.storage.LocalIndexCache
import com.chintu.embroidery.data.storage.SafDesignStorage
import com.chintu.embroidery.data.storage.ZipBackupManager
import com.chintu.embroidery.data.update.AppUpdater

class EmbroideryApp : Application() {
    val indexCache by lazy { LocalIndexCache(this) }
    val imageProcessor by lazy { ImageProcessor(this) }
    val safStorage by lazy { SafDesignStorage(this, imageProcessor) }
    val zipManager by lazy { ZipBackupManager(this, safStorage) }
    val shareManager by lazy { NativeShareManager(this, safStorage, imageProcessor) }
    val appUpdater by lazy { AppUpdater(this) }

    override fun onCreate() {
        super.onCreate()
        appUpdater.cleanupUpdateCache()
    }
}
