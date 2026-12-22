package com.example.util

object SimulationLimits {
    const val MIN_SPEED_KMH = 1f
    const val MAX_SPEED_KMH = 120f
    const val MIN_INTERVAL_MS = 500L
    const val MAX_INTERVAL_MS = 2500L
    const val MAX_ROUTE_WAYPOINTS = 500
    const val MAX_HISTORY_ENTRIES = 100
    const val MIN_ACCURACY_METERS = 1.5f
    const val MAX_ACCURACY_METERS = 25f
    const val MIN_DRIFT_METERS = 0.5f
    const val MAX_DRIFT_METERS = 15f
    const val MAX_ALTITUDE_METERS = 500f
}

object PinShiftIdentity {
    const val USER_AGENT = "PinShiftAndroid/1.0 (https://github.com/shantheai/PinShift)"
    const val NOTIFICATION_CHANNEL_ID = "pinshift_live_panel_v2"
}
