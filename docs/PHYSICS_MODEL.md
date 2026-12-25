# Physics model

Changing anything here is a breaking change: record it in [DECISIONS.md](DECISIONS.md).

## Conventions

- **Bench frame:** 2D, right-handed, origin at the bench centre, x right, y up.
- **Units:** SI in 64-bit floats: metres, radians, watts, hertz. Millimetres, nanometres and degrees are for display.
- **Angles:** counter-clockwise from +x, stored in [0, 2π).
- **Local frame:** the origin is a component's optical reference point; +x is the way it faces
  (emission direction for a source, outward normal for a surface).
- **Wavelength** always means the vacuum wavelength λ₀. Frequency ν = c / λ₀ is unchanged at a stationary boundary.

## In the code now

- Rigid transforms, housings, component parameters and validation.
- ν = c / λ₀, with c = 299 792 458 m/s exactly.
- Straight-line propagation and reflection, **r** = **d** − 2(**d**·**n**)**n**.
- Power: a mirror passes on P·R and absorbs P·(1 − R). Beams from different lasers add as power; there is no interference.
- Snell's law in vector form at every boundary between media, and total internal reflection where it has no solution.
- Fresnel reflectance for unpolarised light, R = (Rₛ + Rₚ) / 2 and T = 1 − R. Every boundary splits a ray in two.
- Phase velocity v = c / n and wavelength in a medium λ = λ₀ / n.
- Dispersion: the Sellmeier equation, n² = 1 + Σ Bᵢλ₀² / (λ₀² − Cᵢ), for every material below.
- Lenses: nothing but Snell's law at two circular faces. The focal length shown is measured from the middle of the lens and
  comes from the lensmaker's equation for thick lenses; no ray uses it.
- Only a mirror's front reflects. Its back and edges, and every housing, absorb.

## To be implemented

| Law | Form | Milestone |
|---|---|---|
| Absorption (Beer–Lambert) | P = P₀ e^(−αs) | when a lesson needs it |

## Idealisations

The app must label these wherever they matter to a lesson.

- A laser is one perfectly collimated, monochromatic ray: no width and no divergence.
- A ray box and a point lamp stand for a wide beam and a glowing point. They follow a few rays, which share the power
  equally. Outside the drawn fan, a real lamp shines too.
- Because the faces are circles, rays far from the axis cross before the focus, as in real lenses (spherical
  aberration). The lessons say so.
- Of light from these two, rays below 6% of one ray's power are calculated and counted but not drawn: the reflections
  at each face of a lens would bury the picture.
- A default mirror reflects all light at every wavelength and angle.
- An obstacle absorbs everything.
- Transparent parts absorb nothing.
- A white lamp emits equal power at 31 wavelengths, 10 nm apart from 400 to 700 nm, standing in for a continuous
  spectrum. Zooming far into a spectrum shows the separate samples. Real lamps are not equally strong at every colour.
- Air has index 1 exactly. Its real value, about 1.0003, makes no visible difference here.
- Where transparent parts overlap, the one added last counts.
- Treating each beam as unpolarised is only an approximation after an oblique reflection, which
  partly polarises real light. Lifting this needs polarisation state on each ray.
- Rays spreading in a plane thin out as 1/r. The real inverse-square law is three-dimensional, so
  lessons on distance and intensity need an explicit 3D formula, not ray counting.

## Refractive index data

Coefficients are in `Material.kt`. They were taken from the refractiveindex.info database (public domain, CC0).

| Material | n at 589 nm | Source |
|---|---|---|
| Water, 20 °C | 1.3334 | Daimon and Masumura, Appl. Opt. 46, 3811 (2007) |
| Acrylic (PMMA), 23 °C | 1.4905 | Szczurowski, private communication (2013) |
| Glass (N-BK7) | 1.5167 | SCHOTT catalogue, 2017 |
| Flint glass (N-SF11) | 1.7845 | SCHOTT catalogue, 2017 |
| Diamond | 2.4173 | Peter, Z. Phys. 15, 358 (1923) |

These indices are measured in air, and we treat air as 1, so they are used as they are. The difference between
wavelength in air and in vacuum (0.03%) is ignored in them; it changes n by about 0.00001.

## Waves

The wave bench is a separate model. Rays never interfere, and waves never meet mirrors or glass.

- **Setting:** a plane wave of one wavelength meets a thin, black plate head on. Its 1 to 5 equal slits are very long,
  so the problem has two dimensions. The screen is flat and 1 m away.
- **Field near the plate:** the first Rayleigh–Sommerfeld integral in two dimensions,
  u(x, y) = ∫ (ikx / 2r) H₁⁽¹⁾(kr) dy′ over the openings, with the first two terms of H₁ for large kr. The grid is
  0.0625 µm. The first 0.25 µm behind the plate, where that form fails, are covered by the drawing of the plate.
- **On the screen** (Fraunhofer): brightness ∝ (sin β / β)² · (sin Nγ / N sin γ)² · cos³θ, with β = πa sin θ / λ and
  γ = πd sin θ / λ. Tests compare it with the integral at 1 m.
- Bright lines: d sin θ = mλ. First dark place of one slit: a sin θ = λ. Lessons quote the small-angle rule, λL/d,
  which is up to 3% low for the settings they ask for; their targets allow for that.

Idealisations: scalar waves (no polarisation), slits no narrower than 1 µm, since narrower ones depend on the plate's
material; perfectly coherent light; the plate reflects nothing.

Display only: crests are bright, and troughs and calm places dark; weak waves are brightened; the motion is about 600
million million times slower than light. The strip and the curve are scaled to the middle of the pattern, so opening
more slits doesn't show as more light there.
