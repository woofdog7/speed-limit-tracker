package com.example.speedlimittracker

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import android.widget.Button
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.gms.location.*
import com.google.android.gms.tasks.CancellationTokenSource
import org.json.JSONObject
import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class MainActivity : AppCompatActivity() {

    private lateinit var fused: FusedLocationProviderClient
    private lateinit var tv: TextView
    private lateinit var signText: TextView
    private lateinit var btnStart: Button
    private lateinit var btnStop: Button

    private lateinit var locationRequest: LocationRequest
    private var running = false

    // ---- Tunables ----
    private val ACCURACY_MAX_M = 25.0
    private val QUERY_RADIUS_M = 120
    private val MIN_MOVE_TO_QUERY_M = 50.0
    private val MAX_DIST_OK_M = 35.0
    private val MAX_DIST_BAD_M = 50.0
    private val BAD_FIXES_NEEDED = 3
    private val MIN_QUERY_INTERVAL_MS = 12_000L
    private val MAX_FORCE_REFRESH_MS = 60_000L

    // ---- State ----
    private var lastQueryLat = Double.NaN
    private var lastQueryLon = Double.NaN
    private var lastQueryTime = 0L
    private var badFixCounter = 0

    private var lastFixLat: Double? = null
    private var lastFixLon: Double? = null

    private var currentWay: WayInfo? = null

    // Sticky last-known limit (raw string from tags, e.g. "30 mph")
    private var lastLimit: String? = null
    private var lastLimitTime: Long = 0L

    private fun showStickyLimit() {
        // Re-render whatever we last had (if any)
        if (lastLimit != null) {
            signText.text = limitDigits(lastLimit)
        } else {
            signText.text = "--"
        }
    }

    /** Update the sign:
     * - If new limit has digits -> show immediately and remember it.
     * - If new limit has no digits -> keep showing the previous one.
     */
    private fun updateStickyLimit(newLimit: String?) {
        val digits = limitDigits(newLimit)
        if (digits != "--") {
            signText.text = digits
            lastLimit = newLimit
            lastLimitTime = System.currentTimeMillis()
        } else {
            // No usable new limit -> keep the last good one on screen
            showStickyLimit()
        }
    }

    // Permission launcher
    private val launcher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val ok = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true
                || grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (ok) startUpdates() else {
            tv.text = "Permission denied."
            signText.text = "--"
        }
    }

    // Location callback: runs every ~2s
    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val loc = result.lastLocation ?: return
            val lat = loc.latitude
            val lon = loc.longitude
            val acc = loc.accuracy.toDouble()

            val base = "Lat: %.6f\nLon: %.6f\nAcc: %.1f m".format(lat, lon, acc)

            // 1) Accuracy gate
            if (acc > ACCURACY_MAX_M) {
                tv.text = "$base\nWaiting for better accuracy (< ${ACCURACY_MAX_M.toInt()} m)…"
                if (lastLimit == null) {
                    signText.text = "--"
                } else {
                    showStickyLimit()
                }
                return
            }

            // 2) Always show current cached road if we have one (no network)
            val way = currentWay
            if (way != null) {
                val d = polylineDistanceM(lat, lon, way.geom)
                val limit = bestLimitForWay(way, lastFixLat, lastFixLon, lat, lon)
                tv.text = "$base\n\nRoad: ${way.name ?: "(unnamed)"}\nType: ${way.highway ?: "unknown"}\nLimit: $limit\nDist→road: ${"%.1f".format(d)} m"
                updateStickyLimit(limit)

                // stickiness — only increment "bad" if clearly off the road
                when {
                    d <= MAX_DIST_OK_M -> badFixCounter = 0        // clearly on the road
                    d > MAX_DIST_BAD_M -> badFixCounter++          // clearly off
                    else -> {}                                     // in between: leave as-is
                }
            } else {
                tv.text = "$base\nNo cached road yet…"
                if (lastLimit == null) {
                    // Before we’ve ever seen a limit, show --
                    signText.text = "--"
                } else {
                    // After first limit, keep showing the last good one
                    showStickyLimit()
                }
            }

            // 3) Decide whether to (re)query Overpass
            val now = System.currentTimeMillis()
            val movedSinceQuery = if (lastQueryLat.isNaN() || lastQueryLon.isNaN()) Double.POSITIVE_INFINITY
            else haversineMeters(lat, lon, lastQueryLat, lastQueryLon)
            val forceTimer = (now - lastQueryTime) > MAX_FORCE_REFRESH_MS
            val needRequeryByDistance = badFixCounter >= BAD_FIXES_NEEDED
            val passedInterval = (now - lastQueryTime) > MIN_QUERY_INTERVAL_MS
            val movedEnough = movedSinceQuery > MIN_MOVE_TO_QUERY_M

            val shouldQuery = when {
                currentWay == null -> true
                forceTimer && passedInterval -> true
                needRequeryByDistance && passedInterval && movedEnough -> true
                else -> false
            }

            if (shouldQuery) {
                // UI hint while fetching
                tv.text = "$base\nFetching road info…"
                if (lastLimit == null) {
                    signText.text = "--"
                } else {
                    showStickyLimit()
                }

                // do network off the UI thread
                Thread {
                    val newWay = queryNearestWay(lat, lon, QUERY_RADIUS_M)
                    runOnUiThread {
                        if (newWay != null) {
                            currentWay = newWay
                            lastQueryLat = lat
                            lastQueryLon = lon
                            lastQueryTime = now
                            badFixCounter = 0

                            val limit = bestLimitForWay(newWay, lastFixLat, lastFixLon, lat, lon)
                            tv.text = "$base\n\nRoad: ${newWay.name ?: "(unnamed)"}\nType: ${newWay.highway ?: "unknown"}\nLimit: $limit\n(Updated from Overpass)"
                            signText.text = limitDigits(limit)
                        } else {
                            // Keep current display; add a non-intrusive footer
                            tv.text = tv.text.toString() + "\n(no new data)"
                            // Do NOT change currentWay / lastQuery* on failure; keep sign as-is
                            showStickyLimit()
                        }
                    }
                }.start()
            }

            // Update travel bearing state
            lastFixLat = lat
            lastFixLon = lon
        }
    }

    // ---- Lifecycle ----

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        signText = findViewById(R.id.tvLimit)
        tv = findViewById(R.id.tvStatus)
        btnStart = findViewById(R.id.btnStart)
        btnStop = findViewById(R.id.btnStop)

        fused = LocationServices.getFusedLocationProviderClient(this)

        locationRequest = LocationRequest.Builder(
            Priority.PRIORITY_HIGH_ACCURACY,
            2000L // ask every ~2s
        ).setMinUpdateIntervalMillis(1000L)
            .setWaitForAccurateLocation(false)
            .build()

        btnStart.setOnClickListener { ensurePermissionAndStart() }
        btnStop.setOnClickListener { stopUpdates() }

        ensurePermissionAndStart()
    }

    private fun ensurePermissionAndStart() {
        val fineOk = ContextCompat.checkSelfPermission(
            this, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarseOk = ContextCompat.checkSelfPermission(
            this, Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (fineOk || coarseOk) startUpdates()
        else launcher.launch(arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ))
    }

    private fun startUpdates() {
        if (running) return
        running = true
        tv.text = "Starting location updates…"
        signText.text = "--"
        fused.requestLocationUpdates(locationRequest, locationCallback, mainLooper)

        // instant first fix (doesn't replace stream)
        fused.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, CancellationTokenSource().token)
            .addOnSuccessListener { loc ->
                if (loc != null) {
                    tv.text = "Lat: %.6f\nLon: %.6f\nAcc: %.1f m\n(Initial fix)".format(
                        loc.latitude, loc.longitude, loc.accuracy
                    )
                    signText.text = "--"
                }
            }
    }

    private fun stopUpdates() {
        if (!running) return
        running = false
        fused.removeLocationUpdates(locationCallback)
        tv.text = "Stopped."
        signText.text = "--"
    }

    // ---- Overpass & geometry helpers ----

    data class WayInfo(
        val id: Long,
        val name: String?,
        val highway: String?,
        val maxspeed: String?,
        val maxspeedFwd: String?,
        val maxspeedBack: String?,
        val isRoundabout: Boolean,
        val geom: List<Pair<Double, Double>> // (lat, lon)
    )

    private fun limitDigits(limit: String?): String =
        Regex("""\d{1,3}""").find(limit ?: "")?.value ?: "--"

    private fun queryNearestWay(lat: Double, lon: Double, radiusM: Int): WayInfo? {
        return try {
            val q = """
            [out:json][timeout:20];
            way(around:$radiusM,$lat,$lon)
              ["highway"~"^(motorway|trunk|primary|secondary|tertiary|unclassified|residential|living_street|service|motorway_link|trunk_link|primary_link|secondary_link|tertiary_link)$"]
              ["access"!~"^(no|private)$"]
              ["motor_vehicle"!~"^(no)$"]
              ["motorcar"!~"^(no)$"];
            out tags geom;
            """.trimIndent()
            val data = "data=" + URLEncoder.encode(q, "UTF-8")
            val url = URL("https://overpass.kumi.systems/api/interpreter")
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.connectTimeout = 20000
            conn.readTimeout = 20000
            conn.doOutput = true
            conn.outputStream.use { it.write(data.toByteArray()) }

            val response = conn.inputStream.bufferedReader().use(BufferedReader::readText)
            val json = JSONObject(response)
            val elements = json.optJSONArray("elements") ?: return null
            if (elements.length() == 0) return null

            // Build candidates with distances
            var best: Pair<WayInfo, Double>? = null
            for (i in 0 until elements.length()) {
                val el = elements.getJSONObject(i)
                val tags = el.optJSONObject("tags") ?: JSONObject()

                // ---- filter to drivable roads ----
                val hwy = tags.optString("highway", "")
                val drivable = setOf(
                    "motorway","trunk","primary","secondary","tertiary",
                    "unclassified","residential","living_street","service",
                    "motorway_link","trunk_link","primary_link","secondary_link","tertiary_link"
                )
                val access = tags.optString("access", "")
                val motorVehicle = tags.optString("motor_vehicle", "")
                val motorcar = tags.optString("motorcar", "")
                val serviceType = tags.optString("service", "")

                if (hwy !in drivable) continue
                if (access == "no" || access == "private") continue
                if (motorVehicle == "no" || motorcar == "no") continue
                if (hwy == "service" && serviceType in setOf("parking_aisle", "driveway")) continue

                // ---- geometry (define 'geom' BEFORE using it) ----
                val geomArr = el.optJSONArray("geometry") ?: continue
                val geom = buildList {
                    for (j in 0 until geomArr.length()) {
                        val pt = geomArr.getJSONObject(j)
                        add(pt.getDouble("lat") to pt.getDouble("lon"))
                    }
                }

                // ---- candidate ----
                val w = WayInfo(
                    id = el.optLong("id"),
                    name = tags.optString("name", null),
                    highway = if (hwy.isEmpty()) null else hwy,
                    maxspeed = tags.optString("maxspeed", null),
                    maxspeedFwd = tags.optString("maxspeed:forward", null),
                    maxspeedBack = tags.optString("maxspeed:backward", null),
                    isRoundabout = tags.optString("junction", "") == "roundabout",
                    geom = geom
                )

                val d = polylineDistanceM(lat, lon, geom) * if (w.isRoundabout) 0.7 else 1.0
                if (best == null || d < best!!.second) best = w to d
            }
            best?.first
        } catch (e: Exception) {
            Log.e("MainActivity", "Overpass error", e)
            null
        }
    }

    private fun bestLimitForWay(
        way: WayInfo,
        prevLat: Double?, prevLon: Double?,
        lat: Double, lon: Double
    ): String {
        val base = way.maxspeed
        val fwd = way.maxspeedFwd
        val back = way.maxspeedBack
        if (fwd.isNullOrEmpty() && back.isNullOrEmpty()) return base ?: "—"
        val seg = nearestSegment(lat, lon, way.geom)
        val wayHead = bearingDeg(seg.aLat, seg.aLon, seg.bLat, seg.bLon)
        val travel = if (prevLat != null && prevLon != null)
            bearingDeg(prevLat, prevLon, lat, lon) else null
        return if (travel == null) {
            fwd ?: base ?: back ?: "—"
        } else {
            val diff = angularDiff(travel, wayHead)
            if (diff <= 90.0) fwd ?: base ?: back ?: "—"
            else back ?: base ?: fwd ?: "—"
        }
    }

    private data class Segment(val aLat: Double, val aLon: Double, val bLat: Double, val bLon: Double)

    private fun nearestSegment(plat: Double, plon: Double, geom: List<Pair<Double,Double>>): Segment {
        var best: Segment? = null
        var bestD = Double.POSITIVE_INFINITY
        for (i in 0 until geom.size - 1) {
            val a = geom[i]; val b = geom[i+1]
            val d = pointToSegmentDistanceM(plat, plon, a.first, a.second, b.first, b.second)
            if (d < bestD) { bestD = d; best = Segment(a.first, a.second, b.first, b.second) }
        }
        return best ?: Segment(geom.first().first, geom.first().second, geom.last().first, geom.last().second)
    }

    // Distances / bearings

    private fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val R = 6371000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
                sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return R * c
    }

    private fun pointToSegmentDistanceM(
        pLat: Double, pLon: Double,
        aLat: Double, aLon: Double,
        bLat: Double, bLon: Double
    ): Double {
        // planar approx for projection (small spans), then haversine to return meters
        val ax = aLon; val ay = aLat
        val bx = bLon; val by = bLat
        val px = pLon; val py = pLat
        val abx = bx - ax; val aby = by - ay
        val apx = px - ax; val apy = py - ay
        val ab2 = abx*abx + aby*aby
        val t = if (ab2 == 0.0) 0.0 else ((apx*abx + apy*aby) / ab2).coerceIn(0.0, 1.0)
        val cx = ax + t * abx
        val cy = ay + t * aby
        return haversineMeters(py, px, cy, cx)
    }

    private fun polylineDistanceM(lat: Double, lon: Double, geom: List<Pair<Double,Double>>): Double {
        var best = Double.POSITIVE_INFINITY
        for (i in 0 until geom.size - 1) {
            val a = geom[i]; val b = geom[i+1]
            val d = pointToSegmentDistanceM(lat, lon, a.first, a.second, b.first, b.second)
            if (d < best) best = d
        }
        return best
    }

    private fun bearingDeg(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val φ1 = Math.toRadians(lat1); val φ2 = Math.toRadians(lat2)
        val Δλ = Math.toRadians(lon2 - lon1)
        val y = sin(Δλ) * cos(φ2)
        val x = cos(φ1)*sin(φ2) - sin(φ1)*cos(φ2)*cos(Δλ)
        var θ = Math.toDegrees(atan2(y, x))
        if (θ < 0) θ += 360.0
        return θ
    }

    private fun angularDiff(a: Double, b: Double): Double {
        var d = abs(a - b) % 360.0
        return if (d > 180) 360 - d else d
    }

    override fun onPause() {
        super.onPause()
        stopUpdates()
    }
}