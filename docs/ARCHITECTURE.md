# Architecture

Single Gradle module, separated by package under `com.lifeforms.exchange`.

| Package | Responsibility |
| --- | --- |
| `config` | Graphics presets, device profiling, sound settings, live render statistics |
| `species` | Deterministic generator (SplitMix64), species models, identifiers |
| `sim` | Biomes, terrain, world rules, agents, save/restore codec, headless trials, discovery |
| `exchange` | Passport JSON (versioned, validated, checksummed), compatibility, QR encode/decode |
| `data` | Room entities/DAOs/migrations, repository, DataStore preferences |
| `engine` | `SimulationHost`: background tick loop, user actions, HUD state, autosave |
| `render` | OpenGL ES 3.0 renderer, shaders, procedural meshes, camera, atmosphere |
| `audio` | Synthesised ambience and interface sounds |
| `ui` | Compose theme, components, screens and navigation |

## Simulation

`World.step()` advances 0.1 simulated seconds: weather, climate (temperature, humidity, water), vegetation grid, then agents (energy drain, food search, movement, grazing, reproduction with mutation, death). All randomness comes from one seeded generator whose state is saved, so a run is reproducible and can be saved and restored exactly. The host runs batches on a coroutine; speed multiplies steps per batch. In battery-aware mode the tick interval doubles with twice the steps per tick.

## Threads

* Simulation: `Dispatchers.Default` coroutine, state guarded by one lock.
* Rendering: GL thread reads immutable `WorldFrame` snapshots and interpolates between the previous and current positions.
* UI: Compose on the main thread, state exposed as `StateFlow`.
* Database writes: Room suspend functions off the main thread.

## Rendering pipeline

Shadow pass (depth texture, optional) → scene pass (sky, terrain, instanced plants, instanced creatures, water, glass dome, rain and mote particles) into an offscreen target at the dynamic render scale → quarter-resolution blur chain → composite (bloom, depth of field, vignette).

## Storage

Room database `lifeforms.db` (version 1): species, ecosystems, evolution events, export history. Add a `Migration` to `Migrations.ALL` whenever the version is raised. Preferences live in DataStore.

## Passport format

`schema: lifeforms.species-passport`, `schemaVersion: 1`. The parser rejects unknown versions, out-of-range values, unknown enum values, identifiers that do not match the content, and checksum mismatches.
