# Optics engine

## Components

`Vec2`, `Pose`, `Polygon`, `Wavelength`, `Bench`, and four immutable components:

| Component | Active geometry in its local frame |
|---|---|
| `LaserSource` | emits from the origin along +x |
| `PlaneMirror` | reflecting face x = 0, \|y\| ≤ length / 2, normal +x |
| `Receiver` | aperture x = 0, \|y\| ≤ aperture / 2, normal +x |
| `Obstacle` | the whole rectangle |

Every component has an `id`, a `pose` and a `housing` polygon. `OpticalComponent` is sealed, so adding a
type makes the compiler point at each `when` that must handle it.

## Ray tracer

`trace(bench, limits): TraceResult` is a pure function giving the steady state.

- The result holds ray segments, hits (point, normal, both angles), the power at each receiver, and the
  power absorbed, escaped and cut off. These always add up to the power emitted.
- `surfaces()` turns a component into flat surfaces with an action: absorb, detect or reflect. Only the
  tracer applies the laws in [PHYSICS_MODEL.md](PHYSICS_MODEL.md).
- Rays stop after 100 bounces, below a millionth of the source power, or at 5 000 segments in total.

In debug builds, *Show trace data* in the laboratory's ⋮ menu shows these values unrounded.

### Numerical rules

- **No self-hits:** the component just left is skipped by identity. This is exact because housings are convex
  with flat sides. **Curved mirrors (concave) and transparent parts break this assumption** and need a new
  rule: a ray may legitimately meet the same part again.
- **Coincident surfaces** (within 10⁻¹¹ m, as at a corner): one that ends the ray beats a mirror. A ray parallel
  to one of the surfaces only meets the other.
- **Light from inside a part** is absorbed. A laser whose exit is inside another part emits nothing.
- Angles use atan2, since acos loses precision near zero. The reflected angle is measured from the outgoing
  ray, not copied from the incoming one.

### Tests

`TracerTest` compares with geometry, never with stored output: equal angles from normal to 89.999°; a mirror
turned by δ turns the ray by 2δ; right-angle mirrors send light back parallel; bounces between parallel
mirrors are gap × tan θ apart; reversed light retraces its path; power is conserved on 3 000 random benches.
