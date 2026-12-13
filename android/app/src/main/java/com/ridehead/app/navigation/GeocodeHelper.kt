package com.ridehead.app.navigation

import android.content.Context
import android.location.Geocoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

object GeocodeHelper {
    /** Returns null if the address couldn't be resolved or the device has no geocoder. */
    suspend fun geocode(context: Context, address: String): LatLng? = withContext(Dispatchers.IO) {
        try {
            if (!Geocoder.isPresent()) return@withContext null
            val geocoder = Geocoder(context, Locale.getDefault())
            @Suppress("DEPRECATION")
            val results = geocoder.getFromLocationName(address, 1)
            val first = results?.firstOrNull() ?: return@withContext null
            LatLng(first.latitude, first.longitude)
        } catch (e: Exception) {
            null
        }
    }
}
