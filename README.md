# Lifeforms: Species Exchange

An Android-only, fully offline ecosystem simulator. Build species, watch them live and evolve in a procedurally generated 3D terrarium, and exchange them with other people through passport files and QR codes.

* Kotlin, Jetpack Compose, OpenGL ES 3.0 (custom renderer), Room, DataStore, coroutines
* No accounts, no network access, no permissions, no ads, no analytics, no external services
* The simulation, species generation and evolution are deterministic, rule-based code

## Build the APK on GitHub

1. Create a repository and upload the contents of this folder (keep the `.github` folder).
2. Open the **Actions** tab, choose **Build APK** and press **Run workflow** (it also runs on every push to `main`).
3. When it finishes, download the **Lifeforms-apk** artifact. It contains `app-debug.apk` and `app-release.apk` (the release build is signed with the debug key, so it installs directly).

## Build locally

Open the folder in Android Studio (Koala or newer, JDK 17) and run the `app` configuration, or use Gradle 8.7:

```
gradle assembleDebug
```

Requirements: Android 8.0 (API 26) or newer with OpenGL ES 3.0.

## Features

* **Living world** – procedural island terrarium with terrain, animated water, weather, day and night cycle, vegetation that responds to water and temperature, particles and a glass dome. Orbit, pinch-zoom and pan; tap organisms to inspect them.
* **Species creator** – body shape, proportions, limbs, colours, patterns, gloss, movement, behaviour, preferred environment and eight heritable traits, with a live 3D preview. The same seed always produces the same design.
* **Evolution engine** – heritable traits with small mutations; temperature, water and food decide which traits help. When a population drifts far enough a descendant lineage is recorded.
* **Species passport and exchange** – versioned JSON passport with schema validation, identifier and checksum verification, QR code generation, file export/import, duplicate detection, compatibility check, export history and lineage tracking. QR codes are read from an image you pick (no camera permission needed).
* **Laboratory** – deterministic habitat trials of a species in any biome, trait comparison and descendants.
* **Discovery and challenges** – procedurally generated ecosystems with experimental conditions and goals.
* **Graphics presets** – Ultra, High, Balanced, Battery Saver. The default is chosen from the device's RAM, CPU and GPU, and a dynamic resolution scaler keeps the frame rate steady. Everything can be adjusted manually. Battery-aware mode lowers quality and simulation rate in power-saving mode.
* **Sound** – wind, water, rain and creature sounds synthesised on the device, with separate volume controls.

## Notes on the rendering

Rendering uses PBR-style lighting, sun shadow mapping with soft PCF filtering, procedural surface detail, bloom, a tilt-shift style depth of field, atmospheric fog, instanced vegetation with frustum culling and level of detail, and sky-based water reflections. Screen-space reflections and volumetric lighting are not implemented.

The evolution model is a simplified game system and does not claim to reproduce real biological evolution.

## Tests

```
gradle testDebugUnitTest            # species, passport, simulation, save/restore
gradle connectedDebugAndroidTest    # Room database (needs a device or emulator)
```

See `docs/ARCHITECTURE.md` for the structure of the code.
