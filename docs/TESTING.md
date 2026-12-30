# Verifying Daymove 1.4

Use JDK 17 and Android SDK 35. In the project root, run the following commands.

| Platform | Command |
| --- | --- |
| Windows PowerShell | `.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug` |
| Linux or macOS | `./gradlew :app:testDebugUnitTest :app:assembleDebug` |

The wrapper and build dependencies need internet access for the first build. The app runs offline. Gradle writes the test report to `app/build/reports/tests/testDebugUnitTest/index.html`.

## What the tests cover

The seven classes under `app/src/test/java/in/daymove/app/` contain 37 tests.

| Tests | Checks |
| --- | --- |
| PlanTest | All seven routines, timing, rest, rep cycles and step adjustments |
| AndroidFlowTest | Navigation, day selection, recovery of paused workouts and progress |
| StepTest, DeviceTest | Simulated sensor values and denied access |
| CaptureTest, NutritionTest | Camera URI handling, cancellation, storage, portion validation and hydration |
| PhotoEstimateTest | Catalog mapping, weak predictions, portion corrections and stale results |

The 1.4 source snapshot passed all 37 tests with JUnit 4.13.2 and Robolectric 4.14.1 using a standalone Android SDK build. The signed APK passed v2 and v3 verification. A separate desktop LiteRT check ran the packaged food model on two sample inputs, pizza and sandwich. Both top labels matched. This small check does not measure accuracy on other meals or validate portion size.

## Physical phone checklist

Use a separate test device or emulator for debug installs. A debug key cannot update an installed release signed with another key. Clearing app data or uninstalling removes local history.

1. Start a workout with camera permission denied. Verify manual controls and timers. Allow the camera and check a complete squat cycle, pause, resume and save.
2. Enable step tracking on a supported phone. Walk with the phone, reopen the app and check the daily total. Check manual entry when a step sensor is unavailable.
3. With connectivity disabled, take a clear meal photo. For a confident catalog match, check the estimated kcal, protein and serving weight. Change the grams and verify that both totals recalculate. Save and reopen the entry.
4. Try a mixed plate or a non-food photo. Verify manual selection remains available and that no previous automatic estimate carries over. Cancel a new capture and verify the last saved meal is unchanged.
5. Add water, edit the amount and open the same date in Journal. Restart the app and confirm that totals persist.

Robolectric simulates the Android environment. Native inference, camera orientation, real step sensors and background behavior need a physical phone check.
