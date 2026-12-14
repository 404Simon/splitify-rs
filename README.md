# Splitify

Splitify splits shared costs within a group. It tracks expenses, payments, balances, recurring expenses, shopping lists and places on a map.

The server is a Rust app built with Leptos and Axum. It stores data in SQLite. The Android client lives in [`android/`](android/README.md) and works offline.

## Run locally

```bash
pnpm install
pnpm build:map
cargo leptos watch
```

`pnpm build:map` builds the MapLibre bundle into `public/maplibre/`. Rerun it after changing `src/js/map.js`.

The server applies database migrations on startup.

## Deploy

```bash
cp .env.example .env
docker compose up -d
```

The app listens on port 8080 and keeps its database in `./data`. `.env.example` lists the settings: the database path, the recurring expense schedule, and the map style and start position.

## Release

Publishing a GitHub release starts `release.yml`. It builds the server binaries, the Docker image and the signed Android APK, and attaches them to the release. The `create-release` workflow bumps the version and creates the release for you.

The APK build needs these repository secrets:

- `ANDROID_KEYSTORE_BASE64`: the release keystore, base64 encoded
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`
