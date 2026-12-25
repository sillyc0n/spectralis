# Optics engine

## Components

`Vec2`, `Pose`, `Polygon`, `Wavelength`, `Bench`, `Material`, and ten immutable components:

| Component | Active geometry in its local frame |
|---|---|
| `LaserSource` | emits from the origin along +x |
| `WhiteLamp` | emits 31 wavelengths from the origin along +x |
| `RayBox` | emits parallel rays from x = 0, spread over its width, along +x |
| `PointLamp` | emits a fan of rays from the origin, around +x |
| `PlaneMirror` | reflecting face x = 0, \|y\| ≤ length / 2, normal +x |
| `Receiver` | aperture x = 0, \|y\| ≤ aperture / 2, normal +x |
| `Obstacle` | the whole rectangle |
| `GlassBlock` | the whole rectangle, transparent |
| `Prism` | isosceles triangle, apex along +x, origin at the centroid, transparent |
| `Lens` | two equal circular faces across the x axis and a flat rim, origin in the middle, transparent |

Every component has an `id`, a `pose` and a `housing` polygon. `OpticalComponent` is sealed, so adding a
type makes the compiler point at each `when` that must handle it.

## Ray tracer

`trace(bench, limits): TraceResult` is a pure function giving the steady state.

- The result holds ray segments, hits (point, normal, both angles), the power at each receiver, and the
  power absorbed, escaped and cut off. These always add up to the power emitted.
- `surfaces()` turns a component into flat or circular surfaces with an action: absorb, detect, reflect or refract. Only the
  tracer applies the laws in [PHYSICS_MODEL.md](PHYSICS_MODEL.md).
- Rays stop after 100 bounces, below a millionth of the source power, or at 5 000 segments in total.

In debug builds, *Show trace data* in the laboratory's ⋮ menu shows these values unrounded.

### Numerical rules

- **No self-hits:** a ray skips the surface it is leaving, by identity. This is exact for flat surfaces, which a
  ray can't meet twice in a row. A ray can meet a curved one again, so there only the first micrometre is skipped.
- **Curved faces are exact circles.** The housing of a lens is a polygon, for touch and drawing only; the material at a
  point comes from `covers`, which uses the circles.
- **Which medium:** at a boundary the tracer looks 10⁻⁸ m to each side to find the material there. So blocks that
  touch share one boundary, and two touching blocks of the same glass act as one.
- **Corners of transparent parts** halve a ray: each half goes on 10⁻⁷ m to one side and meets the face there, as the
  halves of a real, narrow beam do. One face alone would let light pass a prism's tip as if there were no prism.
- **Coincident surfaces** (within 10⁻¹¹ m, as at a corner) act as one: a surface that ends the ray beats a mirror,
  and a mirror beats a boundary.
- **Light from inside an opaque part** is absorbed. A laser may shine from inside a transparent one.
- Rays are followed first in, first out, so the list of segments runs outwards from the laser.
- Angles use atan2, since acos loses precision near zero. The reflected angle is measured from the outgoing
  ray, not copied from the incoming one.

### Tests

`TracerTest` compares with geometry, never with stored output: equal angles from normal to 89.999°; a mirror
turned by δ turns the ray by 2δ; right-angle mirrors send light back parallel; bounces between parallel
mirrors are gap × tan θ apart; reversed light retraces its path; power is conserved on 3 000 random benches.

`RefractionTest` compares with textbook formulas: Snell's law in all four materials; the critical angle to a
millionth of a radian; the sideways shift of a slab; Fresnel at normal incidence, at Brewster's angle and near
grazing; the sum of all reflections inside a slab, (1 − R) / (1 + R); the index recovered from a prism's minimum
deviation; reversed light; and conservation of power on 1 500 random benches.

`LensTest` compares with the lensmaker's equation for thick lenses in every material, bulging and hollow; with the lens
equation for images; and checks that outer rays cross early, reversed light, and conservation of power on 1 500 benches.

`DispersionTest` checks indices and Abbe numbers against the glass catalogue, the order and width of a prism's
spectrum, that a single colour can't be split, and conservation of power for white light.
