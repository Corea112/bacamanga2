package com.bacamanga

import android.app.Application
import coil.Coil
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.bacamanga.di.AppContainer
import com.bacamanga.relay.RelayEngine

class BacaMangaApp : Application(), ImageLoaderFactory {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        Coil.setImageLoader(container.imageLoader)
        RelayEngine.init(this)
    }

    override fun newImageLoader(): ImageLoader = container.imageLoader
}