package com.example

import android.app.Application
import com.example.data.local.PinShiftDatabase
import com.example.data.local.PreferencesStore
import com.example.data.remote.GeocodingRepository
import com.example.data.remote.OsrmRoutingRepository
import com.example.data.repository.LocationRepository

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

        database = PinShiftDatabase.getInstance(this)
        locationRepository = LocationRepository(database.pinShiftDao())
        preferencesStore = PreferencesStore(this)
        geocodingRepository = GeocodingRepository()
        routingRepository = OsrmRoutingRepository()
    }
}
