# SpeedLimitTracker

SpeedLimitTracker is a simple Android app that shows the current road's speed limit using GPS and OpenStreetMap data.  
Learning to ride a motorbike and I keep missing the speed limit sign at roundabouts, would be nice to be able to peek at my watch and see it.

Note: Don't use this. The app's very early stage, and hasn't been tested outside of my local area.

---

## Features

- Shows the current speed limit as a clean road sign
- Uses GPS via the Fused Location Provider
- Fetches data from the OpenStreetMap Overpass API
- Filters out non-drivable roads like footpaths or driveways
- Keeps the last known limit on screen when GPS or network is uncertain
- Updates automatically every few seconds

---

## How it works

1. The app listens for GPS updates every couple of seconds.
2. When you move far enough or after some time, it queries the Overpass API for nearby roads.
3. It looks for roads with valid `highway` and `maxspeed` tags.
4. The closest drivable road’s speed limit is shown on screen.

---

## Tech details

- Language: Kotlin  
- Location: FusedLocationProviderClient  
- Network: basic HTTP requests to Overpass API  
- Data filtering: runs on-device to avoid false matches  
- UI: minimal, just a digital speed limit sign and status text  

### Code Documentation

For a comprehensive line-by-line explanation of the MainActivity.kt code, see [MAINACTIVITY_EXPLANATION.md](MAINACTIVITY_EXPLANATION.md).

---

## Setup

### Requirements
- Android Studio (latest)
- Android SDK 34+
- Location permission enabled (coarse + fine)

### Build and run
1. Clone the repo: git clone https://github.com/woofdog7/speed-limit-tracker.git // cd speed-limit-tracker
2. Open in Android Studio  
3. Connect your phone or start an emulator  
4. Press Run

---

## TODO

- Prod ready version: on in background, display on lock screen or keep device open
- Cache local road data for offline use, not sure how accurate gps coords of roads are
- > Smart memory / api use if needed, ie pre-fetching of possible routes 
- Smarter roundabout handling - needs testing 
- Speedometer, going to test this and see how accurate it actually is
- Need to measure cpu usage and optimise, I don't know anything about Kotlin compiler or android chips
- TTS (maybe)
- Port to garmin watch (maybe)

---

## Data source

- Road data from [OpenStreetMap](https://www.openstreetmap.org)  
- Overpass API via [https://overpass-api.de](https://overpass-api.de)

---

## License

Open source under the MIT License.

