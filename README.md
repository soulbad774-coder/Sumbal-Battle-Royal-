# SUMBAL BATTLE ROYALE

A realistic 3D mobile battle royale shooter for Android built with Kotlin, Jetpack Compose (Material 3), and a custom OpenGL ES 3.0 3D engine set in a 1:1 scale 2,000-metre circular reconstruction of **Sumbal, Kashmir**.

---

## World & Map Specifications

- **Playable Area:** 2,000m diameter (1,000m radius, ~3.14 km²) circular map centered at Watchtower Cross (`+Z = North`, `+X = East`, 1 unit = 1 metre).
- **27 Authentic Landmarks:** Sumbal, Sumbal Filling Station, Orchard Ridge, Old Mill Sector, Hallmark International School, Gund Ramzan, Chinar Basin, Gulshan Pora, Poplar Bend, Bridgewater Flats, Riverbank Post, Govt. Degree College Sumbal, Irfan Book Shop, Watchtower Cross, Sumbal Hospital (CHC), Sumbal Lake, Valley Notebooks, Playground Sumbal Inderkote, Khumani Cricket Play Ground, Willow Canal, Masjid Fatima Zehra As, Home, Mist Fields, DC Brands, South Gate, MATAMALL The Food Hub, and Jhelum River.
- **750 Buildings Across 10 Sectors & 12 Categories:** Ground floor (`G+0`) and two-storey (`G+1`) structures with explorable doorways, windows, staircases, rooftops, and category-specific loot tables.
- **Water & Bridges:** Jhelum River, Chinar Basin, Sumbal Lake, Willow Canal, and SW drainage with swimming physics and bridge crossings.

---

## Implemented Features

### 3D Engine & Visual Assets (`assets/models/` — 52 `.glb` Assets)
- **Kashmiri Pheran Operators (6 Playable Models):** Traditional black, blue, maroon, green, and brown Kashmiri pherans with tilla embroidery, fabric sway physics, helmet/vest/backpack gear, and male/female/masked head styles.
- **Weapons (14 Combat Weapons):** Assault Rifles (`M4A1 Jhelum`, `AK-47 Chinar`, `SCAR-L Valley`), SMGs (`MP40 Blitz`, `UMP-45 Strike`), Shotguns (`M1887 Twin`, `SPAS-12 Guard`), Snipers (`AWM Peak`, `Kar98k Ridge`), Pistols (`Desert Eagle`, `USP-45`), Melee (`Chinar Blade`), and Throwables (`Frag Grenade`, `Smoke Canister`), with scopes (`1x`–`8x`), grips, and muzzle attachments.
- **Military Transport Aircraft & 4 Vehicles:** Transport plane with rotating propellers and landing gear for Battle Royale parachute drops, plus `Kashmir 4x4 SUV`, `Valley Sedan`, `Trail Moto`, and `Cargo Truck`.
- **Environment & Dynamic Weather:** Kashmiri Pine, Deodar, Chinar, and Apple Orchard trees, rocks, bushes, wooden fences, wind-animated grass, 5 times of day (`Sunrise` to `Night Ops`), 7 weather states (`Clear Sunny` to `Thunderstorm`), and 4 graphics tiers (`Low`, `Medium`, `High`, `Ultra HD`).

### Game Modes & Multiplayer
- **9 Game Modes:** Battle Royale (`Solo`, `Duo`, `Squad` up to 50 combatants), Arena TDM (`1v1`, `2v2`, `3v3`, `4v4`), `Sumbal Free-Roam`, and `Training Range`.
- **4 Connection Modes:**
  - **Offline AI Bots** (`Easy`, `Normal`, `Hard`, `Expert`)
  - **Online Cloud Rooms** (Firebase Auth with Google Sign-In + Cloud Firestore)
  - **Wi-Fi / Mobile Hotspot LAN** (UDP broadcast discovery + TCP pose sync)
  - **Bluetooth Nearby** (Android Bluetooth Classic RFCOMM direct socket link)
- **Mobile Controls & Audio:** Free Fire-inspired landscape HUD with customizable icon layout, TPS/FPS camera toggle, gyroscope aiming, aim assist, permanent mini-map + interactive full-map squad pinging, and an 8-channel procedural PCM audio engine (`TacticalAudioEngine`).

---

## Project Structure

```text
├── app/
│   ├── build.gradle.kts              # Android app module Gradle configuration
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml   # Landscape lock, OpenGL ES 3.0 & permissions
│       │   ├── assets/
│       │   │   ├── database/         # 8 JSON world database exports (750 buildings, landmarks, roads, terrain, loot, vehicles, vegetation)
│       │   │   └── models/           # 52 glTF 2.0 binary (.glb) 3D models
│       │   ├── java/com/example/
│       │   │   ├── data/             # Google Auth (CredentialManager), Firestore CloudRepository, DataStore Preferences
│       │   │   ├── engine/           # GlbAssetLoader, WorldMeshBuilder, SumbalRenderer, ShowcaseRenderer, GameSimulation, TacticalAudioEngine
│       │   │   ├── model/            # Weapons, Vehicles, Characters, Cloud & Match models
│       │   │   ├── network/          # LocalMultiplayerSession (Wi-Fi LAN + Bluetooth RFCOMM)
│       │   │   ├── ui/               # Material 3 theme, HUD, Custom HUD Editor, Mini-Map & Menu screens
│       │   │   ├── viewmodel/        # SumbalViewModel
│       │   │   └── world/            # SumbalWorldData (750 buildings) & PhysicsEngine
│       │   └── res/                  # Custom adaptive icon, HUD vector icons, fonts & strings
│       └── test/java/com/example/    # Unit & Robolectric test suites
├── gradle/libs.versions.toml         # Version catalog
├── tools/generate_glb_assets.py      # Reproducible generator for the 52 .glb 3D assets
├── firebase.json                     # Firebase configuration
├── firestore.rules                   # Zero-trust Firestore security rules
├── firestore.test.js                 # Firestore rules test suite
└── .env.example                      # Environment placeholder template
```

---

## Building & Running Tests

> **Environment Setup:** Add your Firebase configuration (`app/google-services.json`) if connecting to a custom Firebase project, and define any optional environment keys in a local `.env` file (never commit `.env` or signing keystores).

Run debug compilation and the full JVM/Robolectric test suite:

```bash
./gradlew compileDebugKotlin
./gradlew :app:testDebugUnitTest
```

Generate/refresh the 52 `.glb` 3D assets (optional, already bundled under `app/src/main/assets/models/`):

```bash
python3 tools/generate_glb_assets.py
```
