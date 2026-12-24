# App module

Owns the Android application, manifest, activity, Hilt component root, and platform configuration bindings. Product UI and data behavior belong to feature/core modules.

## Fake rides (debug builds only)

The fake-ride tool puts the player on a real HSL vehicle that is running right now, so live **Journeys** can be tested without travelling. It lives in `src/debug` and is not in release builds. Finding a vehicle needs the Digitransit API key.

Open the app first, because Android may pause it in the background. Then:

```bash
adb shell pm grant com.proj.hslnav.debug android.permission.ACCESS_FINE_LOCATION

# Defined as a function so the examples stay short.
fake_ride() { adb shell am broadcast -n com.proj.hslnav.debug/com.proj.hslnav.fakeride.FakeRideReceiver "$@"; }

fake_ride -a START --es mode tram                              # any tram near Rautatientori
fake_ride -a START --es route 7                                # by route name or ID
fake_ride -a START --es mode ferry --es near 60.1675,24.9525   # search around another place
fake_ride -a START --es vehicle 40/446                         # operator/vehicle number
fake_ride -a GET_OFF                                           # stay here while the vehicle drives on
fake_ride -a STOP                                              # back to the real location

adb logcat -s FakeRide                                         # vehicle, next stops, connection
```

`mode` is `bus`, `tram`, `metro`, `train` or `ferry`. Often only one ferry is running, so if none is found near Kauppatori (`60.1675,24.9525`), try Suomenlinna (`60.1494,24.9838`). The tool picks the matching vehicle with the most stops left, and gives up after two minutes. When the trip ends, the player stays where it ended.
