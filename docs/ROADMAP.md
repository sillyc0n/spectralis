# Roadmap

- [x] **M1 Foundation:** project, menu, interactive bench, theme, persistence, tests
  - [x] Installs and launches on a physical device (Xiaomi, Android 14)
- [x] **M2 First simulation:** ray tracer, reflection, beams, receiver readings, angle overlay; turn a mirror to hit a target
- [x] **M3 First lessons:** `:learning` module, lesson format, five reflection lessons, saved progress
- [x] **M4 Refraction:** transparent blocks and prisms, Snell, Fresnel, total internal reflection, four lessons
- [ ] **M5 Dispersion:** Sellmeier glasses, prism
- [ ] **M6 Campaign:** chapters, progress, hints, assessment
- [ ] **M7 Engineering projects**
- [ ] **M8 Wave optics**

## Known gaps

- The simulation is steady state, so "run and pause" is a light switch in the ⋮ menu. Real pausing needs time, which
  waves bring in M8.
- Moving a part by drag has no equivalent for screen readers; turning does. *Straight lines* needs it.
- Lessons are in English only. Diffuse reflection and curved mirrors, from the brief's chapter 2, are not covered.
- On a real phone (debug build, Milestone 3) about 11% of frames were late. The emulators show none, so the cause
  isn't known yet.

## Open questions

- Languages beyond English (all text is already in `strings.xml`).
- Target age group, which sets the reading level of lessons.
- Audio.
