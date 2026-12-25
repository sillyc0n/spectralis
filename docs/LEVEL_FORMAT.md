# Data formats

## Saved scene, version 1 (implemented)

Written by `SceneCodec` in `:scenes`. SI units, radians.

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

### Scene version 2

Adds `glassBlock` (`material`, `width`, `height`) and `prism` (`material`, `side`, `apexAngle`). Materials are `water`,
`acrylic`, `glass` and `diamond`. Version 1 files are still read.

### Scene version 3

Adds `whiteLamp` (`power`) and the material `flint`. Versions 1 and 2 are still read.

### Scene version 4

Adds `lens` (`material`, `radius` of both faces, negative if hollow, and `height`), `rayBox` (`vacuumWavelength`,
`power`, `count`, `width`) and `pointLamp` (`vacuumWavelength`, `power`, `count`, `spread`). Versions 1 to 3 are still read.

## Lesson, version 1 (implemented)

Files in `learning/src/main/resources/lessons`: `index.json` gives the order, `<id>.json` holds a lesson, and
`text/<language>.json` holds its words. A lesson never contains a formula for light.

```json
{
  "schemaVersion": 1, "chapter": "reflection", "id": "measure", "concept": "law-of-reflection",
  "mathematics": ["angles"], "prerequisites": ["the-normal"],
  "steps": [
    { "type": "do", "id": "thirty", "overlay": "angles", "scene": { "...": "a scene as above" },
      "turnable": ["mirror"],
      "objective": { "type": "incidence", "component": "mirror", "degrees": 30, "tolerance": 0.5 } },
    { "type": "ask", "id": "rule", "competency": "explanation", "options": 3, "correct": 2 }
  ]
}
```

| Step | The player | Solved when |
|---|---|---|
| `read` | reads, and may play with the bench | at once |
| `do` | changes the bench with the light on | the objective holds, and only while it holds |
| `ask` | chooses an option | the right one is chosen |
| `predict` | changes the bench in the dark, then switches on the light, which stays on | the objective holds, now or after steering |

- Without a `scene`, a step keeps the bench from the step before.
- `turnable` and `movable` list what may be touched. `slides` lists parts on a rail: they move left and
  right only, stop next to their neighbours, and also get buttons. `overlay` is `none`, `normal`, `angles` or `focus`.
- Objectives: `receives` (receiver, watts), `receivesColour` (receiver, watts, wavelength limits; 95% pure), `incidence` (mirror or transparent part, degrees, tolerance) and
  `totalReflection` (transparent part, largest angle that counts).
- `dark` on an `ask` step keeps the light off until the right answer.
- Each chapter needs a `chapter.<chapter>` text.
- Text keys follow from the ids: `<lesson>.title`, `.about`, and `<lesson>.<step>.task`, `.done`, `.hint`. In addition
  `do` and `predict` need `.more`, `predict` needs `.missed`, and `ask` needs `.option.0`… and a `.wrong.0`… for each
  wrong option.

Loading checks versions, references, options, prerequisites and that every text exists. Tests then play each
lesson, so an unsolvable step can't ship.

### Steps on the wave bench

Instead of `scene`, a step may have `"waves": { "nanometres", "slits", "widthMicrometres", "spacingMicrometres" }`, and
instead of `turnable` and `movable`, `"controls"`: any of `colour`, `slits`, `width`, `spacing`. Like a scene, it is kept
by the steps that follow. Objectives there are `lineSpacing` and `bandWidth` (`fromMillimetres`, `toMillimetres`) and
`sharpLines` (`atMostMillimetres`, from the middle of a line to the dark).

## Review questions, version 1

`review.json` lists `{ "lesson": "<id>", "step": { … } }`. The step is an `ask` or `predict` as above, always with its own
scene. Its texts use `review` as the lesson id. **Never change a question's id:** saved memory refers to it.

## Engineering projects, version 1

`projects.json` lists projects in order:

| Field | Meaning |
|---|---|
| `type` | `rays` or `waves` |
| `id` | Never change it: saved designs and progress refer to it |
| `scene` | A scene as above. Everything in it is fixed equipment |
| `parts` | How many of each the player may add: `mirror`, `darkBlock`, `clearBlock`, `prism`, `lens`, `divergingLens` |
| `mirrorReflectance` | The share of light the supplied mirrors reflect; 1 if left out |
| `prismDegrees` | How a supplied prism is turned when it is added; 0 if left out |
| `requirements` | All must be met at once |

A requirement is `{ "type": "power", "receiver", "atLeast", "atMost"? }` in watts, or `{ "type": "purity", "receiver",
"fromNanometres", "toNanometres", "atLeast" }`, the share of the arriving power within those wavelengths.
`beamWidth` (`atLeastMillimetres`, `atMostMillimetres`) is the distance from the first to the last ray on the receiver, and
`divergence` (`atMostDegrees`) the largest angle between two of them. Both leave out rays with less than a fifth of the
power of the strongest.

A project of type `waves` has `waves` and `controls`, as in a lesson step, instead of `scene`, `parts` and
`mirrorReflectance`. Its requirements are `brightness` (`atMillimetres`) and `lineBrightness` (`order`), both compared
with the middle and with `atLeast` or `atMost`; `firstLine` (`fromMillimetres`, `toMillimetres`); `colourGap`
(`shortNanometres`, `longNanometres`, `atLeastMillimetres`); and `lineHalfWidth` (`nanometres`, `atMostMillimetres`).
Give limits in whole per cent and millimetres, because that is how they are shown.

Texts are `project.<id>.title`, `.about`, `.task`, `.done`, `.need.0`… for each requirement, and at least
three hints, `.hint.0`, `.hint.1`…, of which the last names a design that works.

`ProjectTest` needs a reference design for every ray project, and tries every setting of a wave project. It must use grid holes and whole degrees, and still work
with any one part turned a degree too far. A saved design is dropped if the project's equipment has since changed.
