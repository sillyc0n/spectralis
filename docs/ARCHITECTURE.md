# Architecture

## Modules

| Module | Contains | May depend on |
|---|---|---|
| `:optics` | Geometry, units, components, the bench, the ray tracer. Pure Kotlin. | nothing |
| `:scenes` | Versioned JSON for benches. Pure Kotlin. | `:optics` |
| `:learning` | Lesson and project formats and files, objectives, requirements, lesson rules. Pure Kotlin. | `:optics`, `:scenes` |
| `:storage` | Room database: benches, settings, progress | `:optics`, `:scenes` |
| `:app` | Compose UI, navigation, bench renderer, wiring | all but `:scenes` |

Planned: `:waves` in M8.

The brief's other logical modules start as packages. Split one out when a second consumer appears or
a dependency rule needs the compiler to enforce it.

## Boundaries

1. **Physics** lives in `:optics` only. It cannot reference Android, puzzles or lessons.
2. **Components** describe geometry and material. They never decide where light goes.
3. **Objectives** read simulation results. They never compute optics.
4. **Lessons** are data files. `LessonSession` holds the rules for playing them and knows nothing of Android.
5. **Rendering** reads a bench and draws it. `spectralColour` is display only.
6. **Screens** hold no domain logic; `LabViewModel` owns edits, selection and saving.

`Bench` is the one scene type shared by the laboratory, campaign and engineering modes.

## Laboratory data flow

```
touch → BenchView → LabViewModel edit → new immutable Bench → trace(bench) → BenchRenderer
                                              └→ autosave after 400 ms, and on stop
```

- `BenchView` calls a `BenchActions`, so each mode decides what may be touched. Lessons take this from the step.
- `BenchRules` says which parts are fixed, which may be added and where the bench is saved. A project is the laboratory
  with stricter rules and two `TaskPanels`; there is no second workbench.
- `Projection` is the only place metres (y up) and pixels (y down) are converted.
- One finger moves or turns a part, or pans. Once a second finger lands, that gesture only moves the view.
- A layout that can't be read is copied to a separate row before the starting layout replaces it.

## Tests

- `optics/src/test`: geometry and scientific correctness. No Android.
- `scenes/src/test`: scene format, including a literal version 1 file.
- `learning/src/test`: plays every shipped lesson to the end, meets every project's specification with a reference
  design, and rejects faulty files.
- `app/src/test`: view model and projection.
- `*/src/androidTest`: database, upgrades from version 1, and end-to-end interface, on a device.
