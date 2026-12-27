package com.example

import android.app.Application
import com.example.data.local.PinShiftDatabase
import com.example.data.local.PreferencesStore
import com.example.data.remote.GeocodingRepository
import com.example.data.remote.OsrmRoutingRepository
import com.example.data.repository.LocationRepository
import com.example.util.PinShiftIdentity
import org.osmdroid.config.Configuration
import java.io.File

class PinShiftApp : Application() {

    lateinit var database: PinShiftDatabase
        private set

    lateinit var locationRepository: LocationRepository
        private set

    lateinit var preferencesStore: PreferencesStore
        private set

    lateinit var geocodingRepository: GeocodingRepository
        private set

    lateinit var routingRepository: OsrmRoutingRepository
        private set

    override fun onCreate() {
        super.onCreate()
        configureOsmdroid()

        database = PinShiftDatabase.getInstance(this)
        locationRepository = LocationRepository(database.pinShiftDao())
        preferencesStore = PreferencesStore(this)
        geocodingRepository = GeocodingRepository()
        routingRepository = OsrmRoutingRepository()
    }

    private fun configureOsmdroid() {
        val config = Configuration.getInstance()
        config.userAgentValue = PinShiftIdentity.USER_AGENT
        val osmdroidBase = File(cacheDir, "osmdroid").apply { mkdirs() }
        val tileCache = File(osmdroidBase, "tiles").apply { mkdirs() }
        config.osmdroidBasePath = osmdroidBase
        config.osmdroidTileCache = tileCache
        config.tileDownloadThreads = 4
        config.tileDownloadMaxQueueSize = 40
        config.tileFileSystemCacheMaxBytes = 250L * 1024L * 1024L
        config.tileFileSystemCacheTrimBytes = 200L * 1024L * 1024L
    }
}
