# Data formats

## Saved scene, version 1 (implemented)

Written by `SceneCodec` in `:storage`. SI units, radians.

```json
{
  "schemaVersion": 1,
  "width": 0.6,
  "height": 0.6,
  "components": [
    { "type": "laser", "id": "laser-1", "x": -0.15, "y": -0.1, "rotation": 0.0,
      "vacuumWavelength": 5.89e-7, "power": 0.001 },
    { "type": "planeMirror", "id": "mirror-1", "x": 0.15, "y": -0.1, "rotation": 2.09,
      "length": 0.075, "reflectance": 1.0 },
    { "type": "receiver", "id": "receiver-1", "x": 0.15, "y": 0.2, "rotation": 4.71, "aperture": 0.025 },
    { "type": "obstacle", "id": "block-1", "x": 0.0, "y": 0.1, "rotation": 0.0, "width": 0.05, "height": 0.05 }
  ]
}
```

Rules:

- Unknown versions, types or fields and invalid values are errors. The app never guesses.
- Any change to the shape raises `VERSION` and adds a migration from the previous one.
- `SceneCodecTest` keeps a literal file for every released version.

## Level (planned, M3)

A level embeds a scene in the format above and adds: `id`, `chapter`, `prerequisites`,
`learningObjectives`, `phenomena`, `mathematics`, `locked` (what the player can't change), `objectives`
(conditions on trace results), `hints`, `explanations`, `assessment` and `mastery`.

Levels ship as app assets with text referenced by key for translation. A unit test will validate every
shipped level. Levels contain no formulas for light: an objective may say "receiver-1 gets at least
0.9 mW", never how.
