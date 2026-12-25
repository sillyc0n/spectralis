# Architecture

## Modules

| Module | Contains | May depend on |
|---|---|---|
| `:optics` | Geometry, units, components, the bench, the ray tracer. Pure Kotlin. | nothing |
| `:storage` | Room database, versioned scene JSON, settings | `:optics` |
| `:app` | Compose UI, navigation, bench renderer, wiring | both |

Planned: `:learning` (levels, puzzle rules, education; pure Kotlin) in M3 and `:waves` in M8.

The brief's other logical modules start as packages. Split one out when a second consumer appears or
a dependency rule needs the compiler to enforce it.

## Boundaries

1. **Physics** lives in `:optics` only. It cannot reference Android, puzzles or lessons.
2. **Components** describe geometry and material. They never decide where light goes.
3. **Puzzle rules** will read simulation results. They never compute optics.
4. **Lessons** are data.
5. **Rendering** reads a bench and draws it. `spectralColour` is display only.
6. **Screens** hold no domain logic; `LabViewModel` owns edits, selection and saving.

`Bench` is the one scene type shared by the laboratory, campaign and engineering modes.

## Laboratory data flow

```
touch → BenchView → LabViewModel edit → new immutable Bench → trace(bench) → BenchRenderer
                                              └→ autosave after 400 ms, and on stop
```

- `BenchView` calls a `BenchActions`, so each mode decides what may be touched. *Steer the beam* allows only turning.
- `Projection` is the only place metres (y up) and pixels (y down) are converted.
- One finger moves or turns a part, or pans. Once a second finger lands, that gesture only moves the view.
- A layout that can't be read is copied to a separate row before the starting layout replaces it.

## Tests

- `optics/src/test`: geometry and scientific correctness. No Android.
- `storage/src/test`: scene format, including a literal version 1 file.
- `app/src/test`: view model and projection.
- `*/src/androidTest`: database and end-to-end interface, on a device.
