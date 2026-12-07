# CallerID & Dialer Android App + Backend

An Android Caller ID, spam blocker, location/carrier resolver, dialpad, call log, and contacts app built with **Kotlin**, **Jetpack Compose**, **Room**, **Retrofit**, and **`libphonenumber`**, paired with a **Node.js + PostgreSQL** lookup & spam-reporting backend.

## Building on GitHub
This repository includes a **GitHub Actions** workflow at `.github/workflows/android-build.yml`.
- Push this project to a GitHub repository.
- GitHub Actions sets up JDK 17 and Gradle 8.9, compiles the Android app (`gradle assembleDebug`), and uploads `app-debug.apk` as a downloadable build artifact.

## Project Structure
- `app/build.gradle.kts` — Android app dependencies (Compose, Room + KSP, Retrofit, `libphonenumber`, `geocoder`, `carrier`, Material)
- `app/src/main/AndroidManifest.xml` — Permissions, `CallScreeningService`, `InCallService`, `MainActivity`, `InCallActivity`
- `app/src/main/res/xml/network_security_config.xml` — Local emulator (`10.0.2.2` / `localhost`) cleartext config + HTTPS default
- `app/src/main/res/layout/view_caller_overlay.xml` — Floating incoming caller ID card layout
- `app/src/main/java/com/example/callerid/...` — Kotlin source files (UI, Room cache, blocklist, contacts, dialer, services)
- `backend/` — Node.js Express API, PostgreSQL schema (`init.sql`), `Dockerfile`, and `docker-compose.yml`

## Quick Start (Backend)
```bash
cd backend
docker compose up --build -d
curl "http://localhost:3000/api/v1/lookup/%2B13065550199"
```
