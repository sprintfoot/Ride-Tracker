package com.ridehead.app.navigation

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException

data class NavStep(
    val instruction: String,
    val distanceM: Double,
    val location: LatLng
)

data class NavRoute(
    val geometry: List<LatLng>,
    val steps: List<NavStep>,
    val totalDistanceM: Double,
    val totalDurationS: Double
)

sealed class RouteResult {
    data class Success(val route: NavRoute) : RouteResult()
    data class Error(val message: String) : RouteResult()
}

object OrsClient {
    private val client = OkHttpClient()

    /** profile: "cycling-regular", "foot-walking", or "driving-car" */
    suspend fun getRoute(apiKey: String, profile: String, start: LatLng, end: LatLng): RouteResult =
        withContext(Dispatchers.IO) {
            try {
                val bodyJson = JSONObject().apply {
                    put("coordinates", org.json.JSONArray().apply {
                        put(org.json.JSONArray().apply { put(start.lng); put(start.lat) })
                        put(org.json.JSONArray().apply { put(end.lng); put(end.lat) })
                    })
                    put("instructions", true)
                }
                val request = Request.Builder()
                    .url("https://api.openrouteservice.org/v2/directions/$profile/geojson")
                    .addHeader("Authorization", apiKey)
                    .addHeader("Content-Type", "application/json")
                    .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
                    .build()

                client.newCall(request).execute().use { response ->
                    val bodyStr = response.body?.string() ?: return@withContext RouteResult.Error("Empty response")
                    if (!response.isSuccessful) {
                        val msg = try { JSONObject(bodyStr).optJSONObject("error")?.optString("message") } catch (e: Exception) { null }
                        return@withContext RouteResult.Error(msg ?: "Route request failed (${response.code})")
                    }
                    RouteResult.Success(parseGeoJson(bodyStr))
                }
            } catch (e: IOException) {
                RouteResult.Error("Network error — check your connection and try again.")
            } catch (e: Exception) {
                RouteResult.Error("Couldn't parse the route response.")
            }
        }

    private fun parseGeoJson(json: String): NavRoute {
        val root = JSONObject(json)
        val feature = root.getJSONArray("features").getJSONObject(0)
        val coordsArr = feature.getJSONObject("geometry").getJSONArray("coordinates")
        val geometry = (0 until coordsArr.length()).map { i ->
            val pair = coordsArr.getJSONArray(i)
            LatLng(lat = pair.getDouble(1), lng = pair.getDouble(0))
        }

        val properties = feature.getJSONObject("properties")
        val segments = properties.getJSONArray("segments")
        val steps = mutableListOf<NavStep>()
        var totalDist = 0.0
        var totalDur = 0.0
        for (s in 0 until segments.length()) {
            val segment = segments.getJSONObject(s)
            totalDist += segment.optDouble("distance", 0.0)
            totalDur += segment.optDouble("duration", 0.0)
            val stepsArr = segment.getJSONArray("steps")
            for (i in 0 until stepsArr.length()) {
                val step = stepsArr.getJSONObject(i)
                val wayPoints = step.getJSONArray("way_points")
                val startIdx = wayPoints.getInt(0).coerceIn(0, geometry.size - 1)
                steps.add(
                    NavStep(
                        instruction = step.optString("instruction", "Continue"),
                        distanceM = step.optDouble("distance", 0.0),
                        location = geometry[startIdx]
                    )
                )
            }
        }
        return NavRoute(geometry, steps, totalDist, totalDur)
    }
}

data class ReverseGeocodeResult(val name: String, val layer: String)

object OrsGeocodeClient {
    private val client = OkHttpClient()

    /** Looks up what named place (neighborhood, park, trail, etc.) a coordinate falls
     *  within. Returns null if nothing named is found nearby, or on any error. */
    suspend fun reverseGeocode(apiKey: String, point: LatLng): ReverseGeocodeResult? =
        withContext(Dispatchers.IO) {
            try {
                val url = "https://api.openrouteservice.org/geocode/reverse" +
                    "?api_key=$apiKey&point.lon=${point.lng}&point.lat=${point.lat}&size=1"
                val request = Request.Builder().url(url).get().build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@withContext null
                    val bodyStr = response.body?.string() ?: return@withContext null
                    val root = JSONObject(bodyStr)
                    val features = root.optJSONArray("features") ?: return@withContext null
                    if (features.length() == 0) return@withContext null
                    val props = features.getJSONObject(0).getJSONObject("properties")
                    val name = props.optString("name", "")
                    val layer = props.optString("layer", "")
                    // Only interested in named natural/community features — not raw
                    // street addresses or house numbers, which would fire constantly.
                    val usefulLayers = setOf("neighbourhood", "locality", "borough", "county", "region", "venue", "street")
                    if (name.isBlank() || layer !in usefulLayers) null
                    else ReverseGeocodeResult(name, layer)
                }
            } catch (e: IOException) {
                null
            } catch (e: Exception) {
                null
            }
        }
}
