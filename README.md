# Photon Lab

*Learn to control light.* An offline Android optics laboratory and puzzle game.

**Status: Milestone 6.** Twelve short lessons lead from "light travels straight" to taking white light apart, review
questions bring them back days later, and
an open laboratory lets you build your own setups. All light is calculated by a tested ray tracer. See [docs/ROADMAP.md](docs/ROADMAP.md).

## Build

Needs JDK 17 or later and the Android SDK with platform 37.2. Put `sdk.dir=/path/to/sdk` in
`local.properties` if Android Studio hasn't already.

```sh
./gradlew :app:installDebug              # build and install on a connected device
./gradlew test lint                      # unit tests and lint
./gradlew connectedDebugAndroidTest      # tests on a connected device
```

`connectedDebugAndroidTest` uninstalls the app afterwards, which deletes its saved bench.
The tests also reset the bench, so don't run them on a phone whose layout you want to keep.
Android 8.0 (API 26) or later. The app requests no permissions.

## Documentation

- [Architecture](docs/ARCHITECTURE.md): modules, boundaries, data flow
- [Physics model](docs/PHYSICS_MODEL.md): units, coordinates, laws, idealisations
- [Optics engine](docs/OPTICS_ENGINE.md): component model and ray tracer design
- [Educational design](docs/EDUCATIONAL_DESIGN.md)
- [Level format](docs/LEVEL_FORMAT.md)
- [Roadmap](docs/ROADMAP.md)
- [Decisions](docs/DECISIONS.md)
