# Splitify Android

The Android client for Splitify, written in Kotlin with Jetpack Compose. It talks to the server's REST API under `/api/v1` with a bearer token.

The app works offline. It reads from a local Room cache, applies your changes to that cache right away, and queues them for the server. A sync engine sends the queue when the phone is online again.

## Requirements

- JDK 21. AGP 9 does not run on newer JDKs.
- Android SDK with `platforms;android-37.1`, `build-tools;36.0.0` and `platform-tools`.
- `ANDROID_HOME` set to the SDK, or `sdk.dir` in `android/local.properties`, which git ignores.

The wrapper downloads Gradle 9.9.4. The app compiles against API 37.1, targets API 36 and runs on API 26 or newer.

```bash
yes | sdkmanager --licenses
sdkmanager "platform-tools" "platforms;android-37.1" "build-tools;36.0.0"
```

## Build

Run these from `android/`:

```bash
./gradlew assembleDebug         # debug APK
./gradlew installDebug          # install on a connected device
./gradlew testDebugUnitTest     # unit tests
./gradlew assembleRelease       # minified release APK
```

A release build without a signing key produces `app-release-unsigned.apk`, which Android refuses to install. To install a release build on your own phone over an existing debug build, sign it with the debug key:

```bash
./gradlew assembleRelease -PuseDebugSigning=true
adb install -r app/build/outputs/apk/release/app-release.apk
```

Never publish an APK built this way.

## Server address

The APK has no built-in server address. You type it on the sign-in screen and the app remembers it.

| Input | Stored base URL |
| --- | --- |
| `splitify.example.com` | `https://splitify.example.com/api/v1/` |
| `http://10.0.2.2:3000` | `http://10.0.2.2:3000/api/v1/` |
| `https://example.com/splitify` | `https://example.com/splitify/api/v1/` |

Without a scheme the app uses `https://`. Release builds accept only `https://`. Debug builds also accept `http://` to any host.

Changing the server signs you out and clears the local cache, because tokens and group ids belong to one server.

## Test against a local server

Start the server from the repository root. It listens on `127.0.0.1:3000`:

```bash
cargo leptos watch
```

Then connect the app:

- On the emulator, enter `http://10.0.2.2:3000`.
- On a USB phone, run `adb reverse tcp:3000 tcp:3000` and enter `http://127.0.0.1:3000`. Run `adb reverse` again after you reconnect the phone.

## Release

Publishing a GitHub release runs `android-release.yml`. It runs the unit tests, builds the signed APK and attaches `splitify-X.Y.Z-android.apk` and its `.sha256` checksum to the release.

The version name comes from the tag. The version code is `major * 10000 + minor * 100 + patch`, so `v1.2.3` becomes version code 10203.

The workflow reads the signing key from these repository secrets:

| Secret | Value |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | output of `base64 -w0 splitify-release.jks` |
| `ANDROID_KEYSTORE_PASSWORD` | keystore password |
| `ANDROID_KEY_ALIAS` | `splitify` |
| `ANDROID_KEY_PASSWORD` | key password |

The key lives in `android/keystore/splitify-release.jks`, and `android/keystore.properties` holds its passwords. Git ignores both files. Back them up. Android installs an update only if the same key signed it, so a lost key forces every user to uninstall the app.

## Code layout

```
app/src/main/java/com/splitify/app/
├── di/AppContainer.kt   creates the database, sync engine and repositories
├── data/
│   ├── network/         Ktor client and API calls
│   ├── local/, cache/   Room database and LocalStore, the snapshot cache
│   ├── sync/            SyncManager, connectivity, WorkManager job
│   ├── domain/          BalancesCalculator, which matches the server's formula
│   └── <feature>/       one repository per feature
└── ui/
    ├── components/      shared widgets, in-window sheets and dialogs
    ├── navigation/      routes and the list-detail layout for wide screens
    ├── groups/          home screen
    └── group/           group screen, its tabs and sub-screens
```

### Data flow

- Every screen reads from `LocalStore`. A ViewModel maps the data to display models on a background thread.
- A change updates the cached snapshot and adds an operation to the outbox in the same Room transaction.
- `SyncManager` sends the outbox in order, then fetches `GET /groups/{id}/snapshot` for each group with no pending changes.
- Sync runs on app start, when the phone comes back online, after each change, when you tap the sync indicator, and every 15 minutes in WorkManager.
- Each change carries an `Idempotency-Key`. The server keeps responses for 7 days, so a retried request never creates a duplicate.
- A cached token and user are enough to open the app offline. Only a `401` from the server signs you out.
- The Android Keystore holds an AES-256-GCM key. The app encrypts the token with it before storing the token on disk.

## Known limitations

- Places shows a list, not a map. Tapping a place opens it in the phone's maps app.
- Creating and accepting invites requires a connection.
- When two people edit the same record, the last write wins.
- Other members' changes appear at the next sync. The server does not push them.
