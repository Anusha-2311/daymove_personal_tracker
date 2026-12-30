# Daymove 1.4

Daymove is a personal Android workout, steps, food and water journal for Android 8.0 or later. Its four tabs are Today, Food, Journal and Settings. It runs pose detection and meal classification on the phone. No account, cloud API, model training or private credentials are required to run the app.

| Feature | How it works |
| --- | --- |
| Workouts | A weekday schedule, optional camera-based rep counting, spoken cues and timers |
| Steps | A 10,000-step daily goal with sensor tracking and manual corrections |
| Meals | Two on-device classifiers, a local food catalog and editable portions |
| Journal | Daily totals for workouts, steps, meals and water stored on the phone |

## Architecture

The Android app uses Java 17 and LiteRT 1.2.0. Camera frames go to MoveNet for pose landmarks. RepCounter checks movement cycles and Session tracks active time. Meal photos go to two image classifiers. MealPhoto maps confident labels to Foods records, then scales calories and protein by portion weight. The user confirms the meal before it enters the journal.

Workout state and steps use SharedPreferences. Meals, reduced photos and water entries use SQLite. The app joins these records by local date. There is no backend to deploy.

## Build and test

Clone the repository or open an existing local copy.

```sh
git clone https://github.com/Anusha-2311/daymove_personal_tracker.git
cd daymove_personal_tracker
```

Open this folder in Android Studio with SDK 35, Android build tools 35.0.0 and JDK 17. Run the app on a phone or use the Gradle wrapper.

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

On Windows, use `.\gradlew.bat` in PowerShell. The debug APK is generated under `app/build/outputs/apk/debug/`. Android app updates require a matching signing key. Android Studio signs local debug builds with its own development key. The private update key is excluded from the source archive. Use a separate test device or emulator for independently signed builds.

See the [testing guide](docs/TESTING.md) for automated test coverage and checks on a physical Android phone.

### On-device model assets

The food classifier is stored in four ordered parts under [app/models](app/models). Gradle runs `prepareFoodModel` before the Android build and verifies the combined file against its SHA-256 checksum. Only the restored `food.tflite` is packaged alongside MoveNet and EfficientNet. A normal checkout includes every part. No model download or API key is needed.

To check reconstruction alone, run `./gradlew :app:prepareFoodModel` or `.\gradlew.bat :app:prepareFoodModel` on Windows. The output is `app/build/generated/foodModel/assets/food.tflite`. If verification fails, restore the four parts from Git, then run the build again.

### Release updates

Keep the signing keystore and its password in separate secure backups outside Git. For an in-place release update, retain the application ID `in.daymove.app`, increase `versionCode` from 5 and sign with the same release key. In Android Studio, use **Build → Generate Signed Bundle / APK → APK**. Never uninstall a copy with history you need to preserve. The app disables Android backup.

## Using the app

- **Today** opens the weekday routine. Tap a different day to review its eight movements. View original opens the supplied image.
- **Daily steps** starts an opt-in Android step counter with a foreground notification. Carry the phone while counting. Re-enable counting after a reboot or a force stop. Enter today’s total to account for earlier steps or a device without a sensor. Manual totals replace the current number.
- **Settings** controls camera preview, spoken cues, rest duration, push-up and plank ranges. Add weight in kilograms before a session for approximate active workout calories. The app excludes rest and walking from this estimate.
- **Start workout** begins a five-second countdown. Set the phone upright with your whole body in frame. Face the camera for side leg raises. A side view works best for most other movements. Use +1, −1 or Set done to correct the count. Timers advance automatically. Save & exit keeps today’s progress.
- **Food → Log a meal** offers **Take photo** and **Choose photo**. For a confident match, the app displays estimated calories and protein automatically using one catalog serving or a 100 g reference amount. If the identical photo was saved for a single food, its last saved quantity is used. Check the displayed dish and quantity. Use **Edit portion** or **Change food** to correct them. For uncertain results, choose a common food, a suggested match or **Add food**. Add each item on a mixed plate separately, review the estimated calories and protein, then tap **Save meal**. You can also use **Custom food** for per-100 g nutrition from a label. Search supports terms such as annam, perugu, pappu and guddu.
- **Water** on Today adds one glass. The Food tab also offers a bottle or a custom amount. Change glass and bottle sizes in Settings. The defaults are 250 ml and 500 ml.
- **Daily log** lets you open an entry to edit or delete it. **Journal** combines meals, water, workouts and steps by local date. Select a date and tap **Food & water** to revisit its entries.

## Source map

- `Plan.java` holds the 56 entries and expands them into sets, sides and three Saturday rounds. `PlanArt.java` selects regions of the seven supplied references.
- `WorkoutActivity.java` coordinates cues and the session. `Session.java` tracks rest, active time and repetitions. `Journal.java` persists local snapshots keyed by the session’s starting date.
- `WorkoutCamera.java` opens preview frames. `PoseEngine.java` runs MoveNet Lightning on the phone. `RepCounter.java` uses confidence and joint positions to detect cycles for the current exercise. Calf raises, Superman and plank shoulder taps use manual completion. Timed activities use a countdown.
- `StepService.java` reads the Android step sensor. `StepLedger.java` applies daily deltas and handles cumulative counter resets.
- `MealActivity.java` and `PhotoProvider.java` manage the camera handoff, photo selection, meal editing and confirmation. `MealPhoto.java` runs Google AIY Food V1 at 192 × 192 and EfficientNet-Lite0 at 224 × 224 on the device. The app uses a top score and a margin over the runner-up to limit false estimates. Exact names and reviewed aliases in `photo-matches.txt` map recognition results to local nutrient records. A generic photo label can use a representative recipe, for example a cheese pizza portion for pizza. It is a starting estimate. Alternatives are never added together. A weak match or unavailable runtime leaves manual lookup available. A new photo never overwrites manually entered or saved foods.
- `FoodPicker.java` and `Foods.java` look up nutrient records and calculate each value as grams multiplied by the value per 100 g divided by 100. Each meal retains the confirmed portions and nutrient values. `IntakeLog.java` stores them with timestamps and a reduced JPEG in private SQLite storage. `NutritionPanel.java` displays daily totals and the editable log.

## Data and privacy

The app works offline and has no internet permission. Photo recognition estimates dish names. It cannot measure weight, oil, ingredients or every item in a mixed meal. Serving weights and nutrient values are estimates. Check the chosen entry and adjust the weight when needed. Daymove keeps a smaller photo with a saved meal. Deleting the meal removes its copy and leaves the original gallery image alone.

The bundled lookup contains 867 Indian Nutrient Databank recipes and 7,756 USDA FoodData Central SR Legacy records. To reproduce it, use Python 3 with openpyxl and the November 2024 INDB workbook and April 2018 USDA SR Legacy CSV archive. The app already includes the generated table.

```sh
python tools/build_foods.py indb.xlsx usda.zip app/src/main/assets/foods.tsv
```

The importer checks the source columns and nutrient ranges. It excludes prepared recipe records with over 45 g fat per 100 g, 75 g fat per reported serving or 1,300 kcal per reported serving pending review. These filters apply only to the source data. The serving option appears when the energy and protein ratios agree or when a common household weight is available. The portion dialog shows the original record code.

The seven weekly workout illustrations were supplied for personal use. Confirm redistribution rights or replace them before publishing the project or APK. Model, data, font and runtime notices are in `app/src/main/assets/`.
