# Roadmap

- [x] **M1 Foundation:** project, menu, interactive bench, theme, persistence, tests
  - [x] Installs and launches on a physical device (Xiaomi, Android 14)
- [x] **M2 First simulation:** ray tracer, reflection, beams, receiver readings, angle overlay; turn a mirror to hit a target
- [x] **M3 First lessons:** `:learning` module, lesson format, five reflection lessons, saved progress
- [x] **M4 Refraction:** transparent blocks and prisms, Snell, Fresnel, total internal reflection, four lessons
- [x] **M5 Dispersion:** Sellmeier materials, flint glass, white lamp, spectrum, three lessons
- [x] **M6 Campaign:** chapters, review questions, hints that adapt, mastery
- [x] **M7 Engineering projects:** specifications, limited parts, live measurement, saved designs
  - [x] Seven more, eleven in all: four on the ray bench and the first three on the wave bench
  - [x] Five more, sixteen in all: four with lenses and one with a single slit
- [x] **M8 Wave optics:** `:waves` module, wave bench, interference, diffraction and gratings, four lessons
- [x] **M9 Lenses and images:** curved surfaces, lenses, ray boxes, point lamps, focal points, four lessons

## Known gaps

- The ray bench is steady state, so "run and pause" is a light switch in the ⋮ menu. The wave bench really pauses.
- The wave bench has slits and one wavelength at a time: no white light, mirrors, glass or polarisation.
- Moving a part by drag has no equivalent for screen readers; turning does. *Straight lines* needs it.
- In lessons, a part on a rail also moves with buttons. In the laboratory, moving still needs a drag.
- Lessons are in English only. Diffuse reflection and curved mirrors, from the brief's chapter 2, are not covered.
- Judge smoothness on a real phone. On a 120 Hz phone (8 ms a frame) late frames fell from 27% to 2.7% once light was
  drawn as one mesh. Emulators run at 60 Hz and hid the problem.

## Open questions

- Languages beyond English (all text is already in `strings.xml`).
- Target age group, which sets the reading level of lessons.
- Audio.
