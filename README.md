# MyPocket for Android

A native Android companion to the original MyPocket desktop project. It uses Kotlin, Jetpack Compose, Room/SQLite and Android's Storage Access Framework.

## Implemented

- Pocket balance, income, spending and balance adjustment
- Inventory items with quantity, estimated per-item value and notes
- Edit, remove and sell inventory; sale proceeds enter the pocket balance
- Inventory search and total inventory valuation
- Net worth calculation (pocket balance + inventory value)
- Daily balance/net-worth snapshots and a simple history chart
- One-level in-memory undo for the most recent data-changing action
- JSON backup export and JSON restore through Android file pickers
- New, second-hand and refurbished price research by opening web searches for an inventory item
- Offline-first local database; no account or cloud sync

## Requirements

- Android Studio Ladybug (2024.2.1) or newer recommended
- JDK 17
- Android SDK Platform 35
- Android device/emulator running Android 8.0 (API 26) or newer
- Internet only for the optional browser-based price research

## Build and install

1. Extract this ZIP.
2. Open the `MyPocket-Android` folder in Android Studio (not the ZIP itself).
3. Install Android SDK Platform 35 if Android Studio asks.
4. Use JDK 17 in **Settings → Build, Execution, Deployment → Build Tools → Gradle → Gradle JDK**.
5. Let Android Studio sync the Gradle project and download dependencies.
6. Connect an Android phone with USB debugging enabled, or create an emulator.
7. Press **Run ▶** with the `app` configuration.
8. To make an APK: **Build → Build Bundle(s) / APK(s) → Build APK(s)**. Android Studio shows the output location when complete.

The project uses Android Gradle Plugin 8.7.3, Kotlin 2.0.21 and Gradle 8.9. If your Android Studio requests a Gradle wrapper, choose Gradle 8.9. The starter ZIP did not contain the Gradle wrapper JAR, so this project does not pretend to include a verified wrapper executable.

## Data and backups

Data is stored in the app's private Room database on the device. It remains after normal app restarts and app updates. Uninstalling the app can delete its private data, so export a backup first. Backups are JSON files and can be restored using the Restore action. Restore replaces the current app data.

The database includes a migration from the original starter's version 1 schema to version 2.

## Price research limitation

Price research opens Google search results for the selected item and condition (new, second hand or refurbished), with India as the search region. It does not scrape listings, calculate a median price or verify sellers. Treat search results as research leads, not an automatic valuation. Your manually entered inventory estimate remains the value used in net worth.

## Important testing note

This source project has been statically reviewed, but a complete Android Gradle build and on-device runtime test were not available in the preparation environment. Build it in Android Studio using the steps above. If Android Studio reports a build error, copy the **first** error from the Build output and use it to diagnose the issue.
