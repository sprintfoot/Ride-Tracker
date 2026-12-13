package com.ridehead.app.navigation

import com.ridehead.app.data.haversine

data class LatLng(val lat: Double, val lng: Double)

/** Roughly how far [point] is from the nearest segment of [path], in meters.
 *  Good enough for off-route detection over short segments — treats each
 *  segment as flat, which is fine at road-scale distances. */
fun distanceToPath(point: LatLng, path: List<LatLng>): Double {
    if (path.isEmpty()) return Double.MAX_VALUE
    if (path.size == 1) return haversine(point.lat, point.lng, path[0].lat, path[0].lng)

    var min = Double.MAX_VALUE
    for (i in 0 until path.size - 1) {
        val d = distanceToSegment(point, path[i], path[i + 1])
        if (d < min) min = d
    }
    return min
}

private fun distanceToSegment(p: LatLng, a: LatLng, b: LatLng): Double {
    // Project onto a local flat approximation (fine at the scale of a single road segment).
    val latMid = Math.toRadians((a.lat + b.lat) / 2)
    val mPerDegLat = 111320.0
    val mPerDegLng = 111320.0 * Math.cos(latMid)

    val ax = 0.0; val ay = 0.0
    val bx = (b.lng - a.lng) * mPerDegLng; val by = (b.lat - a.lat) * mPerDegLat
    val px = (p.lng - a.lng) * mPerDegLng; val py = (p.lat - a.lat) * mPerDegLat

    val abLenSq = bx * bx + by * by
    val t = if (abLenSq == 0.0) 0.0 else (((px * bx) + (py * by)) / abLenSq).coerceIn(0.0, 1.0)
    val closestX = ax + t * bx
    val closestY = ay + t * by
    val dx = px - closestX
    val dy = py - closestY
    return Math.sqrt(dx * dx + dy * dy)
}
