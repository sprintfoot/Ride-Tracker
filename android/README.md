# Ridehead (Native Android)

## What's in this v1
- Live GPS ride recording that **keeps running in the background** (foreground service + notification), so it survives screen lock / app switching — the thing the web version couldn't do.
- Live stats: elapsed time, distance, speed, avg speed, elevation gain.
- Spoken announcements: "Begin biking," "Ride ending," and mile-by-mile updates with total time, average speed, and a "fastest mile ever" record check.
- Ride history with a route map and elevation chart.
- Stats screen: totals + weekly distance chart.

**Not yet included:** Segments (mark-a-spot, auto-timed comparisons). This was deferred to keep this first build small enough to compile cleanly — happy to add it once this is running on your phone.

## How to build it
1. Install **Android Studio** (free): https://developer.android.com/studio
2. Open Android Studio → **Open** → select this `Ridehead` folder.
3. Let it sync Gradle (first sync downloads dependencies, can take a few minutes).
4. Connect your Android phone via USB with **Developer Options → USB debugging** enabled (Settings → About phone → tap "Build number" 7 times to unlock Developer Options).
5. Click the green **Run ▶** button in Android Studio with your phone selected as the target device.
6. The app installs and launches directly on your phone — no Play Store needed.

## First launch
- It'll ask for location permission — **choose "Allow all the time"** (not "only while using the app") so background tracking actually works. If you accidentally pick the wrong option, you can fix it later in Android **Settings → Apps → Ridehead → Permissions → Location**.
- Android 13+ will also ask for notification permission — allow it, since the ongoing-ride notification is what keeps the recording alive in the background.

## If Android Studio shows errors on first open
Paste the exact error text back to me and I'll fix it — I wrote this without being able to compile it myself, so there's a real chance of a small typo or version mismatch surfacing on first build.
