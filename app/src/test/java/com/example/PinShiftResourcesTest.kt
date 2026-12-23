package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.PreferencesStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PinShiftResourcesTest {

    @Test
    fun appNameAndThemeResources_exist() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("PinShift", appName)
        assertTrue(context.getString(R.string.error_route_min_waypoints).isNotBlank())
        assertTrue(context.getString(R.string.clear_history_dialog_title).isNotBlank())
        assertTrue(R.style.Theme_PinShift != 0)
    }

    @Test
    fun preferencesStore_rejectsNonFiniteAndOutOfRangeCoordinates() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = PreferencesStore(context)

        store.saveLastCoordinate(Double.NaN, 0.0)
        store.saveLastCoordinate(95.0, 0.0)
        store.saveLastCoordinate(0.0, 181.0)
        store.saveLastCoordinate(Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)
        assertNull(store.lastCoordinateOrNullFlow.first())

        store.saveLastCoordinate(28.6139, 77.2090)
        val saved = store.lastCoordinateOrNullFlow.first()
        assertNotNull(saved)
        assertEquals(28.6139, saved!!.first, 1e-6)
        assertEquals(77.2090, saved.second, 1e-6)
    }

    @Test
    fun preferencesStore_sanitizesNonFiniteSettings() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = PreferencesStore(context)

        store.updateSettings {
            it.copy(
                accuracyMeters = Float.NaN,
                altitudeMeters = Double.POSITIVE_INFINITY,
                driftRadiusMeters = Float.NEGATIVE_INFINITY,
                defaultSpeedKmh = Float.NaN
            )
        }
        val settings = store.settingsFlow.first()
        assertTrue(settings.accuracyMeters.isFinite())
        assertTrue(settings.altitudeMeters.isFinite())
        assertTrue(settings.driftRadiusMeters.isFinite())
        assertTrue(settings.defaultSpeedKmh.isFinite())
    }
}
