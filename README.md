# SPECTRALIS

*Learn to control light.* An offline Android optics laboratory and puzzle game.

**Status: Milestone 9.** Twenty short lessons lead from "light travels straight" to lenses, interference and diffraction, and
review questions bring them back days later. Sixteen engineering projects ask for a design that meets a specification, and
an open laboratory lets you build your own setups. All light is calculated: by a tested ray tracer on the optical
bench, and by adding up waves on the wave bench. See [docs/ROADMAP.md](docs/ROADMAP.md).

## Install

On a phone or tablet with Android 8.0 or later, download
**[SPECTRALIS.apk](https://github.com/sillyc0n/spectralis/releases/latest/download/SPECTRALIS.apk)**, open it, and allow
your browser to install unknown apps if Android asks. Later versions install over it and keep your progress.

## Build

Needs JDK 17 or later and the Android SDK with platform 37.2. Put `sdk.dir=/path/to/sdk` in
`local.properties` if Android Studio hasn't already.

```sh
./gradlew                                # list the tasks and options
./gradlew :app:installDebug              # build and install on every connected device
./gradlew :app:installDebug --serial ID  # only on this one; "adb devices" lists them
./gradlew test lint                      # unit tests and lint
./gradlew connectedDebugAndroidTest      # tests on a connected device
```

`--serial` works with every task that uses a device. On Windows, set `ANDROID_SERIAL` instead.

`connectedDebugAndroidTest` uninstalls the app afterwards, which deletes its saved bench.
The tests also reset the bench, so don't run them on a phone whose layout you want to keep.
Android 8.0 (API 26) or later. The app requests no permissions.

## Release

Push a tag. [The workflow](.github/workflows/release.yml) tests, builds, signs and publishes the app.

```sh
git tag v0.7.0 && git push origin v0.7.0
```

Each version must be higher than the last. The signing key is in the repository's secrets; keep a backup elsewhere,
because without that key nobody's installed copy can be updated.

## Documentation

- [Architecture](docs/ARCHITECTURE.md): modules, boundaries, data flow
- [Physics model](docs/PHYSICS_MODEL.md): units, coordinates, laws, idealisations
- [Optics engine](docs/OPTICS_ENGINE.md): component model and ray tracer design
- [Educational design](docs/EDUCATIONAL_DESIGN.md)
- [Level format](docs/LEVEL_FORMAT.md)
- [Roadmap](docs/ROADMAP.md)
- [Decisions](docs/DECISIONS.md)
