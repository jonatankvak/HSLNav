# App module

Owns the Android application, manifest, activity, Hilt component root, platform configuration bindings, the app shell in `navigation/` (`TopLevelDestination` and its `HelStopBottomBar`), and the Journey Strip in `strip/`. Other product UI and data behavior belong to feature/core modules.

## Ongoing Journey

`ongoing/` keeps the **Ongoing Journey** running outside the app's screens. What it records and how it ends is decided in `:core:data` (`ongoing/`).

- `OngoingJourneyCoordinator`: starts the service and the background work for a new or interrupted **Ongoing Journey** whenever the app comes on screen. It also decides which notifications change, which of them make a sound, and when the work runs.
- `OngoingJourneyPlatform`: what the coordinator needs from Android. It remembers nothing, so the coordinator's decisions are tested on the JVM.
- `OngoingJourneyService`: a foreground service of type `location`. It starts while the app is on screen, so "while using the app" location access is enough. When Android closes the app, the journey resumes when the player opens it again; a notification asks for that when Android allows it.
- `OngoingJourneyActionReceiver`: handles the buttons of the notifications (finish the journey, answer a **Vehicle Question**), also after Android has closed the app.
- `VerifyOngoingJourneyWorker`: verifies a finished journey with WorkManager. It is scheduled twice (`JourneyVerificationSchedule.kt`), once for when the phone is online and once for when the 24 hours are over. Both survive a restart of the phone.

## Journey Strip

`strip/` shows the **Ongoing Journey** on top of the bottom bar, the same on every tab (`DESIGN.md` §7.2). It belongs to the app shell, because feature modules cannot depend on each other.

- Its state and words come from `OngoingJourneyStatus` in `:core:data`, which the notifications use too, so both always say the same. Only button labels are in `:app`.
- `JourneyStripViewModel`: one for the whole app. It remembers whether the strip is expanded or asks before **Finish**.
- `OngoingJourneyHandoffViewModel` in `navigation/` takes the player to Explore when they tap a notification or ask for the result from another tab. Explore shows the Reward Panel itself without leaving the tab.

## Fake rides (debug builds only)

The fake-ride tool puts the player on a real HSL vehicle that is running right now, so live **Journeys** can be tested without travelling. It lives in `src/debug` and is not in release builds. Finding a vehicle needs the Digitransit API key.

Open the app first, because Android may pause it in the background. Then:

```bash
adb shell pm grant com.helstop.app.debug android.permission.ACCESS_FINE_LOCATION

# Defined as a function so the examples stay short.
fake_ride() { adb shell am broadcast -n com.helstop.app.debug/com.helstop.app.fakeride.FakeRideReceiver "$@"; }

fake_ride -a START --es mode tram                              # any tram near Rautatientori
fake_ride -a START --es route 7                                # by route name or ID
fake_ride -a START --es mode ferry --es near 60.1675,24.9525   # search around another place
fake_ride -a START --es vehicle 40/446                         # operator/vehicle number
fake_ride -a GET_OFF                                           # stay here while the vehicle drives on
fake_ride -a STOP                                              # back to the real location

adb logcat -s FakeRide                                         # vehicle, next stops, connection
```

`mode` is `bus`, `tram`, `metro`, `train` or `ferry`. Often only one ferry is running, so if none is found near Kauppatori (`60.1675,24.9525`), try Suomenlinna (`60.1494,24.9838`). The tool picks the matching vehicle with the most stops left, and gives up after two minutes. When the trip ends, the player stays where it ended.
