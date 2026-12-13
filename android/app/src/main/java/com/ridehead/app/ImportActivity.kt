package com.ridehead.app

import android.app.Activity
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import android.widget.Toast
import com.ridehead.app.data.AppDatabase
import com.ridehead.app.data.RideEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Receives finished indoor rides from the Wattbike Chase app.
 * Wattbike Chase opens  ridehead://import?d=<base64url JSON>  where the JSON is
 *   {"v":1,"rides":[{"id","name","date","distM","timeS","climbM","avgKmh","avgW","avgCad","avgHr","maxHr","kcal"}]}
 * Each ride is saved (or updated, if it was sent before) as a Biking ride with no GPS map,
 * then this invisible screen closes and you're back in Wattbike Chase.
 */
class ImportActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = intent?.data
        val rides = try { parse(uri) } catch (e: Exception) { emptyList() }
        if (rides.isEmpty()) {
            Toast.makeText(this, "Ridehead: nothing to import", Toast.LENGTH_SHORT).show()
            finish(); return
        }
        val appContext = applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            var saved = 0
            try {
                val dao = AppDatabase.get(appContext).rideDao()
                for (r in rides) { dao.upsertRide(r); saved++ }
            } catch (e: Exception) { }
            withContext(Dispatchers.Main) {
                val msg = when {
                    saved == 0 -> "Ridehead: couldn't save the Wattbike ride"
                    saved == 1 -> "🚴 Wattbike ride saved in Ridehead"
                    else -> "🚴 $saved Wattbike rides saved in Ridehead"
                }
                Toast.makeText(appContext, msg, Toast.LENGTH_LONG).show()
            }
        }
        finish()
    }

    private fun parse(uri: Uri?): List<RideEntity> {
        val d = uri?.getQueryParameter("d") ?: return emptyList()
        val json = String(Base64.decode(d, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING), Charsets.UTF_8)
        val arr = JSONObject(json).getJSONArray("rides")
        val out = ArrayList<RideEntity>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val id = o.optString("id")
            if (id.isBlank()) continue
            val avgKmh = o.optDouble("avgKmh", 0.0).let { if (it.isNaN()) 0.0 else it }
            fun optInt(k: String): Int? = if (o.has(k) && !o.isNull(k)) o.optInt(k).takeIf { it > 0 } else null
            out.add(
                RideEntity(
                    id = "wattbike-$id",
                    name = "Wattbike · " + o.optString("name", "Indoor ride"),
                    dateIso = o.optString("date"),
                    distanceM = o.optDouble("distM", 0.0),
                    durationS = o.optDouble("timeS", 0.0),
                    elevGainM = o.optDouble("climbM", 0.0),
                    avgSpeedKmh = avgKmh,
                    maxSpeedKmh = o.optDouble("maxKmh", avgKmh),
                    activityType = "Biking",
                    avgHeartRateBpm = optInt("avgHr"),
                    maxHeartRateBpm = optInt("maxHr"),
                    avgCadenceRpm = optInt("avgCad"),
                    avgPowerWatts = optInt("avgW"),
                    caloriesBurned = optInt("kcal")
                )
            )
        }
        return out
    }
}
