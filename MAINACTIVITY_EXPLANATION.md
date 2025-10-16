# MainActivity.kt - Line by Line Explanation

This document provides a comprehensive, section-by-section explanation of the MainActivity.kt file in the SpeedLimitTracker Android application.

---

## Section 1: Package Declaration and Imports (Lines 1-23)

### Line 1: Package Declaration
```kotlin
package com.example.speedlimittracker
```
- Defines the package namespace for this Kotlin file
- Standard Android package naming convention (reverse domain notation)

### Lines 3-23: Import Statements

#### Android Framework Imports (Lines 3-11)
```kotlin
import android.Manifest
```
- Line 3: Imports Android's permission constants (e.g., ACCESS_FINE_LOCATION)

```kotlin
import android.content.pm.PackageManager
```
- Line 4: Imports PackageManager for checking if permissions are granted

```kotlin
import android.os.Bundle
```
- Line 5: Imports Bundle for passing data between activities and saving state

```kotlin
import android.util.Log
```
- Line 6: Imports Android's logging utility for debugging output

```kotlin
import android.widget.Button
import android.widget.TextView
```
- Lines 7-8: Import UI widget classes for buttons and text display

```kotlin
import androidx.activity.result.contract.ActivityResultContracts
```
- Line 9: Imports modern Android permission request API (replaces deprecated onRequestPermissionsResult)

```kotlin
import androidx.appcompat.app.AppCompatActivity
```
- Line 10: Imports the base class for activities with ActionBar support

```kotlin
import androidx.core.content.ContextCompat
```
- Line 11: Imports helper for checking permissions with backward compatibility

#### Google Location Services Imports (Lines 12-13)
```kotlin
import com.google.android.gms.location.*
```
- Line 12: Imports Google Play Services location API classes (FusedLocationProviderClient, LocationRequest, LocationCallback, etc.)

```kotlin
import com.google.android.gms.tasks.CancellationTokenSource
```
- Line 13: Imports token for canceling asynchronous location requests

#### JSON and Networking Imports (Lines 14-18)
```kotlin
import org.json.JSONObject
```
- Line 14: Imports JSON parsing library for handling Overpass API responses

```kotlin
import java.io.BufferedReader
```
- Line 15: Imports reader for efficiently reading HTTP response streams

```kotlin
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
```
- Lines 16-18: Import networking classes for making HTTP POST requests to Overpass API

#### Math Utility Imports (Lines 19-23)
```kotlin
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
```
- Lines 19-23: Import mathematical functions used for geographic calculations (haversine formula, bearing calculations, etc.)

---

## Section 2: Class Declaration and Member Variables (Lines 25-59)

### Line 25: Class Declaration
```kotlin
class MainActivity : AppCompatActivity() {
```
- Declares MainActivity class that extends AppCompatActivity
- AppCompatActivity provides compatibility features and ActionBar support

### Lines 27-31: UI Component Variables
```kotlin
private lateinit var fused: FusedLocationProviderClient
```
- Line 27: Late-initialized variable for Google's fused location provider
- FusedLocationProviderClient intelligently combines GPS, WiFi, and cell tower data for optimal location accuracy

```kotlin
private lateinit var tv: TextView
```
- Line 28: TextView for displaying status information (lat/lon/accuracy/road info)

```kotlin
private lateinit var signText: TextView
```
- Line 29: TextView for displaying the speed limit number (styled as a road sign)

```kotlin
private lateinit var btnStart: Button
private lateinit var btnStop: Button
```
- Lines 30-31: Buttons for manually starting/stopping location updates

### Lines 33-34: Location Configuration Variables
```kotlin
private lateinit var locationRequest: LocationRequest
```
- Line 33: Configuration object specifying how often and how accurately to request location updates

```kotlin
private var running = false
```
- Line 34: Boolean flag tracking whether location updates are currently active

---

## Section 3: Configuration Constants - Tunables (Lines 36-44)

These constants control the app's behavior and can be adjusted to balance accuracy, battery usage, and network requests.

```kotlin
private val ACCURACY_MAX_M = 25.0
```
- Line 37: Maximum GPS accuracy (in meters) required before processing location data
- Rejects inaccurate GPS fixes to prevent false road matches

```kotlin
private val QUERY_RADIUS_M = 120
```
- Line 38: Search radius (in meters) when querying Overpass API for nearby roads
- Larger radius = more roads found but slower queries

```kotlin
private val MIN_MOVE_TO_QUERY_M = 50.0
```
- Line 39: Minimum distance (in meters) user must move before triggering a new Overpass query
- Prevents excessive API calls when stationary

```kotlin
private val MAX_DIST_OK_M = 35.0
```
- Line 40: Maximum distance (in meters) from road to consider GPS fix "on the road"
- Within this distance, reset the bad fix counter

```kotlin
private val MAX_DIST_BAD_M = 50.0
```
- Line 41: Minimum distance (in meters) from road to consider GPS fix "off the road"
- Beyond this distance, increment the bad fix counter

```kotlin
private val BAD_FIXES_NEEDED = 3
```
- Line 42: Number of consecutive "bad" (off-road) GPS fixes before triggering a new road query
- Prevents premature re-queries from occasional GPS drift

```kotlin
private val MIN_QUERY_INTERVAL_MS = 12_000L
```
- Line 43: Minimum time (in milliseconds) between Overpass API queries
- Rate-limits API calls to avoid server overload (12 seconds = 12000ms)

```kotlin
private val MAX_FORCE_REFRESH_MS = 60_000L
```
- Line 44: Maximum time (in milliseconds) before forcing a new road query regardless of distance
- Ensures fresh data even when stationary (60 seconds = 60000ms)

---

## Section 4: State Management Variables (Lines 46-59)

### Lines 47-49: Last Query State
```kotlin
private var lastQueryLat = Double.NaN
private var lastQueryLon = Double.NaN
```
- Lines 47-48: Stores the GPS coordinates where the last Overpass query was performed
- Initialized to NaN (Not a Number) to indicate "never queried"
- Used to calculate how far the user has moved since the last query

```kotlin
private var lastQueryTime = 0L
```
- Line 49: Timestamp (in milliseconds) of the last Overpass query
- Used to enforce minimum query intervals

### Line 50: Bad Fix Counter
```kotlin
private var badFixCounter = 0
```
- Line 50: Counts consecutive GPS fixes that are far from the cached road
- Triggers a new road query when threshold (BAD_FIXES_NEEDED) is reached

### Lines 52-53: Previous Location State
```kotlin
private var lastFixLat: Double? = null
private var lastFixLon: Double? = null
```
- Lines 52-53: Stores the previous GPS fix coordinates (nullable)
- Used to calculate travel bearing (direction of movement)
- Null until first GPS fix received

### Line 55: Current Road Cache
```kotlin
private var currentWay: WayInfo? = null
```
- Line 55: Caches the most recently fetched road information from Overpass API
- WayInfo contains road name, type, speed limits, and geometry
- Null until first successful road query

### Lines 57-59: Sticky Speed Limit State
```kotlin
private var lastLimit: String? = null
```
- Line 58: Stores the last valid speed limit string (e.g., "30 mph", "50")
- Kept in memory to display when temporarily between roads or GPS is uncertain

```kotlin
private var lastLimitTime: Long = 0L
```
- Line 59: Timestamp when lastLimit was set
- Could be used for expiring old limits (not currently implemented)

---

## Section 5: Sticky Limit Display Methods (Lines 61-84)

### Method: showStickyLimit() (Lines 61-68)
```kotlin
private fun showStickyLimit() {
```
- Line 61: Private helper method to re-display the last known speed limit

```kotlin
    if (lastLimit != null) {
        signText.text = limitDigits(lastLimit)
    } else {
        signText.text = "--"
    }
}
```
- Lines 63-67: If a previous limit exists, extract and display its digits; otherwise show "--"
- `limitDigits()` extracts numeric value from strings like "30 mph" → "30"

### Method: updateStickyLimit() (Lines 70-84)
```kotlin
private fun updateStickyLimit(newLimit: String?) {
```
- Line 74: Updates the displayed speed limit with sticky behavior
- "Sticky" means old valid limits persist when new limit is unavailable

```kotlin
    val digits = limitDigits(newLimit)
```
- Line 75: Extract numeric digits from the new limit string

```kotlin
    if (digits != "--") {
```
- Line 76: Check if new limit has actual digits (is valid)

```kotlin
        signText.text = digits
        lastLimit = newLimit
        lastLimitTime = System.currentTimeMillis()
```
- Lines 77-79: If new limit is valid:
  - Display the digits immediately
  - Cache the raw limit string for future use
  - Record the current timestamp

```kotlin
    } else {
        showStickyLimit()
    }
```
- Lines 80-82: If new limit has no digits, keep showing the previous cached limit
- This prevents the sign from going blank when driving through unsigned intersections or roundabouts

---

## Section 6: Permission Handling (Lines 86-96)

### Permission Request Launcher (Lines 87-96)
```kotlin
private val launcher = registerForActivityResult(
    ActivityResultContracts.RequestMultiplePermissions()
) { grants ->
```
- Lines 87-89: Registers a modern Android permission request callback
- `ActivityResultContracts.RequestMultiplePermissions()` is the new API (replaces deprecated onRequestPermissionsResult)
- Lambda receives a Map of permission names to boolean grant results

```kotlin
    val ok = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true
            || grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
```
- Lines 90-91: Check if user granted either fine OR coarse location permission
- Fine location (GPS) is preferred but coarse (WiFi/cell) is acceptable

```kotlin
    if (ok) startUpdates() else {
        tv.text = "Permission denied."
        signText.text = "--"
    }
```
- Lines 92-95: If permission granted, start location updates; otherwise display error message

---

## Section 7: Location Callback - Core Logic (Lines 98-197)

### Location Callback Declaration (Lines 99-100)
```kotlin
private val locationCallback = object : LocationCallback() {
    override fun onLocationResult(result: LocationResult) {
```
- Lines 99-100: Anonymous object overriding LocationCallback
- Called automatically every ~2 seconds when location updates are active
- This is the heart of the app - processes each GPS fix

### Lines 101-106: Extract Location Data
```kotlin
        val loc = result.lastLocation ?: return
        val lat = loc.latitude
        val lon = loc.longitude
        val acc = loc.accuracy.toDouble()
        
        val base = "Lat: %.6f\nLon: %.6f\nAcc: %.1f m".format(lat, lon, acc)
```
- Line 101: Get the most recent location, exit early if null
- Lines 102-104: Extract latitude, longitude, and accuracy (in meters)
- Line 106: Format base status string showing current coordinates and accuracy

### Sub-section 7.1: Accuracy Gate (Lines 108-117)
```kotlin
        if (acc > ACCURACY_MAX_M) {
```
- Line 109: Reject GPS fixes with poor accuracy (> 25 meters)

```kotlin
            tv.text = "$base\nWaiting for better accuracy (< ${ACCURACY_MAX_M.toInt()} m)…"
```
- Line 110: Display waiting message with current accuracy

```kotlin
            if (lastLimit == null) {
                signText.text = "--"
            } else {
                showStickyLimit()
            }
            return
```
- Lines 111-116: If no speed limit has ever been found, show "--"; otherwise show last known limit
- Exit early - don't process inaccurate GPS data

### Sub-section 7.2: Display Cached Road (Lines 119-142)
```kotlin
        val way = currentWay
        if (way != null) {
```
- Lines 120-121: If we have a cached road from previous query

```kotlin
            val d = polylineDistanceM(lat, lon, way.geom)
```
- Line 122: Calculate distance from current GPS position to the cached road's geometry

```kotlin
            val limit = bestLimitForWay(way, lastFixLat, lastFixLon, lat, lon)
```
- Line 123: Determine appropriate speed limit considering travel direction
- Uses previous position to calculate bearing for directional speed limits (forward/backward)

```kotlin
            tv.text = "$base\n\nRoad: ${way.name ?: "(unnamed)"}\nType: ${way.highway ?: "unknown"}\nLimit: $limit\nDist→road: ${"%.1f".format(d)} m"
```
- Line 124: Display comprehensive road info: name, type (residential, primary, etc.), limit, and distance

```kotlin
            updateStickyLimit(limit)
```
- Line 125: Update the speed limit sign with sticky behavior

```kotlin
            when {
                d <= MAX_DIST_OK_M -> badFixCounter = 0        // clearly on the road
                d > MAX_DIST_BAD_M -> badFixCounter++          // clearly off
                else -> {}                                     // in between: leave as-is
            }
```
- Lines 128-132: Adjust bad fix counter based on distance from road:
  - ≤35m: Reset counter (confidently on the road)
  - >50m: Increment counter (likely off the road)
  - 35m-50m: Uncertain zone, don't change counter

```kotlin
        } else {
            tv.text = "$base\nNo cached road yet…"
            if (lastLimit == null) {
                signText.text = "--"
            } else {
                showStickyLimit()
            }
        }
```
- Lines 133-142: If no road cached yet, show waiting message and either "--" or last known limit

### Sub-section 7.3: Decide Whether to Query Overpass (Lines 144-158)
```kotlin
        val now = System.currentTimeMillis()
```
- Line 145: Get current timestamp for interval calculations

```kotlin
        val movedSinceQuery = if (lastQueryLat.isNaN() || lastQueryLon.isNaN()) Double.POSITIVE_INFINITY
        else haversineMeters(lat, lon, lastQueryLat, lastQueryLon)
```
- Lines 146-147: Calculate distance moved since last query
- If never queried (NaN), set to infinity to force first query

```kotlin
        val forceTimer = (now - lastQueryTime) > MAX_FORCE_REFRESH_MS
```
- Line 148: Check if 60 seconds elapsed since last query (force refresh timer)

```kotlin
        val needRequeryByDistance = badFixCounter >= BAD_FIXES_NEEDED
```
- Line 149: Check if accumulated enough bad fixes (≥3) indicating we're off the cached road

```kotlin
        val passedInterval = (now - lastQueryTime) > MIN_QUERY_INTERVAL_MS
```
- Line 150: Check if minimum 12 seconds elapsed (rate limiting)

```kotlin
        val movedEnough = movedSinceQuery > MIN_MOVE_TO_QUERY_M
```
- Line 151: Check if moved more than 50 meters since last query

```kotlin
        val shouldQuery = when {
            currentWay == null -> true
            forceTimer && passedInterval -> true
            needRequeryByDistance && passedInterval && movedEnough -> true
            else -> false
        }
```
- Lines 153-158: Decision logic for when to query Overpass API:
  1. Always query if no road cached yet
  2. Query if force timer expired AND passed minimum interval
  3. Query if accumulated bad fixes AND passed interval AND moved enough
  4. Otherwise don't query (use cached data)

### Sub-section 7.4: Execute Overpass Query (Lines 160-191)
```kotlin
        if (shouldQuery) {
```
- Line 160: If decision logic says to query...

```kotlin
            tv.text = "$base\nFetching road info…"
            if (lastLimit == null) {
                signText.text = "--"
            } else {
                showStickyLimit()
            }
```
- Lines 162-167: Show "Fetching..." message while maintaining speed limit display

```kotlin
            Thread {
```
- Line 170: Start background thread for network operation (Android prohibits network on main UI thread)

```kotlin
                val newWay = queryNearestWay(lat, lon, QUERY_RADIUS_M)
```
- Line 171: Call Overpass API to find nearest drivable road within 120m radius

```kotlin
                runOnUiThread {
```
- Line 172: Switch back to main UI thread to update UI components

```kotlin
                    if (newWay != null) {
```
- Line 173: If query succeeded and found a road...

```kotlin
                        currentWay = newWay
                        lastQueryLat = lat
                        lastQueryLon = lon
                        lastQueryTime = now
                        badFixCounter = 0
```
- Lines 174-178: Cache the new road data and reset query state variables

```kotlin
                        val limit = bestLimitForWay(newWay, lastFixLat, lastFixLon, lat, lon)
```
- Line 180: Calculate appropriate speed limit for the new road

```kotlin
                        tv.text = "$base\n\nRoad: ${newWay.name ?: "(unnamed)"}\nType: ${newWay.highway ?: "unknown"}\nLimit: $limit\n(Updated from Overpass)"
                        signText.text = limitDigits(limit)
```
- Lines 181-182: Display new road info and update speed limit sign

```kotlin
                    } else {
                        tv.text = tv.text.toString() + "\n(no new data)"
                        showStickyLimit()
                    }
```
- Lines 183-188: If query failed, append "(no new data)" and keep existing cached data
- Don't update currentWay, lastQuery*, or sign on failure

```kotlin
                }
            }.start()
        }
```
- Lines 189-191: End of runOnUiThread, Thread lambda, and start the thread

### Lines 193-196: Update Travel Bearing State
```kotlin
        lastFixLat = lat
        lastFixLon = lon
    }
}
```
- Lines 194-195: Save current position for next iteration's bearing calculation
- Used to determine travel direction for directional speed limits

---

## Section 8: Lifecycle Methods (Lines 199-223)

### Method: onCreate() (Lines 201-223)
```kotlin
override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
```
- Lines 201-202: Override Activity lifecycle method called when activity is first created
- Call super first (Android requirement)

```kotlin
    setContentView(R.layout.activity_main)
```
- Line 203: Inflate and set the UI layout from XML resource

```kotlin
    signText = findViewById(R.id.tvLimit)
    tv = findViewById(R.id.tvStatus)
    btnStart = findViewById(R.id.btnStart)
    btnStop = findViewById(R.id.btnStop)
```
- Lines 205-208: Connect Kotlin variables to XML layout elements by their IDs

```kotlin
    fused = LocationServices.getFusedLocationProviderClient(this)
```
- Line 210: Initialize Google Play Services location client

```kotlin
    locationRequest = LocationRequest.Builder(
        Priority.PRIORITY_HIGH_ACCURACY,
        2000L // ask every ~2s
    ).setMinUpdateIntervalMillis(1000L)
        .setWaitForAccurateLocation(false)
        .build()
```
- Lines 212-217: Configure location update parameters:
  - High accuracy mode (uses GPS)
  - Request interval: 2 seconds
  - Minimum interval: 1 second (fastest updates will process)
  - Don't wait for accurate location (process immediately)

```kotlin
    btnStart.setOnClickListener { ensurePermissionAndStart() }
    btnStop.setOnClickListener { stopUpdates() }
```
- Lines 219-220: Attach click handlers to start/stop buttons

```kotlin
    ensurePermissionAndStart()
}
```
- Lines 222-223: Automatically start location updates on app launch (will prompt for permission if needed)

---

## Section 9: Permission and Location Update Methods (Lines 225-265)

### Method: ensurePermissionAndStart() (Lines 225-238)
```kotlin
private fun ensurePermissionAndStart() {
```
- Line 225: Check permissions and start location updates

```kotlin
    val fineOk = ContextCompat.checkSelfPermission(
        this, Manifest.permission.ACCESS_FINE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED
```
- Lines 226-228: Check if ACCESS_FINE_LOCATION permission is granted

```kotlin
    val coarseOk = ContextCompat.checkSelfPermission(
        this, Manifest.permission.ACCESS_COARSE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED
```
- Lines 229-231: Check if ACCESS_COARSE_LOCATION permission is granted

```kotlin
    if (fineOk || coarseOk) startUpdates()
```
- Line 233: If either permission granted, proceed to start updates

```kotlin
    else launcher.launch(arrayOf(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION
    ))
```
- Lines 234-237: Otherwise, request both permissions using the launcher registered earlier

### Method: startUpdates() (Lines 240-257)
```kotlin
private fun startUpdates() {
    if (running) return
    running = true
```
- Lines 240-242: Guard against duplicate starts; set running flag

```kotlin
    tv.text = "Starting location updates…"
    signText.text = "--"
```
- Lines 243-244: Reset UI to initial state

```kotlin
    fused.requestLocationUpdates(locationRequest, locationCallback, mainLooper)
```
- Line 245: Start continuous location updates using:
  - locationRequest configuration (high accuracy, 2 sec interval)
  - locationCallback to process each update
  - mainLooper to receive callbacks on main UI thread

```kotlin
    fused.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, CancellationTokenSource().token)
        .addOnSuccessListener { loc ->
            if (loc != null) {
                tv.text = "Lat: %.6f\nLon: %.6f\nAcc: %.1f m\n(Initial fix)".format(
                    loc.latitude, loc.longitude, loc.accuracy
                )
                signText.text = "--"
            }
        }
```
- Lines 248-256: Request one-time immediate location fix for instant feedback
- Shows "(Initial fix)" message while continuous updates are starting
- Runs in parallel with continuous updates (doesn't replace them)

### Method: stopUpdates() (Lines 259-265)
```kotlin
private fun stopUpdates() {
    if (!running) return
    running = false
```
- Lines 259-261: Guard against stopping when not running; clear flag

```kotlin
    fused.removeLocationUpdates(locationCallback)
```
- Line 262: Unregister the location callback to stop receiving updates

```kotlin
    tv.text = "Stopped."
    signText.text = "--"
}
```
- Lines 263-264: Update UI to show stopped state

---

## Section 10: Data Model and Overpass Query Logic (Lines 267-360)

### Data Class: WayInfo (Lines 269-278)
```kotlin
data class WayInfo(
```
- Line 269: Kotlin data class for storing road information from OpenStreetMap

```kotlin
    val id: Long,
```
- Line 270: OpenStreetMap way ID (unique identifier)

```kotlin
    val name: String?,
```
- Line 271: Road name (nullable - unnamed roads exist)

```kotlin
    val highway: String?,
```
- Line 272: Road type tag (motorway, residential, primary, etc.)

```kotlin
    val maxspeed: String?,
```
- Line 273: Default speed limit tag (e.g., "30 mph", "50")

```kotlin
    val maxspeedFwd: String?,
    val maxspeedBack: String?,
```
- Lines 274-275: Directional speed limits (for roads with different limits each way)

```kotlin
    val isRoundabout: Boolean,
```
- Line 276: Whether the road is a roundabout (affects distance calculation weighting)

```kotlin
    val geom: List<Pair<Double, Double>> // (lat, lon)
)
```
- Line 277: Road geometry as list of coordinate pairs (lat, lon)
- Used to calculate distance from GPS position to road

### Method: limitDigits() (Lines 280-281)
```kotlin
private fun limitDigits(limit: String?): String =
    Regex("""\d{1,3}""").find(limit ?: "")?.value ?: "--"
```
- Lines 280-281: Extract 1-3 digit number from speed limit string
- Regex matches patterns like "30" in "30 mph" or "50" in "50 km/h"
- Returns "--" if no digits found

### Method: queryNearestWay() (Lines 283-360)
```kotlin
private fun queryNearestWay(lat: Double, lon: Double, radiusM: Int): WayInfo? {
```
- Line 283: Query Overpass API for nearest drivable road within radiusM meters

```kotlin
    return try {
```
- Line 284: Wrap in try-catch to handle network/parsing errors gracefully

### Sub-section 10.1: Build Overpass Query (Lines 285-293)
```kotlin
        val q = """
        [out:json][timeout:20];
```
- Line 286: Overpass API query format specifier (JSON output, 20 sec timeout)

```kotlin
        way(around:$radiusM,$lat,$lon)
```
- Line 287: Search for ways (roads) within radiusM meters of (lat, lon)

```kotlin
          ["highway"~"^(motorway|trunk|primary|secondary|tertiary|unclassified|residential|living_street|service|motorway_link|trunk_link|primary_link|secondary_link|tertiary_link)$"]
```
- Line 288: Filter to specific highway types (drivable roads only, excludes footpaths/cycleways)

```kotlin
          ["access"!~"^(no|private)$"]
```
- Line 289: Exclude roads with access=no or access=private

```kotlin
          ["motor_vehicle"!~"^(no)$"]
          ["motorcar"!~"^(no)$"];
```
- Lines 290-291: Exclude roads where motor vehicles or cars are prohibited

```kotlin
        out tags geom;
        """.trimIndent()
```
- Line 292: Request tags (name, maxspeed, etc.) and geometry (coordinates)

### Sub-section 10.2: Execute HTTP Request (Lines 294-303)
```kotlin
        val data = "data=" + URLEncoder.encode(q, "UTF-8")
```
- Line 294: URL-encode the query for POST request

```kotlin
        val url = URL("https://overpass.kumi.systems/api/interpreter")
```
- Line 295: Overpass API endpoint (using kumi.systems mirror)

```kotlin
        val conn = url.openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = 20000
        conn.readTimeout = 20000
        conn.doOutput = true
```
- Lines 296-300: Configure HTTP connection (POST method, 20 sec timeouts, enable output)

```kotlin
        conn.outputStream.use { it.write(data.toByteArray()) }
```
- Line 301: Send the encoded query in the POST body

```kotlin
        val response = conn.inputStream.bufferedReader().use(BufferedReader::readText)
```
- Line 303: Read the entire response body as a string

### Sub-section 10.3: Parse JSON Response (Lines 304-306)
```kotlin
        val json = JSONObject(response)
        val elements = json.optJSONArray("elements") ?: return null
        if (elements.length() == 0) return null
```
- Lines 304-306: Parse JSON response and get "elements" array
- Return null if no elements or array missing

### Sub-section 10.4: Filter and Score Candidates (Lines 308-354)
```kotlin
        var best: Pair<WayInfo, Double>? = null
```
- Line 309: Track the closest valid road and its distance

```kotlin
        for (i in 0 until elements.length()) {
            val el = elements.getJSONObject(i)
            val tags = el.optJSONObject("tags") ?: JSONObject()
```
- Lines 310-312: Iterate through each road element and extract its tags

```kotlin
            val hwy = tags.optString("highway", "")
            val drivable = setOf(
                "motorway","trunk","primary","secondary","tertiary",
                "unclassified","residential","living_street","service",
                "motorway_link","trunk_link","primary_link","secondary_link","tertiary_link"
            )
```
- Lines 315-320: Define set of acceptable highway types (drivable roads)

```kotlin
            val access = tags.optString("access", "")
            val motorVehicle = tags.optString("motor_vehicle", "")
            val motorcar = tags.optString("motorcar", "")
            val serviceType = tags.optString("service", "")
```
- Lines 321-324: Extract additional filtering tags

```kotlin
            if (hwy !in drivable) continue
            if (access == "no" || access == "private") continue
            if (motorVehicle == "no" || motorcar == "no") continue
            if (hwy == "service" && serviceType in setOf("parking_aisle", "driveway")) continue
```
- Lines 326-329: Skip roads that fail filtering criteria:
  - Not in drivable set
  - Private or no access
  - Motor vehicles prohibited
  - Service roads that are parking aisles or driveways

```kotlin
            val geomArr = el.optJSONArray("geometry") ?: continue
            val geom = buildList {
                for (j in 0 until geomArr.length()) {
                    val pt = geomArr.getJSONObject(j)
                    add(pt.getDouble("lat") to pt.getDouble("lon"))
                }
            }
```
- Lines 332-338: Extract road geometry as list of (lat, lon) coordinate pairs

```kotlin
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
```
- Lines 341-350: Create WayInfo object with all extracted data

```kotlin
            val d = polylineDistanceM(lat, lon, geom) * if (w.isRoundabout) 0.7 else 1.0
```
- Line 352: Calculate distance to road, applying 0.7x multiplier for roundabouts
- Roundabout weighting makes them more "attractive" since GPS position often appears off-road when circling

```kotlin
            if (best == null || d < best!!.second) best = w to d
```
- Line 353: Update best candidate if this is the first or closest road

```kotlin
        }
        best?.first
```
- Lines 354-355: Return the closest road (or null if none found)

```kotlin
    } catch (e: Exception) {
        Log.e("MainActivity", "Overpass error", e)
        null
    }
}
```
- Lines 356-359: Catch any network/parsing errors, log them, and return null

---

## Section 11: Speed Limit Selection Logic (Lines 362-382)

### Method: bestLimitForWay() (Lines 362-382)
```kotlin
private fun bestLimitForWay(
    way: WayInfo,
    prevLat: Double?, prevLon: Double?,
    lat: Double, lon: Double
): String {
```
- Lines 362-366: Determine appropriate speed limit considering travel direction
- Parameters: road data, previous position (nullable), current position

```kotlin
    val base = way.maxspeed
    val fwd = way.maxspeedFwd
    val back = way.maxspeedBack
```
- Lines 367-369: Extract the three possible speed limits from road tags

```kotlin
    if (fwd.isNullOrEmpty() && back.isNullOrEmpty()) return base ?: "—"
```
- Line 370: If no directional limits exist, return base limit (or "—" if none)

```kotlin
    val seg = nearestSegment(lat, lon, way.geom)
```
- Line 371: Find the road segment (line between two points) closest to current position

```kotlin
    val wayHead = bearingDeg(seg.aLat, seg.aLon, seg.bLat, seg.bLon)
```
- Line 372: Calculate the bearing (0-360°) of the road segment's direction

```kotlin
    val travel = if (prevLat != null && prevLon != null)
        bearingDeg(prevLat, prevLon, lat, lon) else null
```
- Lines 373-374: Calculate travel bearing from previous to current position
- Null if no previous position (first GPS fix)

```kotlin
    return if (travel == null) {
        fwd ?: base ?: back ?: "—"
```
- Lines 375-376: If no travel direction known, prefer forward limit, fallback to base, then backward

```kotlin
    } else {
        val diff = angularDiff(travel, wayHead)
```
- Lines 377-378: Calculate angular difference between travel direction and road direction

```kotlin
        if (diff <= 90.0) fwd ?: base ?: back ?: "—"
        else back ?: base ?: fwd ?: "—"
    }
}
```
- Lines 379-381: If difference ≤90°, traveling forward direction (use forward limit)
- Otherwise traveling backward direction (use backward limit)
- Fallback chain ensures some limit is always returned

---

## Section 12: Geometry Helper Classes and Methods (Lines 384-451)

### Data Class: Segment (Line 384)
```kotlin
private data class Segment(val aLat: Double, val aLon: Double, val bLat: Double, val bLon: Double)
```
- Line 384: Represents a road segment (line between two coordinate points)

### Method: nearestSegment() (Lines 386-395)
```kotlin
private fun nearestSegment(plat: Double, plon: Double, geom: List<Pair<Double,Double>>): Segment {
```
- Line 386: Find the segment of a road polyline closest to a given point

```kotlin
    var best: Segment? = null
    var bestD = Double.POSITIVE_INFINITY
```
- Lines 387-388: Track closest segment and its distance

```kotlin
    for (i in 0 until geom.size - 1) {
        val a = geom[i]; val b = geom[i+1]
```
- Lines 389-390: Iterate through consecutive point pairs in the geometry

```kotlin
        val d = pointToSegmentDistanceM(plat, plon, a.first, a.second, b.first, b.second)
```
- Line 391: Calculate perpendicular distance from point to line segment

```kotlin
        if (d < bestD) { bestD = d; best = Segment(a.first, a.second, b.first, b.second) }
```
- Line 392: Update best if this segment is closer

```kotlin
    }
    return best ?: Segment(geom.first().first, geom.first().second, geom.last().first, geom.last().second)
}
```
- Lines 393-394: Return closest segment, or fallback to first→last segment if geometry is empty

### Method: haversineMeters() (Lines 399-408)
```kotlin
private fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
```
- Line 399: Calculate great-circle distance between two geographic points

```kotlin
    val R = 6371000.0
```
- Line 400: Earth's radius in meters

```kotlin
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
```
- Lines 401-402: Convert latitude and longitude differences to radians

```kotlin
    val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2) * sin(dLon / 2)
```
- Lines 403-405: Haversine formula - part 1 (calculate intermediate value 'a')

```kotlin
    val c = 2 * atan2(sqrt(a), sqrt(1 - a))
```
- Line 406: Haversine formula - part 2 (calculate angular distance)

```kotlin
    return R * c
}
```
- Line 407: Convert angular distance to meters using Earth's radius

### Method: pointToSegmentDistanceM() (Lines 410-426)
```kotlin
private fun pointToSegmentDistanceM(
    pLat: Double, pLon: Double,
    aLat: Double, aLon: Double,
    bLat: Double, bLon: Double
): Double {
```
- Lines 410-414: Calculate perpendicular distance from point to line segment

```kotlin
    val ax = aLon; val ay = aLat
    val bx = bLon; val by = bLat
    val px = pLon; val py = pLat
```
- Lines 416-418: Assign to x/y variables for clarity (treating lat/lon as Cartesian temporarily)

```kotlin
    val abx = bx - ax; val aby = by - ay
    val apx = px - ax; val apy = py - ay
```
- Lines 419-420: Calculate vectors from point A to B and point A to P

```kotlin
    val ab2 = abx*abx + aby*aby
```
- Line 421: Square of segment length (dot product AB·AB)

```kotlin
    val t = if (ab2 == 0.0) 0.0 else ((apx*abx + apy*aby) / ab2).coerceIn(0.0, 1.0)
```
- Line 422: Project point P onto line AB, clamped to [0,1]
- t=0 means closest point is A, t=1 means B, 0<t<1 means somewhere between

```kotlin
    val cx = ax + t * abx
    val cy = ay + t * aby
```
- Lines 423-424: Calculate coordinates of closest point on segment

```kotlin
    return haversineMeters(py, px, cy, cx)
}
```
- Line 425: Return haversine distance from P to closest point (in meters)

### Method: polylineDistanceM() (Lines 428-436)
```kotlin
private fun polylineDistanceM(lat: Double, lon: Double, geom: List<Pair<Double,Double>>): Double {
```
- Line 428: Find minimum distance from a point to any segment in a polyline

```kotlin
    var best = Double.POSITIVE_INFINITY
```
- Line 429: Track minimum distance found

```kotlin
    for (i in 0 until geom.size - 1) {
        val a = geom[i]; val b = geom[i+1]
        val d = pointToSegmentDistanceM(lat, lon, a.first, a.second, b.first, b.second)
        if (d < best) best = d
    }
```
- Lines 430-434: Check distance to each segment, keep minimum

```kotlin
    return best
}
```
- Line 435: Return closest distance to any part of the road

### Method: bearingDeg() (Lines 438-446)
```kotlin
private fun bearingDeg(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
```
- Line 438: Calculate compass bearing from point 1 to point 2 (0-360°)

```kotlin
    val φ1 = Math.toRadians(lat1); val φ2 = Math.toRadians(lat2)
    val Δλ = Math.toRadians(lon2 - lon1)
```
- Lines 439-440: Convert coordinates to radians (φ = phi = latitude, λ = lambda = longitude)

```kotlin
    val y = sin(Δλ) * cos(φ2)
    val x = cos(φ1)*sin(φ2) - sin(φ1)*cos(φ2)*cos(Δλ)
```
- Lines 441-442: Calculate bearing components using spherical trigonometry

```kotlin
    var θ = Math.toDegrees(atan2(y, x))
```
- Line 443: Convert to degrees (θ = theta = angle)

```kotlin
    if (θ < 0) θ += 360.0
```
- Line 444: Normalize to 0-360° range (atan2 returns -180 to 180)

```kotlin
    return θ
}
```
- Line 445: Return bearing in degrees

### Method: angularDiff() (Lines 448-451)
```kotlin
private fun angularDiff(a: Double, b: Double): Double {
```
- Line 448: Calculate smallest angular difference between two bearings

```kotlin
    var d = abs(a - b) % 360.0
```
- Line 449: Get absolute difference, wrap to 0-360°

```kotlin
    return if (d > 180) 360 - d else d
}
```
- Line 450: Return smaller of the two possible angular distances
- Example: difference between 10° and 350° is 20° (not 340°)

---

## Section 13: Lifecycle Cleanup (Lines 453-457)

### Method: onPause() (Lines 453-456)
```kotlin
override fun onPause() {
    super.onPause()
    stopUpdates()
}
```
- Lines 453-456: Override Activity lifecycle method called when activity goes to background
- Stops location updates to save battery when app not visible
- Note: App will need to be restarted when returning to foreground

### Line 457: Class closing brace
```kotlin
}
```
- Line 457: End of MainActivity class

---

## Summary

This MainActivity implements a GPS-based speed limit tracker with the following key components:

1. **Location Tracking**: Uses Google's FusedLocationProviderClient for high-accuracy GPS updates every 2 seconds

2. **Smart Querying**: Intelligently decides when to query the Overpass API based on:
   - Distance moved since last query
   - Time elapsed
   - GPS fixes that are far from the cached road

3. **Road Matching**: 
   - Queries OpenStreetMap via Overpass API for nearby drivable roads
   - Filters out non-drivable roads (footpaths, private roads, etc.)
   - Selects the closest valid road

4. **Direction-Aware Speed Limits**: 
   - Calculates travel bearing from GPS movement
   - Compares with road direction to choose forward/backward speed limits

5. **Sticky Display**: 
   - Keeps displaying the last valid speed limit when temporarily uncertain
   - Prevents the sign from flickering between speeds and blank

6. **Geometric Calculations**: 
   - Haversine formula for accurate distance calculations on Earth's curved surface
   - Point-to-polyline distance for determining proximity to roads
   - Bearing calculations for direction-aware logic

The app balances accuracy, battery life, and network usage through carefully tuned constants and intelligent decision logic.
